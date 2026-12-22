package com.example.vaku.ui.components

import com.example.vaku.ui.theme.isDark
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.vaku.ui.theme.Mint

/*
 * Loading skeletons (Collections, Vaku Search): mint blocks with one soft highlight sweeping across all of them, laid
 * out with the same paddings, spacing and heights as the real content so the real content can fade in right on top.
 *
 *   val palette = rememberSkeletonPalette(dark)
 *   val sweep by rememberSkeletonSweep()
 *   Box(Modifier.fillMaxSize().skeletonShimmer(sweep, palette.glint)) { ...blocks drawn with palette.block / tile... }
 */

/** The colours of a skeleton. Opaque (mint mixed into the screen background) so the highlight can sit on top. */
@Immutable
class SkeletonPalette(
    /** Text bars, icon discs, covers. */
    val block: Color,
    /** Cards: a little lighter than what is inside them. */
    val tile: Color,
    /** The moving highlight. */
    val glint: Color,
)

@Composable
fun rememberSkeletonPalette(dark: Boolean = MaterialTheme.colorScheme.isDark): SkeletonPalette {
    val background = MaterialTheme.colorScheme.background
    return remember(background, dark) {
        SkeletonPalette(
            block = lerp(background, Mint, if (dark) 0.20f else 0.22f),
            tile = lerp(background, Mint, if (dark) 0.11f else 0.12f),
            glint = if (dark) Mint.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.65f),
        )
    }
}

/** 0..1, restarting every 1.6 s. Feed it to [skeletonShimmer]. */
@Composable
fun rememberSkeletonSweep(label: String = "skeleton"): State<Float> =
    rememberInfiniteTransition(label = label).animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "${label}Sweep",
    )

/**
 * Draws everything inside into its own layer first, so the highlight (SrcAtop) only lands on the blocks and not on the
 * screen background behind them.
 */
fun Modifier.skeletonShimmer(sweep: Float, glint: Color): Modifier = this
    .clipToBounds()
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val band = size.width * 0.7f
        val startX = -band + (size.width + band) * sweep
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color.Transparent, glint, Color.Transparent),
                start = Offset(startX, 0f),
                end = Offset(startX + band, band * 0.35f),
            ),
            blendMode = BlendMode.SrcAtop,
        )
    }

/**
 * A placeholder bar exactly as tall as one line of real text in [style]: an invisible one-line Text gives the line box
 * and the bar is drawn centred in it, so it lines up with the real text whatever the font size setting is.
 */
@Composable
fun SkeletonLine(style: TextStyle, width: Dp, bar: Dp, color: Color) {
    Text(
        text = "\u00A0",
        style = style,
        color = Color.Transparent,
        maxLines = 1,
        modifier = Modifier.width(width).drawBehind {
            val h = minOf(bar.toPx(), size.height)
            drawRoundRect(
                color = color,
                topLeft = Offset(0f, (size.height - h) / 2f),
                size = Size(size.width, h),
                cornerRadius = CornerRadius(minOf(6.dp.toPx(), h / 2f)),
            )
        },
    )
}
