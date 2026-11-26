package com.example.vaku.ui.presentation.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.example.vaku.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// X's like pink. Change this one line if you want your own colour (e.g. Color(0xFFFF5A6E)).
private val LikePink = Color(0xFFF91880)

// Particle colours, cycled around the burst.
private val BurstColors = listOf(
    Color(0xFFF91880), // pink
    Color(0xFFFFAD1F), // orange
    Color(0xFF7856FF), // purple
    Color(0xFF00BA7C), // green
    Color(0xFF1D9BF0), // blue
)

private const val ParticleCount = 10

/**
 * Like button with an X-style animation.
 *
 * Like:   press-dip -> heart fills and pops (avd_favorite) + ring that expands and hollows out
 *         + coloured particles that fly outward, shrink and fade.
 * Unlike: plays avd_favorite in reverse (no ring, no particles).
 *
 * Wrap the call site in `key(photoId) { ... }` so swiping to another photo resets the state and
 * does not trigger a burst just because the new photo happens to be liked.
 */
@OptIn(ExperimentalAnimationGraphicsApi::class)
@Composable
fun FavoriteButton(
    liked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    unlikedTint: Color = Color.White,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.82f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "favPress",
    )
    val tint by animateColorAsState(if (liked) LikePink else unlikedTint, label = "favTint")
    val image = AnimatedImageVector.animatedVectorResource(R.drawable.avd_favorite)

    // 1f = idle (nothing drawn). Runs 0f -> 1f only when the heart goes from unliked to liked.
    val burst = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(liked) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (liked) {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(durationMillis = 600, easing = LinearOutSlowInEasing))
        } else {
            burst.snapTo(1f)
        }
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        // Drawn in a sibling Canvas (not inside the IconButton) because IconButton clips to a
        // 40dp circle. Radius stays under ~24dp so it also fits inside a 52dp-high pill.
        Canvas(Modifier.requiredSize(56.dp)) {
            val p = burst.value
            if (p >= 1f) return@Canvas
            val c = center
            val eased = 1f - (1f - p) * (1f - p) * (1f - p) // ease-out cubic

            // Ring: starts as a small disc, grows, and the middle empties out while it fades.
            val ringR = lerp(4.dp.toPx(), 21.dp.toPx(), eased)
            val hollow = (p / 0.55f).coerceIn(0f, 1f)
            val strokeW = (ringR * (1f - hollow)).coerceAtLeast(1.5.dp.toPx())
            val ringAlpha = 1f - ((p - 0.3f) / 0.7f).coerceIn(0f, 1f)
            drawCircle(
                color = LikePink.copy(alpha = ringAlpha),
                radius = ringR - strokeW / 2f,
                center = c,
                style = Stroke(width = strokeW),
            )

            // Particles: start slightly after the ring, fly out, shrink and fade.
            val pp = ((p - 0.1f) / 0.9f).coerceIn(0f, 1f)
            val pe = 1f - (1f - pp) * (1f - pp) * (1f - pp)
            val dist = lerp(9.dp.toPx(), 22.dp.toPx(), pe)
            val alpha = 1f - pp * pp
            for (i in 0 until ParticleCount) {
                val angle = (2.0 * PI * i / ParticleCount - PI / 2.0).toFloat()
                val base = if (i % 2 == 0) 2.6.dp.toPx() else 1.8.dp.toPx()
                drawCircle(
                    color = BurstColors[i % BurstColors.size].copy(alpha = alpha),
                    radius = base * (1f - pp * 0.8f),
                    center = Offset(c.x + cos(angle) * dist, c.y + sin(angle) * dist),
                )
            }
        }

        IconButton(onClick = onClick, interactionSource = interaction) {
            Icon(
                painter = rememberAnimatedVectorPainter(image, atEnd = liked),
                contentDescription = if (liked) "Remove from favorites" else "Add to favorites",
                tint = tint,
                modifier = Modifier.graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                },
            )
        }
    }
}