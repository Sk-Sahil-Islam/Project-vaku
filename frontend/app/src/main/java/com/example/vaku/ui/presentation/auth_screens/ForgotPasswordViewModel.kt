package com.example.vaku.ui.presentation.auth_screens

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.common.Resource
import com.example.vaku.common.Validation
import com.example.vaku.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ResetStep { Email, Code, NewPassword, Done }

@Immutable
data class ForgotPasswordUiState(
    val step: ResetStep = ResetStep.Email,
    val email: String = "",
    val code: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val resendSeconds: Int = 0,
) {
    val canSendCode: Boolean get() = Validation.isEmail(email)
    val canVerify: Boolean get() = code.length == CODE_LENGTH
    val passwordsMatch: Boolean get() = newPassword == confirmPassword
    val canReset: Boolean get() = Validation.isNewPassword(newPassword) && passwordsMatch
    val canResend: Boolean get() = resendSeconds == 0 && !loading

    companion object {
        const val CODE_LENGTH = 6
    }
}

@HiltViewModel
class ForgotPasswordViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ForgotPasswordUiState())
    val state: StateFlow<ForgotPasswordUiState> = _state.asStateFlow()

    // Short-lived token from the verify step. Kept out of UI state on purpose.
    private var resetToken: String? = null
    private var cooldownJob: Job? = null

    fun onEmailChange(v: String) = _state.update { it.copy(email = v, error = null) }

    fun onCodeChange(v: String) = _state.update {
        it.copy(code = v.filter(Char::isDigit).take(ForgotPasswordUiState.CODE_LENGTH), error = null)
    }

    fun onNewPasswordChange(v: String) = _state.update { it.copy(newPassword = v.take(Validation.MAX_PASSWORD), error = null) }
    fun onConfirmPasswordChange(v: String) = _state.update { it.copy(confirmPassword = v.take(Validation.MAX_PASSWORD), error = null) }

    /** Step 1 (and "Resend code"): ask the server to email a code. */
    fun sendCode() {
        val s = _state.value
        if (!s.canSendCode || s.loading) return
        if (s.step == ResetStep.Code && !s.canResend) return

        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            authRepository.forgotPassword(s.email.trim()).collect { result ->
                when (result) {
                    is Resource.Loading -> Unit
                    is Resource.Success -> {
                        _state.update {
                            it.copy(loading = false, step = ResetStep.Code, code = "")
                        }
                        startCooldown()
                    }
                    is Resource.Error -> _state.update {
                        it.copy(loading = false, error = result.message ?: GENERIC_ERROR)
                    }
                }
            }
        }
    }

    /** Step 2: check the emailed code. */
    fun verifyCode() {
        val s = _state.value
        if (!s.canVerify || s.loading) return

        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            authRepository.verifyResetCode(s.email.trim(), s.code).collect { result ->
                when (result) {
                    is Resource.Loading -> Unit
                    is Resource.Success -> {
                        resetToken = result.data?.resetToken
                        _state.update { it.copy(loading = false, step = ResetStep.NewPassword) }
                    }
                    is Resource.Error -> _state.update {
                        it.copy(loading = false, error = result.message ?: GENERIC_ERROR)
                    }
                }
            }
        }
    }

    /** Step 3: create the new password. */
    fun resetPassword() {
        val s = _state.value
        val token = resetToken
        if (s.loading) return
        if (!s.passwordsMatch) {
            _state.update { it.copy(error = "Passwords don't match.") }
            return
        }
        if (!s.canReset) return
        if (token == null) {
            // Process death or a stale screen: start over rather than send a bad request.
            _state.update { it.copy(step = ResetStep.Email, error = "Please request a new code.") }
            return
        }

        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            authRepository.resetPassword(token, s.newPassword).collect { result ->
                when (result) {
                    is Resource.Loading -> Unit
                    is Resource.Success -> {
                        resetToken = null
                        _state.update {
                            it.copy(loading = false, step = ResetStep.Done, newPassword = "", confirmPassword = "")
                        }
                    }
                    is Resource.Error -> _state.update {
                        it.copy(loading = false, error = result.message ?: GENERIC_ERROR)
                    }
                }
            }
        }
    }

    /** Back arrow / system back inside the flow. Returns false when the screen should close. */
    fun goBack(): Boolean {
        return when (_state.value.step) {
            ResetStep.Code, ResetStep.NewPassword -> {
                resetToken = null
                _state.update {
                    it.copy(step = ResetStep.Email, code = "", newPassword = "", confirmPassword = "", error = null)
                }
                true
            }
            ResetStep.Email, ResetStep.Done -> false
        }
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            // Matches PASSWORD_RESET_RESEND_COOLDOWN_SECONDS on the server.
            for (remaining in RESEND_COOLDOWN_SECONDS downTo 0) {
                _state.update { it.copy(resendSeconds = remaining) }
                if (remaining > 0) delay(1_000)
            }
        }
    }

    private companion object {
        const val RESEND_COOLDOWN_SECONDS = 60
        const val GENERIC_ERROR = "Something went wrong. Please try again."
    }
}