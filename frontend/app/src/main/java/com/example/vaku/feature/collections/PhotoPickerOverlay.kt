package com.example.vaku.feature.collections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick as semanticsOnClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vaku.R
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.ui.components.CenteredMessage
import com.example.vaku.ui.components.EmptyArt
import com.example.vaku.ui.components.MediaThumbnail
import com.example.vaku.ui.selection.SelectionBadge
import com.example.vaku.ui.components.ThumbTier
import com.example.vaku.ui.selection.gridDragSelect

/**
 * Bottom-sheet photo chooser used for "Change cover" (pick one) and "Add photos" (pick many).
 * [disabledIds] are shown with a tick and can't be picked again (photos already in the collection).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhotoPickerOverlay(
    title: String,
    subtitle: String,
    photos: List<MediaImage>,
    multiple: Boolean,
    confirmLabel: (selectedCount: Int) -> String,
    emptyTitle: String,
    emptyMessage: String,
    onConfirm: (Set<Long>) -> Unit,
    onDismiss: () -> Unit,
    disabledIds: Set<Long> = emptySet(),
    initialSelected: Set<Long> = emptySet(),
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    var selected by remember { mutableStateOf(initialSelected) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val gridState = rememberLazyGridState()
    val orderedIds = remember(photos) { photos.map { it.id } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.88f)) {
            // ── header ──
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onDismiss, shape = CircleShape) { Text("Cancel") }
            }
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.4f))

            // ── photos ──
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (photos.isEmpty()) {
                    CenteredMessage(emptyTitle, emptyMessage, art = EmptyArt.Collection)
                } else {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(3),
                        // Picking many: swipe across photos to select a run of them (or press and hold, then glide).
                        // Picking one needs no sweep, so the tiles keep their plain click.
                        modifier = Modifier.fillMaxSize().then(
                            if (multiple) Modifier.gridDragSelect(
                                gridState = gridState,
                                orderedIds = orderedIds,
                                isSelectable = { it !in disabledIds },
                                selection = { selected },
                                onSelectionChange = { selected = it },
                                onTap = { id ->
                                    if (id !in disabledIds) selected = if (id in selected) selected - id else selected + id
                                },
                                selecting = { true },   // the circles are always showing, so a sideways swipe selects right away
                            ) else Modifier
                        ),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(photos, key = { it.id }) { photo ->
                            val disabled = photo.id in disabledIds
                            val isSelected = photo.id in selected
                            Box(
                                Modifier
                                    .aspectRatio(1f)
                                    .then(if (isSelected) Modifier.border(3.dp, colors.primary) else Modifier)
                                    .then(
                                        if (multiple) {
                                            // Taps and sweeps are handled by the grid's gridDragSelect; this is for accessibility only
                                            if (disabled) Modifier else Modifier.semantics {
                                                semanticsOnClick {
                                                    selected = if (isSelected) selected - photo.id else selected + photo.id
                                                    true
                                                }
                                            }
                                        } else Modifier.clickable(enabled = !disabled) { selected = setOf(photo.id) }
                                    ),
                            ) {
                                MediaThumbnail(
                                    photo.uri,
                                    Modifier.fillMaxSize().alpha(if (disabled) 0.35f else 1f),
                                    photo.name,
                                    sizePx = ThumbTier.Medium,
                                )
                                when {
                                    disabled -> Box(
                                        Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp).clip(CircleShape).background(Color.White),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(painterResource(R.drawable.rounded_check_24), "Already added", Modifier.size(12.dp), tint = Color.Black)
                                    }
                                    multiple || isSelected -> SelectionBadge(isSelected, Modifier.align(Alignment.TopEnd).padding(6.dp))
                                }
                            }
                        }
                    }
                }
            }

            // ── bottom bar ──
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.4f))
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (secondaryLabel != null && onSecondary != null) {
                    TextButton(onClick = onSecondary, shape = CircleShape) { Text(secondaryLabel) }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { onConfirm(selected) },
                    enabled = selected.isNotEmpty(),
                    shape = CircleShape,
                    modifier = Modifier.height(48.dp),
                ) { Text(confirmLabel(selected.size)) }
            }
        }
    }
}