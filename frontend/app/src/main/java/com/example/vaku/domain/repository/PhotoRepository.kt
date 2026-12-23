package com.example.vaku.domain.repository

import com.example.vaku.core.common.Resource
import com.example.vaku.data.remote.dto.image.ImageEncodeResponse
import com.example.vaku.data.remote.dto.image.SearchImagesResponse
import com.example.vaku.data.remote.dto.image.SearchQuotaResponse
import kotlinx.coroutines.flow.Flow
import okhttp3.MultipartBody

interface PhotoRepository {

    suspend fun uploadImage(files: List<MultipartBody.Part>): Flow<Resource<ImageEncodeResponse>>

    /** Natural-language search over the photos that are on the server (POST /images/search). */
    suspend fun searchImages(query: String, limit: Int): Flow<Resource<SearchImagesResponse>>

    /** Today's Vaku search limit, or null if the server could not be asked. */
    suspend fun searchQuota(): SearchQuotaResponse?

    /** Permanently deletes everything the server saved for this user's photos (DELETE /images/data). */
    suspend fun deleteMyData(): Resource<Unit>
}