package com.example.vaku.feature.onboarding

import com.example.vaku.ui.theme.VakuShape
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vaku.ui.theme.Mint
import com.example.vaku.ui.theme.OnNavyCard
import com.example.vaku.ui.theme.OnNavySoft

/** Shared pieces of the two first-launch screens (consent + photo access). Both sit on NavyGradient. */

/** The one-line promise. Keep it in line with the Privacy Policy. */
internal const val NO_SAVE_LINE = "We don’t save your photos"

/**
 * Runs 0 → 1 once when the screen opens (not again after rotation).
 * With "Remove animations" turned on in Android, it finishes at once.
 */
@Composable
internal fun entrance(duration: Int, delay: Int = 0, easing: Easing = LinearOutSlowInEasing): State<Float> {
    var played by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (played) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!played) {
            progress.animateTo(1f, tween(duration, delay, easing))
            played = true
        }
    }
    return progress.asState()
}

/** A frosted card with a mint dot, sliding in from the left after [delay] ms. */
@Composable
internal fun SlideInCard(title: String, delay: Int, body: String? = null) {
    val progress by entrance(duration = 840, delay = delay)
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = progress
                translationX = -32.dp.toPx() * (1f - progress)
            }
            .clip(VakuShape.Medium)
            .background(OnNavyCard)
            .padding(14.dp),
    ) {
        Box(Modifier.padding(top = 5.dp).size(10.dp).clip(CircleShape).background(Mint))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                fontWeight = if (body != null) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = OnNavySoft)
        }
    }
}