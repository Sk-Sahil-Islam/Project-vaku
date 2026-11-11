package com.example.vaku.ui.presentation.profile_screen

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.data.pref.VakuPref
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class ProfileUiState(
    /** false until the saved email has been read, so the placeholder doesn't flash. */
    val loaded: Boolean = false,
    /** null or blank = nothing saved (e.g. logged in before the email was being stored). */
    val email: String? = null,
    /** "Upload on Wi-Fi only". */
    val wifiOnly: Boolean = false,
    /** 5-star ratings in the photo viewer. Off by default. */
    val ratingsEnabled: Boolean = false,
) {
    val hasEmail: Boolean get() = !email.isNullOrBlank()

    /** First letter of the email, for the avatar. Null when there is no email. */
    val initial: String? get() = email?.trim()?.firstOrNull()?.uppercase()
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val pref: VakuPref,
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState> = combine(
        pref.observeUserEmail(),
        pref.observeWifiOnlyUploads(),
        pref.observeRatingsEnabled(),
    ) { email, wifiOnly, ratings ->
        ProfileUiState(loaded = true, email = email, wifiOnly = wifiOnly, ratingsEnabled = ratings)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    fun setRatingsEnabled(enabled: Boolean) {
        viewModelScope.launch { pref.setRatingsEnabled(enabled) }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { pref.setWifiOnlyUploads(enabled) }
    }
}