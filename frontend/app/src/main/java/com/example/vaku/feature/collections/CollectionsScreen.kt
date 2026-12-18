package com.example.vaku.feature.collections

import com.example.vaku.ui.components.VakuSnackbarHost
import com.example.vaku.ui.components.blockTouchesBehind
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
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
import androidx.compose.foundation.lazy.LazyListScope
import com.example.vaku.ui.selection.SelectionBadges
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.TextStyle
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick as semanticsOnClick
import androidx.compose.ui.semantics.onLongClick as semanticsOnLongClick
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random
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
import com.example.vaku.ui.components.ThumbTier
import com.example.vaku.feature.viewer.PhotoViewer
import com.example.vaku.ui.components.NameDialog
import com.example.vaku.feature.upload.UploadingOverlay
import com.example.vaku.ui.selection.dragSelectCell
import com.example.vaku.ui.selection.listDragSelect
import com.example.vaku.ui.selection.rememberDragSelectBounds
import com.example.vaku.ui.selection.rememberMediaDeleter
import com.example.vaku.ui.selection.rememberMediaTrasher
import com.example.vaku.ui.selection.systemTrashAvailable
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
import com.example.vaku.ui.selection.sharePhotos
import com.example.vaku.ui.selection.SelectionBadge
import com.example.vaku.ui.components.EmptyArt
import com.example.vaku.ui.selection.HideBottomBarWhile
import com.example.vaku.ui.selection.SelectionBottomBar
import com.example.vaku.ui.selection.SelectionMenu
import com.example.vaku.ui.selection.BarCircle
import com.example.vaku.ui.components.ProfileAvatar
import com.example.vaku.domain.model.CustomCollection
import com.example.vaku.ui.components.AddToCollectionDialog
import com.example.vaku.ui.components.hazeHeaderBlur
import com.example.vaku.ui.components.rememberHeaderBlurStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import com.example.vaku.ui.components.ChangeAnimatedIcon

/** How long the real screen takes to fade in over the loading skeleton. */
private const val LOAD_FADE_MS = 600

internal fun plural(n: Int, word: String) = "%,d $word${if (n == 1) "" else "s"}".format(n)

internal val OnNavyButtonText = Color(0xFF0A1F5C)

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
    isSignedIn: Boolean, // guests get a plain gallery: no upload / sync / include controls
    onProfileClick: () -> Unit,
    viewModel: CollectionsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val email by viewModel.userEmail.collectAsStateWithLifecycle()
    val initial = email?.trim()?.firstOrNull()?.uppercase()
    val locationAccess by viewModel.locationAccess.collectAsStateWithLifecycle()
    val locationLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { viewModel.onLocationPermissionResult() }
    val allowLocation: () -> Unit = {
        if (android.os.Build.VERSION.SDK_INT >= 29) locationLauncher.launch(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val detail = state.detail
    val scrollMemory = viewModel.scrollMemory
    val bottomInset = contentPadding.calculateBottomPadding()
    val customCollections = remember(state.albums) { state.albums.filter { it.isCustom } }
    var pendingPurge by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var renameTarget by remember { mutableStateOf<AlbumUi?>(null) }
    var deleteTarget by remember { mutableStateOf<AlbumUi?>(null) }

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

    // Long-press menu actions, shared by the overview, the "See all" screens and the album screen
    val actions = AlbumActions(
        onTogglePin = { album ->
            viewModel.setPinned(album.id, !album.pinned)
            notify(if (album.pinned) "Unpinned “${album.name}”" else "Pinned “${album.name}”")
        },
        onChangeCover = { viewModel.openCoverPicker(it.id) },
        onAddPhotos = { viewModel.openAddPhotosPicker(it.id) },
        onRename = { renameTarget = it },
        onDelete = { deleteTarget = it },
    )

    renameTarget?.let { target ->
        NameDialog(
            title = "Rename collection",
            confirmLabel = "Save",
            initial = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { viewModel.renameCollection(target.id, it); renameTarget = null },
        )
    }
    deleteTarget?.let { target ->
        ConfirmDialog(
            iconRes = R.drawable.rounded_delete_24,
            title = "Delete “${target.name}”?",
            message = "Only the album is removed. Your photos stay where they are.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = { viewModel.deleteCollection(target.id); deleteTarget = null },
            onDismiss = { deleteTarget = null },
        )
    }

    // ── Hidden is locked: fingerprint, face or screen lock before it opens ──
    val context = LocalContext.current
    var showLockSetup by remember { mutableStateOf(false) }
    var unlocking by remember { mutableStateOf(false) }

    val openAlbum: (Long) -> Unit = { id ->
        if (id != HIDDEN_ALBUM_ID) {
            viewModel.openAlbum(id)
        } else if (!unlocking) {
            val activity = context.findFragmentActivity()
            if (activity == null || !DeviceLock.canAuthenticate(context)) {
                showLockSetup = true
            } else {
                unlocking = true
                DeviceLock.authenticate(
                    activity = activity,
                    title = "Unlock Hidden",
                    subtitle = "Your hidden photos are private",
                    onSuccess = { unlocking = false; viewModel.openAlbum(id) },
                    onError = { message -> unlocking = false; if (message != null) notify(message) },
                )
            }
        }
    }

    // Lock again as soon as the app goes to the background or this tab is left
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.lockHidden() }
    // Leaving this tab keeps everything exactly as it was (open album, section, selection, scroll).
    // The one exception is Hidden: it locks again, so it asks for the fingerprint next time.
    DisposableEffect(Unit) {
        onDispose {
            if (context.findFragmentActivity()?.isChangingConfigurations != true) viewModel.lockHidden()
        }
    }

    // While Hidden is open: no screenshots and no preview in the recent apps list
    val hiddenOpen = detail?.album?.isHiddenAlbum == true
    DisposableEffect(hiddenOpen) {
        val window = context.findFragmentActivity()?.window
        if (hiddenOpen) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (hiddenOpen) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    if (showLockSetup) {
        ConfirmDialog(
            iconRes = R.drawable.rounded_lock_24,
            title = "Set up a screen lock",
            message = "Hidden photos are protected with your fingerprint, face or screen lock. Add one in your phone's settings, then try again.",
            confirmLabel = "Open settings",
            onConfirm = {
                showLockSetup = false
                context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            },
            onDismiss = { showLockSetup = false },
        )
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

    // Android 11+: moving photos into / out of the SYSTEM trash (Android asks once, empties it itself after ~30 days)
    var pendingTrash by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val systemTrasher = rememberMediaTrasher { approved, trash ->
        val ids = pendingTrash
        pendingTrash = emptySet()
        if (approved && ids.isNotEmpty()) {
            viewModel.clearPhotoSelection()
            if (trash) {
                viewModel.onMovedToSystemTrash(ids)
                notify("Moved ${plural(ids.size, "photo")} to Recently Deleted")
            } else {
                viewModel.refresh()
                notify("Recovered ${plural(ids.size, "photo")}")
            }
        }
    }

    // Upload results and errors
    LaunchedEffect(Unit) { viewModel.uploadEvents.collect { notify(it) } }

    BackHandler(enabled = detail != null || state.openSection != null) {
        when {
            detail != null && detail.selectedIds.isNotEmpty() -> viewModel.clearPhotoSelection()
            detail != null -> viewModel.closeAlbum()
            else -> viewModel.closeSection()
        }
    }

    MediaPermissionGate(onAccessChanged = viewModel::refresh) {
        // No background / glow here: they live inside HazeBackdrop so the glass pieces can blur them
        Box(Modifier.fillMaxSize()) {
            // Skeleton -> real screen: the real screen fades in ON TOP of the skeleton, and the skeleton stays fully
            // opaque (and shimmering) underneath until the fade is done, so there is no see-through dip or flash in
            // the middle. Opening an album or section does not change `isLoading`, so those switches are untouched.
            AnimatedContent(
                targetState = state.isLoading,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    if (!targetState) {
                        (fadeIn(tween(LOAD_FADE_MS, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(1, delayMillis = LOAD_FADE_MS + 20)))
                            .apply { targetContentZIndex = 1f }
                    } else {
                        fadeIn(tween(200)) togetherWith fadeOut(tween(200))
                    }
                },
                label = "overviewLoad",
            ) { loading ->
                if (loading) {
                    OverviewSkeleton(hazeState, dark, bottomInset, isSignedIn, initial, locationAccess, onProfileClick)
                } else {
                    when {
                        // Map is a smart list too, but it opens a map instead of a grid of photos
                        detail != null && detail.album.utility == Utility.Map -> PhotoMapScreen(
                            hazeState = hazeState,
                            dark = dark,
                            bottomInset = bottomInset,
                            photos = detail.photos,
                            locations = detail.locations,
                            scan = state.placeScan,
                            locationAccess = locationAccess,
                            onAllowLocation = allowLocation,
                            onBack = viewModel::closeAlbum,
                        )

                        detail != null -> AlbumDetail(
                            hazeState = hazeState,
                            dark = dark,
                            listState = scrollMemory.list(detail.album.id),
                            bottomInset = bottomInset,
                            isSignedIn = isSignedIn,
                            detail = detail,
                            collections = customCollections,
                            onBack = viewModel::closeAlbum,
                            onViewed = viewModel::recordViewed,
                            onToggleFavorite = { id, favorite -> viewModel.setFavorite(setOf(id), favorite) },
                            onTrash = { ids ->
                                if (systemTrashAvailable) {
                                    pendingTrash = ids
                                    systemTrasher(detail.photos.filter { it.id in ids }.map { it.uri }, true)
                                } else {
                                    viewModel.trash(ids)
                                    viewModel.clearPhotoSelection()
                                    notify("Moved ${plural(ids.size, "photo")} to Recently Deleted") { viewModel.restore(ids) }
                                }
                            },
                            onTogglePhoto = viewModel::togglePhotoSelected,
                            onSelectAll = viewModel::selectPhotos,
                            onSetSelection = viewModel::selectPhotos,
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
                            onChangeCover = { viewModel.openCoverPicker(detail.album.id) },
                            onAddPhotos = { viewModel.openAddPhotosPicker(detail.album.id) },
                            onTogglePin = { actions.onTogglePin(detail.album) },
                            onShare = { ids ->
                                val uris = detail.photos.filter { it.id in ids }.map { it.uri }
                                if (uris.isNotEmpty()) {
                                    context.sharePhotos(uris)
                                    viewModel.recordShared(ids)
                                    viewModel.clearPhotoSelection()
                                }
                            },
                            onRecover = { ids ->
                                // Photos in the system trash need Android's approval; ones an older version of the
                                // app only marked as deleted (or any photo on a pre-Android 11 phone) are restored here
                                val system = detail.photos.filter { it.id in ids && it.id in detail.systemTrashedIds }
                                val older = ids - system.mapTo(HashSet()) { it.id }
                                if (older.isNotEmpty()) viewModel.restore(older)
                                if (system.isNotEmpty()) {
                                    pendingTrash = system.mapTo(HashSet()) { it.id }
                                    systemTrasher(system.map { it.uri }, false)
                                } else {
                                    viewModel.clearPhotoSelection()
                                    notify("Recovered ${plural(ids.size, "photo")}") { viewModel.trash(ids) }
                                }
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

                        state.openSection != null -> {
                            val section = state.openSection!!
                            SectionScreen(
                                hazeState = hazeState,
                                dark = dark,
                                gridState = scrollMemory.grid("section_${section.name}"),
                                bottomInset = bottomInset,
                                section = section,
                                albums = state.albums.filter {
                                    when (section) {
                                        CollectionSection.Collections -> it.isCustom
                                        CollectionSection.Places -> it.isPlace
                                        CollectionSection.Albums -> it.selectable
                                    }
                                },
                                scanning = state.placeScan.running,
                                locationAccess = locationAccess,
                                onAllowLocation = allowLocation,
                                actions = actions,
                                onBack = viewModel::closeSection,
                                onOpenAlbum = openAlbum,
                                onCreateCollection = { name ->
                                    viewModel.createCollection(name)
                                    notify("Created “${name.trim()}”")
                                },
                            )
                        }

                        else -> AlbumsOverview(
                            hazeState = hazeState,
                            dark = dark,
                            gridState = scrollMemory.grid("overview"),
                            introPlayed = scrollMemory.introPlayed,
                            onIntroPlayed = { scrollMemory.introPlayed = true },
                            bottomInset = bottomInset,
                            isSignedIn = isSignedIn,
                            initial = initial,
                            onProfileClick = onProfileClick,
                            state = state,
                            locationAccess = locationAccess,
                            onAllowLocation = allowLocation,
                            onOpenAlbum = openAlbum,
                            actions = actions,
                            onOpenSection = viewModel::openSection,
                            onCreateCollection = { name ->
                                viewModel.createCollection(name)
                                notify("Created “${name.trim()}”")
                            },
                        )

                    }
                }
            }

            // "Change cover" / "Add photos": a bottom sheet on top of whatever is open
            state.picker?.let { picker ->
                key(picker.album.id, picker::class) {
                    val album = picker.album
                    when (picker) {
                        is PickerUi.Cover -> PhotoPickerOverlay(
                            title = "Choose cover",
                            subtitle = album.name,
                            photos = picker.photos,
                            multiple = false,
                            confirmLabel = { "Set as cover" },
                            emptyTitle = "No photos yet",
                            emptyMessage = "Add photos to “${album.name}” first, then pick one as its cover.",
                            initialSelected = setOfNotNull(picker.currentCoverId),
                            secondaryLabel = if (picker.currentCoverId != null) "Use automatic" else null,
                            onSecondary = { viewModel.setAlbumCover(album.id, null); notify("Cover reset") },
                            onConfirm = { ids ->
                                ids.firstOrNull()?.let { viewModel.setAlbumCover(album.id, it); notify("Cover updated") }
                            },
                            onDismiss = viewModel::closePicker,
                        )

                        is PickerUi.AddPhotos -> PhotoPickerOverlay(
                            title = "Add photos",
                            subtitle = "To “${album.name}”",
                            photos = picker.photos,
                            multiple = true,
                            confirmLabel = { n -> if (n == 0) "Add" else "Add $n" },
                            emptyTitle = "No photos",
                            emptyMessage = "There are no photos to add yet.",
                            disabledIds = picker.alreadyIn,
                            onConfirm = { ids ->
                                viewModel.addToCollection(album.id, ids)
                                viewModel.closePicker()
                                notify("Added ${plural(ids.size, "photo")} to “${album.name}”") {
                                    viewModel.removeFromCollection(album.id, ids)
                                }
                            },
                            onDismiss = viewModel::closePicker,
                        )
                    }
                }
            }

            VakuSnackbarHost(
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
internal fun HazeBackdrop(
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
internal fun Reveal(visible: Boolean, delayMillis: Int, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(320, delayMillis)) +
                slideInVertically(tween(320, delayMillis, FastOutSlowInEasing)) { it / 10 },
        exit = ExitTransition.None,
    ) { content() }
}

/** Lets a nested horizontal list run edge to edge inside a grid that has horizontal content padding. */
internal fun Modifier.bleed(horizontal: Dp): Modifier = layout { measurable, constraints ->
    val extra = (horizontal * 2).roundToPx()
    val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-horizontal.roundToPx(), 0) }
}

/** Floating header container: blurs whatever is behind it (the whole backdrop, not just the grid items). */
@Composable
internal fun HeaderContainer(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val headerBlurStyle = rememberHeaderBlurStyle()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .blockTouchesBehind()
            .hazeHeaderBlur(hazeState, headerBlurStyle),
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
internal fun SectionHeader(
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

/**
 * The header's height before it has been measured: status bar + 6 + a 44dp row + 14. Content starts below this from the very
 * first frame, so it never sits under the header for a moment and then drops.
 */
@Composable
private fun rememberHeaderEstimatePx(): Int {
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density)
    return remember(top, density) { top + with(density) { 64.dp.roundToPx() } }
}

@Composable
private fun AlbumsOverview(
    hazeState: HazeState,
    dark: Boolean,
    gridState: LazyGridState,
    introPlayed: Boolean,
    onIntroPlayed: () -> Unit,
    bottomInset: Dp,
    isSignedIn: Boolean,
    initial: String?,
    onProfileClick: () -> Unit,
    state: CollectionsUiState,
    locationAccess: Boolean,
    onAllowLocation: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    actions: AlbumActions,
    onOpenSection: (CollectionSection) -> Unit,
    onCreateCollection: (String) -> Unit,
) {
    // Pinned items move up into the Pinned section; the "See all" screens still list everything
    val pinned = state.pinned
    val custom = state.albums.filter { it.isCustom && !it.pinned }
    val places = state.albums.filter { it.isPlace && !it.pinned }
    val allDeviceAlbums = state.albums.filter { it.selectable }
    val deviceAlbums = allDeviceAlbums.filter { !it.pinned }
    val utilities = state.albums.filter { it.utility != null && !it.pinned }
    // "Not Uploaded" is an upload thing: it lives on the Upload tab now
    val regularUtilities = utilities.filter { it.utility?.isQuiet != true && it.utility != Utility.NotUploaded }
    val quietUtilities = utilities.filter { it.utility?.isQuiet == true }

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
    val headerEstimate = rememberHeaderEstimatePx()
    var headerPx by remember { mutableIntStateOf(headerEstimate) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }

    // The fade-and-rise intro plays once. Coming back from an album or another tab starts already shown.
    // (Never starts hidden: a hidden first frame is what showed up as a blank screen.)
    val shown = true
    LaunchedEffect(Unit) { onIntroPlayed() }

    Box(Modifier.fillMaxSize()) {
        HazeBackdrop(hazeState, dark) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = headerHeight + 4.dp,
                    bottom = bottomInset + 24.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // ── Pinned: always the first thing on the screen ──
                if (pinned.isNotEmpty()) {
                    item(key = "pinned", span = { GridItemSpan(maxLineSpan) }) {
                        Reveal(shown, 0) {
                            Column(Modifier.padding(top = 6.dp)) {
                                Box(Modifier.padding(bottom = 2.dp)) { SectionHeader("Pinned") }
                                Spacer(Modifier.height(6.dp))
                                LazyRow(
                                    modifier = Modifier.bleed(16.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    items(pinned, key = { it.id }) { album ->
                                        WithAlbumMenu(album, actions) { onLongClick ->
                                            PinnedCard(album, onClick = { onOpenAlbum(album.id) }, onLongClick = onLongClick)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── My collections ──
                item(key = "collections", span = { GridItemSpan(maxLineSpan) }) {
                    Reveal(shown, 0) {
                        Column(Modifier.padding(top = 6.dp)) {
                            SeeAllHeader(CollectionSection.Collections.title, CollectionSection.Collections.blurb) {
                                onOpenSection(CollectionSection.Collections)
                            }
                            Spacer(Modifier.height(6.dp))
                            LazyRow(
                                modifier = Modifier.bleed(16.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(custom, key = { it.id }) { album ->
                                    WithAlbumMenu(album, actions) { onLongClick ->
                                        CollectionStackCard(album, onLongClick = onLongClick) { onOpenAlbum(album.id) }
                                    }
                                }
                                item(key = "new_collection") { NewCollectionTile { showCreate = true } }
                            }
                        }
                    }
                }

                // ── Albums ──
                if (deviceAlbums.isNotEmpty() || allDeviceAlbums.isEmpty()) item(key = "albums", span = { GridItemSpan(maxLineSpan) }) {
                    Reveal(shown, 40) {
                        Column(Modifier.padding(top = 6.dp)) {
                            SeeAllHeader(CollectionSection.Albums.title, CollectionSection.Albums.blurb) {
                                onOpenSection(CollectionSection.Albums)
                            }
                            Spacer(Modifier.height(6.dp))
                            LazyRow(
                                modifier = Modifier.bleed(16.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(deviceAlbums, key = { it.id }) { album ->
                                    WithAlbumMenu(album, actions) { onLongClick ->
                                        PlaceCard(album, showPin = false, onLongClick = onLongClick) { onOpenAlbum(album.id) }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Places: photos grouped by where they were taken ──
                if (places.isNotEmpty() || !locationAccess || state.placeScan.running) {
                    item(key = "places", span = { GridItemSpan(maxLineSpan) }) {
                        Reveal(shown, 80) {
                            Column(Modifier.padding(top = 6.dp)) {
                                SeeAllHeader(
                                    CollectionSection.Places.title,
                                    if (state.placeScan.running) "Finding where your photos were taken… ${state.placeScan.done}/${state.placeScan.total}"
                                    else CollectionSection.Places.blurb,
                                ) { onOpenSection(CollectionSection.Places) }
                                Spacer(Modifier.height(6.dp))
                                if (!locationAccess) {
                                    AllowLocationCard(onAllowLocation)
                                } else {
                                    LazyRow(
                                        modifier = Modifier.bleed(16.dp),
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(places, key = { it.id }) { album ->
                                            WithAlbumMenu(album, actions) { onLongClick ->
                                                PlaceCard(album, onLongClick = onLongClick) { onOpenAlbum(album.id) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Smart lists ──
                if (regularUtilities.isNotEmpty()) {
                    item(key = "smart_title", span = { GridItemSpan(maxLineSpan) }) {
                        Reveal(shown, 120) {
                            Box(Modifier.padding(top = 10.dp)) { SectionHeader("Smart lists", "Built for you by Vaku.") }
                        }
                    }
                    items(regularUtilities, key = { it.id }) { album ->
                        Reveal(shown, 120) {
                            WithAlbumMenu(album, actions) { onLongClick ->
                                SmartTile(album, onLongClick = onLongClick) { onOpenAlbum(album.id) }
                            }
                        }
                    }
                }

                // Map + Hidden + Recently Deleted: quiet, at the very bottom
                if (quietUtilities.isNotEmpty()) {
                    item(key = "quiet", span = { GridItemSpan(maxLineSpan) }) {
                        Reveal(shown, 160) {
                            Box(Modifier.padding(top = 10.dp)) { QuietCard(quietUtilities, onOpenAlbum) }
                        }
                    }
                }
            }
        }

        // Siblings of HazeBackdrop, NOT children
        OverviewHeader(
            hazeState = hazeState,
            dark = dark,
            isSignedIn = isSignedIn,
            initial = initial,
            onProfileClick = onProfileClick,
            onNew = { showCreate = true },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { headerPx = it.height },
        )
    }
}

/** Section title with a ">" : the whole row opens the "See all" screen. */
@Composable
private fun SeeAllHeader(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            painterResource(R.drawable.outline_chevron_right_24), "See all $title",
            Modifier.size(26.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun OverviewHeader(
    hazeState: HazeState,
    dark: Boolean,
    isSignedIn: Boolean,
    initial: String?,
    onProfileClick: () -> Unit,
    onNew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HeaderContainer(hazeState = hazeState, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Collections", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            }
            GlassIconButton(R.drawable.rounded_add_24, "New collection", dark, onNew)
            Spacer(Modifier.width(10.dp))
            ProfileAvatar(isSignedIn, initial, 44.dp, onProfileClick)
        }
    }
}

// ───────────────────────────── Loading placeholder ─────────────────────────────

/**
 * Shown from the very first frame while the photos are being read, so the screen is never blank.
 *
 * It is built to line up with the real overview, so that when the data arrives the real cards fade in right on top of
 * these blocks and nothing moves: same paddings and spacing, same 112dp cards, and every title / name / count bar takes the
 * height of one real line of text in the same style (see [SkeletonLine]), so it also follows the person's font size.
 *
 * One soft highlight sweeps across all the blocks together (drawn only where a block is, see SrcAtop below).
 */
@Composable
private fun OverviewSkeleton(
    hazeState: HazeState,
    dark: Boolean,
    bottomInset: Dp,
    isSignedIn: Boolean,
    initial: String?,
    locationAccess: Boolean,
    onProfileClick: () -> Unit,
) {
    val headerEstimate = rememberHeaderEstimatePx()
    var headerPx by remember { mutableIntStateOf(headerEstimate) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }
    val sweep by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "skeletonSweep",
    )
    // Mint-tinted blocks. Opaque (mint mixed into the screen background) so the highlight below can sit on top of them.
    val background = MaterialTheme.colorScheme.background
    val block = lerp(background, Mint, if (dark) 0.20f else 0.22f)
    val tile = lerp(background, Mint, if (dark) 0.11f else 0.12f)    // tiles sit a little lighter than what's inside them
    val glint = if (dark) Mint.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.65f)
    val type = MaterialTheme.typography
    val cardShape = RoundedCornerShape(18.dp)

    // Title + subtitle, with the same line boxes as SeeAllHeader (bottom = 2dp) / SectionHeader (bottom = 0dp)
    @Composable
    fun Heading(title: Dp, subtitle: Dp?, bottom: Dp = 2.dp) = Column(Modifier.padding(top = 8.dp, bottom = bottom)) {
        SkeletonLine(type.titleLarge, title, 18.dp, block)
        if (subtitle != null) SkeletonLine(type.bodySmall, subtitle, 10.dp, block)
    }

    // A row of cards that runs off the right edge, like the real LazyRow
    @Composable
    fun CardRow(content: LazyListScope.() -> Unit) = LazyRow(
        modifier = Modifier.bleed(16.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        userScrollEnabled = false,
        content = content,
    )

    // One of the two faint cards that peek out above a collection's cover
    @Composable
    fun StackPeek(scale: Float, lift: Dp, alpha: Float) = Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = -lift.toPx()
            }
            .clip(cardShape)
            .background(block.copy(alpha = alpha)),
    )

    // Collections: a stacked cover with a name and a count underneath (CollectionStackCard)
    @Composable
    fun LabelledCard() = Column(Modifier.width(112.dp)) {
        Box(Modifier.padding(top = 10.dp).fillMaxWidth().aspectRatio(1f)) {
            StackPeek(0.86f, 14.dp, 0.35f)
            StackPeek(0.93f, 7.dp, 0.6f)
            Box(Modifier.fillMaxSize().clip(cardShape).background(block))
        }
        Spacer(Modifier.height(6.dp))
        SkeletonLine(type.labelLarge, 72.dp, 12.dp, block)
        SkeletonLine(type.labelSmall, 48.dp, 9.dp, block)
    }

    // The "New" tile that ends the Collections row (NewCollectionTile)
    @Composable
    fun NewTile() = Column(Modifier.width(112.dp)) {
        Box(
            Modifier
                .padding(top = 10.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(cardShape)
                .background(tile)
                .border(1.5.dp, block, cardShape),
        )
    }

    // Albums / Places: a plain square (the name sits inside the card)
    @Composable
    fun SquareCard() = Box(Modifier.width(112.dp).aspectRatio(1f).clip(cardShape).background(block))

    // SmartTile: at least 76dp tall, content at the top-left, 12dp padding
    @Composable
    fun SmartTilePlaceholder(modifier: Modifier) = Box(modifier.heightIn(min = 76.dp).clip(RoundedCornerShape(22.dp)).background(tile)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(block))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                SkeletonLine(type.labelLarge.copy(lineHeight = 17.sp), 70.dp, 12.dp, block)
                SkeletonLine(type.bodySmall, 28.dp, 10.dp, block)
            }
        }
    }

    // AllowLocationCard: shown in place of the Places row while location access is off
    @Composable
    fun AllowLocationPlaceholder() = Row(
        Modifier.fillMaxWidth().clip(cardShape).background(tile).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(block))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            SkeletonLine(type.labelLarge, 150.dp, 12.dp, block)
            SkeletonLine(type.bodySmall, 220.dp, 10.dp, block)
            SkeletonLine(type.bodySmall, 140.dp, 10.dp, block)
        }
        Spacer(Modifier.width(12.dp))
        SkeletonLine(type.labelLarge, 34.dp, 12.dp, block)
    }

    // QuietCard: Map + Hidden + Recently Deleted, three rows with dividers between
    @Composable
    fun QuietPlaceholder() = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(tile)) {
        repeat(3) { i ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(block))
                Spacer(Modifier.width(14.dp))
                SkeletonLine(type.bodyLarge, 120.dp, 12.dp, block)
            }
            if (i < 2) Box(Modifier.padding(start = 52.dp).fillMaxWidth().height(1.dp).background(block.copy(alpha = 0.5f)))
        }
    }

    Box(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        HazeBackdrop(hazeState, dark) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    // Draw everything into its own layer first, so the highlight (SrcAtop) only lands on the blocks
                    // and not on the screen background behind them.
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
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
                    },
            ) {
                // Same padding and spacing as the real grid's contentPadding / arrangement.
                // The skeleton is taller than the screen, so it is laid out in a (switched off) scroll container: a plain
                // Column would squeeze whatever does not fit down to nothing and the lower blocks would pile up on top
                // of each other at the bottom edge.
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState(), enabled = false)
                        .padding(start = 16.dp, end = 16.dp, top = headerHeight + 4.dp, bottom = bottomInset + 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Pinned: Favorites + Screenshots are pinned by default, so this row is there for nearly everyone.
                    // Title only (SectionHeader has no subtitle here, and 2dp of padding under it, like the real one).
                    Column(Modifier.padding(top = 6.dp)) {
                        Heading(64.dp, null)
                        Spacer(Modifier.height(6.dp))
                        CardRow { items(2) { SquareCard() } }
                    }
                    Column(Modifier.padding(top = 6.dp)) {           // My collections
                        Heading(120.dp, 190.dp)
                        Spacer(Modifier.height(6.dp))
                        CardRow {
                            items(2) { LabelledCard() }
                            item { NewTile() }
                        }
                    }
                    Column(Modifier.padding(top = 6.dp)) {           // Albums
                        Heading(64.dp, 170.dp)
                        Spacer(Modifier.height(6.dp))
                        CardRow { items(4) { SquareCard() } }
                    }
                    Column(Modifier.padding(top = 6.dp)) {           // Places
                        Heading(60.dp, 210.dp)
                        Spacer(Modifier.height(6.dp))
                        if (locationAccess) CardRow { items(4) { SquareCard() } } else AllowLocationPlaceholder()
                    }
                    Box(Modifier.padding(top = 10.dp)) { Heading(96.dp, 150.dp, bottom = 0.dp) }   // Smart lists
                    // 7 smart lists minus the 2 pinned by default = 5 tiles: two full rows and a last row with one tile
                    // and an empty cell, exactly how the real 2-column grid lays them out.
                    repeat(2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SmartTilePlaceholder(Modifier.weight(1f))
                            SmartTilePlaceholder(Modifier.weight(1f))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SmartTilePlaceholder(Modifier.weight(1f))
                        Spacer(Modifier.weight(1f))
                    }
                    Box(Modifier.padding(top = 10.dp)) { QuietPlaceholder() }
                }
            }
        }
        OverviewHeader(
            hazeState = hazeState,
            dark = dark,
            isSignedIn = isSignedIn,
            initial = initial,
            onProfileClick = onProfileClick,
            onNew = {},
            modifier = Modifier.align(Alignment.TopCenter).onSizeChanged { headerPx = it.height },
        )
    }
}

/**
 * A placeholder bar that is exactly as tall as one line of real text in [style]: an invisible one-line Text gives the
 * line box, and the bar is drawn centred in it. Because it uses the real text style, it lines up with the real text
 * whatever the font size setting is.
 */
@Composable
private fun SkeletonLine(style: TextStyle, width: Dp, bar: Dp, color: Color) {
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

// ───────────────────────────── "See all" screen ─────────────────────────────

/** Every collection / place in a 2-column grid. Tapping one opens its photos. */
@Composable
private fun SectionScreen(
    hazeState: HazeState,
    dark: Boolean,
    gridState: LazyGridState,
    bottomInset: Dp,
    section: CollectionSection,
    albums: List<AlbumUi>,
    scanning: Boolean,
    locationAccess: Boolean,
    onAllowLocation: () -> Unit,
    actions: AlbumActions,
    onBack: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onCreateCollection: (String) -> Unit,
) {
    var showCreate by remember { mutableStateOf(false) }
    if (showCreate) {
        NameDialog(
            title = "New collection",
            confirmLabel = "Create",
            onDismiss = { showCreate = false },
            onConfirm = { onCreateCollection(it); showCreate = false },
        )
    }
    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }
    val isCollections = section == CollectionSection.Collections
    val isPlaces = section == CollectionSection.Places

    Box(Modifier.fillMaxSize()) {
        HazeBackdrop(hazeState, dark) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = headerHeight + 8.dp, bottom = bottomInset + 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isPlaces && !locationAccess) {
                    item(key = "allow", span = { GridItemSpan(maxLineSpan) }) { AllowLocationCard(onAllowLocation) }
                }
                if (isCollections) {
                    item(key = "new") {
                        Box(
                            Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                                .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                                .clickable { showCreate = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(painterResource(R.drawable.rounded_add_24), null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("New collection", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                items(albums, key = { it.id }) { album ->
                    WithAlbumMenu(album, actions) { onLongClick ->
                        AlbumTile(
                            album = album,
                            selecting = false,
                            selected = false,
                            showSyncUi = false,
                            onClick = { onOpenAlbum(album.id) },
                            onLongClick = onLongClick,
                            onToggleVisible = {},
                        )
                    }
                }
                if (albums.isEmpty() && isPlaces && locationAccess) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().height(280.dp)) {
                            if (scanning) CenteredMessage("Finding places…", "This can take a moment the first time.")
                            else CenteredMessage("No places yet", "Photos taken with location turned on will show up here.", art = EmptyArt.Places)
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
                GlassIconButton(R.drawable.rounded_arrow_back_ios_24, "Back", dark, onBack)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(section.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        plural(albums.size, when (section) { CollectionSection.Collections -> "collection"; CollectionSection.Places -> "place"; CollectionSection.Albums -> "album" }),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    )
                }
                if (isCollections) GlassIconButton(R.drawable.rounded_add_24, "New collection", dark, { showCreate = true })
            }
        }
    }
}

// ───────────────────────────── Guest card ─────────────────────────────

/** Shown instead of the sync summary when browsing without an account. Friendly, never blocking. */
@Composable
internal fun GuestSearchCard(
    onLogin: () -> Unit,
    onSignUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, colors.onBackground.copy(0.1f), RoundedCornerShape(16.dp))
            .background(colors.surfaceVariant)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(colors.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.rounded_search_24), null, Modifier.size(20.dp), tint = colors.primary)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Find photos by what's in them",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Create a free account to find photos by describing them. " +
                            "Try “beach at sunset” or “birthday cake”.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.align(Alignment.End),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onLogin) { Text("I have an account") }
            Button(onClick = onSignUp, shape = CircleShape) { Text("Get started") }
        }
    }
}

// ───────────────────────────── Hero summary ─────────────────────────────
@Composable
internal fun SummaryCard(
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
                        uploading -> "Getting ready: ${state.upload.done + state.upload.failed} of ${state.upload.total}"
                        state.shareablePhotos == 0 -> "No photos to add yet"
                        state.pendingPhotos == 0 -> "All photos are searchable"
                        else -> "%,d of %,d searchable".format(state.syncedPhotos, state.shareablePhotos)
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
                        painterResource(R.drawable.rounded_vaku_search_24), null,
                        Modifier.size(16.dp), tint = colors.primary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (locked) "Checking…" else "Add %,d".format(state.uploadablePhotos),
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
                    "Checking which photos are ready…",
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
internal fun UploadQueueCard(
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
        Text("Vaku Search queue", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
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
                                        JobStatus.Running -> "Getting ready: $processed of ${job.total}"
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
private fun CollectionStackCard(album: AlbumUi, onLongClick: () -> Unit = {}, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .width(112.dp)
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box(Modifier.padding(top = 10.dp).fillMaxWidth().aspectRatio(1f)) {
            StackLayer(scale = 0.86f, lift = 14.dp, alpha = 0.10f, shape = shape)
            StackLayer(scale = 0.93f, lift = 7.dp, alpha = 0.18f, shape = shape)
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
        Spacer(Modifier.height(6.dp))
        Text(album.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            plural(album.count, "photo"),
            style = MaterialTheme.typography.labelSmall,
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
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.width(112.dp).clip(shape).clickable(onClick = onClick)) {
        Box(
            Modifier
                .padding(top = 10.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), shape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(painterResource(R.drawable.rounded_add_24), null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(2.dp))
                Text("New", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

// ───────────────────────────── Pinned + long-press menu ─────────────────────────────

/** Everything the long-press menu (and the album screen's ⋮ menu) can do. */
internal class AlbumActions(
    val onTogglePin: (AlbumUi) -> Unit,
    val onChangeCover: (AlbumUi) -> Unit,
    val onAddPhotos: (AlbumUi) -> Unit,
    val onRename: (AlbumUi) -> Unit,
    val onDelete: (AlbumUi) -> Unit,
)

/**
 * Wraps a card so a long press opens its menu. Hidden / Recently Deleted have no menu.
 * A PINNED item only offers "Unpin"; anything else offers the full list.
 */
@Composable
private fun WithAlbumMenu(
    album: AlbumUi,
    actions: AlbumActions,
    content: @Composable (onLongClick: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        content { if (album.pinnable) open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (album.pinned) {
                DropdownMenuItem(text = { Text("Unpin") }, onClick = { open = false; actions.onTogglePin(album) })
            } else {
                if (album.count > 0) {
                    DropdownMenuItem(text = { Text("Change cover") }, onClick = { open = false; actions.onChangeCover(album) })
                }
                if (album.isCustom) {
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { open = false; actions.onRename(album) })
                    DropdownMenuItem(text = { Text("Add photos") }, onClick = { open = false; actions.onAddPhotos(album) })
                    DropdownMenuItem(
                        text = { Text("Delete album", color = MaterialTheme.colorScheme.error) },
                        onClick = { open = false; actions.onDelete(album) },
                    )
                }
                DropdownMenuItem(text = { Text("Pin ${album.kindLabel}") }, onClick = { open = false; actions.onTogglePin(album) })
            }
        }
    }
}

/** A pinned album, collection or smart list: cover photo (or its icon when it has none yet) with name and count. */
@Composable
private fun PinnedCard(album: AlbumUi, onLongClick: () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val u = album.utility
    Box(
        Modifier
            .width(112.dp)
            .aspectRatio(1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        if (album.cover != null) {
            MediaThumbnail(album.cover, Modifier.fillMaxSize())
        } else if (u != null) {
            // No photo yet (e.g. an empty Favorites): show the list's own colour and icon
            Box(Modifier.matchParentSize().background(u.accent().copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(painterResource(u.icon()), null, Modifier.size(34.dp), tint = u.accent())
            }
        }
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))),
        )
        Icon(
            painterResource(R.drawable.rounded_push_pin_24), null,
            Modifier.align(Alignment.TopStart).padding(8.dp).size(15.dp),
            tint = Color.White.copy(alpha = 0.9f),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            Text(album.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("%,d".format(album.count), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
        }
    }
}

// ───────────────────────────── Places ─────────────────────────────

/** A place: cover photo with the place name and count on top. Smaller than an album tile so several fit on screen. */
@Composable
private fun PlaceCard(album: AlbumUi, showPin: Boolean = true, onLongClick: () -> Unit = {}, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .width(112.dp)
            .aspectRatio(1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        album.cover?.let { MediaThumbnail(it, Modifier.fillMaxSize()) }
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))),
        )
        if (showPin) Icon(
            painterResource(R.drawable.rounded_location_on_24), null,
            Modifier.align(Alignment.TopStart).padding(8.dp).size(16.dp),
            tint = Color.White.copy(alpha = 0.9f),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            Text(album.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("%,d".format(album.count), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
        }
    }
}

/** Android 10+ hides GPS from apps unless the person allows it. */
@Composable
private fun AllowLocationCard(onAllow: () -> Unit) {
    Surface(
        onClick = onAllow,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.rounded_location_on_24), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Show photos by place", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "Allow Vaku to read where your photos were taken. This stays on your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("Allow", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

// ───────────────────────────── Album tile ─────────────────────────────

/** Photo-first tile: name and count sit on the cover, a glass pill shows and toggles whether it's included. */
@Composable
internal fun AlbumTile(
    album: AlbumUi,
    selecting: Boolean,
    selected: Boolean,
    showSyncUi: Boolean,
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

        if (showSyncUi && !album.included) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.5f)))

        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.68f))),
        )

        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Text(album.name, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1)
            Text("%,d".format(album.count), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
        }

        if (showSyncUi && album.included && album.pendingCount > 0) {
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .clip(CircleShape)
                    .background(Mint)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.rounded_vaku_search_24), null, Modifier.size(12.dp), tint = OnNavyButtonText)
                Spacer(Modifier.width(4.dp))
                Text("%,d".format(album.pendingCount), style = MaterialTheme.typography.labelSmall, color = OnNavyButtonText)
            }
        }

        if (selecting) {
            SelectionBadge(selected, Modifier.align(Alignment.TopStart).padding(10.dp))
        } else if (showSyncUi) {
            IncludeToggle(
                included = album.included,
                onToggle = { onToggleVisible(!album.included) },
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
            )
        }
    }
}

@Composable
internal fun IncludeToggle(included: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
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
    Utility.AddedToVaku -> Mint
    Utility.NotUploaded -> Amber
    Utility.Map -> Mint
    Utility.Hidden, Utility.RecentlyDeleted -> Color.Gray
}

@Composable
private fun SmartTile(album: AlbumUi, onLongClick: () -> Unit = {}, onClick: () -> Unit) {
    val u = album.utility ?: return
    val shape = RoundedCornerShape(22.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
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
                // Long names ("Recently Viewed", "Recently Shared") wrap to a second line instead of being cut off
                Text(
                    u.title,
                    style = MaterialTheme.typography.labelLarge.copy(lineHeight = 17.sp),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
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
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().clip(shape),
    ) {
        Column {
            items.forEachIndexed { i, album ->
                val u = album.utility ?: return@forEachIndexed
                val lockTaps = remember { mutableIntStateOf(0) }   // the Hidden row's lock swings open on tap
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (u == Utility.Hidden) lockTaps.intValue++
                            onOpen(album.id)
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(u.icon()), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(14.dp))
                    Text(u.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (u == Utility.Hidden) {
                        ChangeAnimatedIcon(
                            avd = R.drawable.avd_lock,
                            trigger = lockTaps.intValue,
                            contentDescription = "Locked",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Icon(
                            painterResource(R.drawable.rounded_arrow_back_ios_24), null,
                            Modifier.size(16.dp).graphicsLayer { rotationZ = 180f },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
    Utility.AddedToVaku, Utility.NotUploaded -> R.drawable.rounded_vaku_search_24
    Utility.Map -> R.drawable.rounded_map_24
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
    Utility.AddedToVaku -> "Photos you have added to Vaku Search."
    Utility.NotUploaded -> "Photos you can still add to Vaku Search."
    Utility.Map -> "Your photos on a map, grouped by where they were taken."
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
    listState: LazyListState,
    bottomInset: Dp,
    isSignedIn: Boolean,
    detail: AlbumDetailUi,
    collections: List<AlbumUi>,
    onBack: () -> Unit,
    onViewed: (Long) -> Unit,
    onToggleFavorite: (Long, Boolean) -> Unit,
    onTrash: (Set<Long>) -> Unit,
    onTogglePhoto: (Long) -> Unit,
    onSelectAll: (List<Long>) -> Unit,
    onSetSelection: (Set<Long>) -> Unit,
    onClear: () -> Unit,
    onHide: (Set<Long>) -> Unit,
    onUnhide: (Set<Long>) -> Unit,
    onAddToCollection: (AlbumUi, Set<Long>) -> Unit,
    onCreateCollectionWith: (String, Set<Long>) -> Unit,
    onRemoveFromCollection: (Set<Long>) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onChangeCover: () -> Unit,
    onAddPhotos: () -> Unit,
    onTogglePin: () -> Unit,
    onShare: (Set<Long>) -> Unit,
    onRecover: (Set<Long>) -> Unit,
    onDeleteForever: (Set<Long>) -> Unit,
    onUnfavorite: (Set<Long>) -> Unit,
) {
    val album = detail.album
    val inHiddenAlbum = album.isHiddenAlbum
    val isCustom = album.isCustom
    val selecting = detail.selectedIds.isNotEmpty()
    // Uploading lives on its own screen now: every list here is a plain gallery
    val canSelect = true
    val utility = album.utility
    val inTrash = album.isTrash
    val inFavorites = utility == Utility.Favorites
    HideBottomBarWhile(selecting)   // the selection bar takes the tab bar's place
    val menuContext = androidx.compose.ui.platform.LocalContext.current
    // Lives as long as the album page, so it survives the selection (and its menu) being cleared
    val metadata = com.example.vaku.feature.metadata.rememberMetadataEditor(
        onMessage = { android.widget.Toast.makeText(menuContext, it, android.widget.Toast.LENGTH_SHORT).show() },
    )

    var showPicker by remember { mutableStateOf(false) }
    var pickerIds by remember { mutableStateOf<Set<Long>?>(null) }   // set when the picker was opened from the viewer
    var viewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var showNew by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    // Hide asks first, with the same dialog as Home
    var confirm by remember { mutableStateOf<Pair<DetailAction, Set<Long>>?>(null) }

    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }

    confirm?.let { (action, ids) ->
        val what = plural(ids.size, "photo")
        val close = { confirm = null }
        when (action) {
            DetailAction.Hide -> ConfirmDialog(
                iconRes = R.drawable.rounded_visibility_off_24,
                title = "Hide $what?",
                message = if (isSignedIn) "They will disappear from your gallery and search, and won't be added to Vaku Search."
                else "They will disappear from your gallery.",
                note = "To unhide them later, open Collections → Hidden (you'll unlock it with your fingerprint, face or screen lock), select them and tap Unhide.",
                confirmLabel = "Hide",
                destructive = true,
                onConfirm = { close(); onHide(ids) },
                onDismiss = close,
            )
            DetailAction.Delete -> ConfirmDialog(
                iconRes = R.drawable.rounded_delete_24,
                title = "Delete $what?",
                message = "They will move to Recently Deleted. You can recover them for $TRASH_RETENTION_DAYS days.",
                confirmLabel = "Delete",
                destructive = true,
                onConfirm = { close(); onTrash(ids) },
                onDismiss = close,
            )
        }
    }

    if (showPicker) {
        AddToCollectionDialog(
            collections = collections.map { CustomCollection(it.id, it.name) },
            onPick = { c ->
                showPicker = false
                val ids = pickerIds ?: detail.selectedIds
                pickerIds = null
                collections.firstOrNull { it.id == c.id }?.let { onAddToCollection(it, ids) }
            },
            onNew = { showPicker = false; showNew = true },
            onDismiss = { showPicker = false; pickerIds = null },
        )
    }
    if (showNew) {
        NameDialog(
            title = "New collection",
            confirmLabel = "Create",
            onDismiss = { showNew = false; pickerIds = null },
            onConfirm = { onCreateCollectionWith(it, pickerIds ?: detail.selectedIds); pickerIds = null; showNew = false },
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
        ConfirmDialog(
            iconRes = R.drawable.rounded_delete_24,
            title = "Delete “${album.name}”?",
            message = "Only the collection is removed. Your photos stay where they are.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = { showDelete = false; onDelete() },
            onDismiss = { showDelete = false },
        )
    }

    Box(Modifier.fillMaxSize()) {
        // Photos run edge to edge and scroll under the floating header, like the Home gallery
        HazeBackdrop(hazeState, dark) {
            // iOS / Google Photos style: photos are packed into blocks of 1, 2 or 3 per row (one big photo
            // beside two stacked ones in the mosaic block). Every block is exactly as wide as the screen, so
            // the start AND the end of every row line up.
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val gap = 2.dp
                val blocks = remember(detail.photos, maxWidth, album.id) {
                    buildPhotoBlocks(detail.photos, maxWidth.value, gap.value, seed = album.id)
                }
                val orderedIds = remember(detail.photos) { detail.photos.map { it.id } }
                val dragBounds = rememberDragSelectBounds()
                val cell: @Composable (MediaImage, Modifier) -> Unit = { photo, cellModifier ->
                    key(photo.id) {
                        PhotoCell(
                            // registers where this photo is on screen, so a finger sweeping over the mosaic can find it
                            modifier = cellModifier.dragSelectCell(dragBounds, photo.id),
                            photo = photo,
                            aspectRatio = photo.aspectRatio,
                            selected = photo.id in detail.selectedIds,
                            selecting = selecting,
                            uploaded = false,
                            uploading = false,
                            enabled = true,
                            daysLeft = detail.trashedAt[photo.id]?.let(::daysLeft),
                            // Tap / long-press / sweep are handled by the list's listDragSelect (like any gallery:
                            // tap opens the photo, press-and-hold starts selecting, then glide over others).
                            // These two callbacks are only here for accessibility.
                            onClick = {
                                if (selecting || inTrash) onTogglePhoto(photo.id)
                                else viewerIndex = detail.photos.indexOfFirst { it.id == photo.id }.takeIf { it >= 0 }
                            },
                            onLongClick = { onTogglePhoto(photo.id) },
                        )
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().listDragSelect(
                        listState = listState,
                        bounds = dragBounds,
                        orderedIds = orderedIds,
                        isSelectable = { true },
                        selection = { detail.selectedIds },
                        onSelectionChange = onSetSelection,
                        onTap = { id ->
                            if (selecting || inTrash) onTogglePhoto(id)
                            else viewerIndex = detail.photos.indexOfFirst { it.id == id }.takeIf { it >= 0 }
                        },
                        selecting = { detail.selectedIds.isNotEmpty() },
                        topInset = headerHeight,
                    ),
                    contentPadding = PaddingValues(top = headerHeight, bottom = bottomInset + if (selecting) 130.dp else 24.dp),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    item(key = "info") {
                        // A plain device album has nothing to say to a guest (the card is only the include switch)
                        val plainAlbum = !inHiddenAlbum && !inTrash && !isCustom && !album.isPlace && utility == null
                        if (!plainAlbum) Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            InfoCard(
                                isSignedIn = isSignedIn,
                                album = album,
                                utility = utility,
                                inHiddenAlbum = inHiddenAlbum,
                                inTrash = inTrash,
                                isCustom = isCustom,
                                onToggleAlbum = {},
                            )
                        }
                    }

                    if (detail.photos.isEmpty()) {
                        item(key = "empty") {
                            Box(Modifier.fillMaxWidth().height(320.dp)) {
                                when {
                                    inHiddenAlbum -> CenteredMessage("Nothing hidden yet", "Photos you hide move here, and stay private.", art = EmptyArt.Hidden)
                                    inTrash -> CenteredMessage("Nothing here", "Photos you delete stay here for $TRASH_RETENTION_DAYS days.", art = EmptyArt.Trash)
                                    utility != null -> CenteredMessage("Nothing here yet", "No photos in ${utility.title} yet.", art = EmptyArt.Photos)
                                    isCustom -> CenteredMessage(
                                        "Empty collection",
                                        "Add photos from your albums, or select photos in an album and choose Add.",
                                        actionLabel = "Add photos",
                                        onAction = onAddPhotos,
                                        art = EmptyArt.Collection,
                                    )
                                    else -> CenteredMessage("No photos here", "Everything in this album is in Hidden.")
                                }
                            }
                        }
                    } else {
                        items(blocks, key = { it.photos.first().id }, contentType = { it::class }) { block ->
                            when (block) {
                                is RowBlock -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                    block.photos.forEach { photo ->
                                        // widths follow the aspect ratios, so all photos in the row share one height
                                        cell(
                                            photo,
                                            if (block.fill) Modifier.weight(photo.aspectRatio) else Modifier.fillMaxWidth(0.5f),
                                        )
                                    }
                                }

                                is MosaicBlock -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                    val big = block.photos[0]
                                    val bigCell: @Composable () -> Unit = { cell(big, Modifier.weight(block.bigWeight)) }
                                    val smallColumn: @Composable () -> Unit = {
                                        Column(Modifier.weight(block.smallWeight), verticalArrangement = Arrangement.spacedBy(gap)) {
                                            cell(block.photos[1], Modifier.fillMaxWidth())
                                            cell(block.photos[2], Modifier.fillMaxWidth())
                                        }
                                    }
                                    if (block.bigOnLeft) { bigCell(); smallColumn() } else { smallColumn(); bigCell() }
                                }
                            }
                        }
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
                        plural(album.count, "photo"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    )
                }
                if (canSelect && detail.photos.isNotEmpty()) {
                    val allSelected = selecting && detail.selectedIds.size == detail.photos.size
                    GlassPill(dark, onClick = { if (allSelected) onClear() else onSelectAll(detail.photos.map { it.id }) }) {
                        Text(if (allSelected) "Clear" else "Select all", style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (selecting && !inHiddenAlbum && !inTrash) {
                    Spacer(Modifier.width(8.dp))
                    val chosen = remember(detail.photos, detail.selectedIds) { detail.photos.filter { it.id in detail.selectedIds } }
                    SelectionMenu(
                        photos = chosen,
                        metadata = metadata,
                        isDark = dark,
                        onMessage = { android.widget.Toast.makeText(menuContext, it, android.widget.Toast.LENGTH_SHORT).show() },
                        onAddTo = { showPicker = true },
                        onHide = { confirm = DetailAction.Hide to detail.selectedIds },
                        onMetadataDone = onClear,
                        extra = { close ->
                            if (isCustom) DropdownMenuItem(
                                text = { Text("Remove from collection") },
                                onClick = { close(); onRemoveFromCollection(detail.selectedIds) },
                            )
                            if (inFavorites) DropdownMenuItem(
                                text = { Text("Unfavorite") },
                                onClick = { close(); onUnfavorite(detail.selectedIds) },
                            )
                        },
                    )
                }
                if (album.pinnable && !selecting) {
                    Spacer(Modifier.width(8.dp))
                    Box {
                        GlassIconButton(R.drawable.rounded_more_vert_24, "More", dark, { menuOpen = true })
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (album.pinned) {
                                // same rule as the long-press menu: a pinned item only offers Unpin
                                DropdownMenuItem(text = { Text("Unpin") }, onClick = { menuOpen = false; onTogglePin() })
                            } else {
                                if (album.count > 0) {
                                    DropdownMenuItem(text = { Text("Change cover") }, onClick = { menuOpen = false; onChangeCover() })
                                }
                                if (isCustom) {
                                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menuOpen = false; showRename = true })
                                    DropdownMenuItem(text = { Text("Add photos") }, onClick = { menuOpen = false; onAddPhotos() })
                                    DropdownMenuItem(
                                        text = { Text("Delete album", color = MaterialTheme.colorScheme.error) },
                                        onClick = { menuOpen = false; showDelete = true },
                                    )
                                }
                                DropdownMenuItem(text = { Text("Pin ${album.kindLabel}") }, onClick = { menuOpen = false; onTogglePin() })
                            }
                        }
                    }
                }
            }
        }

        // Replaces the tab bar:  [Share]  [✕ N selected]  [Delete]
        val colors = MaterialTheme.colorScheme
        val ids = detail.selectedIds
        SelectionBottomBar(
            hazeState = hazeState,
            visible = selecting,
            isDark = dark,
            bottomInset = bottomInset,
            count = ids.size,
            onClear = onClear,
            modifier = Modifier.align(Alignment.BottomCenter),
            leading = {
                when {
                    inHiddenAlbum -> BarCircle(R.drawable.rounded_visibility_24, "Unhide", colors.onSurface, hazeState, dark) { onUnhide(ids) }
                    inTrash -> BarCircle(R.drawable.ic_restore_24, "Recover", colors.onSurface, hazeState, dark) { onRecover(ids) }
                    else -> BarCircle(R.drawable.rounded_share_24, "Share", colors.onSurface, hazeState, dark) { onShare(ids) }
                }
            },
            trailing = when {
                inHiddenAlbum -> null
                inTrash -> ({ BarCircle(R.drawable.rounded_delete_24, "Delete forever", colors.error, hazeState, dark) { onDeleteForever(ids) } })
                else -> ({ BarCircle(R.drawable.rounded_delete_24, "Delete", colors.error, hazeState, dark) { confirm = DetailAction.Delete to ids } })
            },
        )
    }

    viewerIndex?.let { index ->
        PhotoViewer(
            photos = detail.photos,
            startIndex = index,
            onDismiss = { viewerIndex = null },
            favoriteIds = detail.favoriteIds,
            onViewed = { onViewed(it.id) },
            onToggleFavorite = { photo -> onToggleFavorite(photo.id, photo.id !in detail.favoriteIds) },
            onShare = { photo -> onShare(setOf(photo.id)) },
            onAddToCollection = { photo -> pickerIds = setOf(photo.id); showPicker = true },
            // A hidden photo deleted from here would land in Recently Deleted, which is NOT behind the unlock
            onDelete = if (inHiddenAlbum || inTrash) null else { photo -> onTrash(setOf(photo.id)) },
            onHide = if (inHiddenAlbum || inTrash) null else { photo -> onHide(setOf(photo.id)) },
            secure = inHiddenAlbum,
        )
    }
}

/** A full-width piece of the gallery: 1–3 photos laid out so the block is exactly the screen width. */
private sealed interface PhotoBlock { val photos: List<MediaImage> }

/** 1, 2 or 3 photos side by side. [fill] = stretch to the full width (false: a lone portrait, half width). */
private class RowBlock(override val photos: List<MediaImage>, val fill: Boolean = true) : PhotoBlock

/** One big photo plus two stacked ones. Weights are in dp and add up to the width minus the gap. */
private class MosaicBlock(
    override val photos: List<MediaImage>,   // [big, small top, small bottom]
    val bigOnLeft: Boolean,
    val bigWeight: Float,
    val smallWeight: Float,
) : PhotoBlock

private enum class BlockKind(val weight: Int) {
    MosaicLeft(2), MosaicRight(2), Triple(3), Pair(2), Single(1)
}

/** Random next block type, never the same as the previous one (so there are no two mosaics or two singles in a row). */
private fun nextKind(random: Random, previous: BlockKind?): BlockKind {
    val pool = BlockKind.entries.filter { it != previous }
    var roll = random.nextInt(pool.sumOf { it.weight })
    for (kind in pool) {
        roll -= kind.weight
        if (roll < 0) return kind
    }
    return pool.last()
}

/** Height of a row of [photos] that is scaled to fill [widthDp]. */
private fun rowHeight(photos: List<MediaImage>, widthDp: Float, gapDp: Float): Float =
    (widthDp - gapDp * (photos.size - 1)) / photos.sumOf { it.aspectRatio.toDouble() }.toFloat()

private fun mosaicOrNull(p: List<MediaImage>, left: Boolean, widthDp: Float, gapDp: Float): MosaicBlock? {
    if (p.size < 3) return null
    val ar = p[0].aspectRatio
    val s = 1f / p[1].aspectRatio + 1f / p[2].aspectRatio          // stacked heights per unit of width
    // big.height == smallColumn.height  and  big.width + gap + smallColumn.width == screen width
    val small = (widthDp - gapDp - ar * gapDp) / (ar * s + 1f)
    val total = small * s + gapDp
    if (total !in (widthDp * 0.5f)..(widthDp * 1.3f)) return null   // too flat or too tall: use a plain row
    return MosaicBlock(p, left, bigWeight = ar * total, smallWeight = small)
}

private fun rowOrNull(p: List<MediaImage>, widthDp: Float, gapDp: Float, min: Float, max: Float): RowBlock? {
    val h = rowHeight(p, widthDp, gapDp)
    return if (h in (widthDp * min)..(widthDp * max)) RowBlock(p) else null
}

/**
 * Packs photos (in their given order) into blocks of at most 3 photos, in a random but repeatable order of block types.
 * A kind that wouldn't look good for the photos at hand (e.g. three panoramas in one row) falls back
 * to a smaller one.
 */
private fun buildPhotoBlocks(photos: List<MediaImage>, widthDp: Float, gapDp: Float, seed: Long): List<PhotoBlock> {
    val blocks = ArrayList<PhotoBlock>()
    // Seeded, so the "random" order is the same every time this album is shown (no reshuffle while scrolling)
    val random = Random(seed)
    var previous: BlockKind? = null
    var i = 0
    while (i < photos.size) {
        val left = photos.size - i
        val kind = nextKind(random, previous)
        previous = kind
        fun take(n: Int) = photos.subList(i, i + n)

        val block: PhotoBlock = when {
            kind == BlockKind.Single && photos[i].aspectRatio >= 1.2f -> RowBlock(take(1))
            else -> {
                var b: PhotoBlock? = null
                if (b == null && left >= 3 && (kind == BlockKind.MosaicLeft || kind == BlockKind.MosaicRight))
                    b = mosaicOrNull(take(3), kind == BlockKind.MosaicLeft, widthDp, gapDp)
                if (b == null && left >= 3 && kind != BlockKind.Pair && kind != BlockKind.Single)
                    b = rowOrNull(take(3), widthDp, gapDp, 0.2f, 0.8f)
                if (b == null && left >= 2)
                    b = rowOrNull(take(2), widthDp, gapDp, 0.2f, 1.1f)
                // last lonely photo: landscape goes full width, anything else stays at half width
                b ?: RowBlock(take(1), fill = photos[i].aspectRatio >= 1.2f)
            }
        }
        i += block.photos.size
        blocks += block
    }
    return blocks
}

private enum class DetailAction { Hide, Delete }

@Composable
private fun InfoCard(
    isSignedIn: Boolean,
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
            body = if (isSignedIn) "These photos are never added to search or shown in your gallery. Locked with your fingerprint, face or screen lock."
            else "These photos stay private and don't show in your gallery. Locked with your fingerprint, face or screen lock."
        }
        inTrash -> {
            iconRes = R.drawable.rounded_delete_24
            title = "Kept for $TRASH_RETENTION_DAYS days"
            body = if (isSignedIn) "Recover photos or delete them for good. Deleted photos are never added to Vaku Search."
            else "Recover photos or delete them for good."
        }
        utility != null -> {
            iconRes = utility.icon()
            title = "Smart list"
            body = utility.blurb()
        }
        album.isPlace -> {
            iconRes = R.drawable.rounded_location_on_24
            title = "Place"
            body = "Photos taken around here, found from the location saved in each photo."
        }
        isCustom -> {
            iconRes = null
            title = "Your collection"
            body = "Photos stay in their original albums. Removing one here doesn't delete it."
        }
        else -> {
            iconRes = null
            title = if (album.included) "Album is included" else "Album is not included"
            body = if (album.included) "Turn off to keep this album out of Vaku" else "Turn on to add and manage its photos"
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
    modifier: Modifier = Modifier,
    aspectRatio: Float = 1f,
    selected: Boolean,
    selecting: Boolean,
    uploaded: Boolean,
    uploading: Boolean,
    enabled: Boolean,
    daysLeft: Int? = null,
    onLongClick: () -> Unit = {},
    onClick: () -> Unit,
) {
    val dim by animateFloatAsState(if (selected) 0.4f else 0f, label = "selectDim")
    Box(
        modifier
            .aspectRatio(aspectRatio)
            .alpha(if (enabled) 1f else 0.4f)
            // Clicks, long-presses and sweeps belong to the list's listDragSelect (a clickable here would swallow the
            // sweep); the semantics are only so TalkBack still offers "click" and "long click".
            .semantics {
                if (enabled) {
                    semanticsOnClick { onClick(); true }
                    semanticsOnLongClick { onLongClick(); true }
                }
            },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Tiles in the album mosaic range from small to full screen width. The system thumbnail cache only holds
            // small bitmaps, so on the big tiles it was stretched and looked blurry. Pick a decode tier from the real
            // tile size instead (big tiles skip the system thumbnail and are decoded from the photo itself).
            val density = LocalDensity.current
            val longestPx = with(density) { maxOf(maxWidth, maxHeight).roundToPx() }
            val tier = when {
                longestPx <= ThumbTier.Small -> ThumbTier.Small
                longestPx <= ThumbTier.Medium -> ThumbTier.Medium
                else -> ThumbTier.Large
            }
            MediaThumbnail(photo.uri, Modifier.fillMaxSize(), photo.name, sizePx = tier, hero = 0.dp)
        }
        // Selected: the photo just dims (no shrinking); the circle in the corner shows the selection
        if (dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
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
                Icon(painterResource(R.drawable.rounded_check_24), "Ready to search", Modifier.size(12.dp), tint = OnNavyButtonText)
            }
        }
        // Fades in / out with selection mode (shared by every tile), instead of popping
        if (selecting || SelectionBadges.fading) SelectionBadge(selected, Modifier.align(Alignment.TopStart).padding(6.dp), shared = true)
    }
}