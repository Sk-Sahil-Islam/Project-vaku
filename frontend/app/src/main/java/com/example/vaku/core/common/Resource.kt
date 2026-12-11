package com.example.vaku.core.common

sealed class Resource<T>(val data: T? = null, val message: String? = null) {
    class Success<T>(data: T) : Resource<T>(data)

    /**
     * @param httpCode        HTTP status of the answer, or null if there was no answer from the server.
     * @param retryAfterMs    The server's Retry-After header in milliseconds (capped at 60 s), if it sent one.
     * @param isNetworkError  The request never got an answer (timeout, connection lost, no network...).
     *
     * All three have defaults, so existing `Resource.Error(message = ...)` calls keep working.
     */
    class Error<T>(
        message: String,
        data: T? = null,
        val httpCode: Int? = null,
        val retryAfterMs: Long? = null,
        val isNetworkError: Boolean = false,
    ) : Resource<T>(data, message) {

        /**
         * True when sending the SAME request again can succeed: the network failed, or the server said
         * "try again" (408 timeout, 429 too many requests, 500/502/503/504). Everything else (400, 401, 403,
         * 404, 413, 422 ...) is permanent for this request.
         */
        val isRetryable: Boolean
            get() = isNetworkError || httpCode in RETRYABLE_HTTP_CODES

        private companion object {
            val RETRYABLE_HTTP_CODES = setOf(408, 429, 500, 502, 503, 504)
        }
    }

    class Loading<T> : Resource<T>()
}