package com.example.vaku.ui.components

import com.example.vaku.ui.theme.isDark
import com.example.vaku.ui.theme.EmptyArtPaperOnBlack
import com.example.vaku.ui.theme.MintOnLight
import com.example.vaku.ui.theme.SkyOnLight
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.vaku.ui.theme.Mint
import com.example.vaku.ui.theme.Sky
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * The little drawings that sit above an empty state ("No photos yet", "Nothing hidden yet" ...).
 * Each one is drawn on a 160 x 120 canvas with the app's Mint and Sky, follows the light / dark theme, and has one slow
 * idle movement (float, pulse, bounce, sway or ripple). The movement stops when animations are turned off on the phone.
 */
enum class EmptyArt(val description: String) {
    Photos("Two photos stacked"),
    Favorites("A heart"),
    Captured("A camera viewfinder"),
    Hidden("A padlock"),
    Places("A folded map with a pin"),
    Location("A map pin with a lock"),
    Tags("Two tags hanging from strings"),
    NoResults("A magnifying glass"),
    Collection("An empty album"),
    Search("A magnifying glass over a grid of photos"),
    AskInWords("A speech bubble and a photo"),
    Vault("A vault door"),
    Offline("A cloud that is offline"),
    Trash("A bin with a clock"),
    Mail("An envelope with a letter"),
    PasswordDone("A shield with a check"),
    BrokenPhoto("A cracked photo"),
}

@Composable
fun EmptyArtCanvas(
    art: EmptyArt,
    modifier: Modifier = Modifier,
    width: Dp = 200.dp,
    /** For screens that are always black (the photo editors): draws with light lines on a dark paper whatever the theme. */
    onBlack: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.isDark
    val pal = remember(dark, onBlack, colors.surface, colors.onSurface) {
        Pal(
            line = if (onBlack) Color.White.copy(alpha = 0.6f) else colors.onSurface.copy(alpha = 0.55f),
            paper = if (onBlack) EmptyArtPaperOnBlack else colors.surface,
            mint = if (dark || onBlack) Mint else Mint.copy(alpha = 0.9f),
            mintLine = if (dark || onBlack) Mint else MintOnLight,
            sky = Sky.copy(alpha = if (dark || onBlack) 0.55f else 0.5f),
            skyLine = if (dark || onBlack) Sky else SkyOnLight,
        )
    }

    val reduce = rememberReduceMotion()
    val transition = rememberInfiniteTransition(label = "emptyArt")
    // One loop of 4 seconds. Every movement below is a whole number of turns of it, so the loop never jumps.
    val clock: State<Float> = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart),
        label = "emptyArtClock",
    )

    Canvas(
        modifier
            .size(width, width * 0.75f)
            .semantics { contentDescription = art.description },
    ) {
        val t = if (reduce) 0.3f else clock.value
        scale(size.width / 160f, pivot = Offset.Zero) {
            when (art) {
                EmptyArt.Photos -> drawPhotos(pal, t)
                EmptyArt.Favorites -> drawFavorites(pal, t)
                EmptyArt.Captured -> drawCaptured(pal, t)
                EmptyArt.Hidden -> drawHidden(pal, t)
                EmptyArt.Places -> drawPlaces(pal, t)
                EmptyArt.Location -> drawLocation(pal, t)
                EmptyArt.Tags -> drawTags(pal, t)
                EmptyArt.NoResults -> drawNoResults(pal, t)
                EmptyArt.Collection -> drawCollection(pal, t)
                EmptyArt.Search -> drawSearch(pal, t)
                EmptyArt.AskInWords -> drawAskInWords(pal, t)
                EmptyArt.Vault -> drawVault(pal, t)
                EmptyArt.Offline -> drawOffline(pal, t)
                EmptyArt.Trash -> drawTrash(pal, t)
                EmptyArt.Mail -> drawMail(pal, t)
                EmptyArt.PasswordDone -> drawPasswordDone(pal, t)
                EmptyArt.BrokenPhoto -> drawBrokenPhoto(pal, t)
            }
        }
    }
}

// ───────────────────────────── helpers ─────────────────────────────

private class Pal(
    val line: Color,
    val paper: Color,
    val mint: Color,
    val mintLine: Color,
    val sky: Color,
    val skyLine: Color,
)

private val TAU = (2 * PI).toFloat()
private const val LINE_W = 1.5f

private fun line(w: Float = LINE_W) = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun dots(gap: Float = 5f) = Stroke(
    width = LINE_W, cap = StrokeCap.Round, join = StrokeJoin.Round,
    pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, gap)),
)

private fun dashes() = Stroke(
    width = LINE_W, cap = StrokeCap.Round, join = StrokeJoin.Round,
    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 5f)),
)

/** 0 -> 1 -> 0 over [turns] turns of the clock. */
private fun pulse(t: Float, turns: Int = 1): Float = 0.5f - 0.5f * cos(TAU * t * turns)

private fun DrawScope.fillAndLine(path: Path, fill: Color, line: Color, w: Float = LINE_W) {
    drawPath(path, fill)
    drawPath(path, line, style = line(w))
}

private fun DrawScope.card(x: Float, y: Float, w: Float, h: Float, r: Float, fill: Color, line: Color) {
    drawRoundRect(fill, Offset(x, y), Size(w, h), CornerRadius(r))
    drawRoundRect(line, Offset(x, y), Size(w, h), CornerRadius(r), style = line())
}

private fun DrawScope.circle(c: Offset, r: Float, fill: Color, line: Color? = null) {
    drawCircle(fill, r, c)
    if (line != null) drawCircle(line, r, c, style = line())
}

// ───────────────────────────── the drawings ─────────────────────────────

private fun DrawScope.drawPhotos(p: Pal, t: Float) {
    rotate(-9f, Offset(71f, 62f)) {
        card(42f, 28f, 58f, 68f, 4f, p.paper, p.line)
        card(48f, 34f, 46f, 44f, 2f, p.sky, p.skyLine)
    }
    rotate(7f, Offset(91f, 60f)) {
        card(62f, 26f, 58f, 68f, 4f, p.paper, p.line)
        card(68f, 32f, 46f, 44f, 2f, p.sky, p.skyLine)
        val hill = Path().apply {
            moveTo(68f, 76f); lineTo(82f, 56f); lineTo(92f, 68f); lineTo(99f, 60f); lineTo(114f, 76f); close()
        }
        fillAndLine(hill, p.mint, p.mintLine)
        circle(Offset(102f, 44f), 5f, p.mint, p.mintLine)
    }
    val lift = pulse(t)
    translate(0f, -5f * lift) {
        drawSparkle(p, 128f, 30f, 1f - 0.4f * lift)
    }
}

private fun DrawScope.drawSparkle(p: Pal, cx: Float, cy: Float, alpha: Float) {
    val r = 7f
    val k = r * 0.32f
    val path = Path().apply {
        moveTo(cx, cy - r); lineTo(cx + k, cy - k); lineTo(cx + r, cy); lineTo(cx + k, cy + k)
        lineTo(cx, cy + r); lineTo(cx - k, cy + k); lineTo(cx - r, cy); lineTo(cx - k, cy - k); close()
    }
    drawPath(path, p.mint.copy(alpha = alpha))
    drawPath(path, p.mintLine.copy(alpha = alpha), style = line())
}

private fun DrawScope.drawFavorites(p: Pal, t: Float) {
    val heart = Path().apply {
        moveTo(80f, 94f)
        cubicTo(38f, 68f, 48f, 34f, 80f, 54f)
        cubicTo(112f, 34f, 122f, 68f, 80f, 94f)
        close()
    }
    val beat = pulse(t)
    scale(1f + 0.07f * beat, pivot = Offset(80f, 66f)) {
        drawPath(heart, p.mint.copy(alpha = 0.30f + 0.25f * beat))
    }
    drawPath(heart, p.line, style = dots())
    circle(Offset(124f, 34f), 2.5f, p.mint)
    circle(Offset(36f, 40f), 2.5f, p.sky)
}

private fun DrawScope.drawCaptured(p: Pal, t: Float) {
    val corners = Path().apply {
        moveTo(40f, 44f); lineTo(40f, 32f); quadraticBezierTo(40f, 28f, 44f, 28f); lineTo(56f, 28f)
        moveTo(104f, 28f); lineTo(116f, 28f); quadraticBezierTo(120f, 28f, 120f, 32f); lineTo(120f, 44f)
        moveTo(120f, 76f); lineTo(120f, 88f); quadraticBezierTo(120f, 92f, 116f, 92f); lineTo(104f, 92f)
        moveTo(56f, 92f); lineTo(44f, 92f); quadraticBezierTo(40f, 92f, 40f, 88f); lineTo(40f, 76f)
    }
    drawPath(corners, p.line, style = line())
    val focus = pulse(t)
    circle(Offset(80f, 60f), 16f + 3f * focus, p.mint.copy(alpha = 0.18f + 0.12f * focus))
    drawCircle(p.line, 7f, Offset(80f, 60f), style = line())
    circle(Offset(80f, 60f), 2f, p.mintLine)
}

private fun DrawScope.drawHidden(p: Pal, t: Float) {
    val glow = pulse(t)
    circle(Offset(80f, 66f), 34f + 4f * glow, p.mint.copy(alpha = 0.12f + 0.10f * glow))
    val shackle = Path().apply {
        moveTo(64f, 56f); lineTo(64f, 46f)
        arcTo(Rect(64f, 30f, 96f, 62f), 180f, 180f, false)
        lineTo(96f, 56f)
    }
    drawPath(shackle, p.line, style = line())
    card(56f, 56f, 48f, 38f, 7f, p.paper, p.line)
    circle(Offset(80f, 71f), 5f, p.mint, p.mintLine)
    drawLine(p.mintLine, Offset(80f, 74f), Offset(80f, 83f), strokeWidth = LINE_W, cap = StrokeCap.Round)
}

private fun DrawScope.drawPlaces(p: Pal, t: Float) {
    val map = Path().apply {
        moveTo(32f, 42f); lineTo(58f, 34f); lineTo(96f, 46f); lineTo(128f, 36f)
        lineTo(128f, 84f); lineTo(96f, 94f); lineTo(58f, 82f); lineTo(32f, 90f); close()
    }
    fillAndLine(map, p.paper, p.line)
    drawLine(p.line, Offset(58f, 34f), Offset(58f, 82f), strokeWidth = LINE_W)
    drawLine(p.line, Offset(96f, 46f), Offset(96f, 94f), strokeWidth = LINE_W)
    val route = Path().apply {
        moveTo(46f, 76f); quadraticBezierTo(66f, 56f, 84f, 68f); quadraticBezierTo(98f, 76f, 108f, 60f)
    }
    drawPath(route, p.line, style = dots())
    val hop = max(0f, sin(TAU * t * 2f))
    translate(0f, -6f * hop) {
        val pin = Path().apply {
            moveTo(108f, 58f)
            cubicTo(100f, 49f, 99f, 46f, 99f, 42f)
            arcTo(Rect(99f, 33f, 117f, 51f), 180f, 180f, false)
            cubicTo(117f, 46f, 116f, 49f, 108f, 58f)
            close()
        }
        fillAndLine(pin, p.mint, p.mintLine)
        circle(Offset(108f, 42f), 3f, p.paper)
    }
}

private fun DrawScope.drawLocation(p: Pal, t: Float) {
    val ping = t
    drawCircle(
        p.mintLine.copy(alpha = 0.7f * (1f - ping)),
        radius = 14f * (0.6f + 0.9f * ping),
        center = Offset(78f, 88f),
        style = line(),
    )
    drawOval(p.line, Offset(62f, 83f), Size(32f, 10f), style = line())
    val pin = Path().apply {
        moveTo(78f, 86f)
        cubicTo(64f, 70f, 62f, 64f, 62f, 57f)
        arcTo(Rect(62f, 41f, 94f, 73f), 180f, 180f, false)
        cubicTo(94f, 64f, 92f, 70f, 78f, 86f)
        close()
    }
    fillAndLine(pin, p.mint, p.mintLine)
    circle(Offset(78f, 57f), 6f, p.paper)
    // the lock badge
    circle(Offset(116f, 40f), 14f, p.paper, p.line)
    val shackle = Path().apply {
        moveTo(112f, 40f); lineTo(112f, 37f)
        arcTo(Rect(112f, 33f, 120f, 41f), 180f, 180f, false)
        lineTo(120f, 40f)
    }
    drawPath(shackle, p.line, style = line())
    drawRoundRect(p.mint, Offset(109f, 40f), Size(14f, 11f), CornerRadius(2f))
    drawRoundRect(p.mintLine, Offset(109f, 40f), Size(14f, 11f), CornerRadius(2f), style = line())
}

private fun DrawScope.drawTags(p: Pal, t: Float) {
    drawLine(p.line, Offset(30f, 24f), Offset(130f, 24f), strokeWidth = LINE_W, cap = StrokeCap.Round)
    rotate(5f * sin(TAU * t), Offset(58f, 24f)) {
        drawLine(p.line, Offset(58f, 24f), Offset(58f, 40f), strokeWidth = LINE_W, cap = StrokeCap.Round)
        card(44f, 40f, 28f, 44f, 6f, p.mint, p.mintLine)
        circle(Offset(58f, 49f), 3f, p.paper, p.mintLine)
        drawLine(p.mintLine, Offset(50f, 62f), Offset(66f, 62f), strokeWidth = LINE_W, cap = StrokeCap.Round)
        drawLine(p.mintLine, Offset(50f, 70f), Offset(62f, 70f), strokeWidth = LINE_W, cap = StrokeCap.Round)
    }
    rotate(5f * sin(TAU * t + 1.8f), Offset(102f, 24f)) {
        drawLine(p.line, Offset(102f, 24f), Offset(102f, 36f), strokeWidth = LINE_W, cap = StrokeCap.Round)
        card(88f, 36f, 28f, 36f, 6f, p.sky, p.skyLine)
        circle(Offset(102f, 45f), 3f, p.paper, p.skyLine)
        drawLine(p.skyLine, Offset(94f, 56f), Offset(110f, 56f), strokeWidth = LINE_W, cap = StrokeCap.Round)
        drawLine(p.skyLine, Offset(94f, 63f), Offset(104f, 63f), strokeWidth = LINE_W, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawNoResults(p: Pal, t: Float) {
    val centre = Offset(72f, 54f)
    for (shift in listOf(0f, 0.5f)) {
        val ph = (t + shift) % 1f
        drawCircle(
            p.line.copy(alpha = 0.6f * (1f - ph)),
            radius = 22f * (1f + 0.55f * ph),
            center = centre,
            style = line(),
        )
    }
    circle(centre, 22f, p.paper, p.line)
    drawLine(p.line, Offset(88f, 70f), Offset(108f, 92f), strokeWidth = 4f, cap = StrokeCap.Round)
    drawLine(p.line, Offset(60f, 54f), Offset(84f, 54f), strokeWidth = LINE_W, cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 5f)))
    circle(Offset(100f, 30f), 3f, p.mint)
}

private fun DrawScope.drawCollection(p: Pal, t: Float) {
    drawRoundRect(p.line, Offset(50f, 26f), Size(64f, 56f), CornerRadius(8f), style = dashes())
    drawRoundRect(p.line, Offset(44f, 34f), Size(64f, 56f), CornerRadius(8f), style = dashes())
    drawRoundRect(p.paper, Offset(38f, 42f), Size(64f, 56f), CornerRadius(8f))
    drawRoundRect(p.line, Offset(38f, 42f), Size(64f, 56f), CornerRadius(8f), style = dashes())
    val beat = pulse(t)
    scale(1f + 0.08f * beat, pivot = Offset(70f, 70f)) {
        circle(Offset(70f, 70f), 13f, p.mint, p.mintLine)
        drawLine(p.mintLine, Offset(70f, 63f), Offset(70f, 77f), strokeWidth = LINE_W, cap = StrokeCap.Round)
        drawLine(p.mintLine, Offset(63f, 70f), Offset(77f, 70f), strokeWidth = LINE_W, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawSearch(p: Pal, t: Float) {
    // a small grid of photos
    val fills = listOf(p.sky, p.paper, p.mint, p.paper, p.mint, p.sky)
    val lines = listOf(p.skyLine, p.line, p.mintLine, p.line, p.mintLine, p.skyLine)
    for (i in 0 until 6) {
        val col = i % 3
        val row = i / 3
        card(34f + col * 28f, 28f + row * 28f, 24f, 24f, 4f, fills[i], lines[i])
    }
    // the magnifier drifts in a slow circle over them
    translate(6f * sin(TAU * t), 4f * cos(TAU * t)) {
        circle(Offset(100f, 68f), 17f, p.paper.copy(alpha = 0.92f), p.line)
        drawArc(
            p.mintLine, startAngle = 200f, sweepAngle = 60f, useCenter = false,
            topLeft = Offset(88f, 56f), size = Size(24f, 24f), style = line(),
        )
        drawLine(p.line, Offset(112f, 80f), Offset(126f, 96f), strokeWidth = 4f, cap = StrokeCap.Round)
    }
    circle(Offset(128f, 30f), 2.5f, p.mint)
    circle(Offset(30f, 100f), 2.5f, p.sky)
}

private fun DrawScope.drawAskInWords(p: Pal, t: Float) {
    // the tail first, so the bubble covers where they join
    val tail = Path().apply { moveTo(50f, 70f); lineTo(44f, 92f); lineTo(70f, 70f); close() }
    fillAndLine(tail, p.paper, p.line)
    card(32f, 26f, 90f, 48f, 12f, p.paper, p.line)
    // three dots that light up one after another, like someone typing
    for (i in 0..2) {
        val ph = (t * 1f - i * 0.12f + 1f) % 1f
        val on = pulse(ph)
        circle(Offset(62f + i * 18f, 50f), 4f + 1.2f * on, p.mint.copy(alpha = 0.35f + 0.65f * on))
    }
    // the photo it describes
    val bob = pulse(t)
    translate(0f, -4f * bob) {
        rotate(8f, Offset(116f, 84f)) {
            card(98f, 62f, 38f, 44f, 4f, p.paper, p.line)
            card(102f, 66f, 30f, 28f, 2f, p.sky, p.skyLine)
            val hill = Path().apply { moveTo(102f, 94f); lineTo(112f, 80f); lineTo(119f, 88f); lineTo(124f, 82f); lineTo(132f, 94f); close() }
            fillAndLine(hill, p.mint, p.mintLine)
        }
    }
}

private fun DrawScope.drawVault(p: Pal, t: Float) {
    val glow = pulse(t)
    circle(Offset(80f, 62f), 40f + 4f * glow, p.mint.copy(alpha = 0.10f + 0.08f * glow))
    // hinges and feet
    drawRoundRect(p.line, Offset(36f, 40f), Size(5f, 12f), CornerRadius(2f), style = line())
    drawRoundRect(p.line, Offset(36f, 74f), Size(5f, 12f), CornerRadius(2f), style = line())
    drawLine(p.line, Offset(52f, 98f), Offset(52f, 104f), strokeWidth = 3f, cap = StrokeCap.Round)
    drawLine(p.line, Offset(108f, 98f), Offset(108f, 104f), strokeWidth = 3f, cap = StrokeCap.Round)
    card(40f, 28f, 80f, 70f, 10f, p.paper, p.line)
    drawRoundRect(p.line.copy(alpha = 0.5f), Offset(46f, 34f), Size(68f, 58f), CornerRadius(6f), style = line(1f))
    // the dial turns a little one way and back
    val centre = Offset(80f, 63f)
    circle(centre, 17f, p.paper, p.line)
    drawCircle(p.mintLine, 17f, centre, style = line(2.2f))
    rotate(28f * sin(TAU * t), centre) {
        for (k in 0 until 3) {
            rotate(k * 60f, centre) {
                drawLine(p.line, Offset(80f, 51f), Offset(80f, 75f), strokeWidth = LINE_W, cap = StrokeCap.Round)
            }
        }
    }
    circle(centre, 4.5f, p.mint, p.mintLine)
}

private fun DrawScope.drawOffline(p: Pal, t: Float) {
    val float = 3f * sin(TAU * t)
    translate(0f, float) {
        val cloud = Path().apply {
            moveTo(52f, 80f)
            cubicTo(38f, 80f, 36f, 60f, 52f, 58f)
            cubicTo(54f, 42f, 78f, 38f, 86f, 52f)
            cubicTo(100f, 46f, 116f, 56f, 110f, 70f)
            cubicTo(122f, 72f, 122f, 80f, 110f, 80f)
            close()
        }
        fillAndLine(cloud, p.paper, p.line)
        // a slash through it
        drawLine(p.paper, Offset(60f, 40f), Offset(104f, 90f), strokeWidth = 7f, cap = StrokeCap.Round)
        drawLine(p.mintLine, Offset(60f, 40f), Offset(104f, 90f), strokeWidth = 2.5f, cap = StrokeCap.Round)
    }
    // three signal dots that blink in turn, waiting for the connection
    for (i in 0..2) {
        val ph = (t - i * 0.18f + 1f) % 1f
        val on = pulse(ph)
        circle(Offset(66f + i * 14f, 102f), 3f, p.sky.copy(alpha = 0.3f + 0.7f * on), null)
    }
}

private fun DrawScope.drawTrash(p: Pal, t: Float) {
    val body = Path().apply { moveTo(52f, 48f); lineTo(58f, 96f); lineTo(102f, 96f); lineTo(108f, 48f); close() }
    fillAndLine(body, p.paper, p.line)
    for (x in listOf(68f, 80f, 92f)) {
        drawLine(p.line, Offset(x + (x - 80f) * 0.1f, 58f), Offset(x, 86f), strokeWidth = LINE_W, cap = StrokeCap.Round)
    }
    // the lid lifts a touch and settles again
    translate(0f, -2.5f * pulse(t)) {
        val handle = Path().apply { moveTo(70f, 46f); lineTo(70f, 38f); lineTo(90f, 38f); lineTo(90f, 46f) }
        drawPath(handle, p.line, style = line())
        drawLine(p.line, Offset(46f, 46f), Offset(114f, 46f), strokeWidth = 2.5f, cap = StrokeCap.Round)
    }
    // photos stay here for a while: a small clock
    val c = Offset(120f, 34f)
    circle(c, 13f, p.paper, p.line)
    drawLine(p.line, c, Offset(c.x, c.y - 7f), strokeWidth = LINE_W, cap = StrokeCap.Round)
    rotate(360f * t, c) {
        drawLine(p.mintLine, c, Offset(c.x + 6f, c.y), strokeWidth = LINE_W, cap = StrokeCap.Round)
    }
    circle(c, 1.6f, p.mintLine)
    circle(Offset(36f, 40f), 2.5f, p.sky)
}

private fun DrawScope.drawMail(p: Pal, t: Float) {
    val rise = pulse(t)
    // the letter peeks out of the envelope
    translate(0f, -5f * rise) {
        card(52f, 34f, 56f, 46f, 4f, p.sky, p.skyLine)
        drawLine(p.skyLine, Offset(60f, 46f), Offset(96f, 46f), strokeWidth = LINE_W, cap = StrokeCap.Round)
        drawLine(p.skyLine, Offset(60f, 54f), Offset(86f, 54f), strokeWidth = LINE_W, cap = StrokeCap.Round)
    }
    card(36f, 54f, 88f, 46f, 6f, p.paper, p.line)
    val flap = Path().apply { moveTo(38f, 58f); lineTo(80f, 84f); lineTo(122f, 58f) }
    drawPath(flap, p.line, style = line())
    // the notification dot
    val dot = pulse(t, 2)
    circle(Offset(124f, 50f), 6f + 1.5f * dot, p.mint, p.mintLine)
}

private fun DrawScope.drawPasswordDone(p: Pal, t: Float) {
    val glow = pulse(t)
    circle(Offset(80f, 62f), 38f + 4f * glow, p.mint.copy(alpha = 0.10f + 0.08f * glow))
    val shield = Path().apply {
        moveTo(80f, 24f); lineTo(112f, 36f); lineTo(112f, 60f)
        cubicTo(112f, 80f, 96f, 92f, 80f, 98f)
        cubicTo(64f, 92f, 48f, 80f, 48f, 60f)
        lineTo(48f, 36f); close()
    }
    fillAndLine(shield, p.paper, p.line)
    scale(1f + 0.08f * glow, pivot = Offset(80f, 62f)) {
        val tick = Path().apply { moveTo(65f, 62f); lineTo(76f, 73f); lineTo(97f, 50f) }
        drawPath(tick, p.mintLine, style = line(3.2f))
    }
    translate(0f, -4f * glow) { drawSparkle(p, 126f, 32f, 1f - 0.4f * glow) }
    circle(Offset(32f, 44f), 2.5f, p.sky)
}

private fun DrawScope.drawBrokenPhoto(p: Pal, t: Float) {
    card(40f, 28f, 80f, 64f, 6f, p.paper, p.line)
    card(46f, 34f, 68f, 46f, 3f, p.sky, p.skyLine)
    val hill = Path().apply { moveTo(46f, 80f); lineTo(64f, 56f); lineTo(76f, 70f); lineTo(88f, 60f); lineTo(114f, 80f); close() }
    fillAndLine(hill, p.mint, p.mintLine)
    // a crack runs down the middle
    val crack = Path().apply {
        moveTo(84f, 28f); lineTo(78f, 44f); lineTo(88f, 56f); lineTo(77f, 70f); lineTo(86f, 92f)
    }
    drawPath(crack, p.paper, style = line(4f))
    drawPath(crack, p.line, style = line())
    // a small warning badge
    val beat = pulse(t)
    scale(1f + 0.07f * beat, pivot = Offset(116f, 90f)) {
        circle(Offset(116f, 90f), 13f, p.paper, p.line)
        drawLine(p.mintLine, Offset(116f, 83f), Offset(116f, 91f), strokeWidth = 2.2f, cap = StrokeCap.Round)
        circle(Offset(116f, 96f), 1.6f, p.mintLine)
    }
}