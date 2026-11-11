package com.example.vaku.ui.presentation.auth_screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R

/**
 * Forgot password in three steps on one screen: email -> 6-digit code -> new password.
 *
 * The backend never says whether an email exists, so the wording is always "if an account exists…".
 * The same message is shown for registered and unregistered emails.
 */
@Composable
fun ForgotPasswordScreen(
    onBackToSignIn: () -> Unit,
    viewModel: ForgotPasswordViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    // Back steps through the flow first; only leaves the screen from the first step.
    BackHandler(enabled = state.step == ResetStep.Code || state.step == ResetStep.NewPassword) {
        viewModel.goBack()
    }

    val (title, subtitle) = when (state.step) {
        ResetStep.Email -> "Forgot password?" to "Enter the email you signed up with and we'll help you reset it."
        ResetStep.Code -> "Check your email" to "Enter the 6-digit code we sent to ${state.email.trim()}."
        ResetStep.NewPassword -> "New password" to "Choose a password with at least 8 characters."
        ResetStep.Done -> "Password updated" to "You can now sign in with your new password."
    }

    AuthScaffold(
        title = title,
        subtitle = subtitle,
        onBack = if (state.step == ResetStep.Done) null else {
            { if (state.step == ResetStep.Email) onBackToSignIn() else viewModel.goBack() }
        },
    ) {
        when (state.step) {
            ResetStep.Email -> {
                AuthField(
                    value = state.email,
                    onValueChange = viewModel::onEmailChange,
                    placeholder = "Email",
                    icon = R.drawable.rounded_mail_24,
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Done,
                    onDone = { if (state.canSendCode) viewModel.sendCode() },
                )
                InfoBanner("If an account exists for this email, we'll send a 6-digit code to it.")
                ErrorBanner(state.error)
                AuthPrimaryButton(
                    "Send code", viewModel::sendCode,
                    loading = state.loading, enabled = state.canSendCode,
                )
                AuthTextAction("Back to sign in", onBackToSignIn)
            }

            ResetStep.Code -> {
                // Same wording whether or not the account exists
                InfoBanner(
                    "If an account exists for ${state.email.trim()}, a code is on its way. " +
                            "It expires in 10 minutes. Didn't get it? Check your spam folder.",
                )
                AuthField(
                    value = state.code,
                    onValueChange = viewModel::onCodeChange,
                    placeholder = "6-digit code",
                    icon = R.drawable.rounded_lock_24,
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = ImeAction.Done,
                    onDone = { if (state.canVerify) viewModel.verifyCode() },
                )
                ErrorBanner(state.error)
                AuthPrimaryButton(
                    "Verify code", viewModel::verifyCode,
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
                AuthField(
                    value = state.newPassword,
                    onValueChange = viewModel::onNewPasswordChange,
                    placeholder = "New password (8+ characters)",
                    icon = R.drawable.rounded_lock_24,
                    isPassword = true,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next,
                )
                AuthField(
                    value = state.confirmPassword,
                    onValueChange = viewModel::onConfirmPasswordChange,
                    placeholder = "Confirm new password",
                    icon = R.drawable.rounded_lock_24,
                    isPassword = true,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    onDone = { if (state.canReset) viewModel.resetPassword() },
                )
                if (state.confirmPassword.isNotEmpty() && !state.passwordsMatch) {
                    ErrorBanner("Passwords don't match.")
                }
                ErrorBanner(state.error)
                AuthPrimaryButton(
                    "Update password", viewModel::resetPassword,
                    loading = state.loading, enabled = state.canReset,
                )
            }

            ResetStep.Done -> {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(colors.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.rounded_check_24), null, Modifier.size(36.dp), tint = colors.primary)
                }
                InfoBanner(
                    "For your security, you've been signed out of all other devices.",
                    icon = R.drawable.rounded_lock_24,
                )
                AuthPrimaryButton("Back to sign in", onBackToSignIn)
            }
        }
    }
}