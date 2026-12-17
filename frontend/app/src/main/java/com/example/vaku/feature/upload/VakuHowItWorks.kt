package com.example.vaku.feature.upload

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vaku.ui.theme.success

/** One numbered step, used by the signed-out screen and the "How it works" sheet. */
@Composable
internal fun HowStep(number: Int, title: String, detail: String) {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier.size(36.dp).background(colors.success.copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.success)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

/** Signed out: how search works in three steps, the privacy note, then sign up or log in. */
@Composable
internal fun GuestHowItWorks(onLogin: () -> Unit, onSignUp: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Three steps to find anything", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        listOf(
            "Create a free account" to "Sign up, then search from this phone.",
            "Choose your albums" to "Include only the ones you want searchable.",
            "Describe a photo" to "Use your own words, like “sunset at the beach”.",
        ).forEachIndexed { i, (title, detail) ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceVariant, shape)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.4f), shape)
                    .padding(16.dp),
            ) { HowStep(i + 1, title, detail) }
        }
        Text(
            "Vaku Search works online and never saves your photos. It isn’t a backup, so keep your own copy.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = onSignUp, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Get started")
        }
        TextButton(onClick = onLogin, modifier = Modifier.fillMaxWidth()) { Text("I have an account") }
    }
}