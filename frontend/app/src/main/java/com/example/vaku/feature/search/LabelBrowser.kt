package com.example.vaku.feature.search

import com.example.vaku.ui.theme.VakuShape
import com.example.vaku.ui.theme.isDark
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.example.vaku.ui.selection.SelectionBadge
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.offset
import com.example.vaku.R
import com.example.vaku.ui.components.GlassIconButton
import com.example.vaku.ui.components.GlassPill
import com.example.vaku.ui.components.blockTouchesBehind
import com.example.vaku.ui.components.hazeHeaderBlur
import com.example.vaku.ui.components.rememberHeaderBlurStyle
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val String.title: String get() = replaceFirstChar { it.uppercase() }

/** Keeps the ticked labels of the label sheet over rotation (a Set is not saveable as it is). */
private val LabelSetSaver = Saver<Set<String>, ArrayList<String>>(save = { ArrayList(it) }, restore = { it.toSet() })

@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) = Row(
    // The padding sits inside the scroll area, so the glass shadow of the chips isn't cut off
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    content = content,
)

/** Sort, labels, tags and year chips, plus the label sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterBar(state: SearchUiState, onFilters: (SearchFilters) -> Unit, onLabels: () -> Unit) {
    val f = state.filters
    // The in-app light / dark switch decides the background colour, so the glass follows it
    val dark = MaterialTheme.colorScheme.isDark
    Column(Modifier.padding(horizontal = 12.dp)) {
        ChipRow {
            Menu(f.sort.title, dark) { close ->
                PhotoSort.entries.forEach { s ->
                    DropdownMenuItem({ Text(s.title) }, { onFilters(f.copy(sort = s)); close() })
                }
            }
            val indexing = state.indexing
            FilterPill(
                text = when {
                    // Not tappable until every photo is analysed: shows how far it is instead
                    !indexing.complete -> if (indexing.total > 0) "Labels · ${indexing.done * 100 / indexing.total}%" else "Labels"
                    f.labels.isEmpty() -> "Labels"
                    else -> "Labels · ${f.labels.size}"
                },
                dark = dark,
                selected = f.labels.isNotEmpty(),
                enabled = indexing.complete,
                onClick = onLabels,
            )
            if (state.catalog.tags.isNotEmpty()) {
                Menu(if (f.tags.isEmpty()) "Tags" else "Tags · ${f.tags.size}", dark, selected = f.tags.isNotEmpty()) { _ ->
                    state.catalog.tags.forEach { t ->
                        DropdownMenuItem(
                            { Text(if (t in f.tags) "✓ $t" else t) },
                            { onFilters(f.copy(tags = if (t in f.tags) f.tags - t else f.tags + t)) },
                        )
                    }
                }
            }
            Menu(f.year?.toString() ?: "Date", dark, selected = f.year != null) { close ->
                DropdownMenuItem({ Text("Any date") }, { onFilters(f.copy(year = null)); close() })
                state.catalog.years.forEach { y ->
                    DropdownMenuItem({ Text("$y") }, { onFilters(f.copy(year = y)); close() })
                }
            }
        }
    }
}

// Label sheet header sizes. The title row, the search pill and the close button are all 48dp tall.
private val HeaderTop = 8.dp
private val HeaderRow = 48.dp
private val HeaderGap = 8.dp
private val HeaderBottom = 12.dp
/** The "Most photos" / "Clear" line under the title. */
private val HeaderActions = 40.dp
/** How far the title and actions scroll away before "Find a label" sticks. */
private val HeaderCollapse = HeaderRow + HeaderActions + HeaderGap
private val HeaderExpanded = HeaderTop + HeaderCollapse + HeaderRow + HeaderBottom
private val LabelCardHeight = 68.dp
private val LabelGridGap = 8.dp

/** Lives outside the photo grid, so it stays open while the results change under it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabelSheet(
    state: SearchUiState,
    dark: Boolean,
    onFilters: (SearchFilters) -> Unit,
    onPreview: (Set<String>?) -> Unit,
    onDismiss: () -> Unit,
) {
    val f = state.filters
    val counts = state.catalog.labelCounts
    // Ticking a label only changes this draft. The filter is applied with "Show n photos"; closing the sheet drops the draft.
    var draft by rememberSaveable(stateSaver = LabelSetSaver) { mutableStateOf(f.labels) }
    LaunchedEffect(draft) { onPreview(draft) }
    DisposableEffect(Unit) { onDispose { onPreview(null) } }
    var find by rememberSaveable { mutableStateOf("") }
    var byCount by rememberSaveable { mutableStateOf(true) }
    // A selected label stays listed even if its photos are gone, so it can be unticked
    val names = remember(counts, draft, find, byCount) {
        (counts.keys + draft).filter { it.contains(find.trim(), ignoreCase = true) }
            .let { l -> if (byCount) l.sortedByDescending { counts[it] ?: 0 } else l.sorted() }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // Slides the sheet down first, then removes it
    val close: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion { if (!sheetState.isVisible) onDismiss() }
    }

    // The sheet is its own window, so it needs its own Haze state
    val hazeState = rememberHazeState()
    val headerBlurStyle = rememberHeaderBlurStyle()
    val background = MaterialTheme.colorScheme.background
    val gridState = rememberLazyGridState()
    val showGrid = state.catalog.ready && names.isNotEmpty()


    // Pixels of the title row that have scrolled away. Only read during layout, so scrolling doesn't recompose.
    fun Density.collapsed(): Int {
        val max = HeaderCollapse.roundToPx()
        if (!showGrid) return 0
        // The header is taller than one row of cards, so count the rows already passed (3 cards per row)
        val passed = gridState.firstVisibleItemIndex / 3 * (LabelCardHeight.roundToPx() + LabelGridGap.roundToPx())
        return (passed + gridState.firstVisibleItemScrollOffset).coerceAtMost(max)
    }
    fun Density.progress(): Float = collapsed().toFloat() / HeaderCollapse.roundToPx()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // No swipe to close: scrolling the labels can't drag the sheet down
        sheetGesturesEnabled = false,
        dragHandle = null,
        // Same colour as the header's tint, so the blur blends in like on Home
        containerColor = background,
    ) {
        Column(Modifier.fillMaxHeight(0.85f)) {
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                // Everything the header blurs is drawn inside hazeSource, including the background
                Box(Modifier.fillMaxSize().hazeSource(state = hazeState).background(background)) {
                    when {
                        !state.catalog.ready -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        names.isEmpty() -> Text(
                            if (counts.isEmpty()) "Labels appear here as your photos are analysed." else "No label matches.",
                            Modifier.padding(start = 16.dp, end = 16.dp, top = HeaderExpanded + 8.dp),
                        )
                        // Three photo cards per row. Lazy, so only the ones on screen load
                        else -> LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(LabelGridGap),
                            verticalArrangement = Arrangement.spacedBy(LabelGridGap),
                            // Starts below the header, then scrolls up behind it
                            contentPadding = PaddingValues(
                                start = 16.dp, end = 16.dp, top = HeaderExpanded, bottom = 8.dp,
                            ),
                        ) {
                            // No key on purpose: with keys the grid follows its old first item to its new place when the
                            // sort changes, which jumps the list (and flashes the header). By position, the scroll stays put.
                            items(names) { key ->
                                LabelCard(key.title, counts[key] ?: 0, key in draft) {
                                    draft = if (key in draft) draft - key else draft + key
                                }
                            }
                        }
                    }
                }

                // Floating header: a sibling of the backdrop, NOT a child
                Box(
                    Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val height = HeaderExpanded.roundToPx() - collapsed()
                            val placeable = measurable.measure(
                                constraints.copy(minHeight = height, maxHeight = height),
                            )
                            layout(placeable.width, height) { placeable.place(0, 0) }
                        }
                        .blockTouchesBehind()
                        .hazeHeaderBlur(hazeState, headerBlurStyle),
                ) {
                    // Title row: scrolls away and fades
                    Row(
                        Modifier
                            .offset { IntOffset(0, HeaderTop.roundToPx() - collapsed()) }
                            .graphicsLayer { alpha = (1f - progress() * 1.5f).coerceAtLeast(0f) }
                            .fillMaxWidth()
                            .height(HeaderRow)
                            .padding(start = 16.dp, end = 56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Labels", style = MaterialTheme.typography.titleLarge)
                    }
                    // Sort and clear, on their own line: scrolls away with the title
                    Row(
                        Modifier
                            .offset { IntOffset(0, (HeaderTop + HeaderRow).roundToPx() - collapsed()) }
                            .graphicsLayer { alpha = (1f - progress() * 1.5f).coerceAtLeast(0f) }
                            .fillMaxWidth()
                            .height(HeaderActions)
                            // The buttons have their own inner padding, so their text lines up with the title
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { byCount = !byCount }, shape = CircleShape) { Text(if (byCount) "Most photos" else "A–Z") }
                        TextButton(onClick = { draft = emptySet() }, shape = CircleShape) { Text("Clear") }
                    }
                    // The same glass pill as the search bar. Sticks at the top and makes room for the close icon.
                    val focus = LocalFocusManager.current
                    SearchField(
                        dark = dark,
                        query = find,
                        onQueryChange = { find = it },
                        onSearch = { focus.clearFocus() },
                        placeholder = "Find a label",
                        outer = Modifier
                            .padding(horizontal = 16.dp)
                            .offset { IntOffset(0, (HeaderTop + HeaderCollapse).roundToPx() - collapsed()) }
                            .layout { measurable, constraints ->
                                val room = (HeaderRow.toPx() * progress()).roundToInt()
                                val placeable = measurable.measure(constraints.offset(horizontal = -room))
                                layout(constraints.maxWidth, placeable.height) { placeable.place(0, 0) }
                            },
                    )
                    // Always in the same corner
                    // Same round glass button as the rest of the app (and the search field's glass)
                    GlassIconButton(
                        icon = R.drawable.rounded_close_24,
                        contentDescription = "Close",
                        isDark = dark,
                        onClick = close,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = HeaderTop, end = 8.dp),
                        size = HeaderRow,
                    )
                }
            }
            // What the ticked labels would show (the list behind only changes when this is pressed)
            val shown = state.previewCount ?: state.results.size
            Button(
                onClick = { onFilters(f.copy(labels = draft)); close() },
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                shape = CircleShape,
            ) {
                Text(
                    when {
                        draft.isEmpty() && shown == 0 -> "Show photos"
                        shown == 1 -> "Show 1 photo"
                        else -> "Show $shown photos"
                    },
                )
            }
        }
    }
}

@Composable
private fun LabelCard(name: String, count: Int, selected: Boolean, onToggle: () -> Unit) {
    val shape = VakuShape.Control
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier.fillMaxWidth().height(LabelCardHeight).clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        LabelArt(name, Modifier.fillMaxSize())
        // Drawn over the art: darkens it for the text, and takes the tap
        Box(
            Modifier.matchParentSize()
                .background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f)))
                .then(if (selected) Modifier.border(3.dp, accent, shape) else Modifier)
                .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() }),
        )
        // Same tick circle and corner as the home grid, on picked cards only
        if (selected) {
            SelectionBadge(selected, Modifier.align(Alignment.TopStart).padding(6.dp))
        }
        if (count > 1) {
            Text(
                count.toString(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        }
        Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
            Text(
                name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
}

/** A chip in the same glass as the round glass buttons. A picked filter shows in the accent colour. */
@Composable
private fun FilterPill(text: String, dark: Boolean, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    GlassPill(dark, Modifier.alpha(if (enabled) 1f else 0.5f), onClick = if (enabled) onClick else null) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else null,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun Menu(
    title: String,
    dark: Boolean,
    selected: Boolean = false,
    items: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterPill("$title ▾", dark, selected) { open = true }
        DropdownMenu(open, { open = false }) { items { open = false } }
    }
}