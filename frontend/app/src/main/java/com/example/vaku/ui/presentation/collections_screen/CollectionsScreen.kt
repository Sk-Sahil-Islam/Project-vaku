package com.example.vaku.ui.presentation.collections_screen

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.data.JobStatus
import com.example.vaku.data.MediaImage
import com.example.vaku.data.UploadJob
import com.example.vaku.data.UploadState
import com.example.vaku.ui.presentation.common.CenteredMessage
import com.example.vaku.ui.presentation.common.GlassIconButton
import com.example.vaku.ui.presentation.common.GlassPill
import com.example.vaku.ui.presentation.common.LoadingBox
import com.example.vaku.ui.presentation.common.MediaPermissionGate
import com.example.vaku.ui.presentation.common.MediaThumbnail
import com.example.vaku.ui.presentation.common.NameDialog
import com.example.vaku.ui.presentation.common.UploadingOverlay
import com.example.vaku.ui.presentation.common.hazeGlass
import com.example.vaku.ui.presentation.common.rememberMediaDeleter
import com.example.vaku.ui.theme.Mint
import com.example.vaku.ui.theme.Sky
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

private fun plural(n: Int, word: String) = "%,d $word${if (n == 1) "" else "s"}".format(n)

private val OnNavyButtonText = Color(0xFF0A1F5C)

// Accent colours borrowed from the Welcome screen palettes
private val Rose = Color(0xFFFF6B81)
private val Violet = Color(0xFFB18CFF)
private val Amber = Color(0xFFFFB27A)

// ───────────────────────────── Screen ─────────────────────────────

@Composable
fun CollectionsScreen(
    hazeState: HazeState, // shared with MainActivity so the bottom bar blurs the same content
    dark: Boolean, // the in-app switch, not the system theme
    contentPadding: PaddingValues,
    viewModel: CollectionsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val detail = state.detail
    val bottomInset = contentPadding.calculateBottomPadding()
    val customCollections = remember(state.albums) { state.albums.filter { it.isCustom } }
    var pendingPurge by remember { mutableStateOf<Set<Long>>(emptySet()) }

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

    // Permanent deletion (system confirmation on Android 11+)
    val deleteForever = rememberMediaDeleter { ok ->
        val ids = pendingPurge
        pendingPurge = emptySet()
        if (ok && ids.isNotEmpty()) {
            viewModel.onPurged(ids)
            viewModel.clearPhotoSelection()
            notify("Deleted ${plural(ids.size, "photo")} permanently")
        }
    }

    // Upload results and errors
    LaunchedEffect(Unit) { viewModel.uploadEvents.collect { notify(it) } }

    BackHandler(enabled = detail != null || state.albumSelectionMode) {
        when {
            detail != null && detail.selectedIds.isNotEmpty() -> viewModel.clearPhotoSelection()
            detail != null -> viewModel.closeAlbum()
            else -> viewModel.clearAlbumSelection()
        }
    }

    MediaPermissionGate(onAccessChanged = viewModel::refresh) {
        // No background / glow here: they live inside HazeBackdrop so the glass pieces can blur them
        Box(Modifier.fillMaxSize()) {
            when {
                state.isLoading -> LoadingBox()

                detail != null -> AlbumDetail(
                    hazeState = hazeState,
                    dark = dark,
                    bottomInset = bottomInset,
                    detail = detail,
                    collections = customCollections,
                    upload = state.upload,
                    locked = state.uploadLocked,
                    onBack = viewModel::closeAlbum,
                    onToggleAlbum = { include ->
                        val id = detail.album.id
                        viewModel.setAlbumsIncluded(setOf(id), include)
                        notify(if (include) "“${detail.album.name}” is included again" else "“${detail.album.name}” is not included") {
                            viewModel.setAlbumsIncluded(setOf(id), !include)
                        }
                    },
                    onTogglePhoto = viewModel::togglePhotoSelected,
                    onSelectAll = viewModel::selectPhotos,
                    onSelectNotUploaded = viewModel::selectNotUploaded,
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
                    onUpload = { ids ->
                        viewModel.uploadPhotos(ids)
                        viewModel.clearPhotoSelection()
                    },
                    onPauseJob = viewModel::pauseJob,
                    onResumeJob = viewModel::resumeJob,
                    onCancelJob = viewModel::cancelJob,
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
                    onRecover = { ids ->
                        viewModel.restore(ids)
                        viewModel.clearPhotoSelection()
                        notify("Recovered ${plural(ids.size, "photo")}") { viewModel.trash(ids) }
                    },
                    onDeleteForever = { ids ->
                        pendingPurge = ids
                        deleteForever(detail.photos.filter { it.id in ids }.map { it.uri })
                    },
                    onUnfavorite = { ids ->
                        viewModel.setFavorite(ids, false)
                        viewModel.clearPhotoSelection()
                        notify("Removed ${plural(ids.size, "photo")} from Favorites") { viewModel.setFavorite(ids, true) }
                    },
                )

                else -> AlbumsOverview(
                    hazeState = hazeState,
                    dark = dark,
                    bottomInset = bottomInset,
                    state = state,
                    onOpenAlbum = viewModel::openAlbum,
                    onStartSelection = viewModel::startAlbumSelection,
                    onToggleSelected = viewModel::toggleAlbumSelected,
                    onSelectAll = viewModel::selectAllAlbums,
                    onClearSelection = viewModel::clearAlbumSelection,
                    onToggleAlbum = { album, include ->
                        viewModel.setAlbumsIncluded(setOf(album.id), include)
                        notify(if (include) "“${album.name}” is included again" else "“${album.name}” is not included") {
                            viewModel.setAlbumsIncluded(setOf(album.id), !include)
                        }
                    },
                    onBulkExclude = { ids ->
                        viewModel.setAlbumsIncluded(ids, false)
                        viewModel.clearAlbumSelection()
                        notify("${plural(ids.size, "album")} not included") { viewModel.setAlbumsIncluded(ids, true) }
                    },
                    onBulkInclude = { ids ->
                        viewModel.setAlbumsIncluded(ids, true)
                        viewModel.clearAlbumSelection()
                        notify("${plural(ids.size, "album")} included again") { viewModel.setAlbumsIncluded(ids, false) }
                    },
                    onCreateCollection = { name ->
                        viewModel.createCollection(name)
                        notify("Created “${name.trim()}”")
                    },
                    onUploadPending = viewModel::uploadPending,
                    onUploadAlbums = viewModel::uploadAlbums,
                    onPauseJob = viewModel::pauseJob,
                    onResumeJob = viewModel::resumeJob,
                    onCancelJob = viewModel::cancelJob,
                )
            }

            SnackbarHost(
                snackbar,
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomInset)
                    .padding(16.dp),
            )
        }
    }
}

// ───────────────────────────── Building blocks ─────────────────────────────

/** Two very soft colour washes behind everything, so glass has something to refract. */
@Composable
private fun AmbientGlow(dark: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        val strength = if (dark) 0.16f else 0.13f
        val top = Offset(size.width * 0.95f, 0f)
        drawCircle(
            brush = Brush.radialGradient(listOf(Sky.copy(alpha = strength), Color.Transparent), center = top, radius = size.width * 0.9f),
            radius = size.width * 0.9f,
            center = top,
        )
        val bottom = Offset(0f, size.height * 0.85f)
        drawCircle(
            brush = Brush.radialGradient(listOf(Mint.copy(alpha = strength * 0.7f), Color.Transparent), center = bottom, radius = size.width * 0.8f),
            radius = size.width * 0.8f,
            center = bottom,
        )
    }
}

/**
 * Everything the glass pieces should blur must be drawn INSIDE hazeSource, including the background.
 * hazeSource must come before background, so the background is part of what gets recorded.
 * The header, the selection bar and the bottom bar must stay OUTSIDE (siblings), or Haze would try to blur itself.
 */
@Composable
private fun HazeBackdrop(
    hazeState: HazeState,
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .hazeSource(state = hazeState)
            .background(MaterialTheme.colorScheme.background),
    ) {
        AmbientGlow(dark)
        content()
    }
}

/** Fade + rise into place, same as the Welcome screen. */
@Composable
private fun Reveal(visible: Boolean, delayMillis: Int, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(600, delayMillis)) +
                slideInVertically(tween(600, delayMillis, FastOutSlowInEasing)) { it / 6 },
        exit = ExitTransition.None,
    ) { content() }
}

/** Lets a nested horizontal list run edge to edge inside a grid that has horizontal content padding. */
private fun Modifier.bleed(horizontal: Dp): Modifier = layout { measurable, constraints ->
    val extra = (horizontal * 2).roundToPx()
    val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-horizontal.roundToPx(), 0) }
}

/** Floating header container: blurs whatever is behind it (the whole backdrop, not just the grid items). */
@Composable
private fun HeaderContainer(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Box(
        modifier = modifier
            .fillMaxWidth()
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    blurRadius = 8.dp,
                    tint = HazeTint(colors.background.copy(alpha = 0.55f)),
                    noiseFactor = -1f,
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 14.dp),
            content = content,
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

// ───────────────────────────── Overview ─────────────────────────────

@Composable
private fun AlbumsOverview(
    hazeState: HazeState,
    dark: Boolean,
    bottomInset: Dp,
    state: CollectionsUiState,
    onOpenAlbum: (Long) -> Unit,
    onStartSelection: (Long?) -> Unit,
    onToggleSelected: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onToggleAlbum: (AlbumUi, Boolean) -> Unit,
    onBulkExclude: (Set<Long>) -> Unit,
    onBulkInclude: (Set<Long>) -> Unit,
    onCreateCollection: (String) -> Unit,
    onUploadPending: () -> Unit,
    onUploadAlbums: (Set<Long>) -> Unit,
    onPauseJob: (Long) -> Unit,
    onResumeJob: (Long) -> Unit,
    onCancelJob: (Long) -> Unit,
) {
    val selecting = state.albumSelectionMode
    val locked = state.uploadLocked
    val selected = state.albums.filter { it.id in state.selectedAlbumIds }
    val toExclude = selected.filter { it.included }.map { it.id }.toSet()
    val toInclude = selected.filter { !it.included }.map { it.id }.toSet()
    // pendingCount already leaves out photos that are queued / uploading
    val toUpload = selected.filter { it.included && it.pendingCount > 0 }
    val uploadCount = toUpload.sumOf { it.pendingCount }

    val custom = state.albums.filter { it.isCustom }
    val deviceAlbums = state.albums.filter { it.selectable }
    val utilities = state.albums.filter { it.utility != null }
    val regularUtilities = utilities.filter { it.utility?.isPrivate != true }
    val quietUtilities = utilities.filter { it.utility?.isPrivate == true }

    var showCreate by remember { mutableStateOf(false) }
    if (showCreate) {
        NameDialog(
            title = "New collection",
            confirmLabel = "Create",
            onDismiss = { showCreate = false },
            onConfirm = { onCreateCollection(it); showCreate = false },
        )
    }

    // The header floats over the grid, so its measured height becomes the grid's top padding
    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }

    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    Box(Modifier.fillMaxSize()) {
        HazeBackdrop(hazeState, dark) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = headerHeight + 4.dp,
                    bottom = bottomInset + if (selected.isNotEmpty()) 130.dp else 24.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "summary", span = { GridItemSpan(maxLineSpan) }) {
                    Reveal(shown, 0) {
                        SummaryCard(
                            modifier = Modifier.padding(top = 4.dp),
                            state = state,
                            onUploadPending = onUploadPending,
                        )
                    }
                }

                // ── Upload queue: one row per job, one after another ──
                if (state.upload.jobs.isNotEmpty()) {
                    item(key = "upload_queue", span = { GridItemSpan(maxLineSpan) }) {
                        UploadQueueCard(
                            jobs = state.upload.jobs,
                            onPause = onPauseJob,
                            onResume = onResumeJob,
                            onCancel = onCancelJob,
                        )
                    }
                }

                // ── My collections ──
                if (!selecting) {
                    item(key = "collections", span = { GridItemSpan(maxLineSpan) }) {
                        Reveal(shown, 120) {
                            Column(Modifier.padding(top = 10.dp)) {
                                SectionHeader("My collections", "Group photos your way. They stay in their original albums.")
                                Spacer(Modifier.height(6.dp))
                                LazyRow(
                                    modifier = Modifier.bleed(16.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    items(custom, key = { it.id }) { album ->
                                        CollectionStackCard(album) { onOpenAlbum(album.id) }
                                    }
                                    item(key = "new_collection") { NewCollectionTile { showCreate = true } }
                                }
                            }
                        }
                    }
                }

                // ── Albums ──
                item(key = "albums_title", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.padding(top = 10.dp)) {
                        SectionHeader(
                            "Albums",
                            if (selecting) "Tap albums to select them" else "Tap to manage photos · long-press to select",
                        )
                    }
                }

                items(deviceAlbums, key = { it.id }) { album ->
                    AlbumTile(
                        album = album,
                        selecting = selecting,
                        selected = album.id in state.selectedAlbumIds,
                        onClick = { if (selecting) onToggleSelected(album.id) else onOpenAlbum(album.id) },
                        onLongClick = { if (selecting) onToggleSelected(album.id) else onStartSelection(album.id) },
                        onToggleVisible = { onToggleAlbum(album, it) },
                    )
                }

                // ── Smart lists ──
                if (!selecting && regularUtilities.isNotEmpty()) {
                    item(key = "smart_title", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.padding(top = 10.dp)) { SectionHeader("Smart lists", "Built for you by Vaku.") }
                    }
                    items(regularUtilities, key = { it.id }) { album -> SmartTile(album) { onOpenAlbum(album.id) } }
                }

                // Hidden + Recently Deleted: quiet, at the very bottom
                if (!selecting && quietUtilities.isNotEmpty()) {
                    item(key = "quiet", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.padding(top = 10.dp)) { QuietCard(quietUtilities, onOpenAlbum) }
                    }
                }
            }
        }

        // Siblings of HazeBackdrop, NOT children
        OverviewHeader(
            hazeState = hazeState,
            dark = dark,
            selecting = selecting,
            selectedCount = selected.size,
            subtitle = "${plural(state.totalPhotos, "photo")} · ${plural(deviceAlbums.size, "album")}",
            canSelect = deviceAlbums.isNotEmpty(),
            onNew = { showCreate = true },
            onStartSelection = { onStartSelection(null) },
            onSelectAll = onSelectAll,
            onClearSelection = onClearSelection,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { headerPx = it.height },
        )

        SelectionBar(
            hazeState = hazeState,
            visible = selected.isNotEmpty(),
            count = selected.size,
            dark = dark,
            bottomInset = bottomInset,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            if (toInclude.isNotEmpty()) BarButton("Include ${toInclude.size}") { onBulkInclude(toInclude) }
            if (uploadCount > 0) BarButton(
                text = if (locked) "Checking…" else "Upload $uploadCount",
                enabled = !locked,
            ) {
                onUploadAlbums(toUpload.map { it.id }.toSet())
                onClearSelection()
            }
            if (toExclude.isNotEmpty()) BarButton("Don't include ${toExclude.size}", filled = true) { onBulkExclude(toExclude) }
        }
    }
}

@Composable
private fun OverviewHeader(
    hazeState: HazeState,
    dark: Boolean,
    selecting: Boolean,
    selectedCount: Int,
    subtitle: String,
    canSelect: Boolean,
    onNew: () -> Unit,
    onStartSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HeaderContainer(hazeState = hazeState, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selecting) {
                GlassIconButton(R.drawable.rounded_close_24, "Cancel selection", dark, onClearSelection)
                Spacer(Modifier.width(12.dp))
                Text(
                    if (selectedCount == 0) "Select albums" else "$selectedCount selected",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                GlassPill(dark, onClick = onSelectAll) { Text("Select all", style = MaterialTheme.typography.labelLarge) }
            } else {
                Column(Modifier.weight(1f)) {
                    Text("Collections", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    )
                }
                if (canSelect) {
                    GlassPill(dark, onClick = onStartSelection) { Text("Select", style = MaterialTheme.typography.labelLarge) }
                    Spacer(Modifier.width(8.dp))
                }
                GlassIconButton(R.drawable.rounded_add_24, "New collection", dark, onNew)
            }
        }
    }
}

// ───────────────────────────── Hero summary ─────────────────────────────
@Composable
private fun SummaryCard(
    modifier: Modifier = Modifier,
    state: CollectionsUiState,
    onUploadPending: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val uploading = state.upload.running
    val locked = state.uploadLocked
    val target = if (uploading) state.upload.fraction else state.syncFraction
    val progress by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(800, easing = FastOutSlowInEasing),
        label = "syncProgress",
    )

    Column(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(
                1.dp,
                colors.onBackground.copy(0.1f),
                RoundedCornerShape(16.dp)
            )
            .background(colors.surfaceVariant)
            .padding(top = 16.dp, start = 16.dp, end = 8.dp, bottom = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        uploading -> "Uploading ${state.upload.done + state.upload.failed} of ${state.upload.total}"
                        state.shareablePhotos == 0 -> "No shareable photos yet"
                        state.pendingPhotos == 0 -> "All photos synced"
                        else -> "%,d of %,d synced".format(state.syncedPhotos, state.shareablePhotos)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!uploading) {
                    Text(
                        "%,d waiting · %,d not included".format(state.pendingPhotos, state.notIncludedPhotos),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }

            // Queue controls live in the Upload queue card. This pill queues everything still waiting.
            // Photos that are queued / uploading are not counted. Greyed out while checking.
            if (state.uploadablePhotos > 0) {
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(colors.primary.copy(alpha = 0.12f))
                        .clickable(enabled = !locked, onClick = onUploadPending)
                        .graphicsLayer { alpha = if (locked) 0.4f else 1f }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painterResource(R.drawable.rounded_cloud_upload_24), null,
                        Modifier.size(16.dp), tint = colors.primary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (locked) "Checking…" else "Upload %,d".format(state.uploadablePhotos),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
            color = colors.primary,
            trackColor = colors.onSurface.copy(alpha = 0.10f),
            gapSize = 0.dp,
            drawStopIndicator = {},
        )

        // Hashing + server check: uploading is locked while this shows
        if (state.indexing.running) {
            Spacer(Modifier.height(14.dp))
            if (state.indexing.hashing) {
                Text(
                    "Checking your photos · %,d of %,d".format(state.indexing.done, state.indexing.total),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { state.indexing.done / state.indexing.total.toFloat() },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                    color = colors.tertiary,
                    trackColor = colors.onSurface.copy(alpha = 0.10f),
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            } else {
                Text(
                    "Checking what is already on your Vaku account…",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                    color = colors.tertiary,
                    trackColor = colors.onSurface.copy(alpha = 0.10f),
                )
            }
        }
    }
}

/**
 * The upload queue: one row per job, in the order they run. The first job is active.
 * Pause finishes the current batch, then waits (and blocks the jobs behind it). Cancel works on any job.
 */
@Composable
private fun UploadQueueCard(
    jobs: List<UploadJob>,
    onPause: (Long) -> Unit,
    onResume: (Long) -> Unit,
    onCancel: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, colors.onBackground.copy(0.1f), RoundedCornerShape(16.dp))
            .background(colors.surfaceVariant)
            .padding(top = 12.dp, start = 16.dp, end = 8.dp, bottom = 8.dp),
    ) {
        Text("Upload queue", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        jobs.forEachIndexed { index, job ->
            key(job.id) {
                val progress by animateFloatAsState(job.fraction, tween(400), label = "jobProgress")
                val processed = job.done + job.failed
                if (index > 0) {
                    HorizontalDivider(Modifier.padding(top = 4.dp, end = 8.dp), color = colors.onSurface.copy(alpha = 0.08f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${job.title} · ${plural(job.total, "photo")}",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            buildString {
                                append(
                                    when (job.status) {
                                        JobStatus.Running -> "Uploading $processed of ${job.total}"
                                        JobStatus.Paused -> "Paused · $processed of ${job.total}"
                                        JobStatus.Queued -> "Waiting in the queue"
                                        JobStatus.Waiting -> "Waiting to continue · $processed of ${job.total}"
                                    },
                                )
                                if (job.failed > 0) append(" · ${job.failed} failed")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    when (job.status) {
                        JobStatus.Running, JobStatus.Waiting -> TextButton(onClick = { onPause(job.id) }) { Text("Pause") }
                        JobStatus.Paused -> TextButton(onClick = { onResume(job.id) }) { Text("Resume") }
                        JobStatus.Queued -> Unit
                    }
                    TextButton(onClick = { onCancel(job.id) }) { Text("Cancel") }
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp).height(4.dp).clip(CircleShape),
                    color = if (job.status == JobStatus.Paused) colors.onSurfaceVariant else colors.primary,
                    trackColor = colors.onSurface.copy(alpha = 0.10f),
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

// ───────────────────────────── Collections (stacked cards) ─────────────────────────────

/** A collection shown as a little stack of photos: two faint cards peek out above the cover. */
@Composable
private fun CollectionStackCard(album: AlbumUi, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .width(148.dp)
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().aspectRatio(1f)) {
            StackLayer(scale = 0.86f, lift = 20.dp, alpha = 0.10f, shape = shape)
            StackLayer(scale = 0.93f, lift = 10.dp, alpha = 0.18f, shape = shape)
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (album.cover != null) {
                    MediaThumbnail(album.cover, Modifier.fillMaxSize())
                } else {
                    Text("Empty", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(album.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(
            plural(album.count, "photo"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StackLayer(scale: Float, lift: Dp, alpha: Float, shape: RoundedCornerShape) {
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = -lift.toPx()
            }
            .clip(shape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)),
    )
}

@Composable
private fun NewCollectionTile(onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.width(148.dp).clip(shape).clickable(onClick = onClick)) {
        Box(
            Modifier
                .padding(top = 14.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), shape),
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

// ───────────────────────────── Album tile ─────────────────────────────

/** Photo-first tile: name and count sit on the cover, a glass pill shows and toggles whether it's included. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumTile(
    album: AlbumUi,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleVisible: (Boolean) -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    val scale by animateFloatAsState(if (selected) 0.94f else 1f, label = "tileScale")

    Box(
        Modifier
            .scale(scale)
            .aspectRatio(1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        album.cover?.let { MediaThumbnail(it, Modifier.fillMaxSize()) }

        if (!album.included) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.5f)))

        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.68f))),
        )

        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Text(album.name, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1)
            Text("%,d".format(album.count), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
        }

        if (album.included && album.pendingCount > 0) {
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .clip(CircleShape)
                    .background(Mint)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.rounded_cloud_upload_24), null, Modifier.size(12.dp), tint = OnNavyButtonText)
                Spacer(Modifier.width(4.dp))
                Text("%,d".format(album.pendingCount), style = MaterialTheme.typography.labelSmall, color = OnNavyButtonText)
            }
        }

        if (selecting) {
            SelectionBadge(selected, Modifier.align(Alignment.TopStart).padding(10.dp))
        } else {
            IncludeToggle(
                included = album.included,
                onToggle = { onToggleVisible(!album.included) },
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
            )
        }
    }
}

@Composable
private fun IncludeToggle(included: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onToggle,
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
        modifier = modifier,
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (included) Mint else Color.White.copy(alpha = 0.45f)))
            Spacer(Modifier.width(6.dp))
            Text(if (included) "Included" else "Off", style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }
}

// ───────────────────────────── Smart lists ─────────────────────────────

private fun Utility.accent(): Color = when (this) {
    Utility.CapturedByMe -> Sky
    Utility.Screenshots -> Violet
    Utility.Imports -> Mint
    Utility.Favorites -> Rose
    Utility.RecentlyViewed -> Amber
    Utility.RecentlyShared -> Sky
    Utility.NotUploaded -> Amber
    Utility.Hidden, Utility.RecentlyDeleted -> Color.Gray
}

@Composable
private fun SmartTile(album: AlbumUi, onClick: () -> Unit) {
    val u = album.utility ?: return
    val shape = RoundedCornerShape(22.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surface.copy(0.55f),
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(u.accent().copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(u.icon()), null, Modifier.size(20.dp), tint = u.accent())
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(u.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(
                    "%,d".format(album.count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun QuietCard(items: List<AlbumUi>, onOpen: (Long) -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface.copy(0.55f),
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().clip(shape),
    ) {
        Column {
            items.forEachIndexed { i, album ->
                val u = album.utility ?: return@forEachIndexed
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(album.id) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(u.icon()), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(14.dp))
                    Text(u.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Icon(
                        painterResource(R.drawable.rounded_arrow_back_ios_24), null,
                        Modifier.size(16.dp).graphicsLayer { rotationZ = 180f },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (i < items.lastIndex) {
                    HorizontalDivider(
                        Modifier.padding(start = 52.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }
}

@DrawableRes
private fun Utility.icon(): Int = when (this) {
    Utility.CapturedByMe -> R.drawable.rounded_photo_camera_24
    Utility.Screenshots -> R.drawable.rounded_screenshot_24
    Utility.Imports -> R.drawable.rounded_download_24
    Utility.Favorites -> R.drawable.rounded_favorite_24
    Utility.RecentlyViewed -> R.drawable.rounded_history_24
    Utility.RecentlyShared -> R.drawable.rounded_share_24
    Utility.NotUploaded -> R.drawable.rounded_cloud_upload_24
    Utility.Hidden -> R.drawable.rounded_lock_24
    Utility.RecentlyDeleted -> R.drawable.rounded_delete_24
}

private fun Utility.blurb(): String = when (this) {
    Utility.CapturedByMe -> "Photos taken with this phone's camera."
    Utility.Screenshots -> "Screenshots and screen captures."
    Utility.Imports -> "Photos saved from other apps, like Downloads and chat apps."
    Utility.Favorites -> "Photos you marked with a heart in the viewer."
    Utility.RecentlyViewed -> "The last photos you opened, newest first."
    Utility.RecentlyShared -> "Photos you recently sent through the share sheet."
    Utility.NotUploaded -> "Photos that may be uploaded but aren't yet."
    Utility.Hidden, Utility.RecentlyDeleted -> ""
}

private fun daysLeft(trashedAt: Long): Int {
    val day = 86_400_000L
    return ((TRASH_RETENTION_DAYS * day - (System.currentTimeMillis() - trashedAt)) / day).toInt().coerceAtLeast(0)
}

// ───────────────────────────── Album / collection / smart list detail ─────────────────────────────

@Composable
private fun AlbumDetail(
    hazeState: HazeState,
    dark: Boolean,
    bottomInset: Dp,
    detail: AlbumDetailUi,
    collections: List<AlbumUi>,
    upload: UploadState,
    locked: Boolean,
    onBack: () -> Unit,
    onToggleAlbum: (Boolean) -> Unit,
    onTogglePhoto: (Long) -> Unit,
    onSelectAll: (List<Long>) -> Unit,
    onSelectNotUploaded: () -> Unit,
    onClear: () -> Unit,
    onHide: (Set<Long>) -> Unit,
    onUnhide: (Set<Long>) -> Unit,
    onUpload: (Set<Long>) -> Unit,
    onPauseJob: (Long) -> Unit,
    onResumeJob: (Long) -> Unit,
    onCancelJob: (Long) -> Unit,
    onAddToCollection: (AlbumUi, Set<Long>) -> Unit,
    onCreateCollectionWith: (String, Set<Long>) -> Unit,
    onRemoveFromCollection: (Set<Long>) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onRecover: (Set<Long>) -> Unit,
    onDeleteForever: (Set<Long>) -> Unit,
    onUnfavorite: (Set<Long>) -> Unit,
) {
    val album = detail.album
    val inHiddenAlbum = album.isHiddenAlbum
    val isCustom = album.isCustom
    val selecting = detail.selectedIds.isNotEmpty()
    val canSelect = inHiddenAlbum || isCustom || album.included
    // pendingIds already leaves out photos that are queued / uploading
    val pendingSelected = detail.selectedIds.count { it in detail.pendingIds }
    val utility = album.utility
    val inTrash = album.isTrash
    val inFavorites = utility == Utility.Favorites

    var showPicker by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }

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
        // Photos run edge to edge and scroll under the floating header, like the Home gallery
        HazeBackdrop(hazeState, dark) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = headerHeight, bottom = bottomInset + if (selecting) 130.dp else 24.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item(key = "info", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        InfoCard(
                            album = album,
                            utility = utility,
                            inHiddenAlbum = inHiddenAlbum,
                            inTrash = inTrash,
                            isCustom = isCustom,
                            onToggleAlbum = onToggleAlbum,
                        )
                    }
                }

                // The same queue as on the overview: every job, one after another
                if (upload.jobs.isNotEmpty()) {
                    item(key = "upload", span = { GridItemSpan(maxLineSpan) }) {
                        UploadQueueCard(
                            jobs = upload.jobs,
                            onPause = onPauseJob,
                            onResume = onResumeJob,
                            onCancel = onCancelJob,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }

                // Quick actions: pick everything in this list that can still be uploaded
                if (!selecting && detail.pendingIds.isNotEmpty()) {
                    item(key = "quick", span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AssistChip(
                                onClick = { onUpload(detail.pendingIds) },
                                enabled = !locked,
                                label = { Text(if (locked) "Checking photos…" else "Upload ${detail.pendingIds.size}") },
                            )
                            AssistChip(onClick = onSelectNotUploaded, label = { Text("Select not uploaded") })
                        }
                    }
                }

                if (detail.photos.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().height(320.dp)) {
                            when {
                                inHiddenAlbum -> CenteredMessage("Nothing hidden yet", "Photos you hide move here, and stay private.")
                                inTrash -> CenteredMessage("Nothing here", "Photos you delete stay here for $TRASH_RETENTION_DAYS days.")
                                utility != null -> CenteredMessage("Nothing here yet", "No photos in ${utility.title} yet.")
                                isCustom -> CenteredMessage("Empty collection", "Open an album, select photos and choose Add to… to fill it.")
                                else -> CenteredMessage("No photos here", "Everything in this album is in Hidden.")
                            }
                        }
                    }
                } else {
                    if (!selecting && canSelect) {
                        item(key = "hint", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                when {
                                    inHiddenAlbum -> "Tap photos to select them, then choose Unhide."
                                    inTrash -> "Select photos to recover them or delete them for good."
                                    utility != null -> "Tap photos to select them."
                                    isCustom -> "Tap photos to select them, then upload or remove them."
                                    else -> "Tap photos to select them, then upload, add them to a collection or hide them."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                    }
                    items(detail.photos, key = { it.id }, contentType = { "photo" }) { photo ->
                        PhotoCell(
                            photo = photo,
                            selected = photo.id in detail.selectedIds,
                            selecting = selecting,
                            uploaded = photo.id in detail.uploadedIds,
                            uploading = photo.id in detail.uploadingIds,
                            enabled = canSelect,
                            daysLeft = detail.trashedAt[photo.id]?.let(::daysLeft),
                            onClick = { onTogglePhoto(photo.id) },
                        )
                    }
                }
            }
        }

        // Siblings of HazeBackdrop, NOT children
        HeaderContainer(
            hazeState = hazeState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { headerPx = it.height },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(R.drawable.rounded_arrow_back_ios_24, "Back", dark, onBack)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        album.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Text(
                        if (selecting) "${detail.selectedIds.size} selected" else plural(album.count, "photo"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    )
                }
                if (canSelect && detail.photos.isNotEmpty()) {
                    GlassPill(dark, onClick = { if (selecting) onClear() else onSelectAll(detail.photos.map { it.id }) }) {
                        Text(if (selecting) "Clear" else "Select all", style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (isCustom && !selecting) {
                    Spacer(Modifier.width(8.dp))
                    Box {
                        GlassIconButton(R.drawable.rounded_more_vert_24, "More", dark, { menuOpen = true })
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("Rename") }, onClick = { menuOpen = false; showRename = true })
                            DropdownMenuItem(text = { Text("Delete collection") }, onClick = { menuOpen = false; showDelete = true })
                        }
                    }
                }
            }
        }

        SelectionBar(
            hazeState = hazeState,
            visible = selecting,
            count = detail.selectedIds.size,
            dark = dark,
            bottomInset = bottomInset,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val uploadText = if (locked) "Checking…" else "Upload $pendingSelected"
            when {
                inHiddenAlbum -> BarButton("Unhide ${detail.selectedIds.size}") { onUnhide(detail.selectedIds) }

                inTrash -> {
                    BarButton("Recover ${detail.selectedIds.size}") { onRecover(detail.selectedIds) }
                    BarButton("Delete ${detail.selectedIds.size}", filled = true) { onDeleteForever(detail.selectedIds) }
                }

                isCustom -> {
                    BarButton("Remove ${detail.selectedIds.size}") { onRemoveFromCollection(detail.selectedIds) }
                    if (pendingSelected > 0) BarButton(uploadText, filled = true, enabled = !locked) { onUpload(detail.selectedIds) }
                }

                inFavorites -> {
                    BarButton("Add to…") { showPicker = true }
                    BarButton("Unfavorite") { onUnfavorite(detail.selectedIds) }
                    BarButton("Hide ${detail.selectedIds.size}", filled = true) { onHide(detail.selectedIds) }
                }

                else -> {
                    BarButton("Add to…") { showPicker = true }
                    if (pendingSelected > 0) BarButton(uploadText, enabled = !locked) { onUpload(detail.selectedIds) }
                    BarButton("Hide ${detail.selectedIds.size}", filled = true) { onHide(detail.selectedIds) }
                }
            }
        }
    }
}

@Composable
private fun InfoCard(
    album: AlbumUi,
    utility: Utility?,
    inHiddenAlbum: Boolean,
    inTrash: Boolean,
    isCustom: Boolean,
    onToggleAlbum: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val iconRes: Int?
    val title: String
    val body: String
    var switchable = false

    when {
        inHiddenAlbum -> {
            iconRes = R.drawable.rounded_lock_24
            title = "Private to this phone"
            body = "These photos are never synced, searched or shown in your gallery."
        }
        inTrash -> {
            iconRes = R.drawable.rounded_delete_24
            title = "Kept for $TRASH_RETENTION_DAYS days"
            body = "Recover photos or delete them for good. Deleted photos are never uploaded."
        }
        utility != null -> {
            iconRes = utility.icon()
            title = "Smart list"
            body = utility.blurb()
        }
        isCustom -> {
            iconRes = null
            title = "Your collection"
            body = "Photos stay in their original albums. Removing one here doesn't delete it."
        }
        else -> {
            iconRes = null
            title = if (album.included) "Album is included" else "Album is not included"
            body = if (album.included) "Turn off to keep this album out of Vaku" else "Turn on to upload and manage its photos"
            switchable = true
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (iconRes != null) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(colors.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(iconRes), null, Modifier.size(20.dp), tint = colors.primary) }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(body, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (switchable) {
                Switch(
                    checked = album.included,
                    onCheckedChange = onToggleAlbum,
                    colors = SwitchDefaults.colors(checkedTrackColor = colors.primary, checkedThumbColor = Color.White),
                )
            }
        }
    }
}

@Composable
private fun PhotoCell(
    photo: MediaImage,
    selected: Boolean,
    selecting: Boolean,
    uploaded: Boolean,
    uploading: Boolean,
    enabled: Boolean,
    daysLeft: Int? = null,
    onClick: () -> Unit,
) {
    val scale by animateFloatAsState(if (selected) 0.84f else 1f, label = "photoScale")
    Box(
        Modifier
            .aspectRatio(1f)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(RoundedCornerShape(if (selected) 10.dp else 0.dp)),
        ) {
            MediaThumbnail(photo.uri, Modifier.fillMaxSize(), photo.name)
        }
        // Queued or uploading: dimmed tile + small spinner
        if (uploading) UploadingOverlay()
        if (daysLeft != null) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.6f),
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
            ) {
                Text(
                    "${daysLeft}d",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        if (uploaded) {
            Box(
                Modifier.align(Alignment.BottomEnd).padding(6.dp).size(18.dp).clip(CircleShape).background(Mint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.rounded_check_24), "Uploaded", Modifier.size(12.dp), tint = OnNavyButtonText)
            }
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

/** Frosted-glass action bar (real Haze blur) that floats above the bottom navigation pill. */
@Composable
private fun SelectionBar(
    hazeState: HazeState,
    visible: Boolean,
    count: Int,
    dark: Boolean,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(bottom = bottomInset)
                .padding(16.dp)
                .hazeGlass(hazeState, RoundedCornerShape(28.dp), dark)
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Text("$count selected", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = actions,
            )
        }
    }
}

/** Equal-width action button for the selection bar. */
@Composable
private fun RowScope.BarButton(
    text: String,
    filled: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val padding = PaddingValues(horizontal = 8.dp)
    if (filled) {
        Button(onClick = onClick, enabled = enabled, modifier = Modifier.weight(1f), contentPadding = padding) { Text(text, maxLines = 1) }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.weight(1f), contentPadding = padding) { Text(text, maxLines = 1) }
    }
}