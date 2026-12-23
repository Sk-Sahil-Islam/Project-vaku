package com.example.vaku.feature.search

import androidx.compose.ui.graphics.Brush
import com.example.vaku.ui.theme.progressColors
import com.example.vaku.ui.theme.CelebrationColors
import com.example.vaku.ui.theme.MintOnLight
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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

private val RING = 64.dp

private enum class Phase { Hidden, Running, Done }

/** The three sizes: just the progress ring, the capsule, and the sheet that explains why. */
private enum class Level { Ring, Capsule, Sheet }

/** Kept outside the composable, so a collapsed capsule stays collapsed when Search is opened again. */
private var rememberedLevel by mutableStateOf(Level.Capsule)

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
        rate = if (samples == 0) instant else 0.15f * instant + 0.85f * rate
        samples++
        lastDone = done
        lastAt = now
    }

    /** null until there are enough steps to say something sensible. */
    fun remainingMs(total: Int, done: Int): Long? =
        if (samples < 3 || rate <= 0f) null else ((total - done) / rate).toLong().coerceAtLeast(0L)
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
private val Sparks = List(10) { i ->
    Spark(
        angle = Math.toRadians((i * 36 + if (i % 2 == 0) 0 else 9).toDouble()).toFloat(),
        color = CelebrationColors[i % CelebrationColors.size],
        radius = if (i % 3 == 0) 4.5f else 3.5f,
        reach = if (i % 2 == 0) 1f else 0.78f,
    )
}

/**
 * "Indexing your photos", in three sizes: a progress ring in the bottom right corner, a glass capsule, and a bottom
 * sheet that says why the photos are being indexed. A tap goes one size up, the close button one size down. When
 * everything is done the percentage turns into a check mark with ripples and sparks, then it slides away.
 *
 * Give it the whole screen: it places itself at the bottom and dims the rest while the sheet is open.
 */
@Composable
fun IndexingCapsule(progress: LabelProgress, dark: Boolean, bottomPadding: Dp, modifier: Modifier = Modifier) {
    var phase by remember { mutableStateOf(Phase.Hidden) }
    // Stays true while the capsule slides away, so it doesn't flip back to "Indexing" on its way out
    var celebrate by remember { mutableStateOf(false) }
    // The last numbers, so the capsule still has something to show while it leaves
    var shown by remember { mutableStateOf(progress) }
    val tracker = remember { EtaTracker() }
    var etaMs by remember { mutableStateOf<Long?>(null) }
    // Coming back to Search never starts with the sheet already open
    DisposableEffect(Unit) {
        onDispose { if (rememberedLevel == Level.Sheet) rememberedLevel = Level.Capsule }
    }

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
                // Nothing left to explain: close the sheet so the celebration is seen
                if (rememberedLevel == Level.Sheet) rememberedLevel = Level.Capsule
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
        // This now fills the screen, so it slides by a fraction of the screen height
        enter = fadeIn(tween(280)) + slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it / 16 },
        exit = fadeOut(tween(300)) + slideOutVertically(tween(300, easing = FastOutSlowInEasing)) { it / 24 },
    ) {
        CapsuleContent(shown, etaMs, celebrate, dark, bottomPadding)
    }
}

@Composable
private fun CapsuleContent(
    progress: LabelProgress,
    etaMs: Long?,
    done: Boolean,
    dark: Boolean,
    bottomPadding: Dp,
) {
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

    val level = rememberedLevel
    val focus = LocalFocusManager.current
    val motion: AnimationSpec<Float> = if (reduce) snap() else tween(440, easing = FastOutSlowInEasing)
    // 0 → 1: ring to capsule, then capsule to sheet
    val toCapsule by animateFloatAsState(if (level == Level.Ring) 0f else 1f, motion, label = "toCapsule")
    val toSheet by animateFloatAsState(if (level == Level.Sheet) 1f else 0f, motion, label = "toSheet")
    val sheetPresent = level == Level.Sheet || toSheet > 0.001f

    BackHandler(enabled = level == Level.Sheet) { rememberedLevel = Level.Capsule }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenWidth = maxWidth
        val screenHeight = maxHeight

        if (sheetPresent) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind { drawRect(Color.Black, alpha = 0.55f * toSheet) }
                    .pointerInput(Unit) { detectTapGestures { rememberedLevel = Level.Capsule } },
            )
        }

        val corner = lerp(lerp(32.dp, 45.dp, toCapsule), 28.dp, toSheet)
        val bottomCorner = lerp(lerp(32.dp, 45.dp, toCapsule), 0.dp, toSheet)
        val shape = RoundedCornerShape(corner, corner, bottomCorner, bottomCorner)

        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = lerp(16.dp, 0.dp, toSheet), bottom = lerp(bottomPadding, 0.dp, toSheet)),
        ) {
            // The surface (glass clips to its shape, so the sparks are drawn in a separate layer on top)
            Layout(
                modifier = Modifier
                    .glass(shape, dark, elevation = 8.dp, fill = SolidColor(surface))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = when (level) {
                            Level.Ring -> "Show indexing progress"
                            Level.Capsule -> "Why is it indexing?"
                            Level.Sheet -> null
                        },
                    ) {
                        when {
                            level == Level.Ring -> rememberedLevel = Level.Capsule
                            level == Level.Capsule && !done -> {
                                focus.clearFocus() // puts the keyboard away
                                rememberedLevel = Level.Sheet
                            }
                        }
                    },
                content = {
                    // First child: ring, text and close button
                    Row(
                        Modifier.padding(12.dp),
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
                                val gradient = Brush.horizontalGradient(progressColors(dark), startX = inset, endX = size.width - inset)
                                drawArc(track, 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
                                if (sweep > 0f) {
                                    if (!reduce) {
                                        // A soft halo: a wider, faint copy of the arc that breathes
                                        val halo = if (done) 0.35f else breathe.value
                                        drawArc(
                                            gradient, -90f, sweep, false, topLeft, arc,
                                            alpha = halo * 0.7f,
                                            style = Stroke(stroke + 6.dp.toPx(), cap = StrokeCap.Round),
                                        )
                                    }
                                    drawArc(gradient, -90f, sweep, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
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
                            modifier = Modifier.weight(1f).graphicsLayer { alpha = toCapsule },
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
                        CloseButton(
                            enabled = level != Level.Ring && !done,
                            modifier = Modifier.graphicsLayer { alpha = if (done) 0f else toCapsule },
                        ) {
                            rememberedLevel = if (level == Level.Sheet) Level.Capsule else Level.Ring
                        }
                    }
                    // Second child, only for the sheet: the explanation
                    if (sheetPresent) {
                        WhyIndexing(
                            dark = dark,
                            bottomPadding = bottomPadding,
                            modifier = Modifier.graphicsLayer { alpha = ((toSheet - 0.3f) / 0.7f).coerceIn(0f, 1f) },
                        )
                    }
                },
            ) { measurables, constraints ->
                val ring = RING.roundToPx()
                val full = screenWidth.roundToPx()
                val capsule = full - 32.dp.roundToPx()
                val top = 6.dp.roundToPx()
                // Both children are measured at their final width, so the text never re-wraps while the surface grows
                val header = measurables[0].measure(Constraints.fixedWidth(capsule))
                val body = measurables.getOrNull(1)?.measure(
                    Constraints(
                        minWidth = full,
                        maxWidth = full,
                        maxHeight = (screenHeight.roundToPx() - header.height - 56.dp.roundToPx()).coerceAtLeast(0),
                    ),
                )
                val sheetHeight = header.height + top + (body?.height ?: 0)
                val width = lerp(lerp(ring, capsule, toCapsule), full, toSheet)
                val height = lerp(lerp(ring, header.height, toCapsule), sheetHeight, toSheet)
                layout(width, height.coerceAtMost(constraints.maxHeight)) {
                    // In the ring state the header is shifted so that only its ring is inside the circle
                    val ringX = -12.dp.roundToPx()
                    val ringY = -(header.height - ring) / 2
                    header.place(
                        x = lerp(lerp(ringX, 0, toCapsule), 12.dp.roundToPx(), toSheet),
                        y = lerp(lerp(ringY, 0, toCapsule), top, toSheet),
                    )
                    body?.place(0, header.height + top)
                }
            }

            // Ripples and sparks, over everything (not clipped, so they can fly out of the capsule)
            Canvas(Modifier.matchParentSize()) {
                val b = burst.value
                if (b <= 0f || b >= 1f) return@Canvas
                val c = Offset(RING.toPx() / 2 + 12.dp.toPx() * toCapsule, size.height / 2)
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
}

@Composable
private fun CloseButton(enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.onSurface
    Box(
        modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClickLabel = "Collapse", role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Collapse" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(30.dp)) {
            drawCircle(color.copy(alpha = 0.1f))
            val a = size.width * 0.35f
            val b = size.width - a
            drawLine(color, Offset(a, a), Offset(b, b), 2.dp.toPx(), StrokeCap.Round)
            drawLine(color, Offset(b, a), Offset(a, b), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}