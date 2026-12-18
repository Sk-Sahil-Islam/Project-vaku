package com.example.vaku.feature.upload

import com.example.vaku.feature.vakusearch.PendingVakuQuery
import com.example.vaku.ui.components.VakuSnackbarHost
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.vaku.feature.splash.SplashProgressColors
import com.example.vaku.ui.theme.onSuccess
import com.example.vaku.ui.theme.success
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
import com.example.vaku.feature.collections.AlbumUi
import com.example.vaku.feature.collections.CollectionsViewModel
import com.example.vaku.feature.collections.HazeBackdrop
import com.example.vaku.feature.collections.HeaderContainer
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
    onSearchClick: () -> Unit = {},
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
    // The album list has its own screen, so the main one stays uncluttered
    var albumsOpen by rememberSaveable { mutableStateOf(false) }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    // Signed out, tapping the search field points at "Get started" instead of opening search
    var guestGlow by remember { mutableStateOf(false) }
    val context = LocalContext.current

    // Back: clear the chosen photos, leave the album, leave album selection, then leave the album list
    BackHandler(enabled = detail != null || state.albumSelectionMode || albumsOpen) {
        when {
            detail != null && detail.selectedIds.isNotEmpty() -> viewModel.clearPhotoSelection()
            detail != null -> viewModel.closeAlbum()
            state.albumSelectionMode -> viewModel.clearAlbumSelection()
            else -> albumsOpen = false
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

    // Starts from an estimate (status bar + header row) so the loading skeleton is in the right place on the first frame
    val headerEstimate = WindowInsets.statusBars.getTop(LocalDensity.current) + with(LocalDensity.current) { 64.dp.roundToPx() }
    var headerPx by remember { mutableIntStateOf(headerEstimate) }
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
    } else if (albumsOpen && isSignedIn) Box(Modifier.fillMaxSize()) {
        HazeBackdrop(hazeState, dark) {
            LazyVerticalGrid(
                state = scrollMemory.grid("upload_albums"),
                columns = GridCells.Fixed(1),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = headerHeight + 8.dp,
                    bottom = bottomInset + 24.dp + if (selected.isNotEmpty()) 130.dp else 0.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "hint") {
                    Text(
                        if (selecting) "Tap albums to select them" else "Press and hold to select whole albums",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(deviceAlbums, key = { it.id }) { album ->
                    AlbumRow(
                        album = album,
                        selecting = selecting,
                        selected = album.id in state.selectedAlbumIds,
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
                        onInclude = { include ->
                            viewModel.setAlbumsIncluded(setOf(album.id), include)
                            notify(
                                if (include) "“${album.name}” is included again" else "“${album.name}” is not included",
                            ) { viewModel.setAlbumsIncluded(setOf(album.id), !include) }
                        },
                    )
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
                    GlassIconButton(R.drawable.rounded_arrow_back_ios_24, "Back", dark, { albumsOpen = false })
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Albums",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (deviceAlbums.isNotEmpty()) {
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
                R.drawable.rounded_vaku_search_add_24, "Include",
                onClick = {
                    viewModel.setAlbumsIncluded(toInclude, true)
                    viewModel.clearAlbumSelection()
                    notify("${plural(toInclude.size, "album")} included again") { viewModel.setAlbumsIncluded(toInclude, false) }
                },
            )
            if (uploadCount > 0) BarAction(
                R.drawable.rounded_vaku_search_24,
                if (locked) "Checking…" else "Add",
                enabled = !locked,
                onClick = {
                    viewModel.uploadAlbums(toUpload.map { it.id }.toSet())
                    viewModel.clearAlbumSelection()
                },
            )
            if (toExclude.isNotEmpty()) BarAction(
                R.drawable.rounded_vaku_search_off_24, "Leave out",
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
    } else Box(Modifier.fillMaxSize()) {
        // Not HazeBackdrop: that one adds the gradient glow. The header still blurs this box.
        Box(Modifier.fillMaxSize().hazeSource(state = hazeState).background(MaterialTheme.colorScheme.background)) {
            ContourBackground()
            AnimatedContent(
                targetState = state.isLoading,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    // Skeleton -> real content: the content fades in ON TOP of the shimmering skeleton, which stays
                    // opaque underneath until the fade is done (same as the Collections screen).
                    if (!targetState) {
                        (fadeIn(tween(600, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(1, delayMillis = 620)))
                            .apply { targetContentZIndex = 1f }
                    } else {
                        fadeIn(tween(200)) togetherWith fadeOut(tween(200))
                    }
                },
                label = "uploadLoad",
            ) { loading ->
                if (loading) {
                    UploadSkeleton(dark, isSignedIn, headerHeight, bottomInset)
                } else {
                    LazyVerticalGrid(
                        state = scrollMemory.grid("upload"),
                        columns = GridCells.Fixed(1),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = headerHeight + 8.dp,
                            bottom = bottomInset + 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        item(key = "search") {
                            Reveal(shown, 0) {
                                VakuSearchStart(isDark = dark, showExamples = isSignedIn) { query ->
                                    if (isSignedIn) {
                                        PendingVakuQuery.value = query
                                        onSearchClick()
                                    } else guestGlow = true
                                }
                            }
                        }

                        item(key = "summary") {
                            Reveal(shown, 60) {
                                if (isSignedIn) CoverageCard(
                                    state = state,
                                    isDark = dark,
                                    showAdd = !selecting && state.uploadablePhotos > 0,
                                    locked = locked,
                                    onAdd = viewModel::uploadPending,
                                )
                                else GuestHowItWorks(
                                    onLogin = onLogin,
                                    onSignUp = onSignUp,
                                    glow = guestGlow,
                                    onGlowDone = { guestGlow = false },
                                    bottomInset = bottomInset,
                                )
                            }
                        }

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

                        if (isSignedIn && deviceAlbums.isNotEmpty()) {
                            item(key = "choose_albums") {
                                Reveal(shown, 120) {
                                    ChooseAlbumsRow(deviceAlbums) { albumsOpen = true }
                                }
                            }
                        }
                    }
                }
            }
        }

        HeaderContainer(
            hazeState = hazeState,
            modifier = Modifier.align(Alignment.TopCenter).onSizeChanged { headerPx = it.height },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Vaku search",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (isSignedIn) {
                    GlassIconButton(R.drawable.rounded_info_i_24, "About Vaku search", dark, { aboutOpen = true })
                }
            }
        }

        VakuSnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset).padding(16.dp),
        )

        if (aboutOpen) AboutVakuSearchSheet(onDismiss = { aboutOpen = false })
    }
}

/** How search works and what happens to your photos, opened from the info button in the header. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AboutVakuSearchSheet(onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("How it works", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            HowStep(1, "Choose your albums", "Include only the ones you want searchable.")
            HowStep(2, "Add your photos", "Tap Add and wait while they get ready.")
            HowStep(3, "Describe a photo", "Use your own words, like “sunset at the beach”.")
            HorizontalDivider()
            AboutLine("Your photos are never saved", "Vaku search works online.")
            AboutLine("This isn’t a backup", "Keep your own copy.")
            Button(
                onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text("Got it") }
        }
    }
}

@Composable
private fun AboutLine(title: String, detail: String) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The colour of ring number [index]: it walks through the splash screen's progress bar colours
 * (mint, sky, violet, pink) and back to mint, half a step per ring, so every ring differs from its neighbours.
 */
private fun ringColor(index: Int): Color {
    val palette = SplashProgressColors
    val pos = (index * 0.5f) % palette.size
    val from = pos.toInt()
    return lerp(palette[from], palette[(from + 1) % palette.size], pos - from)
}

/** Wide curved lines rising from the lower left corner, like a map, each ring in its own colour. They fade out toward the top. */
@Composable
private fun ContourBackground() {
    // The bright colours are a bit faint on a pale screen, so the lines are stronger there
    val alpha = if (MaterialTheme.colorScheme.background.luminance() > 0.5f) 0.55f else 0.35f
    // Only its alpha matters: it masks the lines
    val mask = MaterialTheme.colorScheme.scrim
    // Offscreen, so the fade below only erases the lines and not the screen behind them
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val spacing = 40.dp.toPx()
        val line = Stroke(1.2.dp.toPx())
        var radius = spacing
        var ring = 0
        while (radius < size.width * 2.5f) {
            val radiusY = radius * 1.08f
            drawOval(
                ringColor(ring).copy(alpha = alpha),
                topLeft = Offset(-radius, size.height - radiusY),
                size = Size(radius * 2, radiusY * 2),
                style = line,
            )
            radius += spacing
            ring++
        }
        drawRect(
            Brush.verticalGradient(0.45f to mask.copy(alpha = 0f), 1f to mask),
            blendMode = BlendMode.DstIn,
        )
    }
}

/** One quiet row that opens the album list, with a few covers stacked at the end. */
@Composable
private fun ChooseAlbumsRow(albums: List<AlbumUi>, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Choose albums", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
            albums.take(3).forEach { album ->
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                ) {
                    album.cover?.let { MediaThumbnail(it, Modifier.fillMaxSize().padding(2.dp).clip(CircleShape)) }
                }
            }
        }
    }
}

/** Says plainly what uploading is for, and what it is not. */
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
                                "This album is left out, so its photos can't be added.",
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
                            !album.included -> "Left out of Vaku Search"
                            pending.isEmpty() -> "Everything here is ready to search"
                            else -> "${plural(pending.size, "photo")} not added yet"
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
                R.drawable.rounded_vaku_search_24,
                if (locked) "Checking…" else "Add",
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
        if (dim > 0f) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = dim)))
        if (uploading) UploadingOverlay()
        if (uploaded) {
            Box(
                Modifier.align(Alignment.BottomEnd).padding(6.dp).size(18.dp).clip(CircleShape).background(MaterialTheme.colorScheme.success),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.rounded_check_24), "Ready to search", Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSuccess)
            }
        }
        if (selectable) SelectionBadge(selected, Modifier.align(Alignment.TopStart).padding(6.dp))
    }
}