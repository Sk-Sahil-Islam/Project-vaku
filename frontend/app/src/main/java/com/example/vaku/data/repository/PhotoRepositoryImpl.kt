package com.example.vaku.data.repository

import com.example.vaku.common.Resource
import com.example.vaku.data.remote.VakuApi
import com.example.vaku.data.remote.dto.ImageEncodeResponse
import com.example.vaku.domain.repository.PhotoRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MultipartBody
import org.json.JSONObject
import retrofit2.HttpException

class PhotoRepositoryImpl(private val api: VakuApi): PhotoRepository {
    override suspend fun uploadImage(files: List<MultipartBody.Part>): Flow<Resource<ImageEncodeResponse>> = flow {
        emit(Resource.Loading())
        try {
            val response = api.uploadImages(files = files)
            emit(Resource.Success(response))
        } catch (e: HttpException) {
            val errorBody = e.response()?.errorBody()?.string()
            val json = errorBody?.let { JSONObject(it) }
            val errorMessage =
                json?.getString("message") ?: e.message ?: "An error occurred during image upload"
            emit(Resource.Error(message = errorMessage))
        } catch (e: Exception) {
            emit(Resource.Error(message = e.message ?: "An unexpected error occurred"))
        }
    }.flowOn(Dispatchers.IO)

}