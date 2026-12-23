package com.example.vaku.data.remote

import com.example.vaku.data.remote.dto.auth.AuthResponse
import com.example.vaku.data.remote.dto.auth.ChangePasswordRequest
import com.example.vaku.data.remote.dto.auth.DeleteAccountRequest
import com.example.vaku.data.remote.dto.auth.LoginRequest
import com.example.vaku.data.remote.dto.auth.LogoutResponse
import com.example.vaku.data.remote.dto.auth.RefreshTokenRequest
import com.example.vaku.data.remote.dto.auth.SignupRequest
import com.example.vaku.data.remote.dto.auth.DetailResponse
import com.example.vaku.data.remote.dto.auth.ForgotPasswordRequest
import com.example.vaku.data.remote.dto.auth.ResetPasswordRequest
import com.example.vaku.data.remote.dto.auth.VerifyResetCodeRequest
import com.example.vaku.data.remote.dto.auth.VerifyResetCodeResponse
import com.example.vaku.data.remote.dto.auth.ResendVerificationRequest
import com.example.vaku.data.remote.dto.auth.VerifyEmailRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.HTTP
import retrofit2.http.Header
import retrofit2.http.POST

interface AuthApi {

    @NoAuth @POST("/auth/register")
    suspend fun signup(
        @Body signupRequest: SignupRequest
    ): Response<DetailResponse>

    @NoAuth @POST("/auth/verify-email")
    suspend fun verifyEmail(
        @Body request: VerifyEmailRequest
    ): Response<AuthResponse>

    @NoAuth @POST("/auth/resend-verification")
    suspend fun resendVerification(
        @Body request: ResendVerificationRequest
    ): Response<DetailResponse>

    @NoAuth @POST("/auth/login")
    suspend fun login(
        @Body loginRequest: LoginRequest
    ): Response<AuthResponse>

    // The refresh token in the body is the credential, so this works with an expired access token (and while signing out)
    @NoAuth @POST("/auth/logout")
    suspend fun logout(
        @Body refreshTokenRequest: RefreshTokenRequest
    ): Response<LogoutResponse>

    // No @NoAuth: the access token says which account to delete
    // @HTTP because @DELETE can't carry a body
    @HTTP(method = "DELETE", path = "/auth/me", hasBody = true)
    suspend fun deleteAccount(@Body request: DeleteAccountRequest): Response<Unit>

    // Sent through SessionRefresher, which adds the token itself (@NoAuth keeps the 401 handler out of it)
    @NoAuth @POST("/auth/change-password")
    suspend fun changePassword(
        @Header("Authorization") authorization: String,
        @Body request: ChangePasswordRequest,
    ): Response<AuthResponse>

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