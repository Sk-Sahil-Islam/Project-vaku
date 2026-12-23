package com.example.vaku.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** How slow and how far a [Reveal] travels. Pick one per screen so every screen builds up the same way. */
enum class RevealStyle(val durationMillis: Int, val riseDivisor: Int) {
    /** Welcome / onboarding: slow, rises a quarter of its own height. */
    Hero(durationMillis = 700, riseDivisor = 4),

    /** Overview screens (Collections, Vaku Search): quick, rises a tenth of its own height. */
    Subtle(durationMillis = 320, riseDivisor = 10),
}

/** Fade + rise into place, with a delay so the screen builds up one piece at a time. */
@Composable
fun Reveal(
    visible: Boolean,
    delayMillis: Int,
    modifier: Modifier = Modifier,
    style: RevealStyle = RevealStyle.Subtle,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(style.durationMillis, delayMillis)) +
                slideInVertically(tween(style.durationMillis, delayMillis, FastOutSlowInEasing)) { it / style.riseDivisor },
        exit = ExitTransition.None,
    ) { content() }
}
