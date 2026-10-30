package com.example.vaku.ui.presentation.common

import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Makes this element swallow touches, so whatever is drawn underneath it (a grid or list scrolling behind a
 * frosted header / bar) can't be tapped, long-pressed or scrolled through the glass. Children that are
 * clickable still get their own events first.
 */
fun Modifier.blockTouchesBehind(): Modifier = pointerInput(Unit) {}

/**
 * Real frosted glass: blurs whatever is behind it (anything drawn inside a hazeSource using the same state),
 * adds a light tint, a bright rim and a soft shadow. Must NOT be placed inside the hazeSource itself.
 */
fun Modifier.hazeGlass(
    hazeState: HazeState,
    shape: Shape,
    isDark: Boolean,
    elevation: Dp = 8.dp,
    blurRadius: Dp = 24.dp,
    /** Opacity of the tint over the blur. null = the normal, airy glass (0.40 dark / 0.50 light). Higher = less see-through. */
    tintAlpha: Float? = null,
): Modifier {
    val tint = if (isDark) Color.Black.copy(alpha = tintAlpha ?: 0.40f) else Color.White.copy(alpha = tintAlpha ?: 0.50f)
    val rim = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = if (isDark) 0.60f else 1f),
            Color.White.copy(alpha = 0.26f),
            Color.White.copy(alpha = if (isDark) 0.42f else 0.90f),
        )
    )
    return this
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.25f),
            spotColor = Color.Black.copy(alpha = 0.25f),
        )
        .clip(shape)
        .blockTouchesBehind()
        .hazeEffect(
            state = hazeState,
            style = HazeStyle(
                blurRadius = blurRadius,
                tint = HazeTint(tint),
                noiseFactor = 0f,
            ),
        )
        .border(1.dp, rim, shape)
}