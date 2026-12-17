package com.example.vaku.feature.search

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vaku.domain.model.LabelProgress
import com.example.vaku.ui.components.glass
import com.example.vaku.ui.components.rememberReduceMotion
import com.example.vaku.ui.theme.Mint
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** How long "Photos are ready" stays on screen before the capsule slides away. */
private const val DONE_HOLD_MS = 2600L

private val MintOnLight = Color(0xFF08785A)
private val RING = 64.dp

private enum class Phase { Hidden, Running, Done }

/** Smooths how fast photos are being analysed, to guess how long is left. */
private class EtaTracker {
    private var lastAt = 0L
    private var lastDone = -1
    private var rate = 0f // photos per millisecond, smoothed
    private var samples = 0

    fun reset() {
        lastDone = -1
        rate = 0f
        samples = 0
    }

    fun update(done: Int) {
        val now = SystemClock.elapsedRealtime()
        if (lastDone < 0 || done < lastDone) {
            lastDone = done
            lastAt = now
            return
        }
        val dd = done - lastDone
        val dt = now - lastAt
        if (dd <= 0 || dt < 400) return // wait for a real step
        val instant = dd.toFloat() / dt
        rate = if (samples == 0) instant else 0.3f * instant + 0.7f * rate
        samples++
        lastDone = done
        lastAt = now
    }

    /** null until there are enough steps to say something sensible. */
    fun remainingMs(total: Int, done: Int): Long? =
        if (samples < 2 || rate <= 0f) null else ((total - done) / rate).toLong().coerceAtLeast(0L)
}

private fun etaLabel(ms: Long): String {
    val s = ((ms + 500) / 1000).toInt()
    return when {
        s < 10 -> "a few sec left"
        s < 55 -> "~${(s + 2) / 5 * 5} sec left"
        s < 3570 -> "~${(s + 30) / 60} min left"
        else -> {
            val m = (s + 30) / 60
            "~${m / 60} h ${m % 60} min left"
        }
    }
}

private class Spark(val angle: Float, val color: Color, val radius: Float, val reach: Float)

// Mint plus a few party colours, so the burst at the end feels like a small celebration
private val SparkColors = listOf(
    Mint, Color(0xFFFF7EB6), Color(0xFF5CB8FF), Color(0xFFFFD25F), Color(0xFFB794FF), Color(0xFFFF9A62),
)
private val Sparks = List(10) { i ->
    Spark(
        angle = Math.toRadians((i * 36 + if (i % 2 == 0) 0 else 9).toDouble()).toFloat(),
        color = SparkColors[i % SparkColors.size],
        radius = if (i % 3 == 0) 4.5f else 3.5f,
        reach = if (i % 2 == 0) 1f else 0.78f,
    )
}

/**
 * "Indexing your photos": a glass capsule with a mint progress ring. While photos are analysed the ring fills (with a
 * glowing dot at its tip); when everything is done the percentage turns into a check mark that pops in, with ripples
 * and a burst of coloured sparks, then the capsule slides away.
 */
@Composable
fun IndexingCapsule(progress: LabelProgress, dark: Boolean, modifier: Modifier = Modifier) {
    var phase by remember { mutableStateOf(Phase.Hidden) }
    // Stays true while the capsule slides away, so it doesn't flip back to "Indexing" on its way out
    var celebrate by remember { mutableStateOf(false) }
    // The last numbers, so the capsule still has something to show while it leaves
    var shown by remember { mutableStateOf(progress) }
    val tracker = remember { EtaTracker() }
    var etaMs by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(progress) {
        when {
            progress.running -> {
                if (phase != Phase.Running) tracker.reset()
                tracker.update(progress.done)
                etaMs = tracker.remainingMs(progress.total, progress.done)
                celebrate = false
                shown = progress
                phase = Phase.Running
            }
            phase == Phase.Running && progress.complete -> {
                shown = progress
                celebrate = true
                etaMs = null
                phase = Phase.Done
                delay(DONE_HOLD_MS)
                phase = Phase.Hidden
            }
            // Stopped before the end (cancelled or failed): nothing to celebrate
            phase == Phase.Running -> phase = Phase.Hidden
        }
    }

    AnimatedVisibility(
        visible = phase != Phase.Hidden,
        modifier = modifier,
        enter = fadeIn(tween(280)) +
                slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it / 2 } +
                scaleIn(tween(420, easing = FastOutSlowInEasing), initialScale = 0.94f),
        exit = fadeOut(tween(300)) +
                slideOutVertically(tween(300, easing = FastOutSlowInEasing)) { it / 3 } +
                scaleOut(tween(300), targetScale = 0.96f),
    ) {
        CapsuleContent(shown, etaMs, celebrate, dark)
    }
}

@Composable
private fun CapsuleContent(progress: LabelProgress, etaMs: Long?, done: Boolean, dark: Boolean) {
    val reduce = rememberReduceMotion()
    val mint = if (dark) Mint else MintOnLight
    val track = if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)

    val target = if (progress.total > 0) (progress.done.toFloat() / progress.total).coerceIn(0f, 1f) else 0f
    val fraction by animateFloatAsState(
        targetValue = if (done) 1f else target,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "indexingFraction",
    )
    // The check mark: springs in with a little overshoot while its stroke is drawn
    val pop by animateFloatAsState(
        targetValue = if (done) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow),
        label = "checkPop",
    )
    val draw by animateFloatAsState(
        targetValue = if (done) 1f else 0f,
        animationSpec = tween(420, delayMillis = 140, easing = FastOutSlowInEasing),
        label = "checkDraw",
    )
    // 0 → 1 once, when everything is done: drives the ripples and sparks
    val burst = remember { Animatable(0f) }
    LaunchedEffect(done, reduce) {
        if (done && !reduce) {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(1100, easing = LinearOutSlowInEasing))
        } else {
            burst.snapTo(0f)
        }
    }
    val breathe = rememberInfiniteTransition(label = "breathe").animateFloat(
        initialValue = 0.15f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glow",
    )
    val percent by remember { derivedStateOf { (fraction * 100).toInt() } }
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh

    Box(Modifier.fillMaxWidth()) {
        // The capsule itself (glass clips to its shape, so the sparks are drawn in a separate layer on top)
        Box(Modifier.matchParentSize().glass(CircleShape, dark, elevation = 8.dp, fill = SolidColor(surface)))

        Row(
            Modifier.padding(start = 12.dp, end = 28.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(RING), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(RING)) {
                    val stroke = 6.dp.toPx()
                    val inset = stroke / 2 + 3.dp.toPx() // room for the glow
                    val d = size.minDimension - inset * 2
                    val topLeft = Offset(inset, inset)
                    val arc = Size(d, d)
                    val sweep = 360f * fraction
                    drawArc(track, 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
                    if (sweep > 0f) {
                        if (!reduce) {
                            // A soft halo: a wider, faint copy of the arc that breathes
                            val halo = if (done) 0.35f else breathe.value
                            drawArc(
                                mint.copy(alpha = halo * 0.7f), -90f, sweep, false, topLeft, arc,
                                style = Stroke(stroke + 6.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                        drawArc(mint, -90f, sweep, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                    // The glowing dot at the tip of the arc, while it is still filling
                    if (!reduce && !done && sweep > 0f && fraction < 0.995f) {
                        val a = Math.toRadians((-90f + sweep).toDouble())
                        val tip = Offset(center.x + d / 2 * cos(a).toFloat(), center.y + d / 2 * sin(a).toFloat())
                        drawCircle(mint.copy(alpha = 0.35f), 8.dp.toPx(), tip)
                        drawCircle(Color.White, 3.dp.toPx(), tip)
                    }
                }
                Text(
                    "$percent%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.graphicsLayer { alpha = (1f - pop * 1.6f).coerceIn(0f, 1f) },
                )
                Canvas(Modifier.size(RING)) {
                    if (pop <= 0.001f) return@Canvas
                    val box = 26.dp.toPx()
                    val o = Offset(center.x - box / 2, center.y - box / 2)
                    fun p(x: Float, y: Float) = Offset(o.x + x / 24f * box, o.y + y / 24f * box)
                    val path = Path().apply {
                        moveTo(p(5f, 12.5f).x, p(5f, 12.5f).y)
                        lineTo(p(9.5f, 17f).x, p(9.5f, 17f).y)
                        lineTo(p(19f, 7.5f).x, p(19f, 7.5f).y)
                    }
                    val measure = PathMeasure().also { it.setPath(path, false) }
                    val part = Path()
                    measure.getSegment(0f, measure.length * draw, part, true)
                    scale(pop, pivot = center) {
                        drawPath(part, mint, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }

            AnimatedContent(
                targetState = done,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    (fadeIn(tween(320, delayMillis = 120)) + slideInVertically(tween(320, delayMillis = 120)) { it / 4 }) togetherWith
                            (fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it / 4 })
                },
                label = "capsuleCopy",
            ) { isDone ->
                Column {
                    Text(
                        if (isDone) "Photos are ready" else "Indexing your photos",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isDone) mint else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (isDone) {
                            "Labels are unlocked"
                        } else {
                            "%,d / %,d · %s".format(progress.done, progress.total, etaMs?.let(::etaLabel) ?: "estimating…")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Ripples and sparks, over everything (not clipped, so they can fly out of the capsule)
        Canvas(Modifier.matchParentSize()) {
            val b = burst.value
            if (b <= 0f || b >= 1f) return@Canvas
            val c = Offset(12.dp.toPx() + RING.toPx() / 2, size.height / 2)
            for (i in 0..1) {
                val t = ((b - i * 0.12f) / (1f - i * 0.12f)).coerceIn(0f, 1f)
                if (t > 0f) {
                    drawCircle(
                        mint.copy(alpha = (1f - t) * 0.7f),
                        radius = RING.toPx() / 2 * (1f + 1.6f * t),
                        center = c,
                        style = Stroke(2.dp.toPx()),
                    )
                }
            }
            val t = ((b - 0.04f) / 0.96f).coerceIn(0f, 1f)
            val eased = 1f - (1f - t).pow(3)
            val from = 34.dp.toPx()
            val to = 84.dp.toPx()
            for (s in Sparks) {
                val dist = (from + (to - from) * eased) * s.reach
                val pos = Offset(c.x + cos(s.angle) * dist, c.y + sin(s.angle) * dist)
                drawCircle(
                    s.color.copy(alpha = (1f - t).coerceIn(0f, 1f)),
                    radius = s.radius.dp.toPx() * (1f - 0.5f * t),
                    center = pos,
                )
            }
        }
    }
}