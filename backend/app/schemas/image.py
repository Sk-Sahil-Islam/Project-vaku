from pydantic import BaseModel, Field


class ImageSearchRequest(BaseModel):
    query: str = Field(min_length=1, max_length=500)
    limit: int = Field(default=5, ge=1, le=50)


class StoredImageResponse(BaseModel):
    image_id: str
    filename: str


class ImageUploadResponse(BaseModel):
    uploaded: list[StoredImageResponse]
    count: int


class ImageSearchResult(BaseModel):
    image_id: str
    filename: str | None = None
    score: float


class ImageSearchResponse(BaseModel):
    query: str
    results: list[ImageSearchResult]


class ImageIdsResponse(BaseModel):
    user_id: str
    image_ids: list[str]
    count: int
