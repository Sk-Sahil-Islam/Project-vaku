"""Tags and hash updates for photos.

  GET  /images/tags     tags of the user's photos (for syncing to a new phone)
  PUT  /images/tags     save tags, the last save wins (the server numbers the versions)
  POST /images/rehash   a photo was edited in place on the phone: give it its new hash (and optionally a new name)
  DELETE /images/data   permanently delete everything saved for the user's photos (the account stays)

The Qdrant calls are wrapped in tiny functions that import lazily: importing qdrant_service connects to Qdrant, and
the tests replace these two wrappers instead.
"""
import logging
import time

from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.db.database import get_db
from app.models.image_tag import ImageTag
from app.models.user import User
from app.schemas.tags import (
    PutTagsRequest,
    RehashRequest,
    RehashResponse,
    RehashResult,
    RehashStatus,
    TagRecord,
    TagsResponse,
)
from app.services import tag_service
from app.services.tag_rules import clean_filename, normalize_sha

logger = logging.getLogger(__name__)

router = APIRouter(prefix="/images", tags=["images"])


def _existing_hashes(user_id: str, hashes: list[str]) -> set[str]:
    from app.services.qdrant_service import existing_image_hashes

    return existing_image_hashes(user_id, hashes)


def _rekey(user_id: str, items: list[tuple[str, str, str | None]]) -> list[str]:
    from app.services.qdrant_service import rekey_images

    return rekey_images(user_id, items)


def _delete_vectors(user_id: str) -> None:
    from app.services.qdrant_service import delete_user_images

    delete_user_images(user_id)


def _upload_in_progress(user_id: str) -> bool:
    from app.api.images import _user_active

    return user_id in _user_active


def delete_vectors_or_fail(user_id: str) -> None:
    """Shared by "delete my data" and "delete account". Raises 409 or 503 and leaves everything else untouched."""
    # An upload that is still being processed would save its photos again after the delete
    if _upload_in_progress(user_id):
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Photos are still uploading. Try again in a moment.",
        )

    # Qdrant first: if it fails nothing else is deleted, and the user can simply try again
    try:
        _delete_vectors(user_id)
    except Exception:
        logger.exception("Could not delete the user's data from Qdrant")
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Couldn't delete your data. Please try again.",
        )


def _now_ms() -> int:
    return int(time.time() * 1000)


def _to_record(row) -> TagRecord:
    return TagRecord(sha_id=row.sha_id, tags=list(row.tags or []), version=row.modified_at, updated_at=row.updated_at)


@router.get("/tags", response_model=TagsResponse)
def get_tags(
    since: int | None = Query(default=None, ge=0),
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    now = _now_ms()
    rows = tag_service.get_tags(db, user.id, since)
    return TagsResponse(items=[_to_record(r) for r in rows], server_time=now)


@router.put("/tags", response_model=TagsResponse)
def put_tags(
    body: PutTagsRequest,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    now = _now_ms()
    shas = [s for s in (normalize_sha(i.sha_id) for i in body.items) if s]
    owned = _existing_hashes(user.id, list(set(shas))) if shas else set()

    # Two phones saving tags for the same new photo at the same moment both see "no row yet" and both insert: the
    # loser hits the primary key. Retrying once makes it see the winner's row and update it.
    for attempt in range(2):
        try:
            rows, rejected = tag_service.put_tags(db, user.id, body.items, owned, now)
            db.commit()
            break
        except IntegrityError:
            db.rollback()
            if attempt == 1:
                raise

    return TagsResponse(items=[_to_record(r) for r in rows], server_time=now, rejected=rejected)


@router.post("/rehash", response_model=RehashResponse)
def rehash(
    body: RehashRequest,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    now = _now_ms()
    results: list[RehashResult | None] = [None] * len(body.items)
    valid: list[tuple[int, str, str, str | None]] = []

    for index, item in enumerate(body.items):
        old, new = normalize_sha(item.old_sha_id), normalize_sha(item.new_sha_id)
        if old is None or new is None:
            results[index] = RehashResult(
                old_sha_id=item.old_sha_id, new_sha_id=item.new_sha_id, status=RehashStatus.invalid
            )
        else:
            valid.append((index, old, new, clean_filename(item.filename)))

    if valid:
        statuses = _rekey(user.id, [(old, new, name) for _, old, new, name in valid])
        for (index, old, new, _), status in zip(valid, statuses):
            results[index] = RehashResult(old_sha_id=old, new_sha_id=new, status=RehashStatus(status))
            # The tags follow the photo (also on a retry that finds the move already done)
            if status in ("rekeyed", "already_done"):
                tag_service.move_tag_record(db, user.id, old, new, now)
        db.commit()

    return RehashResponse(results=[r for r in results if r is not None])

@router.delete(
    "/data",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Delete my data",
    description=(
        "Permanently deletes everything saved for the signed-in user's photos: search embeddings, hashes, file names "
        "and synced tags. **This cannot be undone.**\n\n"
        "The account, the login and today's search count are kept. Safe to call again."
    ),
    response_description="The data was deleted. No body.",
    responses={
        401: {"description": "Missing, invalid or expired access token."},
        409: {
            "description": "Photos are still uploading. Try again shortly.",
            "content": {"application/json": {"example": {
                "detail": "Photos are still uploading. Try again in a moment."
            }}},
        },
        503: {
            "description": "The data could not be deleted. Try again.",
            "content": {"application/json": {"example": {
                "detail": "Couldn't delete your data. Please try again."
            }}},
        },
    },
)
def delete_my_data(
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    # Today's search count is kept on purpose: deleting must not reset the limit
    delete_vectors_or_fail(user.id)

    db.query(ImageTag).filter(ImageTag.user_id == user.id).delete(synchronize_session=False)
    db.commit()