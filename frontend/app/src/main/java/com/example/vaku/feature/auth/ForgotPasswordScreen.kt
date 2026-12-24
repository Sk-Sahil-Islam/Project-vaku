package com.example.vaku.feature.auth

import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Brush
import com.example.vaku.ui.theme.progressGradient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import com.example.vaku.ui.components.EmptyArt
import com.example.vaku.ui.components.EmptyArtCanvas
import com.example.vaku.ui.components.VakuTextField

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
        StepBars(state.step)

        // Each step slides in from the side it belongs to: forward from the right, back from the left
        AnimatedContent(
            targetState = state.step,
            transitionSpec = {
                val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                (fadeIn(tween(260, delayMillis = 90)) +
                        slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { dir * it / 5 }) togetherWith
                        (fadeOut(tween(120)) +
                                slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { -dir * it / 6 }) using
                        SizeTransform(clip = false)
            },
            label = "resetStep",
        ) { step ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (step) {
                    ResetStep.Email -> {
                        VakuTextField(
                            value = state.email,
                            onValueChange = viewModel::onEmailChange,
                            label = "Email",
                            icon = painterResource(R.drawable.rounded_mail_24),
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
                        EmptyArtCanvas(EmptyArt.Mail, Modifier.align(Alignment.CenterHorizontally), width = 140.dp)
                        // Same wording whether or not the account exists
                        InfoBanner(
                            "If an account exists for ${state.email.trim()}, a code is on its way. " +
                                    "It expires in 10 minutes. Didn't get it? Check your spam folder.",
                        )
                        VakuTextField(
                            value = state.code,
                            onValueChange = viewModel::onCodeChange,
                            label = "6-digit code",
                            icon = painterResource(R.drawable.rounded_lock_24),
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
                            TextButton(onClick = { viewModel.goBack() }, shape = CircleShape) { Text("Change email") }
                            TextButton(onClick = viewModel::sendCode, enabled = state.canResend, shape = CircleShape) {
                                Text(if (state.resendSeconds > 0) "Resend in ${state.resendSeconds}s" else "Resend code")
                            }
                        }
                    }

                    ResetStep.NewPassword -> {
                        VakuTextField(
                            value = state.newPassword,
                            onValueChange = viewModel::onNewPasswordChange,
                            label = "New password (8+ characters)",
                            icon = painterResource(R.drawable.rounded_lock_24),
                            isPassword = true,
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Next,
                        )
                        VakuTextField(
                            value = state.confirmPassword,
                            onValueChange = viewModel::onConfirmPasswordChange,
                            label = "Confirm new password",
                            icon = painterResource(R.drawable.rounded_lock_24),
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
                        EmptyArtCanvas(EmptyArt.PasswordDone, Modifier.align(Alignment.CenterHorizontally), width = 160.dp)
                        InfoBanner(
                            "For your security, you've been signed out of all other devices.",
                            icon = R.drawable.rounded_lock_24,
                        )
                        AuthPrimaryButton("Back to sign in", onBackToSignIn)
                    }
                }
            }
        }
    }
}

/** Three bars that fill as you move through email, code and new password */
@Composable
private fun StepBars(step: ResetStep) {
    val colors = MaterialTheme.colorScheme
    val (blue, green) = colors.progressGradient
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(3) { i ->
            val fill by animateFloatAsState(
                targetValue = if (step.ordinal >= i) 1f else 0f,
                animationSpec = tween(450, easing = FastOutSlowInEasing),
                label = "stepBar$i",
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceVariant),
            ) {
                // Each step takes its third of one blue-to-mint gradient
                Box(
                    Modifier.fillMaxWidth(fill).fillMaxHeight().background(
                        Brush.horizontalGradient(listOf(lerp(blue, green, i / 3f), lerp(blue, green, (i + 1) / 3f))),
                    ),
                )
            }
        }
    }
}