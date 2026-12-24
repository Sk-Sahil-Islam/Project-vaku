package com.example.vaku.feature.profile

import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.vaku.R
import com.example.vaku.core.common.Resource
import com.example.vaku.core.common.Validation
import com.example.vaku.domain.repository.AuthRepository
import com.example.vaku.feature.auth.AuthPrimaryButton
import com.example.vaku.ui.components.BackHeaderScreen
import com.example.vaku.feature.auth.ErrorBanner
import com.example.vaku.ui.components.VakuTextField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class ChangePasswordState(val loading: Boolean = false, val error: String? = null, val done: Boolean = false)

@HiltViewModel
class ChangePasswordViewModel @Inject constructor(private val auth: AuthRepository) : ViewModel() {

    private val _state = MutableStateFlow(ChangePasswordState())
    val state: StateFlow<ChangePasswordState> = _state.asStateFlow()

    fun change(current: String, new: String) {
        if (_state.value.loading) return
        _state.value = ChangePasswordState(loading = true)
        viewModelScope.launch {
            // Never cut off half way: the server signs out the old session, so the new tokens must be saved
            val result = withContext(NonCancellable) { auth.changePassword(current, new) }
            _state.value = if (result is Resource.Error) {
                ChangePasswordState(error = result.message ?: "Couldn't change your password")
            } else {
                ChangePasswordState(done = true)
            }
        }
    }
}

/** Current password, then the new one twice. Back is ignored while the server is being asked. */
@Composable
fun ChangePasswordScreen(
    onBack: () -> Unit,
    /** Shows a message on the app's snackbar, which stays up after this screen has closed. */
    onMessage: (String) -> Unit,
    viewModel: ChangePasswordViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Not saveable on purpose: passwords are forgotten as soon as the screen closes
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }

    val mismatch = confirm.isNotEmpty() && new != confirm
    val canSubmit = !state.loading && !state.done &&
            current.isNotEmpty() && Validation.isNewPassword(new) && new == confirm
    val submit = { if (canSubmit) viewModel.change(current, new) }

    BackHandler(enabled = state.loading) {}

    LaunchedEffect(state.done) {
        if (state.done) {
            onMessage("Password changed. Other devices will be signed out.")
            onBack()
        }
    }

    BackHeaderScreen(title = "Change password", onBack = { if (!state.loading) onBack() }) {
        Text(
            "Choose a new password with at least ${Validation.MIN_PASSWORD} characters.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        VakuTextField(
            value = current,
            onValueChange = { current = it.take(Validation.MAX_PASSWORD) },
            label = "Current password",
            icon = painterResource(R.drawable.rounded_lock_24),
            isPassword = true,
            keyboardType = KeyboardType.Password,
        )
        VakuTextField(
            value = new,
            onValueChange = { new = it.take(Validation.MAX_PASSWORD) },
            label = "New password",
            icon = painterResource(R.drawable.rounded_lock_24),
            isPassword = true,
            keyboardType = KeyboardType.Password,
        )
        VakuTextField(
            value = confirm,
            onValueChange = { confirm = it.take(Validation.MAX_PASSWORD) },
            label = "Confirm password",
            icon = painterResource(R.drawable.rounded_lock_24),
            isPassword = true,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
            onDone = submit,
            error = mismatch,
        )
        ErrorBanner(if (mismatch) "Passwords don't match." else state.error)
        AuthPrimaryButton("Change password", submit, loading = state.loading, enabled = canSubmit)
    }
}