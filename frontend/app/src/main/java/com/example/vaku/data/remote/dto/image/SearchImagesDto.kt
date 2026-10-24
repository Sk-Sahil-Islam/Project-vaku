package com.example.vaku.data.remote.dto.image

import com.google.gson.annotations.SerializedName

/** POST /images/search */
data class SearchImagesRequest(
    val query: String,
    val limit: Int,
)

data class SearchImagesResponse(
    val query: String? = null,
    val results: List<SearchResultDto>? = null,
)

data class SearchResultDto(
    /** SHA-256 of the photo. Same value as photo_hash.sha256 on the phone. */
    @SerializedName("sha_id") val shaId: String? = null,
    val filename: String? = null,
    val score: Double = 0.0,
)