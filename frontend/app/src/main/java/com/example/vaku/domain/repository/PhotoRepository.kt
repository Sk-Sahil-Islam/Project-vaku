package com.example.vaku.domain.repository

import com.example.vaku.common.Resource
import com.example.vaku.data.remote.dto.ImageEncodeResponse
import kotlinx.coroutines.flow.Flow
import okhttp3.MultipartBody

interface PhotoRepository {

    suspend fun uploadImage(files: List<MultipartBody.Part>): Flow<Resource<ImageEncodeResponse>>
}