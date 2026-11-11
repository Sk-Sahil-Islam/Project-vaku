package com.example.vaku.data.remote

/**
 * Put this on a Retrofit endpoint that must be called WITHOUT a session:
 * login, signup, forgot password, refresh token, public content...
 *
 * No Authorization header is added to these calls, and a 401 from them is treated as a normal
 * answer ("wrong password"), not as an expired session. Every endpoint without it is authenticated.
 *
 *     interface AuthApi {
 *         @NoAuth @POST("auth/login") suspend fun login(@Body body: LoginRequest): Response<AuthResponse>
 *         @NoAuth @POST("auth/signup") suspend fun signUp(@Body body: SignUpRequest): Response<AuthResponse>
 *         @NoAuth @POST("auth/refresh") suspend fun refreshToken(@Body body: RefreshTokenRequest): Response<AuthResponse>
 *         @POST("auth/logout") suspend fun logout(): Response<Unit>   // needs a session
 *     }
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class NoAuth