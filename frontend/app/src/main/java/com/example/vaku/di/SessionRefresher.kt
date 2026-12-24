package com.example.vaku.di

import android.os.SystemClock
import android.util.Log
import com.example.vaku.core.common.Constants
import com.example.vaku.data.pref.VakuPref
import com.example.vaku.data.remote.AuthApi
import com.example.vaku.data.remote.dto.auth.AuthResponse
import com.example.vaku.data.remote.dto.auth.RefreshTokenRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The ONLY place that refreshes tokens. Both the 401 handler and the app's own session check come here, one at a time,
 * so the same refresh token is never sent twice.
 *
 * The session ends only when the server REJECTS the refresh token. Offline or a server error keeps the person signed in.
 */
@Singleton
class SessionRefresher @Inject constructor(
    private val vakuPref: VakuPref,
    private val authStateManager: AuthStateManager,
) {
    private val mutex = Mutex()
    private var lastAnswerAt: Long? = null // when the server last accepted or rejected the session

    /** Asks the server whether the saved session still works (app start and return to the app). */
    suspend fun verify() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (authStateManager.authState.value !is AuthState.Authenticated) return@withLock
            val last = lastAnswerAt
            if (last != null && SystemClock.elapsedRealtime() - last < MIN_CHECK_GAP_MS) return@withLock
            refreshLocked()
        }
        Unit
    }

    /** After a 401: a usable access token, or null. [staleToken] is the one the failed request carried. */
    suspend fun freshToken(staleToken: String?): String? = mutex.withLock {
        val current = vakuPref.getAccessToken()
        // Someone else already refreshed while this request was waiting
        if (!current.isNullOrEmpty() && current != staleToken) current else refreshLocked()
    }

    /**
     * For a request that makes the server revoke every session and hand back a new one (change password). It runs
     * under the same lock as a refresh: a refresh in between would send a revoked token and sign the person out.
     */
    suspend fun replaceSession(
        call: suspend (api: AuthApi, authorization: String) -> Response<AuthResponse>,
    ): Response<AuthResponse> = withContext(Dispatchers.IO) {
        mutex.withLock {
            var response = call(api, "Bearer ${vakuPref.getAccessToken()}")
            // The access token had run out: refresh it here (the 401 handler would wait for this lock forever)
            if (response.code() == 401) {
                refreshLocked()?.let { response = call(api, "Bearer $it") }
            }
            val body = response.body()
            if (response.isSuccessful && body != null) {
                vakuPref.saveAccessToken(body.tokens.accessToken)
                vakuPref.saveRefreshToken(body.tokens.refreshToken)
                lastAnswerAt = SystemClock.elapsedRealtime()
            }
            response
        }
    }

    private suspend fun refreshLocked(): String? {
        val refreshToken = vakuPref.getRefreshToken()
        if (refreshToken.isNullOrEmpty()) {
            authStateManager.expireSession()
            return null
        }
        return try {
            val result = api.refreshToken(RefreshTokenRequest(refreshToken))
            val body = result.body()
            // Signed out (or in as someone else) while waiting: this answer is about an old session
            if (vakuPref.getRefreshToken() != refreshToken) return null
            when {
                result.isSuccessful && body != null -> {
                    vakuPref.saveAccessToken(body.tokens.accessToken)
                    vakuPref.saveRefreshToken(body.tokens.refreshToken)
                    lastAnswerAt = SystemClock.elapsedRealtime()
                    body.tokens.accessToken
                }
                result.code() == 400 || result.code() == 401 || result.code() == 403 -> {
                    lastAnswerAt = null
                    authStateManager.expireSession()
                    null
                }
                else -> {
                    Log.w(TAG, "Refresh failed with ${result.code()}, keeping session")
                    null
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not refresh, keeping session: ${e.message}")
            null
        }
    }

    // Its own client with no authenticator, so refreshing can't trigger itself
    private val api: AuthApi by lazy {
        val logging = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
        Retrofit.Builder()
            .baseUrl(Constants.BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .client(client)
            .build()
            .create(AuthApi::class.java)
    }

    private companion object {
        const val TAG = "SessionRefresher"
        const val MIN_CHECK_GAP_MS = 5 * 60 * 1000L
    }
}