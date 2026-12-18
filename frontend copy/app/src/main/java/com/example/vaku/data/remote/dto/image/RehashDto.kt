package com.example.vaku.data.remote.dto.image

import com.google.gson.annotations.SerializedName

/**
 * POST /images/rehash: a photo was edited in place on the phone, so its bytes (and SHA-256) changed but its pixels did
 * not. The server moves the stored photo from [oldShaId] to [newShaId], keeping its search embedding and its tags.
 * With old == new and a [filename] it only updates the stored file name.
 */
data class RehashItemDto(
    @SerializedName("old_sha_id") val oldShaId: String,
    @SerializedName("new_sha_id") val newShaId: String,
    val filename: String? = null,
)

data class RehashRequest(val items: List<RehashItemDto>)

/** [status]: "rekeyed", "renamed", "already_done", "not_found" or "invalid". */
data class RehashResultDto(
    @SerializedName("old_sha_id") val oldShaId: String = "",
    @SerializedName("new_sha_id") val newShaId: String = "",
    val status: String = "",
)

data class RehashResponse(val results: List<RehashResultDto> = emptyList())