package com.example.vaku.data.repository

import android.util.Log
import com.example.vaku.core.common.Resource
import com.example.vaku.core.common.Validation
import com.example.vaku.data.pref.VakuPref
import com.example.vaku.data.remote.AuthApi
import com.example.vaku.data.remote.dto.auth.AuthResponse
import com.example.vaku.data.remote.dto.auth.ChangePasswordRequest
import com.example.vaku.di.SessionRefresher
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
import com.example.vaku.domain.repository.AuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.HttpException

class AuthRepositoryImpl(
    private val authApi: AuthApi,
    private val pref: VakuPref,
    private val sessionRefresher: SessionRefresher,
) : AuthRepository {

    companion object {
        private const val TAG = "AuthRepositoryImpl"
    }

    override suspend fun signup(signupRequest: SignupRequest): Flow<Resource<AuthResponse>> = flow {
        emit(Resource.Loading())
        try {
            val response = authApi.signup(signupRequest)

            if (response.isSuccessful && response.body() != null) {
                val authResponse = response.body()!!

                // Save tokens to preferences
                authResponse.tokens.accessToken.let { pref.saveAccessToken(it) }
                authResponse.tokens.refreshToken.let { pref.saveRefreshToken(it) }
                authResponse.user.id.let { pref.saveUserId(it) }
                authResponse.user.email.let { pref.saveUserEmail(it) }

                Log.d(TAG, "Signup successful")
                emit(Resource.Success(authResponse))
            } else {
                val errorBody = response.errorBody()?.string()
                val errorMessage = parseErrorMessage(errorBody)
                Log.e(TAG, "Signup error: $errorMessage")
                emit(Resource.Error(message = errorMessage))
            }
        } catch (e: HttpException) {
            val errorMessage = handleHttpException(e, "signup")
            emit(Resource.Error(message = errorMessage))
        } catch (e: Exception) {
            val errorMessage = e.message ?: "An unexpected error occurred during signup"
            Log.e(TAG, "Signup exception: $errorMessage", e)
            emit(Resource.Error(message = errorMessage))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun login(loginRequest: LoginRequest): Flow<Resource<AuthResponse>> = flow {
        emit(Resource.Loading())
        try {
            val response = authApi.login(loginRequest)

            if (response.isSuccessful && response.body() != null) {
                val authResponse = response.body()!!

                // Save tokens to preferences
                authResponse.tokens.accessToken.let { pref.saveAccessToken(it) }
                authResponse.tokens.refreshToken.let { pref.saveRefreshToken(it) }
                authResponse.user.id.let { pref.saveUserId(it) }
                authResponse.user.email.let { pref.saveUserEmail(it) }

                Log.d(TAG, "Login successful")
                emit(Resource.Success(authResponse))
            } else {
                val errorBody = response.errorBody()?.string()
                val errorMessage = parseErrorMessage(errorBody)
                Log.e(TAG, "Login error: $errorMessage")
                emit(Resource.Error(message = errorMessage))
            }
        } catch (e: HttpException) {
            val errorMessage = handleHttpException(e, "login")
            emit(Resource.Error(message = errorMessage))
        } catch (e: Exception) {
            val errorMessage = e.message ?: "An unexpected error occurred during login"
            Log.e(TAG, "Login exception: $errorMessage", e)
            emit(Resource.Error(message = errorMessage))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun logout(refreshToken: String): Flow<Resource<LogoutResponse>> = flow {
        emit(Resource.Loading())
        try {
            val response = authApi.logout(RefreshTokenRequest(refreshToken))

            // The server answers 204 (no body), which is a success: only the status counts
            if (response.isSuccessful) {
                val logoutResponse = response.body() ?: LogoutResponse(detail = "Logged out")

                // Clear all authentication-related data on successful logout
                pref.clearAccessToken()
                pref.clearRefreshToken()
                pref.clearUserId()
                pref.clearUserEmail()

                Log.d(TAG, "Logout successful: ${logoutResponse.detail}")
                emit(Resource.Success(logoutResponse))
            } else {
                val errorBody = response.errorBody()?.string()
                val errorMessage = parseErrorMessage(errorBody)
                Log.e(TAG, "Logout error: $errorMessage")

                // Clear tokens even on error to ensure logout
                pref.clearAccessToken()
                pref.clearRefreshToken()
                pref.clearUserId()
                pref.clearUserEmail()

                emit(Resource.Error(message = errorMessage))
            }
        } catch (e: HttpException) {
            val errorMessage = handleHttpException(e, "logout")

            // Clear tokens even on error to ensure logout
            pref.clearAccessToken()
            pref.clearRefreshToken()
            pref.clearUserId()
            pref.clearUserEmail()

            emit(Resource.Error(message = errorMessage))
        } catch (e: Exception) {
            val errorMessage = e.message ?: "An unexpected error occurred during logout"
            Log.e(TAG, "Logout exception: $errorMessage", e)

            // Clear tokens even on exception to ensure logout
            pref.clearAccessToken()
            pref.clearRefreshToken()
            pref.clearUserId()
            pref.clearUserEmail()

            emit(Resource.Error(message = errorMessage))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun revokeSession(refreshToken: String): Boolean = try {
        authApi.logout(RefreshTokenRequest(refreshToken)).isSuccessful
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Could not revoke the session yet: ${e.message}")
        false
    }

    override suspend fun deleteAccount(password: String, onUploadsRunning: () -> Unit): Resource<Unit> = try {
        val response = authApi.deleteAccount(DeleteAccountRequest(password))
        if (response.code() == 409) onUploadsRunning()
        if (response.isSuccessful) Resource.Success(Unit)
        else Resource.Error(message = parseErrorMessage(response.errorBody()?.string()))
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: java.io.IOException) {
        Resource.Error(message = "Couldn't reach the server. Check your connection.")
    } catch (e: Exception) {
        Resource.Error(message = "Couldn't delete your account")
    }

    override suspend fun changePassword(currentPassword: String, newPassword: String): Resource<Unit> = try {
        val response = sessionRefresher.replaceSession { api, authorization ->
            api.changePassword(authorization, ChangePasswordRequest(currentPassword, newPassword))
        }
        if (response.isSuccessful) Resource.Success(Unit)
        else Resource.Error(message = parseErrorMessage(response.errorBody()?.string()))
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: java.io.IOException) {
        Resource.Error(message = "Couldn't reach the server. Check your connection.")
    } catch (e: Exception) {
        Resource.Error(message = "Couldn't change your password")
    }

    override suspend fun refreshToken(refreshToken: String): Flow<Resource<AuthResponse>> = flow {
        emit(Resource.Loading())
        try {
            val response = authApi.refreshToken(RefreshTokenRequest(refreshToken))

            if (response.isSuccessful && response.body() != null) {
                val authResponse = response.body()!!

                // Save new tokens to preferences
                authResponse.tokens.accessToken.let { pref.saveAccessToken(it) }
                authResponse.tokens.refreshToken.let { pref.saveRefreshToken(it) }

                Log.d(TAG, "Token refresh successful")
                emit(Resource.Success(authResponse))
            } else {
                val errorBody = response.errorBody()?.string()
                val errorMessage = parseErrorMessage(errorBody)
                Log.e(TAG, "Token refresh error: $errorMessage")
                emit(Resource.Error(message = errorMessage))
            }
        } catch (e: HttpException) {
            val errorMessage = handleHttpException(e, "token refresh")
            emit(Resource.Error(message = errorMessage))
        } catch (e: Exception) {
            val errorMessage = e.message ?: "An unexpected error occurred during token refresh"
            Log.e(TAG, "Token refresh exception: $errorMessage", e)
            emit(Resource.Error(message = errorMessage))
        }
    }.flowOn(Dispatchers.IO)


    override suspend fun forgotPassword(email: String): Flow<Resource<DetailResponse>> =
        callApi("forgot password") { authApi.forgotPassword(ForgotPasswordRequest(email)) }

    override suspend fun verifyResetCode(
        email: String,
        code: String,
    ): Flow<Resource<VerifyResetCodeResponse>> =
        callApi("code verification") { authApi.verifyResetCode(VerifyResetCodeRequest(email, code)) }

    override suspend fun resetPassword(
        resetToken: String,
        newPassword: String,
    ): Flow<Resource<DetailResponse>> =
        callApi("password reset") { authApi.resetPassword(ResetPasswordRequest(resetToken, newPassword)) }

    /**
     * Shared Loading / Success / Error handling for calls that don't touch the saved session.
     */
    private fun <T: Any> callApi(
        operation: String,
        call: suspend () -> retrofit2.Response<T>,
    ): Flow<Resource<T>> = flow {
        emit(Resource.Loading())
        try {
            val response = call()
            val body = response.body()

            if (response.isSuccessful && body != null) {
                emit(Resource.Success(body))
            } else {
                val errorMessage = parseErrorMessage(response.errorBody()?.string())
                Log.e(TAG, "$operation error (${response.code()}): $errorMessage")
                emit(Resource.Error(message = errorMessage))
            }
        } catch (e: HttpException) {
            emit(Resource.Error(message = handleHttpException(e, operation)))
        } catch (e: Exception) {
            Log.e(TAG, "$operation exception: ${e.message}", e)
            emit(Resource.Error(message = e.message ?: "An unexpected error occurred. Please try again."))
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Parse error message from response body
     */
    private fun parseErrorMessage(errorBody: String?): String {
        return try {
            if (errorBody.isNullOrEmpty()) {
                "An error occurred"
            } else {
                val json = JSONObject(errorBody)
                // FastAPI sends {"detail": "text"} for its own errors, but {"detail": [ {...}, ... ]} for a 422
                // validation error. optString() on that array would hand the user a raw JSON dump.
                val message = when (val detail = json.opt("detail")) {
                    is String -> detail
                    is JSONArray -> validationMessage(detail)
                    else -> null
                }
                message?.takeIf { it.isNotBlank() }
                    ?: json.optString("message").ifBlank { "An error occurred" }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing error body: ${e.message}")
            "An error occurred"
        }
    }

    /** One friendly sentence for the first problem in a FastAPI/pydantic 422 list. */
    private fun validationMessage(errors: JSONArray): String {
        val first = errors.optJSONObject(0) ?: return "Please check your input."
        val where = first.optJSONArray("loc")?.let { loc -> (0 until loc.length()).joinToString(".") { loc.optString(it) } }.orEmpty()
        return when {
            "email" in where -> "Please enter a valid email address."
            "new_password" in where || "password" in where ->
                "Password must be ${Validation.MIN_PASSWORD}-${Validation.MAX_PASSWORD} characters."
            where.endsWith("code") -> "Enter the 6-digit code from your email."
            else -> first.optString("msg").ifBlank { "Please check your input." }
        }
    }

    /**
     * Handle HTTP exceptions with proper error messages
     */
    private fun handleHttpException(e: HttpException, operation: String): String {
        val errorBody = e.response()?.errorBody()?.string()
        val errorMessage = parseErrorMessage(errorBody) ?: e.message()

        Log.e(TAG, "HTTP error during $operation (${e.code()}): $errorMessage")

        return when (e.code()) {
            400 -> "Invalid request. Please check your input."
            401 -> "Unauthorized. Please login again."
            403 -> "Access forbidden."
            404 -> "Resource not found."
            409 -> "Conflict. User may already exist."
            422 -> "Validation error. Please check your input."
            500 -> "Server error. Please try again later."
            else -> errorMessage ?: "An error occurred during $operation"
        }
    }
}