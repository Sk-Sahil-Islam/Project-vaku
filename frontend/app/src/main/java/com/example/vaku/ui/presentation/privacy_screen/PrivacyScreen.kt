package com.example.vaku.ui.presentation.privacy_screen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.data.MediaImage
import com.example.vaku.ui.presentation.common.CenteredMessage
import com.example.vaku.ui.presentation.common.LoadingBox
import com.example.vaku.ui.presentation.common.MediaPermissionGate
import com.example.vaku.ui.presentation.common.MediaThumbnail
import com.example.vaku.ui.presentation.common.NameDialog
import com.example.vaku.ui.theme.Mint
import com.example.vaku.ui.theme.NavyGradient
import com.example.vaku.ui.theme.Sky
import kotlinx.coroutines.launch

private fun plural(n: Int, word: String) = "%,d $word${if (n == 1) "" else "s"}".format(n)

@Composable
fun PrivacyScreen(viewModel: PrivacyViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val detail = state.detail
    val customCollections = remember(state.albums) { state.albums.filter { it.isCustom } }

    fun notify(message: String, undo: (() -> Unit)? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message,
                actionLabel = if (undo != null) "Undo" else null,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }

    BackHandler(enabled = detail != null || state.albumSelectionMode) {
        when {
            detail != null && detail.selectedIds.isNotEmpty() -> viewModel.clearPhotoSelection()
            detail != null -> viewModel.closeAlbum()
            else -> viewModel.clearAlbumSelection()
        }
    }

    MediaPermissionGate(onAccessChanged = viewModel::refresh) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            when {
                state.isLoading -> LoadingBox()

                detail != null -> AlbumDetail(
                    detail = detail,
                    collections = customCollections,
                    onBack = viewModel::closeAlbum,
                    onToggleAlbum = { include ->
                        val id = detail.album.id
                        viewModel.setAlbumsIncluded(setOf(id), include)
                        notify(if (include) "“${detail.album.name}” is visible again" else "Hid “${detail.album.name}”") {
                            viewModel.setAlbumsIncluded(setOf(id), !include)
                        }
                    },
                    onTogglePhoto = viewModel::togglePhotoSelected,
                    onSelectAll = viewModel::selectPhotos,
                    onClear = viewModel::clearPhotoSelection,
                    onHide = { ids ->
                        viewModel.setPhotosHidden(ids, true)
                        viewModel.clearPhotoSelection()
                        notify("Moved ${plural(ids.size, "photo")} to Hidden") { viewModel.setPhotosHidden(ids, false) }
                    },
                    onUnhide = { ids ->
                        viewModel.setPhotosHidden(ids, false)
                        viewModel.clearPhotoSelection()
                        notify("Moved ${plural(ids.size, "photo")} back") { viewModel.setPhotosHidden(ids, true) }
                    },
                    onAddToCollection = { target, ids ->
                        viewModel.addToCollection(target.id, ids)
                        viewModel.clearPhotoSelection()
                        notify("Added ${plural(ids.size, "photo")} to “${target.name}”") {
                            viewModel.removeFromCollection(target.id, ids)
                        }
                    },
                    onCreateCollectionWith = { name, ids ->
                        viewModel.createCollection(name, ids)
                        viewModel.clearPhotoSelection()
                        notify("Created “${name.trim()}”")
                    },
                    onRemoveFromCollection = { ids ->
                        val id = detail.album.id
                        viewModel.removeFromCollection(id, ids)
                        viewModel.clearPhotoSelection()
                        notify("Removed ${plural(ids.size, "photo")} from “${detail.album.name}”") {
                            viewModel.addToCollection(id, ids)
                        }
                    },
                    onRename = { viewModel.renameCollection(detail.album.id, it) },
                    onDelete = { viewModel.deleteCollection(detail.album.id) },
                )

                else -> AlbumsOverview(
                    state = state,
                    onOpenAlbum = viewModel::openAlbum,
                    onStartSelection = viewModel::startAlbumSelection,
                    onToggleSelected = viewModel::toggleAlbumSelected,
                    onSelectAll = viewModel::selectAllAlbums,
                    onClearSelection = viewModel::clearAlbumSelection,
                    onToggleAlbum = { album, include ->
                        viewModel.setAlbumsIncluded(setOf(album.id), include)
                        notify(if (include) "“${album.name}” is visible again" else "Hid “${album.name}”") {
                            viewModel.setAlbumsIncluded(setOf(album.id), !include)
                        }
                    },
                    onBulkHide = { ids ->
                        viewModel.setAlbumsIncluded(ids, false)
                        viewModel.clearAlbumSelection()
                        notify("Hid ${plural(ids.size, "album")}") { viewModel.setAlbumsIncluded(ids, true) }
                    },
                    onBulkShow = { ids ->
                        viewModel.setAlbumsIncluded(ids, true)
                        viewModel.clearAlbumSelection()
                        notify("Showing ${plural(ids.size, "album")} again") { viewModel.setAlbumsIncluded(ids, false) }
                    },
                    onCreateCollection = { name ->
                        viewModel.createCollection(name)
                        notify("Created “${name.trim()}”")
                    },
                )
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }
}

// ───────────────────────────── Overview ─────────────────────────────

@Composable
private fun AlbumsOverview(
    state: PrivacyUiState,
    onOpenAlbum: (Long) -> Unit,
    onStartSelection: (Long?) -> Unit,
    onToggleSelected: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onToggleAlbum: (AlbumUi, Boolean) -> Unit,
    onBulkHide: (Set<Long>) -> Unit,
    onBulkShow: (Set<Long>) -> Unit,
    onCreateCollection: (String) -> Unit,
) {
    val selecting = state.albumSelectionMode
    val selected = state.albums.filter { it.id in state.selectedAlbumIds }
    val toHide = selected.filter { it.included }.map { it.id }.toSet()
    val toShow = selected.filter { !it.included }.map { it.id }.toSet()

    val custom = state.albums.filter { it.isCustom }
    val deviceAlbums = state.albums.filter { !it.isCustom && !it.isHiddenAlbum }
    val hiddenAlbum = state.albums.firstOrNull { it.isHiddenAlbum }

    var showCreate by remember { mutableStateOf(false) }
    if (showCreate) {
        NameDialog(
            title = "New collection",
            confirmLabel = "Create",
            onDismiss = { showCreate = false },
            onConfirm = { onCreateCollection(it); showCreate = false },
        )
    }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = if (selected.isNotEmpty()) 110.dp else 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                if (selecting) {
                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onClearSelection) {
                            Icon(painterResource(R.drawable.rounded_close_24), "Cancel selection")
                        }
                        Text(
                            if (selected.isEmpty()) "Select albums" else "${selected.size} selected",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onSelectAll) { Text("Select all") }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 16.dp), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text("Collections", style = MaterialTheme.typography.headlineMedium)
                            Text(
                                "Your albums and your own collections. Albums you hide are never sent to the server or used in search.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { showCreate = true }) {
                            Icon(painterResource(R.drawable.rounded_add_24), "New collection")
                        }
                    }
                }
            }

            item(key = "summary", span = { GridItemSpan(maxLineSpan) }) { SummaryCard(state) }

            // ── My collections ──
            if (!selecting) {
                item(key = "collections_title", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Text("My collections", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Group photos your way. They stay in their original albums.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(custom, key = { it.id }) { album ->
                    AlbumCard(
                        album = album,
                        selecting = false,
                        selected = false,
                        onClick = { onOpenAlbum(album.id) },
                        onLongClick = {},
                        onToggleVisible = {},
                    )
                }
                item(key = "new_collection") { NewCollectionTile { showCreate = true } }
            }

            // ── Albums ──
            item(key = "albums_title", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Albums", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (selecting) "Tap albums to select them" else "Tap to manage photos · long-press to select",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!selecting && deviceAlbums.isNotEmpty()) {
                        TextButton(onClick = { onStartSelection(null) }) { Text("Select") }
                    }
                }
            }

            items(deviceAlbums, key = { it.id }) { album ->
                AlbumCard(
                    album = album,
                    selecting = selecting,
                    selected = album.id in state.selectedAlbumIds,
                    onClick = { if (selecting) onToggleSelected(album.id) else onOpenAlbum(album.id) },
                    onLongClick = { if (selecting) onToggleSelected(album.id) else onStartSelection(album.id) },
                    onToggleVisible = { onToggleAlbum(album, it) },
                )
            }

            // ── Utilities (Hidden), discreet row at the very bottom ──
            if (!selecting && hiddenAlbum != null) {
                item(key = "utilities", span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.padding(top = 12.dp)) {
                        Text(
                            "Utilities",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        HiddenRow(count = hiddenAlbum.count, onClick = { onOpenAlbum(hiddenAlbum.id) })
                    }
                }
            }
        }

        SelectionBar(
            visible = selected.isNotEmpty(),
            count = selected.size,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            if (toShow.isNotEmpty()) OutlinedButton(onClick = { onBulkShow(toShow) }) { Text("Show ${toShow.size}") }
            if (toHide.isNotEmpty()) Button(onClick = { onBulkHide(toHide) }) { Text("Hide ${toHide.size}") }
        }
    }
}

/** iPhone-style utility row: no cover, no card – just a quiet list row. */
@Composable
private fun HiddenRow(count: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().clip(shape).clickable(onClick = onClick),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.rounded_lock_24), null,
                Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(14.dp))
            Text("Hidden", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                "%,d".format(count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                painterResource(R.drawable.rounded_arrow_back_ios_24), null,
                Modifier.size(16.dp).graphicsLayer { rotationZ = 180f },
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NewCollectionTile(onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.clip(shape).clickable(onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, shape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(painterResource(R.drawable.rounded_add_24), null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                Text("New collection", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

// ───────────────────────────── Summary card ─────────────────────────────

@Composable
private fun SummaryCard(state: PrivacyUiState) {
    val progress by animateFloatAsState(
        targetValue = state.syncFraction,
        animationSpec = tween(1000, easing = FastOutSlowInEasing),
        label = "syncProgress",
    )

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(NavyGradient),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val topRight = Offset(size.width * 0.95f, 0f)
            drawCircle(
                brush = Brush.radialGradient(listOf(Sky.copy(alpha = 0.38f), Color.Transparent), center = topRight, radius = size.width * 0.6f),
                radius = size.width * 0.6f,
                center = topRight,
            )
            val bottomLeft = Offset(0f, size.height)
            drawCircle(
                brush = Brush.radialGradient(listOf(Mint.copy(alpha = 0.16f), Color.Transparent), center = bottomLeft, radius = size.width * 0.5f),
                radius = size.width * 0.5f,
                center = bottomLeft,
            )
        }

        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.rounded_shield_24), null, Modifier.size(20.dp), tint = Sky)
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    "You're in control",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                SyncChip(state)
            }

            Spacer(Modifier.height(22.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                SyncRing(progress, Modifier.size(116.dp))
                Spacer(Modifier.width(20.dp))
                Column {
                    Text("Synced with Vaku", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (state.shareablePhotos == 0) "No shareable photos yet"
                        else "%,d of %,d shareable photos".format(state.syncedPhotos, state.shareablePhotos),
                        color = Color.White.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Hidden photos are never counted or sent.",
                        color = Color.White.copy(alpha = 0.5f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("%,d".format(state.shareablePhotos), "Shareable", Modifier.weight(1f))
                StatTile("%,d".format(state.hiddenPhotos), "Hidden photos", Modifier.weight(1f))
                StatTile("%,d".format(state.hiddenAlbums), "Hidden albums", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SyncRing(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strokeWidth = 12.dp.toPx()
            val topLeft = Offset(strokeWidth / 2, strokeWidth / 2)
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)

            drawArc(
                color = Color.White.copy(alpha = 0.14f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(strokeWidth),
            )
            if (progress > 0f) {
                rotate(-90f) {
                    drawArc(
                        brush = Brush.sweepGradient(listOf(Sky, Mint, Sky)),
                        startAngle = 0f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(strokeWidth, cap = StrokeCap.Round),
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                "${(progress * 100).toInt()}",
                color = Color.White,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "%",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 1.dp, bottom = 7.dp),
            )
        }
    }
}

@Composable
private fun SyncChip(state: PrivacyUiState) {
    val nothing = state.shareablePhotos == 0
    val done = !nothing && state.pendingPhotos == 0
    val label = when {
        nothing -> "Nothing to sync"
        done -> "All synced"
        else -> "%,d waiting".format(state.pendingPhotos)
    }
    Surface(
        shape = CircleShape,
        color = (if (done) Mint else Color.White).copy(alpha = 0.16f),
        contentColor = if (done) Mint else Color.White,
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (done) {
                Icon(painterResource(R.drawable.rounded_check_24), null, Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.09f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(value, color = Color.White, style = MaterialTheme.typography.titleLarge)
        Text(label, color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

// ───────────────────────────── Album card ─────────────────────────────

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AlbumCard(
    album: AlbumUi,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleVisible: (Boolean) -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val cardScale by animateFloatAsState(if (selected) 0.94f else 1f, label = "cardScale")
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        Modifier
            .scale(cardScale)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                interactionSource = interactionSource,
                indication = null,
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (album.cover != null) {
                MediaThumbnail(album.cover, Modifier.fillMaxSize())
            } else if (album.isCustom) {
                Text("Empty", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (!album.included) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(painterResource(R.drawable.rounded_lock_24), null, Modifier.size(28.dp), tint = Color.White)
                        Text("Hidden", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else if (album.hiddenPhotoCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f),
                    contentColor = Color.White,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                ) {
                    Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.rounded_lock_24), null, Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("${album.hiddenPhotoCount}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (selecting && album.selectable) SelectionBadge(selected, Modifier.align(Alignment.TopStart).padding(10.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(album.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(
                    "%,d photos".format(album.count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!selecting && album.selectable) {
                Switch(
                    checked = album.included,
                    onCheckedChange = onToggleVisible,
                    modifier = Modifier.scale(0.8f),
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        checkedThumbColor = Color.White,
                    ),
                )
            }
        }
    }
}

// ───────────────────────────── Album / collection detail ─────────────────────────────

@Composable
private fun AlbumDetail(
    detail: AlbumDetailUi,
    collections: List<AlbumUi>,
    onBack: () -> Unit,
    onToggleAlbum: (Boolean) -> Unit,
    onTogglePhoto: (Long) -> Unit,
    onSelectAll: (List<Long>) -> Unit,
    onClear: () -> Unit,
    onHide: (Set<Long>) -> Unit,
    onUnhide: (Set<Long>) -> Unit,
    onAddToCollection: (AlbumUi, Set<Long>) -> Unit,
    onCreateCollectionWith: (String, Set<Long>) -> Unit,
    onRemoveFromCollection: (Set<Long>) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
) {
    val album = detail.album
    val inHiddenAlbum = album.isHiddenAlbum
    val isCustom = album.isCustom
    val selecting = detail.selectedIds.isNotEmpty()
    val canSelect = inHiddenAlbum || isCustom || album.included

    var showPicker by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Add to collection") },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    TextButton(onClick = { showPicker = false; showNew = true }) {
                        Icon(painterResource(R.drawable.rounded_add_24), null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("New collection")
                    }
                    collections.forEach { c ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { showPicker = false; onAddToCollection(c, detail.selectedIds) }
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(c.name, Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "%,d".format(c.count),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } },
        )
    }
    if (showNew) {
        NameDialog(
            title = "New collection",
            confirmLabel = "Create",
            onDismiss = { showNew = false },
            onConfirm = { onCreateCollectionWith(it, detail.selectedIds); showNew = false },
        )
    }
    if (showRename) {
        NameDialog(
            title = "Rename collection",
            confirmLabel = "Save",
            initial = album.name,
            onDismiss = { showRename = false },
            onConfirm = { onRename(it); showRename = false },
        )
    }
    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Delete “${album.name}”?") },
            text = { Text("Only the collection is removed. Your photos stay where they are.") },
            confirmButton = { TextButton(onClick = { showDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Cancel") } },
        )
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(painterResource(R.drawable.rounded_arrow_back_ios_24), "Back") }
                Column(Modifier.weight(1f)) {
                    Text(album.name, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    Text(
                        when {
                            selecting -> "${detail.selectedIds.size} selected"
                            inHiddenAlbum || isCustom -> plural(album.count, "photo")
                            album.hiddenPhotoCount > 0 -> "${plural(album.count, "photo")} · ${album.hiddenPhotoCount} in Hidden"
                            else -> plural(album.count, "photo")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (canSelect && detail.photos.isNotEmpty()) {
                    TextButton(onClick = { if (selecting) onClear() else onSelectAll(detail.photos.map { it.id }) }) {
                        Text(if (selecting) "Clear" else "Select all")
                    }
                }
                if (isCustom && !selecting) {
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(painterResource(R.drawable.rounded_more_vert_24), "More") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("Rename") }, onClick = { menuOpen = false; showRename = true })
                            DropdownMenuItem(text = { Text("Delete collection") }, onClick = { menuOpen = false; showDelete = true })
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        inHiddenAlbum -> {
                            Icon(painterResource(R.drawable.rounded_lock_24), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Private to this phone", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "These photos are never synced, searched or shown in your gallery.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        isCustom -> {
                            Column(Modifier.weight(1f)) {
                                Text("Your collection", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Photos stay in their original albums. Removing one here doesn't delete it.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        else -> {
                            Column(Modifier.weight(1f)) {
                                Text(if (album.included) "Album is visible" else "Album is hidden", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (album.included) "Turn off to hide every photo in it" else "Turn on to manage individual photos",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = album.included,
                                onCheckedChange = onToggleAlbum,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    checkedThumbColor = Color.White,
                                ),
                            )
                        }
                    }
                }
            }

            if (detail.photos.isEmpty()) {
                when {
                    inHiddenAlbum -> CenteredMessage("Nothing hidden yet", "Photos you hide move here, and stay private.")
                    isCustom -> CenteredMessage("Empty collection", "Open an album, select photos and choose Add to… to fill it.")
                    else -> CenteredMessage("No photos here", "Everything in this album is in Hidden.")
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f).fillMaxWidth().alpha(if (canSelect) 1f else 0.4f),
                    contentPadding = PaddingValues(top = 8.dp, bottom = if (selecting) 110.dp else 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (!selecting && canSelect) {
                        item(key = "hint", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                when {
                                    inHiddenAlbum -> "Tap photos to select them, then choose Unhide."
                                    isCustom -> "Tap photos to select them, then choose Remove."
                                    else -> "Tap photos to select them, then add them to a collection or hide them."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                    }
                    items(detail.photos, key = { it.id }, contentType = { "photo" }) { photo ->
                        PhotoCell(
                            photo = photo,
                            selected = photo.id in detail.selectedIds,
                            selecting = selecting,
                            enabled = canSelect,
                            onClick = { onTogglePhoto(photo.id) },
                        )
                    }
                }
            }
        }

        SelectionBar(
            visible = selecting,
            count = detail.selectedIds.size,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            when {
                inHiddenAlbum -> OutlinedButton(onClick = { onUnhide(detail.selectedIds) }) {
                    Text("Unhide ${detail.selectedIds.size}")
                }
                isCustom -> OutlinedButton(onClick = { onRemoveFromCollection(detail.selectedIds) }) {
                    Text("Remove ${detail.selectedIds.size}")
                }
                else -> {
                    TextButton(onClick = { showPicker = true }) { Text("Add to…") }
                    Button(onClick = { onHide(detail.selectedIds) }) { Text("Hide ${detail.selectedIds.size}") }
                }
            }
        }
    }
}

@Composable
private fun PhotoCell(
    photo: MediaImage,
    selected: Boolean,
    selecting: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scale by animateFloatAsState(if (selected) 0.84f else 1f, label = "photoScale")
    Box(Modifier.aspectRatio(1f).clickable(enabled = enabled, onClick = onClick)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(RoundedCornerShape(if (selected) 10.dp else 0.dp)),
        ) {
            MediaThumbnail(photo.uri, Modifier.fillMaxSize(), photo.name)
        }
        if (selecting) SelectionBadge(selected, Modifier.align(Alignment.TopStart).padding(6.dp))
    }
}

// ───────────────────────────── Shared bits ─────────────────────────────

@Composable
private fun SelectionBadge(selected: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.25f))
            .border(2.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(painterResource(R.drawable.rounded_check_24), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary)
    }
}

@Composable
private fun SelectionBar(
    visible: Boolean,
    count: Int,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("$count selected", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                actions()
            }
        }
    }
}