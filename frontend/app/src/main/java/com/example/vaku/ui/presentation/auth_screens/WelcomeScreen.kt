package com.example.vaku.ui.presentation.auth_screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.vaku.R
import com.example.vaku.ui.presentation.common.VakuLogo
import com.example.vaku.ui.theme.NavyGradient
import com.example.vaku.ui.theme.Sky

private val OnNavy = Color(0xFF0A1F5C)

@Composable
fun WelcomeScreen(
    onLogin: () -> Unit,
    onSignUp: () -> Unit,
    onSkip: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(NavyGradient)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Sky.copy(alpha = 0.16f), radius = 220.dp.toPx(), center = Offset(size.width * 0.95f, 0f))
            drawCircle(Color.White.copy(alpha = 0.06f), radius = 150.dp.toPx(), center = Offset(0f, size.height * 0.75f))
        }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onSkip) {
                    Text("Skip", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
                }
            }

            Spacer(Modifier.weight(1f))

            VakuLogo(64.dp)
            Spacer(Modifier.height(24.dp))
            Text("Welcome to Vaku", style = MaterialTheme.typography.displaySmall, color = Color.White)
            Spacer(Modifier.height(8.dp))
            Text(
                "Find any moment just by describing it.",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.72f),
            )

            Spacer(Modifier.height(28.dp))
            Feature(R.drawable.rounded_search_24, "Search by memory", "Describe a photo and Vaku finds it.")
            Spacer(Modifier.height(14.dp))
            Feature(R.drawable.rounded_shield_24, "You're in control", "You choose which albums Vaku can use.")
            Spacer(Modifier.height(14.dp))
            Feature(R.drawable.rounded_lock_24, "Hidden stays hidden", "Hidden photos are never synced or searched.")

            Spacer(Modifier.weight(1f))

            Button(
                onClick = onSignUp,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = OnNavy),
            ) { Text("Create account", style = MaterialTheme.typography.labelLarge) }

            Spacer(Modifier.height(12.dp))

            OutlinedButton(
                onClick = onLogin,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            ) { Text("I already have an account", style = MaterialTheme.typography.labelLarge) }

            Spacer(Modifier.height(8.dp))
            Text(
                "You can browse your gallery without an account.",
                modifier = Modifier.align(Alignment.CenterHorizontally),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.55f),
            )
        }
    }
}

@Composable
private fun Feature(icon: Int, title: String, body: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(icon), null, Modifier.size(22.dp), tint = Sky) }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.65f))
        }
    }
}