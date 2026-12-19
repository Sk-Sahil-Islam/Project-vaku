package com.example.vaku.data.pref

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class VakuPrefImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : VakuPref {

    companion object {
        private val ACCESS_TOKEN_KEY = stringPreferencesKey("access_token")
        private val REFRESH_TOKEN_KEY = stringPreferencesKey("refresh_token")
        private val PENDING_LOGOUT_KEY = stringPreferencesKey("pending_logout_token")
        private val USER_ID_KEY = stringPreferencesKey("user_id")
        private val USER_EMAIL_KEY = stringPreferencesKey("user_email")
        private val USER_NAME_KEY = stringPreferencesKey("user_name")
        private val ONBOARDING_KEY = booleanPreferencesKey("onboarding_completed")
        private val TERMS_VERSION_KEY = intPreferencesKey("terms_version")
        private val TERMS_ACCEPTED_AT_KEY = longPreferencesKey("terms_accepted_at")
        private val WIFI_ONLY_KEY = booleanPreferencesKey("wifi_only_uploads")
        private val DARK_THEME_KEY = booleanPreferencesKey("dark_theme")
        private val HOME_LAYOUT_KEY = stringPreferencesKey("home_layout")
        private val RATINGS_ENABLED_KEY = booleanPreferencesKey("ratings_enabled")
        private val TAGS_ENABLED_KEY = booleanPreferencesKey("tags_enabled")
        private val TAG_SYNC_ENABLED_KEY = booleanPreferencesKey("tag_sync_enabled")
        private val METADATA_REMOVAL_KEY = booleanPreferencesKey("metadata_removal_enabled")
    }

    override suspend fun saveAccessToken(token: String) {
        dataStore.edit { prefs ->
            prefs[ACCESS_TOKEN_KEY] = TokenCipher.encrypt(token)
        }
    }

    override suspend fun getAccessToken(): String? {
        return dataStore.data.map { prefs ->
            TokenCipher.decrypt(prefs[ACCESS_TOKEN_KEY])
        }.first()
    }

    override suspend fun clearAccessToken() {
        dataStore.edit { prefs ->
            prefs.remove(ACCESS_TOKEN_KEY)
        }
    }

    override suspend fun saveRefreshToken(token: String) {
        dataStore.edit { prefs ->
            prefs[REFRESH_TOKEN_KEY] = TokenCipher.encrypt(token)
        }
    }

    override suspend fun getRefreshToken(): String? {
        return dataStore.data.map { prefs ->
            TokenCipher.decrypt(prefs[REFRESH_TOKEN_KEY])
        }.first()
    }

    override suspend fun clearRefreshToken() {
        dataStore.edit { prefs ->
            prefs.remove(REFRESH_TOKEN_KEY)
        }
    }

    override suspend fun savePendingLogoutToken(token: String) {
        dataStore.edit { prefs -> prefs[PENDING_LOGOUT_KEY] = TokenCipher.encrypt(token) }
    }

    override suspend fun getPendingLogoutToken(): String? =
        dataStore.data.map { prefs -> TokenCipher.decrypt(prefs[PENDING_LOGOUT_KEY]) }.first()

    override suspend fun clearPendingLogoutToken() {
        dataStore.edit { prefs -> prefs.remove(PENDING_LOGOUT_KEY) }
    }

    override suspend fun saveUserId(userId: String) {
        dataStore.edit { prefs ->
            prefs[USER_ID_KEY] = userId
        }
    }

    override suspend fun getUserId(): String? {
        return dataStore.data.map { prefs ->
            prefs[USER_ID_KEY]
        }.first()
    }

    override suspend fun clearUserId() {
        dataStore.edit { prefs ->
            prefs.remove(USER_ID_KEY)
        }
    }

    override suspend fun saveUserEmail(email: String) {
        dataStore.edit { prefs ->
            prefs[USER_EMAIL_KEY] = email
        }
    }

    override suspend fun clearUserEmail() {
        dataStore.edit { prefs ->
            prefs.remove(USER_EMAIL_KEY)
        }
    }

    override fun observeUserEmail(): Flow<String?> =
        dataStore.data.map { prefs -> prefs[USER_EMAIL_KEY] }

    override suspend fun clearAll() {
        dataStore.edit { prefs ->
            prefs.remove(ACCESS_TOKEN_KEY)
            prefs.remove(REFRESH_TOKEN_KEY)
            prefs.remove(USER_ID_KEY)
            prefs.remove(USER_EMAIL_KEY)
            prefs.remove(USER_NAME_KEY)
        }
    }

    override suspend fun getAcceptedTermsVersion(): Int =
        dataStore.data.map { it[TERMS_VERSION_KEY] ?: 0 }.first()

    override suspend fun setTermsAccepted(version: Int, acceptedAtMillis: Long) {
        dataStore.edit {
            it[TERMS_VERSION_KEY] = version
            it[TERMS_ACCEPTED_AT_KEY] = acceptedAtMillis
        }
    }

    override suspend fun setOnboardingCompleted() {
        dataStore.edit { it[ONBOARDING_KEY] = true }
    }
    override suspend fun isOnboardingCompleted(): Boolean =
        dataStore.data.map { it[ONBOARDING_KEY] ?: false }.first()

    override fun observeWifiOnlyUploads(): Flow<Boolean> =
        dataStore.data.map { it[WIFI_ONLY_KEY] ?: false }

    override suspend fun isWifiOnlyUploads(): Boolean = observeWifiOnlyUploads().first()

    override suspend fun setWifiOnlyUploads(enabled: Boolean) {
        dataStore.edit { it[WIFI_ONLY_KEY] = enabled }
    }

    override fun observeDarkTheme(): Flow<Boolean?> =
        dataStore.data.map { it[DARK_THEME_KEY] }

    override suspend fun setDarkTheme(enabled: Boolean) {
        dataStore.edit { it[DARK_THEME_KEY] = enabled }
    }

    override suspend fun getHomeLayout(): String? =
        dataStore.data.map { it[HOME_LAYOUT_KEY] }.first()

    override suspend fun setHomeLayout(layout: String) {
        dataStore.edit { it[HOME_LAYOUT_KEY] = layout }
    }

    override fun observeRatingsEnabled(): Flow<Boolean> =
        dataStore.data.map { it[RATINGS_ENABLED_KEY] ?: false }

    override suspend fun setRatingsEnabled(enabled: Boolean) {
        dataStore.edit { it[RATINGS_ENABLED_KEY] = enabled }
    }

    override fun observeTagsEnabled(): Flow<Boolean> =
        dataStore.data.map { it[TAGS_ENABLED_KEY] ?: false }

    override suspend fun setTagsEnabled(enabled: Boolean) {
        dataStore.edit { it[TAGS_ENABLED_KEY] = enabled }
    }

    override fun observeTagSyncEnabled(): Flow<Boolean> =
        dataStore.data.map { it[TAG_SYNC_ENABLED_KEY] ?: true }

    override suspend fun setTagSyncEnabled(enabled: Boolean) {
        dataStore.edit { it[TAG_SYNC_ENABLED_KEY] = enabled }
    }

    override fun observeMetadataRemovalEnabled(): Flow<Boolean> =
        dataStore.data.map { it[METADATA_REMOVAL_KEY] ?: false }

    override suspend fun setMetadataRemovalEnabled(enabled: Boolean) {
        dataStore.edit { it[METADATA_REMOVAL_KEY] = enabled }
    }
}