package com.example.vaku.feature.splash

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * The Vaku logo as code.
 *
 * The artwork is drawn in a 1254 x 1254 box (the size of the original PNG), in layers, so every part can move on its
 * own: four photo cards that fan out, the magnifier ring, the glass, its highlight and the handle.
 * Nothing here allocates a bitmap: it is all gradients and rounded rectangles, so it stays sharp at any size,
 * including the 20x zoom used when the splash opens up into the app.
 */

const val LOGO_ART = 1254f
const val LOGO_LENS_X = 744f
const val LOGO_LENS_Y = 744f
const val LOGO_LENS_RADIUS = 157f

/** Everything that can animate. The defaults are the finished, resting logo. */
@Immutable
data class LogoPose(
    /** 0 = the back cards are tucked behind the main card, 1 = fanned out. May overshoot for a springy fan. */
    val cardsOpen: Float = 1f,
    /** Main (teal) card entrance: 0 = above and small, 1 = in place. */
    val mainIn: Float = 1f,
    /** Magnifier ring pop-in. May overshoot. */
    val ringIn: Float = 1f,
    /** The handle grows out of the ring: 0..1. */
    val handleIn: Float = 1f,
    /** The glass inside the ring: 0..1. */
    val lensIn: Float = 1f,
    /** 1 = glass visible, 0 = see-through (used when the splash opens into the app). */
    val lensOpen: Float = 1f,
    /** Opacity of the four cards (the ring group has [alpha]). */
    val cardsAlpha: Float = 1f,
    /** The magnifier drifting over the photos, in artwork units. */
    val scanX: Float = 0f,
    val scanY: Float = 0f,
    /** -1..1: the back cards rock a little. */
    val sway: Float = 0f,
    /** 0..1 = a glint is sweeping across the logo, anything else = no glint. */
    val shine: Float = -1f,
    /** -1..1: where the reflection sits on the glass. */
    val glint: Float = 0f,
    /** Opacity of the ring group. */
    val alpha: Float = 1f,
)

// ---------------------------------------------------------------------------------------------------------------
// Geometry (measured from the original icon) and paint
// ---------------------------------------------------------------------------------------------------------------

private class Card(
    val cx: Float,
    val cy: Float,
    val w: Float,
    val h: Float,
    val angle: Float,
    val radius: Float,
    val brush: Brush,
)

private fun vertical(h: Float, vararg stops: Pair<Float, Color>): Brush =
    Brush.linearGradient(*stops, start = Offset(0f, -h / 2f), end = Offset(0f, h / 2f))

private fun diagonal(from: Offset, to: Offset, vararg stops: Pair<Float, Color>): Brush =
    Brush.linearGradient(*stops, start = from, end = to)

private val SKY = Card(
    393.1f, 793.7f, 258.9f, 568.9f, -52.0f, 75.2f,
    vertical(
        568.9f,
        0f to Color(0xFF4BB2FC), 0.40f to Color(0xFF1E5CFB), 0.75f to Color(0xFF1A2ACE), 1f to Color(0xFF1921C1),
    ),
)

private val BLUE = Card(
    478.7f, 670.5f, 431.5f, 694.4f, -38.0f, 87.1f,
    diagonal(
        Offset(-431.5f / 2f, -694.4f / 2f), Offset(431.5f * 0.2f, 694.4f / 2f),
        0f to Color(0xFF7DB6FB), 0.30f to Color(0xFF4A62F3), 0.65f to Color(0xFF4030DF), 1f to Color(0xFF3A22D0),
    ),
)

private val PINK = Card(
    878.0f, 603.0f, 360.0f, 594.0f, 23.9f, 56.0f,
    diagonal(
        Offset(360f / 2f, -594f / 2f), Offset(-360f / 3f, 594f / 2f),
        0f to Color(0xFFFF8E98), 0.35f to Color(0xFFF45BA8), 0.70f to Color(0xFF8E2BA8), 1f to Color(0xFF6A1F96),
    ),
)

private val MAIN = Card(
    658.8f, 598.3f, 589.7f, 795.9f, -15.2f, 86.0f,
    vertical(
        795.9f,
        0f to Color(0xFF6AEBDA), 0.12f to Color(0xFF49D5DA), 0.30f to Color(0xFF2DBEDF),
        0.60f to Color(0xFF1D6FD0), 1f to Color(0xFF6F3BFA),
    ),
)

private val BACK_CARDS = arrayOf(SKY, BLUE, PINK)
private val BACK_SWAY_DEGREES = floatArrayOf(2.2f, 1.6f, -1.8f)

private fun Card.toLocal(x: Float, y: Float): Offset {
    val a = Math.toRadians(angle.toDouble())
    val c = cos(a).toFloat()
    val s = sin(a).toFloat()
    val dx = x - cx
    val dy = y - cy
    return Offset(dx * c + dy * s, -dx * s + dy * c)
}

/** Ridge of the mountains on the main card, in artwork coordinates (left to right). */
private val RIDGE = listOf(
    335f to 620f, 350f to 603f, 365f to 587f, 380f to 569f, 395f to 552f, 410f to 535f, 425f to 519f,
    440f to 505f, 458f to 493f, 475f to 487f, 500f to 489f, 530f to 498f, 560f to 510f, 575f to 515f,
    590f to 500f, 605f to 485f, 650f to 439f, 700f to 388f, 740f to 351f, 765f to 337f, 790f to 331f,
    815f to 334f, 845f to 345f, 875f to 365f, 900f to 383f, 930f to 402f, 950f to 414f,
)

/** Smooth curve through the ridge points (Catmull-Rom turned into cubic Béziers), closed far below the card. */
private val HILL_PATH: Path by lazy {
    val pts = RIDGE.map { MAIN.toLocal(it.first, it.second) }
    val path = Path()
    path.moveTo(pts[0].x, pts[0].y)
    for (i in 0 until pts.size - 1) {
        val p0 = pts[max(i - 1, 0)]
        val p1 = pts[i]
        val p2 = pts[i + 1]
        val p3 = pts[min(i + 2, pts.size - 1)]
        path.cubicTo(
            p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
            p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
            p2.x, p2.y,
        )
    }
    val a = MAIN.toLocal(1000f, 1500f)
    val b = MAIN.toLocal(300f, 1500f)
    path.lineTo(a.x, a.y)
    path.lineTo(b.x, b.y)
    path.close()
    path
}

private val MAIN_CLIP: Path by lazy {
    Path().apply {
        addRoundRect(
            RoundRect(
                Rect(-MAIN.w / 2f, -MAIN.h / 2f, MAIN.w / 2f, MAIN.h / 2f),
                CornerRadius(MAIN.radius),
            ),
        )
    }
}

private val HILL_BRUSH = Brush.linearGradient(
    0f to Color(0xFF0F85B4), 0.25f to Color(0xFF0A5A9A), 0.55f to Color(0xFF1546A8),
    0.75f to Color(0xFF2438BF), 1f to Color(0xFF5E35F8),
    start = Offset(0f, -200f), end = Offset(0f, 400f),
)

private val SUN_LOCAL: Offset by lazy { MAIN.toLocal(510f, 390f) }
private val SUN_BRUSH: Brush by lazy {
    Brush.linearGradient(
        0f to Color(0xFFE4FBF4), 1f to Color(0xFFB4F2FA),
        start = SUN_LOCAL - Offset(45f, 45f), end = SUN_LOCAL + Offset(45f, 45f),
    )
}

private val GLOSS_BRUSH = Brush.radialGradient(
    0f to Color(0x66FFFFFF), 1f to Color(0x00FFFFFF),
    center = Offset(-260f, -340f), radius = 280f,
)

private val LENS_CENTER = Offset(LOGO_LENS_X, LOGO_LENS_Y)
private val HANDLE_END = Offset(1053f, 1055f)

private val SHADOW_BRUSH = Brush.radialGradient(
    0f to Color(0x99030A2E), 0.73f to Color(0x8C030A2E), 1f to Color(0x00030A2E),
    center = LENS_CENTER + Offset(-8f, 14f), radius = 380f,
)

private val HANDLE_BRUSH = Brush.linearGradient(
    0f to Color(0xFFBAE2FB), 0.45f to Color(0xFFC9CCFB), 1f to Color(0xFFF8A6E3),
    start = Offset(900f, 900f), end = Offset(1100f, 1100f),
)

private val RING_BRUSH = Brush.linearGradient(
    0f to Color(0xFFF8FEFF), 0.5f to Color(0xFFE6F4FC), 1f to Color(0xFFBFE2FB),
    start = Offset(500f, 500f), end = Offset(1000f, 1000f),
)

private val DARK_BRUSH = Brush.linearGradient(
    0f to Color(0xFF051D50), 1f to Color(0xFF030A36),
    start = Offset(560f, 560f), end = Offset(930f, 930f),
)

private val LENS_BRUSH = Brush.linearGradient(
    0f to Color(0xFF52E9D3), 0.35f to Color(0xFF1966BD), 0.55f to Color(0xFF2746B4),
    0.72f to Color(0xFF6E3CB2), 0.90f to Color(0xFFF34FA2), 1f to Color(0xFFFF5C95),
    start = Offset(620f, 620f), end = Offset(870f, 870f),
)

private val RING_OUTLINE = Color(0xFF8AC7EE)
private val DOT_COLOR = Color(0xFFD2F5FC)

// ---------------------------------------------------------------------------------------------------------------
// Drawing
// ---------------------------------------------------------------------------------------------------------------

/**
 * Draws the logo into a square of [side] pixels whose top-left corner is [topLeft].
 * [zoom] scales it around the centre of the glass (the splash uses it to "fly through the lens").
 */
fun DrawScope.drawVakuLogo(
    topLeft: Offset,
    side: Float,
    pose: LogoPose = LogoPose(),
    zoom: Float = 1f,
) {
    val s = side / LOGO_ART
    val shining = pose.shine in 0f..1f

    // The glint is painted with SrcAtop so it only shows on the logo itself, not on what is behind it.
    if (shining) {
        drawIntoCanvas { it.saveLayer(Rect(0f, 0f, size.width, size.height), Paint()) }
    }

    withTransform({
        translate(topLeft.x, topLeft.y)
        scale(s, s, Offset.Zero)
        if (zoom != 1f) scale(zoom, zoom, LENS_CENTER)
    }) {
        drawCards(pose)
        drawMagnifier(pose)
        if (shining) drawShine(pose.shine)
    }

    if (shining) {
        drawIntoCanvas { it.restore() }
    }
}

private fun DrawScope.drawCards(p: LogoPose) {
    val open = p.cardsOpen
    val cardAlpha = p.cardsAlpha

    // Back cards: start tucked behind the main card, then fan out to their own angle and position.
    for (i in BACK_CARDS.indices) {
        val c = BACK_CARDS[i]
        val a = (open * 2.5f).coerceIn(0f, 1f) * cardAlpha
        if (a <= 0f) continue
        val shrink = lerp(0.6f, 1f, open.coerceIn(0f, 1.15f))
        withTransform({
            translate(lerp(MAIN.cx, c.cx, open), lerp(MAIN.cy, c.cy, open))
            rotate(lerp(MAIN.angle, c.angle, open) + p.sway * BACK_SWAY_DEGREES[i], Offset.Zero)
            scale(shrink, shrink, Offset.Zero)
        }) {
            drawRoundRect(
                brush = c.brush,
                topLeft = Offset(-c.w / 2f, -c.h / 2f),
                size = Size(c.w, c.h),
                cornerRadius = CornerRadius(c.radius),
                alpha = a,
            )
        }
    }

    // Main card: drops in from above.
    val mi = p.mainIn
    val ma = (mi * 2f).coerceIn(0f, 1f) * cardAlpha
    if (ma > 0f) {
        val sc = 0.85f + 0.15f * mi
        withTransform({
            translate(MAIN.cx, MAIN.cy - (1f - mi) * 170f)
            rotate(MAIN.angle - (1f - mi) * 9f, Offset.Zero)
            scale(sc, sc, Offset.Zero)
        }) {
            drawRoundRect(
                brush = MAIN.brush,
                topLeft = Offset(-MAIN.w / 2f, -MAIN.h / 2f),
                size = Size(MAIN.w, MAIN.h),
                cornerRadius = CornerRadius(MAIN.radius),
                alpha = ma,
            )
            clipPath(MAIN_CLIP) {
                drawCircle(brush = GLOSS_BRUSH, radius = 280f, center = Offset(-260f, -340f), alpha = ma)
                drawPath(HILL_PATH, brush = HILL_BRUSH, alpha = ma)
            }
            drawCircle(brush = SUN_BRUSH, radius = 65f, center = SUN_LOCAL, alpha = ma)
        }
    }
}

private fun DrawScope.drawMagnifier(p: LogoPose) {
    val ri = p.ringIn
    val a = (ri * 3f).coerceIn(0f, 1f) * p.alpha
    if (a <= 0f) return

    val pop = 0.35f + 0.65f * ri
    withTransform({
        translate(p.scanX, p.scanY)
        scale(pop, pop, LENS_CENTER)
    }) {
        // Soft shadow of the ring on the cards
        drawCircle(brush = SHADOW_BRUSH, radius = 380f, center = LENS_CENTER, alpha = a)

        // Handle: grows out from behind the ring
        val hi = p.handleIn.coerceIn(0f, 1f)
        drawLine(
            brush = HANDLE_BRUSH,
            start = LENS_CENTER,
            end = Offset(lerp(LENS_CENTER.x, HANDLE_END.x, hi), lerp(LENS_CENTER.y, HANDLE_END.y, hi)),
            strokeWidth = 110f,
            cap = StrokeCap.Round,
            alpha = a,
        )

        // Ring, dark band, glass
        drawCircle(brush = RING_BRUSH, radius = 277f, center = LENS_CENTER, alpha = a)
        drawCircle(color = RING_OUTLINE, radius = 276f, center = LENS_CENTER, style = Stroke(2.5f), alpha = a * 0.7f)
        drawCircle(brush = DARK_BRUSH, radius = 203f, center = LENS_CENTER, alpha = a)

        val glass = (p.lensIn * p.lensOpen).coerceIn(0f, 1f) * a
        if (glass > 0f) {
            drawCircle(
                brush = LENS_BRUSH,
                radius = LOGO_LENS_RADIUS * (0.6f + 0.4f * p.lensIn.coerceIn(0f, 1f)),
                center = LENS_CENTER,
                alpha = glass,
            )
            // Reflection that drifts a little as the magnifier moves
            drawCircle(
                color = DOT_COLOR,
                radius = 41f,
                center = Offset(682f + p.glint * 12f, 688f + p.glint * 8f),
                alpha = glass,
            )
        }
    }
}

private fun DrawScope.drawShine(position: Float) {
    // A soft white band sweeping along the diagonal of the artwork
    val d = 0.7071f
    val centre = -250f + position * 1750f
    val half = 150f
    val band = Brush.linearGradient(
        0f to Color(0x00FFFFFF), 0.5f to Color(0x80FFFFFF), 1f to Color(0x00FFFFFF),
        start = Offset((centre - half) * d, (centre - half) * d),
        end = Offset((centre + half) * d, (centre + half) * d),
    )
    drawRect(
        brush = band,
        topLeft = Offset(-400f, -400f),
        size = Size(2100f, 2100f),
        blendMode = BlendMode.SrcAtop,
    )
}

// ---------------------------------------------------------------------------------------------------------------
// Ready-made composable: the logo, gently "searching". Use it wherever a spinner used to be.
// ---------------------------------------------------------------------------------------------------------------

@Composable
fun AnimatedVakuLogo(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "vakuLogo")
    val loop = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart),
        label = "scan",
    )
    Canvas(modifier) {
        val t = loop.value * 2f * PI.toFloat()
        // A glint passes once per loop, during the middle of it
        val glintPhase = (loop.value - 0.35f) / 0.3f
        val pose = LogoPose(
            scanX = sin(t) * 16f,
            scanY = sin(2f * t) * 10f,
            sway = sin(t + 1f),
            glint = sin(t),
            shine = if (glintPhase in 0f..1f) glintPhase else -1f,
        )
        val side = min(size.width, size.height)
        drawVakuLogo(
            topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f),
            side = side,
            pose = pose,
        )
    }
}