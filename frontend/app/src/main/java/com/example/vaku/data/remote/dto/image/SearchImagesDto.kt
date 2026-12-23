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
    /** Testing-phase daily limit. Null when the server has no limit. */
    @SerializedName("quota") val quota: SearchQuotaDto? = null,
)

data class SearchQuotaDto(
    @SerializedName("limit") val limit: Int = 0,
    @SerializedName("remaining") val remaining: Int = 0,
    /** When the count starts again, epoch ms. */
    @SerializedName("resets_at") val resetsAt: Long = 0,
)

/** GET /images/search/quota */
data class SearchQuotaResponse(
    @SerializedName("quota") val quota: SearchQuotaDto? = null,
)

data class SearchResultDto(
    /** SHA-256 of the photo. Same value as photo_hash.sha256 on the phone. */
    @SerializedName("sha_id") val shaId: String? = null,
    val filename: String? = null,
    val score: Double = 0.0,
)