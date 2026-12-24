package com.example.vaku.feature.profile

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.core.common.NameCharacters
import com.example.vaku.core.common.NameFilter
import com.example.vaku.data.pref.VakuPref
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

const val MAX_PROFILE_NAME = 40

@Immutable
data class EditProfileState(
    val loaded: Boolean = false,
    val email: String = "",
    val name: String = "",
    val avatarId: String? = null,
    val savedName: String = "",
    val savedAvatarId: String? = null,
    val saving: Boolean = false,
    val done: Boolean = false,
    val error: String? = null,
) {
    val changed: Boolean get() = loaded && (name.trim() != savedName || avatarId != savedAvatarId)
}

@HiltViewModel
class EditProfileViewModel @Inject constructor(
    private val pref: VakuPref,
) : ViewModel() {

    private val _state = MutableStateFlow(EditProfileState())
    val state = _state.asStateFlow()

    init {
        // Read once: what the person is typing must not be replaced underneath them
        viewModelScope.launch {
            val email = pref.observeUserEmail().first().orEmpty()
            val name = pref.observeProfileName().first().orEmpty()
            val avatar = pref.observeProfileAvatar().first()
            _state.value = EditProfileState(
                loaded = true, email = email,
                name = name, avatarId = avatar, savedName = name, savedAvatarId = avatar,
            )
        }
    }

    fun setName(name: String) = _state.update { it.copy(name = NameCharacters.clean(name).take(MAX_PROFILE_NAME), error = null) }

    fun setAvatar(id: String?) = _state.update { it.copy(avatarId = id, error = null) }

    fun save() {
        val s = _state.value
        if (!s.changed || s.saving || s.done) return
        if (NameFilter.isOffensive(s.name)) {
            _state.update { it.copy(error = "That name isn't allowed. Please choose another.") }
            return
        }
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                pref.saveProfile(s.name, s.avatarId)
                _state.update { it.copy(saving = false, done = true) }
            } catch (e: java.io.IOException) {
                _state.update { it.copy(saving = false, error = "Couldn't save your profile. Try again.") }
            }
        }
    }
}