package com.example.vaku.ui.splash

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vaku.data.startup.StartupState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

enum class SplashPhase {
    /** Splash only. The app behind it is not even composed yet, so the animation never competes with it. */
    Loading,

    /** The app is composed behind the splash and the splash is opening up like a lens. */
    Revealing,

    /** Splash gone. */
    Done,
}

// Must be the same colour as windowSplashScreenBackground (colors.xml: vaku_splash_bg) so the hand-over from the
// system splash is invisible.
private val SplashBg = Color(0xFF0A1230)
private val Ice = Color(0xFFE9F0FF)
private val Mint = Color(0xFF52E9D3)
private val Sky = Color(0xFF6BB3FF)
private val Violet = Color(0xFF7B5CFF)
private val Pink = Color(0xFFFF5C95)

private const val WORDMARK = "vaku"
private const val TAGLINE = "Find any photo, just by describing it"

/**
 * The system splash (res/drawable/ic_splash_logo.xml) shows the complete logo, centred on the screen, at [ART_UNIT_DP]
 * dp per artwork unit. This splash starts from exactly that picture and grows from there.
 * [ANCHOR_ART_X]/[ANCHOR_ART_Y] is the point of the 1254-unit artwork that sits at the screen centre at the start (the
 * centre of the smallest circle around the logo, which is what Android 12+ crops the system splash icon to).
 */
private const val ART_UNIT_DP = 94f / 572.62f
private const val ANCHOR_ART_X = 663.09f
private const val ANCHOR_ART_Y = 716.50f

/** Where the logo ends up: its anchor sits at this fraction of the screen height, enlarged by [FINAL_CAMERA]. */
private const val FINAL_CENTER_Y = 0.40f
private const val FINAL_CAMERA = 1.45f
/** Distance in artwork units from the anchor down to the bottom of the handle, for placing the wordmark. */
private const val LOGO_BELOW_ANCHOR = 400f
private const val SETTLE_MS = 240L
private const val EXIT_MS = 780

private val ExitEasing = CubicBezierEasing(0.55f, 0f, 0.85f, 0.45f)

/**
 * The animated splash.
 *
 * Intro (about 1.8 s): background glow, the main card drops in, the other cards fan out, the magnifier pops in and
 * its handle grows, the word "vaku" appears letter by letter. Then it loops quietly: the magnifier drifts over the
 * photos and a glint passes over the logo, while the bar shows the real progress of [AppStartup].
 *
 * When [ready] (startup finished and the intro played) the app is composed behind the splash ([onRevealStart]), and the
 * splash opens: the glass turns see-through and the logo zooms toward the viewer, so you "fly through the lens" into
 * the app. [onFinished] is called when it is gone.
 */
@Composable
fun VakuSplash(
    startup: StartupState,
    ready: Boolean,
    onRevealStart: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgIn = remember { Animatable(0f) }
    // The main card is already on screen (it is the system splash), so it starts in place.
    val glide = remember { Animatable(0f) }
    // Everything starts assembled: that is what the system splash shows, and the two must match.
    val cards = remember { Animatable(1f) }
    val ring = remember { Animatable(1f) }
    val handle = remember { Animatable(1f) }
    val lens = remember { Animatable(1f) }
    val letters = remember { List(WORDMARK.length) { Animatable(0f) } }
    val chrome = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    var introDone by remember { mutableStateOf(false) }

    // ---- intro choreography ------------------------------------------------------------------------------------
    LaunchedEffect(Unit) {
        coroutineScope {
            launch { bgIn.animateTo(1f, tween(900, easing = LinearOutSlowInEasing)) }
            // The logo rises and grows a little while the rest of the screen comes in
            launch { delay(120); glide.animateTo(1f, tween(1300, easing = FastOutSlowInEasing)) }
            // A small, springy "breath": the cards open a touch more, the ring pops, then both settle
            launch {
                delay(160)
                cards.animateTo(1.09f, tween(260, easing = FastOutSlowInEasing))
                cards.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 140f))
            }
            launch {
                delay(300)
                ring.animateTo(1.07f, tween(220, easing = FastOutSlowInEasing))
                ring.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 220f))
            }
            launch {
                delay(700)
                coroutineScope {
                    letters.forEachIndexed { i, a ->
                        launch {
                            delay(i * 80L)
                            a.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 260f))
                        }
                    }
                }
            }
            launch { delay(900); chrome.animateTo(1f, tween(500)) }
        }
        introDone = true
    }

    // ---- idle loops (read only while drawing, so they never recompose anything) -------------------------------
    val infinite = rememberInfiniteTransition(label = "splash")
    val drift = infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
        label = "drift",
    )
    val scan = infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3_600, easing = LinearEasing), RepeatMode.Restart),
        label = "scan",
    )
    val shimmer = infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_600, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmer",
    )

    // ---- progress bar: eases toward the real value ------------------------------------------------------------
    val target = if (ready) 1f else startup.progress.coerceAtMost(0.97f)
    val shownProgress = remember { Animatable(0f) }
    LaunchedEffect(target) { shownProgress.animateTo(target, tween(500, easing = FastOutSlowInEasing)) }

    // ---- hand-over to the app ----------------------------------------------------------------------------------
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        snapshotFlow { introDone }.first { it }
        onRevealStart()                       // the app is composed behind the splash from here on
        withFrameNanos { }
        withFrameNanos { }
        delay(SETTLE_MS)                      // let its first frame and its data arrive
        exit.animateTo(1f, tween(EXIT_MS, easing = ExitEasing))
        onFinished()
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .semantics { contentDescription = "Vaku is loading" }
            // The splash covers the app: swallow every touch until it is gone.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            },
    ) {
        // Wordmark sits under the logo's final position
        val wordmarkTop: Dp = maxHeight * FINAL_CENTER_Y + (LOGO_BELOW_ANCHOR * ART_UNIT_DP * FINAL_CAMERA).dp

        // ===== Canvas: background, then the logo. Offscreen so the "lens hole" can really cut through to the app.
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Only the lens hole needs an offscreen layer; skipping it the rest of the time saves a full-screen buffer
                    compositingStrategy = if (exit.value > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                },
        ) {
            // Starts as the system splash (card centred, 1x) and glides up while growing a little
            val g = glide.value
            val camera = 1f + (FINAL_CAMERA - 1f) * g
            val unit = ART_UNIT_DP.dp.toPx() * camera
            val side = LOGO_ART * unit
            val center = Offset(size.width / 2f, size.height * (0.5f + (FINAL_CENTER_Y - 0.5f) * g))
            val topLeft = Offset(center.x - ANCHOR_ART_X * unit, center.y - ANCHOR_ART_Y * unit)
            val lensCenter = Offset(topLeft.x + LOGO_LENS_X * unit, topLeft.y + LOGO_LENS_Y * unit)
            val e = exit.value

            drawBackdrop(center, bgIn.value, drift.value, this.density)

            // Zoom until the glass is bigger than the screen
            val farthest = max(
                max(hypot(lensCenter.x, lensCenter.y), hypot(size.width - lensCenter.x, lensCenter.y)),
                max(
                    hypot(lensCenter.x, size.height - lensCenter.y),
                    hypot(size.width - lensCenter.x, size.height - lensCenter.y),
                ),
            )
            val zoomMax = max(2f, farthest / (LOGO_LENS_RADIUS * unit) * 1.1f)
            val zoom = exp(ln(zoomMax) * e)

            if (e > 0f) {
                // The glass is a hole in the backdrop: the app shows through it
                drawCircle(Color.Black, radius = LOGO_LENS_RADIUS * unit * zoom, center = lensCenter, blendMode = BlendMode.Clear)
            }

            val t = scan.value * 2f * PI.toFloat()
            val idle = glide.value * (1f - smooth(e * 3f))
            val glintPhase = (scan.value - 0.35f) / 0.3f
            val pose = LogoPose(
                cardsOpen = cards.value,
                ringIn = ring.value,
                handleIn = handle.value,
                lensIn = lens.value,
                lensOpen = 1f - smooth(e / 0.35f),
                cardsAlpha = 1f - smooth(e / 0.5f),
                scanX = sin(t) * 16f * idle,
                scanY = sin(2f * t) * 10f * idle,
                sway = sin(t + 1f) * idle,
                shine = if (introDone && e == 0f && glintPhase in 0f..1f) glintPhase else -1f,
                glint = sin(t) * idle,
                alpha = 1f - smooth((e - 0.75f) / 0.25f),
            )
            drawVakuLogo(topLeft, side, pose, zoom)
        }

        // ===== Wordmark and tagline, under the logo
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = wordmarkTop - 6.dp)
                .alpha(1f - (exit.value * 4f).coerceAtMost(1f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WORDMARK.forEachIndexed { i, ch ->
                    Text(
                        text = ch.toString(),
                        color = Ice,
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.graphicsLayer {
                            val p = letters[i].value
                            alpha = p.coerceIn(0f, 1f)
                            translationY = (1f - p) * 26.dp.toPx()
                            val sc = 0.85f + 0.15f * p
                            scaleX = sc
                            scaleY = sc
                        },
                    )
                }
            }
            Text(
                text = TAGLINE,
                color = Ice.copy(alpha = 0.62f),
                fontSize = 14.sp,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .graphicsLayer {
                        alpha = chrome.value
                        translationY = (1f - chrome.value) * 10.dp.toPx()
                    },
            )
        }

        // ===== Status and progress, at the bottom
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 52.dp)
                .alpha(chrome.value * (1f - (exit.value * 4f).coerceAtMost(1f))),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Crossfade(
                targetState = startup.stage,
                animationSpec = tween(300),
                label = "stage",
            ) { stage ->
                Text(text = stage.label(), color = Ice.copy(alpha = 0.78f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            Text(
                text = startup.detail(),
                color = Ice.copy(alpha = 0.45f),
                fontSize = 12.sp,
                modifier = Modifier
                    .padding(top = 3.dp)
                    .height(16.dp),
            )
            ProgressBar(
                progress = { shownProgress.value },
                shimmer = { shimmer.value },
                modifier = Modifier
                    .padding(top = 12.dp)
                    .width(200.dp)
                    .height(5.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Pieces
// ---------------------------------------------------------------------------------------------------------------

@Composable
private fun ProgressBar(
    progress: () -> Float,
    shimmer: () -> Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val r = CornerRadius(size.height / 2f)
        drawRoundRect(Ice.copy(alpha = 0.12f), cornerRadius = r)
        val w = size.width * progress().coerceIn(0f, 1f)
        if (w <= 0f) return@Canvas
        val fill = Brush.horizontalGradient(listOf(Mint, Sky, Violet, Pink), startX = 0f, endX = size.width)
        drawRoundRect(fill, size = Size(max(w, size.height), size.height), cornerRadius = r)
        // A soft highlight runs along the bar so it never looks frozen while a long step is running
        val x = (shimmer() * 1.6f - 0.3f) * size.width
        drawRoundRect(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
                startX = x - 36.dp.toPx(), endX = x + 36.dp.toPx(),
            ),
            size = Size(max(w, size.height), size.height),
            cornerRadius = r,
        )
    }
}

private class Blob(val color: Color, val ax: Float, val ay: Float, val radius: Float, val orbit: Float, val laps: Int, val phase: Float)

private val BLOBS = listOf(
    Blob(Color(0xFF2BD9B8), 0.12f, 0.20f, 0.60f, 0.10f, 1, 0.0f),
    Blob(Color(0xFF5B5BFF), 0.92f, 0.28f, 0.65f, 0.12f, 2, 2.1f),
    Blob(Color(0xFFFF5C95), 0.85f, 0.88f, 0.60f, 0.10f, 1, 4.0f),
    Blob(Color(0xFF2D8CFF), 0.08f, 0.82f, 0.65f, 0.12f, 2, 1.0f),
)

private class Tile(val x: Float, val laps: Int, val phase: Float, val size: Float, val color: Color, val tilt: Float)

private val TILE_COLORS = listOf(Mint, Sky, Violet, Pink)

/** Little "photos" drifting upward, very faint. Fixed seed: the same picture every launch. */
private val TILES: List<Tile> = Random(7).let { r ->
    List(16) {
        Tile(
            x = r.nextFloat(),
            laps = 1 + r.nextInt(3),
            phase = r.nextFloat(),
            size = 8f + r.nextFloat() * 16f,
            color = TILE_COLORS[r.nextInt(TILE_COLORS.size)],
            tilt = r.nextFloat() * 40f - 20f,
        )
    }
}

/** [t] is 0..1 over 24 s and every motion uses whole laps, so the loop has no seam. */
private fun DrawScope.drawBackdrop(logoCenter: Offset, appear: Float, t: Float, density: Float) {
    drawRect(SplashBg)
    if (appear <= 0f) return

    // Cool glow behind the logo
    drawRect(
        brush = Brush.radialGradient(
            listOf(Color(0xFF1B3A9E).copy(alpha = 0.55f * appear), Color.Transparent),
            center = logoCenter,
            radius = size.maxDimension * 0.6f,
        ),
    )

    val twoPi = 2f * PI.toFloat()
    for (b in BLOBS) {
        val a = t * twoPi * b.laps + b.phase
        val c = Offset(
            size.width * b.ax + kotlin.math.cos(a) * size.width * b.orbit,
            size.height * b.ay + sin(a) * size.height * b.orbit * 0.6f,
        )
        val radius = size.maxDimension * b.radius * 0.55f
        drawCircle(
            brush = Brush.radialGradient(
                listOf(b.color.copy(alpha = 0.30f * appear), Color.Transparent),
                center = c,
                radius = radius,
            ),
            radius = radius,
            center = c,
        )
    }

    for (tile in TILES) {
        val f = (tile.phase + t * tile.laps) % 1f
        val y = size.height * (1.1f - 1.2f * f)
        val x = size.width * tile.x + sin((f * 2f + tile.phase) * twoPi) * 14f * density
        val fade = sin(PI.toFloat() * f)            // 0 at both ends: tiles fade in and out
        val s = tile.size * density
        rotate(degrees = tile.tilt, pivot = Offset(x, y)) {
            drawRoundRect(
                color = tile.color.copy(alpha = 0.20f * fade * appear),
                topLeft = Offset(x - s * 0.625f, y - s / 2f),
                size = Size(s * 1.25f, s),
                cornerRadius = CornerRadius(s * 0.25f),
            )
        }
    }
}

private fun smooth(x: Float): Float {
    val v = x.coerceIn(0f, 1f)
    return v * v * (3f - 2f * v)
}

private fun StartupState.Stage.label(): String = when (this) {
    StartupState.Stage.Gallery -> "Opening your gallery"
    StartupState.Stage.Layout -> "Organizing your moments"
    StartupState.Stage.Index -> "Indexing your photos"
    StartupState.Stage.Thumbnails -> "Preparing previews"
    StartupState.Stage.WarmUp -> "Warming up search"
    StartupState.Stage.Ready -> "All set"
}

/** "1,204 of 3,400" while photos are being indexed, otherwise empty. */
private fun StartupState.detail(): String =
    if (stage == StartupState.Stage.Index && indexTotal > 0)
        String.format(Locale.getDefault(), "%,d of %,d", indexDone, indexTotal)
    else ""