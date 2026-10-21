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


def save_image_embedding(
    image_id: str,  # the SHA-256 hash
    user_id: str,
    embedding: list[float],
    filename: str,
    image_path: str,
) -> None:
    client.upsert(
        collection_name=COLLECTION_NAME,
        points=[
            models.PointStruct(
                id=make_point_id(user_id, image_id),
                vector=embedding,
                payload={
                    "image_id": image_id,
                    "user_id": str(user_id),
                    "filename": filename,
                    "image_path": image_path,
                },
            )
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
                "image_id": payload.get("image_id", str(point.id)),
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
            with_payload=["image_id"],
            with_vectors=False,
        )

        for point in points:
            payload = point.payload or {}
            image_ids.append(payload.get("image_id", str(point.id)))

        if next_offset is None:
            break

        offset = next_offset

    return image_ids


# Initialize the collection when the service module is loaded.
ensure_collection()