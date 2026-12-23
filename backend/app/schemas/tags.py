from enum import Enum

from pydantic import BaseModel, Field


# ---------------------------------------------------------------- tags

class TagRecord(BaseModel):
    sha_id: str
    # The raw list is cleaned on the server (trim, dedupe, 40 chars, 100 tags). The cap here only bounds the request.
    tags: list[str] = Field(default_factory=list, max_length=500)
    # Set by the server on every change. Ignored in requests.
    version: int = 0
    # Server time of the last change. Only for app versions that do not read `version`; ignored in requests.
    updated_at: int = 0
    # Do not replace tags the server already has for this photo.
    only_if_missing: bool = False


class PutTagsRequest(BaseModel):
    items: list[TagRecord] = Field(min_length=1, max_length=200)


class RejectedTag(BaseModel):
    sha_id: str
    reason: str


class TagsResponse(BaseModel):
    items: list[TagRecord]
    # Server clock (epoch ms). The phone sends it back as ?since= on its next pull.
    server_time: int
    rejected: list[RejectedTag] = Field(default_factory=list)


# ---------------------------------------------------------------- rehash

class RehashItem(BaseModel):
    old_sha_id: str
    new_sha_id: str
    # Optional new file name to store with the photo. Used alone (old == new) it is a rename.
    filename: str | None = Field(default=None, max_length=255)


class RehashRequest(BaseModel):
    items: list[RehashItem] = Field(min_length=1, max_length=100)


class RehashStatus(str, Enum):
    rekeyed = "rekeyed"            # moved from the old hash to the new one
    renamed = "renamed"            # same hash, file name updated
    already_done = "already_done"  # nothing left to do (e.g. a retry)
    not_found = "not_found"        # the user has no such photo
    invalid = "invalid"            # not a SHA-256


class RehashResult(BaseModel):
    old_sha_id: str
    new_sha_id: str
    status: RehashStatus


class RehashResponse(BaseModel):
    results: list[RehashResult]