import asyncio
import logging
from contextlib import asynccontextmanager, suppress

from fastapi import FastAPI
from fastapi.concurrency import run_in_threadpool

from app.api.auth import router as auth_router
from app.api.image_meta import router as image_meta_router
from app.api.images import MAX_FILE_SIZE, MAX_FILES_PER_REQUEST, router as images_router
from app.core.upload_limit import UploadSizeLimitMiddleware
from app.db.database import Base, engine
from app.services.clip_service import get_clip_service
from app.services.qdrant_service import ensure_collection
from app.services.token_cleanup import refresh_token_cleanup_loop

# Import models so SQLAlchemy registers their tables.
from app.models.user import User  # noqa: F401
from app.models.refresh_token import RefreshToken  # noqa: F401
from app.models.image_tag import ImageTag  # noqa: F401


logger = logging.getLogger(__name__)


@asynccontextmanager
async def lifespan(app: FastAPI):
    # Convenient for local development.
    # Use Alembic migrations in production.
    Base.metadata.create_all(bind=engine)

    # Qdrant being down must not stop the server from starting (login, tags, ... don't need it). The collection is
    # created now if possible, otherwise on the first request that needs it.
    try:
        await run_in_threadpool(ensure_collection)
    except Exception:
        logger.exception("Qdrant is not reachable yet; the collection will be created on first use")

    # Load the CLIP model now so the first upload / search doesn't pay for it.
    await run_in_threadpool(get_clip_service)

    # Periodically delete expired refresh tokens.
    cleanup_task = asyncio.create_task(refresh_token_cleanup_loop())

    try:
        yield
    finally:
        cleanup_task.cancel()
        with suppress(asyncio.CancelledError):
            await cleanup_task


app = FastAPI(
    title="Project-vaku API",
    version="1.0.0",
    lifespan=lifespan,
)

app.include_router(auth_router)
# A full request (16 images of 10 MB) plus a little for the form fields; anything bigger is refused unread
app.add_middleware(UploadSizeLimitMiddleware, max_bytes=MAX_FILES_PER_REQUEST * MAX_FILE_SIZE + 1024 * 1024)
app.include_router(images_router)
app.include_router(image_meta_router)


@app.get("/")
def root():
    return {"message": "Project-vaku API is running"}


@app.get("/health")
def health():
    return {"status": "ok"}