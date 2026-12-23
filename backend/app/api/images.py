import asyncio
import logging
import os
from concurrent.futures import ThreadPoolExecutor
from dataclasses import dataclass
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
from PIL import Image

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
    SearchQuotaResponse,
    UploadResult,
    UploadStatus,
)
from app.services import search_quota
from app.services.clip_service import get_clip_service
from app.services.qdrant_service import (
    existing_image_hashes,
    get_all_user_image_ids,
    save_image_embeddings_batch,
    search_user_images,
)

logger = logging.getLogger(__name__)

router = APIRouter(
    prefix="/images",
    tags=[
        "Images",
    ],
)

ALLOWED_EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp", ".bmp"}
MAX_FILE_SIZE = 10 * 1024 * 1024  # 10 MB per image
HEX_CHARS = set("0123456789abcdef")
GENERIC_ERROR = "Could not process this image"

# Guard against decompression bombs: a tiny, highly compressed file that
# expands into a gigantic bitmap. Pillow itself only WARNS above this many pixels (and fails at twice as many), so
# _prepare() also refuses anything above it explicitly, before the pixels are decoded.
MAX_IMAGE_PIXELS = 50_000_000
Image.MAX_IMAGE_PIXELS = MAX_IMAGE_PIXELS

# --- Performance / concurrency tuning ---------------------------------------

# Files handled per pipeline pass: they are decoded in parallel,
# embedded in one API request, and written to Qdrant in one request. Smaller
# chunks let simultaneous uploads interleave instead of one user waiting
# behind another user's long batch.
CHUNK_SIZE = 16

# The Android client sends 8 files per request. Anything above this is
# rejected so a single request can't monopolise the pipeline.
MAX_FILES_PER_REQUEST = 16

# Upload requests allowed inside the pipeline at once. 2 users x 2 requests
# in flight each, plus headroom. Beyond this the server answers 503 with
# Retry-After and the client backs off and retries (uploads are idempotent).
MAX_UPLOADS_IN_PIPELINE = 6
_upload_slots = asyncio.Semaphore(MAX_UPLOADS_IN_PIPELINE)
RETRY_AFTER_SECONDS = "3"

# Upload requests ONE user may have in the pipeline at once. The Android app
# sends 2 at a time (UploadManager.CONCURRENCY), so a single user, even with
# several devices, can never fill the shared slots and starve everyone else.
# Over the limit -> 429 + Retry-After; the client backs off and retries.
MAX_UPLOADS_PER_USER = 2
_user_active: dict[str, int] = {}  # user_id -> requests in the pipeline right now


def _user_acquire(user_id: str) -> bool:
    """Claim one of the user's slots. False if they are at their limit.

    No `await` between the check and the increment, so on the single event
    loop this cannot race.
    """
    active = _user_active.get(user_id, 0)
    if active >= MAX_UPLOADS_PER_USER:
        return False
    _user_active[user_id] = active + 1
    return True


def _user_release(user_id: str) -> None:
    remaining = _user_active.get(user_id, 1) - 1
    if remaining <= 0:
        _user_active.pop(user_id, None)  # idle users take no memory
    else:
        _user_active[user_id] = remaining

# jina-clip-v2 looks at 512x512, so there is no point sending more pixels. This is also the cost/quality knob: a
# smaller value means smaller requests (and fewer API tokens) but blurrier input for the model.
CLIP_INPUT_SIZE = 512
# JPEG "draft" mode decodes at 1/2, 1/4 or 1/8 scale directly. Ask for at
# least 2x the target so the final resize still has real data to work from.
DRAFT_SIZE = (CLIP_INPUT_SIZE * 2, CLIP_INPUT_SIZE * 2)

# Decoding releases the GIL, so a few threads genuinely run in parallel.
DECODE_POOL = ThreadPoolExecutor(
    max_workers=min(4, os.cpu_count() or 1),
    thread_name_prefix="decode",
)

# Threads for embedding calls. They only wait on the embedding API (no local CPU work), so a few can run at once,
# which keeps a search from queueing behind someone else's long upload. Raise it carefully: more threads means more
# simultaneous requests against the API's rate limit.
CLIP_POOL = ThreadPoolExecutor(max_workers=4, thread_name_prefix="clip")


def _encode_images(images: list[Image.Image]) -> list[list[float]]:
    # Runs on CLIP_POOL: the blocking HTTP call never blocks the event loop
    return get_clip_service().encode_images(images)


def _encode_text(text: str) -> list[float]:
    return get_clip_service().encode_text(text)


@dataclass
class _Item:
    index: int
    file: UploadFile
    image_hash: str
    filename: str
    status: UploadStatus | None = None
    message: str | None = None
    dup_of: int | None = None  # index of an earlier item with the same hash

    def fail(self, message: str) -> None:
        self.status = UploadStatus.failed
        self.message = message


def _prepare(
    content: bytes,
    decode: bool,
) -> tuple[Image.Image | None, str | None]:
    """Blocking, runs in DECODE_POOL.

    If `decode` is set, returns a small RGB image ready for CLIP.
    Returns (image, error).

    The SHA-256 is NOT checked against the uploaded bytes: the client
    uploads a downscaled copy but identifies the photo by the hash of the
    ORIGINAL file, so the two intentionally differ. Hashes are namespaced
    per user, so a wrong hash can only affect the sender's own library.
    """
    if not decode:
        return None, None

    try:
        with Image.open(BytesIO(content)) as img:
            if img.width * img.height > MAX_IMAGE_PIXELS:
                logger.debug("Image has too many pixels: %sx%s", img.width, img.height)
                return None, "Image is too large to process"
            # JPEG only: decode at reduced scale. No-op for other formats.
            img.draft("RGB", DRAFT_SIZE)
            img.load()
            rgb = img.convert("RGB")

        width, height = rgb.size
        shortest = min(width, height)

        if shortest > CLIP_INPUT_SIZE:
            scale = CLIP_INPUT_SIZE / shortest
            rgb = rgb.resize(
                (max(1, round(width * scale)), max(1, round(height * scale))),
                Image.Resampling.BICUBIC,
                reducing_gap=2.0,
            )

        return rgb, None
    except Exception:
        logger.debug("Could not decode image", exc_info=True)
        return None, GENERIC_ERROR


async def _process_chunk(
    chunk: list[_Item],
    existing: set[str],
    user_id: str,
) -> None:
    """Run one batch through read -> hash/decode -> CLIP -> Qdrant."""
    loop = asyncio.get_running_loop()

    # 1. Read file bodies (cheap: uploads are already spooled by Starlette).
    ready: list[tuple[_Item, bytes]] = []

    for item in chunk:
        try:
            content = await item.file.read(MAX_FILE_SIZE + 1)
        except Exception:
            logger.exception("Could not read upload %s", item.image_hash)
            item.fail(GENERIC_ERROR)
            continue

        if not content:
            item.fail("File is empty")
        elif len(content) > MAX_FILE_SIZE:
            item.fail("File exceeds the 10 MB limit")
        else:
            ready.append((item, content))

    if not ready:
        return

    # 2. Decode/downscale in parallel. Files that already exist skip
    #    decoding.
    prepared = await asyncio.gather(
        *(
            loop.run_in_executor(
                DECODE_POOL,
                _prepare,
                content,
                item.image_hash not in existing,
            )
            for item, content in ready
        )
    )

    to_encode: list[tuple[_Item, Image.Image]] = []

    for (item, _content), (image, error) in zip(ready, prepared):
        if error is not None:
            item.fail(error)
        elif item.image_hash in existing:
            item.status = UploadStatus.already_existed
        else:
            to_encode.append((item, image))

    del ready  # release the raw file bytes

    if not to_encode:
        return

    # 3. One embedding API request for the whole batch.
    try:
        embeddings = await loop.run_in_executor(
            CLIP_POOL,
            _encode_images,
            [image for _, image in to_encode],
        )
    except Exception:
        logger.exception("Image embedding failed")
        for item, _ in to_encode:
            item.fail(GENERIC_ERROR)
        return
    finally:
        for _, image in to_encode:
            image.close()

    # 4. One Qdrant request for the whole batch.
    try:
        await run_in_threadpool(
            save_image_embeddings_batch,
            user_id,
            [
                (item.image_hash, item.filename, embedding)
                for (item, _), embedding in zip(to_encode, embeddings)
            ],
        )
    except Exception:
        logger.exception("Qdrant batch upsert failed")
        for item, _ in to_encode:
            item.fail(GENERIC_ERROR)
        return

    for item, _ in to_encode:
        item.status = UploadStatus.stored


async def _run_upload(
    files: list[UploadFile],
    hashes: list[str],
    user_id: str,
) -> ImageUploadResponse:
    items: list[_Item] = []
    first_seen: dict[str, int] = {}

    # Cheap validation first, with no file I/O.
    for index, (file, raw_hash) in enumerate(zip(files, hashes)):
        image_hash = raw_hash.strip().lower()
        filename = Path(file.filename or "image").name
        item = _Item(
            index=index,
            file=file,
            image_hash=image_hash,
            filename=filename,
        )

        if Path(filename).suffix.lower() not in ALLOWED_EXTENSIONS:
            item.fail("Unsupported image type")
        elif len(image_hash) != 64 or any(
            c not in HEX_CHARS for c in image_hash
        ):
            item.fail("Invalid SHA-256 hash")
        elif image_hash in first_seen:
            # Same image twice in one request: process it only once.
            item.dup_of = first_seen[image_hash]
        else:
            first_seen[image_hash] = index

        items.append(item)

    try:
        candidates = [
            item for item in items
            if item.status is None and item.dup_of is None
        ]

        # ONE Qdrant lookup for every hash in the request.
        existing: set[str] = set()

        if candidates:
            try:
                existing = await run_in_threadpool(
                    existing_image_hashes,
                    user_id,
                    list({item.image_hash for item in candidates}),
                )
            except Exception:
                logger.exception("Qdrant existence lookup failed")
                for item in candidates:
                    item.fail(GENERIC_ERROR)
                candidates = []

        for start in range(0, len(candidates), CHUNK_SIZE):
            chunk = candidates[start : start + CHUNK_SIZE]

            try:
                await _process_chunk(chunk, existing, user_id)
            except Exception:
                logger.exception("Unexpected error processing upload chunk")

            # Safety net: anything left unresolved counts as failed.
            for item in chunk:
                if item.status is None:
                    item.fail(GENERIC_ERROR)
    finally:
        for file in files:
            await file.close()

    # Duplicates within the request copy the first copy's outcome.
    for item in items:
        if item.dup_of is None:
            continue

        original = items[item.dup_of]

        if original.status == UploadStatus.failed:
            item.fail(original.message or GENERIC_ERROR)
        else:
            item.status = UploadStatus.already_existed

    return ImageUploadResponse(
        results=[
            UploadResult(
                sha256=item.image_hash,
                status=item.status,
                message=item.message,
            )
            for item in items
        ]
    )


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

    if len(files) > MAX_FILES_PER_REQUEST:
        raise HTTPException(
            status_code=413,
            detail=f"At most {MAX_FILES_PER_REQUEST} images per request.",
        )

    # Ensure every image has a corresponding SHA value.
    if len(files) != len(hashes):
        raise HTTPException(
            status_code=400,
            detail="The number of hashes must match the number of images.",
        )

    # Fairness: one user may only have MAX_UPLOADS_PER_USER requests in the
    # pipeline. Checked first, so a greedy user gets 429 and never takes a
    # shared slot away from anybody else.
    if not _user_acquire(user_id):
        for file in files:
            await file.close()
        raise HTTPException(
            status_code=429,
            detail="Too many uploads in progress, retry shortly.",
            headers={"Retry-After": RETRY_AFTER_SECONDS},
        )

    try:
        # Backpressure: if the whole pipeline is full, tell the client to
        # retry shortly instead of piling more work onto the CLIP queue.
        # (No await between this check and the acquire below, so it is
        # race-free.)
        if _upload_slots.locked():
            for file in files:
                await file.close()
            raise HTTPException(
                status_code=503,
                detail="Server is busy, retry shortly.",
                headers={"Retry-After": RETRY_AFTER_SECONDS},
            )

        async with _upload_slots:
            return await _run_upload(files, hashes, user_id)
    finally:
        # Always give the user's slot back: success, error, or the client
        # disconnecting and the request being cancelled.
        _user_release(user_id)


@router.post(
    "/search",
    response_model=ImageSearchResponse,
    summary="Vaku search",
    description=(
        "Searches the signed-in user's uploaded photos by text.\n\n"
        "While we are testing, each user has a daily search limit (`SEARCH_DAILY_LIMIT`, default 5; 0 turns it off). "
        "`quota` in the response shows what is left, and is null when there is no limit. "
        "Searches that fail on the server are not counted."
    ),
    responses={
        400: {"description": "The query is blank."},
        429: {
            "description": "Today's searches are used up.",
            "content": {"application/json": {"example": {
                "detail": "We're in testing, so Vaku Search is limited to 5 searches a day. "
                          "You've used them all for today."
            }}},
        },
    },
)
async def search_images(
    request: ImageSearchRequest,
    current_user: User = Depends(get_current_user),
):
    query = request.query.strip()

    if not query:
        raise HTTPException(
            status_code=400,
            detail="Search query cannot be blank.",
        )

    user_id = str(current_user.id)

    # Counted before the paid embedding call, so a user over the limit costs nothing.
    allowed, day, quota = await run_in_threadpool(search_quota.reserve, user_id)
    if not allowed:
        raise HTTPException(
            status_code=429,
            detail=(
                f"We're in testing, so Vaku Search is limited to {quota['limit']} searches a day. "
                "You've used them all for today."
            ),
        )

    try:
        loop = asyncio.get_running_loop()

        # Same pool as uploads, so the blocking API call stays off the event loop.
        text_embedding = await loop.run_in_executor(
            CLIP_POOL,
            _encode_text,
            query,
        )

        # Qdrant only searches images belonging to this user.
        results = await run_in_threadpool(
            search_user_images,
            user_id=user_id,
            embedding=text_embedding,
            limit=request.limit,
            min_score=settings.SEARCH_MIN_SCORE,
        )

        results.sort(
            key=lambda result: result["score"],
            reverse=True,
        )
    except BaseException:
        # The user got no results, so this one doesn't count. (Not awaited: it must also run on cancellation.)
        search_quota.refund(user_id, day)
        raise

    return ImageSearchResponse(
        query=query,
        results=[ImageSearchResult(**result) for result in results],
        quota=quota,
    )


@router.get(
    "/search/quota",
    response_model=SearchQuotaResponse,
    summary="Get today's Vaku search quota",
    description=(
        "Returns the daily limit, how many searches the signed-in user has left and when the count resets. "
        "Calling this does not use up a search. `quota` is null when the limit is turned off."
    ),
)
def search_quota_status(
    current_user: User = Depends(get_current_user),
):
    return SearchQuotaResponse(quota=search_quota.get_quota(str(current_user.id)))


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

    # One batched lookup instead of one Qdrant call per hash.
    found = await run_in_threadpool(
        existing_image_hashes,
        user_id,
        hashes,
    )

    # Preserve the order the client sent.
    existing = [h for h in hashes if h in found]

    return ImageCheckResponse(existing=existing)