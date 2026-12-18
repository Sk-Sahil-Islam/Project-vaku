package com.example.vaku.data.remote

import com.example.vaku.data.remote.dto.auth.AuthResponse
import com.example.vaku.data.remote.dto.auth.LoginRequest
import com.example.vaku.data.remote.dto.auth.LogoutResponse
import com.example.vaku.data.remote.dto.auth.RefreshTokenRequest
import com.example.vaku.data.remote.dto.auth.SignupRequest
import com.example.vaku.data.remote.dto.auth.DetailResponse
import com.example.vaku.data.remote.dto.auth.ForgotPasswordRequest
import com.example.vaku.data.remote.dto.auth.ResetPasswordRequest
import com.example.vaku.data.remote.dto.auth.VerifyResetCodeRequest
import com.example.vaku.data.remote.dto.auth.VerifyResetCodeResponse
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

    // The refresh token in the body is the credential, so this works with an expired access token (and while signing out)
    @NoAuth @POST("/auth/logout")
    suspend fun logout(
        @Body refreshTokenRequest: RefreshTokenRequest
    ): Response<LogoutResponse>

    @NoAuth @POST("/auth/refresh")
    suspend fun refreshToken(
        @Body refreshTokenRequest: RefreshTokenRequest
    ): Response<AuthResponse>

    @NoAuth @POST("/auth/forgot-password")
    suspend fun forgotPassword(
        @Body request: ForgotPasswordRequest
    ): Response<DetailResponse>

    @NoAuth @POST("/auth/verify-reset-code")
    suspend fun verifyResetCode(
        @Body request: VerifyResetCodeRequest
    ): Response<VerifyResetCodeResponse>

    @NoAuth @POST("/auth/reset-password")
    suspend fun resetPassword(
        @Body request: ResetPasswordRequest
    ): Response<DetailResponse>
}