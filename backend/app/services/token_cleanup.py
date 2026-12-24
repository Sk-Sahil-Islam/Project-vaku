import asyncio
import logging
from datetime import datetime, timedelta, timezone

from fastapi.concurrency import run_in_threadpool

from app.db.database import SessionLocal
from app.models.email_verification import EmailVerificationCode
from app.models.password_reset import PasswordResetCode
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


def purge_old_password_reset_codes() -> int:
    """Delete reset codes that expired more than a day ago. Newer ones stay: the resend cooldown looks at them."""
    db = SessionLocal()
    try:
        cutoff = datetime.now(timezone.utc) - timedelta(days=1)
        deleted = (
            db.query(PasswordResetCode)
            .filter(PasswordResetCode.expires_at < cutoff)
            .delete(synchronize_session=False)
        )
        db.commit()
        return deleted
    except Exception:
        db.rollback()
        raise
    finally:
        db.close()


def purge_old_email_verification_codes() -> int:
    """Delete sign-up codes that expired more than a day ago."""
    db = SessionLocal()
    try:
        cutoff = datetime.now(timezone.utc) - timedelta(days=1)
        deleted = (
            db.query(EmailVerificationCode)
            .filter(EmailVerificationCode.expires_at < cutoff)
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
            old_codes = await run_in_threadpool(purge_old_password_reset_codes)
            if old_codes:
                logger.info("Purged %d old password reset codes", old_codes)
            await run_in_threadpool(purge_old_email_verification_codes)
        except asyncio.CancelledError:
            raise
        except Exception:
            logger.exception("Refresh token cleanup failed")

        await asyncio.sleep(interval)