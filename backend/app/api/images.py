import hashlib
import logging
from io import BytesIO
from pathlib import Path

from fastapi import (
    APIRouter,
    Depends,
    File,
    Form,
    HTTPException,
    UploadFile,
    status,
)
from fastapi.concurrency import run_in_threadpool
from PIL import Image, UnidentifiedImageError

from app.api.deps import get_current_user
from app.core.config import settings
from app.models.user import User
from app.schemas.image import (
    ImageCheckRequest,
    ImageCheckResponse,
    ImageIdsResponse,
    ImageSearchRequest,
    ImageSearchResponse,
    ImageSearchResult,
    ImageUploadResponse,
    UploadResult,
    UploadStatus,
)
from app.services.clip_service import clip_service
from app.services.qdrant_service import (
    get_all_user_image_ids,
    image_exists,
    save_image_embedding,
    search_user_images,
)

logger = logging.getLogger(__name__)

router = APIRouter(
    prefix="/images",
    tags=["Images"],
)

ALLOWED_EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp", ".bmp"}
MAX_FILE_SIZE = 10 * 1024 * 1024  # 10 MB per image
HEX_CHARS = set("0123456789abcdef")
GENERIC_ERROR = "Could not process this image"


class _UploadError(Exception):
    """Per-file failure carrying a client-safe message."""


def _encode_image_bytes(content: bytes) -> list[float]:
    """Blocking: decode the image and compute its CLIP embedding."""
    try:
        with Image.open(BytesIO(content)) as img:
            img.load()
            return clip_service.encode_image(img)
    except (UnidentifiedImageError, OSError, ValueError) as exc:
        raise _UploadError(GENERIC_ERROR) from exc


def _store_image(
    *,
    content: bytes,
    image_hash: str,
    user_id: str,
    embedding: list[float],
    original_name: str,
    image_path: Path,
) -> None:
    """Blocking: write the file to disk and save the embedding in Qdrant."""
    file_existed = image_path.exists()
    try:
        image_path.write_bytes(content)
        save_image_embedding(
            image_id=image_hash,
            user_id=user_id,
            embedding=embedding,
            filename=original_name,
            image_path=str(image_path),
        )
    except Exception:
        # Only remove the file if this call created it.
        if not file_existed:
            image_path.unlink(missing_ok=True)
        raise


async def _process_one(
    file: UploadFile,
    image_hash: str,
    user_id: str,
    user_dir: Path,
) -> UploadStatus:
    original_name = Path(file.filename or "image").name
    extension = Path(original_name).suffix.lower()

    if extension not in ALLOWED_EXTENSIONS:
        raise _UploadError("Unsupported image type")

    if len(image_hash) != 64 or any(c not in HEX_CHARS for c in image_hash):
        raise _UploadError("Invalid SHA-256 hash")

    content = await file.read(MAX_FILE_SIZE + 1)

    if not content:
        raise _UploadError("File is empty")

    if len(content) > MAX_FILE_SIZE:
        raise _UploadError("File exceeds the 10 MB limit")

    # Don't trust the client-provided hash.
    if hashlib.sha256(content).hexdigest() != image_hash:
        raise _UploadError("Hash does not match file contents")

    # Skip CLIP encoding and disk writes for duplicates.
    if await run_in_threadpool(image_exists, user_id, image_hash):
        return UploadStatus.already_existed

    embedding = await run_in_threadpool(_encode_image_bytes, content)

    image_path = user_dir / f"{image_hash}{extension}"

    try:
        await run_in_threadpool(
            _store_image,
            content=content,
            image_hash=image_hash,
            user_id=user_id,
            embedding=embedding,
            original_name=original_name,
            image_path=image_path,
        )
    except Exception as exc:
        logger.exception("Failed to store image %s", image_hash)
        raise _UploadError(GENERIC_ERROR) from exc

    return UploadStatus.stored


@router.post(
    "/upload",
    response_model=ImageUploadResponse,
    response_model_exclude_none=True,  # omits "message" unless the upload failed
    status_code=status.HTTP_200_OK,
)
async def upload_images(
    files: list[UploadFile] = File(...),
    hashes: list[str] = Form(...),
    current_user: User = Depends(get_current_user),
):
    user_id = str(current_user.id)

    if not files:
        raise HTTPException(
            status_code=400,
            detail="Upload at least one image.",
        )

    # Ensure every image has a corresponding SHA value.
    if len(files) != len(hashes):
        raise HTTPException(
            status_code=400,
            detail="The number of hashes must match the number of images.",
        )

    storage_root = Path(settings.IMAGE_STORAGE_DIR).resolve()
    user_dir = storage_root / user_id
    user_dir.mkdir(parents=True, exist_ok=True)

    results: list[UploadResult] = []

    for file, raw_hash in zip(files, hashes):
        image_hash = raw_hash.strip().lower()

        try:
            outcome = await _process_one(file, image_hash, user_id, user_dir)
            results.append(UploadResult(sha256=image_hash, status=outcome))
        except _UploadError as exc:
            results.append(
                UploadResult(
                    sha256=image_hash,
                    status=UploadStatus.failed,
                    message=str(exc),
                )
            )
        except Exception:
            logger.exception("Unexpected error processing upload %s", image_hash)
            results.append(
                UploadResult(
                    sha256=image_hash,
                    status=UploadStatus.failed,
                    message=GENERIC_ERROR,
                )
            )
        finally:
            await file.close()
    print(results)
    print('file details')
    return ImageUploadResponse(results=results)

@router.post(
    "/search",
    response_model=ImageSearchResponse,
)
def search_images(
    request: ImageSearchRequest,
    current_user: User = Depends(get_current_user),
):
    query = request.query.strip()

    if not query:
        raise HTTPException(
            status_code=400,
            detail="Search query cannot be blank.",
        )

    # Encode the user's text query into a CLIP embedding.
    text_embedding = clip_service.encode_text(query)

    # Qdrant only searches images belonging to this user.
    results = search_user_images(
        user_id=str(current_user.id),
        embedding=text_embedding,
        limit=request.limit,
    )

    return ImageSearchResponse(
        query=query,
        results=[ImageSearchResult(**result) for result in results],
    )


@router.get(
    "",
    response_model=ImageIdsResponse,
)
def list_image_ids(
    current_user: User = Depends(get_current_user),
):
    user_id = str(current_user.id)
    image_ids = get_all_user_image_ids(user_id)

    return ImageIdsResponse(
        user_id=user_id,
        image_ids=image_ids,
        count=len(image_ids),
    )


@router.post(
"/check",
response_model=ImageCheckResponse,
)
async def check_images(
    request: ImageCheckRequest,
    current_user: User = Depends(get_current_user),
):
    user_id = str(current_user.id)

    # Normalize and validate hashes.
    hashes = [h.strip().lower() for h in request.hashes]

    for image_hash in hashes:
        if (
            len(image_hash) != 64
            or any(c not in HEX_CHARS for c in image_hash)
        ):
            raise HTTPException(
                status_code=400,
                detail="Each hash must be a valid SHA-256 hash.",
            )

    # Remove duplicates while preserving order.
    hashes = list(dict.fromkeys(hashes))

    existing = []

    for image_hash in hashes:
        found = await run_in_threadpool(
            image_exists,
            user_id,
            image_hash,
        )

        if found:
            existing.append(image_hash)

    return ImageCheckResponse(existing=existing)