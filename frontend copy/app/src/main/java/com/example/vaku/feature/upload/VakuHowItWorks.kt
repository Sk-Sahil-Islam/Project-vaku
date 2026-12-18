package com.example.vaku.feature.upload

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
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

/**
 * Signed out: how search works in three steps, the privacy note, then sign up or log in.
 * While [glow] is true, "Get started" is scrolled into view (clear of [bottomInset]) and shines, then
 * [onGlowDone] is called.
 */
@Composable
internal fun GuestHowItWorks(
    onLogin: () -> Unit,
    onSignUp: () -> Unit,
    glow: Boolean,
    onGlowDone: () -> Unit,
    bottomInset: Dp,
) {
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
        GetStartedButton(onSignUp, glow, onGlowDone, bottomInset)
        TextButton(onClick = onLogin, modifier = Modifier.fillMaxWidth()) { Text("I have an account") }
    }
}

/** The sign-up button. On [glow] a band of light sweeps across it twice while a soft halo fades in and out. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GetStartedButton(onClick: () -> Unit, glow: Boolean, onGlowDone: () -> Unit, bottomInset: Dp) {
    val halo = MaterialTheme.colorScheme.primary
    val time = remember { Animatable(0f) }
    val requester = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // Room below the button, so it doesn't end up behind the bottom bar
    val below by rememberUpdatedState(with(LocalDensity.current) { (bottomInset + 24.dp).toPx() })
    val done by rememberUpdatedState(onGlowDone)

    LaunchedEffect(glow) {
        if (!glow) return@LaunchedEffect
        // finally: a scroll by hand can cancel this, and the next tap must still be able to replay it
        try {
            requester.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + below))
            time.snapTo(0f)
            time.animateTo(1f, tween(1800, easing = LinearEasing))
        } finally {
            done()
        }
    }

    Button(
        onClick = onClick,
        shape = CircleShape,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .bringIntoViewRequester(requester)
            .onSizeChanged { size = it }
            .drawBehind {
                val t = time.value
                val strength = minOf(t / 0.2f, (1f - t) / 0.25f, 1f).coerceAtLeast(0f)
                if (strength == 0f) return@drawBehind
                // Stacked pills, each a bit larger, make a soft edge that works on every Android version
                // Kept small and faint: 5 layers reaching 6dp out, not the earlier 8 reaching 12dp
                repeat(5) { i ->
                    val grow = (i + 1) * 1.2.dp.toPx()
                    drawRoundRect(
                        halo.copy(alpha = 0.04f * strength),
                        topLeft = Offset(-grow, -grow),
                        size = Size(this.size.width + grow * 2, this.size.height + grow * 2),
                        cornerRadius = CornerRadius(this.size.height / 2 + grow),
                    )
                }
            }
            .clip(CircleShape)
            .drawWithContent {
                drawContent()
                val t = time.value
                if (t <= 0f || t >= 1f) return@drawWithContent
                val sweep = FastOutSlowInEasing.transform((t * 2f) % 1f)
                val band = 70.dp.toPx()
                val x = -band * 1.5f + sweep * (this.size.width + band * 2f)
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.8f), Color.Transparent),
                        start = Offset(x, 0f),
                        end = Offset(x + band, this.size.height * 0.4f),
                    ),
                )
            },
    ) {
        Text("Get started")
    }
}