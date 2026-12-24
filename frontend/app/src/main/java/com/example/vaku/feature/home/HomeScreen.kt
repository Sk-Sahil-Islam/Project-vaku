package com.example.vaku.feature.home

import com.example.vaku.ui.theme.progressColors
import com.example.vaku.data.repository.TagLoad
import com.example.vaku.ui.components.NoTagsDialog
import com.example.vaku.ui.components.TagsLoadingDialog
import com.example.vaku.ui.components.TagsOffDialog
import com.example.vaku.ui.components.SelectionDim
import com.example.vaku.ui.components.HazeBackdrop
import com.example.vaku.core.util.plural
import com.example.vaku.ui.components.rememberNotifier
import com.example.vaku.ui.theme.StarGold
import com.example.vaku.ui.theme.SuccessLight
import androidx.compose.animation.core.VisibilityThreshold
import com.example.vaku.ui.components.rememberReduceMotion
import com.example.vaku.ui.components.Motion
import com.example.vaku.feature.viewer.HeroRegistry
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.boundsInWindow
import com.example.vaku.ui.components.SearchMorph
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import com.example.vaku.ui.components.SparkBurst
import com.example.vaku.ui.components.DrawnCheck
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.heightIn
import com.example.vaku.ui.components.VakuSnackbarHost
import android.app.Activity
import com.example.vaku.ui.components.blockTouchesBehind
import androidx.activity.compose.BackHandler
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.example.vaku.ui.selection.SelectionBadges
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.feature.metadata.rememberMetadataEditor
import com.example.vaku.feature.metadata.RemoveMetadataDialog
import com.example.vaku.domain.model.StripOptions
import com.example.vaku.domain.model.MetaEdit
import com.example.vaku.feature.hashing.IndexProgress
import com.example.vaku.feature.upload.JobStatus
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.model.PhotoSection
import com.example.vaku.feature.upload.UploadJob
import com.example.vaku.ui.components.AddToCollectionDialog
import com.example.vaku.ui.components.CenteredMessage
import com.example.vaku.ui.components.ConfirmDialog
import androidx.compose.runtime.DisposableEffect
import com.example.vaku.core.permissions.findFragmentActivity
import com.example.vaku.ui.selection.BarAction
import com.example.vaku.ui.selection.BarCircle
import com.example.vaku.ui.selection.SelectionActionBar
import com.example.vaku.ui.selection.gridDragSelect
import androidx.compose.ui.semantics.onClick as semanticsOnClick
import androidx.compose.ui.semantics.semantics
import com.example.vaku.ui.selection.SelectionBadge
import com.example.vaku.ui.selection.SelectionBarHeight
import com.example.vaku.ui.components.EmptyArt
import com.example.vaku.ui.selection.HideBottomBarWhile
import com.example.vaku.ui.selection.SelectionBottomBar
import com.example.vaku.ui.selection.SelectionMenu
import com.example.vaku.ui.components.LoadingBox
import com.example.vaku.core.permissions.MediaPermissionGate
import com.example.vaku.ui.components.MediaThumbnail
import com.example.vaku.ui.components.ThumbTier
import com.example.vaku.ui.components.NameDialog
import com.example.vaku.feature.viewer.PhotoViewer
import com.example.vaku.feature.upload.UploadingOverlay
import com.example.vaku.ui.components.GlassIconButton
import com.example.vaku.ui.components.glass
import com.example.vaku.core.util.sectionTitle
import com.example.vaku.core.util.startOfDay
import com.example.vaku.ui.components.hazeGlass
import com.example.vaku.ui.selection.rememberMediaTrasher
import com.example.vaku.ui.selection.sharePhotos
import com.example.vaku.ui.selection.systemTrashAvailable
import com.example.vaku.feature.collections.TRASH_RETENTION_DAYS
import com.example.vaku.ui.theme.AccentGradient
import com.example.vaku.ui.theme.Mint
import com.example.vaku.ui.components.hazeHeaderBlur
import com.example.vaku.ui.components.rememberHeaderBlurStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowInsetsControllerCompat
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.SuccessResult
import com.example.vaku.ui.components.thumbnailRequest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collectLatest
import com.example.vaku.ui.components.prefetchThumbnails
import com.example.vaku.ui.components.touchThumbnails
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import com.example.vaku.feature.search.CheckLabel
import com.example.vaku.feature.search.CheckPhase
import com.example.vaku.feature.search.CheckingDots
import com.example.vaku.feature.search.SearchChecking
import com.example.vaku.feature.search.checkRing
import com.example.vaku.feature.search.countText
import com.example.vaku.feature.search.label
import com.example.vaku.feature.search.rememberCheckUi

/** True once the photo grid has played its first-load wave, so it never plays again while the app is open. */
private object GridIntro {
    var played = false
}

private fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun smoothStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private const val LOCKED_MESSAGE = "Still checking your photos. Try again in a moment."

/**
 * Expanded header below the status bar: 6dp top padding + 98dp content + 14dp bottom padding (see MorphingHeader).
 * If you change those numbers in the header, change this too.
 */
private val ExpandedHeaderContentHeight = 6.dp + 98.dp + 14.dp

/** Actions from the selection bar that need a confirmation first. */
private enum class SelectionAction { Upload, Delete, Strip }

// ───────────────────────────── Screen ─────────────────────────────

@Composable
fun HomeScreen(
    hazeState: HazeState, // shared with MainActivity so the bottom bar blurs the same content
    dark: Boolean, // the in-app switch, not the system theme
    isSignedIn: Boolean, // guests get a plain gallery: no upload controls
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Set when a calendar day with several photos is opened: the viewer then shows only that day's photos
    var dayPhotoIds by remember { mutableStateOf<Set<Long>?>(null) }
    LaunchedEffect(state.viewerIndex) { if (state.viewerIndex == null) dayPhotoIds = null }
    val context = LocalContext.current

    // Leaving this tab (not just rotating the phone): start fresh next time. No stale selection, open album or viewer.
    DisposableEffect(Unit) {
        onDispose {
            if (context.findFragmentActivity()?.isChangingConfigurations != true) viewModel.resetScreen()
        }
    }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // Hashing / server check running: uploading is locked
    val locked = state.uploadLocked
    // Queued or uploading right now (any job)
    val inFlight = state.upload.inFlightIds

    var pickerIds by remember { mutableStateOf<Set<Long>?>(null) }
    var newCollectionIds by remember { mutableStateOf<Set<Long>?>(null) }
    var pendingAction by remember { mutableStateOf<Pair<SelectionAction, Set<Long>>?>(null) }

    // The scroll state of each layout, so the header can react to scrolling (and a layout switch can keep your place)
    val photosGrid = rememberLazyGridState()
    val listState = rememberLazyListState()
    val calendarState = rememberLazyListState()

    // Grid (default) / List / Calendar. Remembered between launches (see HomeViewModel).
    val layout by viewModel.layout.collectAsStateWithLifecycle()

    // Zoom levels beyond the 7-column grid: Days (the grid) -> Months -> Years. Built off the main thread.
    val periods by produceState<PeriodIndex?>(null, state.photos) {
        value = withContext(Dispatchers.Default) { buildPeriods(state.photos) }
    }
    // produceState keeps the previous result while the new one is being built. After a filter change (e.g. Captured
    // by me) that is an index of the OLD list, and drawing the new, shorter list with it crashes with an index out of
    // bounds. So the index is only used once it was built from the list that is on screen now.
    val currentPeriods = remember(periods, state.photos) {
        periods?.takeIf { it.source === state.photos || it.source == state.photos }
    }
    // Calendar layout: every month with its days. Only built while that layout is showing.
    val calendarIndex by produceState<CalendarIndex?>(null, state.photos, layout) {
        value = if (layout == HomeLayout.Calendar) withContext(Dispatchers.Default) { buildCalendar(state.photos) } else null
    }
    val currentCalendar = remember(calendarIndex, state.photos) {
        calendarIndex?.takeIf { it.source === state.photos || it.source == state.photos }
    }
    var zoomMode by rememberSaveable { mutableStateOf(GalleryZoom.Days) }
    // Zoom (Months / Years) belongs to the grid: leaving the grid leaves it, so coming back starts on the photos
    LaunchedEffect(layout) { if (layout != HomeLayout.Grid) zoomMode = GalleryZoom.Days }
    var photoZoomIndex by rememberSaveable { mutableIntStateOf(DefaultZoomIndex) }
    val mode = if (periods == null) GalleryZoom.Days else zoomMode

    // Months / Years are drawn on one canvas (no per-photo composables); they share this thumbnail cache.
    val tileContext = LocalContext.current
    val monthTiles = remember { PeriodTiles.loader(tileContext, MonthThumbPx) }  // process-wide: survives leaving Home
    val yearTiles = remember { PeriodTiles.loader(tileContext, YearThumbPx) }
    var periodAnchor by rememberSaveable { mutableIntStateOf(0) }   // photo the Months / Years view opens on
    // true when zooming IN to Months (from Years): the anchor photo's row opens in the middle of the screen, not under the header
    var centerPeriodAnchor by rememberSaveable { mutableStateOf(false) }
    var periodCollapsed by remember { mutableStateOf(false) }       // header collapse state while in those views

    // A different filter is a different list: start at its top (not on first composition, so rotating keeps the place)
    val filterKey = state.filter.name + state.ratingFilter.sorted() + state.tagFilter.sorted()
    var shownFilter by rememberSaveable { mutableStateOf(filterKey) }
    LaunchedEffect(filterKey) {
        if (shownFilter != filterKey) {
            shownFilter = filterKey
            periodAnchor = 0
            photosGrid.scrollToItem(0)
        }
    }

    // Switching the filter (All photos / Favorites / Captured by me) fades the gallery out, swaps the list while it is
    // invisible, then fades the new one in. The old list is never seen turning into the new one.
    val contentFade = remember { Animatable(1f) }
    val filterJob = remember { arrayOfNulls<Job>(1) }
    fun swapContent(change: () -> Unit) {
        filterJob[0]?.cancel()
        filterJob[0] = scope.launch {
            contentFade.animateTo(0f, tween(160, easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)))
            change()
            withFrameNanos { }     // let the new list compose while nothing is visible
            withFrameNanos { }
            contentFade.animateTo(1f, tween(460, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)))
        }
    }
    fun changeFilter(target: HomeFilter) {
        if (target == state.filter) return
        swapContent { viewModel.setFilter(target) }
    }
    fun clearAllFilters() {
        if (!state.filtersActive) return
        swapContent { viewModel.clearFilters() }
    }

    // Every step is anchored on a photo (the one under the fingers / the one tapped), so the view you land in
    // shows the same photo you were looking at.
    fun zoomOutFromDays(photoIndex: Int) {
        if (periods == null) return
        periodAnchor = photoIndex
        centerPeriodAnchor = false
        zoomMode = GalleryZoom.Months
    }

    fun zoomOutFromMonths(photoIndex: Int) {
        periodAnchor = photoIndex
        centerPeriodAnchor = false
        zoomMode = GalleryZoom.Years
    }

    fun zoomInFromYears(photoIndex: Int) {
        periodAnchor = photoIndex
        centerPeriodAnchor = true
        zoomMode = GalleryZoom.Months
    }

    val inPeriodView = layout == HomeLayout.Grid && mode != GalleryZoom.Days
    // The photo at the top of whichever layout is showing. The header's date follows it, and so does a layout switch.
    fun topPhotoIndex(): Int {
        val first = when (layout) {
            HomeLayout.Grid -> photosGrid.firstVisibleItemIndex
            HomeLayout.List -> listState.firstVisibleItemIndex
            HomeLayout.Calendar ->
                currentCalendar?.months?.getOrNull(calendarState.firstVisibleItemIndex)?.firstPhotoIndex ?: 0
        }
        return first.coerceIn(0, state.photos.lastIndex.coerceAtLeast(0))
    }

    // Switching layout keeps your place: the new layout opens on the photo that was at the top of the old one.
    var layoutAnchor by remember { mutableStateOf<Int?>(null) }

    fun changeLayout(target: HomeLayout) {
        if (target == layout) return
        layoutAnchor = topPhotoIndex()
        viewModel.setLayout(target)
    }
    LaunchedEffect(layout) {
        val anchor = layoutAnchor ?: return@LaunchedEffect
        layoutAnchor = null
        when (layout) {
            HomeLayout.Grid -> photosGrid.requestScrollToItem(anchor)
            HomeLayout.List -> listState.requestScrollToItem(anchor)
            HomeLayout.Calendar -> {
                val index = snapshotFlow { calendarIndex }.first { it != null }!!   // wait until the months are built
                calendarState.requestScrollToItem(index.monthOfPhoto.getOrElse(anchor) { 0 })
            }
        }
    }

    val dateLabel by remember(photosGrid, listState, calendarState, state.photos, mode, layout, currentCalendar) {
        derivedStateOf {
            val photos = state.photos
            // Months / Years views show the plain photo count in the header instead of a date
            if (photos.isEmpty() || (layout == HomeLayout.Grid && mode != GalleryZoom.Days)) {
                ""
            } else if (layout == HomeLayout.Calendar) {
                currentCalendar?.months?.getOrNull(calendarState.firstVisibleItemIndex)?.title ?: ""
            } else {
                sectionTitle(startOfDay(photos[topPhotoIndex()].takenAt))
            }
        }
    }
    // The day of the photo at the top (null when there is no date): comparing two of these tells the pill
    // which way the list moved, so the date can slide the same way. In the calendar it is the month.
    val dateTime by remember(photosGrid, listState, calendarState, state.photos, mode, layout, currentCalendar) {
        derivedStateOf {
            val photos = state.photos
            if (photos.isEmpty() || (layout == HomeLayout.Grid && mode != GalleryZoom.Days)) null
            else if (layout == HomeLayout.Calendar) {
                currentCalendar?.months?.getOrNull(calendarState.firstVisibleItemIndex)?.startMillis
            } else startOfDay(photos[topPhotoIndex()].takenAt)
        }
    }
    val gridCollapsed by remember(photosGrid, listState, calendarState, layout) {
        derivedStateOf {
            when (layout) {
                HomeLayout.Grid -> photosGrid.firstVisibleItemIndex > 0 || photosGrid.firstVisibleItemScrollOffset > 120
                HomeLayout.List -> listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 120
                HomeLayout.Calendar -> calendarState.firstVisibleItemIndex > 0 || calendarState.firstVisibleItemScrollOffset > 120
            }
        }
    }
    val collapsed = if (inPeriodView) periodCollapsed else gridCollapsed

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
    // The screen is drawn edge-to-edge: photos scroll under the status bar too, and the glass header (which blurs them)
    // covers that strip. So the header and the grid both start with the status bar's height.
    val statusBarTop = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    val headerHeight = statusBarTop + ExpandedHeaderContentHeight
    val currentHeaderHeight = with(density) { currentHeaderPx.toDp() }
    val bottomInset = contentPadding.calculateBottomPadding()
    HideBottomBarWhile(state.selecting)   // the selection bar takes the tab bar's place

    /**
     * Opens the 7-column grid on the photo that was tapped, with that photo's ROW in the middle of the area between the
     * header and the bottom bar (not pinned to the top edge, where it is hard to find). Near the very start or end of the
     * gallery the row can't reach the middle, so it sits as far as the grid can scroll, as before.
     */
    fun zoomInFromMonths(photoIndex: Int) {
        val columns = ZoomLevels.last()
        photoZoomIndex = ZoomLevels.lastIndex // the 7-column grid

        // First guess, from the last measured grid, so the very first frame is already right (no jump):
        // a positive offset pushes the row up, so a negative one pulls it down from the top edge.
        val viewport = photosGrid.layoutInfo.viewportSize
        var offset = 0
        if (viewport.width > 0 && viewport.height > 0) {
            val gapPx = with(density) { 1.dp.toPx() }                       // 5+ columns use a 1dp gap
            val tile = (viewport.width - gapPx * (columns - 1)) / columns    // square tiles
            val visibleH = viewport.height - with(density) { (headerHeight + bottomInset).toPx() }
            offset = -((visibleH - tile) / 2f).roundToInt()
        }
        photosGrid.requestScrollToItem(photoIndex, offset)
        zoomMode = GalleryZoom.Days

        // Once the 7-column grid is really on screen, nudge the row exactly onto the middle (does nothing if it is
        // already there, and can't pull the grid past its start or end).
        scope.launch {
            if (state.photos.size <= columns) return@launch
            var tries = 0
            while (tries++ < 20) {
                withFrameNanos { }
                val info = photosGrid.layoutInfo
                if (info.visibleItemsInfo.none { it.column == columns - 1 }) continue   // still the old layout
                val item = info.visibleItemsInfo.firstOrNull { it.index == photoIndex } ?: continue
                val top = info.beforeContentPadding.toFloat()
                val bottom = (info.viewportSize.height - info.afterContentPadding).toFloat()
                val delta = (item.offset.y + top + item.size.height / 2f) - (top + bottom) / 2f
                if (abs(delta) > 1f) photosGrid.scrollBy(delta)
                break
            }
        }
    }

    val notify = rememberNotifier(snackbar)

    // Remove metadata from the selected photos IN PLACE (permission prompt, progress and result message included)
    val metadata = rememberMetadataEditor(onMessage = { notify(it) }, checkRecovery = true)

    // Android 11+: the SYSTEM trash, like the phone's own gallery. Android asks once, keeps the photos 30 days and then
    // deletes them for good by itself. Older phones keep the app-only list (viewModel.trash / restore below).
    var pendingTrash by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pendingUris by remember { mutableStateOf<List<android.net.Uri>>(emptyList()) }
    // Undo: takes the photos back out of the system trash (Android asks for approval again)
    val trashRestorer = rememberMediaTrasher { approved, _ ->
        if (approved) viewModel.refresh()
    }
    val systemTrasher = rememberMediaTrasher { approved, _ ->
        val ids = pendingTrash
        val uris = pendingUris
        pendingTrash = emptySet()
        if (approved && ids.isNotEmpty()) {
            viewModel.onMovedToSystemTrash(ids)
            notify("Moved ${plural(ids.size, "photo")} to Recently Deleted") { trashRestorer(uris, false) }
        }
    }

    fun trash(ids: Set<Long>) {
        if (systemTrashAvailable) {
            pendingTrash = ids
            pendingUris = state.photos.filter { it.id in ids }.map { it.uri }
            systemTrasher(pendingUris, true)
        } else {
            viewModel.trash(ids)
            notify("Moved ${plural(ids.size, "photo")} to Recently Deleted") { viewModel.restore(ids) }
        }
    }

    fun share(ids: Set<Long>) {
        val uris = state.photos.filter { it.id in ids }.map { it.uri }
        if (uris.isEmpty()) return
        context.sharePhotos(uris)
        viewModel.recordShared(ids)
        viewModel.clearSelection()
    }

    fun uploadSelected(ids: Set<Long>) {
        if (!isSignedIn) return
        viewModel.uploadPhotos(ids)
        viewModel.clearSelection()
    }

    fun hide(ids: Set<Long>) {
        viewModel.hidePhotos(ids)
        viewModel.clearSelection()
        notify("Moved ${plural(ids.size, "photo")} to Hidden") { viewModel.unhidePhotos(ids) }
    }

    fun requestUpload(ids: Set<Long>) {
        if (!isSignedIn) return
        if (locked) {
            notify(LOCKED_MESSAGE)
            return
        }
        pendingAction = SelectionAction.Upload to ids
    }

    LaunchedEffect(Unit) { viewModel.uploadEvents.collect { notify(it) } }

    BackHandler(enabled = state.selecting || state.filtersActive) {
        if (state.selecting) viewModel.clearSelection() else clearAllFilters()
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
            SelectionAction.Strip -> RemoveMetadataDialog(
                count = ids.size,
                dark = false,
                onConfirm = {
                    close()
                    val chosen = state.photos.filter { it.id in ids }
                    viewModel.clearSelection()
                    metadata.run(chosen, MetaEdit(strip = StripOptions()))
                },
                onDismiss = close,
            )
            SelectionAction.Upload -> ConfirmDialog(
                iconRes = R.drawable.rounded_vaku_search_24,
                title = "Add $what to Vaku Search?",
                points = listOf(
                    "Find photos by describing them",
                    "Works online; your photos are never saved",
                    "Skips hidden, left-out, added and in-progress photos",
                ),
                confirmLabel = "Add",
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
        }
    }

    // Edge-to-edge: no status bar padding here, so the photos reach the very top of the screen
    Box(modifier.fillMaxSize()) {
        HazeBackdrop(hazeState) {
            MediaPermissionGate(onAccessChanged = viewModel::refresh) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val f = contentFade.value
                            alpha = f
                            val sc = 0.98f + 0.02f * f        // a slight settle while it fades in
                            scaleX = sc
                            scaleY = sc
                            translationY = (1f - f) * 14.dp.toPx()   // and it rises a little into place
                        },
                ) {
                    when {
                        state.isLoading -> Box(Modifier.fillMaxSize().padding(top = headerHeight)) { LoadingBox() }

                        state.photos.isEmpty() -> Box(Modifier.fillMaxSize().padding(top = headerHeight)) {
                            if (state.ratingFilter.isNotEmpty() || state.tagFilter.isNotEmpty()) CenteredMessage(
                                title = "No matching photos",
                                art = EmptyArt.NoResults,
                                body = "No photos match the ratings and tags you picked.",
                                actionLabel = "Clear filters",
                                onAction = { clearAllFilters() },
                            ) else when (state.filter) {
                                HomeFilter.Favorites -> CenteredMessage(
                                    title = "No favorites yet",
                                    art = EmptyArt.Favorites,
                                    body = "Tap the heart on a photo in the viewer to add it here.",
                                    actionLabel = "Show all photos",
                                    onAction = { changeFilter(HomeFilter.All) },
                                )
                                HomeFilter.CapturedByMe -> CenteredMessage(
                                    title = "Nothing captured yet",
                                    art = EmptyArt.Captured,
                                    body = "Photos taken with this phone's camera will show up here.",
                                    actionLabel = "Show all photos",
                                    onAction = { changeFilter(HomeFilter.All) },
                                )
                                HomeFilter.All -> CenteredMessage(
                                    title = "No photos yet",
                                    art = EmptyArt.Photos,
                                    body = "Photos you take or save will show up here.",
                                )
                            }
                        }

                        // Grid / List / Calendar. Only the grid has zoom (Months, Years, pinch); List and Calendar have none.
                        else -> AnimatedContent(
                            targetState = layout,
                            transitionSpec = {
                                // Zoom through: the old layout rushes toward you and blurs away, then the new one settles
                                // in from behind, growing to size. (The blur is drawn below, driven by the same transition.)
                                (fadeIn(tween(320, delayMillis = 200, easing = LinearEasing)) +
                                        scaleIn(tween(460, delayMillis = 200, easing = Motion.Emphasized), initialScale = 0.85f)) togetherWith
                                        (fadeOut(tween(200, easing = LinearEasing)) +
                                                scaleOut(tween(200, easing = Motion.Standard), targetScale = 1.25f))
                            },
                            label = "homeLayout",
                        ) { l ->
                            // Blur follows the enter / exit: sharp when visible, blurred while arriving or leaving.
                            // Android 12+ only (RenderEffect); older phones get the zoom and the fade without the blur.
                            val zoomBlur by transition.animateFloat(
                                label = "zoomBlur",
                                transitionSpec = {
                                    if (targetState == EnterExitState.Visible) tween(400, delayMillis = 200, easing = LinearEasing)
                                    else tween(200, easing = LinearEasing)
                                },
                            ) { state -> if (state == EnterExitState.Visible) 0f else 10f }    // dp
                            Box(
                                Modifier.fillMaxSize().graphicsLayer {
                                    if (zoomBlur > 0.5f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        val px = zoomBlur * this.density
                                        renderEffect = BlurEffect(px, px)
                                    }
                                },
                            ) {
                                when (l) {
                                    HomeLayout.Grid -> AnimatedContent(
                                        targetState = mode,
                                        transitionSpec = {
                                            if (targetState.ordinal > initialState.ordinal) {
                                                // Zooming out: the old view shrinks away, the new (coarser) one settles in
                                                (fadeIn(tween(240)) + scaleIn(tween(300), initialScale = 1.12f)) togetherWith
                                                        (fadeOut(tween(200)) + scaleOut(tween(300), targetScale = 0.88f))
                                            } else {
                                                // Zooming in: the old view grows past the screen, the new (finer) one grows to size
                                                (fadeIn(tween(240)) + scaleIn(tween(300), initialScale = 0.88f)) togetherWith
                                                        (fadeOut(tween(200)) + scaleOut(tween(300), targetScale = 1.12f))
                                            }
                                        },
                                        label = "galleryZoom",
                                    ) { m ->
                                        val p = currentPeriods
                                        when {
                                            m == GalleryZoom.Months && p != null -> PeriodGrid(
                                                photos = state.photos,
                                                groups = p.months,
                                                groupOfPhoto = p.monthOfPhoto,
                                                columns = MonthColumns,
                                                anchorPhoto = periodAnchor,
                                                centerAnchor = centerPeriodAnchor,
                                                loader = monthTiles,
                                                topPadding = headerHeight,
                                                bottomPadding = bottomInset,
                                                onCollapsedChange = { periodCollapsed = it },
                                                onTap = ::zoomInFromMonths,
                                                onZoomIn = ::zoomInFromMonths,
                                                onZoomOut = ::zoomOutFromMonths,
                                            )

                                            m == GalleryZoom.Years && p != null -> PeriodGrid(
                                                photos = state.photos,
                                                groups = p.years,
                                                groupOfPhoto = p.yearOfPhoto,
                                                columns = YearColumns,
                                                anchorPhoto = periodAnchor,
                                                centerAnchor = centerPeriodAnchor,
                                                loader = yearTiles,
                                                topPadding = headerHeight,
                                                bottomPadding = bottomInset,
                                                onCollapsedChange = { periodCollapsed = it },
                                                onTap = ::zoomInFromYears,
                                                onZoomIn = ::zoomInFromYears,
                                                onZoomOut = null,
                                            )

                                            // Months / Years while the index for the new list is still being built (a moment)
                                            m != GalleryZoom.Days -> Box(Modifier.fillMaxSize())

                                            else -> PhotosGrid(
                                                gridState = photosGrid,
                                                topPadding = headerHeight,
                                                bottomPadding = bottomInset,
                                                state = state,
                                                inFlightIds = inFlight,
                                                zoomIndex = photoZoomIndex,
                                                onZoomIndexChange = { photoZoomIndex = it },
                                                canZoomOut = periods != null && !state.selecting,
                                                onZoomOut = ::zoomOutFromDays,
                                                onPhotoClick = viewModel::openViewer,
                                                onToggleSelected = viewModel::toggleSelected,
                                                onSetSelection = viewModel::setSelection,
                                            )
                                        }
                                    }

                                    HomeLayout.List -> PhotosList(
                                        listState = listState,
                                        topPadding = headerHeight,
                                        bottomPadding = bottomInset,
                                        state = state,
                                        inFlightIds = inFlight,
                                        onPhotoClick = viewModel::openViewer,
                                        onToggleSelected = viewModel::toggleSelected,
                                        onSetSelection = viewModel::setSelection,
                                    )

                                    HomeLayout.Calendar -> {
                                        val c = currentCalendar
                                        if (c == null) {
                                            Box(Modifier.fillMaxSize().padding(top = headerHeight)) { LoadingBox() }
                                        } else {
                                            PhotosCalendar(
                                                calendar = c,
                                                listState = calendarState,
                                                topPadding = headerHeight,
                                                bottomPadding = bottomInset,
                                                state = state,
                                                onOpenPhoto = viewModel::openViewer,
                                                onOpenDay = { day ->
                                                    dayPhotoIds = day.indices.mapTo(HashSet()) { state.photos[it].id }
                                                    viewModel.openViewer(day.firstIndex)
                                                },
                                                onSetSelection = viewModel::setSelection,
                                            )
                                        }
                                    }
                                }
                            }   // zoom-through Box
                        }
                    }
                }   // fade Box
            }
        }

        // Siblings of HazeBackdrop, NOT children
        if (!inPeriodView) {
            val scrollMetrics = remember(layout, photosGrid, listState, calendarState) {
                when (layout) {
                    HomeLayout.Grid -> photosGrid.metrics()
                    HomeLayout.List -> listState.metrics()
                    HomeLayout.Calendar -> calendarState.metrics()
                }
            }
            key(layout) {   // a fresh scrollbar per layout, so none of its state carries over
                FastScrollbar(
                    scroll = scrollMetrics,
                    minItems = if (layout == HomeLayout.Calendar) 6 else 40,   // calendar items are months
                    topPadding = currentHeaderHeight,
                    bottomPadding = bottomInset + 8.dp,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
        }

        GalleryHeader(
            hazeState = hazeState,
            filter = state.filter,
            filterTitle = state.filterTitle,
            ratingsEnabled = state.ratingsEnabled,
            ratingFilter = state.ratingFilter,
            ratingCounts = state.ratingCounts,
            onRatingToggle = viewModel::toggleRatingFilter,
            onRatingsSet = viewModel::setRatingFilter,
            allTags = state.allTags,
            tagCounts = state.tagCounts,
            tagFilter = state.tagFilter,
            onTagToggle = viewModel::toggleTagFilter,
            onTagsSet = viewModel::setTagFilter,
            tagsEnabled = state.tagsEnabled,
            hasTags = state.hasTags,
            tagLoad = state.tagLoad,
            onEnableTags = viewModel::enableTags,
            onClearFilters = ::clearAllFilters,
            count = state.photos.size,
            dateLabel = dateLabel,
            dateTime = dateTime,
            progress = collapseProgress,
            isDark = dark,
            onFilterSelected = ::changeFilter,
            layout = layout,
            onLayoutSelected = ::changeLayout,
            onSearchClick = onSearchClick,
            // Photos being checked: the search pill shows a progress ring and the status
            checking = if (isSignedIn && locked && !state.selecting) {
                SearchChecking(state.indexing.done, state.indexing.total, state.indexing.hashing)
            } else null,
            // While selecting, the three-dot menu holds the photo options instead of the filters
            selectionMenu = if (state.selecting) ({ menuSize: Dp ->
                val chosen = remember(state.photos, state.selectedIds) { state.photos.filter { it.id in state.selectedIds } }
                SelectionMenu(
                    photos = chosen,
                    metadata = metadata,
                    isDark = dark,
                    size = menuSize,
                    onMessage = { notify(it) },
                    onAddTo = { pickerIds = state.selectedIds },
                    onHide = { hide(state.selectedIds) },   // no dialog: the snackbar has Undo
                    // Nothing to upload when everything selected is already uploaded (e.g. one photo that is already
                    // up): the option is left out of the menu
                    onUpload = if (isSignedIn && !(state.selectedIds.isNotEmpty() && state.synced.containsAll(state.selectedIds))) {
                        { requestUpload(state.selectedIds) }
                    } else null,
                    uploadEnabled = !locked,
                    onMetadataDone = viewModel::clearSelection,
                )
            }) else null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { currentHeaderPx = it.height },
        )

        HomeSelectionBar(
            hazeState = hazeState,
            visible = state.selecting,
            isDark = dark,
            bottomInset = bottomInset,
            count = state.selectedIds.size,
            onClear = viewModel::clearSelection,
            onShare = { share(state.selectedIds) },
            // Android 11+ asks with its own dialog, so ours is only for older phones
            onDelete = {
                if (systemTrashAvailable) trash(state.selectedIds)
                else pendingAction = SelectionAction.Delete to state.selectedIds
            },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        VakuSnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomInset)
                .padding(16.dp),
        )
    }

    state.viewerIndex?.let { index ->
        val dayIds = dayPhotoIds
        // Matching by id (not position) keeps the day's set right if a photo is deleted while it is open
        val viewerPhotos = remember(state.photos, dayIds) {
            if (dayIds == null) state.photos else state.photos.filter { it.id in dayIds }
        }
        PhotoViewer(
            photos = viewerPhotos,
            startIndex = if (dayIds == null) index else 0,
            filmstrip = dayIds != null,
            onDismiss = {
                dayPhotoIds = null
                viewModel.closeViewer()
            },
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
            // Guests have nothing to upload to, so the viewer simply doesn't show the button
            onUpload = if (isSignedIn) { photo -> viewModel.uploadPhotos(setOf(photo.id)) } else null,
            onDelete = { photo -> trash(setOf(photo.id)) },
            onHide = { photo -> viewModel.hidePhotos(setOf(photo.id)) },
            onUnhide = { photo -> viewModel.unhidePhotos(setOf(photo.id)) },
        )
    }
}

// ───────────────────────────── Header ─────────────────────────────

@Composable
private fun GalleryHeader(
    hazeState: HazeState,
    filter: HomeFilter,
    filterTitle: String?,
    ratingsEnabled: Boolean,
    ratingFilter: Set<Int>,
    ratingCounts: Map<Int, Int>,
    onRatingToggle: (Int) -> Unit,
    onRatingsSet: (Set<Int>) -> Unit,
    allTags: List<String>,
    tagCounts: Map<String, Int>,
    tagFilter: Set<String>,
    onTagToggle: (String) -> Unit,
    onTagsSet: (Set<String>) -> Unit,
    tagsEnabled: Boolean,
    hasTags: Boolean,
    tagLoad: TagLoad,
    onEnableTags: () -> Unit,
    onClearFilters: () -> Unit,
    count: Int,
    dateLabel: String,
    dateTime: Long?,
    progress: Float,
    isDark: Boolean,
    onFilterSelected: (HomeFilter) -> Unit,
    layout: HomeLayout,
    onLayoutSelected: (HomeLayout) -> Unit,
    onSearchClick: () -> Unit,
    checking: SearchChecking? = null,
    selectionMenu: (@Composable (Dp) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val headerBlurStyle = rememberHeaderBlurStyle()

    Box(
        modifier
            .fillMaxWidth()
            // Real blur of whatever scrolls behind the header
            .blockTouchesBehind()
            .hazeHeaderBlur(hazeState, headerBlurStyle),
    ) {
        MorphingHeader(
            progress = progress,
            filter = filter,
            filterTitle = filterTitle,
            ratingsEnabled = ratingsEnabled,
            ratingFilter = ratingFilter,
            ratingCounts = ratingCounts,
            onRatingToggle = onRatingToggle,
            onRatingsSet = onRatingsSet,
            allTags = allTags,
            tagCounts = tagCounts,
            tagFilter = tagFilter,
            onTagToggle = onTagToggle,
            onTagsSet = onTagsSet,
            tagsEnabled = tagsEnabled,
            hasTags = hasTags,
            tagLoad = tagLoad,
            onEnableTags = onEnableTags,
            onClearFilters = onClearFilters,
            count = count,
            dateLabel = dateLabel,
            dateTime = dateTime,
            isDark = isDark,
            onFilterSelected = onFilterSelected,
            layout = layout,
            onLayoutSelected = onLayoutSelected,
            onSearchClick = onSearchClick,
            checking = checking,
            selectionMenu = selectionMenu,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding() // the blur behind this header reaches the top of the screen, status bar included
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp)
                .padding(bottom = lerpF(14f, 8f, progress.coerceIn(0f, 1f)).dp),
        )
    }
}

/** Size of the three-dot button (same in the expanded and the collapsed header). */
private val MenuButtonSize = 40.dp

/** Height of the search bar once the header is collapsed. The menu button grows to the same height. */
private val CollapsedBarHeight = 46.dp

/**
 * One layout for both states. [progress] 0 = expanded (search on top, info pill + menu below),
 * 1 = collapsed (search | menu on one row). Everything is interpolated, so it animates smoothly.
 */
@Composable
private fun MorphingHeader(
    progress: Float,
    filter: HomeFilter,
    filterTitle: String?,
    ratingsEnabled: Boolean,
    ratingFilter: Set<Int>,
    ratingCounts: Map<Int, Int>,
    onRatingToggle: (Int) -> Unit,
    onRatingsSet: (Set<Int>) -> Unit,
    allTags: List<String>,
    tagCounts: Map<String, Int>,
    tagFilter: Set<String>,
    onTagToggle: (String) -> Unit,
    onTagsSet: (Set<String>) -> Unit,
    tagsEnabled: Boolean,
    hasTags: Boolean,
    tagLoad: TagLoad,
    onEnableTags: () -> Unit,
    onClearFilters: () -> Unit,
    count: Int,
    dateLabel: String,
    dateTime: Long?,
    isDark: Boolean,
    onFilterSelected: (HomeFilter) -> Unit,
    layout: HomeLayout,
    onLayoutSelected: (HomeLayout) -> Unit,
    onSearchClick: () -> Unit,
    checking: SearchChecking? = null,
    selectionMenu: (@Composable (Dp) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val p = progress.coerceIn(0f, 1f)
    val filtered = filterTitle != null
    // The date pill shows the date of the photo at the top of the screen, in every filter. Without a date
    // (Months / Years views) it shows the photo count.
    val pinned = filtered || dateLabel.isNotEmpty()   // stays when the header collapses; else it fades out
    // The date (or the photo count) is always its own pill; the active filters get a second pill beside it, so a
    // long filter never pushes the date out.
    val infoText = when {
        dateLabel.isNotEmpty() -> dateLabel
        else -> "%,d photos".format(count)
    }
    // Keeps the last filter text while the filter pill fades out
    val lastFilterTitle = remember { mutableStateOf("") }
    if (filterTitle != null) lastFilterTitle.value = filterTitle

    Layout(
        modifier = modifier,
        content = {
            // 0: search pill
            SearchPill(p, isDark, checking, onSearchClick)
            // 1: three-dot menu (Favorites, Captured by Me)
            if (selectionMenu != null) selectionMenu(lerpF(40f, 46f, p).dp) else FilterMenuButton(
                filter, isDark, onFilterSelected, layout, onLayoutSelected,
                ratingsEnabled, ratingFilter, ratingCounts, count, onRatingToggle, onRatingsSet,
                allTags, tagCounts, tagFilter, onTagToggle, onTagsSet,
                tagsEnabled, hasTags, tagLoad, onEnableTags,
                size = lerpF(40f, 46f, p).dp,
            )
            // 2: date pill
            InfoPill(
                text = infoText,
                time = if (dateLabel.isNotEmpty()) dateTime else null,
                isDark = isDark,
                alpha = if (pinned) 1f else (1f - p * 1.8f).coerceIn(0f, 1f),
            )
            // 3: filter pill (tap it to clear the filters). The Box keeps the slot when no filter is on.
            Box {
                AnimatedVisibility(
                    visible = filtered,
                    enter = fadeIn(tween(260, easing = PillEaseOut)) + scaleIn(tween(300, easing = PillEaseOut), initialScale = 0.9f),
                    exit = fadeOut(tween(140, easing = PillEaseIn)) + scaleOut(tween(200, easing = PillEaseIn), targetScale = 0.9f),
                ) {
                    ActiveFilterPill(lastFilterTitle.value, isDark, onClearFilters)
                }
            }
        },
    ) { measurables, constraints ->
        fun li(a: Int, b: Int) = (a + (b - a) * p).roundToInt()

        val w = constraints.maxWidth
        val gap = 8.dp.roundToPx()
        val collapsedH = CollapsedBarHeight.roundToPx()
        // The menu button grows from its expanded size to the height of the collapsed search bar
        val menuSize = li(MenuButtonSize.roundToPx(), collapsedH)

        val menu = measurables[1].measure(Constraints.fixed(menuSize, menuSize))
        // Leave room for the menu button, so a long date or filter name never runs under it
        val info = measurables[2].measure(Constraints(maxWidth = (w - menuSize - gap).coerceAtLeast(0)))
        // The filter pill takes what is left beside the date (it shortens with "…" before it ever covers the date)
        val filterPill = measurables[3].measure(
            Constraints(maxWidth = (w - menuSize - gap - info.width - gap).coerceAtLeast(0)),
        )

        val searchW = li(w, w - collapsedH - gap)
        val searchH = li(48.dp.roundToPx(), collapsedH)
        val search = measurables[0].measure(Constraints.fixed(searchW, searchH))

        // Collapsed: the info pill gets its own small row under the search | menu row
        val infoRowGap = 4.dp.roundToPx()
        val collapsedTotalH = if (pinned) collapsedH + infoRowGap + info.height else collapsedH
        val totalH = li(98.dp.roundToPx(), collapsedTotalH)

        layout(w, totalH) {
            search.placeRelative(0, 0)

            // Expanded: second row (menu on the right). Collapsed: on the first row, at the right edge.
            menu.placeRelative(
                x = w - menuSize,
                y = li(58.dp.roundToPx(), 0),
            )

            val expandedY = 58.dp.roundToPx() + (menuSize - info.height) / 2
            val infoY = if (pinned) li(expandedY, collapsedH + infoRowGap) else expandedY
            info.placeRelative(0, infoY)
            filterPill.placeRelative(info.width + gap, infoY + (info.height - filterPill.height) / 2)
        }
    }
}

/** What the info pill shows; [time] (start of the day of the top photo) is only there for dates and gives the direction. */
private data class InfoContent(val text: String, val time: Long?)

private val PillEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)   // quick start, long soft landing
private val PillEaseIn = CubicBezierEasing(0.4f, 0f, 1f, 1f)

/** The date of the photo at the top of the screen, or the photo count when there is no date. */
@Composable
private fun InfoPill(text: String, time: Long?, isDark: Boolean, alpha: Float) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .graphicsLayer { this.alpha = alpha }
            .glass(CircleShape, isDark, elevation = 8.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The date follows the scroll: going down to older photos the new date rises in from below and the old one
        // leaves upwards; going back up it is the other way round. A change of mode (date <-> count) or filter has no
        // direction, so there the text just cross-fades with a small zoom.
        AnimatedContent(
            targetState = InfoContent(text, time),
            transitionSpec = {
                val from = initialState.time
                val to = targetState.time
                if (from != null && to != null && from != to) {
                    val dir = if (to < from) 1 else -1            // 1 = older photos (scrolling down)
                    (fadeIn(tween(280, delayMillis = 50, easing = PillEaseOut)) +
                            slideInVertically(tween(320, easing = PillEaseOut)) { dir * it }) togetherWith
                            (fadeOut(tween(130, easing = PillEaseIn)) +
                                    slideOutVertically(tween(260, easing = PillEaseIn)) { -dir * it })
                } else {
                    (fadeIn(tween(260, delayMillis = 60, easing = PillEaseOut)) +
                            scaleIn(tween(320, easing = PillEaseOut), initialScale = 0.9f)) togetherWith
                            (fadeOut(tween(140, easing = PillEaseIn)) +
                                    scaleOut(tween(220, easing = PillEaseIn), targetScale = 0.9f))
                }
            },
            modifier = Modifier.weight(1f, fill = false),
            label = "infoText",
        ) { shown ->
            Text(
                shown.text,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val PillStarId = "pillStar"

/** The rounded star drawn in place of a "★" character inside the filter pill's text. */
private val PillStarContent = mapOf(
    PillStarId to InlineTextContent(
        Placeholder(width = 18.sp, height = 18.sp, placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter),
    ) {
        Icon(painterResource(R.drawable.rounded_star_24), null, Modifier.fillMaxSize(), tint = StarGold)
    },
)

/** The active filters ("Favorites · 4–5★") as their own pill, with a small x: tap it to go back to all photos. */
@Composable
private fun ActiveFilterPill(text: String, isDark: Boolean, onClear: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .glass(CircleShape, isDark, elevation = 8.dp)
            .clickable(onClick = onClear)
            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The "★" characters of the label are drawn as the rounded star icon, not as the font's pointy star.
        val annotated = remember(text) {
            buildAnnotatedString {
                val parts = text.split("★")
                parts.forEachIndexed { i, part ->
                    append(part)
                    if (i < parts.lastIndex) appendInlineContent(PillStarId, "★")
                }
            }
        }
        Text(
            annotated,
            inlineContent = PillStarContent,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            painterResource(R.drawable.rounded_close_24), "Show all photos",
            Modifier.size(16.dp), tint = colors.onSurface,
        )
    }
}

/**
 * Three-dot glass button: the layout (Grid, List, Calendar) and the filters.
 * Picking the active filter again goes back to all photos.
 */
@Composable
private fun FilterMenuButton(
    filter: HomeFilter,
    isDark: Boolean,
    onSelect: (HomeFilter) -> Unit,
    layout: HomeLayout,
    onLayoutSelect: (HomeLayout) -> Unit,
    ratingsEnabled: Boolean,
    ratingFilter: Set<Int>,
    ratingCounts: Map<Int, Int>,
    resultCount: Int,
    onRatingToggle: (Int) -> Unit,
    onRatingsSet: (Set<Int>) -> Unit,
    allTags: List<String>,
    tagCounts: Map<String, Int>,
    tagFilter: Set<String>,
    onTagToggle: (String) -> Unit,
    onTagsSet: (Set<String>) -> Unit,
    tagsEnabled: Boolean,
    hasTags: Boolean,
    tagLoad: TagLoad,
    onEnableTags: () -> Unit,
    size: Dp = MenuButtonSize,
) {
    val colors = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    // Rating is a drill-in row: it opens a bottom sheet instead of growing the menu.
    var ratingSheetOpen by remember { mutableStateOf(false) }
    // Tags work the same way: a row that opens a bottom sheet.
    var tagSheetOpen by remember { mutableStateOf(false) }
    var askTagsOn by remember { mutableStateOf(false) }
    var tagsWanted by remember { mutableStateOf(false) }
    fun openTags() { tagsWanted = true }

    Box {
        GlassIconButton(
            icon = R.drawable.rounded_more_vert_24,
            contentDescription = "More",
            isDark = isDark,
            onClick = { open = true },
            size = size,
            iconAlpha = 1f,
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            MenuSectionLabel("Layout")
            listOf(
                HomeLayout.Grid to R.drawable.rounded_grid_view_24,
                HomeLayout.List to R.drawable.rounded_view_list_24,
                HomeLayout.Calendar to R.drawable.rounded_calendar_month_24,
            ).forEach { (l, icon) ->
                val active = l == layout
                DropdownMenuItem(
                    modifier = MenuItemModifier,
                    text = { Text(l.title, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal) },
                    leadingIcon = {
                        Icon(
                            painterResource(icon), null,
                            Modifier.size(20.dp),
                            tint = if (active) colors.primary else colors.onSurface.copy(alpha = 0.8f),
                        )
                    },
                    trailingIcon = if (active) {
                        { Icon(painterResource(R.drawable.rounded_check_24), "Selected", Modifier.size(20.dp), tint = colors.primary) }
                    } else null,
                    onClick = {
                        open = false
                        onLayoutSelect(l)
                    },
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 2.dp), color = colors.outlineVariant.copy(alpha = 0.5f))
            MenuSectionLabel("Show")
            listOf(
                HomeFilter.Favorites to R.drawable.rounded_favorite_24,
                HomeFilter.CapturedByMe to R.drawable.rounded_photo_camera_24,
            ).forEach { (f, icon) ->
                val active = f == filter
                DropdownMenuItem(
                    modifier = MenuItemModifier,
                    text = {
                        Text(f.title, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    },
                    leadingIcon = {
                        Icon(
                            painterResource(icon), null,
                            Modifier.size(20.dp),
                            tint = if (active) colors.primary else colors.onSurface.copy(alpha = 0.8f),
                        )
                    },
                    trailingIcon = if (active) {
                        { Icon(painterResource(R.drawable.rounded_check_24), "Selected", Modifier.size(20.dp), tint = colors.primary) }
                    } else null,
                    onClick = {
                        open = false
                        onSelect(if (active) HomeFilter.All else f)
                    },
                )
            }
            // Star ratings (only while switched on in Profile). One row that shows what is on and opens the
            // rating sheet, so the menu keeps the same short height whatever is picked.
            if (ratingsEnabled) {
                HorizontalDivider(Modifier.padding(vertical = 2.dp), color = colors.outlineVariant.copy(alpha = 0.5f))
                val summary = ratingSummaryText(ratingFilter)
                DropdownMenuItem(
                    modifier = MenuItemModifier,
                    text = {
                        Text(
                            "Rating",
                            fontWeight = if (ratingFilter.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painterResource(R.drawable.rounded_star_24), null,
                            Modifier.size(20.dp),
                            tint = if (ratingFilter.isNotEmpty()) StarGold else colors.onSurface.copy(alpha = 0.8f),
                        )
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (summary != null) {
                                Text(
                                    summary.first,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StarGold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 96.dp),
                                )
                                if (summary.second) {
                                    Icon(
                                        painterResource(R.drawable.rounded_star_24), null,
                                        Modifier.padding(start = 2.dp).size(12.dp), tint = StarGold,
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                            }
                            Icon(
                                painterResource(R.drawable.outline_chevron_right_24), null,
                                Modifier.size(20.dp),
                                tint = colors.onSurface.copy(alpha = 0.8f),
                            )
                        }
                    },
                    onClick = {
                        open = false
                        ratingSheetOpen = true
                    },
                )
            }
            // Tags: always listed. Same idea as Rating: the row shows what is on and opens a sheet.
            HorizontalDivider(Modifier.padding(vertical = 2.dp), color = colors.outlineVariant.copy(alpha = 0.5f))
            val tagSummary = tagSummaryText(tagFilter)
            DropdownMenuItem(
                modifier = MenuItemModifier,
                text = {
                    Text(
                        "Tags",
                        fontWeight = if (tagFilter.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                leadingIcon = {
                    Icon(
                        painterResource(R.drawable.rounded_tag_24), null,
                        Modifier.size(20.dp),
                        tint = if (tagFilter.isNotEmpty()) colors.primary else colors.onSurface.copy(alpha = 0.8f),
                    )
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (tagSummary != null) {
                            Text(
                                tagSummary,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 96.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Icon(
                            painterResource(R.drawable.outline_chevron_right_24), null,
                            Modifier.size(20.dp),
                            tint = colors.onSurface.copy(alpha = 0.8f),
                        )
                    }
                },
                onClick = {
                    open = false
                    if (tagsEnabled) openTags() else askTagsOn = true
                },
            )
        }

        if (ratingSheetOpen) {
            RatingFilterSheet(
                selected = ratingFilter,
                counts = ratingCounts,
                resultCount = resultCount,
                onToggle = onRatingToggle,
                onSet = onRatingsSet,
                onDismiss = { ratingSheetOpen = false },
            )
        }

        if (askTagsOn) {
            TagsOffDialog(
                confirmLabel = "Turn on tags",
                onTurnOn = { askTagsOn = false; onEnableTags(); openTags() },
                onDismiss = { askTagsOn = false },
            )
        }
        // Stays up while tags download, then turns into the tag sheet (or "No tags yet" if there really are none)
        if (tagsWanted) {
            when {
                hasTags -> LaunchedEffect(Unit) { tagsWanted = false; tagSheetOpen = true }
                tagLoad == TagLoad.Ready -> NoTagsDialog(onDismiss = { tagsWanted = false })
                else -> TagsLoadingDialog(failed = tagLoad == TagLoad.Failed, onDismiss = { tagsWanted = false })
            }
        }

        if (tagSheetOpen) {
            TagFilterSheet(
                tags = allTags,
                counts = tagCounts,
                selected = tagFilter,
                resultCount = resultCount,
                onToggle = onTagToggle,
                onSet = onTagsSet,
                onDismiss = { tagSheetOpen = false },
            )
        }
    }
}

/** Menu rows are 40dp instead of Material's 48dp, so the options sit closer together. */
private val MenuItemModifier = Modifier.height(40.dp)

/** A small heading inside the three-dot menu. */
@Composable
private fun MenuSectionLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SearchPill(progress: Float, isDark: Boolean, checking: SearchChecking?, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = colors.onSurface.copy(alpha = 0.72f)
    val iconTint = colors.onSurface.copy(alpha = 1f)
    // Gone the moment Search starts opening (its field takes over); fades back in once the field has landed here again
    val shown = animateFloatAsState(
        targetValue = if (SearchMorph.pillHidden) 0f else 1f,
        animationSpec = if (SearchMorph.pillHidden) snap() else tween(140),
        label = "pillShown",
    )
    // Checking photos: a ring runs along the pill's edge, the text says what is going on, and when it is done the ring
    // closes, the pill pulses and the magnifier turns into a tick
    val check = rememberCheckUi(checking)
    val complete = check.phase == CheckPhase.Complete
    var burst by remember { mutableStateOf(false) }
    LaunchedEffect(complete) {
        burst = false
        if (complete) {
            delay(300)
            burst = true
        }
    }
    val iconSize = lerpF(22f, 20f, progress).dp
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = shown.value
                if (check.phase == CheckPhase.Complete) {
                    val pulse = 1f + 0.03f * sin(PI.toFloat() * (1f - check.flash.value))
                    scaleX = pulse
                    scaleY = pulse
                }
            }
            // Search opens from here: its field starts at this exact spot and grows into place
            .onGloballyPositioned { SearchMorph.pillBounds = it.boundsInWindow() }
            .glass(CircleShape, isDark)
            .checkRing(check, colors.onSurface.copy(alpha = 0.10f), progressColors(isDark))
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(start = lerpF(16f, 12f, progress).dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(iconSize), contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = complete,
                    transitionSpec = { fadeIn(tween(200, delayMillis = 60)) togetherWith fadeOut(tween(120)) },
                    label = "checkIcon",
                ) { done ->
                    if (done) {
                        DrawnCheck(
                            color = if (isDark) Mint else SuccessLight,
                            size = iconSize,
                            strokeWidth = 2.4.dp,
                        )
                    } else {
                        Icon(
                            painterResource(R.drawable.rounded_search_24), null,
                            Modifier
                                .size(iconSize)
                                .graphicsLayer {
                                    // While checking, the magnifier wiggles as if it were searching
                                    if (check.phase == CheckPhase.Working && !check.reduceMotion) {
                                        val t = check.clock.value
                                        translationX = 2.dp.toPx() * sin(t * 5f)
                                        translationY = 1.5.dp.toPx() * cos(t * 4f)
                                    }
                                },
                            tint = iconTint,
                        )
                    }
                }
                if (burst) {
                    SparkBurst(Mint, Modifier.align(Alignment.Center).wrapContentSize(unbounded = true), size = 44.dp)
                }
            }
            Spacer(Modifier.width(lerpF(12f, 8f, progress).dp))
            // The text: the placeholder (long and short) normally, the status while checking
            AnimatedContent(
                targetState = check.label(),
                modifier = Modifier.weight(1f),
                transitionSpec = { fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(120)) },
                label = "pillText",
            ) { label ->
                when (label) {
                    CheckLabel.Idle -> Box {
                        // Crossfade between the long and short placeholder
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
                    else -> Text(
                        when (label) {
                            CheckLabel.Count -> check.countText()
                            CheckLabel.Done -> "All photos checked"
                            else -> "Checking your photos…"
                        },
                        // The "n of m" count is a size smaller than the other texts
                        style = if (label == CheckLabel.Count) MaterialTheme.typography.bodyMedium
                        else MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            AnimatedVisibility(
                visible = check.phase == CheckPhase.Working,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(150)),
            ) {
                CheckingDots(check, progressColors(isDark), Modifier.padding(start = 6.dp, end = 12.dp))
            }
        }
    }
}

// ───────────────────────────── Fast scroll bar ─────────────────────────────

/**
 * Thumb near the right edge. Appears while scrolling, fades out after a moment, and can be dragged to jump
 * through long lists. It only exists on screen while visible, so it never blocks taps on the photos otherwise.
 *
 * Press and HOLD the thumb to grab it (a tick of haptic feedback says it's yours), then drag to fast-scroll.
 * A quick swipe that starts on the thumb is NOT a grab: it just scrolls the photos like a swipe anywhere else.
 */
@Composable
private fun FastScrollbar(
    scroll: ScrollMetrics,
    minItems: Int,
    topPadding: Dp,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val fling = ScrollableDefaults.flingBehavior()   // for a plain swipe that happens to start on the thumb
    val thumbHeight = 56.dp
    val thumbPx = with(LocalDensity.current) { thumbHeight.toPx() }

    val colors = MaterialTheme.colorScheme

    var trackPx by remember { mutableIntStateOf(0) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var show by remember { mutableStateOf(false) }

    var jumpJob by remember { mutableStateOf<Job?>(null) }
    var lastIndex by remember { mutableIntStateOf(-1) }

    var holding by remember { mutableStateOf(false) }   // finger is down on the thumb (grabbed or not yet)

    val dragging = dragFraction != null
    val active = scroll.scrollable.isScrollInProgress || dragging || holding

    val scrollFraction by remember {
        derivedStateOf {
            val range = (scroll.totalCount() - scroll.visibleCount()).coerceAtLeast(1)
            (scroll.firstVisibleIndex().toFloat() / range).coerceIn(0f, 1f)
        }
    }
    val longEnough by remember { derivedStateOf { scroll.totalCount() >= minItems } }

    LaunchedEffect(active) {
        if (active) show = true else {
            delay(1800)
            show = false
        }
    }
    val alpha by animateFloatAsState(if (show && longEnough) 1f else 0f, tween(200), label = "scrollbarAlpha")

    if (alpha > 0.01f) {
        val range = (trackPx - thumbPx).coerceAtLeast(1f)
        // The drag handler below lives as long as the thumb does, so it must read the CURRENT track height
        val rangeNow by rememberUpdatedState(range)
        val fraction = dragFraction ?: scrollFraction

        fun jumpTo(f: Float) {
            // Same formula as scrollFraction (above), so letting go leaves the thumb where it is instead of jumping
            val steps = (scroll.totalCount() - scroll.visibleCount()).coerceAtLeast(1)
            val index = (f * steps).roundToInt().coerceIn(0, (scroll.totalCount() - 1).coerceAtLeast(0))
            if (index == lastIndex) return          // same spot, nothing to do
            lastIndex = index
            jumpJob?.cancel()                       // drop the previous jump if it's still running
            jumpJob = scope.launch { scroll.scrollToItem(index) }
        }

        // The track only measures the free height. It listens to NOTHING, so a touch anywhere in this strip goes
        // straight to the photo grid under it (scrolling, taps, long press, drag-select all behave as usual).
        Box(
            modifier
                .padding(top = topPadding, bottom = bottomPadding)
                .fillMaxHeight()
                .width(48.dp)
                .onSizeChanged { trackPx = it.height }
                .graphicsLayer { this.alpha = alpha },
        ) {
            // The thumb is the ONLY part that takes touches. A finger on it is the thumb's alone: the grid never sees
            // that touch, so it cannot start a selection or a scroll of its own while the thumb is dragged.
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, (fraction * range).roundToInt()) }
                    .size(width = 48.dp, height = thumbHeight)
                    .pointerInput(Unit) {
                        val holdMs = viewConfiguration.longPressTimeoutMillis
                        val slop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            holding = true
                            try {
                                val tracker = VelocityTracker()
                                tracker.addPosition(down.uptimeMillis, down.position)

                                // ── Step 1: hold still to grab, or move / lift to say "this was just a swipe or a tap" ──
                                var outcome = ThumbTouch.Waiting
                                var swipeChange: PointerInputChange? = null
                                withTimeoutOrNull(holdMs) {
                                    while (outcome == ThumbTouch.Waiting) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null) { outcome = ThumbTouch.Ended; break }
                                        change.consume()
                                        tracker.addPosition(change.uptimeMillis, change.position)
                                        outcome = when {
                                            !change.pressed -> ThumbTouch.Ended
                                            (change.position - down.position).getDistance() > slop -> {
                                                swipeChange = change
                                                ThumbTouch.Swipe
                                            }
                                            else -> ThumbTouch.Waiting
                                        }
                                    }
                                }
                                // Still held in place when the time ran out = grabbed
                                if (outcome == ThumbTouch.Waiting) outcome = ThumbTouch.Grabbed

                                when (outcome) {
                                    ThumbTouch.Ended -> Unit   // a tap or a very short touch: nothing to do

                                    // ── A quick swipe: scroll the photos by hand (this touch never reaches the grid) ──
                                    ThumbTouch.Swipe -> {
                                        swipeChange?.let { scroll.scrollable.dispatchRawDelta(-(it.position.y - down.position.y)) }
                                        do {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            change.consume()
                                            tracker.addPosition(change.uptimeMillis, change.position)
                                            if (change.pressed) {
                                                scroll.scrollable.dispatchRawDelta(-(change.position.y - change.previousPosition.y))
                                            }
                                        } while (event.changes.any { it.pressed })
                                        val velocity = tracker.calculateVelocity().y
                                        scope.launch { scroll.scrollable.scroll { with(fling) { performFling(-velocity) } } }
                                    }

                                    // ── Held: the thumb is grabbed, drag it to fast-scroll ──
                                    else -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        // The thumb moves under the finger, so positions inside it keep shifting. Only the
                                        // finger's movement is used: start where the thumb is and add how far it has travelled.
                                        val start = dragFraction ?: scrollFraction
                                        var travelled = 0f
                                        dragFraction = start
                                        do {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull() ?: break
                                            val dy = change.position.y - change.previousPosition.y
                                            change.consume()          // also the lift, so nothing below gets a tap
                                            if (change.pressed) {
                                                travelled += dy
                                                dragFraction = (start + travelled / rangeNow).coerceIn(0f, 1f)
                                                jumpTo(dragFraction!!)
                                            }
                                        } while (event.changes.any { it.pressed })
                                    }
                                }
                            } finally {
                                dragFraction = null
                                holding = false
                            }
                        }
                    },
            ) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 6.dp)
                        .size(width = if (dragging) 12.dp else 8.dp, height = thumbHeight)
                        .clip(CircleShape)
                        .background(if (dragging) colors.primary else colors.onSurface.copy(0.5f))
                )
            }
        }
    }
}

/**
 * What the fast-scroll thumb needs from a scrolling list, so one thumb serves the grid, the list and the calendar.
 * Items are counted the way the list counts them (photos in the grid and the list, months in the calendar).
 */
private class ScrollMetrics(
    val scrollable: ScrollableState,
    val firstVisibleIndex: () -> Int,
    val visibleCount: () -> Int,
    val totalCount: () -> Int,
    val scrollToItem: suspend (Int) -> Unit,
)

private fun LazyGridState.metrics() = ScrollMetrics(
    scrollable = this,
    firstVisibleIndex = { firstVisibleItemIndex },
    visibleCount = { layoutInfo.visibleItemsInfo.size },
    totalCount = { layoutInfo.totalItemsCount },
    scrollToItem = { scrollToItem(it) },
)

private fun LazyListState.metrics() = ScrollMetrics(
    scrollable = this,
    firstVisibleIndex = { firstVisibleItemIndex },
    visibleCount = { layoutInfo.visibleItemsInfo.size },
    totalCount = { layoutInfo.totalItemsCount },
    scrollToItem = { scrollToItem(it) },
)

/** What a touch on the fast-scroll thumb turned out to be. */
private enum class ThumbTouch { Waiting, Swipe, Grabbed, Ended }

// ───────────────────────────── Photos ─────────────────────────────

/** Column counts the grid can zoom through. Pinch out = fewer, bigger photos; pinch in = more, smaller ones. */
private val ZoomLevels = listOf(1, 3, 5, 7)
private const val DefaultZoomIndex = 1 // 3 columns, same as before

/**
 * How far the fingers have to travel to change the number of columns. 1 = the photos follow the fingers exactly (the
 * old, very sensitive feel); lower = the fingers must move further for the same change. 0.75 is about a third more
 * travel; try 0.65 for a lot more, 0.85 for just a touch. It is applied to the pinch ratio in log space, so pinching
 * in and spreading out feel the same, and it also applies to the pinch that opens the Months view.
 */
private const val PinchTravel = 0.75f

/** Pinch-in ratio (on the 7-column grid) below which the Months view opens. */
private const val ZoomOutThreshold = 0.85f

/** Pinch ratios that move one step in the Months / Years views. */
private const val PeriodZoomIn = 1.12f
private const val PeriodZoomOut = 0.88f

/** Months and Years show EVERY photo, just smaller than the 7-column grid. */
private const val MonthColumns = 11

/** At most this many just-off-screen photos are queued ahead of time per direction. */
private const val NearbyLimit = 3000
private const val YearColumns = 35

/**
 * How far the gallery is zoomed. Days = the photo grid (1 / 3 / 5 / 7 columns), then Months, then Years.
 * Selecting photos only exists in Days.
 */
private enum class GalleryZoom { Days, Months, Years }

/** The article's spring for the grid's scale. */
private val ZoomSpring = spring<Float>(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow)


/**
 * Two-finger pinch. Watched on the Initial pass so that, as soon as a second finger lands, the grid's own
 * scrolling and the drag-select gesture see consumed changes and stand down.
 *  - [onStart] gets the point between the two fingers.
 *  - [onPinch] gets the pinch since it began (1 = untouched, above 1 = fingers spread, below 1 = fingers closing).
 *  - [onEnd] fires when the pinch is over.
 */
private fun Modifier.pinchToZoom(
    onStart: (Offset) -> Unit,
    onPinch: (Float) -> Unit,
    onEnd: () -> Unit,
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var pinching = false
        var baseSpan = 0f
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) break

            if (pressed.size >= 2) {
                val span = (pressed[0].position - pressed[1].position).getDistance()
                if (!pinching) {
                    pinching = true
                    baseSpan = span
                    onStart((pressed[0].position + pressed[1].position) / 2f)
                } else if (baseSpan > 0f) {
                    onPinch(span / baseSpan)
                }
                event.changes.forEach { it.consume() }
            } else if (pinching) {
                // One finger lifted: keep swallowing the touch so it doesn't turn into a scroll or a tap
                event.changes.forEach { it.consume() }
            }
        }
        if (pinching) onEnd()
    }
}

// ───────── Zoom morph (how the iPhone Photos grid zooms) ─────────
// While you pinch, every photo moves and resizes continuously from its place in the current layout to its place in
// the next one, tied to your fingers. Letting go settles to the nearest layout with a spring, then the real grid
// takes over at exactly the same spot.

/** Where everything sits for one column count. Positions are relative to the top of the content. */
private class LevelLayout(
    val cols: Int,
    val tile: Float,
    val gap: Float,
    val startY: Float,
    val total: Float,
) {
    fun x(index: Int) = (index % cols) * (tile + gap)
    fun y(index: Int) = startY + (index / cols) * (tile + gap)
}

private fun buildLayout(count: Int, cols: Int, width: Float, gap: Float, startY: Float): LevelLayout {
    val tile = (width - (cols - 1) * gap) / cols
    val rows = (count + cols - 1) / cols
    val total = (startY + rows * (tile + gap) - gap).coerceAtLeast(startY)
    return LevelLayout(cols, tile, gap, startY, total)
}

/** All photos in grid order: one continuous grid, newest first. */
private class FlatGrid(val photos: List<MediaImage>) {
    val indexById = HashMap<Long, Int>(photos.size).also { map -> photos.forEachIndexed { i, p -> map[p.id] = i } }
}

/**
 * One zoom step in progress, built the way the iPhone Photos grid does it: BOTH layouts (the one you are leaving,
 * [from], and the one you are heading to, [to]) are scaled around the photo you are zooming on, and that photo stays
 * exactly where it is on screen. Because it sits in the same place and has the same size in both layouts, it never
 * ghosts or blurs while the new layout fades in over the old one. Everything else scales around it.
 *
 * When the library runs out above or below, a layer stops at the edge and hugs it instead of showing empty space.
 *
 * [p] is the progress of the step: 0 = [from] at its own size, 1 = [to] at its own size.
 */
private class ZoomStep(
    val flat: FlatGrid,
    val fromLevel: Int,
    val toLevel: Int,
    val from: LevelLayout,
    val to: LevelLayout,
    val fromOrigin: Float,
    val toOrigin: Float,
    val anchor: Int,
    private val viewportW: Float,
    private val viewportH: Float,
    private val bottomPad: Float,
) {
    /** Size of a [to] tile relative to a [from] tile. */
    val ratio = to.tile / from.tile

    // Centre of the focused photo in each layout, before any scaling (screen coordinates)
    val aFromX = from.x(anchor) + from.tile / 2f
    val aFromY = fromOrigin + from.y(anchor) + from.tile / 2f
    val aToX = to.x(anchor) + to.tile / 2f
    val aToY = toOrigin + to.y(anchor) + to.tile / 2f

    // The new layout fades in at the moment where its pictures are sharpest: early when the pictures are getting
    // bigger (it has the better pictures), late when they are getting smaller.
    private val fadeStart = if (ratio > 1f) 0.2f else 0.55f
    private val fadeEnd = fadeStart + 0.3f

    /** 0 = the cross-fade has not started, 1 = it is done. */
    fun fade(p: Float) = smoothStep((p - fadeStart) / (fadeEnd - fadeStart))

    // Whichever layout is the bigger one on screen (wider than the screen) is the opaque base underneath, so there is
    // never an empty strip at the sides. The other one, narrower than the screen, sits on top and fades:
    //  - zooming in  (tiles get bigger): the old layout is the base, the new one fades in over it
    //  - zooming out (tiles get smaller): the new layout is the base, the old one fades out over it
    // Zooming in, the old layout is only dropped once the new one fills the whole screen (end of the step).
    fun fromAlpha(p: Float) = if (ratio > 1f) (if (p >= 1f) 0f else 1f) else 1f - fade(p)
    fun toAlpha(p: Float) = if (ratio > 1f) fade(p) else 1f

    /** Scale of the [from] layer (its tiles are [scaleFrom] times their own size). */
    fun scaleFrom(p: Float): Float {
        val v = 1f + p * (ratio - 1f)
        // The base layer never gets narrower than the screen (spring undershoot / rubber band)
        return if (ratio > 1f) maxOf(1f, v) else maxOf(0.05f, v)
    }

    /** Scale of the [to] layer: always the same tile size on screen as the [from] layer. */
    fun scaleTo(p: Float): Float {
        val v = scaleFrom(p) / ratio
        return if (ratio < 1f) maxOf(1f, v) else v
    }

    /** Where the centre of the focused photo is on screen (it only moves the little that the new column needs). */
    fun gx(p: Float) = lerpF(aFromX, aToX, p.coerceIn(0f, 1f))
    fun gy(p: Float) = lerpF(aFromY, aToY, p.coerceIn(0f, 1f))

    // The base layer (the bigger layout underneath) must never leave an empty strip: it is pushed sideways / up / down
    // just as much as needed to cover the screen. The layer on top is not pushed, so it keeps the focused photo exactly
    // where it is. (At the start of a zoom-in / end of a zoom-out the base is hidden or sits on the real grid, so the
    // push is zero where it would show.)
    /** Is this layer the base? */
    fun isBase(target: Boolean) = target == (ratio < 1f)

    private fun baseScale(p: Float) = if (ratio > 1f) scaleFrom(p) else scaleTo(p)
    private val baseOriginY = if (ratio > 1f) fromOrigin else toOrigin
    private val baseTotal = if (ratio > 1f) from.total else to.total
    private val baseAx = if (ratio > 1f) aFromX else aToX
    private val baseAy = if (ratio > 1f) aFromY else aToY

    /** Vertical push (px). */
    fun shiftY(p: Float): Float {
        val scale = baseScale(p)
        val top = gy(p) + scale * (baseOriginY - baseAy)
        val bottom = gy(p) + scale * (baseOriginY + baseTotal - baseAy)
        var shift = 0f
        if (bottom + bottomPad < viewportH) shift = viewportH - bottomPad - bottom
        if (top + shift > 0f) shift = -top
        return shift
    }

    /** Sideways push (px): the base layer is wider than the screen, so it must not leave a gap at the left or right. */
    fun shiftX(p: Float): Float {
        val scale = baseScale(p)
        if (scale <= 1f) return 0f
        val left = gx(p) - scale * baseAx
        val right = gx(p) + scale * (viewportW - baseAx)
        val shift = if (left > 0f) -left else if (right < viewportW) viewportW - right else 0f
        return shift
    }

    /** Photos that can be on screen in each layer at any point of the step. */
    val fromWindow: IntArray = windowOf(target = false)
    val toWindow: IntArray = windowOf(target = true)

    private fun windowOf(target: Boolean): IntArray {
        val layout = if (target) to else from
        val origin = if (target) toOrigin else fromOrigin
        val ay = if (target) aToY else aFromY
        val margin = layout.tile * 1.5f
        var lo = Float.MAX_VALUE
        var hi = -Float.MAX_VALUE
        val samples = 10
        for (k in 0..samples) {
            val t = k / samples.toFloat()
            // which part of the step each layer can be seen in (a little past 0 / 1 for the spring and rubber band)
            val p = if (target) {
                lerpF(if (ratio > 1f) maxOf(0f, fadeStart - 0.1f) else -0.05f, 1.12f, t)
            } else {
                lerpF(-0.05f, if (ratio > 1f) 1.05f else fadeEnd + 0.05f, t)
            }
            val s = if (target) scaleTo(p) else scaleFrom(p)
            val shift = if (isBase(target)) shiftY(p) else 0f
            val top = ay + (-margin - shift - gy(p)) / s
            val bottom = ay + (viewportH + margin - shift - gy(p)) / s
            lo = minOf(lo, top)
            hi = maxOf(hi, bottom)
        }
        val n = flat.photos.size
        val out = IntArray(n)
        var count = 0
        for (i in 0 until n) {
            val y = origin + layout.y(i)
            if (y + layout.tile >= lo && y <= hi) out[count++] = i
        }
        return out.copyOf(count)
    }
}

private fun buildZoomStep(
    flat: FlatGrid,
    fromLevel: Int,
    toLevel: Int,
    from: LevelLayout,
    to: LevelLayout,
    anchor: Int,
    fromOrigin: Float,
    viewportW: Float,
    viewportH: Float,
    topInset: Float,
    bottomPad: Float,
): ZoomStep {
    val aFromY = fromOrigin + from.y(anchor) + from.tile / 2f

    // The grid is always complete (full first row, no empty cells), so the focused photo simply moves to its column
    // in the new layout. It keeps its height, EXCEPT that it must stay completely on screen: a big tile centred on
    // a photo near the top or bottom edge would stick out, so it is pulled in just enough to fit. (Only the focused
    // photo is held on screen; everything else is free to leave the screen.) Tile edges move in a straight line
    // between the start and the end of the step, so if both ends are on screen it is on screen all the way.
    val bandTop = topInset + to.tile / 2f
    val bandBottom = viewportH - bottomPad - to.tile / 2f
    val aToY = if (bandTop <= bandBottom) aFromY.coerceIn(bandTop, bandBottom) else (bandTop + bandBottom) / 2f
    var toOrigin = aToY - (to.y(anchor) + to.tile / 2f)
    val minOrigin = minOf(0f, viewportH - to.total - bottomPad)
    toOrigin = toOrigin.coerceIn(minOrigin, 0f)

    return ZoomStep(flat, fromLevel, toLevel, from, to, fromOrigin, toOrigin, anchor, viewportW, viewportH, bottomPad)
}

/** The photos grid (the open album is shown in the header, not in the grid). Shared by the live grid and the fading-out ghost. */
private fun LazyGridScope.photoGridItems(
    state: HomeUiState,
    columns: Int,
    previousColumns: Int,
    inFlightIds: Set<Long>,
    indexById: Map<Long, Int>,
    onPhotoClick: (Int) -> Unit,
    onToggleSelected: (Long) -> Unit,
    /** First load: the tiles come in as a wave from the top-left. */
    intro: Boolean,
    /** Tiles slide to their new places when photos are deleted, filtered or sorted (off while the pinch zoom moves them itself). */
    animatePlacement: Boolean,
) {
    itemsIndexed(state.photos, key = { _, photo -> photo.id }, contentType = { _, _ -> "photo" }) { index, photo ->
        SelectablePhoto(
            modifier = Modifier.animateItem(
                // No fade-in: tiles that newly come into the grid (the extra photos after zooming out, or after the jump
                // that re-centres the grid when the column count changes) would otherwise fade in from transparent right
                // as the zoom layers hand over, which looks like flickering. (Fade-out for deleted photos is kept.)
                fadeInSpec = null,
                placementSpec = if (animatePlacement) {
                    spring(dampingRatio = 0.85f, stiffness = 380f, visibilityThreshold = IntOffset.VisibilityThreshold)
                } else null,
            ),
            // `intro` is remembered once for the whole grid and stays true while it lives, so it must also check
            // GridIntro.played: otherwise the first 90 tiles replay their fade/scale-in every time they come back into view
            // (scrolling, zooming), which looks like those photos reloading.
            introDelayMs = if (intro && !GridIntro.played && index < 90) minOf(((index / columns) + (index % columns)) * 28, 420) else -1,
            photo = photo,
            selected = photo.id in state.selectedIds,
            selecting = state.selecting,
            uploading = photo.id in inFlightIds,
            rating = state.ratings[photo.id] ?: 0,
            // Many small tiles: the tiny thumbnail is plenty. One big tile wants full quality.
            tierPx = ThumbTier.forColumns(columns),
            // While the sharper version loads, show the one from the layout we just zoomed away from
            fallbackPx = ThumbTier.forColumns(previousColumns),
            compact = columns >= 5,
            onClick = {
                if (state.selecting) onToggleSelected(photo.id)
                else indexById[photo.id]?.let(onPhotoClick)
            },
        )
    }
}

@Composable
private fun PhotosGrid(
    gridState: LazyGridState,
    topPadding: Dp,
    bottomPadding: Dp,
    state: HomeUiState,
    inFlightIds: Set<Long>,
    zoomIndex: Int,
    onZoomIndexChange: (Int) -> Unit,
    canZoomOut: Boolean,
    onZoomOut: (Int) -> Unit, // pinched in past the 7-column grid; gets the index of the photo under the fingers
    onPhotoClick: (Int) -> Unit,
    onToggleSelected: (Long) -> Unit,
    onSetSelection: (Set<Long>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val indexById = remember(state.photos) {
        state.photos.withIndex().associate { it.value.id to it.index }
    }
    val orderedIds = remember(state.photos) { state.photos.map { it.id } }
    val flat = remember(state.photos) { FlatGrid(state.photos) }

    val columns = ZoomLevels[zoomIndex.coerceIn(0, ZoomLevels.lastIndex)]

    // While the grid is at rest, load the pictures the NEXT zoom levels will show, so that pinching finds every one of
    // them already in memory instead of loading them (grey tile, then picture) while the layers are moving.
    //  - zooming out shows many more photos than are on screen now: any of the ones within one screenful of the grid,
    //    because the pinch can be centred anywhere. They are the same tier or a smaller one, so they are cheap.
    //  - zooming in shows fewer photos (some of the ones on screen now) at a bigger, more expensive tier.
    // The likeliest photos (nearest the middle of the screen) go first, and a new scroll position cancels the rest.
    val prefetchContext = LocalContext.current
    LaunchedEffect(gridState, zoomIndex, state.photos) {
        snapshotFlow {
            val visible = gridState.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) IntRange.EMPTY else visible.first().index..visible.last().index
        }.collectLatest { range ->
            if (range.isEmpty()) return@collectLatest
            delay(150) // let a scroll settle first
            val photos = state.photos
            if (photos.isEmpty()) return@collectLatest
            val viewport = gridState.layoutInfo.viewportSize
            val mid = (range.first + range.last) / 2
            for (neighbour in intArrayOf(zoomIndex + 1, zoomIndex - 1)) {
                if (neighbour !in ZoomLevels.indices) continue
                val cols = ZoomLevels[neighbour]
                val tier = ThumbTier.forColumns(cols)
                val zoomOut = neighbour > zoomIndex
                val lo: Int
                val hi: Int
                if (zoomOut) {
                    val tile = viewport.width.toFloat() / cols
                    val screenful = (kotlin.math.ceil(viewport.height / tile).toInt() + 2) * cols
                    lo = range.last - screenful
                    hi = range.first + screenful
                } else {
                    lo = range.first
                    hi = range.last
                }
                val from = lo.coerceAtLeast(0)
                val to = hi.coerceAtMost(photos.lastIndex)
                if (from > to) continue
                val limit = when (tier) { ThumbTier.Large -> 8; ThumbTier.Medium -> 70; else -> 320 }
                val uris = (from..to).sortedBy { abs(it - mid) }.take(limit).map { photos[it].uri }
                prefetchThumbnails(prefetchContext, uris, tier)
            }
            // The preloading above must not push the photos on screen out of the memory cache (they would then load
            // again when scrolled back to): mark them as the most recently used.
            touchThumbnails(
                prefetchContext,
                (range.first..range.last).filter { it in photos.indices }.map { photos[it].uri },
                ThumbTier.forColumns(ZoomLevels[zoomIndex.coerceIn(0, ZoomLevels.lastIndex)]),
            )
        }
    }

    var previousColumns by remember { mutableIntStateOf(columns) }   // layout we zoomed away from (image fallback)

    // First load only: the wave plays once, never again while scrolling, zooming or coming back to this screen
    val intro = remember { !GridIntro.played }
    LaunchedEffect(Unit) {
        if (intro) {
            delay(1400)
            GridIntro.played = true
        }
    }
    // The column count a moment ago: while it is changing (a zoom), tiles are not animated into place
    var stableColumns by remember { mutableIntStateOf(columns) }
    LaunchedEffect(columns) {
        delay(900)
        stableColumns = columns
    }

    // ── Pinch zoom state ──
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var morph by remember { mutableStateOf<ZoomStep?>(null) }         // the zoom step on screen, if any
    var morphP by remember { mutableFloatStateOf(0f) }                // 0 = where it started, 1 = the next layout
    var settling by remember { mutableStateOf(false) }                // fingers are up, spring is running
    var ignoreGesture by remember { mutableStateOf(false) }
    var morphJob by remember { mutableStateOf<Job?>(null) }
    var pinchOrigin by remember { mutableStateOf(Offset.Zero) }
    // Gesture bookkeeping
    var prepared by remember { mutableStateOf(false) }
    var anchorPhoto by remember { mutableIntStateOf(-1) }             // index of the photo under the fingers
    var baseLevel by remember { mutableIntStateOf(0) }                // layout the current step starts from
    var baseOrigin by remember { mutableFloatStateOf(0f) }            // where that layout sits on screen
    var baseRatio by remember { mutableFloatStateOf(1f) }             // pinch ratio at which that layout started
    // Pinching in further while already on the 7-column grid: how far (1 = not at all). Past a threshold -> Months.
    var edgeRatio by remember { mutableFloatStateOf(1f) }
    val edgeScale by animateFloatAsState(
        targetValue = 1f - (1f - edgeRatio).coerceIn(0f, 0.5f) * 0.3f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "edgeScale",
    )

    // Position of every photo in the real grid
    val itemIndexByPhotoId = remember(state.photos) {
        val map = HashMap<Long, Int>(state.photos.size)
        var i = 0
        state.photos.forEach { map[it.id] = i++ }
        map
    }
    val currentItemIndexByPhotoId by rememberUpdatedState(itemIndexByPhotoId)

    val topPx = with(density) { topPadding.toPx() }
    val bottomPx = with(density) { (if (state.selecting) bottomPadding + 110.dp else bottomPadding).toPx() }
    val layouts = remember(state.photos, boxSize, topPx) { HashMap<Int, LevelLayout>() }

    fun layoutFor(level: Int): LevelLayout = layouts.getOrPut(level) {
        val cols = ZoomLevels[level]
        val gap = with(density) { (if (cols >= 5) 1.dp else 2.dp).toPx() }
        buildLayout(state.photos.size, cols, boxSize.width.toFloat(), gap, topPx)
    }

    fun makeMorph(from: Int, to: Int, origin: Float): ZoomStep = buildZoomStep(
        flat = flat,
        fromLevel = from,
        toLevel = to,
        from = layoutFor(from),
        to = layoutFor(to),
        anchor = anchorPhoto,
        fromOrigin = origin,
        viewportW = boxSize.width.toFloat(),
        viewportH = boxSize.height.toFloat(),
        topInset = topPx,
        bottomPad = bottomPx,
    )

    /** Fingers landed: remember which photo is under them and where the real grid has everything. */
    fun prepare(): Boolean {
        val info = gridState.layoutInfo
        val pad = info.beforeContentPadding
        val anchorItem = info.visibleItemsInfo
            .filter { it.key is Long }
            .minByOrNull {
                val cx = it.offset.x + it.size.width / 2f
                val cy = it.offset.y + pad + it.size.height / 2f
                abs(cx - pinchOrigin.x) + abs(cy - pinchOrigin.y)
            } ?: return false
        val index = flat.indexById[anchorItem.key as Long] ?: return false
        anchorPhoto = index
        baseLevel = zoomIndex
        baseRatio = 1f
        baseOrigin = (anchorItem.offset.y + pad) -
                layoutFor(zoomIndex).y(index)
        return true
    }

    fun handleStart(center: Offset) {
        edgeRatio = 1f
        ignoreGesture = settling || boxSize.width == 0 || flat.photos.isEmpty()
        if (ignoreGesture) return
        pinchOrigin = center
        prepared = false
    }

    fun handlePinch(ratio: Float) {
        if (ignoreGesture || settling) return
        if (!prepared) {
            if (!prepare()) { ignoreGesture = true; return }
            prepared = true
        }
        var guard = 0
        while (guard++ < ZoomLevels.size) {
            val rr = ratio / baseRatio
            val dir = if (rr > 1f) -1 else if (rr < 1f) 1 else return
            val target = baseLevel + dir
            if (target !in 0..ZoomLevels.lastIndex) {
                // First / last layout: nothing further to zoom to, hold where we are with a little resistance
                val m = morph
                if (m != null) {
                    morphP = if (m.toLevel == baseLevel) 1f + minOf(abs(rr - 1f) * 0.1f, 0.1f) else 0f
                }
                // Already on the smallest photo layout and still pinching in: this is the start of the Months view
                if (dir == 1 && baseLevel == ZoomLevels.lastIndex && canZoomOut) edgeRatio = rr.coerceAtLeast(0.3f)
                return
            }
            edgeRatio = 1f
            var m = morph
            if (m == null || m.fromLevel != baseLevel || m.toLevel != target) {
                m = makeMorph(baseLevel, target, baseOrigin)
                morph = m
            }
            val sizeRatio = m.to.tile / m.from.tile
            val p = (rr - 1f) / (sizeRatio - 1f)
            val next = target + dir
            if (p >= 1f && next in 0..ZoomLevels.lastIndex) {
                // Spread / pinched past this layout: carry on from it toward the next one
                baseOrigin = m.toOrigin
                baseLevel = target
                baseRatio *= sizeRatio
                continue
            }
            morphP = if (p > 1f) 1f + minOf((p - 1f) * 0.2f, 0.12f) else p.coerceAtLeast(0f)
            return
        }
    }

    fun handleEnd() {
        if (ignoreGesture) { ignoreGesture = false; return }
        val goOut = canZoomOut && edgeRatio < ZoomOutThreshold
        val m = morph
        if (m == null) {
            if (goOut) onZoomOut(anchorPhoto) else edgeRatio = 1f
            return
        }
        if (settling) return
        settling = true
        val toNext = morphP > 0.5f
        morphJob?.cancel()
        morphJob = scope.launch {
            animate(
                initialValue = morphP,
                targetValue = if (toNext) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
            ) { v, _ -> morphP = v }

            // Hand over to the real grid, at the same place on screen
            val level = if (toNext) m.toLevel else m.fromLevel
            val layout = if (toNext) m.to else m.from
            val origin = if (toNext) m.toOrigin else m.fromOrigin
            if (level != zoomIndex) {
                previousColumns = ZoomLevels[zoomIndex.coerceIn(0, ZoomLevels.lastIndex)]
                onZoomIndexChange(level)
                repeat(2) { withFrameNanos { } }
                val id = flat.photos[m.anchor].id
                currentItemIndexByPhotoId[id]?.let { index ->
                    gridState.scrollToItem(index)
                    withFrameNanos { }
                    val info = gridState.layoutInfo
                    val nowY = info.visibleItemsInfo.firstOrNull { it.key == id }?.offset?.y
                    if (nowY != null) {
                        val wantY = origin + layout.y(m.anchor) -
                                info.beforeContentPadding
                        gridState.scrollBy(nowY - wantY)
                    }
                    withFrameNanos { }
                }
            }
            morph = null
            morphP = 0f
            settling = false
            if (goOut) onZoomOut(m.anchor) else edgeRatio = 1f
        }
    }

    val startCallback by rememberUpdatedState<(Offset) -> Unit> { handleStart(it) }
    val pinchCallback by rememberUpdatedState<(Float) -> Unit> {
        // Damped in log space: 2x spread and 0.5x pinch stay mirror images of each other
        handlePinch(kotlin.math.exp(kotlin.math.ln(it) * PinchTravel))
    }
    val endCallback by rememberUpdatedState<() -> Unit> { handleEnd() }

    val gap = if (columns >= 5) 1.dp else 2.dp
    val contentPadding = PaddingValues(
        top = topPadding,
        bottom = if (state.selecting) bottomPadding + 110.dp else bottomPadding,
    )

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            .pinchToZoom(
                onStart = { startCallback(it) },
                onPinch = { pinchCallback(it) },
                onEnd = { endCallback() },
            ),
    ) {
        // Edge-to-edge square tiles with thin gaps: a classic gallery look.
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            userScrollEnabled = morph == null,
            // Press and hold a photo, then glide over others to select them; a tap opens it (or toggles while selecting)
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = edgeScale
                scaleY = edgeScale
            }.gridDragSelect(
                gridState = gridState,
                orderedIds = orderedIds,
                isSelectable = { true },
                selection = { state.selectedIds },
                onSelectionChange = onSetSelection,
                onTap = { id ->
                    if (state.selecting) onToggleSelected(id)
                    else indexById[id]?.let(onPhotoClick)
                },
                selecting = { state.selecting },
                topInset = topPadding,
            ),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            photoGridItems(
                state, columns, previousColumns, inFlightIds, indexById, onPhotoClick, onToggleSelected,
                intro = intro,
                animatePlacement = columns == stableColumns && morph == null && !settling,
            )
        }

        // While zooming: the old and the new layout, both scaled with your fingers, the new one fading in over the old
        morph?.let { m ->
            Box(
                Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                // The bigger layout is the base underneath, the other one fades over it (see ZoomStep.fromAlpha)
                if (m.ratio > 1f) {
                    ZoomLayer(m, target = false, state = state, inFlightIds = inFlightIds) { morphP }
                    ZoomLayer(m, target = true, state = state, inFlightIds = inFlightIds) { morphP }
                } else {
                    ZoomLayer(m, target = true, state = state, inFlightIds = inFlightIds) { morphP }
                    ZoomLayer(m, target = false, state = state, inFlightIds = inFlightIds) { morphP }
                }
            }
        }
    }
}

/**
 * One of the two layouts of a [ZoomStep]. The tiles are placed once, at the layout's own size and position; all the
 * movement during the pinch is a single scale + translate on the whole layer (a GPU transform: nothing is
 * re-composed or re-measured while the fingers move).
 */
@Composable
private fun ZoomLayer(
    step: ZoomStep,
    target: Boolean,
    state: HomeUiState,
    inFlightIds: Set<Long>,
    progress: () -> Float,
) {
    val density = LocalDensity.current
    val layout = if (target) step.to else step.from
    val origin = if (target) step.toOrigin else step.fromOrigin
    val window = if (target) step.toWindow else step.fromWindow
    val ax = if (target) step.aToX else step.aFromX
    val ay = if (target) step.aToY else step.aFromY
    val tileDp = with(density) { layout.tile.toDp() }
    val tierPx = ThumbTier.forColumns(layout.cols)
    // The layout we came from is already in memory: use it as the stand-in while this one's sharper tier loads
    val fallbackPx = ThumbTier.forColumns(if (target) step.from.cols else step.to.cols)

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = progress()
                val scale = if (target) step.scaleTo(p) else step.scaleFrom(p)
                // Scale about the focused photo and keep it where it is (apart from hugging the ends of the library)
                transformOrigin = TransformOrigin(ax / size.width, ay / size.height)
                scaleX = scale
                scaleY = scale
                val base = step.isBase(target)
                translationX = step.gx(p) - ax + (if (base) step.shiftX(p) else 0f)
                translationY = step.gy(p) - ay + (if (base) step.shiftY(p) else 0f)
                alpha = if (target) step.toAlpha(p) else step.fromAlpha(p)
                compositingStrategy = CompositingStrategy.ModulateAlpha
            },
    ) {
        window.forEach { fi ->
            val photo = step.flat.photos[fi]
            val x = layout.x(fi)
            val y = origin + layout.y(fi)
            key(photo.id) {
                SelectablePhoto(
                    modifier = Modifier
                        .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                        .size(tileDp),
                    photo = photo,
                    selected = photo.id in state.selectedIds,
                    selecting = state.selecting,
                    uploading = photo.id in inFlightIds,
                    rating = state.ratings[photo.id] ?: 0,
                    tierPx = tierPx,
                    fallbackPx = fallbackPx,
                    compact = layout.cols >= 5,
                    onClick = {},
                )
            }
        }
    }
}

/** Taps and press-and-hold are handled by the grid's gridDragSelect; [onClick] is only for accessibility. */
@Composable
private fun SelectablePhoto(
    modifier: Modifier = Modifier,
    photo: MediaImage,
    selected: Boolean,
    selecting: Boolean,
    uploading: Boolean,
    rating: Int,
    tierPx: Int,
    fallbackPx: Int,
    compact: Boolean,
    onClick: () -> Unit,
    /** >= 0 on the first load: this tile fades up and settles in after this many ms. */
    introDelayMs: Int = -1,
) {
    // Decided once, when this tile first appears: a tile never starts or stops its intro part-way through its life
    val introDelay = remember { introDelayMs }
    val intro = if (introDelay >= 0) remember { Animatable(0f) } else null
    if (intro != null) {
        LaunchedEffect(Unit) { intro.animateTo(1f, tween(Motion.Long, delayMillis = introDelay, easing = Motion.Emphasized)) }
    }
    Box(
        modifier
            .aspectRatio(1f)
            .then(
                if (intro == null) Modifier
                else Modifier.graphicsLayer {
                    val p = intro.value
                    alpha = p
                    val sc = 0.86f + 0.14f * p
                    scaleX = sc
                    scaleY = sc
                },
            )
            .semantics { semanticsOnClick { onClick(); true } },
    ) {
        MediaThumbnail(
            uri = photo.uri,
            contentDescription = photo.name,
            sizePx = tierPx,
            fallbackPx = fallbackPx,
            hero = 0.dp,
            fade = intro != null,
            modifier = Modifier.fillMaxSize(),
        )
        SelectionDim(selected)
        // Queued or uploading: dimmed tile + small spinner
        if (uploading) UploadingOverlay()
        // Star rating (Profile > Star ratings), bottom-left like the iPhone
        if (rating in 1..5) RatingBadge(
            rating, compact,
            Modifier.align(Alignment.BottomStart).padding(if (compact) 2.dp else 5.dp),
        )
        // Tiny tiles: a smaller badge so it doesn't cover the whole photo
        if (selecting || SelectionBadges.fading) SelectionBadge(
            selected,
            Modifier.align(Alignment.TopStart).padding(if (compact) 3.dp else 6.dp),
            shared = true,
        )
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
    count: Int,
    onClear: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    SelectionBottomBar(
        hazeState = hazeState,
        visible = visible,
        isDark = isDark,
        bottomInset = bottomInset,
        count = count,
        onClear = onClear,
        modifier = modifier,
        leading = { BarCircle(R.drawable.rounded_share_24, "Share", colors.onSurface, hazeState, isDark, onShare) },
        trailing = { BarCircle(R.drawable.rounded_delete_24, "Delete", colors.error, hazeState, isDark, onDelete) },
    )
}

// ───────────────────────────── Months & Years ─────────────────────────────
//
// These views show EVERY photo in a dense grid, which is thousands of tiles. Composing a tile per photo (what a
// LazyGrid does) is far too slow for that, so here the whole grid is ONE canvas: only the tiles on screen are drawn,
// straight from a bitmap cache, with no composables, no per-tile gesture handling and no recomposition while scrolling.

/** A run of photos from the same month (or year). Photos are newest-first, so a period is one contiguous range. */
private class PeriodGroup(
    val title: String,
    /** Index of the first photo of this period in the (newest-first) photo list. */
    val firstIndex: Int,
    var count: Int,
)

private class PeriodIndex(
    val months: List<PeriodGroup>,
    val years: List<PeriodGroup>,
    /** For every photo: the position of its month / year in [months] / [years]. */
    val monthOfPhoto: IntArray,
    val yearOfPhoto: IntArray,
    /** The photo list this index was built from. It is only valid for that list. */
    val source: List<MediaImage>,
)

/** Input must be sorted newest-first. */
private fun buildPeriods(photos: List<MediaImage>): PeriodIndex {
    val cal = Calendar.getInstance()
    val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    val months = ArrayList<PeriodGroup>()
    val years = ArrayList<PeriodGroup>()
    val monthOfPhoto = IntArray(photos.size)
    val yearOfPhoto = IntArray(photos.size)
    var lastMonthKey = -1
    var lastYear = -1

    photos.forEachIndexed { i, photo ->
        cal.timeInMillis = photo.takenAt
        val year = cal.get(Calendar.YEAR)
        val monthKey = year * 12 + cal.get(Calendar.MONTH)
        if (year != lastYear) {
            years.add(PeriodGroup(year.toString(), i, 0))
            lastYear = year
        }
        if (monthKey != lastMonthKey) {
            months.add(PeriodGroup(monthFormat.format(cal.time), i, 0))
            lastMonthKey = monthKey
        }
        years.last().count++
        months.last().count++
        yearOfPhoto[i] = years.lastIndex
        monthOfPhoto[i] = months.lastIndex
    }
    return PeriodIndex(months, years, monthOfPhoto, yearOfPhoto, photos)
}

/** Thumbnail sizes for the two views: Months tiles are ~100px on screen, Years tiles ~30px. */
private const val MonthThumbPx = 128
private const val YearThumbPx = 48

/** One [TileLoader] per thumbnail size, alive for the whole app session (it is gone when the app process is). */
private object PeriodTiles {
    private val loaders = ConcurrentHashMap<Int, TileLoader>()

    fun loader(context: Context, tierPx: Int): TileLoader = loaders.getOrPut(tierPx) {
        val maxMemory = Runtime.getRuntime().maxMemory()
        val budget = if (tierPx >= 100) (maxMemory / 8).coerceIn(32L shl 20, 96L shl 20)
        else (maxMemory / 8).coerceIn(32L shl 20, 64L shl 20)
        TileLoader(context.applicationContext, tierPx, budget.toInt())
    }
}

/**
 * The bitmap cache + background loader behind the Months / Years canvas.
 *
 *  - The cache lives as long as the app does: leave Home, open a photo, come back, and every tile is still there.
 *    Closing the app clears it. It is only trimmed early when Android says memory is short.
 *  - Nothing is thrown away because it scrolled out of view. Loading follows what is asked for: first what is on
 *    screen, then what is just beyond it in the direction you are scrolling, so tiles are usually ready before you
 *    get there. A newer request replaces the older one, so a fast fling never leaves visible tiles waiting behind
 *    tiles you already flew past.
 */
private class TileLoader(context: Context, private val tierPx: Int, cacheBytes: Int) {
    private val appContext = context.applicationContext
    private val cache = object : LruCache<Long, ImageBitmap>(cacheBytes) {
        override fun sizeOf(key: Long, value: ImageBitmap): Int = value.width * value.height * 4
    }
    private val inFlight: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    // photo id -> when it failed. A failure is retried after RETRY_FAILED_MS: a photo that was only just taken may not
    // have a thumbnail yet, and it must not stay blank until the app is restarted
    private val failed = ConcurrentHashMap<Long, Long>()

    private val lock = Any()
    private var urgent = ArrayDeque<MediaImage>() // on screen
    private var later = ArrayDeque<MediaImage>()  // just off screen, nearest first
    private val wake = Channel<Unit>(Channel.UNLIMITED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Bumped whenever a tile arrives; the canvas reads it, so it redraws. */
    var version by mutableIntStateOf(0)
        private set

    init {
        repeat(WORKERS) {
            scope.launch {
                for (token in wake) {
                    while (true) {
                        val photo = next() ?: break
                        load(photo)
                    }
                }
            }
        }
        appContext.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                when {
                    level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> cache.evictAll()
                    level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> cache.trimToSize(cache.maxSize() / 2)
                }
            }
            override fun onLowMemory() = cache.evictAll()
            override fun onConfigurationChanged(newConfig: Configuration) {}
        })
    }

    fun get(id: Long): ImageBitmap? = cache.get(id)

    /** Replaces what is wanted: [onScreen] first, then [nearby]. Photos already cached are ignored. */
    fun submit(onScreen: List<MediaImage>, nearby: List<MediaImage>) {
        synchronized(lock) {
            urgent = ArrayDeque(onScreen)
            later = ArrayDeque(nearby)
        }
        repeat(minOf(WORKERS, onScreen.size + nearby.size)) { wake.trySend(Unit) }
    }

    private fun recentlyFailed(id: Long): Boolean {
        val at = failed[id] ?: return false
        if (System.currentTimeMillis() - at < RETRY_FAILED_MS) return true
        failed.remove(id)
        return false
    }

    private fun next(): MediaImage? = synchronized(lock) {
        for (queue in arrayOf(urgent, later)) {
            while (queue.isNotEmpty()) {
                val photo = queue.removeFirst()
                if (!recentlyFailed(photo.id) && cache.get(photo.id) == null && inFlight.add(photo.id)) return photo
            }
        }
        null
    }

    private suspend fun load(photo: MediaImage) {
        try {
            val request = thumbnailRequest(appContext, photo.uri, tierPx)
                .newBuilder()
                .memoryCachePolicy(CachePolicy.DISABLED) // this class has its own cache
                .build()
            val result = appContext.imageLoader.execute(request)
            val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
            if (bitmap != null) {
                cache.put(photo.id, fit(bitmap).asImageBitmap())
                version++
            } else {
                failed[photo.id] = System.currentTimeMillis()
            }
        } finally {
            inFlight.remove(photo.id)
        }
    }

    /** The system sometimes hands back a thumbnail well above what was asked for; keep the cache small. */
    private fun fit(bitmap: Bitmap): Bitmap {
        val short = minOf(bitmap.width, bitmap.height)
        if (short <= tierPx * 3 / 2) return bitmap
        val f = tierPx.toFloat() / short
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * f + 0.5f).toInt().coerceAtLeast(1),
            (bitmap.height * f + 0.5f).toInt().coerceAtLeast(1),
            true,
        )
    }

    private companion object {
        const val WORKERS = 8
        const val RETRY_FAILED_MS = 30_000L
    }
}

/** What the canvas last asked the loader for, so it only asks again when the scroll position changes. */
private class SubmitTracker {
    var scroll = Float.NaN
}

/** Appends the not-yet-cached photos of the rows that cross content y in [y0, y1], top to bottom. */
private fun collectMissing(
    l: PeriodLayout,
    groups: List<PeriodGroup>,
    photos: List<MediaImage>,
    loader: TileLoader,
    y0: Float,
    y1: Float,
    out: MutableList<MediaImage>,
    limit: Int,
) {
    if (y1 <= y0 || y1 < 0f) return
    var g = l.groupAt(y0.coerceAtLeast(0f))
    while (g < groups.size && l.tops[g] < y1 && out.size < limit) {
        val group = groups[g]
        val photosTop = l.tops[g] + l.labelH
        val rows = (group.count + l.columns - 1) / l.columns
        val firstRow = ((y0 - photosTop) / l.step).toInt().coerceIn(0, rows - 1)
        val lastRow = ((y1 - photosTop) / l.step).toInt().coerceIn(0, rows - 1)
        val from = group.firstIndex + firstRow * l.columns
        val to = minOf(group.firstIndex + group.count, group.firstIndex + (lastRow + 1) * l.columns)
        for (i in from until to) {
            val photo = photos[i]
            if (loader.get(photo.id) == null) out.add(photo)
        }
        g++
    }
}

/** Where everything sits, in pixels, for one width / column count. Pure arithmetic, so it is cheap to rebuild. */
private class PeriodLayout(
    private val groups: List<PeriodGroup>,
    val columns: Int,
    width: Float,
    val gap: Float,
    val labelH: Float,
    val topPad: Float,
    bottomPad: Float,
) {
    val tile = (width - gap * (columns - 1)) / columns
    val step = tile + gap
    val tops = FloatArray(groups.size) // y of each period's label row
    val total: Float

    init {
        var y = topPad
        groups.forEachIndexed { i, g ->
            tops[i] = y
            y += labelH + ((g.count + columns - 1) / columns) * step
        }
        total = y + bottomPad
    }

    /** The last period that starts at or above [y]. */
    fun groupAt(y: Float): Int {
        var lo = 0
        var hi = tops.lastIndex
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (tops[mid] <= y) lo = mid else hi = mid - 1
        }
        return lo
    }

    fun rowTopOfPhoto(group: Int, photoIndex: Int): Float =
        tops[group] + labelH + ((photoIndex - groups[group].firstIndex) / columns) * step

    /** The photo at content position ([x], [y]). With [nearest], a miss (label, gap) snaps to the closest photo. */
    fun photoAt(x: Float, y: Float, nearest: Boolean): Int {
        if (groups.isEmpty()) return -1
        val g = groupAt(y)
        val group = groups[g]
        val rel = y - tops[g] - labelH
        if (rel < 0f && !nearest) return -1
        val rows = (group.count + columns - 1) / columns
        var row = if (rel < 0f) 0 else (rel / step).toInt()
        if (row >= rows) {
            if (!nearest) return -1
            row = rows - 1
        }
        val col = (x / step).toInt().coerceIn(0, columns - 1)
        var idx = row * columns + col
        if (idx >= group.count) {
            if (!nearest) return -1
            idx = group.count - 1
        }
        return group.firstIndex + idx
    }
}

/**
 * The Months and Years views, like the iPhone / Samsung gallery: EVERY photo, denser than the 7-column grid, with a
 * label for each month (or year). No selecting here. Tapping a photo or spreading your fingers zooms in one step
 * (Years -> Months -> the 7-column grid); pinching in zooms out one step (Months -> Years).
 * [onTap] / [onZoomIn] / [onZoomOut] get the index of the photo that was tapped / is under the fingers.
 * The view opens scrolled to [anchorPhoto]: its row just under the header, or in the middle of the screen when
 * [centerAnchor] is set (it stops at the start / end of the list when it can't get to the middle).
 */
@Composable
private fun PeriodGrid(
    photos: List<MediaImage>,
    groups: List<PeriodGroup>,
    groupOfPhoto: IntArray,
    columns: Int,
    anchorPhoto: Int,
    centerAnchor: Boolean,   // open with the anchor photo's row in the middle of the screen instead of under the header
    loader: TileLoader,
    topPadding: Dp,
    bottomPadding: Dp,
    onCollapsedChange: (Boolean) -> Unit,
    onTap: (Int) -> Unit,
    onZoomIn: (Int) -> Unit,
    onZoomOut: ((Int) -> Unit)?,
) {
    if (groups.isEmpty() || groupOfPhoto.size != photos.size) return   // index does not belong to this list
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val colors = MaterialTheme.colorScheme
    val placeholder = colors.surfaceVariant
    val titleColor = colors.onSurface
    val countColor = colors.onSurfaceVariant
    val titleStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
    val countStyle = MaterialTheme.typography.labelMedium

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()

        val layout = remember(groups, columns, widthPx, topPadding, bottomPadding, density) {
            with(density) {
                PeriodLayout(
                    groups = groups,
                    columns = columns,
                    width = widthPx,
                    gap = 1.dp.toPx(),
                    labelH = 46.dp.toPx(),
                    topPad = topPadding.toPx(),
                    bottomPad = bottomPadding.toPx(),
                )
            }
        }
        val layoutNow by rememberUpdatedState(layout)
        val maxOffset = (layout.total - heightPx).coerceAtLeast(0f)
        val maxOffsetNow by rememberUpdatedState(maxOffset)

        // Scroll position in content pixels. Opens with the anchor photo's row just under the header, or, when
        // zooming in, in the middle of the free area between the header and the bottom bar.
        val offset = remember {
            val g = groupOfPhoto.getOrElse(anchorPhoto) { 0 }.coerceIn(0, groups.lastIndex)
            val rowTop = layout.rowTopOfPhoto(g, anchorPhoto.coerceAtLeast(groups[g].firstIndex))
            val wanted = if (centerAnchor) {
                val bottomPx = with(density) { bottomPadding.toPx() }
                val visibleH = heightPx - layout.topPad - bottomPx
                rowTop + layout.tile / 2f - (layout.topPad + visibleH / 2f)
            } else {
                rowTop - layout.topPad
            }
            mutableFloatStateOf(wanted.coerceIn(0f, maxOffset))   // clamped: start / end of the list stay as they were
        }
        val scrollState = rememberScrollableState { delta ->
            val old = offset.floatValue
            val new = (old - delta).coerceIn(0f, maxOffsetNow)
            offset.floatValue = new
            old - new
        }

        val collapsedCallback by rememberUpdatedState(onCollapsedChange)
        LaunchedEffect(Unit) {
            snapshotFlow { offset.floatValue > 120f }.collect { collapsedCallback(it) }
        }

        // ── pinch ──
        var pinchCenter by remember { mutableStateOf(Offset.Zero) }
        var pinchRatio by remember { mutableFloatStateOf(1f) }
        val feedback by animateFloatAsState(
            targetValue = 1f + (pinchRatio - 1f).coerceIn(if (onZoomOut == null) 0f else -0.5f, 0.5f) * 0.3f,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "periodPinch",
        )
        val zoomInCallback by rememberUpdatedState(onZoomIn)
        val zoomOutCallback by rememberUpdatedState(onZoomOut)
        val tapCallback by rememberUpdatedState(onTap)

        fun photoUnderFingers(): Int =
            layoutNow.photoAt(pinchCenter.x, pinchCenter.y + offset.floatValue, nearest = true).coerceAtLeast(0)

        // Period labels are measured once and kept, so drawing them costs nothing
        val labelCache = remember(groups, widthPx) { HashMap<Int, Pair<TextLayoutResult, TextLayoutResult>>() }
        val tracker = remember(layout, loader) { SubmitTracker() }

        Box(
            Modifier
                .fillMaxSize()
                .pinchToZoom(
                    onStart = { pinchCenter = it; pinchRatio = 1f },
                    onPinch = { pinchRatio = it },
                    onEnd = {
                        val r = pinchRatio
                        val out = zoomOutCallback
                        when {
                            r > PeriodZoomIn -> zoomInCallback(photoUnderFingers())
                            r < PeriodZoomOut && out != null -> out(photoUnderFingers())
                            else -> pinchRatio = 1f
                        }
                        // (when a step happens the ratio is left alone: this view is fading out and keeps its size)
                    },
                )
                .scrollable(scrollState, Orientation.Vertical)
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        val i = layoutNow.photoAt(pos.x, pos.y + offset.floatValue, nearest = false)
                        if (i >= 0) tapCallback(i)
                    }
                },
        ) {
            Canvas(
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = feedback
                    scaleY = feedback
                },
            ) {
                loader.version // read here so the canvas redraws when a thumbnail arrives

                val l = layoutNow
                val scroll = offset.floatValue.coerceIn(0f, maxOffsetNow)
                val viewH = size.height
                val side = 14.dp.toPx()
                val tilePx = l.tile.toInt().coerceAtLeast(1)
                val tileSize = IntSize(tilePx, tilePx)
                val tileRect = Size(l.tile, l.tile)
                val scrolled = scroll != tracker.scroll
                val onScreenMissing = if (scrolled) ArrayList<MediaImage>() else null

                var g = l.groupAt(scroll)
                while (g < groups.size && l.tops[g] - scroll < viewH) {
                    val group = groups[g]
                    val labelTop = l.tops[g] - scroll

                    // Label: "November 2026" ................ "124 photos"
                    if (labelTop + l.labelH > 0f) {
                        val (title, count) = labelCache.getOrPut(g) {
                            textMeasurer.measure(
                                group.title, titleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                constraints = Constraints(maxWidth = (widthPx * 0.65f).toInt()),
                            ) to textMeasurer.measure(plural(group.count, "photo"), countStyle, maxLines = 1)
                        }
                        val bottom = labelTop + l.labelH - 8.dp.toPx()
                        drawText(title, titleColor, Offset(side, bottom - title.size.height))
                        drawText(count, countColor, Offset(size.width - side - count.size.width, bottom - count.size.height))
                    }

                    // Photos: only the rows that are on screen
                    val photosTop = labelTop + l.labelH
                    val rows = (group.count + l.columns - 1) / l.columns
                    val firstRow = (-photosTop / l.step).toInt().coerceIn(0, rows - 1)
                    val lastRow = ((viewH - photosTop) / l.step).toInt().coerceIn(0, rows - 1)
                    for (row in firstRow..lastRow) {
                        val y = photosTop + row * l.step
                        for (col in 0 until l.columns) {
                            val idx = row * l.columns + col
                            if (idx >= group.count) break
                            val photoIndex = group.firstIndex + idx
                            val photo = photos[photoIndex]
                            val x = col * l.step
                            val image = loader.get(photo.id)
                            if (image == null) {
                                drawRect(placeholder, Offset(x, y), tileRect)
                                onScreenMissing?.add(photo)
                            } else {
                                val s = minOf(image.width, image.height)
                                drawImage(
                                    image = image,
                                    srcOffset = IntOffset((image.width - s) / 2, (image.height - s) / 2), // centre-crop
                                    srcSize = IntSize(s, s),
                                    dstOffset = IntOffset(x.toInt(), y.toInt()),
                                    dstSize = tileSize,
                                    filterQuality = FilterQuality.Low,
                                )
                            }
                        }
                    }
                    g++
                }

                if (onScreenMissing != null) {
                    // Scrolling down -> look ahead below, scrolling up -> look ahead above (a little behind either way)
                    val down = tracker.scroll.isNaN() || scroll >= tracker.scroll
                    val ahead = viewH * 1.5f
                    val behind = viewH * 0.5f
                    val top = scroll
                    val bottom = scroll + viewH
                    val nearby = ArrayList<MediaImage>()
                    val first = ArrayList<MediaImage>()
                    val second = ArrayList<MediaImage>()
                    if (down) {
                        collectMissing(l, groups, photos, loader, bottom, bottom + ahead, first, NearbyLimit)
                        collectMissing(l, groups, photos, loader, top - behind, top, second, NearbyLimit)
                        second.reverse() // nearest first
                    } else {
                        collectMissing(l, groups, photos, loader, top - ahead, top, first, NearbyLimit)
                        first.reverse()
                        collectMissing(l, groups, photos, loader, bottom, bottom + behind, second, NearbyLimit)
                    }
                    nearby.addAll(first)
                    nearby.addAll(second)
                    loader.submit(onScreenMissing, nearby)
                    tracker.scroll = scroll
                }
            }
        }
    }
}