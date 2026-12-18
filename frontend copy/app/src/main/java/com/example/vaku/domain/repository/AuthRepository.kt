package com.example.vaku.domain.repository

import com.example.vaku.core.common.Resource
import com.example.vaku.data.remote.dto.auth.AuthResponse
import com.example.vaku.data.remote.dto.auth.LoginRequest
import com.example.vaku.data.remote.dto.auth.LogoutResponse
import com.example.vaku.data.remote.dto.auth.SignupRequest
import com.example.vaku.data.remote.dto.auth.DetailResponse
import com.example.vaku.data.remote.dto.auth.VerifyResetCodeResponse
import kotlinx.coroutines.flow.Flow

interface AuthRepository {

    suspend fun signup(signupRequest: SignupRequest): Flow<Resource<AuthResponse>>

    suspend fun login(loginRequest: LoginRequest): Flow<Resource<AuthResponse>>

    suspend fun logout(refreshToken: String): Flow<Resource<LogoutResponse>>

    /** Tells the server to end this session. Touches nothing on the phone. True once the server confirmed. */
    suspend fun revokeSession(refreshToken: String): Boolean

    suspend fun refreshToken(refreshToken: String): Flow<Resource<AuthResponse>>

    suspend fun forgotPassword(email: String): Flow<Resource<DetailResponse>>

    suspend fun verifyResetCode(email: String, code: String): Flow<Resource<VerifyResetCodeResponse>>

    suspend fun resetPassword(resetToken: String, newPassword: String): Flow<Resource<DetailResponse>>
}