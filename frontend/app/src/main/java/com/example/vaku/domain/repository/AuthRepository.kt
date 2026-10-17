package com.example.vaku.domain.repository

import com.example.vaku.common.Resource
import com.example.vaku.data.remote.dto.auth.AuthResponse
import com.example.vaku.data.remote.dto.auth.LoginRequest
import com.example.vaku.data.remote.dto.auth.LogoutResponse
import com.example.vaku.data.remote.dto.auth.SignupRequest
import kotlinx.coroutines.flow.Flow

interface AuthRepository {

    suspend fun signup(signupRequest: SignupRequest): Flow<Resource<AuthResponse>>

    suspend fun login(loginRequest: LoginRequest): Flow<Resource<AuthResponse>>

    suspend fun logout(refreshToken: String): Flow<Resource<LogoutResponse>>

    suspend fun refreshToken(refreshToken: String): Flow<Resource<AuthResponse>>
}