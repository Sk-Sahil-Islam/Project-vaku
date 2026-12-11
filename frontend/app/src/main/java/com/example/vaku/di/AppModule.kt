package com.example.vaku.di

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.example.vaku.core.common.Constants
import com.example.vaku.core.common.Constants.BASE_URL
import com.example.vaku.data.pref.VakuPref
import com.example.vaku.data.pref.VakuPrefImpl
import com.example.vaku.data.remote.AuthApi
import com.example.vaku.data.remote.NoAuth
import com.example.vaku.data.remote.VakuApi
import com.example.vaku.data.remote.dto.auth.AuthResponse
import com.example.vaku.data.remote.dto.auth.RefreshTokenRequest
import com.example.vaku.data.repository.AuthRepositoryImpl
import com.example.vaku.data.repository.PhotoRepositoryImpl
import com.example.vaku.domain.repository.AuthRepository
import com.example.vaku.domain.repository.PhotoRepository
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Invocation
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Singleton
    @Provides
    fun provideGson(): Gson {
        return GsonBuilder()
            .setLenient()
            .create()
    }

    @Provides
    @Singleton
    fun provideAuthStateManager(vakuPref: VakuPref): AuthStateManager {
        return AuthStateManager(vakuPref)
    }

    @Singleton
    @Provides
    fun provideAuthInterceptor(vakuPref: VakuPref): AuthInterceptor =
        AuthInterceptor(vakuPref)

    @Singleton
    @Provides
    fun provideAuthAuthenticator(
        vakuPref: VakuPref,
        authStateManager: AuthStateManager
    ): AuthAuthenticator =
        AuthAuthenticator(vakuPref, authStateManager)

    /**
     * BODY level is dangerous here: it copies the whole request into memory to print it, which for photo
     * uploads means tens of MB per batch (OutOfMemoryError), and it prints tokens.
     * BASIC shows "POST /photos 200 (350ms)" which is enough. Nothing is logged in release builds.
     */
    @Provides
    @Singleton
    fun provideHttpLoggingInterceptor(@ApplicationContext context: Context): HttpLoggingInterceptor {
        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return HttpLoggingInterceptor().apply {
            level = if (debuggable) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
            redactHeader("Authorization")
        }
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authInterceptor: AuthInterceptor,
        authAuthenticator: AuthAuthenticator,
        loggingInterceptor: HttpLoggingInterceptor
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(loggingInterceptor)
            .authenticator(authAuthenticator)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(
        okHttpClient: OkHttpClient,
        gson: Gson
    ): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
    }

    @Provides
    @Singleton
    fun provideVakuApi(retrofit: Retrofit): VakuApi {
        return retrofit.create(VakuApi::class.java)
    }

    @Provides
    @Singleton
    fun providePhotoRepository(api: VakuApi): PhotoRepository {
        return PhotoRepositoryImpl(api)
    }

    @Provides
    @Singleton
    fun provideAuthApi(retrofit: Retrofit): AuthApi {
        return retrofit.create(AuthApi::class.java)
    }

    @Provides
    @Singleton
    fun provideAuthRepository(
        authApi: AuthApi,
        vaku: VakuPref
    ): AuthRepository {
        return AuthRepositoryImpl(authApi, vaku)
    }

    @Provides
    @Singleton
    fun providesDataStore(@ApplicationContext context: Context): DataStore<Preferences> {
        return PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler(
                produceNewData = { emptyPreferences() }
            ),
            scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
            produceFile = {
                context.preferencesDataStoreFile("vaku_preferences")
            }
        )
    }

    @Provides
    @Singleton
    fun providevakuPref(dataStore: DataStore<Preferences>): VakuPref {
        return VakuPrefImpl(dataStore)
    }
}

private const val HEADER_AUTHORIZATION = "Authorization"
private const val TOKEN_TYPE = "Bearer"

/** True when the Retrofit method behind this request is marked with @NoAuth. */
private fun Request.isNoAuth(): Boolean =
    tag(Invocation::class.java)?.method()?.isAnnotationPresent(NoAuth::class.java) == true

private fun Request.withToken(token: String): Request =
    newBuilder().header(HEADER_AUTHORIZATION, "$TOKEN_TYPE $token").build()

// AuthInterceptor - adds the Authorization header to every request except @NoAuth ones
class AuthInterceptor @Inject constructor(
    private val vakuPref: VakuPref
) : Interceptor {

    companion object {
        private const val TAG = "AuthInterceptor"
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        // Public endpoints (login, signup, refresh...) never carry a token
        if (originalRequest.isNoAuth()) return chain.proceed(originalRequest)

        val token = runBlocking { vakuPref.getAccessToken() }

        if (token.isNullOrEmpty()) {
            Log.d(TAG, "No access token found, proceeding without auth header")
            return chain.proceed(originalRequest)
        }

        return chain.proceed(originalRequest.withToken(token))
    }
}

// AuthAuthenticator - runs on a 401: refreshes the token once and retries the request
class AuthAuthenticator @Inject constructor(
    private val vakuPref: VakuPref,
    private val authStateManager: AuthStateManager
) : Authenticator {

    companion object {
        private const val TAG = "AuthAuthenticator"
    }

    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.request.isNoAuth()) return null

        if (responseCount(response) >= 2) {
            Log.e(TAG, "Still unauthorized after refreshing, logging out")
            runBlocking { authStateManager.expireSession() }
            return null
        }

        return synchronized(this) {
            val currentToken = runBlocking { vakuPref.getAccessToken() }
            val requestToken = response.request.header(HEADER_AUTHORIZATION)?.removePrefix("$TOKEN_TYPE ")

            if (!currentToken.isNullOrEmpty() && currentToken != requestToken) {
                return@synchronized response.request.withToken(currentToken)
            }

            val refreshToken = runBlocking { vakuPref.getRefreshToken() }
            if (refreshToken.isNullOrEmpty()) {
                Log.e(TAG, "No refresh token available, logging out")
                runBlocking { authStateManager.expireSession() }
                return@synchronized null
            }

            val refreshed = refreshTokens(refreshToken) ?: return@synchronized null
            response.request.withToken(refreshed.tokens.accessToken)
        }
    }

    /**
     * Returns the new tokens, or null. The user is only logged out when the server REJECTS the refresh token.
     * Being offline (or a 5xx) must not log anyone out: the tokens stay and the call simply fails.
     */
    private fun refreshTokens(refreshToken: String): AuthResponse? = runBlocking {
        try {
            val result = getNewToken(refreshToken)
            val body = result.body()
            when {
                result.isSuccessful && body != null -> {
                    vakuPref.saveAccessToken(body.tokens.accessToken)
                    vakuPref.saveRefreshToken(body.tokens.refreshToken)
                    Log.d(TAG, "Token refreshed successfully")
                    body
                }
                result.code() == 400 || result.code() == 401 || result.code() == 403 -> {
                    // The server rejected the refresh token: the login is over. Same path as the other cases, so the
                    // person sees the "session expired" message instead of being dropped at the login screen silently.
                    authStateManager.expireSession()
                    null
                }
                else -> {
                    Log.e(TAG, "Refresh failed with server error ${result.code()}, keeping session")
                    null
                }
            }
        } catch (e: IOException) {
            Log.w(TAG, "Offline while refreshing the token, keeping session: ${e.message}")
            null
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during token refresh: ${e.message}", e)
            null
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }

    // Separate client with no authenticator, so refreshing can't trigger itself. Built ONCE: a new client (with its own
    // thread pool and connections) for every refresh was wasteful.
    private val refreshService: AuthApi by lazy {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }

        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor(loggingInterceptor)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()

        Retrofit.Builder()
            .baseUrl(Constants.BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .client(okHttpClient)
            .build()
            .create(AuthApi::class.java)
    }

    private suspend fun getNewToken(refreshToken: String): retrofit2.Response<AuthResponse> =
        refreshService.refreshToken(RefreshTokenRequest(refreshToken))
}

// AuthStateManager - authentication state for the whole app
@Singleton
class AuthStateManager @Inject constructor(
    private val vakuPref: VakuPref
) {
    companion object {
        private const val TAG = "AuthStateManager"
    }

    // A StateFlow (not a SharedFlow) so the message isn't lost if the app is in the background when it happens.
    private val _sessionExpired = MutableStateFlow(false)
    val sessionExpired: StateFlow<Boolean> = _sessionExpired.asStateFlow()

    fun consumeSessionExpired() { _sessionExpired.value = false }

    /** Session ended by the server (not by the user). Parallel 401s only raise the flag once. */
    suspend fun expireSession() {
        vakuPref.clearAccessToken()
        vakuPref.clearRefreshToken()
        vakuPref.clearUserId()
        vakuPref.clearUserEmail()
        val previous = _authState.getAndUpdate { AuthState.Unauthenticated }
        if (previous is AuthState.Authenticated) _sessionExpired.value = true
    }

    // StateFlow only emits when the value actually changes, so several parallel 401s
    // can't send the user to the login screen several times.
    private val _authState = MutableStateFlow<AuthState>(AuthState.Unauthenticated)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    suspend fun setAuthenticated() {
        Log.d(TAG, "User authenticated")
        _authState.value = AuthState.Authenticated
    }

    suspend fun setUnauthenticated() {
        Log.d(TAG, "User unauthenticated, clearing tokens")
        vakuPref.clearAccessToken()
        vakuPref.clearRefreshToken()
        vakuPref.clearUserId()
        vakuPref.clearUserEmail()
        _authState.value = AuthState.Unauthenticated
    }

    suspend fun checkAuthStatus() {
        val accessToken = vakuPref.getAccessToken()
        val refreshToken = vakuPref.getRefreshToken()

        _authState.value =
            if (!accessToken.isNullOrEmpty() && !refreshToken.isNullOrEmpty()) AuthState.Authenticated
            else AuthState.Unauthenticated
    }
}

sealed class AuthState {
    object Authenticated : AuthState()
    object Unauthenticated : AuthState()
}