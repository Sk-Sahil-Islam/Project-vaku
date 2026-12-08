package com.example.vaku.ui.presentation.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max

// ───────────────────────────── Palette (the toggle's own, it is a little sky) ─────────────────────────────

private val DayTrack = Color(0xFF7CC4F8)
private val NightTrack = Color(0xFF1E2547)
private val SunColor = Color(0xFFFFB800)
private val MoonColor = Color(0xFFEDEBDD)

// The toggle is drawn on a fixed 184 x 88 canvas and scaled to whatever width it is given
private const val W = 184f
private const val H = 88f

// ───────────────────────────── Toggle ─────────────────────────────

/**
 * Sun <-> moon dark-mode switch.
 *
 * Day: blue sky, drifting clouds, a sun with rays. Night: navy sky, twinkling stars, a crescent moon.
 * When it sits inside a [ThemeRevealHost] the whole screen changes theme as a circle spreading from the knob.
 */
@Composable
fun VakuThemeToggle(
    dark: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 68.dp,
) {
    val reveal = LocalThemeReveal.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "press",
    )

    val target = if (dark) 1f else 0f
    // Colours, clouds, rays and stars follow this one
    val sky by animateFloatAsState(target, tween(700, easing = FastOutSlowInEasing), label = "sky")
    // The knob overshoots a little and settles
    val knob by animateFloatAsState(target, spring(dampingRatio = 0.6f, stiffness = 140f), label = "knob")

    // Ticks only while it is night, so the day state costs nothing
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(dark) {
        if (dark) while (true) withFrameNanos { time = it / 1_000_000_000f }
    }

    var bounds by remember { mutableStateOf(Rect.Zero) }

    Canvas(
        modifier
            .width(width)
            .aspectRatio(W / H)
            .graphicsLayer { scaleX = press; scaleY = press }
            .clip(RoundedCornerShape(percent = 50))
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .toggleable(
                value = dark,
                interactionSource = interaction,
                indication = null,
                role = Role.Switch,
            ) { toDark ->
                if (reveal == null) {
                    onToggle(toDark)
                } else {
                    // The circle grows from where the knob is going to land
                    val x = bounds.left + bounds.width * (if (toDark) 140f else 44f) / W
                    reveal.start(Offset(x, bounds.center.y)) { onToggle(toDark) }
                }
            },
    ) {
        scale(size.width / W, pivot = Offset.Zero) {
            drawRect(lerpColor(DayTrack, NightTrack, sky), size = Size(W, H))
            drawClouds(sky)
            drawStars(sky, time)
            drawKnob(knob, sky)
        }
    }
}

private fun DrawScope.pill(color: Color, x: Float, y: Float, w: Float, h: Float) =
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(h / 2f))

private fun DrawScope.drawClouds(p: Float) {
    // Big cloud slides away down-left and fades; the small one follows a beat later
    val a1 = (1f - p / 0.75f).coerceIn(0f, 1f)
    if (a1 > 0f) translate(-30f * p, 34f * p) {
        val c = Color.White.copy(alpha = a1)
        pill(c, 108f, 48f, 48f, 16f)
        pill(c, 124f, 36f, 30f, 16f)
    }
    val p2 = ((p - 0.08f) / 0.92f).coerceIn(0f, 1f)
    val a2 = (1f - p2 / 0.75f).coerceIn(0f, 1f) * 0.8f
    if (a2 > 0f) translate(-30f * p2, 34f * p2) {
        val c = Color.White.copy(alpha = a2)
        pill(c, 86f, 22f, 34f, 12f)
        pill(c, 98f, 14f, 20f, 12f)
    }
}

private val Stars = listOf(
    Triple(30f, 24f, 2.4f),
    Triple(58f, 60f, 1.8f),
    Triple(74f, 26f, 2.0f),
    Triple(44f, 44f, 1.4f),
    Triple(22f, 62f, 1.6f),
    Triple(90f, 50f, 1.4f),
)

private fun backOut(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val u = t - 1f
    return 1f + c3 * u * u * u + c1 * u * u
}

private fun DrawScope.drawStars(p: Float, time: Float) {
    if (p <= 0f) return
    Stars.forEachIndexed { i, (x, y, r) ->
        // Each star pops in a little after the one before it, then twinkles
        val t = ((p - 0.25f - i * 0.07f) / 0.35f).coerceIn(0f, 1f)
        if (t > 0f) {
            val wave = 0.5f + 0.5f * cos((2.0 * PI * (time / 2.4f + i * 0.3f)).toFloat())
            val twinkle = if (p >= 0.99f) 0.35f + 0.65f * wave else 1f
            drawCircle(Color.White.copy(alpha = t * twinkle), radius = r * backOut(t), center = Offset(x, y))
        }
    }
}

private fun DrawScope.drawKnob(k: Float, p: Float) {
    val cx = 44f + 96f * k
    val cy = 44f
    val c = Offset(cx, cy)

    // Rays spin, shrink and fade out
    val rayAlpha = (1f - p / 0.6f).coerceIn(0f, 1f)
    if (rayAlpha > 0f) {
        rotate(120f * p, c) {
            scale(1f - 0.7f * p, c) {
                repeat(8) { i ->
                    rotate(i * 45f, c) {
                        drawLine(
                            color = SunColor.copy(alpha = rayAlpha),
                            start = Offset(cx, cy - 36f),
                            end = Offset(cx, cy - 30f),
                            strokeWidth = 5f,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }
    }

    // Sun body. A second circle slides in and bites it into a crescent
    rotate(-28f * k, c) {
        val body = Path().apply { addOval(Rect(c, 24f)) }
        val bite = Path().apply {
            addOval(Rect(Offset(cx + lerp(44f, 13f, p), cy + lerp(-44f, -11f, p)), 19f))
        }
        drawPath(Path.combine(PathOperation.Difference, body, bite), lerpColor(SunColor, MoonColor, p))
    }
}

// ───────────────────────────── Circular reveal ─────────────────────────────

/** Lets a switch ask the screen to change theme as an expanding circle. null outside a [ThemeRevealHost]. */
val LocalThemeReveal = staticCompositionLocalOf<ThemeReveal?> { null }

@Stable
class ThemeReveal internal constructor(
    private val scope: CoroutineScope,
    private val layer: GraphicsLayer,
) {
    internal var snapshot by mutableStateOf<ImageBitmap?>(null)
    internal var center by mutableStateOf(Offset.Zero)
    internal var recording by mutableStateOf(false)
    internal val progress = Animatable(0f)
    private var running = false

    /**
     * Photographs the screen as it is now, applies [change] (the theme flips underneath), then
     * wipes the photo away with a circle growing from [origin].
     */
    fun start(origin: Offset, change: () -> Unit) {
        if (running) { change(); return }
        running = true
        scope.launch {
            try {
                // The screen is only drawn through the layer while a photo is needed (keeps scrolling cheap)
                recording = true
                withFrameNanos { }
                withFrameNanos { }
                val shot = try {
                    layer.toImageBitmap()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                if (shot == null) { change(); return@launch }

                center = origin
                progress.snapTo(0f)
                snapshot = shot
                change()
                withFrameNanos { }
                withFrameNanos { }   // the new theme has been drawn under the photo
                progress.animateTo(1f, tween(850, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)))
            } finally {
                snapshot = null
                recording = false
                running = false
            }
        }
    }
}

@Composable
fun ThemeRevealHost(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val reveal = remember(layer, scope) { ThemeReveal(scope, layer) }

    CompositionLocalProvider(LocalThemeReveal provides reveal) {
        Box(
            modifier.drawWithContent {
                if (reveal.recording) {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                } else {
                    drawContent()
                }
                val shot = reveal.snapshot
                if (shot != null) {
                    val c = reveal.center
                    val maxR = hypot(max(c.x, size.width - c.x), max(c.y, size.height - c.y))
                    val hole = Path().apply { addOval(Rect(c, maxR * reveal.progress.value)) }
                    // Old screen everywhere except inside the growing circle
                    clipPath(hole, ClipOp.Difference) { drawImage(shot) }
                }
            },
            content = content,
        )
    }
}