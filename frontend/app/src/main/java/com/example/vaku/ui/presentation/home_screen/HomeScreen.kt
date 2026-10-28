package com.example.vaku.ui.presentation.home_screen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.data.Album
import com.example.vaku.data.IndexProgress
import com.example.vaku.data.JobStatus
import com.example.vaku.data.MediaImage
import com.example.vaku.data.UploadJob
import com.example.vaku.ui.presentation.common.AddToCollectionDialog
import com.example.vaku.ui.presentation.common.CenteredMessage
import com.example.vaku.ui.presentation.common.ConfirmDialog
import com.example.vaku.ui.presentation.common.LoadingBox
import com.example.vaku.ui.presentation.common.MediaPermissionGate
import com.example.vaku.ui.presentation.common.MediaThumbnail
import com.example.vaku.ui.presentation.common.NameDialog
import com.example.vaku.ui.presentation.common.PhotoViewer
import com.example.vaku.ui.presentation.common.UploadingOverlay
import com.example.vaku.ui.presentation.common.glass
import com.example.vaku.ui.presentation.common.hazeGlass
import com.example.vaku.ui.presentation.common.sharePhotos
import com.example.vaku.ui.presentation.collections_screen.TRASH_RETENTION_DAYS
import com.example.vaku.ui.theme.AccentGradient
import com.example.vaku.ui.theme.Mint
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private fun plural(n: Int, word: String) = "%,d $word${if (n == 1) "" else "s"}".format(n)

private fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t

private const val LOCKED_MESSAGE = "Still checking your photos. Try again in a moment."

/**
 * Expanded header below the status bar: 6dp top padding + 98dp content + 14dp bottom padding (see MorphingHeader).
 * If you change those numbers in the header, change this too.
 */
private val ExpandedHeaderContentHeight = 6.dp + 98.dp + 14.dp

/** Actions from the selection bar that need a confirmation first. */
private enum class SelectionAction { Upload, Delete, Hide }

// ───────────────────────────── Haze backdrop ─────────────────────────────

/**
 * Everything the glass pieces should blur must be drawn INSIDE hazeSource, including the background.
 * The header, selection bar, banner and bottom bar stay OUTSIDE (siblings).
 */
@Composable
private fun HazeBackdrop(
    hazeState: HazeState,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .hazeSource(state = hazeState)
            .background(MaterialTheme.colorScheme.background),
    ) {
        content()
    }
}

// ───────────────────────────── Screen ─────────────────────────────

@Composable
fun HomeScreen(
    hazeState: HazeState, // shared with MainActivity so the bottom bar blurs the same content
    dark: Boolean, // the in-app switch, not the system theme
    isSignedIn: Boolean,
    onLoginRequired: () -> Unit, // opens the "log in to continue" sheet
    onProfileClick: () -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val email by viewModel.userEmail.collectAsStateWithLifecycle()
    val initial = email?.trim()?.firstOrNull()?.uppercase()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // Hashing / server check running: uploading is locked
    val locked = state.uploadLocked
    // Queued or uploading right now (any job)
    val inFlight = state.upload.inFlightIds

    var pickerIds by remember { mutableStateOf<Set<Long>?>(null) }
    var newCollectionIds by remember { mutableStateOf<Set<Long>?>(null) }
    var pendingAction by remember { mutableStateOf<Pair<SelectionAction, Set<Long>>?>(null) }

    // One grid state per tab, so the header can react to scrolling and each tab keeps its position
    val photosGrid = rememberLazyGridState()
    val albumsGrid = rememberLazyGridState()
    val activeGrid = if (state.tab == HomeTab.Photos) photosGrid else albumsGrid
    val collapsed by remember(activeGrid) {
        derivedStateOf { activeGrid.firstVisibleItemIndex > 0 || activeGrid.firstVisibleItemScrollOffset > 120 }
    }

    // 0 = expanded, 1 = collapsed. Drives the morphing header animation.
    val collapseProgress by animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "headerCollapse",
    )

    // The grid always reserves the EXPANDED header height, so content doesn't jump when the header collapses.
    // It is computed (not measured), so it is correct even when Home comes back already scrolled down.
    val density = LocalDensity.current
    var currentHeaderPx by remember { mutableIntStateOf(0) }
    val statusBarTop = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    val headerHeight = statusBarTop + ExpandedHeaderContentHeight
    val currentHeaderHeight = with(density) { currentHeaderPx.toDp() }
    val bottomInset = contentPadding.calculateBottomPadding()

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

    fun trash(ids: Set<Long>) {
        viewModel.trash(ids)
        notify("Moved ${plural(ids.size, "photo")} to Recently Deleted") { viewModel.restore(ids) }
    }

    fun share(ids: Set<Long>) {
        val uris = state.photos.filter { it.id in ids }.map { it.uri }
        if (uris.isEmpty()) return
        context.sharePhotos(uris)
        viewModel.recordShared(ids)
        viewModel.clearSelection()
    }

    fun uploadSelected(ids: Set<Long>) {
        if (!isSignedIn) {
            onLoginRequired()
            return
        }
        viewModel.uploadPhotos(ids)
        viewModel.clearSelection()
    }

    fun hide(ids: Set<Long>) {
        viewModel.hidePhotos(ids)
        viewModel.clearSelection()
        notify("Moved ${plural(ids.size, "photo")} to Hidden") { viewModel.unhidePhotos(ids) }
    }

    fun requestUpload(ids: Set<Long>) {
        if (!isSignedIn) {
            onLoginRequired()
            return
        }
        if (locked) {
            notify(LOCKED_MESSAGE)
            return
        }
        pendingAction = SelectionAction.Upload to ids
    }

    LaunchedEffect(Unit) { viewModel.uploadEvents.collect { notify(it) } }

    BackHandler(enabled = state.selecting || (state.selectedAlbum != null && state.tab == HomeTab.Photos)) {
        if (state.selecting) viewModel.clearSelection() else viewModel.clearAlbum()
    }

    pickerIds?.let { ids ->
        AddToCollectionDialog(
            collections = state.collections,
            onPick = { c ->
                viewModel.addToCollection(c.id, ids)
                viewModel.clearSelection()
                pickerIds = null
                notify("Added ${plural(ids.size, "photo")} to “${c.name}”") {
                    viewModel.removeFromCollection(c.id, ids)
                }
            },
            onNew = { newCollectionIds = ids; pickerIds = null },
            onDismiss = { pickerIds = null },
        )
    }
    newCollectionIds?.let { ids ->
        NameDialog(
            title = "New collection",
            confirmLabel = "Create",
            onDismiss = { newCollectionIds = null },
            onConfirm = { name ->
                viewModel.createCollection(name, ids)
                viewModel.clearSelection()
                newCollectionIds = null
                notify("Created “${name.trim()}”")
            },
        )
    }

    pendingAction?.let { (action, ids) ->
        val what = plural(ids.size, "photo")
        val close = { pendingAction = null }
        when (action) {
            SelectionAction.Upload -> ConfirmDialog(
                iconRes = R.drawable.rounded_cloud_upload_24,
                title = "Upload $what?",
                message = "They will be sent to your Vaku account.",
                note = "Hidden photos, photos in albums you left out, and ones already uploaded or uploading are skipped.",
                confirmLabel = "Upload",
                onConfirm = { close(); uploadSelected(ids) },
                onDismiss = close,
            )
            SelectionAction.Delete -> ConfirmDialog(
                iconRes = R.drawable.rounded_delete_24,
                title = "Delete $what?",
                message = "They will move to Recently Deleted. You can recover them for $TRASH_RETENTION_DAYS days.",
                confirmLabel = "Delete",
                destructive = true,
                onConfirm = { close(); trash(ids) },
                onDismiss = close,
            )
            SelectionAction.Hide -> ConfirmDialog(
                iconRes = R.drawable.rounded_lock_24,
                title = "Hide $what?",
                message = "They will disappear from your gallery and search, and won't be uploaded.",
                note = "To unhide them later, open Collections → Hidden, select them and tap Unhide.",
                confirmLabel = "Hide",
                destructive = true,
                onConfirm = { close(); hide(ids) },
                onDismiss = close,
            )
        }
    }

    Box(modifier.fillMaxSize()) {
        HazeBackdrop(hazeState) {
            MediaPermissionGate(onAccessChanged = viewModel::refresh) {
                when {
                    state.isLoading -> Box(Modifier.fillMaxSize().padding(top = headerHeight)) { LoadingBox() }

                    state.tab == HomeTab.Albums -> AlbumsGrid(
                        gridState = albumsGrid,
                        albums = state.albums,
                        topPadding = headerHeight,
                        bottomPadding = bottomInset,
                        onAlbumClick = viewModel::openAlbum,
                    )

                    state.photos.isEmpty() -> Box(Modifier.fillMaxSize().padding(top = headerHeight)) {
                        CenteredMessage(
                            title = "No photos yet",
                            body = "Photos you take or save will show up here.",
                        )
                    }

                    else -> PhotosGrid(
                        gridState = photosGrid,
                        topPadding = headerHeight,
                        bottomPadding = bottomInset,
                        state = state,
                        inFlightIds = inFlight,
                        onPhotoClick = viewModel::openViewer,
                        onToggleSelected = viewModel::toggleSelected,
                        onClearAlbum = viewModel::clearAlbum,
                    )
                }
            }
        }

        // Siblings of HazeBackdrop, NOT children
        FastScrollbar(
            state = activeGrid,
            topPadding = currentHeaderHeight,
            bottomPadding = bottomInset + 8.dp,
            modifier = Modifier.align(Alignment.TopEnd),
        )

        GalleryHeader(
            hazeState = hazeState,
            initial = initial,
            isSignedIn = isSignedIn,
            tab = state.tab,
            count = if (state.tab == HomeTab.Photos) state.photos.size else state.albums.size,
            progress = collapseProgress,
            isDark = dark,
            onTabSelected = viewModel::selectTab,
            onSearchClick = onSearchClick,
            onProfileClick = onProfileClick,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { currentHeaderPx = it.height },
        )

        AnimatedVisibility(
            visible = state.selecting,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = currentHeaderHeight + 8.dp),
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
        ) {
            SelectionCountPill(
                hazeState = hazeState,
                count = state.selectedIds.size,
                isDark = dark,
                onClose = viewModel::clearSelection,
            )
        }

        // "Checking your photos…": shown while hashing / checking, when nothing else is at this spot
        AnimatedVisibility(
            visible = locked && !state.selecting && !state.upload.running,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = currentHeaderHeight + 8.dp),
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
        ) {
            CheckingPill(hazeState = hazeState, isDark = dark, progress = state.indexing)
        }

        // Banner shows the ACTIVE job only. The full queue lives on the Collections screen.
        AnimatedVisibility(
            visible = state.upload.running,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = currentHeaderHeight + 4.dp),
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
        ) {
            state.upload.active?.let { job ->
                UploadBanner(
                    hazeState = hazeState,
                    isDark = dark,
                    job = job,
                    moreQueued = state.upload.jobs.size - 1,
                    onPauseResume = {
                        if (job.status == JobStatus.Paused) viewModel.resumeUpload(job.id)
                        else viewModel.pauseUpload(job.id)
                    },
                    onCancel = { viewModel.cancelUpload(job.id) },
                )
            }
        }

        HomeSelectionBar(
            hazeState = hazeState,
            visible = state.selecting,
            isDark = dark,
            bottomInset = bottomInset,
            uploadLocked = locked,
            onAdd = { pickerIds = state.selectedIds },
            onUpload = { requestUpload(state.selectedIds) },
            onShare = { share(state.selectedIds) },
            onDelete = { pendingAction = SelectionAction.Delete to state.selectedIds },
            onHide = { pendingAction = SelectionAction.Hide to state.selectedIds },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        SnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomInset)
                .padding(16.dp),
        )
    }

    state.viewerIndex?.let { index ->
        PhotoViewer(
            photos = state.photos,
            startIndex = index,
            onDismiss = viewModel::closeViewer,
            favoriteIds = state.favorites,
            syncedIds = state.synced,
            inFlightIds = inFlight,
            uploadLocked = locked,
            events = viewModel.uploadEvents,
            onViewed = { viewModel.recordViewed(it.id) },
            onToggleFavorite = { viewModel.toggleFavorite(it.id) },
            onShare = { photo ->
                context.sharePhotos(listOf(photo.uri))
                viewModel.recordShared(setOf(photo.id))
            },
            onAddToCollection = { photo -> pickerIds = setOf(photo.id) },
            onUpload = { photo ->
                if (isSignedIn) {
                    viewModel.uploadPhotos(setOf(photo.id))
                } else {
                    // The login sheet lives in the main window, so close the viewer first
                    viewModel.closeViewer()
                    onLoginRequired()
                }
            },
            onDelete = { photo -> trash(setOf(photo.id)) },
            onHide = { photo -> viewModel.hidePhotos(setOf(photo.id)) },
        )
    }
}

// ───────────────────────────── Header ─────────────────────────────

@Composable
private fun GalleryHeader(
    hazeState: HazeState,
    initial: String?,
    isSignedIn: Boolean,
    tab: HomeTab,
    count: Int,
    progress: Float,
    isDark: Boolean,
    onTabSelected: (HomeTab) -> Unit,
    onSearchClick: () -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Box(
        modifier
            .fillMaxWidth()
            // Real blur of whatever scrolls behind the header (status bar area included)
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    blurRadius = 8.dp,
                    tint = HazeTint(colors.background.copy(alpha = 0.55f)),
                    noiseFactor = -1f,
                ),
            ),
    ) {
        MorphingHeader(
            progress = progress,
            initial = initial,
            isSignedIn = isSignedIn,
            tab = tab,
            count = count,
            isDark = isDark,
            onTabSelected = onTabSelected,
            onSearchClick = onSearchClick,
            onProfileClick = onProfileClick,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp)
                .padding(bottom = lerpF(14f, 8f, progress.coerceIn(0f, 1f)).dp),
        )
    }
}

/**
 * One layout for both states. [progress] 0 = expanded (search on top, tabs + count below),
 * 1 = collapsed (search | tabs | avatar on one row). Everything is interpolated, so it animates smoothly.
 */
@Composable
private fun MorphingHeader(
    progress: Float,
    initial: String?,
    isSignedIn: Boolean,
    tab: HomeTab,
    count: Int,
    isDark: Boolean,
    onTabSelected: (HomeTab) -> Unit,
    onSearchClick: () -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = progress.coerceIn(0f, 1f)
    val colors = MaterialTheme.colorScheme

    Layout(
        modifier = modifier,
        content = {
            // 0: search pill
            SearchPill(p, isDark, onSearchClick)
            // 1: tabs
            TabSwitch(tab, isDark, onTabSelected, p)
            // 2: count pill (fades out while collapsing)
            Text(
                "%,d %s".format(count, if (tab == HomeTab.Photos) "photos" else "albums"),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurface.copy(alpha = 0.8f),
                modifier = Modifier
                    .graphicsLayer { alpha = (1f - p * 1.8f).coerceIn(0f, 1f) }
                    .glass(CircleShape, isDark, elevation = 8.dp)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
            // 3: avatar (drawn last, so it sits on top of the pill)
            ProfileAvatar(isSignedIn, initial, 36.dp, onProfileClick)
        },
    ) { measurables, constraints ->
        fun li(a: Int, b: Int) = (a + (b - a) * p).roundToInt()

        val w = constraints.maxWidth
        val gap = 8.dp.roundToPx()
        val avatarSize = 36.dp.roundToPx()

        val avatar = measurables[3].measure(Constraints.fixed(avatarSize, avatarSize))
        val tabs = measurables[1].measure(Constraints())
        val countP = measurables[2].measure(Constraints())

        val searchW = li(w, w - tabs.width - avatarSize - gap * 2)
        val searchH = li(48.dp.roundToPx(), 40.dp.roundToPx())
        val search = measurables[0].measure(Constraints.fixed(searchW, searchH))

        val collapsedH = 40.dp.roundToPx()
        val totalH = li(98.dp.roundToPx(), collapsedH)

        layout(w, totalH) {
            search.placeRelative(0, 0)

            val tabX = li(0, w - avatarSize - gap - tabs.width)
            val tabY = li(58.dp.roundToPx(), (collapsedH - tabs.height) / 2)
            tabs.placeRelative(tabX, tabY)

            countP.placeRelative(w - countP.width, tabY + (tabs.height - countP.height) / 2)

            avatar.placeRelative(
                x = li(w - 6.dp.roundToPx() - avatarSize, w - avatarSize),
                y = li(6.dp.roundToPx(), 2.dp.roundToPx()),
            )
        }
    }
}

@Composable
private fun SearchPill(progress: Float, isDark: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = colors.onSurface.copy(alpha = 0.72f)
    Box(
        Modifier
            .fillMaxSize()
            .glass(CircleShape, isDark)
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(start = lerpF(16f, 12f, progress).dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.rounded_search_24), null,
                Modifier.size(lerpF(22f, 20f, progress).dp), tint = tint,
            )
            Spacer(Modifier.width(lerpF(12f, 8f, progress).dp))
            // Crossfade between the long and short placeholder
            Box(Modifier.weight(1f)) {
                Text(
                    "Search your photos",
                    style = MaterialTheme.typography.bodyLarge,
                    color = tint,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer { alpha = (1f - progress * 2f).coerceIn(0f, 1f) },
                )
                Text(
                    "Search",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tint,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer { alpha = (progress * 2f - 1f).coerceIn(0f, 1f) },
                )
            }
        }
    }
}

/** First letter of the email when signed in, a blank person icon when not (or when no email is saved). */
@Composable
private fun ProfileAvatar(isSignedIn: Boolean, initial: String?, size: Dp, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val showLetter = isSignedIn && initial != null
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                if (showLetter) AccentGradient
                else Brush.linearGradient(listOf(colors.onSurface.copy(alpha = 0.12f), colors.onSurface.copy(alpha = 0.12f)))
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (showLetter) {
            Text(initial.orEmpty(), color = Color.White, style = MaterialTheme.typography.titleSmall)
        } else {
            Icon(
                painterResource(R.drawable.rounded_person_24), "Profile",
                Modifier.size(size * 0.58f), tint = colors.onSurface.copy(alpha = 0.7f),
            )
        }
    }
}

/**
 * Glass segmented switch with a lens that slides (and overshoots a little) to the selected tab.
 * [progress] continuously shrinks the tabs (0 = full size, 1 = compact).
 */
@Composable
private fun TabSwitch(
    selected: HomeTab,
    isDark: Boolean,
    onSelect: (HomeTab) -> Unit,
    progress: Float = 0f,
) {
    val colors = MaterialTheme.colorScheme
    val tabWidth = lerpF(88f, 66f, progress).dp
    val tabHeight = lerpF(34f, 30f, progress).dp
    val selectedIndex = HomeTab.entries.indexOf(selected)

    val lensIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "tabLens",
    )
    val lensFill = Brush.verticalGradient(listOf(Mint.copy(alpha = 1f), Mint.copy(alpha = 0.75f)))
    val textStyle = MaterialTheme.typography.labelLarge.copy(fontSize = lerpF(14f, 12f, progress).sp)

    Box(Modifier.glass(CircleShape, isDark, elevation = lerpF(8f, 6f, progress).dp).padding(3.dp)) {
        Box(
            Modifier
                .offset(x = tabWidth * lensIndex)
                .size(tabWidth, tabHeight)
                .clip(CircleShape)
                .background(lensFill)
                .border(0.8.dp, Color.White.copy(alpha = if (isDark) 0.35f else 0.9f), CircleShape),
        )
        Row {
            HomeTab.entries.forEach { t ->
                val active = t == selected
                val fg by animateColorAsState(
                    if (active) Color.Black else colors.onSurface.copy(alpha = 0.72f),
                    label = "tabFg",
                )
                Box(
                    Modifier
                        .size(tabWidth, tabHeight)
                        .clip(CircleShape)
                        .clickable { onSelect(t) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        t.name,
                        color = fg,
                        style = textStyle,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

// ───────────────────────────── Upload banner / checking pill ─────────────────────────────

/** Active job only: "Uploading 12 of 40 · +2 queued", with Pause / Resume and Cancel. */
@Composable
private fun UploadBanner(
    hazeState: HazeState,
    isDark: Boolean,
    job: UploadJob,
    moreQueued: Int,
    onPauseResume: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val paused = job.status == JobStatus.Paused
    val progress by animateFloatAsState(job.fraction, tween(400), label = "bannerProgress")
    val label = buildString {
        append(
            when {
                paused -> "Paused · "
                job.status == JobStatus.Waiting -> "Waiting · "
                else -> "Uploading "
            }
        )
        append("${job.done + job.failed} of ${job.total}")
        if (moreQueued > 0) append(" · +$moreQueued queued")
    }
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .hazeGlass(hazeState, RoundedCornerShape(20.dp), isDark, elevation = 6.dp, blurRadius = 16.dp)
            .padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onPauseResume) { Text(if (paused) "Resume" else "Pause") }
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().padding(end = 12.dp).height(4.dp).clip(CircleShape),
            color = colors.primary,
            trackColor = colors.onSurface.copy(alpha = 0.12f),
        )
    }
}

/** Shown while photos are hashed / checked with the server. Uploading is locked meanwhile. */
@Composable
private fun CheckingPill(hazeState: HazeState, isDark: Boolean, progress: IndexProgress) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .hazeGlass(hazeState, CircleShape, isDark)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(Modifier.size(14.dp), color = colors.onSurface, strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            if (progress.hashing) "Checking your photos · %,d of %,d".format(progress.done, progress.total)
            else "Checking your photos…",
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurface,
        )
    }
}

// ───────────────────────────── Fast scroll bar ─────────────────────────────

/**
 * Thumb near the right edge. Appears while scrolling, fades out after a moment, and can be dragged to jump
 * through long lists. It only exists on screen while visible, so it never blocks taps on the photos otherwise.
 */
@Composable
private fun FastScrollbar(
    state: LazyGridState,
    topPadding: Dp,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val thumbHeight = 56.dp
    val thumbPx = with(LocalDensity.current) { thumbHeight.toPx() }

    val colors = MaterialTheme.colorScheme

    var trackPx by remember { mutableIntStateOf(0) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var show by remember { mutableStateOf(false) }

    var jumpJob by remember { mutableStateOf<Job?>(null) }
    var lastIndex by remember { mutableIntStateOf(-1) }

    val dragging = dragFraction != null
    val active = state.isScrollInProgress || dragging

    val scrollFraction by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val range = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(1)
            (state.firstVisibleItemIndex.toFloat() / range).coerceIn(0f, 1f)
        }
    }
    val longEnough by remember { derivedStateOf { state.layoutInfo.totalItemsCount >= 40 } }

    LaunchedEffect(active) {
        if (active) show = true else {
            delay(1800)
            show = false
        }
    }
    val alpha by animateFloatAsState(if (show && longEnough) 1f else 0f, tween(200), label = "scrollbarAlpha")

    if (alpha > 0.01f) {
        val range = (trackPx - thumbPx).coerceAtLeast(1f)
        val fraction = dragFraction ?: scrollFraction

        fun fractionAt(y: Float) = ((y - thumbPx / 2f) / range).coerceIn(0f, 1f)
        fun jumpTo(f: Float) {
            val total = state.layoutInfo.totalItemsCount
            val index = (f * (total - 1)).roundToInt().coerceAtLeast(0)
            if (index == lastIndex) return          // same spot, nothing to do
            lastIndex = index
            jumpJob?.cancel()                       // drop the previous jump if it's still running
            jumpJob = scope.launch { state.scrollToItem(index) }
        }

        Box(
            modifier
                .padding(top = topPadding, bottom = bottomPadding)
                .fillMaxHeight()
                .width(48.dp) // wider touch area than before (was 32.dp)
                .onSizeChanged { trackPx = it.height }
                .graphicsLayer { this.alpha = alpha }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val top = (dragFraction ?: scrollFraction) * range
                        // Only grab the gesture when the finger lands on (or right next to) the thumb
                        if (down.position.y < top - 40f || down.position.y > top + thumbPx + 40f) return@awaitEachGesture
                        down.consume()
                        dragFraction = fractionAt(down.position.y)
                        jumpTo(dragFraction!!)
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (change.pressed) {
                                change.consume()
                                dragFraction = fractionAt(change.position.y)
                                jumpTo(dragFraction!!)
                            }
                        } while (event.changes.any { it.pressed })
                        dragFraction = null
                    }
                },
        ) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, (fraction * range).roundToInt()) }
                    .padding(end = 6.dp)
                    .size(width = if (dragging) 12.dp else 8.dp, height = thumbHeight)
                    .clip(CircleShape)
                    .background(if (dragging) colors.primary else colors.onSurface.copy(0.5f))
            )
        }
    }
}

// ───────────────────────────── Photos ─────────────────────────────

@Composable
private fun PhotosGrid(
    gridState: LazyGridState,
    topPadding: Dp,
    bottomPadding: Dp,
    state: HomeUiState,
    inFlightIds: Set<Long>,
    onPhotoClick: (Int) -> Unit,
    onToggleSelected: (Long) -> Unit,
    onClearAlbum: () -> Unit,
) {
    val indexById = remember(state.photos) {
        state.photos.withIndex().associate { it.value.id to it.index }
    }

    // Edge-to-edge square tiles with thin gaps: a classic gallery look.
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = topPadding,
            bottom = if (state.selecting) bottomPadding + 110.dp else bottomPadding,
        ),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        state.selectedAlbum?.let { album ->
            item(key = "album_chip", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    InputChip(
                        selected = true,
                        onClick = onClearAlbum,
                        label = { Text("${album.name} · ${album.count}") },
                        trailingIcon = {
                            Icon(painterResource(R.drawable.rounded_close_24), "Remove album filter", Modifier.size(18.dp))
                        },
                    )
                }
            }
        }
        state.sections.forEach { section ->
            item(key = "day_${section.dayStart}", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                Row(
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        section.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${section.photos.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(section.photos, key = { it.id }, contentType = { "photo" }) { photo ->
                SelectablePhoto(
                    photo = photo,
                    selected = photo.id in state.selectedIds,
                    selecting = state.selecting,
                    uploading = photo.id in inFlightIds,
                    onClick = {
                        if (state.selecting) onToggleSelected(photo.id)
                        else indexById[photo.id]?.let(onPhotoClick)
                    },
                    onLongClick = { onToggleSelected(photo.id) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SelectablePhoto(
    photo: MediaImage,
    selected: Boolean,
    selecting: Boolean,
    uploading: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scale by animateFloatAsState(if (selected) 0.84f else 1f, label = "photoScale")
    Box(Modifier.aspectRatio(1f).combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        MediaThumbnail(
            uri = photo.uri,
            contentDescription = photo.name,
            modifier = Modifier
                .fillMaxSize()
                .scale(scale)
                .clip(RoundedCornerShape(if (selected) 10.dp else 0.dp)),
        )
        // Queued or uploading: dimmed tile + small spinner
        if (uploading) UploadingOverlay()
        if (selecting) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.25f))
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        painterResource(R.drawable.rounded_check_24), null,
                        Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}

private val SelectionBarHeight = 56.dp

/** "✕  N selected" pill that floats just below the header while selecting. */
@Composable
private fun SelectionCountPill(
    hazeState: HazeState,
    count: Int,
    isDark: Boolean,
    onClose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .hazeGlass(hazeState, CircleShape, isDark)
            .clip(CircleShape)
            .clickable(onClick = onClose)
            .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.rounded_close_24), "Cancel selection",
            Modifier.size(18.dp), tint = colors.onSurface,
        )
        Spacer(Modifier.width(8.dp))
        Text("$count selected", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
    }
}

/**
 * Selection bar, same 1-3-1 layout as the photo viewer (the count pill lives under the header):
 *  [Share]  [ Add | Upload | Hide ]  [Delete]
 * While photos are being checked, Upload is greyed out and says "Checking…".
 */
@Composable
private fun HomeSelectionBar(
    hazeState: HazeState,
    visible: Boolean,
    isDark: Boolean,
    bottomInset: Dp,
    uploadLocked: Boolean,
    onAdd: () -> Unit,
    onUpload: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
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
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarCircle(R.drawable.rounded_share_24, "Share", colors.onSurface, hazeState, isDark, onShare)

                Row(
                    Modifier
                        .weight(1f)
                        .height(SelectionBarHeight)
                        .hazeGlass(hazeState, CircleShape, isDark),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BarAction(R.drawable.rounded_add_24, "Add", onAdd)
                    BarAction(
                        R.drawable.rounded_cloud_upload_24,
                        if (uploadLocked) "Checking…" else "Upload",
                        onUpload,
                        enabled = !uploadLocked,
                    )
                    BarAction(R.drawable.rounded_lock_24, "Hide", onHide)
                }

                BarCircle(R.drawable.rounded_delete_24, "Delete", colors.error, hazeState, isDark, onDelete)
            }
        }
    }
}

@Composable
private fun BarCircle(
    iconRes: Int,
    description: String,
    tint: Color,
    hazeState: HazeState,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(SelectionBarHeight)
            .hazeGlass(hazeState, CircleShape, isDark)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(iconRes), description, Modifier.size(24.dp), tint = tint)
    }
}

@Composable
private fun BarAction(iconRes: Int, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    val color = MaterialTheme.colorScheme.onSurface
    Column(
        Modifier
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(iconRes), label, Modifier.size(22.dp), tint = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = color.copy(alpha = 0.8f), maxLines = 1)
    }
}

// ───────────────────────────── Albums ─────────────────────────────

@Composable
private fun AlbumsGrid(
    gridState: LazyGridState,
    albums: List<Album>,
    topPadding: Dp,
    bottomPadding: Dp,
    onAlbumClick: (Long) -> Unit,
) {
    if (albums.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(top = topPadding)) {
            CenteredMessage("No albums", "Albums on your phone will appear here.")
        }
        return
    }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topPadding + 4.dp, bottom = bottomPadding + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(albums, key = { it.id }) { album ->
            val shape = RoundedCornerShape(22.dp)
            Box(
                Modifier
                    .aspectRatio(1f)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onAlbumClick(album.id) },
            ) {
                album.cover?.let { MediaThumbnail(it, Modifier.fillMaxSize()) }
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0.5f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.65f),
                            ),
                        ),
                )
                Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                    Text(
                        album.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                    )
                    Text(
                        "%,d".format(album.count),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.75f),
                    )
                }
            }
        }
    }
}