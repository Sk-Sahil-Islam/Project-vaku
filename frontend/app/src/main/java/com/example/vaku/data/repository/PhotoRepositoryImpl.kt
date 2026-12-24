package com.example.vaku.data.repository

import com.example.vaku.core.common.Resource
import com.example.vaku.data.remote.VakuApi
import com.example.vaku.data.remote.dto.image.ImageEncodeResponse
import com.example.vaku.data.remote.dto.image.SearchImagesRequest
import com.example.vaku.data.remote.dto.image.SearchImagesResponse
import com.example.vaku.data.remote.dto.image.SearchQuotaResponse
import com.example.vaku.domain.repository.PhotoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MultipartBody
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.HttpException
import java.io.IOException

class PhotoRepositoryImpl(private val api: VakuApi) : PhotoRepository {

    override suspend fun uploadImage(files: List<MultipartBody.Part>): Flow<Resource<ImageEncodeResponse>> = flow {
        emit(Resource.Loading())
        try {
            emit(Resource.Success(api.uploadImages(files = files)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            emit(e.toError("Couldn't add your photos"))
        } catch (e: IOException) {
            // Timeout, connection lost, no network: no answer from the server at all
            emit(Resource.Error(message = e.message ?: "Network error", isNetworkError = true))
        } catch (e: Exception) {
            // For example a response the app can't parse: sending the same request again won't help
            emit(Resource.Error(message = e.message ?: "An unexpected error occurred"))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun searchImages(query: String, limit: Int): Flow<Resource<SearchImagesResponse>> = flow {
        emit(Resource.Loading())
        try {
            emit(Resource.Success(api.searchImages(SearchImagesRequest(query = query, limit = limit))))
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            emit(e.toError("An error occurred during search"))
        } catch (e: IOException) {
            emit(Resource.Error(message = e.message ?: "Network error", isNetworkError = true))
        } catch (e: Exception) {
            emit(Resource.Error(message = e.message ?: "An unexpected error occurred"))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun searchQuota(): SearchQuotaResponse? =
        try {
            api.getSearchQuota()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    override suspend fun deleteMyData(): Resource<Unit> =
        try {
            val response = api.deleteMyData()
            if (!response.isSuccessful) throw HttpException(response)
            Resource.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            e.toError("Couldn't delete your data")
        } catch (e: IOException) {
            Resource.Error(message = "Couldn't reach the server. Check your connection.", isNetworkError = true)
        } catch (e: Exception) {
            Resource.Error(message = "Couldn't delete your data")
        }

    private fun <T> HttpException.toError(default: String): Resource.Error<T> =
        Resource.Error(
            message = serverMessage(default),
            httpCode = code(),
            retryAfterMs = retryAfterMs(),
        )

    /**
     * The server's error text. FastAPI sends {"detail": "..."} (or, for 422, {"detail": [{"msg": ...}]});
     * older endpoints may send {"message": "..."}. Falls back to "HTTP 503 ..." Never throws.
     */
    private fun HttpException.serverMessage(default: String): String {
        val body = runCatching {
            JSONObject(response()?.errorBody()?.string().orEmpty())
        }.getOrNull()

        val fromBody = body?.let { json ->
            when (val detail = json.opt("detail")) {
                is String -> detail
                is JSONArray -> detail.optJSONObject(0)?.optString("msg")
                else -> null
            } ?: json.optString("message")
        }
        return fromBody?.takeIf { it.isNotBlank() } ?: message ?: default
    }

    /** Retry-After in seconds (the form our server sends) -> milliseconds, capped at 60 s. Dates are ignored. */
    private fun HttpException.retryAfterMs(): Long? =
        response()?.headers()?.get("Retry-After")
            ?.trim()
            ?.toLongOrNull()
            ?.times(1_000)
            ?.coerceIn(0L, 60_000L)
}