package com.example.vaku.ui.presentation.home_screen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.data.Album
import com.example.vaku.data.MediaImage
import com.example.vaku.ui.presentation.common.AddToCollectionDialog
import com.example.vaku.ui.presentation.common.CenteredMessage
import com.example.vaku.ui.presentation.common.LoadingBox
import com.example.vaku.ui.presentation.common.MediaPermissionGate
import com.example.vaku.ui.presentation.common.MediaThumbnail
import com.example.vaku.ui.presentation.common.NameDialog
import com.example.vaku.ui.presentation.common.PhotoViewer
import com.example.vaku.ui.presentation.common.glass
import com.example.vaku.ui.presentation.common.hazeGlass
import com.example.vaku.ui.presentation.common.sharePhotos
import com.example.vaku.ui.theme.AccentGradient
import com.example.vaku.ui.theme.Mint
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

private fun plural(n: Int, word: String) = "%,d $word${if (n == 1) "" else "s"}".format(n)

// ───────────────────────────── Haze backdrop ─────────────────────────────

/**
 * Everything the glass pieces should blur must be drawn INSIDE hazeSource, including the background.
 * hazeSource must come before background, so the background is part of what gets recorded.
 * The header, selection bar and bottom bar must stay OUTSIDE (siblings), or Haze would try to blur itself.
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
    onProfileClick: () -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    userName: String = "Aarav",
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var pickerIds by remember { mutableStateOf<Set<Long>?>(null) }
    var newCollectionIds by remember { mutableStateOf<Set<Long>?>(null) }

    // Header is drawn over the grid, so its height is measured and used as the grid's top padding
    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }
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

    // No background here: it lives inside HazeBackdrop so the glass pieces can blur it
    Box(modifier.fillMaxSize()) {
        // Content fills the whole screen and is recorded as the blur source
        HazeBackdrop(hazeState) {
            MediaPermissionGate(onAccessChanged = viewModel::refresh) {
                when {
                    state.isLoading -> Box(Modifier.fillMaxSize().padding(top = headerHeight)) { LoadingBox() }

                    state.tab == HomeTab.Albums -> AlbumsGrid(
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
                        topPadding = headerHeight,
                        bottomPadding = bottomInset,
                        state = state,
                        onPhotoClick = viewModel::openViewer,
                        onToggleSelected = viewModel::toggleSelected,
                        onClearAlbum = viewModel::clearAlbum,
                    )
                }
            }
        }

        // Siblings of HazeBackdrop, NOT children
        GalleryHeader(
            hazeState = hazeState,
            userName = userName,
            tab = state.tab,
            count = if (state.tab == HomeTab.Photos) state.photos.size else state.albums.size,
            isDark = dark,
            onTabSelected = viewModel::selectTab,
            onSearchClick = onSearchClick,
            onProfileClick = onProfileClick,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { headerPx = it.height },
        )

        HomeSelectionBar(
            hazeState = hazeState,
            visible = state.selecting,
            count = state.selectedIds.size,
            isDark = dark,
            bottomInset = bottomInset,
            onClose = viewModel::clearSelection,
            onAdd = { pickerIds = state.selectedIds },
            onShare = { share(state.selectedIds) },
            onDelete = { trash(state.selectedIds) },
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
            onViewed = { viewModel.recordViewed(it.id) },
            onToggleFavorite = { viewModel.toggleFavorite(it.id) },
            onShare = { photo ->
                context.sharePhotos(listOf(photo.uri))
                viewModel.recordShared(setOf(photo.id))
            },
            onAddToCollection = { photo -> pickerIds = setOf(photo.id) },
            onDelete = { photo -> trash(setOf(photo.id)) },
        )
    }
}

// ───────────────────────────── Header ─────────────────────────────

@Composable
private fun GalleryHeader(
    hazeState: HazeState,
    userName: String,
    tab: HomeTab,
    count: Int,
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
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 14.dp),
        ) {
            // Search pill with the avatar inside
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .glass(CircleShape, isDark)
                    .clickable(onClick = onSearchClick),
            ) {
                Row(
                    Modifier.fillMaxSize().padding(start = 16.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painterResource(R.drawable.rounded_search_24), null,
                        Modifier.size(22.dp), tint = colors.onSurface.copy(alpha = 0.72f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Search your photos",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface.copy(alpha = 0.72f),
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(AccentGradient)
                            .clickable(onClick = onProfileClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            userName.take(1).uppercase(),
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                TabSwitch(tab, isDark, onTabSelected)
                Spacer(Modifier.weight(1f))
                Text(
                    "%,d %s".format(count, if (tab == HomeTab.Photos) "photos" else "albums"),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurface.copy(alpha = 0.8f),
                    modifier = Modifier
                        .glass(CircleShape, isDark, elevation = 8.dp)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }
}

/** Glass segmented switch with a lens that slides (and overshoots a little) to the selected tab. */
@Composable
private fun TabSwitch(selected: HomeTab, isDark: Boolean, onSelect: (HomeTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tabWidth = 88.dp
    val tabHeight = 34.dp
    val selectedIndex = HomeTab.entries.indexOf(selected)

    val lensX by animateDpAsState(
        targetValue = tabWidth * selectedIndex,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "tabLens",
    )
    val lensFill = Brush.verticalGradient(
        listOf(Mint.copy(alpha = 1f), Mint.copy(alpha = 0.75f))
    )

    Box(Modifier.glass(CircleShape, isDark, elevation = 8.dp).padding(3.dp)) {
        Box(
            Modifier
                .offset(x = lensX)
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
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

// ───────────────────────────── Photos ─────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotosGrid(
    topPadding: Dp,
    bottomPadding: Dp,
    state: HomeUiState,
    onPhotoClick: (Int) -> Unit,
    onToggleSelected: (Long) -> Unit,
    onClearAlbum: () -> Unit,
) {
    val indexById = remember(state.photos) {
        state.photos.withIndex().associate { it.value.id to it.index }
    }

    // Edge-to-edge square tiles with thin gaps: a classic gallery look.
    // The top padding leaves room for the header at first; after that, photos scroll under it.
    LazyVerticalGrid(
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

/** Frosted-glass action bar (real Haze blur) that floats above the bottom navigation pill. */
@Composable
private fun HomeSelectionBar(
    hazeState: HazeState,
    visible: Boolean,
    count: Int,
    isDark: Boolean,
    bottomInset: Dp,
    onClose: () -> Unit,
    onAdd: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(bottom = bottomInset)
                .padding(16.dp)
                .hazeGlass(hazeState, RoundedCornerShape(28.dp), isDark)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { Icon(painterResource(R.drawable.rounded_close_24), "Cancel selection") }
            Text("$count selected", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onAdd) { Text("Add to…") }
            IconButton(onClick = onShare) { Icon(painterResource(R.drawable.rounded_share_24), "Share") }
            IconButton(onClick = onDelete) {
                Icon(
                    painterResource(R.drawable.rounded_delete_24), "Move to Recently Deleted",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

// ───────────────────────────── Albums ─────────────────────────────

@Composable
private fun AlbumsGrid(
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