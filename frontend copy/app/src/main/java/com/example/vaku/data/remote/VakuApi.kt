package com.example.vaku.data.remote

import com.example.vaku.data.remote.dto.image.CheckImagesRequest
import com.example.vaku.data.remote.dto.image.CheckImagesResponse
import com.example.vaku.data.remote.dto.image.ImageEncodeResponse
import com.example.vaku.data.remote.dto.image.SearchImagesRequest
import com.example.vaku.data.remote.dto.image.SearchImagesResponse
import okhttp3.MultipartBody
import retrofit2.http.Body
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

    @POST("images/check")
    suspend fun checkImages(@Body request: CheckImagesRequest): CheckImagesResponse

    @POST("images/search")
    suspend fun searchImages(@Body request: SearchImagesRequest): SearchImagesResponse
}