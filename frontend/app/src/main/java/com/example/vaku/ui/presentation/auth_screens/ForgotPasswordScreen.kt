package com.example.vaku.ui.presentation.auth_screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.ui.presentation.common.PrimaryButton
import com.example.vaku.ui.presentation.common.VakuTextField

/**
 * Forgot password in three steps on one screen: email -> 6-digit code -> new password.
 * Keeping it on one route means the email and reset token never travel through nav arguments.
 */
@Composable
fun ForgotPasswordScreen(
    onBackToSignIn: () -> Unit,
    viewModel: ForgotPasswordViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Back steps through the flow first; only leaves the screen from the first step.
    BackHandler(enabled = state.step == ResetStep.Code || state.step == ResetStep.NewPassword) {
        viewModel.goBack()
    }

    val (title, subtitle) = when (state.step) {
        ResetStep.Email -> "Forgot password?" to "Enter your email and we'll send you a 6-digit code."
        ResetStep.Code -> "Check your email" to "We sent a code to ${state.email.trim()}. It expires in 10 minutes."
        ResetStep.NewPassword -> "Create new password" to "Choose a password with at least 8 characters."
        ResetStep.Done -> "Password updated" to "You can now sign in with your new password."
    }

    AuthScaffold(title = title, subtitle = subtitle) {
        when (state.step) {
            ResetStep.Email -> {
                VakuTextField(
                    state.email, viewModel::onEmailChange, "Email",
                    painterResource(R.drawable.rounded_mail_24),
                    keyboardType = KeyboardType.Email, imeAction = ImeAction.Done,
                )
                ErrorText(state.error)
                PrimaryButton(
                    "Send code", onClick = viewModel::sendCode,
                    loading = state.loading, enabled = state.canSendCode,
                )
                TextButton(onClick = onBackToSignIn, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Back to sign in", color = MaterialTheme.colorScheme.secondary)
                }
            }

            ResetStep.Code -> {
                VakuTextField(
                    state.code, viewModel::onCodeChange, "6-digit code",
                    painterResource(R.drawable.rounded_lock_24),
                    keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done,
                )
                ErrorText(state.error)
                PrimaryButton(
                    "Verify code", onClick = viewModel::verifyCode,
                    loading = state.loading, enabled = state.canVerify,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { viewModel.goBack() }) { Text("Change email") }
                    TextButton(onClick = viewModel::sendCode, enabled = state.canResend) {
                        Text(if (state.resendSeconds > 0) "Resend in ${state.resendSeconds}s" else "Resend code")
                    }
                }
            }

            ResetStep.NewPassword -> {
                VakuTextField(
                    state.newPassword, viewModel::onNewPasswordChange, "New password (8+ characters)",
                    painterResource(R.drawable.rounded_lock_24),
                    isPassword = true, keyboardType = KeyboardType.Password,
                )
                VakuTextField(
                    state.confirmPassword, viewModel::onConfirmPasswordChange, "Confirm new password",
                    painterResource(R.drawable.rounded_lock_24),
                    isPassword = true, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done,
                )
                if (state.confirmPassword.isNotEmpty() && !state.passwordsMatch) {
                    ErrorText("Passwords don't match.")
                }
                ErrorText(state.error)
                PrimaryButton(
                    "Update password", onClick = viewModel::resetPassword,
                    loading = state.loading, enabled = state.canReset,
                )
            }

            ResetStep.Done -> {
                Icon(
                    painterResource(R.drawable.rounded_check_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp).align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "For your security, you've been signed out of all other devices.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PrimaryButton("Back to sign in", onClick = onBackToSignIn)
            }
        }
    }
}

@Composable
private fun ErrorText(message: String?) {
    message?.let {
        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}