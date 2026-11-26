package com.example.vaku.ui.presentation.common

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The app's shared motion vocabulary: how long things take, how they ease and how they spring, so new animations feel
 * like one family. Prefer these over ad-hoc numbers.
 */
object Motion {
    // Durations (ms)
    const val Short = 120
    const val Medium = 220
    const val Long = 380

    // Easings
    /** Everyday ease: quick start, soft landing. */
    val Standard = FastOutSlowInEasing
    /** Big movements (screens, sheets): very fast start, long soft landing. */
    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    /** Slides that should pass their target a touch and settle back. */
    val Overshoot = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1.1f)

    // Springs
    /** Settles with one visible wobble: pops, presses, toggles. */
    fun <T> bouncy(): SpringSpec<T> = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)
    /** Barely overshoots: things that follow a finger or snap into place. */
    fun <T> snappy(): SpringSpec<T> = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
    /** No overshoot, relaxed: size and position changes. */
    fun <T> gentle(): SpringSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)
}

/**
 * True when the person has turned system animations off (Developer options / Accessibility "Remove animations").
 * Compose's own animations already jump to the end then; this is for decorative extras (bursts, wobbles) to skip.
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** Shrinks a little while pressed and springs back with a small wobble when let go. */
fun Modifier.pressScale(source: InteractionSource, pressedScale: Float = 0.96f): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "pressScale",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Fades in while rising a little, [index] * 45 ms after the screen it is in appears. Put a rising index on the pieces of a
 * sheet or card (title, body, buttons) and they come in one after another instead of all at once.
 */
fun Modifier.staggerIn(index: Int, rise: Dp = 14.dp): Modifier = composed {
    val reduce = rememberReduceMotion()
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduce) progress.animateTo(1f, tween(Motion.Long, delayMillis = 60 + index * 45, easing = Motion.Emphasized))
    }
    graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * rise.toPx()
    }
}

/** A check mark that draws itself, stroke by stroke, when it first appears. */
@Composable
fun DrawnCheck(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    strokeWidth: Dp = 2.5.dp,
    durationMillis: Int = 320,
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(durationMillis, easing = Motion.Standard)) }
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.2f, h * 0.55f)
            lineTo(w * 0.42f, h * 0.76f)
            lineTo(w * 0.8f, h * 0.3f)
        }
        val measure = PathMeasure().apply { setPath(path, false) }
        val partial = Path()
        measure.getSegment(0f, measure.length * progress.value, partial, true)
        drawPath(
            partial,
            color,
            style = Stroke(strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** A quick ring of small dots flying outward and fading: a little celebration. Plays once when it first appears. */
@Composable
fun SparkBurst(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    count: Int = 10,
) {
    val reduce = rememberReduceMotion()
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduce) progress.animateTo(1f, tween(620, easing = Motion.Emphasized))
    }
    Canvas(modifier.size(size)) {
        val p = progress.value
        if (p >= 1f) return@Canvas
        val centre = Offset(this.size.width / 2f, this.size.height / 2f)
        val reach = this.size.minDimension / 2f
        repeat(count) { i ->
            val angle = (2.0 * PI * i / count).toFloat()
            val r = reach * (0.35f + 0.65f * p)
            drawCircle(
                color = color.copy(alpha = 1f - p),
                radius = (if (i % 2 == 0) 2.6.dp else 1.8.dp).toPx() * (1f - 0.5f * p),
                center = Offset(centre.x + cos(angle) * r, centre.y + sin(angle) * r),
            )
        }
    }
}