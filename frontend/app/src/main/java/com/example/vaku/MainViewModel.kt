package com.example.vaku

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.core.common.LegalConfig
import com.example.vaku.core.common.Resource
import com.example.vaku.domain.repository.MediaRepository
import com.example.vaku.feature.hashing.PhotoHashIndexer
import com.example.vaku.domain.repository.PrivacyRepository
import com.example.vaku.feature.upload.UploadManager
import com.example.vaku.feature.upload.UploadState
import com.example.vaku.data.pref.VakuPref
import com.example.vaku.data.repository.TagSyncManager
import com.example.vaku.di.AuthState
import com.example.vaku.di.AuthStateManager
import com.example.vaku.di.SessionRefresher
import com.example.vaku.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class Session(val isAuthenticated: Boolean, val onboardingDone: Boolean, val termsAccepted: Boolean)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val authStateManager: AuthStateManager,
    private val sessionRefresher: SessionRefresher,
    private val pref: VakuPref,
    private val authRepository: AuthRepository,
    private val uploads: UploadManager,
    private val privacy: PrivacyRepository,
    private val media: MediaRepository,
    private val tagSync: TagSyncManager,
    indexer: PhotoHashIndexer,
) : ViewModel() {

    private val ready = MutableStateFlow(false)
    private val onboardingDone = MutableStateFlow(false)
    private val termsAccepted = MutableStateFlow(false)

    /**
     * Dark mode. null only while the saved value is being read (a few ms after launch).
     * Never chosen before -> dark. Once the user flips the switch, that choice is saved and wins.
     */
    private val _darkTheme = MutableStateFlow<Boolean?>(null)
    val darkTheme: StateFlow<Boolean?> = _darkTheme

    fun setDarkTheme(enabled: Boolean) {
        _darkTheme.value = enabled                       // instant UI update
        viewModelScope.launch { pref.setDarkTheme(enabled) }
    }

    val sessionExpired = authStateManager.sessionExpired
    fun consumeSessionExpired() = authStateManager.consumeSessionExpired()

    /** null while the stored token / onboarding flag are still being read. */
    val session: StateFlow<Session?> = combine(
        ready, onboardingDone, termsAccepted, authStateManager.authState,
    ) { isReady, onboarded, terms, auth ->
        if (!isReady) null else Session(auth is AuthState.Authenticated, onboarded, terms)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** True while the upload queue has jobs. MainActivity uses it to ask for the notification permission. */
    val uploadRunning: StateFlow<Boolean> = uploads.state
        .map { it.running }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** The upload queue. The bottom bar's Upload tab shows it (liquid orb). */
    val uploadState: StateFlow<UploadState> = uploads.state

    /** True while photos are being hashed / checked with the server. Uploading is locked then. */
    val checkingPhotos: StateFlow<Boolean> = indexer.progress
        .map { it.running }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val uploadEvents = uploads.events

    /** Preset avatar of the signed-in account, for the profile button in headers. */
    val profileAvatar = pref.observeProfileAvatar()

    // Pause / resume / cancel the active upload from the Upload tab (long-press)
    fun pauseUpload(jobId: Long) = uploads.pause(jobId)
    fun resumeUpload(jobId: Long) = uploads.resume(jobId)
    fun cancelUpload(jobId: Long) = uploads.cancel(jobId)

    init {
        // A sign-out that couldn't reach the server earlier: finish it now
        viewModelScope.launch {
            val pending = pref.getPendingLogoutToken() ?: return@launch
            if (authRepository.revokeSession(pending)) pref.clearPendingLogoutToken()
        }

        viewModelScope.launch {
            _darkTheme.value = pref.observeDarkTheme().first() ?: true
        }

        viewModelScope.launch {
            onboardingDone.value = pref.isOnboardingCompleted()
            termsAccepted.value = pref.getAcceptedTermsVersion() >= LegalConfig.TERMS_VERSION
            authStateManager.checkAuthStatus()
            // Bring back an upload queue that was interrupted (app killed, phone restarted)
            uploads.resumeIfNeeded()
            ready.value = true
            // Not waited for: the app opens at once, and signs out only if the server says the session is over
            sessionRefresher.verify()
        }

        // Session ended while an upload is running: stop it, otherwise every remaining photo 401s
        viewModelScope.launch {
            authStateManager.authState.collect { state ->
                if (state is AuthState.Unauthenticated && uploads.state.value.running) uploads.cancelAll()
            }
        }
    }

    /** The app came back to the screen: the session may have ended while it was away. */
    fun verifySession() {
        viewModelScope.launch { sessionRefresher.verify() }
    }

    /** The app came back to the screen: fetch tag changes made on other phones. */
    fun refreshTags() = tagSync.onForeground()

    /** The person accepted the Terms + Privacy Policy on the first-launch screen. Remembered with the version. */
    fun acceptTerms() {
        if (termsAccepted.value) return
        termsAccepted.value = true
        viewModelScope.launch { pref.setTermsAccepted(LegalConfig.TERMS_VERSION, System.currentTimeMillis()) }
    }

    /** Photo access was just granted: read the gallery now (it could not be read before). */
    fun onPhotoAccessGranted() = media.refresh()

    fun completeOnboarding() {
        if (onboardingDone.value) return
        onboardingDone.value = true
        viewModelScope.launch { pref.setOnboardingCompleted() }
    }

    fun signOut() {
        viewModelScope.launch {
            val refresh = pref.getRefreshToken()
            if (refresh != null) {
                // Remembered first: if the server can't be reached now, the revoke is retried at the next app start
                pref.savePendingLogoutToken(refresh)
                var revoked = false
                authRepository.logout(refresh).collect { result ->
                    // tokens are cleared inside the repository
                    if (result is Resource.Success) revoked = true
                }
                if (revoked) pref.clearPendingLogoutToken()
            }
            pref.clearAll()                    // keeps the onboarding flag
            privacy.clearRecentSearches()      // the next person on this phone must not see the last one's searches
            authStateManager.checkAuthStatus() // no token -> Unauthenticated -> MainActivity navigates to Login
        }
    }
}