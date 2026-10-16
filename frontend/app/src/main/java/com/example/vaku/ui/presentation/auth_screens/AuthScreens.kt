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
import com.example.vaku.ui.presentation.common.PrimaryButton
import com.example.vaku.ui.presentation.common.VakuLogo
import com.example.vaku.ui.presentation.common.VakuTextField
import com.example.vaku.ui.theme.NavyGradient
import com.example.vaku.ui.theme.Sky
import kotlinx.coroutines.delay
import com.example.vaku.R

@Composable
private fun AuthScaffold(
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
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    // Fake network call. Replace with your auth repository.
    LaunchedEffect(loading) {
        if (loading) { delay(1200); loading = false; onSignedIn() }
    }

    AuthScaffold(title = "Welcome back", subtitle = "Sign in to search your photos by memory.") {
        VakuTextField(email, { email = it }, "Email", painterResource(R.drawable.rounded_mail_24), keyboardType = KeyboardType.Email)
        VakuTextField(
            password, { password = it }, "Password", painterResource(R.drawable.rounded_lock_24),
            isPassword = true, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done,
        )
        TextButton(onClick = { }, modifier = Modifier.align(Alignment.End)) {
            Text("Forgot password?", color = MaterialTheme.colorScheme.secondary)
        }
        PrimaryButton("Sign in", onClick = { loading = true }, loading = loading, enabled = email.isNotBlank() && password.length >= 6)
        OrDivider()
        GoogleButton(onClick = onSignedIn)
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
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var agreed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(loading) {
        if (loading) { delay(1200); loading = false; onSignedUp() }
    }

    val valid = name.isNotBlank() && email.contains("@") && password.length >= 8 && agreed

    AuthScaffold(title = "Create your account", subtitle = "Find any moment just by describing it.") {
        VakuTextField(name, { name = it }, "Full name", painterResource(R.drawable.rounded_person_24))
        VakuTextField(email, { email = it }, "Email", painterResource(R.drawable.rounded_mail_24), keyboardType = KeyboardType.Email)
        VakuTextField(
            password, { password = it }, "Password (8+ characters)", painterResource(R.drawable.rounded_lock_24),
            isPassword = true, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = agreed, onCheckedChange = { agreed = it })
            Text(
                "I agree to the Terms and Privacy Policy. I choose which albums Vaku can read.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        PrimaryButton("Create account", onClick = { loading = true }, loading = loading, enabled = valid)
        OrDivider()
        GoogleButton(onClick = onSignedUp)
        Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            Text("Already have an account?", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onGoToSignIn) { Text("Sign in", fontWeight = FontWeight.SemiBold) }
        }
    }
}