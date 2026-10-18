package com.example.vaku.data.remote

import com.example.vaku.data.remote.dto.auth.AuthResponse
import com.example.vaku.data.remote.dto.auth.LoginRequest
import com.example.vaku.data.remote.dto.auth.LogoutResponse
import com.example.vaku.data.remote.dto.auth.RefreshTokenRequest
import com.example.vaku.data.remote.dto.auth.RefreshTokenResponse
import com.example.vaku.data.remote.dto.auth.SignupRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface AuthApi {

    @NoAuth @POST("/auth/register")
    suspend fun signup(
        @Body signupRequest: SignupRequest
    ): Response<AuthResponse>

    @NoAuth @POST("/auth/login")
    suspend fun login(
        @Body loginRequest: LoginRequest
    ): Response<AuthResponse>

    @POST("/auth/logout")
    suspend fun logout(
        @Body refreshTokenRequest: RefreshTokenRequest
    ): Response<LogoutResponse>

    @NoAuth @POST("/auth/refresh")
    suspend fun refreshToken(
        @Body refreshTokenRequest: RefreshTokenRequest
    ): Response<AuthResponse>
}