package com.example.vaku.feature.search

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.example.vaku.ui.components.rememberReduceMotion
import com.example.vaku.ui.theme.Mint
import com.example.vaku.ui.theme.MintOnLight

private const val SORT_MS = 4800

private val SortLabels = listOf("Beach", "Food", "Dog")

private val PhotoSide = 56.dp

// The little "photos", in the order of SortLabels. Each is drawn on a 64 × 64 grid
private val SortPhotos: List<DrawScope.() -> Unit> = listOf({ beach() }, { food() }, { dog() })

private fun DrawScope.background(color: Long) = drawRect(Color(color), Offset.Zero, Size(64f, 64f))

private fun DrawScope.circle(x: Float, y: Float, r: Float, color: Long) = drawCircle(Color(color), r, Offset(x, y))

/** An ellipse from its centre and its two radii. */
private fun DrawScope.oval(x: Float, y: Float, rx: Float, ry: Float, color: Long) =
    drawOval(Color(color), Offset(x - rx, y - ry), Size(rx * 2, ry * 2))

private fun DrawScope.beach() {
    background(0xFF8FD3FF)
    circle(48f, 15f, 8f, 0xFFFFD54A) // sun
    drawRect(Color(0xFF1E8FD5), Offset(0f, 32f), Size(64f, 20f)) // sea
    val sand = Path().apply {
        moveTo(0f, 45f)
        quadraticBezierTo(20f, 38f, 64f, 48f)
        lineTo(64f, 64f)
        lineTo(0f, 64f)
        close()
    }
    drawPath(sand, Color(0xFFF6D796))
    // Umbrella: the top half of an oval, then its pole
    drawArc(Color(0xFFFF5A5F), 180f, 180f, true, Offset(9f, 22f), Size(26f, 22f))
    drawLine(Color(0xFF7A4A24), Offset(22f, 33f), Offset(26f, 53f), 2.5f, StrokeCap.Round)
}

private fun DrawScope.food() {
    background(0xFFFF8A65)
    circle(32f, 34f, 26f, 0xFFFFFFFF) // plate
    circle(32f, 34f, 19f, 0xFFF2B84B) // crust
    circle(32f, 34f, 15f, 0xFFE4572E) // sauce
    circle(25f, 29f, 4f, 0xFFFFF3C4)
    circle(39f, 30f, 4f, 0xFFFFF3C4)
    circle(33f, 42f, 4f, 0xFFFFF3C4)
    oval(32f, 33f, 5f, 3f, 0xFF3F9B4F) // basil
}

private fun DrawScope.dog() {
    val ink = 0xFF2B1A10
    background(0xFFB9A6FF)
    oval(14f, 30f, 8f, 16f, 0xFF8A5330) // ears
    oval(50f, 30f, 8f, 16f, 0xFF8A5330)
    oval(32f, 34f, 19f, 20f, 0xFFE0A562) // head
    oval(32f, 43f, 12f, 10f, 0xFFFBE8C8) // muzzle
    circle(24f, 29f, 3f, ink)
    circle(40f, 29f, 3f, ink)
    oval(32f, 38f, 5f, 3.5f, ink) // nose
    val mouth = Path().apply {
        moveTo(32f, 41f)
        lineTo(32f, 45f)
        moveTo(26f, 45f)
        quadraticBezierTo(29f, 49f, 32f, 45f)
        quadraticBezierTo(35f, 49f, 38f, 45f)
    }
    drawPath(mouth, Color(ink), style = Stroke(2f, cap = StrokeCap.Round))
}

/** The body of the indexing sheet: photos sorting into labels, and why that takes a while. */
@Composable
internal fun WhyIndexing(dark: Boolean, bottomPadding: Dp, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 8.dp),
    ) {
        SortingAnimation(dark)
        Spacer(Modifier.height(20.dp))
        Text(
            "Why is it indexing?",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(12.dp))
        PrivacyBadges(dark)
        Spacer(Modifier.height(12.dp))
        Text(
            "Vaku is labeling your photos so you can filter by what’s in them.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Please wait for it to finish. Labels unlock then, so none of your photos get missed.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(bottomPadding + 8.dp))
    }
}

private enum class Badge(val label: String) {
    Private("Private"),
    OnPhone("On your phone"),
    Offline("Works offline"),
}

/** Side by side while they fit; a badge that doesn't moves to the next row. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrivacyBadges(dark: Boolean) {
    val mint = if (dark) Mint else MintOnLight
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Badge.entries.forEach { badge ->
            Row(
                Modifier
                    .background(mint.copy(alpha = 0.12f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BadgeIcon(badge, mint)
                Text(
                    badge.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** A lock, a phone or a crossed-out signal, drawn on a 24 × 24 grid. */
@Composable
private fun BadgeIcon(badge: Badge, color: Color) {
    Canvas(Modifier.size(18.dp)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(2f, cap = StrokeCap.Round)
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
                drawLine(color, Offset(x1, y1), Offset(x2, y2), 2f, StrokeCap.Round)

            when (badge) {
                Badge.Private -> {
                    drawRoundRect(color, Offset(5f, 11f), Size(14f, 10f), CornerRadius(2f), style = stroke)
                    drawArc(color, 180f, 180f, false, Offset(8f, 3f), Size(8f, 8f), style = stroke) // shackle
                    line(8f, 7f, 8f, 11f)
                    line(16f, 7f, 16f, 11f)
                }
                Badge.OnPhone -> {
                    drawRoundRect(color, Offset(7f, 2f), Size(10f, 20f), CornerRadius(2.5f), style = stroke)
                    line(11f, 18f, 13f, 18f)
                }
                Badge.Offline -> {
                    // Three signal arcs around a dot, struck through
                    for (r in listOf(5f, 10f)) {
                        drawArc(color, 225f, 90f, false, Offset(12f - r, 20f - r), Size(r * 2, r * 2), style = stroke)
                    }
                    drawCircle(color, 1.5f, Offset(12f, 20f))
                    line(4f, 4f, 20f, 20f)
                }
            }
        }
    }
}

/** One photo after another appears at the top, then drops into its label. */
@Composable
private fun SortingAnimation(dark: Boolean) {
    val reduce = rememberReduceMotion()
    val phase = if (reduce) {
        remember { mutableFloatStateOf(0.15f) }
    } else {
        rememberInfiniteTransition(label = "sorting").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(SORT_MS, easing = LinearEasing)),
            label = "sortPhase",
        )
    }
    val mint = if (dark) Mint else MintOnLight
    val onMint = MaterialTheme.colorScheme.surfaceContainerHigh

    BoxWithConstraints(Modifier.fillMaxWidth().height(146.dp)) {
        val width = maxWidth
        SortPhotos.forEachIndexed { i, picture ->
            Canvas(
                Modifier
                    .size(PhotoSide)
                    // The phase is read here, so the animation moves layers without recomposing
                    .graphicsLayer {
                        // Still picture for reduced motion: every photo resting above its own label
                        val t = if (reduce) 0.15f else (phase.value - i / 3f + 1f) % 1f
                        val appear = (t / 0.1f).coerceIn(0f, 1f)
                        val drop = ((t - 0.18f) / 0.14f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
                        val sink = ((t - 0.32f) / 0.08f).coerceIn(0f, 1f)
                        val scale = lerp(lerp(lerp(0.4f, 1f, appear), 0.6f, drop), 0.3f, sink)
                        val labelX = width.toPx() * (i * 2 + 1) / 6f
                        val x = if (reduce) labelX else lerp(width.toPx() / 2, labelX, drop)
                        val top = PhotoSide.toPx() / 2 + 4.dp.toPx()
                        val y = lerp(lerp(top, 100.dp.toPx(), drop), 122.dp.toPx(), sink)
                        translationX = x - size.width / 2
                        translationY = y - size.height / 2
                        scaleX = scale
                        scaleY = scale
                        alpha = appear * (1f - sink)
                    }
                    .clip(RoundedCornerShape(12.dp)),
            ) {
                scale(size.width / 64f, pivot = Offset.Zero) { picture() }
            }
        }
        // Drawn after the photos, so they drop in behind the labels
        Row(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            SortLabels.forEach { label ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = onMint,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .background(mint, CircleShape)
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}