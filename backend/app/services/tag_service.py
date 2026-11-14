"""Database side of photo tags: save with "newest edit wins", read, and move a record to a new hash."""
from sqlalchemy.orm import Session

from app.models.image_tag import ImageTag
from app.schemas.tags import RejectedTag, TagRecord
from app.services.tag_rules import (
    SINCE_LOOKBACK_MS,
    clamp_updated_at,
    clean_tags,
    incoming_wins,
    normalize_sha,
)


def put_tags(
    db: Session,
    user_id: str,
    items: list[TagRecord],
    owned: set[str],
    now_ms: int,
) -> tuple[list[ImageTag], list[RejectedTag]]:
    """Save tags. Returns the final stored state of every accepted photo and the rejected ones.

    `owned` = the sha ids (normalised) that really are photos of this user.
    Does NOT commit.
    """
    rejected: list[RejectedTag] = []
    wanted: dict[str, TagRecord] = {}

    for item in items:
        sha = normalize_sha(item.sha_id)
        if sha is None:
            rejected.append(RejectedTag(sha_id=item.sha_id, reason="invalid_sha"))
            continue
        if sha not in owned:
            rejected.append(RejectedTag(sha_id=item.sha_id, reason="unknown_image"))
            continue
        # The same photo twice in one request: the newest edit counts
        current = wanted.get(sha)
        if current is None or item.updated_at > current.updated_at:
            wanted[sha] = item

    if not wanted:
        return [], rejected

    stored = {
        row.sha_id: row
        for row in db.query(ImageTag)
        .filter(ImageTag.user_id == user_id, ImageTag.sha_id.in_(list(wanted)))
        .all()
    }

    result: list[ImageTag] = []
    for sha, item in wanted.items():
        row = stored.get(sha)
        updated_at = clamp_updated_at(item.updated_at, now_ms)
        if row is None:
            row = ImageTag(
                user_id=user_id,
                sha_id=sha,
                tags=clean_tags(item.tags),
                updated_at=updated_at,
                modified_at=now_ms,
            )
            db.add(row)
        elif incoming_wins(updated_at, row.updated_at):
            row.tags = clean_tags(item.tags)
            row.updated_at = updated_at
            row.modified_at = now_ms
        result.append(row)

    return result, rejected


def get_tags(db: Session, user_id: str, since_ms: int | None) -> list[ImageTag]:
    query = db.query(ImageTag).filter(ImageTag.user_id == user_id)
    if since_ms is not None:
        query = query.filter(ImageTag.modified_at > max(0, since_ms - SINCE_LOOKBACK_MS))
    return query.order_by(ImageTag.modified_at).all()


def move_tag_record(db: Session, user_id: str, old_sha: str, new_sha: str, now_ms: int) -> None:
    """The photo got a new hash: its tags follow. If the new hash already has a record, the newest edit wins.

    Does NOT commit.
    """
    if old_sha == new_sha:
        return
    old = db.get(ImageTag, (user_id, old_sha))
    if old is None:
        return
    new = db.get(ImageTag, (user_id, new_sha))
    if new is None:
        db.add(
            ImageTag(
                user_id=user_id,
                sha_id=new_sha,
                tags=list(old.tags or []),
                updated_at=old.updated_at,
                modified_at=now_ms,
            )
        )
    elif incoming_wins(old.updated_at, new.updated_at):
        new.tags = list(old.tags or [])
        new.updated_at = old.updated_at
        new.modified_at = now_ms
    db.delete(old)