package com.example.vaku.feature.upload

import com.example.vaku.ui.components.VakuSnackbarHost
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import com.example.vaku.feature.upload.JobStatus
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.feature.upload.UploadJob
import com.example.vaku.feature.upload.UploadState
import com.example.vaku.ui.components.CenteredMessage
import com.example.vaku.ui.components.GlassIconButton
import com.example.vaku.ui.components.GlassPill
import com.example.vaku.ui.components.LoadingBox
import com.example.vaku.core.permissions.MediaPermissionGate
import com.example.vaku.ui.components.MediaThumbnail
import com.example.vaku.ui.components.NameDialog
import com.example.vaku.feature.upload.UploadingOverlay
import com.example.vaku.ui.selection.rememberMediaDeleter
import com.example.vaku.ui.theme.Mint
import com.example.vaku.ui.theme.Sky
import android.content.Intent
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.vaku.core.permissions.DeviceLock
import com.example.vaku.core.permissions.findFragmentActivity
import com.example.vaku.ui.selection.BarAction
import com.example.vaku.ui.components.ConfirmDialog
import com.example.vaku.ui.selection.SelectionActionBar
import com.example.vaku.ui.selection.gridDragSelect
import androidx.compose.ui.semantics.onClick as semanticsOnClick
import androidx.compose.ui.semantics.semantics
import com.example.vaku.ui.selection.sharePhotos
import com.example.vaku.ui.selection.SelectionBadge
import com.example.vaku.ui.selection.SelectionCountPill
import com.example.vaku.domain.model.CustomCollection
import com.example.vaku.ui.components.AddToCollectionDialog
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import com.example.vaku.feature.collections.AlbumDetailUi
import com.example.vaku.feature.collections.AlbumTile
import com.example.vaku.feature.collections.CollectionsViewModel
import com.example.vaku.feature.collections.GuestSearchCard
import com.example.vaku.feature.collections.HazeBackdrop
import com.example.vaku.feature.collections.HeaderContainer
import com.example.vaku.feature.collections.OnNavyButtonText
import com.example.vaku.feature.collections.Reveal
import com.example.vaku.feature.collections.SectionHeader
import com.example.vaku.feature.collections.SummaryCard
import com.example.vaku.feature.collections.UploadQueueCard
import com.example.vaku.feature.collections.plural

/**
 * Everything about getting photos to the Vaku account lives here, so Home and Collections can stay plain
 * gallery screens: backup progress, the upload queue, which albums may be uploaded, and bulk upload.
 */
@Composable
fun UploadScreen(
    hazeState: HazeState,
    dark: Boolean,
    isSignedIn: Boolean,
    contentPadding: PaddingValues,
    onLogin: () -> Unit,
    onSignUp: () -> Unit,
    viewModel: CollectionsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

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

    LaunchedEffect(Unit) { viewModel.uploadEvents.collect { notify(it) } }

    val detail = state.detail
    val context = LocalContext.current

    // Back: clear the chosen photos first, then leave the album, then leave album-selection mode
    BackHandler(enabled = detail != null || state.albumSelectionMode) {
        when {
            detail != null && detail.selectedIds.isNotEmpty() -> viewModel.clearPhotoSelection()
            detail != null -> viewModel.closeAlbum()
            else -> viewModel.clearAlbumSelection()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            // Keep the selection across a rotation; drop it when the tab is really left
            if (context.findFragmentActivity()?.isChangingConfigurations != true) {
                viewModel.clearAlbumSelection()
                viewModel.clearPhotoSelection()
            }
        }
    }

    val bottomInset = contentPadding.calculateBottomPadding()
    val selecting = isSignedIn && state.albumSelectionMode
    val locked = state.uploadLocked
    val deviceAlbums = state.albums.filter { it.selectable }
    val selected = deviceAlbums.filter { it.id in state.selectedAlbumIds }
    val toExclude = selected.filter { it.included }.map { it.id }.toSet()
    val toInclude = selected.filter { !it.included }.map { it.id }.toSet()
    val toUpload = selected.filter { it.included && it.pendingCount > 0 }
    val uploadCount = toUpload.sumOf { it.pendingCount }

    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }
    // The intro plays once; coming back to this tab shows everything already in place
    val scrollMemory = viewModel.scrollMemory
    var shown by remember { mutableStateOf(scrollMemory.introPlayed) }
    LaunchedEffect(Unit) { shown = true; scrollMemory.introPlayed = true }

    if (detail != null) {
        Box(Modifier.fillMaxSize()) {
            AlbumPicker(
                hazeState = hazeState,
                dark = dark,
                detail = detail,
                bottomInset = bottomInset,
                locked = locked,
                onBack = viewModel::closeAlbum,
                onTogglePhoto = viewModel::togglePhotoSelected,
                onSelectAll = viewModel::selectPhotos,
                onClear = viewModel::clearPhotoSelection,
                onInclude = {
                    viewModel.setAlbumsIncluded(setOf(detail.album.id), true)
                    notify("“${detail.album.name}” is included again")
                },
                onUpload = { ids ->
                    viewModel.uploadPhotos(ids)
                    viewModel.clearPhotoSelection()
                },
            )
            VakuSnackbarHost(
                snackbar,
                Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset).padding(16.dp),
            )
        }
    } else Box(Modifier.fillMaxSize()) {
        HazeBackdrop(hazeState, dark) {
            LazyVerticalGrid(
                state = scrollMemory.grid("upload"),
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = headerHeight + 4.dp,
                    bottom = bottomInset + 24.dp + if (selected.isNotEmpty()) 130.dp else 0.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "summary", span = { GridItemSpan(maxLineSpan) }) {
                    Reveal(shown, 0) {
                        if (isSignedIn) {
                            SummaryCard(
                                modifier = Modifier.padding(top = 4.dp),
                                state = state,
                                onUploadPending = viewModel::uploadPending,
                            )
                        } else {
                            GuestSearchCard(onLogin = onLogin, onSignUp = onSignUp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }

                item(key = "about", span = { GridItemSpan(maxLineSpan) }) { Reveal(shown, 60) { UploadInfoCard() } }

                if (state.upload.jobs.isNotEmpty()) {
                    item(key = "upload_queue", span = { GridItemSpan(maxLineSpan) }) {
                        UploadQueueCard(
                            jobs = state.upload.jobs,
                            onPause = viewModel::pauseJob,
                            onResume = viewModel::resumeJob,
                            onCancel = viewModel::cancelJob,
                        )
                    }
                }

                if (isSignedIn) {
                    item(key = "albums_title", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.padding(top = 10.dp)) {
                            SectionHeader(
                                "Albums to include",
                                if (selecting) "Tap albums to select them"
                                else "Tap an album to pick photos · press and hold to select the whole album",
                            )
                        }
                    }
                    items(deviceAlbums, key = { it.id }) { album ->
                        AlbumTile(
                            album = album,
                            selecting = selecting,
                            selected = album.id in state.selectedAlbumIds,
                            showSyncUi = true,
                            // tap: pick single photos inside the album (or toggle it while selecting albums)
                            onClick = {
                                if (selecting) viewModel.toggleAlbumSelected(album.id)
                                else viewModel.openAlbum(album.id)
                            },
                            // press and hold: select the whole album
                            onLongClick = {
                                if (selecting) viewModel.toggleAlbumSelected(album.id)
                                else viewModel.startAlbumSelection(album.id)
                            },
                            onToggleVisible = { include ->
                                viewModel.setAlbumsIncluded(setOf(album.id), include)
                                notify(
                                    if (include) "“${album.name}” is included again" else "“${album.name}” is not included",
                                ) { viewModel.setAlbumsIncluded(setOf(album.id), !include) }
                            },
                        )
                    }
                }
            }
        }

        HeaderContainer(
            hazeState = hazeState,
            modifier = Modifier.align(Alignment.TopCenter).onSizeChanged { headerPx = it.height },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selecting) {
                    GlassIconButton(R.drawable.rounded_close_24, "Cancel selection", dark, viewModel::clearAlbumSelection)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (selected.isEmpty()) "Select albums" else "${selected.size} selected",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    GlassPill(dark, onClick = viewModel::selectAllAlbums) {
                        Text("Select all", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Column(Modifier.weight(1f)) {
                        Text("Upload", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Make your photos searchable",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                        )
                    }
                    if (isSignedIn && deviceAlbums.isNotEmpty()) {
                        GlassPill(dark, onClick = { viewModel.startAlbumSelection(null) }) {
                            Text("Select", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        SelectionActionBar(
            hazeState = hazeState,
            visible = selected.isNotEmpty(),
            isDark = dark,
            bottomInset = bottomInset,
            fillWidth = false,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            if (toInclude.isNotEmpty()) BarAction(
                R.drawable.rounded_cloud_add_24, "Include",
                onClick = {
                    viewModel.setAlbumsIncluded(toInclude, true)
                    viewModel.clearAlbumSelection()
                    notify("${plural(toInclude.size, "album")} included again") { viewModel.setAlbumsIncluded(toInclude, false) }
                },
            )
            if (uploadCount > 0) BarAction(
                R.drawable.rounded_cloud_upload_24,
                if (locked) "Checking…" else "Upload",
                enabled = !locked,
                onClick = {
                    viewModel.uploadAlbums(toUpload.map { it.id }.toSet())
                    viewModel.clearAlbumSelection()
                },
            )
            if (toExclude.isNotEmpty()) BarAction(
                R.drawable.rounded_cloud_off_24, "Leave out",
                onClick = {
                    viewModel.setAlbumsIncluded(toExclude, false)
                    viewModel.clearAlbumSelection()
                    notify("${plural(toExclude.size, "album")} not included") { viewModel.setAlbumsIncluded(toExclude, true) }
                },
            )
        }

        VakuSnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset).padding(16.dp),
        )
    }
}

/** Says plainly what uploading is for, and what it is not. */
@Composable
private fun UploadInfoCard() {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, colors.onBackground.copy(0.1f), RoundedCornerShape(16.dp))
            .background(colors.surfaceVariant)
            .padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(colors.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.rounded_search_24), null, Modifier.size(20.dp), tint = colors.primary)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Upload for smarter search", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(
                "Vaku isn't a backup service. Uploading only sends the image data that powers advanced search, " +
                        "so you can find a photo just by describing it. Vaku doesn't read this data. " +
                        "To keep your photos safe, use a dedicated backup service.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

// ───────────────────────────── Pick photos from one album ─────────────────────────────

/**
 * Opens when an album is tapped on the Upload screen. Every photo of the album is shown; photos that can
 * still be uploaded carry a selection circle and can be tapped. Photos that are already uploaded, queued /
 * uploading, or in an album that is left out are shown but can't be chosen.
 */
@Composable
private fun AlbumPicker(
    hazeState: HazeState,
    dark: Boolean,
    detail: AlbumDetailUi,
    bottomInset: Dp,
    locked: Boolean,
    onBack: () -> Unit,
    onTogglePhoto: (Long) -> Unit,
    onSelectAll: (Collection<Long>) -> Unit,
    onClear: () -> Unit,
    onInclude: () -> Unit,
    onUpload: (Set<Long>) -> Unit,
) {
    val album = detail.album
    val pending = detail.pendingIds
    // Only photos that can still be uploaded count (one may have started uploading from elsewhere meanwhile)
    val chosen = remember(detail.selectedIds, pending) { detail.selectedIds.filterTo(HashSet()) { it in pending } }
    val selecting = chosen.isNotEmpty()
    val allSelected = remember(chosen, pending) { pending.isNotEmpty() && chosen.size == pending.size }

    val gridState = rememberLazyGridState()
    val orderedIds = remember(detail.photos) { detail.photos.map { it.id } }
    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }
    val gap = 2.dp

    Box(Modifier.fillMaxSize()) {
        HazeBackdrop(hazeState, dark) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(3),
                // Press and hold a photo, then glide over others to select them. Photos that can't be uploaded
                // (already uploaded / uploading / album left out) are skipped.
                modifier = Modifier.fillMaxSize().gridDragSelect(
                    gridState = gridState,
                    orderedIds = orderedIds,
                    isSelectable = { it in pending },
                    selection = { chosen },
                    onSelectionChange = onSelectAll,
                    onTap = { id -> if (id in pending) onTogglePhoto(id) },
                    selecting = { selecting },
                    topInset = headerHeight,
                ),
                contentPadding = PaddingValues(
                    top = headerHeight + 4.dp,
                    bottom = bottomInset + 24.dp + if (selecting) 130.dp else 0.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                if (!album.included) {
                    item(key = "left_out", span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            Modifier
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "This album is left out, so its photos can't be uploaded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onInclude) { Text("Include") }
                        }
                    }
                }

                items(detail.photos, key = { it.id }) { photo ->
                    UploadPickCell(
                        photo = photo,
                        selected = photo.id in chosen,
                        selectable = photo.id in pending,
                        uploaded = photo.id in detail.uploadedIds,
                        uploading = photo.id in detail.uploadingIds,
                        onToggle = { onTogglePhoto(photo.id) },
                    )
                }
            }
        }

        HeaderContainer(
            hazeState = hazeState,
            modifier = Modifier.align(Alignment.TopCenter).onSizeChanged { headerPx = it.height },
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
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        when {
                            !album.included -> "Left out of upload"
                            pending.isEmpty() -> "Everything here is uploaded"
                            else -> "${plural(pending.size, "photo")} waiting to upload"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    )
                }
                if (pending.isNotEmpty()) {
                    GlassPill(dark, onClick = { if (allSelected) onClear() else onSelectAll(pending) }) {
                        Text(if (allSelected) "Clear" else "Select all", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = selecting,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = headerHeight + 8.dp),
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
        ) {
            SelectionCountPill(hazeState = hazeState, count = chosen.size, isDark = dark, onClose = onClear)
        }

        SelectionActionBar(
            hazeState = hazeState,
            visible = selecting,
            isDark = dark,
            bottomInset = bottomInset,
            fillWidth = false,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            BarAction(
                R.drawable.rounded_cloud_upload_24,
                if (locked) "Checking…" else "Upload",
                enabled = !locked,
                onClick = { onUpload(chosen) },
            )
        }
    }
}

@Composable
private fun UploadPickCell(
    photo: MediaImage,
    selected: Boolean,
    /** Can still be uploaded: shows the selection circle and reacts to taps. */
    selectable: Boolean,
    uploaded: Boolean,
    uploading: Boolean,
    onToggle: () -> Unit,
) {
    val dim by animateFloatAsState(if (selected) 0.4f else 0f, label = "selectDim")
    // Taps and press-and-hold are handled by the grid's gridDragSelect; onToggle is only for accessibility.
    Box(
        Modifier
            .aspectRatio(1f)
            .then(if (selectable) Modifier.semantics { semanticsOnClick { onToggle(); true } } else Modifier),
    ) {
        Box(Modifier.fillMaxSize()) {
            val unavailable = !selectable && !uploaded && !uploading   // e.g. the album is left out
            MediaThumbnail(photo.uri, Modifier.fillMaxSize().alpha(if (unavailable) 0.4f else 1f), photo.name)
        }
        // Selected: the photo just dims (no shrinking); the circle in the corner shows the selection
        if (dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
        if (uploading) UploadingOverlay()
        if (uploaded) {
            Box(
                Modifier.align(Alignment.BottomEnd).padding(6.dp).size(18.dp).clip(CircleShape).background(Mint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.rounded_check_24), "Uploaded", Modifier.size(12.dp), tint = OnNavyButtonText)
            }
        }
        if (selectable) SelectionBadge(selected, Modifier.align(Alignment.TopStart).padding(6.dp))
    }
}