package com.example.vaku.data.remote.dto.image

/**
 * Response of the upload route: one entry per file that was sent, in the same order as the request.
 * Replace your old ImageEncodeResponse with this class (or keep its old package and only copy the body).
 * All fields have defaults so Gson never leaves a non-null field as null when the server omits it.
 */
data class ImageEncodeResponse(
    val results: List<ImageResult> = emptyList(),
)

data class ImageResult(
    /** The hash the app sent for this file (echoed back, lowercase hex). The app matches results to photos by this. */
    val sha256: String = "",
    /** "stored" | "already_existed" | "failed" */
    val status: String = "",
    /** Human readable reason, shown to the user when status == "failed". */
    val message: String? = null,
) {
    /** The photo is on the server: newly stored, or the user already had it. */
    val isSuccess: Boolean get() = status == STORED || status == ALREADY_EXISTED

    companion object {
        const val STORED = "stored"
        const val ALREADY_EXISTED = "already_existed"
        const val FAILED = "failed"
    }
}