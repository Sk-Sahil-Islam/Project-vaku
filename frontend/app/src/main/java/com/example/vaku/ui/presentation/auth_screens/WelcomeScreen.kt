package com.example.vaku.ui.presentation.auth_screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.vaku.R
import com.example.vaku.ui.presentation.common.VakuLogo
import com.example.vaku.ui.theme.Mint
import com.example.vaku.ui.theme.NavyGradient
import com.example.vaku.ui.theme.Sky
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val OnNavy = Color(0xFF0A1F5C)
private val GlassNavy = Color(0xFF071336)

// ───────────────────────────── Content ─────────────────────────────

private val demoQueries = listOf(
    "Skydiving two years ago" to 24,
    "Best photo of Pankaj" to 12,
    "Sunset at the beach" to 38,
    "Birthday last year" to 56,
)

private data class Feature(val icon: Int, val title: String, val body: String)

private val features = listOf(
    Feature(R.drawable.rounded_search_24, "Search by memory", "Describe a photo and Vaku finds it."),
    Feature(R.drawable.rounded_shield_24, "You're in control", "You choose which albums Vaku can use."),
    Feature(R.drawable.rounded_lock_24, "Hidden stays hidden", "Hidden photos are never uploaded or searched."),
)

private data class TilePalette(val top: Color, val bottom: Color, val sun: Color)

private val palettes = listOf(
    TilePalette(Color(0xFFFFB27A), Color(0xFF8E4BC2), Color(0xFFFFE9B0)), // sunset
    TilePalette(Color(0xFF1C3FA0), Color(0xFF6BB3FF), Color(0xFFEAF4FF)), // ocean
    TilePalette(Color(0xFF2D6A4F), Color(0xFFA8E6CF), Color(0xFFFFF3C4)), // forest
    TilePalette(Color(0xFF3B2A8F), Color(0xFFB18CFF), Color(0xFFFFE0F0)), // dusk
    TilePalette(Color(0xFF0F4C81), Color(0xFF3DDBB0), Color(0xFFE6FFF7)), // lagoon
    TilePalette(Color(0xFFFF6B81), Color(0xFF6A3DE8), Color(0xFFFFE3EA)), // rose
)

private val column1 = listOf(150, 110, 170, 130, 160)
private val column2 = listOf(120, 170, 110, 160, 140)
private val column3 = listOf(160, 130, 150, 110, 170)

// ───────────────────────────── Screen ─────────────────────────────

@Composable
fun WelcomeScreen(
    onLogin: () -> Unit,
    onSignUp: () -> Unit,
    onSkip: () -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    val infinite = rememberInfiniteTransition(label = "welcome")
    val drift by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing)),
        label = "drift",
    )
    // Three photo columns drifting at different speeds, the middle one in the opposite direction
    val scroll1 = infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(30_000, easing = LinearEasing)), label = "c1")
    val scroll2 = infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(38_000, easing = LinearEasing)), label = "c2")
    val scroll3 = infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(26_000, easing = LinearEasing)), label = "c3")

    val marqueeAlpha by animateFloatAsState(
        targetValue = if (shown) 0.9f else 0f,
        animationSpec = tween(1400, easing = FastOutSlowInEasing),
        label = "marqueeAlpha",
    )

    BoxWithConstraints(Modifier.fillMaxSize().background(NavyGradient)) {
        val compact = maxHeight < 700.dp

        // Slow moving light behind everything
        Canvas(Modifier.fillMaxSize()) {
            val a = drift * 2f * PI.toFloat()
            val c1 = Offset(size.width * (0.88f + 0.10f * cos(a)), size.height * (0.10f + 0.05f * sin(a)))
            drawCircle(
                brush = Brush.radialGradient(listOf(Sky.copy(alpha = 0.30f), Color.Transparent), center = c1, radius = size.width * 0.8f),
                radius = size.width * 0.8f,
                center = c1,
            )
            val c2 = Offset(size.width * (0.05f + 0.12f * sin(a)), size.height * (0.72f + 0.04f * cos(a)))
            drawCircle(
                brush = Brush.radialGradient(listOf(Mint.copy(alpha = 0.16f), Color.Transparent), center = c2, radius = size.width * 0.7f),
                radius = size.width * 0.7f,
                center = c2,
            )
        }

        // Endless wall of "photos" that fades out towards the text
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.72f)
                .alpha(marqueeAlpha)
                .verticalFade()
                .clipToBounds()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MarqueeColumn(column1, 0, scroll1, up = true, Modifier.weight(1f))
            MarqueeColumn(column2, 2, scroll2, up = false, Modifier.weight(1f))
            MarqueeColumn(column3, 4, scroll3, up = true, Modifier.weight(1f))
        }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
        ) {
            // Header
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                VakuLogo(34.dp)
                Spacer(Modifier.width(10.dp))
                Text("Vaku", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Surface(
                    onClick = onSkip,
                    shape = CircleShape,
                    color = GlassNavy.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                ) {
                    Text(
                        "Skip",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                    )
                }
            }

            // The product in one picture: a search that types itself
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Reveal(shown, delayMillis = 500) { DemoSearch(Modifier.fillMaxWidth()) }
            }

            Reveal(shown, delayMillis = 250) {
                Text(
                    buildAnnotatedString {
                        append("Your photos, searchable by ")
                        withStyle(SpanStyle(brush = Brush.horizontalGradient(listOf(Sky, Mint)))) { append("memory") }
                        append(".")
                    },
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White,
                )
            }

            if (!compact) {
                Spacer(Modifier.height(10.dp))
                Reveal(shown, delayMillis = 400) {
                    Text(
                        "Describe a photo in your own words and Vaku finds it.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Reveal(shown, delayMillis = 550) { FeatureCarousel() }
            }

            Spacer(Modifier.height(if (compact) 16.dp else 24.dp))

            Reveal(shown, delayMillis = 700) {
                Column {
                    ShimmerButton("Create account", onSignUp)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onLogin,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    ) { Text("I already have an account", style = MaterialTheme.typography.labelLarge) }
                }
            }

            if (!compact) {
                Spacer(Modifier.height(10.dp))
                Reveal(shown, delayMillis = 850, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(
                        "You can browse your gallery without an account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.55f),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// ───────────────────────────── Pieces ─────────────────────────────

/** Fade + rise into place, with a delay so the screen builds up one piece at a time. */
@Composable
private fun Reveal(
    visible: Boolean,
    delayMillis: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(700, delayMillis)) +
                slideInVertically(tween(700, delayMillis, FastOutSlowInEasing)) { it / 4 },
        exit = ExitTransition.None,
    ) { content() }
}

/** Transparent at the top and bottom, visible in the middle (works on any background). */
private fun Modifier.verticalFade(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                0.08f to Color.Black,
                0.30f to Color.Black,
                0.72f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

@Composable
private fun MarqueeColumn(
    heights: List<Int>,
    seedOffset: Int,
    progress: State<Float>,
    up: Boolean,
    modifier: Modifier = Modifier,
) {
    val gap = 10
    val cycleDp = heights.sumOf { it + gap }
    Column(
        modifier
            .wrapContentHeight(align = Alignment.Top, unbounded = true)
            .graphicsLayer {
                val cycle = cycleDp.dp.toPx()
                translationY = if (up) -progress.value * cycle else (progress.value - 1f) * cycle
            },
        verticalArrangement = Arrangement.spacedBy(gap.dp),
    ) {
        // Two copies back to back: when the first has scrolled out, the second sits exactly where it started
        repeat(2) {
            heights.forEachIndexed { i, h -> PhotoTile(seed = seedOffset + i, height = h.dp) }
        }
    }
}

/** A little drawn "photo": sky gradient, sun and two hills. */
@Composable
private fun PhotoTile(seed: Int, height: Dp) {
    val p = palettes[seed % palettes.size]
    Canvas(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(20.dp))) {
        drawRect(Brush.verticalGradient(listOf(p.top, p.bottom)))

        val sunX = size.width * (0.22f + 0.56f * (((seed * 53) % 100) / 100f))
        drawCircle(p.sun.copy(alpha = 0.92f), radius = size.width * 0.13f, center = Offset(sunX, size.height * 0.27f))

        val back = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, size.height * 0.70f)
            lineTo(size.width * 0.32f, size.height * 0.48f)
            lineTo(size.width * 0.62f, size.height * 0.72f)
            lineTo(size.width * 0.82f, size.height * 0.58f)
            lineTo(size.width, size.height * 0.74f)
            lineTo(size.width, size.height)
            close()
        }
        drawPath(back, Color.Black.copy(alpha = 0.22f))

        val front = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, size.height * 0.84f)
            lineTo(size.width * 0.40f, size.height * 0.66f)
            lineTo(size.width * 0.75f, size.height * 0.86f)
            lineTo(size.width, size.height * 0.78f)
            lineTo(size.width, size.height)
            close()
        }
        drawPath(front, Color.Black.copy(alpha = 0.38f))
    }
}

/** A search bar that types example searches by itself and pops up "N photos found". */
@Composable
private fun DemoSearch(modifier: Modifier = Modifier) {
    var text by remember { mutableStateOf("") }
    var found by remember { mutableStateOf(false) }
    var foundCount by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        delay(1100)
        var i = 0
        while (true) {
            val (query, count) = demoQueries[i % demoQueries.size]
            for (n in 1..query.length) {
                text = query.take(n)
                delay(55)
            }
            delay(280)
            foundCount = count
            found = true
            delay(2100)
            found = false
            delay(250)
            while (text.isNotEmpty()) {
                text = text.dropLast(2)
                delay(18)
            }
            delay(350)
            i++
        }
    }

    val cursor by rememberInfiniteTransition(label = "cursor").animateFloat(
        initialValue = 1f, targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "cursorAlpha",
    )

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = GlassNavy.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
            shadowElevation = 12.dp,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.rounded_search_24), null, tint = Sky)
                Spacer(Modifier.width(12.dp))
                Text(text, color = Color.White, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                Box(Modifier.padding(start = 2.dp).width(2.dp).height(20.dp).alpha(cursor).background(Sky))
            }
        }
        Spacer(Modifier.height(12.dp))
        // Fixed height so the bar doesn't jump when the chip appears
        Box(Modifier.height(36.dp), contentAlignment = Alignment.Center) {
            FoundChip(visible = found, count = foundCount)
        }
    }
}

/**
 * Its own function on purpose: written inline inside Column { }, the compiler picks
 * ColumnScope.AnimatedVisibility and refuses to call it from the nested Box.
 */
@Composable
private fun FoundChip(visible: Boolean, count: Int) {
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
        exit = scaleOut() + fadeOut(),
    ) {
        Surface(
            shape = CircleShape,
            color = Mint.copy(alpha = 0.20f),
            border = BorderStroke(1.dp, Mint.copy(alpha = 0.5f)),
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.rounded_check_24), null, Modifier.size(16.dp), tint = Mint)
                Spacer(Modifier.width(6.dp))
                Text("$count photos found", color = Mint, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** One feature at a time, sliding through, with a progress dot row. */
@Composable
private fun FeatureCarousel() {
    var index by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3400)
            index = (index + 1) % features.size
        }
    }

    Column {
        AnimatedContent(
            targetState = index,
            modifier = Modifier.height(48.dp),
            transitionSpec = {
                (fadeIn(tween(450, delayMillis = 120)) + slideInVertically(tween(450)) { it / 2 }) togetherWith
                        (fadeOut(tween(220)) + slideOutVertically(tween(220)) { -it / 2 })
            },
            label = "feature",
        ) { i ->
            val f = features[i]
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(f.icon), null, Modifier.size(22.dp), tint = Sky) }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(f.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(f.body, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.65f))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            features.indices.forEach { i ->
                val dotWidth by animateDpAsState(if (i == index) 22.dp else 6.dp, tween(300), label = "dot")
                Box(
                    Modifier
                        .height(6.dp)
                        .width(dotWidth)
                        .clip(CircleShape)
                        .background(if (i == index) Sky else Color.White.copy(alpha = 0.25f)),
                )
            }
        }
    }
}

/** White call-to-action with a soft light sweep that passes over it every few seconds. */
@Composable
private fun ShimmerButton(text: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)

    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(shape),
        shape = shape,
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = OnNavy),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}