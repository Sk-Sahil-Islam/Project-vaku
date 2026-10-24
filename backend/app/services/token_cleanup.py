import asyncio
import logging
from datetime import datetime, timezone

from fastapi.concurrency import run_in_threadpool

from app.db.database import SessionLocal
from app.models.refresh_token import RefreshToken

logger = logging.getLogger(__name__)

CLEANUP_INTERVAL_SECONDS = 60 * 60  # hourly


def purge_expired_refresh_tokens() -> int:
    """Delete refresh tokens past their expiry. Returns rows deleted.

    Revoked-but-unexpired tokens are deliberately kept: they are what lets
    /auth/refresh recognise a replayed token. Once a token has expired its
    JWT is rejected anyway, so the row is no longer needed.
    """
    db = SessionLocal()
    try:
        deleted = (
            db.query(RefreshToken)
            .filter(RefreshToken.expires_at < datetime.now(timezone.utc))
            .delete(synchronize_session=False)
        )
        db.commit()
        return deleted
    except Exception:
        db.rollback()
        raise
    finally:
        db.close()


async def refresh_token_cleanup_loop(
    interval: int = CLEANUP_INTERVAL_SECONDS,
) -> None:
    while True:
        try:
            deleted = await run_in_threadpool(purge_expired_refresh_tokens)
            if deleted:
                logger.info("Purged %d expired refresh tokens", deleted)
        except asyncio.CancelledError:
            raise
        except Exception:
            logger.exception("Refresh token cleanup failed")

        await asyncio.sleep(interval)