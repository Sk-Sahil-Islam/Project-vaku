package com.example.vaku.ui.presentation.common

import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import java.util.concurrent.ConcurrentHashMap

/**
 * Makes this element swallow touches, so whatever is drawn underneath it (a grid or list scrolling behind a
 * frosted header / bar) can't be tapped, long-pressed or scrolled through the glass. Children that are
 * clickable still get their own events first.
 */
fun Modifier.blockTouchesBehind(): Modifier = pointerInput(Unit) {}

/**
 * Haze 2 compares HazeBlurStyle instances by identity, so building a new one on every recomposition would make
 * every glass node re-resolve its style each time. The glass has only a handful of distinct looks (dark/light x
 * tint x radius), so we build each one once and reuse it.
 */
private data class GlassStyleKey(val blurRadius: Dp, val tint: Color)

private val glassStyleCache = ConcurrentHashMap<GlassStyleKey, HazeBlurStyle>()

private fun glassBlurStyle(blurRadius: Dp, tint: Color): HazeBlurStyle =
    glassStyleCache.getOrPut(GlassStyleKey(blurRadius, tint)) {
        HazeBlurStyle {
            blurRadius(blurRadius)
            colorEffects(listOf(HazeColorEffect.tint(tint)))
            noiseFactor(0f)
        }
    }

/**
 * Style for the floating headers (Home / Collections / Search / Profile): a progressive blur that is strongest at
 * the top of the header and eases off (but stays visible) towards its bottom edge, with the theme background at 80% as tint (the mask
 * fades the tint out too). Remembered, because Haze 2 compares styles by identity.
 */
@Composable
fun rememberHeaderBlurStyle(): HazeBlurStyle {
    val tint = MaterialTheme.colorScheme.background.copy(alpha = 0.80f)
    return remember(tint) {
        HazeBlurStyle {
            blurRadius(16.dp) // peak blur at the top; progressive fades it out, so this is higher than the old flat 8dp
            colorEffects(listOf(HazeColorEffect.tint(tint)))
            progressive(
                HazeProgressive.verticalGradient(
                    startIntensity = 1f, // top of the header
                    endIntensity = 0.4f, // bottom of the header (still some blur there)
                ),
            )
            // Fades the WHOLE effect to fully transparent at the bottom edge, so no hard line is left where the
            // header ends. Eased (several stops) rather than linear so the fade has no visible start/end kink.
            mask(
                Brush.verticalGradient(
                    0.00f to Color.Black,
                    0.50f to Color.Black.copy(alpha = 0.95f),
                    0.75f to Color.Black.copy(alpha = 0.75f),
                    0.90f to Color.Black.copy(alpha = 0.40f),
                    1.00f to Color.Transparent,
                ),
            )
        }
    }
}

/** Blurs whatever is drawn inside a hazeSource with the same state. Use with [rememberHeaderBlurStyle]. */
fun Modifier.hazeHeaderBlur(hazeState: HazeState, style: HazeBlurStyle): Modifier =
    hazeBlur(input = HazeInput.Sources(hazeState), style = style)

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
        .hazeBlur(
            input = HazeInput.Sources(hazeState),
            style = glassBlurStyle(blurRadius, tint),
        )
        .border(1.dp, rim, shape)
}