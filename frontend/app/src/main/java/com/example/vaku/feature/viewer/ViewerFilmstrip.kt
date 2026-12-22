package com.example.vaku.feature.viewer

import com.example.vaku.ui.theme.VakuShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.ui.components.MediaThumbnail
import com.example.vaku.ui.components.Motion
import com.example.vaku.ui.components.ThumbTier
import com.example.vaku.ui.components.pressScale

/**
 * A row of small previews of every photo in the viewer, like the picture strip under a product photo: the one on screen is
 * bright, a little larger and outlined, the rest are dimmed. It scrolls to keep the current one in the middle as you swipe
 * the photo, and tapping a preview jumps straight to that photo.
 *
 * [bleed] lets the strip run out to the screen edges when it sits inside a padded column.
 */
@Composable
internal fun ViewerFilmstrip(
    photos: List<MediaImage>,
    current: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    bleed: Dp = 0.dp,
) {
    val thumb = 54.dp
    val listState = rememberLazyListState()
    BoxWithConstraints(
        modifier.layout { measurable, constraints ->
            val extra = (bleed * 2).roundToPx()
            val wide = constraints.maxWidth + extra
            val placeable = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
            layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
        },
    ) {
        // Side padding lets the first and last previews also reach the middle
        val side = ((maxWidth - thumb) / 2).coerceAtLeast(0.dp)
        LaunchedEffect(current) { listState.animateScrollToItem(current.coerceIn(0, photos.lastIndex)) }
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth().height(thumb + 12.dp),
            contentPadding = PaddingValues(horizontal = side),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(photos, key = { _, photo -> photo.id }) { index, photo ->
                FilmstripThumb(photo, selected = index == current, size = thumb) { onSelect(index) }
            }
        }
    }
}

@Composable
private fun FilmstripThumb(photo: MediaImage, selected: Boolean, size: Dp, onClick: () -> Unit) {
    val shape = VakuShape.Small
    val scale by animateFloatAsState(if (selected) 1.06f else 0.9f, Motion.snappy(), label = "filmScale")
    val bright by animateFloatAsState(if (selected) 1f else 0.6f, tween(Motion.Medium), label = "filmBright")
    val outline by animateColorAsState(
        if (selected) Color.White else Color.White.copy(alpha = 0.2f),
        tween(Motion.Medium),
        label = "filmOutline",
    )
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = bright
            }
            .pressScale(interaction, 0.92f)
            .clip(shape)
            .border(2.dp, outline, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        MediaThumbnail(photo.uri, Modifier.fillMaxSize(), photo.name, sizePx = ThumbTier.Small)
    }
}