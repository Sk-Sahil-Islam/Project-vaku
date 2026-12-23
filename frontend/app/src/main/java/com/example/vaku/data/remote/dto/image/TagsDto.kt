package com.example.vaku.data.remote.dto.image

import com.google.gson.annotations.SerializedName

/**
 * The tags of ONE photo of the logged-in user. The photo is identified by its SHA-256 (the same value as
 * photo_hash.sha256 on the phone and sha_id in the search results), so tags survive a reinstall and work on a second phone.
 */
data class TagRecordDto(
    @SerializedName("sha_id") val shaId: String,
    /** All tags of the photo. An empty list means "all tags removed" (the server must keep that record). */
    val tags: List<String> = emptyList(),
    /** Set by the server each time the tags change. A higher number is newer. Ignored when sending. */
    val version: Long = 0L,
    /** When sending: keep the server's tags if it already has some for this photo. */
    @SerializedName("only_if_missing") val onlyIfMissing: Boolean = false,
)

/** PUT /images/tags */
data class PutTagsRequest(val items: List<TagRecordDto>)

/** Response of GET and PUT /images/tags. */
data class TagsResponse(
    val items: List<TagRecordDto> = emptyList(),
    /** Server clock, epoch ms. The phone sends it back as ?since= on its next pull. */
    @SerializedName("server_time") val serverTime: Long? = null,
)