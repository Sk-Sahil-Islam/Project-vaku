"""Daily Vaku search limit for the testing phase.

The counts live in the database, so they survive a restart and are shared by all server processes.
A search is reserved BEFORE it runs, so parallel requests cannot get past the limit, and given back if it fails.
"""
from datetime import datetime, timedelta, timezone

from sqlalchemy import select, update
from sqlalchemy.exc import IntegrityError

from app.core.config import settings
from app.db.database import SessionLocal
from app.models.search_usage import SearchUsage


def _now() -> datetime:
    offset = timedelta(minutes=settings.SEARCH_LIMIT_UTC_OFFSET_MINUTES)
    return datetime.now(timezone(offset))


def _today() -> str:
    return _now().date().isoformat()


def _quota(used: int) -> dict:
    limit = settings.SEARCH_DAILY_LIMIT
    midnight = _now().replace(hour=0, minute=0, second=0, microsecond=0) + timedelta(days=1)
    return {
        "limit": limit,
        "remaining": max(0, limit - used),
        "resets_at": int(midnight.timestamp() * 1000),
    }


def get_quota(user_id: str) -> dict | None:
    """Today's quota, or None if the limit is switched off."""
    if settings.SEARCH_DAILY_LIMIT <= 0:
        return None
    with SessionLocal() as db:
        row = db.get(SearchUsage, (user_id, _today()))
        return _quota(row.count if row else 0)


def reserve(user_id: str) -> tuple[bool, str, dict | None]:
    """Count one search. Returns (allowed, day it was counted on, quota after it)."""
    day = _today()
    limit = settings.SEARCH_DAILY_LIMIT
    if limit <= 0:
        return True, day, None

    mine = (SearchUsage.user_id == user_id, SearchUsage.day == day)

    with SessionLocal() as db:
        for _ in range(2):
            # One statement checks and increments, so two requests cannot both take the last search.
            changed = db.execute(
                update(SearchUsage)
                .where(*mine, SearchUsage.count < limit)
                .values(count=SearchUsage.count + 1)
            ).rowcount
            if changed:
                used = db.scalar(select(SearchUsage.count).where(*mine))
                db.commit()
                return True, day, _quota(used)

            if db.scalar(select(SearchUsage.count).where(*mine)) is not None:
                break  # the row exists and is full

            try:
                db.add(SearchUsage(user_id=user_id, day=day, count=1))
                db.commit()
                return True, day, _quota(1)
            except IntegrityError:
                db.rollback()  # another request created today's row first: go round again

    return False, day, _quota(limit)


def refund(user_id: str, day: str) -> None:
    """Give back a search that failed on our side."""
    if settings.SEARCH_DAILY_LIMIT <= 0:
        return
    with SessionLocal() as db:
        db.execute(
            update(SearchUsage)
            .where(SearchUsage.user_id == user_id, SearchUsage.day == day, SearchUsage.count > 0)
            .values(count=SearchUsage.count - 1)
        )
        db.commit()