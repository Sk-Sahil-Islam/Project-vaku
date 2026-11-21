package com.example.vaku.ui.presentation.auth_screens

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.common.Resource
import com.example.vaku.common.Validation
import com.example.vaku.data.remote.dto.auth.AuthResponse
import com.example.vaku.data.remote.dto.auth.LoginRequest
import com.example.vaku.data.remote.dto.auth.SignupRequest
import com.example.vaku.di.AuthStateManager
import com.example.vaku.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class AuthUiState(
    val email: String = "",
    val password: String = "",
    val agreed: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
) {
    val canSignIn: Boolean get() = Validation.isEmail(email) && password.length in 6..Validation.MAX_PASSWORD
    val canSignUp: Boolean
        get() = Validation.isEmail(email) && Validation.isNewPassword(password) && agreed
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val authStateManager: AuthStateManager,
) : ViewModel() {

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    private val _authenticated = Channel<Unit>(Channel.BUFFERED)

    /** Fires once after a successful sign in / sign up. */
    val authenticated = _authenticated.receiveAsFlow()

    fun onEmailChange(v: String) = _state.update { it.copy(email = v, error = null) }
    fun onPasswordChange(v: String) = _state.update { it.copy(password = v.take(Validation.MAX_PASSWORD), error = null) }
    fun onAgreedChange(v: Boolean) = _state.update { it.copy(agreed = v) }

    fun signIn() {
        val s = _state.value
        if (!s.canSignIn) return
        authenticate { authRepository.login(LoginRequest(email = s.email.trim(), password = s.password)) }
    }

    fun signUp() {
        val s = _state.value
        if (!s.canSignUp) return
        authenticate { authRepository.signup(SignupRequest(email = s.email.trim(), password = s.password)) }
    }

    fun signInWithGoogle() {
        // No backend endpoint for Google yet, so tell the user instead of pretending.
        _state.update { it.copy(error = "Google sign-in isn't available yet.") }
    }

    private fun authenticate(request: suspend () -> Flow<Resource<AuthResponse>>) {
        if (_state.value.loading) return
        _state.update { it.copy(loading = true, error = null) } // set now so a double tap can't start two calls
        viewModelScope.launch {
            request().collect { result ->
                when (result) {
                    is Resource.Loading -> _state.update { it.copy(loading = true, error = null) }

                    is Resource.Success -> {
                        // The repository already saved the tokens and user id.
                        authStateManager.checkAuthStatus() // flips AuthState to Authenticated
                        _state.update { it.copy(loading = false, password = "") }
                        _authenticated.send(Unit)
                    }

                    is Resource.Error -> _state.update {
                        it.copy(
                            loading = false,
                            error = result.message ?: "Something went wrong. Please try again.",
                        )
                    }
                }
            }
        }
    }
}