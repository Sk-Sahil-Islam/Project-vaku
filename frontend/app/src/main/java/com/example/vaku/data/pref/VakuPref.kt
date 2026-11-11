package com.example.vaku.data.pref

import kotlinx.coroutines.flow.Flow

interface VakuPref {
    suspend fun saveAccessToken(token: String)
    suspend fun getAccessToken(): String?
    suspend fun clearAccessToken()

    suspend fun saveRefreshToken(token: String)
    suspend fun getRefreshToken(): String?
    suspend fun clearRefreshToken()

    suspend fun saveUserId(userId: String)
    suspend fun getUserId(): String?
    suspend fun clearUserId()

    suspend fun saveUserEmail(email: String)
    suspend fun clearUserEmail()
    fun observeUserEmail(): Flow<String?>

    suspend fun clearAll()


    suspend fun setOnboardingCompleted()
    suspend fun isOnboardingCompleted(): Boolean

    /** "Upload on Wi-Fi only": uploads wait for an unmetered network. Off by default. */
    fun observeWifiOnlyUploads(): Flow<Boolean>
    suspend fun isWifiOnlyUploads(): Boolean
    suspend fun setWifiOnlyUploads(enabled: Boolean)

    /** In-app dark mode. null = the user never chose, so the app falls back to its default (dark). */
    fun observeDarkTheme(): Flow<Boolean?>
    suspend fun setDarkTheme(enabled: Boolean)

    /** How Home shows the photos: "Grid" (default), "List" or "Calendar". null = the user never chose. */
    suspend fun getHomeLayout(): String?
    suspend fun setHomeLayout(layout: String)

    /** 5-star photo ratings in the viewer. Off by default; turned on from the Profile screen. */
    fun observeRatingsEnabled(): Flow<Boolean>
    suspend fun setRatingsEnabled(enabled: Boolean)
}