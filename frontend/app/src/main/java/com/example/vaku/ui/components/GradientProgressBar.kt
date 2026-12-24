package com.example.vaku.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.LayoutDirection

/** A rounded progress bar. The gradient runs across the FILLED part, so both colours show at any progress. */
@Composable
fun GradientProgressBar(
    progress: () -> Float,
    colors: List<Color>,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.progressSemantics(progress().coerceIn(0f, 1f))) {
        drawPill(trackColor, 0f, size.width)
        val width = size.width * progress().coerceIn(0f, 1f)
        if (width > 0f) mirrored { drawPill(colors, 0f, maxOf(width, size.height)) }
    }
}

/** For work of unknown length: a gradient segment that keeps sliding along the track. */
@Composable
fun GradientProgressBar(colors: List<Color>, trackColor: Color, modifier: Modifier = Modifier) {
    val position by rememberInfiniteTransition(label = "progress").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "progressPosition",
    )
    Canvas(modifier.progressSemantics()) {
        drawPill(trackColor, 0f, size.width)
        val width = size.width * 0.4f
        val start = position * (size.width + width) - width
        mirrored { clipRect { drawPill(colors, start, width) } }
    }
}

/** Fills from the right in right-to-left languages. */
private fun DrawScope.mirrored(draw: DrawScope.() -> Unit) {
    if (layoutDirection == LayoutDirection.Rtl) scale(-1f, 1f) { draw() } else draw()
}

private fun DrawScope.drawPill(color: Color, start: Float, width: Float) {
    drawRoundRect(color, Offset(start, 0f), Size(width, size.height), CornerRadius(size.height / 2f))
}

private fun DrawScope.drawPill(colors: List<Color>, start: Float, width: Float) {
    drawRoundRect(
        brush = Brush.horizontalGradient(colors, startX = start, endX = start + width),
        topLeft = Offset(start, 0f),
        size = Size(width, size.height),
        cornerRadius = CornerRadius(size.height / 2f),
    )
}