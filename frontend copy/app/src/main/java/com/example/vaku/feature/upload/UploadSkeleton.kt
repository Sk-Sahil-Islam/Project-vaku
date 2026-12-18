package com.example.vaku.feature.upload

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.vaku.ui.theme.Mint

/**
 * Shown from the first frame while the photos are being read, so the Vaku search tab is never blank. Same idea as the
 * loading skeleton on the Collections screen: mint blocks with one soft highlight sweeping across all of them, laid out
 * with the same paddings, spacing and heights as the real content so that when the data arrives the real content fades
 * in right on top and nothing moves. The header (title + info button) is not part of it: it is always the real one.
 */
@Composable
internal fun UploadSkeleton(
    dark: Boolean,
    isSignedIn: Boolean,
    headerHeight: Dp,
    bottomInset: Dp,
) {
    val sweep by rememberInfiniteTransition(label = "uploadSkeleton").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "uploadSkeletonSweep",
    )
    // Opaque mint blocks (mint mixed into the screen background) so the highlight can sit on top of them
    val background = MaterialTheme.colorScheme.background
    val block = lerp(background, Mint, if (dark) 0.20f else 0.22f)
    val tile = lerp(background, Mint, if (dark) 0.11f else 0.12f)   // cards sit a little lighter than what's inside them
    val glint = if (dark) Mint.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.65f)
    val type = MaterialTheme.typography

    // The big search pill (VakuSearchStart): 56dp tall, icon and "Describe a photo…" inside
    @Composable
    fun SearchPill() = Row(
        Modifier.fillMaxWidth().height(56.dp).clip(CircleShape).background(tile).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(block))
        Spacer(Modifier.width(12.dp))
        SkeletonBar(type.bodyLarge, 150.dp, 12.dp, block)
    }

    // The example chips under the pill
    @Composable
    fun ExampleChips() = Row(
        Modifier.horizontalScroll(rememberScrollState(), enabled = false),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(104.dp, 120.dp, 136.dp, 118.dp).forEach { w ->
            Box(Modifier.width(w).height(34.dp).clip(CircleShape).background(tile))
        }
    }

    // CoverageCard, compact: title, the progress bar, then "Show more" on the left and Add on the right
    @Composable
    fun CoveragePlaceholder() = Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(tile).padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        SkeletonBar(type.titleMedium, 170.dp, 14.dp, block)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(block))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(72.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(block))
            Spacer(Modifier.weight(1f))
            Box(Modifier.width(96.dp).height(36.dp).clip(CircleShape).background(block))
        }
        Spacer(Modifier.height(14.dp))
    }

    // GuestHowItWorks: a heading, three step cards and a button
    @Composable
    fun GuestPlaceholder() = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SkeletonBar(type.titleLarge, 220.dp, 18.dp, block)
        repeat(3) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(tile).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(block))
                Spacer(Modifier.width(12.dp))
                Column {
                    SkeletonBar(type.titleSmall, 140.dp, 12.dp, block)
                    SkeletonBar(type.bodySmall, 200.dp, 10.dp, block)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(block))
    }

    // ChooseAlbumsRow: "Choose albums" on the left, a few round covers stacked on the right
    @Composable
    fun ChooseAlbumsPlaceholder() = Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkeletonBar(type.titleMedium, 130.dp, 14.dp, block)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
            repeat(3) { Box(Modifier.size(40.dp).clip(CircleShape).background(block)) }
        }
    }

    Box(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        Box(
            Modifier
                .fillMaxSize()
                .clipToBounds()
                // Draw everything into its own layer first, so the highlight (SrcAtop) only lands on the blocks
                // and not on the screen background behind them.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithSweep(sweep, glint),
        ) {
            // Same padding and spacing as the real grid's contentPadding / arrangement
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState(), enabled = false)
                    .padding(
                        PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = headerHeight + 8.dp,
                            bottom = bottomInset + 24.dp,
                        ),
                    ),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SearchPill()
                    if (isSignedIn) ExampleChips()
                }
                if (isSignedIn) CoveragePlaceholder() else GuestPlaceholder()
                if (isSignedIn) ChooseAlbumsPlaceholder()
            }
        }
    }
}

/** Draws the moving highlight over whatever the blocks have drawn so far (only where a block is, see SrcAtop). */
private fun Modifier.drawWithSweep(sweep: Float, glint: Color): Modifier = drawWithContent {
    drawContent()
    val band = size.width * 0.7f
    val startX = -band + (size.width + band) * sweep
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(Color.Transparent, glint, Color.Transparent),
            start = Offset(startX, 0f),
            end = Offset(startX + band, band * 0.35f),
        ),
        blendMode = BlendMode.SrcAtop,
    )
}

/**
 * A placeholder bar exactly as tall as one line of real text in [style]: an invisible one-line Text gives the line box
 * and the bar is drawn centred in it, so it lines up with the real text whatever the font size setting is.
 */
@Composable
private fun SkeletonBar(style: TextStyle, width: Dp, bar: Dp, color: Color) {
    Text(
        text = "\u00A0",
        style = style,
        color = Color.Transparent,
        maxLines = 1,
        modifier = Modifier.width(width).drawBehind {
            val h = minOf(bar.toPx(), size.height)
            drawRoundRect(
                color = color,
                topLeft = Offset(0f, (size.height - h) / 2f),
                size = Size(size.width, h),
                cornerRadius = CornerRadius(minOf(6.dp.toPx(), h / 2f)),
            )
        },
    )
}