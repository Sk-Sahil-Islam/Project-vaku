package com.example.vaku.feature.search

import androidx.compose.foundation.layout.navigationBarsPadding
import com.example.vaku.ui.components.rememberNotifier
import com.example.vaku.ui.components.VakuSnackbarHost
import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.delay
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.CompositingStrategy
import kotlinx.coroutines.flow.first
import com.example.vaku.domain.model.LabelProgress
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.ui.components.SEARCH_CLOSE_MS
import androidx.compose.runtime.State
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.Transition
import com.example.vaku.ui.components.SEARCH_OPEN_MS
import com.example.vaku.ui.components.SearchMorph
import com.example.vaku.ui.components.rememberReduceMotion
import com.example.vaku.ui.components.Motion
import kotlin.math.roundToInt
import androidx.compose.ui.util.lerp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import com.example.vaku.ui.components.blockTouchesBehind
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.ui.components.CenteredMessage
import com.example.vaku.ui.components.GlassIconButton
import com.example.vaku.ui.components.MediaThumbnail
import com.example.vaku.feature.viewer.LibraryPhotoViewer
import com.example.vaku.ui.components.glass
import com.example.vaku.ui.components.EmptyArt
import com.example.vaku.ui.components.EmptyArtCanvas
import com.example.vaku.ui.components.hazeHeaderBlur
import com.example.vaku.ui.components.rememberHeaderBlurStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue as setStateValue

// ───────────────────────────── Screen ─────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    hazeState: HazeState, // same state as the other screens
    dark: Boolean, // the in-app switch, not the system theme
    onBack: () -> Unit,
    /** The screen transition this screen is part of (NavHost's AnimatedContentScope.transition). */
    transition: Transition<EnterExitState>,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    var labelSheet by rememberSaveable { mutableStateOf(false) }
    // Labels can be picked only when every photo is analysed: before that, a label would miss photos.
    // If the analysis starts again (new photos) while the sheet is open, the sheet closes.
    val labelsReady = state.indexing.complete
    LaunchedEffect(labelsReady) { if (!labelsReady) labelSheet = false }
    if (labelSheet && labelsReady) {
        LabelSheet(state, dark, viewModel::onFilters, viewModel::onLabelPreview) { labelSheet = false }
    }

    // 0 = Home, 1 = Search fully open. Tied to the screen transition, so it also runs backwards when Search closes
    // (and follows the finger during Android's back-swipe preview). Only ever read inside draw / layout lambdas, so the
    // screen itself does not recompose on every frame.
    // The progress itself is linear (and a little quicker on the way out); every element applies its own easing to its own
    // part of it. That keeps the pieces moving at different speeds, so they read as a sequence instead of all landing at once.
    val open = transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) tween(SEARCH_OPEN_MS, easing = LinearEasing)
            else tween(SEARCH_CLOSE_MS, easing = LinearEasing)
        },
        label = "searchOpen",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val backdrop = MaterialTheme.colorScheme.background

    // Search's field takes over from the Home pill, so Home's pill is hidden while this screen is open. It comes back
    // when the field is nearly home again on the way out (the two overlap for a moment, so it looks like one pill), and
    // is hidden again if a back-swipe is cancelled.
    DisposableEffect(Unit) {
        SearchMorph.pillHidden = true
        onDispose { SearchMorph.pillHidden = false }
    }
    LaunchedEffect(Unit) {
        var wasOpen = false
        snapshotFlow { open.value }.collect { v ->
            if (v >= 0.5f) {
                wasOpen = true
                SearchMorph.pillHidden = true
            } else if (wasOpen && v < 0.08f) {
                SearchMorph.pillHidden = false
            }
        }
    }

    // The header floats over the content, so its measured height becomes the content's top padding
    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }
    val bottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp

    // The start page is built one frame after the first one, so the very first frame of the animation (when the screen is
    // created, which is the heaviest) has less to do. It is invisible for the first moments anyway.
    var bodyReady by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val notify = rememberNotifier(snackbar)

    // The viewer gets its own copy of the list: while photos are still being analysed the results change under it, and a
    // pager whose page count shrinks while it is open crashes (IndexOutOfBounds).
    var viewerPhotos by remember { mutableStateOf(emptyList<MediaImage>()) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        bodyReady = true
    }

    Box(modifier.fillMaxSize()) {
        // Everything the header should blur is drawn INSIDE hazeSource, including the background
        Box(
            Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                // Fades in over Home, so Home's grid melts away instead of being cut off
                .drawBehind { drawRect(backdrop, alpha = ease(Glide, open.value, 0.04f, 0.55f)) },
        ) {
            when {
                !bodyReady -> Unit
                !state.loaded -> Unit

                // Nothing searched yet: recent searches and a prompt instead of the whole gallery
                !state.searching -> SearchStart(
                    state = state,
                    modifier = Modifier.fillMaxSize().padding(top = headerHeight, bottom = bottomPadding),
                    onRecent = { viewModel.onSuggestionClick(it); focus.clearFocus() },
                    onClearRecent = {
                        val cleared = state.recent
                        viewModel.clearRecent()
                        notify("Recent searches cleared") { viewModel.restoreRecent(cleared) }
                    },
                    onRemoveRecent = viewModel::removeRecent,
                )

                state.results.isEmpty() -> Column(Modifier.fillMaxSize().padding(top = headerHeight)) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        CenteredMessage(
                            title = if (state.indexing.running) "Still looking through your photos" else "No matches",
                            body = if (state.indexing.running) "Matches show up here as photos are indexed."
                            else "Try removing a filter or changing the search.",
                            actionLabel = "Clear all",
                            onAction = { viewModel.onQueryChange(""); viewModel.onFilters(SearchFilters()) },
                            art = EmptyArt.NoResults,
                        )
                    }
                }

                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = headerHeight, bottom = bottomPadding),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    item(key = "count", span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "%,d photos".format(state.results.size),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    items(state.results, key = { it.id }) { photo ->
                        MediaThumbnail(
                            uri = photo.uri,
                            contentDescription = photo.name,
                            hero = 0.dp,
                            modifier = Modifier
                                .animateItem()
                                .aspectRatio(1f)
                                .clickable {
                                    focus.clearFocus()
                                    viewerPhotos = state.results
                                    viewModel.openViewer(viewerPhotos.indexOfFirst { it.id == photo.id })
                                },
                        )
                    }
                }
            }
        }

        // Sibling of the backdrop, NOT a child
        SearchHeader(
            hazeState = hazeState,
            dark = dark,
            query = viewModel.queryText,
            onQueryChange = viewModel::onQueryChange,
            onSearch = { viewModel.onSubmit(); focus.clearFocus() },
            onBack = onBack,
            focusRequester = focusRequester,
            open = open,
            filterBar = { FilterBar(state, viewModel::onFilters) { labelSheet = true } },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { headerPx = it.height },
        )

        // Pinned to the bottom (ring, capsule or sheet), over the grid and header. It also plays the "all done" animation
        IndexingCapsule(
            progress = state.indexing,
            dark = dark,
            bottomPadding = bottomPadding,
            modifier = Modifier.fillMaxSize(),
        )

        // Above the keyboard when it is open
        VakuSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding())
    }

    state.viewerIndex?.let { index ->
        if (index in viewerPhotos.indices) {
            LibraryPhotoViewer(photos = viewerPhotos, startIndex = index, onDismiss = viewModel::closeViewer)
        }
    }
}

// ───────────────────────────── Start page ─────────────────────────────

/** What Search shows before anything is searched: the recent searches and a prompt to search (the filter chips live in the header). */
@Composable
private fun SearchStart(
    state: SearchUiState,
    onRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
    onRemoveRecent: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        if (state.recent.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                SearchPrompt(state.query.trim())
            }
        } else {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Recent searches",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(onClick = onClearRecent, shape = CircleShape) { Text("Clear") }
                }
                state.recent.forEach { text ->
                    Row(
                        Modifier.fillMaxWidth().height(48.dp).clickable { onRecent(text) }.padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painterResource(R.drawable.rounded_history_24), null,
                            Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(16.dp))
                        Text(text, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                        IconButton(onClick = { onRemoveRecent(text) }) {
                            Icon(
                                painterResource(R.drawable.rounded_close_24), "Remove $text from recent searches",
                                Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                    SearchPrompt(state.query.trim())
                }
            }
        }
    }
}

/** The text that asks the person to search. [typed] is what is in the box but has not been sent yet. */
@Composable
private fun SearchPrompt(typed: String) {
    Column(Modifier.padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        EmptyArtCanvas(EmptyArt.Search, width = 150.dp)
        Spacer(Modifier.height(10.dp))
        Text("Search your photos", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            if (typed.isEmpty()) "Try a label like “beach”, a tag, a date or a file name, then press search."
            else "Press search to look for “$typed”.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

// ───────────────────────────── Header ─────────────────────────────

@Composable
private fun SearchHeader(
    hazeState: HazeState,
    dark: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onBack: () -> Unit,
    focusRequester: FocusRequester,
    open: State<Float>,
    filterBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val headerBlurStyle = rememberHeaderBlurStyle()

    Box(
        modifier
            .fillMaxWidth()
            .blockTouchesBehind(),
    ) {
        // Real blur of whatever scrolls behind the header (status bar area included). It fades in with the screen, so
        // there is no frosted band over Home in the first frame.
        Box(
            Modifier
                .matchParentSize()
                // Only near the end: the blur is the most expensive part of the screen, and while it is invisible
                // (alpha 0) it costs nothing, so the first frames of the animation stay light
                .graphicsLayer { alpha = seg(open.value, 0.75f, 1f) }
                .hazeHeaderBlur(hazeState, headerBlurStyle),
        )
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The back arrow grows in from the left as the pill moves aside for it
                Box(
                    Modifier.graphicsLayer {
                        val grow = ease(Glide, open.value, 0f, 0.7f)
                        alpha = ease(Smooth, open.value, 0.08f, 0.45f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha // no offscreen buffer for a fading glass button
                        val sc = 0.6f + 0.4f * grow
                        scaleX = sc
                        scaleY = sc
                        translationX = -16.dp.toPx() * (1f - grow)
                    },
                ) {
                    GlassIconButton(R.drawable.rounded_arrow_back_ios_24, "Back", dark, onBack)
                }
                Spacer(Modifier.width(12.dp))
                SearchField(
                    dark = dark,
                    query = query,
                    onQueryChange = onQueryChange,
                    onSearch = onSearch,
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                    outer = Modifier.morphFromPill(open),
                )
            }
            // Sort / Labels / Tags / Date: part of the header, so they stay put while the photos scroll under them
            Box(Modifier.graphicsLayer { alpha = ease(Smooth, open.value, 0.3f, 0.8f) }) { filterBar() }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/** Glass search pill, same look as the one on Home. */
@Composable
internal fun SearchField(
    dark: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    /** Goes on the visible pill itself ([modifier] only reaches the text box inside it). */
    outer: Modifier = Modifier,
    placeholder: String = "Search album, month, year…",
) {
    val colors = MaterialTheme.colorScheme
    // The box keeps the cursor. Text set from outside (a recent search, clear) puts the cursor at its end
    var field by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    if (field.text != query) field = TextFieldValue(query, TextRange(query.length))

    Row(
        outer
            .fillMaxWidth()
            .height(48.dp)
            .glass(CircleShape, dark)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.rounded_search_24), null,
            Modifier.size(22.dp), tint = colors.onSurface.copy(alpha = 0.72f),
        )
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface.copy(alpha = 0.55f),
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = field,
                onValueChange = {
                    val textChanged = it.text != field.text // false when only the cursor moved
                    field = it
                    if (textChanged) onQueryChange(it.text)
                },
                modifier = modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(40.dp)) {
                Icon(
                    painterResource(R.drawable.rounded_close_24), "Clear search",
                    Modifier.size(20.dp), tint = colors.onSurface.copy(alpha = 0.72f),
                )
            }
        }
    }
}

// ───────────────────────────── Opening animation ─────────────────────────────

private fun seg(p: Float, from: Float, to: Float) = ((p - from) / (to - from)).coerceIn(0f, 1f)

/** The part of the progress between [from] and [to], shaped by [easing]. */
private fun ease(easing: Easing, p: Float, from: Float, to: Float) = easing.transform(seg(p, from, to))

/** Quick start, long soft landing: things that move into place. */
private val Smooth = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Gentler start and end: the pill and the backdrop. */
private val Glide = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

/** Items of the start page come up one after another once the screen is opening. [index] is their place in the order. */
private fun Modifier.rise(index: Int, open: State<Float>): Modifier = graphicsLayer {
    val k = ease(Smooth, open.value, 0.22f + index * 0.07f, 0.62f + index * 0.07f)
    alpha = k
    compositingStrategy = CompositingStrategy.ModulateAlpha
    translationY = (1f - k) * 16.dp.toPx()
}

/**
 * Makes this the Home search pill that grew into a field: it starts exactly where the pill was (same position and size)
 * and widens / moves into its own place while the back arrow makes room. The pill underneath is covered by Search's
 * backdrop, and the two overlap while the field fades in, so the hand-over is not visible. Without a recorded pill
 * (Search opened some other way) the field simply fades in where it belongs.
 */
@Composable
private fun Modifier.morphFromPill(open: State<Float>): Modifier {
    val pill = remember { SearchMorph.pillBounds }
    var slot by remember { mutableStateOf<Offset?>(null) } // where the field finally sits, in the window
    return this
        .onGloballyPositioned { slot = it.positionInWindow() }
        .layout { measurable, constraints ->
            val m = ease(Glide, open.value, 0f, 0.72f)
            val s = slot
            if (pill == null || s == null || m >= 1f || constraints.maxWidth == Constraints.Infinity) {
                val p = measurable.measure(constraints)
                layout(p.width, p.height) { p.placeRelative(0, 0) }
            } else {
                val finalW = constraints.maxWidth
                val finalH = measurable.minIntrinsicHeight(finalW)
                val w = lerp(pill.width, finalW.toFloat(), m).roundToInt().coerceAtLeast(1)
                val h = lerp(pill.height, finalH.toFloat(), m).roundToInt().coerceAtLeast(1)
                val p = measurable.measure(Constraints.fixed(w, h))
                layout(finalW, finalH) {
                    p.placeRelative(
                        ((pill.left - s.x) * (1f - m)).roundToInt(),
                        ((pill.top - s.y) * (1f - m)).roundToInt(),
                    )
                }
            }
        }
        .graphicsLayer {
            alpha = seg(open.value, 0f, 0.1f)
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
}