import asyncio
from contextlib import asynccontextmanager, suppress

from fastapi import FastAPI

from app.api.auth import router as auth_router
from app.api.image_meta import router as image_meta_router
from app.api.images import router as images_router
from app.db.database import Base, engine
from app.services.token_cleanup import refresh_token_cleanup_loop

# Import models so SQLAlchemy registers their tables.
from app.models.user import User  # noqa: F401
from app.models.refresh_token import RefreshToken  # noqa: F401
from app.models.image_tag import ImageTag  # noqa: F401


@asynccontextmanager
async def lifespan(app: FastAPI):
    # Convenient for local development.
    # Use Alembic migrations in production.
    Base.metadata.create_all(bind=engine)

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
app.include_router(images_router)
app.include_router(image_meta_router)


@app.get("/")
def root():
    return {"message": "Project-vaku API is running"}


@app.get("/health")
def health():
    return {"status": "ok"}