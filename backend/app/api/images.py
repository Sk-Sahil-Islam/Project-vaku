from io import BytesIO
from pathlib import Path
from uuid import uuid4

from fastapi import (
    APIRouter,
    Depends,
    File,
    HTTPException,
    UploadFile,
    status,
)
from PIL import Image, UnidentifiedImageError

from app.api.deps import get_current_user
from app.core.config import settings
from app.models.user import User
from app.schemas.image import (
    ImageIdsResponse,
    ImageSearchRequest,
    ImageSearchResponse,
    ImageSearchResult,
    ImageUploadResponse,
    StoredImageResponse,
)
from app.services.clip_service import clip_service
from app.services.qdrant_service import (
    get_all_user_image_ids,
    save_image_embedding,
    search_user_images,
)

router = APIRouter(
    prefix="/images",
    tags=["Images"],
)

ALLOWED_EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp", ".bmp"}
MAX_FILE_SIZE = 10 * 1024 * 1024  # 10 MB per image


@router.post(
    "/upload",
    response_model=ImageUploadResponse,
    status_code=status.HTTP_201_CREATED,
)
async def upload_images(
    files: list[UploadFile] = File(...),
    current_user: User = Depends(get_current_user),
):
    print(files)
    user_id = str(current_user.id)

    if not files:
        raise HTTPException(
            status_code=400,
            detail="Upload at least one image.",
        )

    storage_root = Path(settings.IMAGE_STORAGE_DIR).resolve()
    user_dir = storage_root / user_id
    user_dir.mkdir(parents=True, exist_ok=True)

    uploaded = []

    for file in files:
        original_name = Path(file.filename or "image").name
        extension = Path(original_name).suffix.lower()

        if extension not in ALLOWED_EXTENSIONS:
            raise HTTPException(
                status_code=400,
                detail=f"Unsupported image type: {original_name}",
            )

        content = await file.read(MAX_FILE_SIZE + 1)
        if not content:
            raise HTTPException(
                status_code=400,
                detail=f"{original_name} is empty.",
            )

        if len(content) > MAX_FILE_SIZE:
            raise HTTPException(
                status_code=413,
                detail=f"{original_name} exceeds the 10 MB limit.",
            )

        try:
            with Image.open(BytesIO(content)) as img:
                img.load()
                embedding = clip_service.encode_image(img)
        except (
            UnidentifiedImageError,
            OSError,
            ValueError,
        ) as exc:
            raise HTTPException(
                status_code=400,
                detail=f"{original_name} is not a valid image.",
            ) from exc

        image_id = str(uuid4())
        image_path = user_dir / f"{image_id}{extension}"

        try:
            # Store the original image on the backend.
            image_path.write_bytes(content)

            # Store the embedding and metadata in Qdrant.
            save_image_embedding(
                image_id=image_id,
                user_id=user_id,
                embedding=embedding,
                filename=original_name,
                image_path=str(image_path),
            )
        except Exception as exc:
            # Avoid leaving an orphaned local file if indexing fails.
            image_path.unlink(missing_ok=True)
            raise HTTPException(
                status_code=500,
                detail=f"Could not store {original_name}.",
            ) from exc
        finally:
            await file.close()

        uploaded.append(
            StoredImageResponse(
                image_id=image_id,
                filename=original_name,
            )
        )

    return ImageUploadResponse(
        uploaded=uploaded,
        count=len(uploaded),
    )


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
        results=[
            ImageSearchResult(**result)
            for result in results
        ],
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