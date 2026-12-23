package com.example.vaku.feature.auth

import com.example.vaku.ui.theme.VakuShape
import com.example.vaku.ui.theme.StrengthFair
import com.example.vaku.ui.theme.StrengthGood
import com.example.vaku.ui.components.pressScale
import com.example.vaku.ui.components.Motion
import com.example.vaku.ui.components.DrawnCheck
import kotlinx.coroutines.delay
import com.example.vaku.core.common.Validation
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.activity.compose.BackHandler
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.ui.components.LocalThemeReveal
import com.example.vaku.ui.components.VakuLogo
import com.example.vaku.ui.components.VakuTextField

// ───────────────────────────── Scaffold ─────────────────────────────

/** Shared by Sign in, Sign up and Forgot password. Plain app background, follows the in-app theme. */
@Composable
internal fun AuthScaffold(
    title: String,
    subtitle: String,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.padding(start = 0.dp)) {
                    Icon(painterResource(R.drawable.rounded_arrow_back_ios_24), "Back")
                }
            } else {
                VakuLogo(32.dp)
                Spacer(Modifier.width(10.dp))
                Text("Vaku", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(32.dp))

        // The heading changes between forgot-password steps: the old text lifts away, the new one rises in
        AnimatedContent(
            targetState = title to subtitle,
            transitionSpec = {
                (fadeIn(tween(240, delayMillis = 80)) + slideInVertically(tween(280)) { it / 5 }) togetherWith
                        (fadeOut(tween(110)) + slideOutVertically(tween(160)) { -it / 6 }) using
                        SizeTransform(clip = false)
            },
            label = "authHeader",
        ) { (t, sub) ->
            Column {
                Text(t, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(sub, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(28.dp))

        Column(verticalArrangement = Arrangement.spacedBy(14.dp), content = content)

        Spacer(Modifier.height(28.dp))
    }
}

// ───────────────────────────── Shared pieces ─────────────────────────────

@Composable
internal fun AuthPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    enabled: Boolean = true,
    /** Shows a check mark that draws itself instead of the label / spinner. */
    success: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = { if (!loading && !success) onClick() },
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth().height(54.dp).pressScale(interaction),
        shape = CircleShape,
    ) {
        // label -> spinner -> check mark, each one popping in as the last one shrinks away
        AnimatedContent(
            targetState = if (success) 2 else if (loading) 1 else 0,
            transitionSpec = {
                (fadeIn(tween(Motion.Medium, delayMillis = 60)) + scaleIn(tween(Motion.Medium, delayMillis = 60), initialScale = 0.6f)) togetherWith
                        (fadeOut(tween(Motion.Short)) + scaleOut(tween(Motion.Short), targetScale = 0.6f)) using
                        SizeTransform(clip = false)
            },
            label = "authButtonContent",
        ) { mode ->
            when (mode) {
                2 -> DrawnCheck(MaterialTheme.colorScheme.onPrimary, size = 24.dp)
                1 -> CircularProgressIndicator(
                    Modifier.size(22.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.5.dp,
                )
                else -> Text(text, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Quiet text button for secondary actions like "Continue as guest". */
@Composable
internal fun AuthTextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = onClick, modifier = modifier.fillMaxWidth().height(48.dp), shape = CircleShape) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun ErrorBanner(message: String?) {
    val colors = MaterialTheme.colorScheme
    // Keep the last message on screen while the banner folds away
    var last by remember { mutableStateOf(message) }
    LaunchedEffect(message) { if (message != null) last = message }
    AnimatedVisibility(
        visible = message != null,
        enter = expandVertically(tween(Motion.Medium, easing = Motion.Standard)) + fadeIn(tween(Motion.Medium)),
        exit = shrinkVertically(tween(Motion.Short)) + fadeOut(tween(Motion.Short)),
    ) {
        Text(
            message ?: last.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onErrorContainer,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.errorContainer)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

/** How strong a new password is: a bar that fills and changes colour as it gets better, with a one-word verdict. */
@Composable
private fun PasswordStrength(password: String) {
    val colors = MaterialTheme.colorScheme
    val score = remember(password) {
        var s = 0
        if (password.length >= 8) s++
        if (password.length >= 12) s++
        if (password.any { it.isDigit() } && password.any { it.isLetter() }) s++
        if ((password.any { it.isUpperCase() } && password.any { it.isLowerCase() }) || password.any { !it.isLetterOrDigit() }) s++
        s
    }
    val fraction by animateFloatAsState(score / 4f, tween(Motion.Long, easing = Motion.Emphasized), label = "strengthFill")
    val target = when (score) {
        0, 1 -> colors.error
        2 -> StrengthFair
        3 -> StrengthGood
        else -> colors.primary
    }
    val barColor by animateColorAsState(target, tween(Motion.Long), label = "strengthColor")
    val verdict = when (score) { 0, 1 -> "Weak"; 2 -> "Okay"; 3 -> "Good"; else -> "Strong" }

    AnimatedVisibility(
        visible = password.isNotEmpty(),
        enter = expandVertically(tween(Motion.Medium)) + fadeIn(tween(Motion.Medium)),
        exit = shrinkVertically(tween(Motion.Short)) + fadeOut(tween(Motion.Short)),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(colors.surfaceVariant)) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(barColor))
            }
            Spacer(Modifier.width(10.dp))
            Text(verdict, style = MaterialTheme.typography.labelMedium, color = barColor)
        }
    }
}

/** Calm note for "if an account exists…" style messages. */
@Composable
internal fun InfoBanner(message: String, icon: Int = R.drawable.rounded_mail_24) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(VakuShape.Control)
            .background(colors.surfaceVariant.copy(alpha = 0.6f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = colors.primary)
        Spacer(Modifier.width(10.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
}

@Composable
internal fun SwitchLine(prompt: String, action: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(prompt, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onClick, shape = CircleShape) {
            Text(action, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ───────────────────────────── Screens ─────────────────────────────

/** The emailed-code step, shown in place of the sign in / sign up fields. */
@Composable
private fun VerifyEmailStep(
    state: AuthUiState,
    viewModel: AuthViewModel,
    done: Boolean,
    buttonModifier: Modifier,
) {
    VakuTextField(
        value = state.code,
        onValueChange = viewModel::onCodeChange,
        label = "6-digit code",
        icon = painterResource(R.drawable.rounded_mail_24),
        keyboardType = KeyboardType.Number,
        imeAction = ImeAction.Done,
        onDone = viewModel::verifyEmail,
        shakeKey = state.error,
    )
    ErrorBanner(state.error)
    AuthPrimaryButton(
        "Verify email", viewModel::verifyEmail, buttonModifier,
        loading = state.loading, enabled = state.canVerify, success = done,
    )
    AuthTextAction(
        if (state.resendSeconds > 0) "Resend code in ${state.resendSeconds}s" else "Resend code",
        viewModel::resendCode,
    )
}

@Composable
fun SignInScreen(
    onSignedIn: () -> Unit,
    onGoToSignUp: () -> Unit,
    onForgotPassword: () -> Unit,
    onContinueAsGuest: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Home opens as a circle growing from the Sign in button
    val reveal = LocalThemeReveal.current
    var buttonCenter by remember { mutableStateOf(Offset.Unspecified) }
    val currentOnSignedIn by rememberUpdatedState(onSignedIn)
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        viewModel.authenticated.collect {
            done = true
            delay(240)   // the button draws its check mark, then Home opens out of it
            val origin = buttonCenter
            if (reveal != null && origin != Offset.Unspecified) reveal.start(origin) { currentOnSignedIn() }
            else currentOnSignedIn()
        }
    }

    BackHandler(enabled = state.verifying) { viewModel.leaveCodeStep() }

    AuthScaffold(
        title = if (state.verifying) "Check your email" else "Welcome back",
        subtitle = if (state.verifying) "Enter the 6-digit code sent to ${state.email.trim()}."
        else "Sign in to search your photos by memory.",
        onBack = if (state.verifying) viewModel::leaveCodeStep else null,
    ) {
        if (state.verifying) {
            VerifyEmailStep(state, viewModel, done, Modifier.onGloballyPositioned { buttonCenter = it.boundsInRoot().center })
            return@AuthScaffold
        }
        VakuTextField(
            value = state.email,
            onValueChange = viewModel::onEmailChange,
            label = "Email",
            icon = painterResource(R.drawable.rounded_mail_24),
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
            shakeKey = state.error,
            valid = Validation.isEmail(state.email),
        )
        VakuTextField(
            value = state.password,
            onValueChange = viewModel::onPasswordChange,
            label = "Password",
            icon = painterResource(R.drawable.rounded_lock_24),
            isPassword = true,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
            onDone = { if (state.canSignIn) viewModel.signIn() },
            shakeKey = state.error,
        )
        ErrorBanner(state.error)

        TextButton(onClick = onForgotPassword, modifier = Modifier.align(Alignment.End), shape = CircleShape) {
            Text("Forgot password?")
        }

        AuthPrimaryButton(
            "Sign in", viewModel::signIn,
            Modifier.onGloballyPositioned { buttonCenter = it.boundsInRoot().center },
            loading = state.loading, enabled = state.canSignIn, success = done,
        )
        AuthTextAction("Continue as guest", onContinueAsGuest)
        SwitchLine("New to Vaku?", "Create an account", onGoToSignUp, Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
fun SignUpScreen(
    onSignedUp: () -> Unit,
    onGoToSignIn: () -> Unit,
    onContinueAsGuest: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reveal = LocalThemeReveal.current
    var buttonCenter by remember { mutableStateOf(Offset.Unspecified) }
    val currentOnSignedUp by rememberUpdatedState(onSignedUp)
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        viewModel.authenticated.collect {
            done = true
            delay(240)   // the button draws its check mark, then Home opens out of it
            val origin = buttonCenter
            if (reveal != null && origin != Offset.Unspecified) reveal.start(origin) { currentOnSignedUp() }
            else currentOnSignedUp()
        }
    }

    BackHandler(enabled = state.verifying) { viewModel.leaveCodeStep() }

    AuthScaffold(
        title = if (state.verifying) "Check your email" else "Create your account",
        subtitle = if (state.verifying) "Enter the 6-digit code sent to ${state.email.trim()}."
        else "Find any moment just by describing it.",
        onBack = if (state.verifying) viewModel::leaveCodeStep else null,
    ) {
        if (state.verifying) {
            VerifyEmailStep(state, viewModel, done, Modifier.onGloballyPositioned { buttonCenter = it.boundsInRoot().center })
            return@AuthScaffold
        }
        VakuTextField(
            value = state.email,
            onValueChange = viewModel::onEmailChange,
            label = "Email",
            icon = painterResource(R.drawable.rounded_mail_24),
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
            shakeKey = state.error,
            valid = Validation.isEmail(state.email),
        )
        VakuTextField(
            value = state.password,
            onValueChange = viewModel::onPasswordChange,
            label = "Password (8+ characters)",
            icon = painterResource(R.drawable.rounded_lock_24),
            isPassword = true,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
            onDone = { if (state.canSignUp) viewModel.signUp() },
            shakeKey = state.error,
        )
        PasswordStrength(state.password)

        ErrorBanner(state.error)

        AuthPrimaryButton(
            "Create account", viewModel::signUp,
            Modifier.onGloballyPositioned { buttonCenter = it.boundsInRoot().center },
            loading = state.loading, enabled = state.canSignUp, success = done,
        )
        AuthTextAction("Continue as guest", onContinueAsGuest)
        SwitchLine("Already have an account?", "Sign in", onGoToSignIn, Modifier.align(Alignment.CenterHorizontally))
    }
}