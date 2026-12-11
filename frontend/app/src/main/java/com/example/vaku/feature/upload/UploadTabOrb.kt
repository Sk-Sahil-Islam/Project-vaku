package com.example.vaku.feature.upload

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.vaku.R
import com.example.vaku.feature.upload.JobStatus
import com.example.vaku.feature.upload.UploadJob
import com.example.vaku.feature.upload.UploadState
import com.example.vaku.ui.theme.Mint
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
import com.example.vaku.ui.components.Motion
import com.example.vaku.ui.components.rememberReduceMotion

/** What the Upload tab shows. null = nothing is uploading: the tab is its normal icon. */
@Immutable
sealed interface UploadTabStatus {
    /** The active upload job. [fraction] is 0..1. */
    data class Uploading(val fraction: Float, val paused: Boolean, val waiting: Boolean) : UploadTabStatus

    /** The upload just finished: the liquid is full, a tick draws itself and a few sparks fly. */
    data class Done(val total: Int) : UploadTabStatus
}

private const val DoneHoldMillis = 1700L

/**
 * Turns the upload queue into what the Upload tab shows. When the queue empties after a job that finished all its
 * photos, [UploadTabStatus.Done] stays for a moment (the celebration). A job that was cancelled part-way, or that had
 * failures, just leaves.
 */
@Composable
fun rememberUploadTabStatus(upload: UploadState): UploadTabStatus? {
    var lastJob by remember { mutableStateOf<UploadJob?>(null) }
    var finishedJob by remember { mutableStateOf<UploadJob?>(null) }
    val active = upload.active
    LaunchedEffect(active) {
        if (active != null) {
            lastJob = active
            finishedJob = null
        }
    }
    LaunchedEffect(upload.running) {
        if (!upload.running) {
            val last = lastJob
            if (last != null && last.failed == 0 && last.done > 0 && last.done >= last.total) {
                finishedJob = last
                delay(DoneHoldMillis)
                finishedJob = null
            }
            lastJob = null
        }
    }
    return when {
        upload.running && active != null -> UploadTabStatus.Uploading(
            fraction = active.fraction,
            paused = active.status == JobStatus.Paused,
            waiting = active.status == JobStatus.Waiting,
        )
        finishedJob != null -> UploadTabStatus.Done(finishedJob!!.total)
        else -> null
    }
}

private enum class Glyph { Cloud, Pause, Check }

private val OrbSize = 38.dp
private val GlyphSize = 22.dp
/** The orb's disc in the dark theme. The bar uses a light neutral disc in the light theme. */
internal val OrbBase = Color(0xFF142030)
private val OnLiquid = Color(0xFF06382D)     // dark teal glyph where the mint liquid is behind it

private class LastTabStatus { var value: UploadTabStatus? = null }

/**
 * The Upload tab's icon while photos are going up: a round navy orb (no border) with two mint waves that rise with the
 * job. The glyph is white on the dry part and dark teal where the liquid is. When the job completes the liquid tops up,
 * the tick draws itself and the orb pulses; afterwards the liquid drains and [shown] fades the orb back to the tab's
 * normal icon.
 *
 * [shown] is 0..1 and is owned by the bar, which also fades the normal icon with it. The spark burst is drawn by the
 * bar too, because the tab clips what it holds.
 */
@Composable
fun UploadTabOrb(
    status: UploadTabStatus?,
    shown: Float,
    modifier: Modifier = Modifier,
    /** Glyph colour on the dry part: the tab's own icon colour. */
    glyphColor: Color = Color.White,
    baseColor: Color = OrbBase,
) {
    val last = remember { LastTabStatus() }
    if (status != null) last.value = status
    val content = last.value
    val active = status != null

    val paused = active && content is UploadTabStatus.Uploading && content.paused
    val isDone = active && content is UploadTabStatus.Done
    val glyph = when {
        isDone -> Glyph.Check
        paused -> Glyph.Pause
        else -> Glyph.Cloud
    }
    val target = when {
        !active -> 0f
        content is UploadTabStatus.Done -> 1f
        content is UploadTabStatus.Uploading -> content.fraction.coerceAtLeast(0.04f)
        else -> 0f
    }
    val level by animateFloatAsState(
        target, tween(if (active) 450 else 600, easing = Motion.Standard), label = "uploadTabLevel",
    )
    val liquid by animateColorAsState(
        if (paused) lerp(Mint, Color(0xFF8A9A96), 0.6f) else Mint, tween(400), label = "uploadTabLiquid",
    )
    val aCloud by animateFloatAsState(if (glyph == Glyph.Cloud) 1f else 0f, tween(220), label = "uCloud")
    val aPause by animateFloatAsState(if (glyph == Glyph.Pause) 1f else 0f, tween(220), label = "uPause")
    val aCheck by animateFloatAsState(if (glyph == Glyph.Check) 1f else 0f, tween(220), label = "uCheck")

    val checkDraw = remember { Animatable(0f) }
    LaunchedEffect(isDone) {
        if (isDone) checkDraw.animateTo(1f, tween(320, delayMillis = 150, easing = Motion.Standard))
        else checkDraw.animateTo(0f, tween(250))
    }

    // A small pulse when the job completes
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(isDone) {
        if (isDone) {
            pulse.animateTo(1.08f, tween(140))
            pulse.animateTo(1f, Motion.bouncy())
        }
    }

    // Wave clock in seconds. It stops while paused, while the orb is hidden and with "remove animations".
    val reduce = rememberReduceMotion()
    var phase by remember { mutableFloatStateOf(0f) }
    val running = shown > 0.01f && !paused && !reduce
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var prev = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            phase += (now - prev) / 1_000_000_000f
            prev = now
        }
    }

    val cloudIcon = painterResource(R.drawable.rounded_cloud_upload_24)
    val backWave = remember { Path() }
    val frontWave = remember { Path() }

    Canvas(
        modifier
            .size(OrbSize)
            .graphicsLayer {
                alpha = shown
                scaleX = pulse.value
                scaleY = pulse.value
            }
            .clip(CircleShape)
            .background(baseColor),
    ) {
        val w = size.width
        val h = size.height
        val twoPi = (2.0 * PI).toFloat()
        val lvl = level.coerceIn(0f, 1f)

        val ampBack = 2.6.dp.toPx()
        val ampFront = 2.1.dp.toPx()
        // surface line: just below the orb at 0, just above it at 1, so the waves never leave a gap at either end
        fun surface(amp: Float) = (h + amp) - (h + 2 * amp) * lvl
        buildWave(backWave, w, h, surface(ampBack), ampBack, phase * twoPi / 1.9f)
        buildWave(frontWave, w, h, surface(ampFront), ampFront, 2.2f - phase * twoPi / 2.9f)
        drawPath(backWave, liquid.copy(alpha = 0.50f))
        drawPath(frontWave, liquid.copy(alpha = 0.92f))

        // White glyph on the dry part, dark teal glyph where the liquid is
        drawGlyphs(glyphColor, aCloud, aPause, aCheck, checkDraw.value, cloudIcon)
        clipPath(frontWave) {
            drawGlyphs(OnLiquid, aCloud, aPause, aCheck, checkDraw.value, cloudIcon)
        }
    }
}

private fun buildWave(path: Path, w: Float, h: Float, y0: Float, amp: Float, phase: Float) {
    val steps = 32
    val twoPi = (2.0 * PI).toFloat()
    path.rewind()
    path.moveTo(0f, h + 1f)
    for (i in 0..steps) {
        path.lineTo(w * i / steps, y0 + amp * sin(twoPi * i / steps + phase))
    }
    path.lineTo(w, h + 1f)
    path.close()
}

private fun DrawScope.drawGlyphs(
    tint: Color,
    aCloud: Float,
    aPause: Float,
    aCheck: Float,
    checkProgress: Float,
    cloud: Painter,
) {
    val g = GlyphSize.toPx()
    val left = (size.width - g) / 2f
    val top = (size.height - g) / 2f
    translate(left, top) {
        if (aCloud > 0.01f) with(cloud) { draw(Size(g, g), alpha = aCloud, colorFilter = ColorFilter.tint(tint)) }
        if (aPause > 0.01f) {
            val barW = 3.dp.toPx()
            val barH = 12.dp.toPx()
            val gap = 4.dp.toPx()
            val x0 = (g - (2 * barW + gap)) / 2f
            val y0 = (g - barH) / 2f
            val r = CornerRadius(barW / 2f)
            drawRoundRect(tint.copy(alpha = aPause), Offset(x0, y0), Size(barW, barH), r)
            drawRoundRect(tint.copy(alpha = aPause), Offset(x0 + barW + gap, y0), Size(barW, barH), r)
        }
        if (aCheck > 0.01f) {
            val full = Path().apply {
                moveTo(g * 0.2f, g * 0.55f)
                lineTo(g * 0.42f, g * 0.76f)
                lineTo(g * 0.8f, g * 0.3f)
            }
            val measure = PathMeasure().apply { setPath(full, false) }
            val part = Path()
            measure.getSegment(0f, measure.length * checkProgress, part, true)
            drawPath(
                part,
                tint.copy(alpha = aCheck),
                style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}