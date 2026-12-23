from pydantic import BaseModel, Field
from enum import Enum

class UploadStatus(str, Enum):
    stored = "stored"
    already_existed = "already_existed"
    failed = "failed"

class UploadResult(BaseModel):
    sha256: str
    status: UploadStatus
    message: str | None = None


class ImageCheckRequest(BaseModel):
    hashes: list[str] = Field(min_length=1, max_length=1000)


class ImageCheckResponse(BaseModel):
    existing: list[str]


class ImageSearchRequest(BaseModel):
    query: str = Field(min_length=1, max_length=500)
    limit: int = Field(default=5, ge=1, le=50)


class StoredImageResponse(BaseModel):
    image_id: str
    filename: str


class ImageUploadResponse(BaseModel):
    results: list[UploadResult]


class ImageSearchResult(BaseModel):
    sha_id: str
    filename: str | None = None
    score: float


class SearchQuota(BaseModel):
    limit: int = Field(description="Searches allowed per day.", examples=[5])
    remaining: int = Field(description="Searches left today.", examples=[3])
    resets_at: int = Field(description="When the count resets, in epoch milliseconds.", examples=[1798050600000])


class SearchQuotaResponse(BaseModel):
    quota: SearchQuota | None = None  # None = no limit


class ImageSearchResponse(BaseModel):
    query: str
    results: list[ImageSearchResult]
    quota: SearchQuota | None = None


class ImageIdsResponse(BaseModel):
    user_id: str
    image_ids: list[str]
    count: int