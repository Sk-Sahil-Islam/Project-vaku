package com.example.vaku.data.pref

import kotlinx.coroutines.flow.Flow

interface VakuPref {
    suspend fun saveAccessToken(token: String)
    suspend fun getAccessToken(): String?
    suspend fun clearAccessToken()

    suspend fun saveRefreshToken(token: String)
    suspend fun getRefreshToken(): String?
    suspend fun clearRefreshToken()

    /**
     * The refresh token of a session the person signed out of while the server could not be reached. It is kept
     * (clearAll does not touch it) until the server confirms it was revoked, so a "logged out" phone can't leave a
     * valid login behind on the server.
     */
    suspend fun savePendingLogoutToken(token: String)
    suspend fun getPendingLogoutToken(): String?
    suspend fun clearPendingLogoutToken()

    suspend fun saveUserId(userId: String)
    suspend fun getUserId(): String?
    suspend fun clearUserId()
    fun observeUserId(): Flow<String?>

    suspend fun saveUserEmail(email: String)
    suspend fun clearUserEmail()
    fun observeUserEmail(): Flow<String?>

    suspend fun clearAll()

    /** Display name and preset avatar. Kept on the phone, separately for each account. null = not chosen. */
    fun observeProfileName(): Flow<String?>
    fun observeProfileAvatar(): Flow<String?>
    suspend fun saveProfile(name: String, avatarId: String?)
    /** Forgets the signed-in account's name and avatar (used when the account is deleted). */
    suspend fun clearProfile()


    /** Version of the Terms + Privacy Policy the person accepted (see LegalConfig.TERMS_VERSION). 0 = never accepted. */
    suspend fun getAcceptedTermsVersion(): Int
    suspend fun setTermsAccepted(version: Int, acceptedAtMillis: Long)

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

    /** Tags on photos (add, search, filter). Off by default; turned on from the Profile screen. */
    fun observeTagsEnabled(): Flow<Boolean>
    suspend fun setTagsEnabled(enabled: Boolean)

    /** Save the tags of uploaded photos to the account (restored on a new phone). On by default, once tags are on. */
    fun observeTagSyncEnabled(): Flow<Boolean>
    suspend fun setTagSyncEnabled(enabled: Boolean)

    /** "Remove metadata" in the photo menu and the selection bar. Off by default; turned on from the Profile screen. */
    fun observeMetadataRemovalEnabled(): Flow<Boolean>
    suspend fun setMetadataRemovalEnabled(enabled: Boolean)
}