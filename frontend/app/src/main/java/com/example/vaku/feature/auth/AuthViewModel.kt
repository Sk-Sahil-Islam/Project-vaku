package com.example.vaku.feature.auth

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.core.common.Resource
import com.example.vaku.core.common.Validation
import com.example.vaku.data.remote.dto.auth.AuthResponse
import com.example.vaku.data.remote.dto.auth.LoginRequest
import com.example.vaku.data.remote.dto.auth.SignupRequest
import com.example.vaku.di.AuthStateManager
import com.example.vaku.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    val loading: Boolean = false,
    val error: String? = null,
    /** True while waiting for the emailed sign-up code. */
    val verifying: Boolean = false,
    val code: String = "",
    val resendSeconds: Int = 0,
) {
    val canVerify: Boolean get() = code.length == ForgotPasswordUiState.CODE_LENGTH
    val canSignIn: Boolean get() = Validation.isEmail(email) && password.length in 6..Validation.MAX_PASSWORD
    val canSignUp: Boolean
        get() = Validation.isEmail(email) && Validation.isNewPassword(password)
}

// The server's wording for a 403 from /auth/login
private const val EMAIL_NOT_VERIFIED = "Email not verified"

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

    fun signIn() {
        val s = _state.value
        if (!s.canSignIn) return
        authenticate { authRepository.login(LoginRequest(email = s.email.trim(), password = s.password)) }
    }

    fun signUp() {
        val s = _state.value
        if (!s.canSignUp) return
        if (s.loading) return
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            authRepository.signup(SignupRequest(email = s.email.trim(), password = s.password)).collect { result ->
                when (result) {
                    is Resource.Loading -> Unit
                    is Resource.Success -> showCodeStep()
                    is Resource.Error -> showError(result.message)
                }
            }
        }
    }

    fun onCodeChange(v: String) = _state.update {
        it.copy(code = v.filter(Char::isDigit).take(ForgotPasswordUiState.CODE_LENGTH), error = null)
    }

    fun verifyEmail() {
        val s = _state.value
        if (!s.canVerify) return
        authenticate { authRepository.verifyEmail(s.email.trim(), s.password, s.code) }
    }

    fun resendCode() {
        val s = _state.value
        if (s.loading || s.resendSeconds > 0) return
        startCooldown()
        viewModelScope.launch {
            authRepository.resendVerification(s.email.trim()).collect { result ->
                if (result is Resource.Error) showError(result.message)
            }
        }
    }

    fun leaveCodeStep() {
        if (!_state.value.loading) _state.update { it.copy(verifying = false, code = "", error = null) }
    }

    private fun showCodeStep() {
        _state.update { it.copy(loading = false, verifying = true, code = "", error = null) }
        startCooldown()
    }

    private fun showError(message: String?) = _state.update {
        it.copy(loading = false, error = message ?: "Something went wrong. Please try again.")
    }

    private var cooldown: Job? = null

    // Matches the server's resend cooldown
    private fun startCooldown() {
        cooldown?.cancel()
        cooldown = viewModelScope.launch {
            for (left in 60 downTo 0) {
                _state.update { it.copy(resendSeconds = left) }
                if (left > 0) delay(1_000)
            }
        }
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
                        cooldown?.cancel()
                        _state.update { it.copy(loading = false, password = "") }
                        _authenticated.send(Unit)
                    }

                    // Signing in to an account whose email was never confirmed
                    is Resource.Error ->
                        if (result.message == EMAIL_NOT_VERIFIED) showCodeStep() else showError(result.message)
                }
            }
        }
    }
}