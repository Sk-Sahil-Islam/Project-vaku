package com.example.vaku.ui.components

import com.example.vaku.ui.theme.VakuShape
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.example.vaku.ui.theme.SnackbarError
import com.example.vaku.ui.theme.SnackbarInfo
import com.example.vaku.ui.theme.SnackbarInk
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.vaku.R
import com.example.vaku.ui.theme.Mint


private enum class Tone { Success, Error, Info }

/** The messages are plain text, so the tone (and the icon colour) is read from the wording. */
private fun toneOf(message: String): Tone {
    val m = message.lowercase().replace('’', '\'')
    val bad = listOf("couldn't", "can't", "isn't", "wasn't", "failed", "error", "unable", "not available", "went wrong", "denied", "needs ")
    val good = listOf(" ready", "saved", "added", "moved", "copied", "restored", "created", "deleted", "removed", "hidden", "updated", "renamed", "done", "pinned", "shared", "signed in", "finished", "password changed")
    return when {
        bad.any { it in m } -> Tone.Error
        good.any { it in m } -> Tone.Success
        else -> Tone.Info
    }
}

/**
 * The app's snackbar host. Messages are a dark rounded card with a tinted badge (a check that draws itself for good news,
 * an info mark otherwise), the text, and the action if there is one. The card rises into place with a small spring and
 * can be swiped away to either side instead of waiting for its timeout.
 */
@Composable
fun VakuSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState, modifier) { data -> SwipeAwaySnackbar(data) }
}

@Composable
private fun SwipeAwaySnackbar(data: SnackbarData) {
    val reduce = rememberReduceMotion()
    val rise = remember { Animatable(if (reduce) 0f else 1f) }          // 1 = below its place, 0 = in place
    LaunchedEffect(Unit) {
        if (!reduce) rise.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 380f))
    }
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { target ->
            if (target != SwipeToDismissBoxValue.Settled) {
                data.dismiss()
                true
            } else {
                false
            }
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {},
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .graphicsLayer {
                val r = rise.value
                translationY = r * 72.dp.toPx()
                val sc = 1f - 0.08f * r.coerceIn(0f, 1f)
                scaleX = sc
                scaleY = sc
                alpha = 1f - 0.7f * r.coerceIn(0f, 1f)
            },
    ) {
        SnackbarCard(data)
    }
}

@Composable
private fun SnackbarCard(data: SnackbarData) {
    val visuals = data.visuals
    val tone = remember(visuals.message) { toneOf(visuals.message) }
    val accent = when (tone) {
        Tone.Success -> Mint
        Tone.Error -> SnackbarError
        Tone.Info -> SnackbarInfo
    }
    val shape = VakuShape.Card
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(14.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(SnackbarInk)
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = if (visuals.actionLabel != null || visuals.withDismissAction) 4.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Badge: a soft circle in the message's colour
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            when (tone) {
                Tone.Success -> DrawnCheck(accent, size = 20.dp, strokeWidth = 2.4.dp, durationMillis = 380)
                else -> Icon(painterResource(R.drawable.rounded_info_24), null, Modifier.size(20.dp), tint = accent)
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            visuals.message,
            Modifier.weight(1f).padding(vertical = 2.dp),
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        visuals.actionLabel?.let { label ->
            TextButton(
                onClick = { data.performAction() },
                colors = ButtonDefaults.textButtonColors(contentColor = accent),
                shape = CircleShape,
            ) { Text(label, fontWeight = FontWeight.SemiBold) }
        }
        if (visuals.withDismissAction) {
            IconButton(onClick = { data.dismiss() }) {
                Icon(painterResource(R.drawable.rounded_close_24), "Dismiss", Modifier.size(18.dp), tint = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}

/**
 * Shows one message at a time in a [VakuSnackbarHost]: a new message replaces the one on screen. Give [undo] to add an
 * "Undo" action; it is called if the person taps it.
 *
 *   val snackbar = remember { SnackbarHostState() }
 *   val notify = rememberNotifier(snackbar)
 *   notify("Moved 3 photos to Hidden") { viewModel.unhide(ids) }
 */
@Stable
class Notifier internal constructor(
    private val host: SnackbarHostState,
    private val scope: CoroutineScope,
) {
    operator fun invoke(message: String, undo: (() -> Unit)? = null) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            val result = host.showSnackbar(
                message,
                actionLabel = if (undo != null) "Undo" else null,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }
}

@Composable
fun rememberNotifier(host: SnackbarHostState): Notifier {
    val scope = rememberCoroutineScope()
    return remember(host, scope) { Notifier(host, scope) }
}