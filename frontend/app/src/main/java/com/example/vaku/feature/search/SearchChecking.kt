package com.example.vaku.feature.search

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.example.vaku.ui.components.Motion
import com.example.vaku.ui.components.rememberReduceMotion
import kotlin.math.sin
import kotlinx.coroutines.delay
import com.example.vaku.feature.home.HomeScreen

/** What the search pill shows while photos are checked: HomeScreen builds one from the indexer (null = not checking). */
@Immutable
data class SearchChecking(val done: Int, val total: Int, val hashing: Boolean) {
    /** Hashing reports a real count, so the ring follows it. */
    val measured: Boolean get() = hashing && total > 0

    /** 0..1 for the ring. Everything hashed, waiting for the server: full (it breathes). Nothing counted yet: 0 (it orbits). */
    val fraction: Float
        get() = when {
            measured -> (done / total.toFloat()).coerceIn(0f, 1f)
            total > 0 -> 1f
            else -> 0f
        }
}

enum class CheckPhase { Idle, Working, Complete }

/** A check shorter than this just ends: no celebration for something that flickered by. */
private const val MinCelebrateMillis = 1200L
private const val CompleteHoldMillis = 1900L

/**
 * State of the checking ring + status text on the search pill:
 *  Working  - a short arc orbits while nothing is counted yet, then a real ring fills as photos are hashed
 *             (it breathes while the server check runs afterwards)
 *  Complete - the ring closes, flashes, the pill pulses, the magnifier turns into a tick and sparks fly
 *  Idle     - nothing is drawn
 */
@Stable
class CheckUi(
    val phase: CheckPhase,
    /** Last known numbers (kept while the pill animates back to normal). */
    val info: SearchChecking?,
    val fraction: State<Float>,
    val ringAlpha: State<Float>,
    /** 1 -> 0 over half a second when the check completes. Drives the flash, the thick stroke and the pill's pulse. */
    val flash: State<Float>,
    /** Seconds. Runs only while Working; drives the orbit, the breathing, the wiggle and the dots. */
    val clock: State<Float>,
    val reduceMotion: Boolean,
)

@Composable
fun rememberCheckUi(checking: SearchChecking?): CheckUi {
    val reduce = rememberReduceMotion()
    val holder = remember { arrayOfNulls<SearchChecking>(1) }
    if (checking != null) holder[0] = checking
    val working = checking != null

    var phase by remember { mutableStateOf(CheckPhase.Idle) }
    var startedAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(working) {
        if (working) {
            phase = CheckPhase.Working
            startedAt = System.currentTimeMillis()
        } else if (phase == CheckPhase.Working) {
            if (System.currentTimeMillis() - startedAt >= MinCelebrateMillis) {
                phase = CheckPhase.Complete
                delay(CompleteHoldMillis)
            }
            phase = CheckPhase.Idle
        }
    }

    val target = when (phase) {
        CheckPhase.Complete -> 1f
        CheckPhase.Working -> checking?.fraction ?: holder[0]?.fraction ?: 0f
        CheckPhase.Idle -> 0f
    }
    val fraction = animateFloatAsState(target, tween(450, easing = Motion.Standard), label = "checkFraction")
    val ringAlpha = animateFloatAsState(if (phase == CheckPhase.Idle) 0f else 1f, tween(350), label = "checkRingAlpha")

    val flash = remember { Animatable(0f) }
    LaunchedEffect(phase == CheckPhase.Complete) {
        if (phase == CheckPhase.Complete) {
            flash.snapTo(1f)
            flash.animateTo(0f, tween(500, easing = Motion.Emphasized))
        }
    }

    // One clock for everything that loops. It stops with the work (and with "remove animations").
    val clock = remember { mutableFloatStateOf(0f) }
    val ticking = phase == CheckPhase.Working && !reduce
    LaunchedEffect(ticking) {
        if (!ticking) return@LaunchedEffect
        var prev = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            clock.floatValue += (now - prev) / 1_000_000_000f
            prev = now
        }
    }

    return remember(phase, holder[0], reduce) {
        CheckUi(phase, holder[0], fraction, ringAlpha, flash.asState(), clock, reduce)
    }
}

/** The pill's outline, clockwise, starting at the left end of the pill (by the magnifier). */
private fun pillPath(w: Float, h: Float, inset: Float): Path {
    val top = inset
    val bottom = h - inset
    val r = (bottom - top) / 2f
    val left = inset
    val right = w - inset
    return Path().apply {
        moveTo(left, top + r)                                              // leftmost point
        arcTo(Rect(left, top, left + 2 * r, bottom), 180f, 90f, false)    // up and round the top-left corner
        lineTo(right - r, top)                                             // along the top edge
        arcTo(Rect(right - 2 * r, top, right, bottom), -90f, 180f, false) // round the right end
        lineTo(left + r, bottom)                                           // back along the bottom edge
        arcTo(Rect(left, top, left + 2 * r, bottom), 90f, 90f, false)     // up the bottom-left corner to the start
        close()
    }
}

private fun DrawScope.segment(measure: PathMeasure, dest: Path, from: Float, to: Float, brush: Brush, alpha: Float, width: Float) {
    dest.rewind()
    val len = measure.length
    if (to <= from) return
    if (to <= len) {
        measure.getSegment(from, to, dest, true)
    } else {
        // wraps past the start of the outline
        measure.getSegment(from, len, dest, true)
        measure.getSegment(0f, to - len, dest, true)
    }
    drawPath(dest, brush, alpha = alpha.coerceIn(0f, 1f), style = Stroke(width, cap = StrokeCap.Round))
}

/**
 * Draws the checking ring just inside the pill's rim. Put it AFTER the glass / clip modifiers, so it is clipped to the
 * pill and sits on top of the text.
 */
fun Modifier.checkRing(ui: CheckUi, trackColor: Color, colors: List<Color>): Modifier = drawWithContent {
    drawContent()
    val alpha = ui.ringAlpha.value
    if (alpha <= 0.01f) return@drawWithContent

    val flash = ui.flash.value
    val width = 2.5.dp.toPx() * (1f + flash)
    val path = pillPath(size.width, size.height, 1.dp.toPx() + width / 2f)
    val measure = PathMeasure().apply { setPath(path, false) }
    val len = measure.length
    val dest = Path()

    drawPath(path, trackColor.copy(alpha = trackColor.alpha * alpha), style = Stroke(1.5.dp.toPx()))

    // Blue at the left end of the pill, mint at the right; both whiten for the flash on completion
    val brush = Brush.horizontalGradient(colors.map { lerp(it, Color.White, 0.7f * flash) }, startX = 0f, endX = size.width)
    val clock = ui.clock.value
    val working = ui.phase == CheckPhase.Working
    val waitingForCount = working && (ui.info?.total ?: 0) == 0
    when {
        // Nothing counted yet: a short arc orbits the pill
        waitingForCount -> {
            val start = if (ui.reduceMotion) 0f else ((clock * 0.9f) % 1f) * len
            segment(measure, dest, start, start + len * 0.2f, brush, alpha, width)
        }
        // Hashing (a real ring), the server check (full and breathing) and complete (full, flashing)
        else -> {
            val breathe = working && ui.info?.measured != true
            val a = if (breathe && !ui.reduceMotion) 0.65f + 0.35f * sin(clock * 3f) else 1f
            val to = (len * ui.fraction.value).coerceAtLeast(len * 0.02f)
            segment(measure, dest, 0f, to, brush, alpha * a, width)
        }
    }
}

/** Three small dots that pulse one after another: "still working". */
@Composable
fun CheckingDots(ui: CheckUi, colors: List<Color>, modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 22.dp, height = 8.dp)) {
        val r = 2.5.dp.toPx()
        val clock = ui.clock.value
        repeat(3) { i ->
            val a = if (ui.reduceMotion) 0.8f else 0.3f + 0.7f * (0.5f + 0.5f * sin(clock * 5f - i * 0.9f))
            drawCircle(lerp(colors.first(), colors.last(), i / 2f).copy(alpha = a), r, Offset(r + i * 8.dp.toPx(), size.height / 2f))
        }
    }
}

/** The text the pill shows for each state. */
enum class CheckLabel { Idle, Waiting, Count, Done }

fun CheckUi.label(): CheckLabel = when (phase) {
    CheckPhase.Idle -> CheckLabel.Idle
    CheckPhase.Complete -> CheckLabel.Done
    CheckPhase.Working -> if (info?.measured == true) CheckLabel.Count else CheckLabel.Waiting
}

fun CheckUi.countText(): String =
    info?.let { "Checking · %,d of %,d".format(it.done, it.total) } ?: "Checking your photos…"