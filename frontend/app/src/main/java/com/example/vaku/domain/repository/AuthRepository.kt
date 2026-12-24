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

    /** Creates the account and emails a code. No session until [verifyEmail]. */
    suspend fun signup(signupRequest: SignupRequest): Flow<Resource<DetailResponse>>

    suspend fun verifyEmail(email: String, password: String, code: String): Flow<Resource<AuthResponse>>

    suspend fun resendVerification(email: String): Flow<Resource<DetailResponse>>

    suspend fun login(loginRequest: LoginRequest): Flow<Resource<AuthResponse>>

    suspend fun logout(refreshToken: String): Flow<Resource<LogoutResponse>>

    /** Tells the server to end this session. Touches nothing on the phone. True once the server confirmed. */
    suspend fun revokeSession(refreshToken: String): Boolean

    /**
     * Permanently deletes the signed-in account on the server. Touches nothing on the phone.
     * [onUploadsRunning] is called when the password was accepted but an upload is still in the way.
     */
    suspend fun deleteAccount(password: String, onUploadsRunning: () -> Unit): Resource<Unit>

    /** Changes the password. Other devices are signed out; this one gets (and saves) a new session. */
    suspend fun changePassword(currentPassword: String, newPassword: String): Resource<Unit>

    suspend fun refreshToken(refreshToken: String): Flow<Resource<AuthResponse>>

    suspend fun forgotPassword(email: String): Flow<Resource<DetailResponse>>

    suspend fun verifyResetCode(email: String, code: String): Flow<Resource<VerifyResetCodeResponse>>

    suspend fun resetPassword(resetToken: String, newPassword: String): Flow<Resource<DetailResponse>>
}