package com.example.vaku.data.remote

import com.example.vaku.data.remote.dto.ImageEncodeResponse
import okhttp3.MultipartBody
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

interface VakuApi {

    @Multipart
    @POST("/images/upload")
    suspend fun uploadImages(
        // 'images' key matches the one expected by the server.
        @Part files: List<MultipartBody.Part>
    ): ImageEncodeResponse
}