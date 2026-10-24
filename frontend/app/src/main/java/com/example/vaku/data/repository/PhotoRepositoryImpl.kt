package com.example.vaku.data.repository

import com.example.vaku.common.Resource
import com.example.vaku.data.remote.VakuApi
import com.example.vaku.data.remote.dto.image.ImageEncodeResponse
import com.example.vaku.data.remote.dto.image.SearchImagesRequest
import com.example.vaku.data.remote.dto.image.SearchImagesResponse
import com.example.vaku.domain.repository.PhotoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MultipartBody
import org.json.JSONObject
import retrofit2.HttpException

class PhotoRepositoryImpl(private val api: VakuApi) : PhotoRepository {

    override suspend fun uploadImage(files: List<MultipartBody.Part>): Flow<Resource<ImageEncodeResponse>> = flow {
        emit(Resource.Loading())
        try {
            emit(Resource.Success(api.uploadImages(files = files)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            emit(Resource.Error(message = e.serverMessage("An error occurred during image upload")))
        } catch (e: Exception) {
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
            emit(Resource.Error(message = e.serverMessage("An error occurred during search")))
        } catch (e: Exception) {
            emit(Resource.Error(message = e.message ?: "An unexpected error occurred"))
        }
    }.flowOn(Dispatchers.IO)

    /** The server's "message" field if the error body is JSON with one. Never throws. */
    private fun HttpException.serverMessage(default: String): String {
        val fromBody = runCatching {
            JSONObject(response()?.errorBody()?.string().orEmpty()).optString("message")
        }.getOrNull()
        return fromBody?.takeIf { it.isNotBlank() } ?: message ?: default
    }
}