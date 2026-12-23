from uuid import NAMESPACE_URL, uuid5

from qdrant_client import QdrantClient, models

from app.core.config import settings

VECTOR_SIZE = settings.EMBEDDING_DIMENSIONS

client = QdrantClient(
    url=settings.QDRANT_URL,
    api_key=settings.QDRANT_API_KEY,
    prefer_grpc=True,
    timeout=10
)

COLLECTION_NAME = settings.QDRANT_COLLECTION


_ensured = False


def ensure_collection() -> None:
    global _ensured
    if not client.collection_exists(COLLECTION_NAME):
        client.create_collection(
            collection_name=COLLECTION_NAME,
            vectors_config=models.VectorParams(
                size=VECTOR_SIZE,
                distance=models.Distance.COSINE,
            ),
        )

    # Create this index even if the collection already existed.
    client.create_payload_index(
        collection_name=COLLECTION_NAME,
        field_name="user_id",
        field_schema=models.PayloadSchemaType.KEYWORD,
    )
    _ensured = True


def _ensure_ready() -> None:
    """Qdrant may have been unreachable at startup: try again on first real use instead of failing forever."""
    if not _ensured:
        ensure_collection()


def make_point_id(user_id: str, sha256: str) -> str:
    # Qdrant point IDs must be a UUID or unsigned int, so derive a stable UUID.
    # Same user + same hash -> same point; different users never collide.
    return str(uuid5(NAMESPACE_URL, f"{user_id}:{sha256}"))


def existing_image_hashes(
    user_id: str,
    sha256_hashes: list[str],
    chunk_size: int = 500,
) -> set[str]:
    """Return the subset of sha256_hashes already stored for this user.

    Uses one batched `retrieve` per chunk instead of one call per hash.
    """
    _ensure_ready()
    id_to_hash = {make_point_id(user_id, h): h for h in sha256_hashes}
    point_ids = list(id_to_hash)
    found: set[str] = set()

    for i in range(0, len(point_ids), chunk_size):
        chunk = point_ids[i : i + chunk_size]
        points = client.retrieve(
            collection_name=COLLECTION_NAME,
            ids=chunk,
            with_payload=False,
            with_vectors=False,
        )
        for point in points:
            image_hash = id_to_hash.get(str(point.id))
            if image_hash is not None:
                found.add(image_hash)

    return found


def save_image_embeddings_batch(
    user_id: str,
    items: list[tuple[str, str, list[float]]],
) -> None:
    """Upsert many images in a single Qdrant request.

    `items` is a list of (sha256, filename, embedding). One round trip
    instead of one per image.
    """
    if not items:
        return
    _ensure_ready()

    client.upsert(
        collection_name=COLLECTION_NAME,
        points=[
            models.PointStruct(
                id=make_point_id(user_id, sha_id),
                vector=embedding,
                payload={
                    "sha_id": sha_id,
                    "user_id": str(user_id),
                    "filename": filename,
                },
            )
            for sha_id, filename, embedding in items
        ],
        wait=True,
    )


def search_user_images(
    user_id: str,
    embedding: list[float],
    limit: int = 5,
    min_score: float | None = None,
) -> list[dict]:
    """Best matches of this user's photos. `min_score` (cosine similarity) drops photos that don't really match,
    so a nonsense query returns nothing instead of `limit` random photos."""
    _ensure_ready()
    response = client.query_points(
        collection_name=COLLECTION_NAME,
        query=embedding,
        query_filter=models.Filter(
            must=[
                models.FieldCondition(
                    key="user_id",
                    match=models.MatchValue(value=str(user_id)),
                )
            ]
        ),
        limit=limit,
        score_threshold=min_score if min_score and min_score > 0 else None,
        with_payload=True,
    )

    results = []

    for point in response.points:
        payload = point.payload or {}
        results.append(
            {
                "sha_id": payload.get("sha_id", str(point.id)),
                "filename": payload.get("filename"),
                "score": point.score,
            }
        )

    return results


def get_all_user_image_ids(user_id: str) -> list[str]:
    _ensure_ready()
    image_ids = []
    offset = None

    while True:
        points, next_offset = client.scroll(
            collection_name=COLLECTION_NAME,
            scroll_filter=models.Filter(
                must=[
                    models.FieldCondition(
                        key="user_id",
                        match=models.MatchValue(value=str(user_id)),
                    )
                ]
            ),
            limit=256,
            offset=offset,
            with_payload=["sha_id"],
            with_vectors=False,
        )

        for point in points:
            payload = point.payload or {}
            image_ids.append(payload.get("sha_id", str(point.id)))

        if next_offset is None:
            break

        offset = next_offset

    return image_ids


def rekey_images(
    user_id: str,
    items: list[tuple[str, str, str | None]],
) -> list[str]:
    """Give photos a new hash, keeping their embedding.

    `items` = (old_sha, new_sha, filename or None). Returns one status per item:
    "rekeyed", "renamed", "already_done" or "not_found".

    Why this exists: the app can edit a photo in place (remove metadata, add a location). The bytes, and so the SHA-256,
    change, but the pixels do not, so the CLIP embedding is still right. The point id is derived from the hash, so
    "changing the hash" means: write the same vector under the new id, then delete the old point. Writing first and
    deleting last means a crash in between can never lose the photo, and a retry finishes the job.
    """
    _ensure_ready()
    ids: set[str] = set()
    for old, new, _ in items:
        ids.add(make_point_id(user_id, old))
        ids.add(make_point_id(user_id, new))

    found = {
        str(p.id): p
        for p in client.retrieve(
            collection_name=COLLECTION_NAME,
            ids=list(ids),
            with_payload=True,
            with_vectors=True,
        )
    }

    upserts: list[models.PointStruct] = []
    renames: dict[str, str] = {}
    deletes: list[str] = []
    planned_new: set[str] = set()
    statuses: list[str] = []

    for old, new, filename in items:
        old_id = make_point_id(user_id, old)
        new_id = make_point_id(user_id, new)
        old_point = found.get(old_id)
        new_exists = new_id in found or new_id in planned_new

        if old == new:
            if old_point is None:
                statuses.append("not_found")
            elif filename:
                renames[old_id] = filename
                statuses.append("renamed")
            else:
                statuses.append("already_done")
            continue

        if old_point is None:
            statuses.append("already_done" if new_exists else "not_found")
            continue

        if not new_exists:
            payload = dict(old_point.payload or {})
            upserts.append(
                models.PointStruct(
                    id=new_id,
                    vector=old_point.vector,
                    payload={
                        "sha_id": new,
                        "user_id": str(user_id),
                        "filename": filename or payload.get("filename"),
                    },
                )
            )
            planned_new.add(new_id)
        elif filename and new_id in found:
            renames[new_id] = filename

        deletes.append(old_id)
        statuses.append("rekeyed")

    if upserts:
        client.upsert(collection_name=COLLECTION_NAME, points=upserts, wait=True)
    for point_id, filename in renames.items():
        client.set_payload(
            collection_name=COLLECTION_NAME,
            payload={"filename": filename},
            points=[point_id],
            wait=True,
        )
    if deletes:
        client.delete(
            collection_name=COLLECTION_NAME,
            points_selector=models.PointIdsList(points=deletes),
            wait=True,
        )

    return statuses

def delete_user_images(user_id: str) -> None:
    """Delete every point (embedding, hash, file name) stored for this user. Safe to repeat."""
    _ensure_ready()
    client.delete(
        collection_name=COLLECTION_NAME,
        points_selector=models.FilterSelector(
            filter=models.Filter(
                must=[
                    models.FieldCondition(
                        key="user_id",
                        match=models.MatchValue(value=str(user_id)),
                    )
                ]
            )
        ),
        wait=True,
    )
