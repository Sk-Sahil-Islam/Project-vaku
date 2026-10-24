from uuid import NAMESPACE_URL, uuid5

from qdrant_client import QdrantClient, models

from app.core.config import settings

VECTOR_SIZE = 512

client = QdrantClient(
    url=settings.QDRANT_URL,
    api_key=settings.QDRANT_API_KEY,
)

COLLECTION_NAME = settings.QDRANT_COLLECTION


def ensure_collection() -> None:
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


def make_point_id(user_id: str, sha256: str) -> str:
    # Qdrant point IDs must be a UUID or unsigned int, so derive a stable UUID.
    # Same user + same hash -> same point; different users never collide.
    return str(uuid5(NAMESPACE_URL, f"{user_id}:{sha256}"))


def image_exists(user_id: str, sha256: str) -> bool:
    points = client.retrieve(
        collection_name=COLLECTION_NAME,
        ids=[make_point_id(user_id, sha256)],
        with_payload=False,
        with_vectors=False,
    )
    return len(points) > 0


def existing_image_hashes(
    user_id: str,
    sha256_hashes: list[str],
    chunk_size: int = 500,
) -> set[str]:
    """Return the subset of sha256_hashes already stored for this user.

    Uses one batched `retrieve` per chunk instead of one call per hash.
    """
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


def save_image_embedding(
    sha_id: str,  
    user_id: str,
    embedding: list[float],
    filename: str,
) -> None:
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
        ],
        wait=True,
    )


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
) -> list[dict]:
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


# Initialize the collection when the service module is loaded.
ensure_collection()