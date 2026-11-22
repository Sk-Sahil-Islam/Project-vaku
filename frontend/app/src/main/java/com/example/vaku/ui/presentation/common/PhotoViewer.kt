package com.example.vaku.ui.presentation.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.example.vaku.data.splitTagInput
import com.example.vaku.data.cleanTags
import com.example.vaku.data.MAX_TAG_LENGTH
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp as lerpOffset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.exifinterface.media.ExifInterface
import coil.compose.AsyncImage
import com.example.vaku.R
import com.example.vaku.data.MediaImage
import com.example.vaku.data.StripOptions
import com.example.vaku.data.MetaEdit
import com.example.vaku.ui.presentation.collections_screen.TRASH_RETENTION_DAYS
import com.example.vaku.ui.theme.Mint
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 5f

private val PanelColor = Color(0xFF1C1C1E)
private val BottomControlSize = 52.dp
private val HideRed = Color(0xFFE5484D)

private enum class ViewerAction { Upload, Delete, Hide, Strip }

private val StarGold = Color(0xFFFFC83D)

/** "Rating >" row of the three-dot menu. The arrow turns down and five stars open below it. */
@Composable
private fun SetRatingMenuItem(
    expanded: Boolean,
    rating: Int,
    onToggle: () -> Unit,
    onRate: (Int) -> Unit,
) {
    val arrow by animateFloatAsState(if (expanded) 90f else 0f, tween(200), label = "ratingArrow")
    DropdownMenuItem(
        modifier = Modifier.padding(horizontal = 12.dp),
        text = {
            // "Set Rating" until the photo has one, then just "Rating"
            Text(
                if (rating > 0) "Rating" else "Set Rating",
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        leadingIcon = {
            Icon(painterResource(R.drawable.rounded_star_24), null, Modifier.size(20.dp), tint = Color.White.copy(alpha = 0.85f))
        },
        trailingIcon = {
            Icon(
                painterResource(R.drawable.outline_chevron_right_24),
                if (expanded) "Hide stars" else "Show stars",
                Modifier.size(20.dp).rotate(arrow),
                tint = Color.White.copy(alpha = 0.85f),
            )
        },
        onClick = onToggle,
    )
    AnimatedVisibility(visible = expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (star in 1..5) {
                IconButton(onClick = { onRate(star) }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        painterResource(R.drawable.rounded_star_24),
                        contentDescription = if (star == 1) "Rate 1 star" else "Rate $star stars",
                        modifier = Modifier.size(24.dp),
                        tint = if (star <= rating) StarGold else Color.White.copy(alpha = 0.3f),
                    )
                }
            }
        }
    }
}

/** "Edit info >" that opens in the menu itself with Rename / Date & Time / Location, like the rating item. */
@Composable
private fun EditInfoMenuItem(
    expanded: Boolean,
    onToggle: () -> Unit,
    onPick: (EditInfoSection) -> Unit,
) {
    val arrow by animateFloatAsState(if (expanded) 90f else 0f, tween(200), label = "editArrow")
    DropdownMenuItem(
        modifier = Modifier.padding(horizontal = 12.dp),
        text = { Text("Edit info", color = Color.White, style = MaterialTheme.typography.bodyLarge) },
        leadingIcon = {
            Icon(painterResource(R.drawable.rounded_edit_24), null, Modifier.size(20.dp), tint = Color.White.copy(alpha = 0.85f))
        },
        trailingIcon = {
            Icon(
                painterResource(R.drawable.outline_chevron_right_24),
                if (expanded) "Hide edit options" else "Show edit options",
                Modifier.size(20.dp).rotate(arrow),
                tint = Color.White.copy(alpha = 0.85f),
            )
        },
        onClick = onToggle,
    )
    AnimatedVisibility(visible = expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column {
            EditInfoSection.entries.forEach { section ->
                DropdownMenuItem(
                    modifier = Modifier.padding(start = 28.dp, end = 12.dp),
                    text = { Text(section.title, color = Color.White, style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = {
                        Icon(painterResource(editSectionIcon(section)), null, Modifier.size(20.dp), tint = Color.White.copy(alpha = 0.85f))
                    },
                    onClick = { onPick(section) },
                )
            }
        }
    }
}

/**
 * Full-screen viewer: pinch / double-tap zoom, tap to hide the controls, swipe up (or tap the info icon) for details.
 * Bottom bar layout is 1 - 3 - 1:  [Share]  [ Favorite | Info | Upload ]  [Delete]
 * Top right: a 3-dot menu with Add to / Copy / Hide.
 * All the extra parameters are optional, so SearchScreen can keep calling it with just photos + onDismiss.
 */
@Composable
fun PhotoViewer(
    photos: List<MediaImage>,
    startIndex: Int,
    onDismiss: () -> Unit,
    favoriteIds: Set<Long> = emptySet(),
    syncedIds: Set<Long> = emptySet(),
    inFlightIds: Set<Long> = emptySet(),
    uploadLocked: Boolean = false,
    events: Flow<String>? = null,
    onViewed: ((MediaImage) -> Unit)? = null,
    onToggleFavorite: ((MediaImage) -> Unit)? = null,
    onShare: ((MediaImage) -> Unit)? = null,
    onAddToCollection: ((MediaImage) -> Unit)? = null,
    onUpload: ((MediaImage) -> Unit)? = null,
    onDelete: ((MediaImage) -> Unit)? = null,
    onHide: ((MediaImage) -> Unit)? = null,
    /** Blocks screenshots, screen recording and the recent-apps preview while this viewer is open (Hidden photos). */
    secure: Boolean = false,
    ratingViewModel: ViewerRatingViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    if (photos.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val context = LocalContext.current
    val pagerState = rememberPagerState(initialPage = startIndex.coerceIn(0, photos.lastIndex)) { photos.size }
    val hazeState = rememberHazeState()

    var controlsVisible by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var ratingOpen by remember { mutableStateOf(false) }
    var editOpen by remember { mutableStateOf(false) }                    // "Edit info >" expanded in the menu
    LaunchedEffect(menuOpen) { if (!menuOpen) { ratingOpen = false; editOpen = false } }
    var showWallpaper by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<ViewerAction?>(null) }
    var editSection by remember { mutableStateOf<EditInfoSection?>(null) }  // the Edit info dialog that is open

    var toast by remember { mutableStateOf<String?>(null) }
    var toastTick by remember { mutableIntStateOf(0) }
    fun showToast(message: String) {
        toast = message
        toastTick++
    }
    LaunchedEffect(toastTick) {
        if (toastTick > 0) {
            delay(2200)
            toast = null
        }
    }

    // Edit name / location and remove metadata IN PLACE (permission prompt, progress and result message included)
    val metadata = rememberMetadataEditor(onMessage = { showToast(it) })

    // Upload results ("Already uploaded…", errors). The Home snackbar is hidden behind this dialog.
    LaunchedEffect(events) { events?.collect { showToast(it) } }
    LaunchedEffect(pagerState.currentPage) {
        zoomed = false
        delay(700)
        onViewed?.invoke(photos[pagerState.currentPage.coerceIn(0, photos.lastIndex)])
    }

    val current = photos[pagerState.currentPage.coerceIn(0, photos.lastIndex)]

    val ratingsEnabled by ratingViewModel.enabled.collectAsStateWithLifecycle()
    val tagsEnabled by ratingViewModel.tagsEnabled.collectAsStateWithLifecycle()
    val allTagsByPhoto by ratingViewModel.tags.collectAsStateWithLifecycle()
    val tagSuggestions by ratingViewModel.allTags.collectAsStateWithLifecycle()
    val ratings by ratingViewModel.ratings.collectAsStateWithLifecycle()

    // Info is loaded only while the panel is open
    val details by produceState<PhotoDetails?>(initialValue = null, current.id, showInfo) {
        value = null
        if (showInfo) value = loadPhotoDetails(context, current)
    }

    // How far the photo has moved up to make room for the info panel (0..1)
    val infoProgress by animateFloatAsState(if (showInfo) 1f else 0f, tween(320), label = "infoProgress")

    Dialog(
        // Back closes the info panel first, then the viewer
        onDismissRequest = { if (showInfo) showInfo = false else onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            // The viewer is its own window: FLAG_SECURE on the activity does not cover it
            securePolicy = if (secure) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit,
        ),
    ) {
        // A Dialog is its own window, so it does not inherit the activity's edge-to-edge setup: make this window
        // full screen and draw behind the (transparent) status and navigation bars too.
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { w ->
                w.setLayout(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                )
                WindowCompat.setDecorFitsSystemWindows(w, false)
                w.statusBarColor = android.graphics.Color.TRANSPARENT
                w.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= 28) {
                    w.attributes = w.attributes.also {
                        it.layoutInDisplayCutoutMode =
                            android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                // The viewer is black: light status / navigation icons
                WindowCompat.getInsetsController(w, w.decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            // The photo is the blur source for the glass bars (background drawn inside the source)
            Box(Modifier.fillMaxSize().hazeSource(state = hazeState).background(Color.Black)) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // Like the iPhone: the photo lifts and shrinks a little while the details are open
                            translationY = -size.height * 0.16f * infoProgress
                            val s = 1f - 0.12f * infoProgress
                            scaleX = s
                            scaleY = s
                        },
                    userScrollEnabled = !zoomed && !showInfo,
                    pageSpacing = 12.dp,
                    key = { photos[it].id },
                ) { page ->
                    ZoomableImage(
                        model = photos[page].uri,
                        contentDescription = photos[page].name,
                        onTap = { controlsVisible = !controlsVisible },
                        onSwipeUp = {
                            if (page == pagerState.currentPage) {
                                controlsVisible = true
                                showInfo = true
                            }
                        },
                        onSwipeDown = {
                            if (page == pagerState.currentPage && !showInfo) onDismiss()
                        },
                        onZoomChanged = { z ->
                            if (page == pagerState.currentPage) {
                                zoomed = z
                                if (z) controlsVisible = false
                            }
                        },
                    )
                }
            }

            // ── Back (hides with the controls; swipe down or the system back gesture still close the viewer) ──
            AnimatedVisibility(
                visible = controlsVisible,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 16.dp, top = 8.dp),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                ViewerRoundButton(
                    iconRes = R.drawable.rounded_arrow_back_ios_24,
                    description = "Back",
                    onClick = onDismiss,
                    iconNudge = 3.dp,
                )
            }

            // ── Counter (hides with the controls) ──
            AnimatedVisibility(
                visible = controlsVisible,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 72.dp, top = 8.dp),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Box(Modifier.height(44.dp), contentAlignment = Alignment.CenterStart) {
                    Text(
                        "${pagerState.currentPage + 1} of ${photos.size}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }

            // ── Top right: 3-dot menu (Add to / Copy / Hide) ──
            AnimatedVisibility(
                visible = controlsVisible,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(end = 16.dp, top = 8.dp),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Box {
                    ViewerRoundButton(
                        iconRes = R.drawable.rounded_more_vert_24,
                        description = "More",
                        onClick = { menuOpen = true },
                    )
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        offset = DpOffset(0.dp, 8.dp),
                        shape = RoundedCornerShape(18.dp),
                        containerColor = PanelColor,
                        tonalElevation = 0.dp,
                        shadowElevation = 12.dp,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    ) {
                        if (onAddToCollection != null) {
                            ViewerMenuItem("Add to…", R.drawable.rounded_add_24) {
                                menuOpen = false
                                onAddToCollection(current)
                            }
                        }
                        ViewerMenuItem("Copy", R.drawable.rounded_content_copy_24) {
                            menuOpen = false
                            val ok = copyPhoto(context, current)
                            showToast(if (ok) "Photo copied" else "Couldn't copy this photo")
                        }
                        ViewerMenuItem("Set as wallpaper", R.drawable.rounded_wallpaper_24) {
                            menuOpen = false
                            showWallpaper = true
                        }
                        EditInfoMenuItem(
                            expanded = editOpen,
                            onToggle = { editOpen = !editOpen },
                            onPick = { section ->
                                menuOpen = false
                                editSection = section
                            },
                        )
                        // Only while switched on in Profile > Metadata removal
                        if (metadata.removalEnabled) {
                            ViewerMenuItem("Remove metadata", R.drawable.rounded_shield_24) {
                                menuOpen = false
                                pendingAction = ViewerAction.Strip
                            }
                        }
                        // Only while switched on in Profile > Star ratings
                        if (ratingsEnabled) {
                            SetRatingMenuItem(
                                expanded = ratingOpen,
                                rating = ratings[current.id] ?: 0,
                                onToggle = { ratingOpen = !ratingOpen },
                                onRate = { ratingViewModel.rate(current.id, it) },
                            )
                        }
                        if (onHide != null) {
                            ViewerMenuItem("Hide", R.drawable.rounded_visibility_off_24) {
                                menuOpen = false
                                pendingAction = ViewerAction.Hide
                            }
                        }
                    }
                }
            }

            // ── Toast ──
            AnimatedVisibility(
                visible = toast != null,
                modifier = Modifier.align(Alignment.Center),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Text(
                    toast.orEmpty(),
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .padding(horizontal = 32.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }

            // ── Bottom: date + the 1-3-1 action row ──
            AnimatedVisibility(
                visible = controlsVisible && !showInfo,
                modifier = Modifier.align(Alignment.BottomStart),
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it },
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))))
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 12.dp),
                ) {
                    Column(Modifier.padding(horizontal = 8.dp).padding(bottom = 12.dp)) {
                        Text(
                            formatFullDate(current.takenAt),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "${current.albumName} • ${current.name}",
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                        )
                        if (current.id in inFlightIds) {
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(12.dp), color = Color.White, strokeWidth = 1.5.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("Uploading…", color = Mint, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 1: Share (standalone circle)
                        if (onShare != null) {
                            ViewerRoundButton(
                                iconRes = R.drawable.rounded_share_24,
                                description = "Share",
                                onClick = { onShare(current) },
                                size = BottomControlSize,
                                iconSize = 24.dp,
                            )
                        } else {
                            Spacer(Modifier.size(BottomControlSize))
                        }

                        // 3: Favorite | Info | Upload
                        Row(
                            Modifier
                                .weight(1f)
                                .height(BottomControlSize)
                                .hazeGlass(hazeState, CircleShape, true),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (onToggleFavorite != null) {
                                IconButton(onClick = { onToggleFavorite(current) }) {
                                    // Outlined heart = not liked yet, filled red heart = liked
                                    val liked = current.id in favoriteIds
                                    Icon(
                                        painterResource(if (liked) R.drawable.rounded_favorite_24 else R.drawable.rounded_favorite_border_24),
                                        if (liked) "Remove from favorites" else "Add to favorites",
                                        tint = if (liked) Color(0xFFFF5A6E) else Color.White,
                                    )
                                }
                            }
                            IconButton(onClick = { showInfo = true }) {
                                Icon(painterResource(R.drawable.rounded_info_24), "Info", tint = Color.White)
                            }
                            if (onUpload != null) {
                                val synced = current.id in syncedIds
                                val inFlight = current.id in inFlightIds
                                IconButton(onClick = {
                                    when {
                                        synced || inFlight -> Unit
                                        uploadLocked -> showToast("Still checking your photos…")
                                        else -> pendingAction = ViewerAction.Upload
                                    }
                                }) {
                                    when {
                                        synced -> Icon(painterResource(R.drawable.rounded_check_24), "Uploaded", tint = Mint)
                                        inFlight -> CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                                        else -> Icon(
                                            painterResource(R.drawable.rounded_cloud_upload_24), "Upload",
                                            tint = Color.White.copy(alpha = if (uploadLocked) 0.35f else 1f),
                                        )
                                    }
                                }
                            }
                        }

                        // 1: Delete (standalone circle)
                        if (onDelete != null) {
                            ViewerRoundButton(
                                iconRes = R.drawable.rounded_delete_24,
                                description = "Move to Recently Deleted",
                                onClick = { pendingAction = ViewerAction.Delete },
                                size = BottomControlSize,
                                iconSize = 24.dp,
                            )
                        } else {
                            Spacer(Modifier.size(BottomControlSize))
                        }
                    }
                }
            }

            // ── Info panel: dimmed backdrop + sheet that slides up ──
            AnimatedVisibility(visible = showInfo, enter = fadeIn(), exit = fadeOut()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.4f))
                        .pointerInput(Unit) { detectTapGestures { showInfo = false } },
                )
            }
            AnimatedVisibility(
                visible = showInfo,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(tween(320)) { it } + fadeIn(),
                exit = slideOutVertically(tween(260)) { it } + fadeOut(),
            ) {
                InfoPanel(
                    photo = current,
                    details = details,
                    tagsEnabled = tagsEnabled,
                    tags = allTagsByPhoto[current.id].orEmpty(),
                    tagSuggestions = tagSuggestions,
                    onSaveTags = { ratingViewModel.setTags(current.id, it) },
                    onClose = { showInfo = false },
                )
            }
        }
    }

    if (showWallpaper) {
        WallpaperEditor(
            photo = current,
            onDismiss = { showWallpaper = false },
            onResult = { showToast(it) },
        )
    }

    editSection?.let { section ->
        EditInfoDialog(
            photo = current,
            editor = metadata,
            section = section,
            onSave = { metadata.run(listOf(current), it) },
            onDismiss = { editSection = null },
        )
    }

    pendingAction?.let { action ->
        val close = { pendingAction = null }
        when (action) {
            ViewerAction.Strip -> RemoveMetadataDialog(
                count = 1,
                dark = true,
                onConfirm = { keepDate ->
                    close()
                    metadata.run(listOf(current), MetaEdit(strip = StripOptions(keepDate)))
                },
                onDismiss = close,
            )
            ViewerAction.Upload -> ViewerConfirmDialog(
                iconRes = R.drawable.rounded_cloud_upload_24,
                title = "Upload this photo?",
                message = "It will be sent to your Vaku account.",
                confirmLabel = "Upload",
                confirmColor = Mint,
                confirmTextColor = Color.Black,
                onConfirm = { close(); onUpload?.invoke(current) },
                onCancel = close,
            )
            ViewerAction.Delete -> ViewerConfirmDialog(
                iconRes = R.drawable.rounded_delete_24,
                title = "Delete this photo?",
                message = "It will move to Recently Deleted. You can recover it for $TRASH_RETENTION_DAYS days.",
                confirmLabel = "Delete",
                confirmColor = HideRed,
                confirmTextColor = Color.White,
                onConfirm = { close(); onDelete?.invoke(current) },
                onCancel = close,
            )
            ViewerAction.Hide -> ViewerConfirmDialog(
                iconRes = R.drawable.rounded_visibility_off_24,
                title = "Hide this photo?",
                message = if (onUpload != null) "It will disappear from your gallery and search, and it won't be uploaded."
                else "It will disappear from your gallery.",
                note = "To unhide it later, open Collections → Hidden (you'll unlock it with your fingerprint, face or screen lock), select the photo and tap Unhide.",
                confirmLabel = "Hide Photo",
                confirmColor = HideRed,
                confirmTextColor = Color.White,
                onConfirm = {
                    close()
                    onHide?.invoke(current)
                    showToast("Photo hidden")
                },
                onCancel = close,
            )
        }
    }
}

@Composable
private fun ViewerMenuItem(text: String, @DrawableRes iconRes: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        modifier = Modifier.padding(horizontal = 12.dp),
        text = { Text(text, color = Color.White, style = MaterialTheme.typography.bodyLarge) },
        leadingIcon = { Icon(painterResource(iconRes), null, Modifier.size(20.dp), tint = Color.White.copy(alpha = 0.85f)) },
        onClick = onClick,
    )
}

/** Matches the viewer: dark rounded card, thin light rim, pill buttons. Used for upload / delete / hide. */
@Composable
private fun ViewerConfirmDialog(
    @DrawableRes iconRes: Int,
    title: String,
    message: String,
    confirmLabel: String,
    confirmColor: Color,
    confirmTextColor: Color,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    note: String? = null,
) {
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(PanelColor)
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(28.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(iconRes), null, Modifier.size(24.dp), tint = Color.White)
            }
            Spacer(Modifier.height(16.dp))
            Text(
                title,
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                message,
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            if (note != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    note,
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.1f))
                        .clickable(onClick = onCancel),
                    contentAlignment = Alignment.Center,
                ) { Text("Cancel", color = Color.White, style = MaterialTheme.typography.labelLarge) }
                Box(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(confirmColor)
                        .clickable(onClick = onConfirm),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        confirmLabel,
                        color = confirmTextColor,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/** Puts the photo on the clipboard so it can be pasted into other apps. */
private fun copyPhoto(context: Context, photo: MediaImage): Boolean = runCatching {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, "Photo", photo.uri))
}.isSuccess

/**
 * A round button that is readable on ANY photo: dark translucent disc, thin light rim, white icon.
 */
@Composable
private fun ViewerRoundButton(
    @DrawableRes iconRes: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    iconNudge: Dp = 0.dp,
    tint: Color = Color.White,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.5f))
            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // The back chevron sits slightly to the left of its box, so it can be nudged to look centred
        Icon(
            painterResource(iconRes), description,
            Modifier.padding(start = iconNudge).size(iconSize),
            tint = tint,
        )
    }
}

// ───────────────────────────── Info panel ─────────────────────────────

private data class PhotoDetails(
    val fileName: String,
    val time: String,
    val album: String,
    val folder: String?,
    val type: String?,
    val resolution: String?,
    val fileSize: String?,
    val added: String?,
    val modified: String?,
    val camera: String?,
    val lens: String?,
    val settings: String?,
    val software: String?,
    val location: Pair<Double, Double>?,
)

private fun formatDateTime(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

/** Everything we can read about the photo: MediaStore columns + EXIF. Runs off the main thread. */
private suspend fun loadPhotoDetails(context: Context, photo: MediaImage): PhotoDetails = withContext(Dispatchers.IO) {
    var width: Int? = null
    var height: Int? = null
    var sizeBytes: Long? = null
    var mime: String? = null
    var folder: String? = null
    var addedMs: Long? = null
    var modifiedMs: Long? = null

    runCatching {
        val projection = buildList {
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(MediaStore.MediaColumns.RELATIVE_PATH)
        }.toTypedArray()
        context.contentResolver.query(photo.uri, projection, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                fun long(name: String): Long? =
                    c.getColumnIndex(name).takeIf { it >= 0 && !c.isNull(it) }?.let { c.getLong(it) }

                fun str(name: String): String? =
                    c.getColumnIndex(name).takeIf { it >= 0 && !c.isNull(it) }?.let { c.getString(it) }

                sizeBytes = long(MediaStore.MediaColumns.SIZE)
                width = long(MediaStore.MediaColumns.WIDTH)?.toInt()
                height = long(MediaStore.MediaColumns.HEIGHT)?.toInt()
                mime = str(MediaStore.MediaColumns.MIME_TYPE)
                addedMs = long(MediaStore.MediaColumns.DATE_ADDED)?.times(1000)
                modifiedMs = long(MediaStore.MediaColumns.DATE_MODIFIED)?.times(1000)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    folder = str(MediaStore.MediaColumns.RELATIVE_PATH)?.trim('/')
                }
            }
        }
    }

    // EXIF. GPS is only readable from the ORIGINAL file, which needs the ACCESS_MEDIA_LOCATION permission on Android 10+.
    fun openExif(uri: Uri): ExifInterface? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
    }.getOrNull()

    val originalUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        runCatching { MediaStore.setRequireOriginal(photo.uri) }.getOrDefault(photo.uri)
    } else photo.uri
    val exif = openExif(originalUri) ?: openExif(photo.uri)

    var camera: String? = null
    var lens: String? = null
    var settings: String? = null
    var software: String? = null
    var location: Pair<Double, Double>? = null

    if (exif != null) {
        val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
        val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
        camera = when {
            model.startsWith(make, ignoreCase = true) -> model
            else -> "$make $model"
        }.trim().ifBlank { null }
        lens = exif.getAttribute(ExifInterface.TAG_LENS_MODEL)?.trim()?.ifBlank { null }
        software = exif.getAttribute(ExifInterface.TAG_SOFTWARE)?.trim()?.ifBlank { null }

        val f35 = exif.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, 0)
        val focal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0)
        val focalText = when {
            f35 > 0 -> "$f35 mm"
            focal > 0 -> "${focal.roundToInt()} mm"
            else -> null
        }
        val fNumber = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0)
        val apertureText = if (fNumber > 0) String.format(Locale.US, "f/%.1f", fNumber) else null
        val exposure = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0)
        val shutterText = when {
            exposure <= 0 -> null
            exposure < 1 -> "1/${(1.0 / exposure).roundToInt()} s"
            else -> String.format(Locale.US, "%.1f s", exposure)
        }
        val iso = exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0)
        val isoText = if (iso > 0) "ISO $iso" else null
        settings = listOfNotNull(focalText, apertureText, shutterText, isoText)
            .joinToString("  ·  ").ifBlank { null }

        exif.latLong?.let { location = it[0] to it[1] }

        if (width == null || height == null) {
            val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
            val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
            if (w > 0 && h > 0) {
                width = w
                height = h
            }
        }
    }

    val w = width
    val h = height
    val resolution = if (w != null && h != null && w > 0 && h > 0) {
        val mp = w.toLong() * h / 1_000_000.0
        if (mp >= 0.1) String.format(Locale.US, "%d × %d  ·  %.0f MP", w, h, mp) else "$w × $h"
    } else null

    PhotoDetails(
        fileName = photo.name,
        time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(photo.takenAt)),
        album = photo.albumName,
        folder = folder?.ifBlank { null },
        type = mime?.substringAfter('/')?.uppercase(),
        resolution = resolution,
        fileSize = sizeBytes?.let { Formatter.formatFileSize(context, it) },
        added = addedMs?.let(::formatDateTime),
        modified = modifiedMs?.let(::formatDateTime),
        camera = camera,
        lens = lens,
        settings = settings,
        software = software,
        location = location,
    )
}

@Composable
private fun InfoPanel(
    photo: MediaImage,
    details: PhotoDetails?,
    tagsEnabled: Boolean,
    tags: List<String>,
    tagSuggestions: List<String>,
    onSaveTags: (List<String>) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingTags by remember { mutableStateOf(false) }
    if (editingTags) {
        TagEditorDialog(
            initial = tags,
            suggestions = tagSuggestions,
            onSave = onSaveTags,
            onDismiss = { editingTags = false },
        )
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.66f

    // Drag the handle down to close, like the iPhone
    var dragY by remember { mutableFloatStateOf(0f) }
    val dragState = rememberDraggableState { delta -> dragY = (dragY + delta).coerceAtLeast(0f) }

    Column(
        modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .offset { IntOffset(0, dragY.roundToInt()) }
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(PanelColor),
    ) {
        // Handle
        Box(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    onDragStopped = {
                        if (dragY > 120f) onClose()
                        else scope.launch { animate(dragY, 0f) { v, _ -> dragY = v } }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .width(40.dp)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.3f)),
            )
        }

        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.padding(horizontal = 4.dp)) {
                Text(
                    formatFullDate(photo.takenAt),
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (details != null) {
                    Text(details.time, color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.bodyMedium)
                }
            }

            // Tags: searchable labels, like the iPhone's keywords
            if (tagsEnabled) TagsCard(tags = tags, onEdit = { editingTags = true })

            if (details == null) {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 2.5.dp)
                }
            } else {
                // File
                DetailCard {
                    DetailRows(
                        listOfNotNull(
                            "Name" to details.fileName,
                            "Album" to details.album,
                            details.folder?.let { "Folder" to it },
                            details.type?.let { "Type" to it },
                            details.resolution?.let { "Size" to it },
                            details.fileSize?.let { "File size" to it },
                            details.added?.let { "Added" to it },
                            details.modified?.let { "Modified" to it },
                        ),
                    )
                }

                // Camera
                if (details.camera != null || details.lens != null || details.settings != null || details.software != null) {
                    DetailCard {
                        DetailRows(
                            listOfNotNull(
                                details.camera?.let { "Camera" to it },
                                details.lens?.let { "Lens" to it },
                                details.settings?.let { "Settings" to it },
                                details.software?.let { "Software" to it },
                            ),
                        )
                    }
                }

                // Location
                DetailCard {
                    val loc = details.location
                    if (loc != null) {
                        val (lat, lon) = loc
                        val text = String.format(
                            Locale.US, "%.5f° %s, %.5f° %s",
                            abs(lat), if (lat >= 0) "N" else "S",
                            abs(lon), if (lon >= 0) "E" else "W",
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Location", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
                                Text(text, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                            }
                            TextButton(onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon")))
                                }
                            }) { Text("Open in Maps") }
                        }
                    } else {
                        DetailRows(listOf("Location" to "Not available"))
                    }
                }
            }
        }
    }
}

/** "Add Tags" until the photo has some; then the tags as chips with an Edit button. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagsCard(tags: List<String>, onEdit: () -> Unit) {
    DetailCard {
        if (tags.isEmpty()) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.rounded_tag_24), null, Modifier.size(20.dp), tint = Color.White.copy(alpha = 0.85f))
                Spacer(Modifier.width(12.dp))
                Text("Add Tags", color = Color.White, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Icon(painterResource(R.drawable.rounded_add_24), null, Modifier.size(20.dp), tint = Color.White.copy(alpha = 0.6f))
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Tags",
                        color = Color.White.copy(alpha = 0.6f),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onEdit) { Text("Edit") }
                }
                FlowRow(
                    Modifier.padding(end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tags.forEach { TagChip(it) }
                }
            }
        }
    }
}

@Composable
private fun TagChip(text: String, onRemove: (() -> Unit)? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 12.dp, end = if (onRemove != null) 6.dp else 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        if (onRemove != null) {
            Spacer(Modifier.width(4.dp))
            Icon(
                painterResource(R.drawable.rounded_close_24), "Remove $text",
                Modifier.size(18.dp).clip(CircleShape).clickable(onClick = onRemove).padding(1.dp),
                tint = Color.White.copy(alpha = 0.8f),
            )
        }
    }
}

/**
 * Add / remove the tags of one photo. Type a tag and press the keyboard's done key (or a comma) to add it, tap the x
 * on a chip to remove it, tap a suggestion to reuse a tag from another photo. The check button saves.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagEditorDialog(
    initial: List<String>,
    suggestions: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val tags = remember { mutableStateListOf<String>().apply { addAll(initial) } }
    var input by remember { mutableStateOf("") }

    fun commit(text: String) {
        val added = splitTagInput(text)
        if (added.isEmpty()) return
        val merged = cleanTags(tags + added)
        tags.clear(); tags.addAll(merged)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(PanelColor)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Tags", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

            OutlinedTextField(
                value = input,
                onValueChange = { v ->
                    if (v.contains(',') || v.contains('\n')) { commit(v); input = "" } else input = v.take(MAX_TAG_LENGTH)
                },
                placeholder = { Text("Add a tag", color = Color.White.copy(alpha = 0.45f)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { commit(input); input = "" }),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color.White,
                    focusedBorderColor = Color.White.copy(alpha = 0.6f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                ),
            )

            if (tags.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tags.toList().forEach { t -> TagChip(t, onRemove = { tags.remove(t) }) }
                }
            }

            // Tags used on other photos (not on this one yet), most used first
            val typed = input.trim().lowercase()
            val offered = suggestions
                .filter { s -> tags.none { it.equals(s, ignoreCase = true) } && (typed.isEmpty() || s.lowercase().contains(typed)) }
                .take(12)
            if (offered.isNotEmpty()) {
                Text("Your tags", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    offered.forEach { s -> TagChip(s, onClick = { commit(s) }) }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                TextButton(onClick = {
                    // Whatever is still in the field counts too
                    val all = cleanTags(tags + splitTagInput(input))
                    onSave(all)
                    onDismiss()
                }) { Text("Save", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun DetailCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.08f)),
        content = content,
    )
}

@Composable
private fun DetailRows(rows: List<Pair<String, String>>) {
    rows.forEachIndexed { i, (label, value) ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                label,
                color = Color.White.copy(alpha = 0.6f),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.width(92.dp),
            )
            Text(
                value,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
        }
        if (i < rows.lastIndex) {
            HorizontalDivider(Modifier.padding(start = 16.dp), color = Color.White.copy(alpha = 0.08f))
        }
    }
}

// ───────────────────────────── Zoom ─────────────────────────────

/**
 * Pinch to zoom (1x to 5x) around the fingers, drag to pan, double-tap to zoom in and out,
 * swipe up with one finger at 1x to open the details, swipe down to close.
 *
 *  - one finger at 1x is NOT consumed horizontally, so you can still swipe to the next photo
 *  - the zoom is kept around the fingers, and the photo can't be dragged out of view
 *  - zoom never goes below 1x
 */
@Composable
private fun ZoomableImage(
    model: Any?,
    contentDescription: String?,
    onTap: () -> Unit,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    onZoomChanged: (Boolean) -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(scale > 1.01f) { onZoomChanged(scale > 1.01f) }

    /** Keeps the zoomed photo from being dragged completely out of the screen. */
    fun clamp(o: Offset, s: Float, width: Float, height: Float): Offset {
        val maxX = width * (s - 1f) / 2f
        val maxY = height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    Box(
        Modifier
            .fillMaxSize()
            // Swipe up (single finger, not zoomed) -> details, swipe down -> close. Only vertical movement is consumed,
            // so the pager's horizontal swipe is untouched.
            .pointerInput(Unit) {
                val threshold = 56.dp.toPx()
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var total = Offset.Zero
                    var fired = false
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.size > 1 || scale > 1.01f || event.changes.any { it.isConsumed }) break
                        val change = event.changes.first()
                        total += change.positionChange()
                        if (!fired && abs(total.y) > threshold && abs(total.y) > abs(total.x) * 1.5f) {
                            fired = true
                            if (total.y < 0f) onSwipeUp() else onSwipeDown()
                        }
                        if (fired) change.consume()
                    } while (event.changes.any { it.pressed })
                }
            }
            // Taps: single tap toggles the controls, double tap zooms in / out
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tapAt ->
                        scope.launch {
                            val fromScale = scale
                            val fromOffset = offset
                            val toScale = if (fromScale > 1.05f) 1f else 2.5f
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val center = Offset(w / 2f, h / 2f)
                            val toOffset =
                                if (toScale == 1f) Offset.Zero
                                else clamp((center - tapAt) * (toScale - 1f), toScale, w, h)
                            animate(0f, 1f, animationSpec = tween(260)) { f, _ ->
                                scale = lerp(fromScale, toScale, f)
                                offset = lerpOffset(fromOffset, toOffset, f)
                            }
                        }
                    },
                )
            }
            // Pinch + pan
            .pointerInput(Unit) {
                detectZoomAndPan(isZoomed = { scale > 1.01f }) { centroid, pan, zoomChange ->
                    val newScale = (scale * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    if (newScale <= 1.01f) {
                        scale = 1f
                        offset = Offset.Zero
                    } else {
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val ratio = newScale / scale
                        val center = Offset(w / 2f, h / 2f)
                        // Keep the point under the fingers where it is while the scale changes
                        val moved = offset * ratio + (centroid - center) * (1f - ratio) + pan
                        scale = newScale
                        offset = clamp(moved, newScale, w, h)
                    }
                }
            },
    ) {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}

/**
 * Like detectTransformGestures, but it only takes the gesture over when it is a pinch (2+ fingers)
 * or the photo is already zoomed. A single finger at 1x is left alone so the pager can swipe.
 */
private suspend fun PointerInputScope.detectZoomAndPan(
    isZoomed: () -> Boolean,
    onGesture: (centroid: Offset, pan: Offset, zoom: Float) -> Unit,
) {
    awaitEachGesture {
        var zoom = 1f
        var pan = Offset.Zero
        var pastTouchSlop = false
        val touchSlop = viewConfiguration.touchSlop

        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            val canceled = event.changes.any { it.isConsumed }
            if (!canceled) {
                val zoomChange = event.calculateZoom()
                val panChange = event.calculatePan()

                if (!pastTouchSlop) {
                    zoom *= zoomChange
                    pan += panChange
                    val centroidSize = event.calculateCentroidSize(useCurrent = false)
                    val zoomMotion = abs(1f - zoom) * centroidSize
                    val panMotion = pan.getDistance()
                    if (zoomMotion > touchSlop || panMotion > touchSlop) pastTouchSlop = true
                }

                if (pastTouchSlop) {
                    val takeOver = event.changes.size > 1 || isZoomed()
                    if (takeOver) {
                        val centroid = event.calculateCentroid(useCurrent = false)
                        if (zoomChange != 1f || panChange != Offset.Zero) {
                            onGesture(centroid, panChange, zoomChange)
                        }
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                }
            }
        } while (!canceled && event.changes.any { it.pressed })
    }
}