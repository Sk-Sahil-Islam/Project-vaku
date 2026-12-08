package com.example.vaku.ui.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vaku.R
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginRequiredSheet(
    onLogin: () -> Unit,
    onSignUp: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    fun closeThen(action: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            action()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(64.dp).staggerIn(0).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                // The shackle swings open once, a moment after the sheet has slid in
                var shown by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    delay(350)
                    shown = true
                }
                ChangeAnimatedIcon(
                    avd = R.drawable.avd_lock,
                    trigger = shown,
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(16.dp))
            Text("Log in to continue", style = MaterialTheme.typography.titleLarge, modifier = Modifier.staggerIn(1))
            Spacer(Modifier.height(8.dp))
            Text(
                "You're browsing as a guest. Log in or create a free account to use this feature.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.staggerIn(2),
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { closeThen(onLogin) },
                modifier = Modifier.fillMaxWidth().height(52.dp).staggerIn(3),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Log in") }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { closeThen(onSignUp) },
                modifier = Modifier.fillMaxWidth().height(52.dp).staggerIn(4),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Create account") }
            TextButton(onClick = { closeThen {} }) { Text("Not now") }
        }
    }
}