package com.example.vaku.data.pref

import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class VakuPrefImpl(
    private val dataStore: DataStore<Preferences>,
    /** Only the toggles on the Profile screen and the look of the app. This file IS backed up by Android. */
    private val settings: DataStore<Preferences>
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

        private val MIGRATED_KEY = booleanPreferencesKey("migrated_from_vaku_preferences")

        /** Copies the settings of people who already have the app, once, so an update does not reset them. */
        fun settingsMigration(old: DataStore<Preferences>) = object : DataMigration<Preferences> {
            override suspend fun shouldMigrate(currentData: Preferences) = currentData[MIGRATED_KEY] != true

            override suspend fun migrate(currentData: Preferences): Preferences {
                val previous = old.data.first()
                val result = currentData.toMutablePreferences()
                fun <T> copy(key: Preferences.Key<T>) {
                    previous[key]?.let { result[key] = it }
                }
                copy(WIFI_ONLY_KEY)
                copy(DARK_THEME_KEY)
                copy(HOME_LAYOUT_KEY)
                copy(RATINGS_ENABLED_KEY)
                copy(TAGS_ENABLED_KEY)
                copy(TAG_SYNC_ENABLED_KEY)
                copy(METADATA_REMOVAL_KEY)
                result[MIGRATED_KEY] = true
                return result.toPreferences()
            }

            override suspend fun cleanUp() = Unit
        }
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

    override fun observeUserId(): Flow<String?> =
        dataStore.data.map { prefs -> prefs[USER_ID_KEY] }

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

    private fun nameKey(userId: String) = stringPreferencesKey("profile_name_$userId")
    private fun avatarKey(userId: String) = stringPreferencesKey("profile_avatar_$userId")

    private fun observeProfileValue(key: (String) -> Preferences.Key<String>): Flow<String?> =
        combine(observeUserId(), settings.data) { userId, prefs -> userId?.let { prefs[key(it)] } }
            .distinctUntilChanged()

    override fun observeProfileName(): Flow<String?> = observeProfileValue(::nameKey)

    override fun observeProfileAvatar(): Flow<String?> = observeProfileValue(::avatarKey)

    override suspend fun saveProfile(name: String, avatarId: String?) {
        val userId = getUserId() ?: return
        settings.edit {
            if (name.isBlank()) it.remove(nameKey(userId)) else it[nameKey(userId)] = name.trim()
            if (avatarId == null) it.remove(avatarKey(userId)) else it[avatarKey(userId)] = avatarId
        }
    }

    override suspend fun clearProfile() = saveProfile("", null)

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
        settings.data.map { it[WIFI_ONLY_KEY] ?: false }

    override suspend fun isWifiOnlyUploads(): Boolean = observeWifiOnlyUploads().first()

    override suspend fun setWifiOnlyUploads(enabled: Boolean) {
        settings.edit { it[WIFI_ONLY_KEY] = enabled }
    }

    override fun observeDarkTheme(): Flow<Boolean?> =
        settings.data.map { it[DARK_THEME_KEY] }

    override suspend fun setDarkTheme(enabled: Boolean) {
        settings.edit { it[DARK_THEME_KEY] = enabled }
    }

    override suspend fun getHomeLayout(): String? =
        settings.data.map { it[HOME_LAYOUT_KEY] }.first()

    override suspend fun setHomeLayout(layout: String) {
        settings.edit { it[HOME_LAYOUT_KEY] = layout }
    }

    override fun observeRatingsEnabled(): Flow<Boolean> =
        settings.data.map { it[RATINGS_ENABLED_KEY] ?: false }

    override suspend fun setRatingsEnabled(enabled: Boolean) {
        settings.edit { it[RATINGS_ENABLED_KEY] = enabled }
    }

    override fun observeTagsEnabled(): Flow<Boolean> =
        settings.data.map { it[TAGS_ENABLED_KEY] ?: false }

    override suspend fun setTagsEnabled(enabled: Boolean) {
        settings.edit { it[TAGS_ENABLED_KEY] = enabled }
    }

    override fun observeTagSyncEnabled(): Flow<Boolean> =
        settings.data.map { it[TAG_SYNC_ENABLED_KEY] ?: true }

    override suspend fun setTagSyncEnabled(enabled: Boolean) {
        settings.edit { it[TAG_SYNC_ENABLED_KEY] = enabled }
    }

    override fun observeMetadataRemovalEnabled(): Flow<Boolean> =
        settings.data.map { it[METADATA_REMOVAL_KEY] ?: false }

    override suspend fun setMetadataRemovalEnabled(enabled: Boolean) {
        settings.edit { it[METADATA_REMOVAL_KEY] = enabled }
    }
}