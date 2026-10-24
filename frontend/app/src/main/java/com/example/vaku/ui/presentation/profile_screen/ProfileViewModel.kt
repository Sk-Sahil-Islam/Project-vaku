package com.example.vaku.ui.presentation.profile_screen

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.data.pref.VakuPref
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@Immutable
data class ProfileUiState(
    /** false until the saved email has been read, so the placeholder doesn't flash. */
    val loaded: Boolean = false,
    /** null or blank = nothing saved (e.g. logged in before the email was being stored). */
    val email: String? = null,
) {
    val hasEmail: Boolean get() = !email.isNullOrBlank()

    /** First letter of the email, for the avatar. Null when there is no email. */
    val initial: String? get() = email?.trim()?.firstOrNull()?.uppercase()
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    pref: VakuPref,
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState> = pref.observeUserEmail()
        .map { ProfileUiState(loaded = true, email = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())
}