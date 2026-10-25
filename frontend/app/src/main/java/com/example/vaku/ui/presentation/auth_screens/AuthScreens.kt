package com.example.vaku.ui.presentation.auth_screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.ui.presentation.common.PrimaryButton
import com.example.vaku.ui.presentation.common.VakuLogo
import com.example.vaku.ui.presentation.common.VakuTextField
import com.example.vaku.ui.theme.NavyGradient
import com.example.vaku.ui.theme.Sky
import kotlinx.coroutines.delay
import com.example.vaku.R

@Composable
internal fun AuthScaffold(
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(NavyGradient)
            .statusBarsPadding(),
    ) {
        // Hero
        Box(Modifier.fillMaxWidth().height(210.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Sky.copy(alpha = 0.14f), radius = 170.dp.toPx(), center = Offset(size.width * 0.95f, 0f))
                drawCircle(Color.White.copy(alpha = 0.06f), radius = 110.dp.toPx(), center = Offset(0f, size.height * 0.9f))
            }
            Column(
                Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.Bottom,
            ) {
                VakuLogo(52.dp)
                Spacer(Modifier.height(18.dp))
                Text(title, style = MaterialTheme.typography.displaySmall, color = Color.White)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.72f))
                Spacer(Modifier.height(16.dp))
            }
        }
        // Form sheet
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun OrDivider() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outline)
        Text(
            "or",
            Modifier.padding(horizontal = 14.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun GoogleButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Text("G", fontWeight = FontWeight.Black, color = Sky, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(10.dp))
        Text("Continue with Google", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SignInScreen(
    onSignedIn: () -> Unit,
    onGoToSignUp: () -> Unit,
    onForgotPassword: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.authenticated.collect { onSignedIn() } }

    AuthScaffold(title = "Welcome back", subtitle = "Sign in to search your photos by memory.") {
        VakuTextField(
            state.email, viewModel::onEmailChange, "Email",
            painterResource(R.drawable.rounded_mail_24), keyboardType = KeyboardType.Email,
        )
        VakuTextField(
            state.password, viewModel::onPasswordChange, "Password", painterResource(R.drawable.rounded_lock_24),
            isPassword = true, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done,
        )
        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = onForgotPassword, modifier = Modifier.align(Alignment.End)) {
            Text("Forgot password?", color = MaterialTheme.colorScheme.secondary)
        }
        PrimaryButton("Sign in", onClick = viewModel::signIn, loading = state.loading, enabled = state.canSignIn)
        OrDivider()
        GoogleButton(onClick = viewModel::signInWithGoogle)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            Text("New to Vaku?", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onGoToSignUp) { Text("Create an account", fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
fun SignUpScreen(
    onSignedUp: () -> Unit,
    onGoToSignIn: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.authenticated.collect { onSignedUp() } }

    AuthScaffold(title = "Create your account", subtitle = "Find any moment just by describing it.") {
        VakuTextField(
            state.email, viewModel::onEmailChange, "Email",
            painterResource(R.drawable.rounded_mail_24), keyboardType = KeyboardType.Email,
        )
        VakuTextField(
            state.password, viewModel::onPasswordChange, "Password (8+ characters)", painterResource(R.drawable.rounded_lock_24),
            isPassword = true, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = state.agreed, onCheckedChange = viewModel::onAgreedChange)
            Text(
                "I agree to the Terms and Privacy Policy. I choose which albums Vaku can read.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        PrimaryButton("Create account", onClick = viewModel::signUp, loading = state.loading, enabled = state.canSignUp)
        OrDivider()
        GoogleButton(onClick = viewModel::signInWithGoogle)
        Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            Text("Already have an account?", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onGoToSignIn) { Text("Sign in", fontWeight = FontWeight.SemiBold) }
        }
    }
}