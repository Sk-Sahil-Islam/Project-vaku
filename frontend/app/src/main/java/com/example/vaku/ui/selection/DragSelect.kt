package com.example.vaku.ui.selection

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import com.example.vaku.ui.components.glass

/** Remembers one drag-select gesture: where it started, what was selected before, and whether it adds or removes. */
private class DragSession {
    var anchor = -1
    var last = -1
    var base: Set<Long> = emptySet()
    var adding = true
    var pointer = Offset.Zero
    var startY = 0f   // where the finger landed, so edge scrolling can tell if it moved toward an edge
    var active by mutableStateOf(false)
}

/** What a touch turned out to be, decided in the first moments after the finger lands. */
private enum class Intent { Tap, Scroll, Sweep, LongPress, Cancelled }

/**
 * iPhone-Photos style selection for a photo grid whose photo items use the photo id (a Long) as their key.
 *
 *  - While selecting: touch a photo and swipe sideways to sweep-select. Every photo between the one you started
 *    on and the one under your finger is selected (glide back and they are un-selected again). Starting on an
 *    already selected photo does the opposite: sweeping un-selects. A mostly vertical swipe just scrolls the grid.
 *    Once a sweep has begun the finger may move in any direction and it keeps selecting.
 *  - Not selecting yet: press and hold a photo to start selecting, then glide over others.
 *  - Near the top / bottom edge the grid scrolls on its own (faster the closer to the edge) so a long run can be
 *    selected in one go.
 *  - A plain tap on a photo calls [onTap]. Because this modifier owns all of these gestures, the photo tiles must
 *    NOT have their own clickable / long-click (that would swallow the drag).
 *
 * @param orderedIds   ids of all photos in the order they appear on screen
 * @param isSelectable photos that can't be chosen (e.g. already uploaded) are skipped, not blocked
 * @param selecting    whether selection mode is on (swipe-to-select needs no long-press while it is)
 * @param topInset     height of the glass header drawn over the top of the grid
 */
@Composable
fun Modifier.gridDragSelect(
    gridState: LazyGridState,
    orderedIds: List<Long>,
    isSelectable: (Long) -> Boolean,
    selection: () -> Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    onTap: (Long) -> Unit,
    selecting: () -> Boolean = { selection().isNotEmpty() },
    topInset: Dp = 0.dp,
): Modifier = dragSelectCore(
    scrollState = gridState,
    viewportHeight = { gridState.layoutInfo.viewportSize.height },
    hitTest = { pos ->
        val info = gridState.layoutInfo
        // Item offsets are measured from the start of the content, i.e. they don't include the content
        // padding (the header height), so add it to get the position on screen.
        val top = info.beforeContentPadding
        info.visibleItemsInfo.firstOrNull {
            val key = it.key
            val y = it.offset.y + top
            key is Long &&
                    pos.x >= it.offset.x && pos.x < it.offset.x + it.size.width &&
                    pos.y >= y && pos.y < y + it.size.height
        }?.key as? Long
    },
    orderedIds = orderedIds,
    isSelectable = isSelectable,
    selection = selection,
    onSelectionChange = onSelectionChange,
    onTap = onTap,
    selecting = selecting,
    topInset = topInset,
)

/**
 * Same gesture for a [androidx.compose.foundation.lazy.LazyColumn] whose rows hold several photos of different sizes
 * (the album mosaic). A row isn't a photo, so every photo tile registers itself with [bounds] through
 * [dragSelectCell], and the finger is matched against those real on-screen rectangles.
 * Put this on the LazyColumn's modifier; everything else works as described on [gridDragSelect].
 */
@Composable
fun Modifier.listDragSelect(
    listState: LazyListState,
    bounds: DragSelectBounds,
    orderedIds: List<Long>,
    isSelectable: (Long) -> Boolean,
    selection: () -> Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    onTap: (Long) -> Unit,
    selecting: () -> Boolean = { selection().isNotEmpty() },
    topInset: Dp = 0.dp,
): Modifier = this
    // Gives the gesture's coordinate space (pointer positions are relative to this modifier) to the hit test
    .onGloballyPositioned { bounds.host = it }
    .dragSelectCore(
        scrollState = listState,
        viewportHeight = { listState.layoutInfo.viewportSize.height },
        hitTest = bounds::photoAt,
        orderedIds = orderedIds,
        isSelectable = isSelectable,
        selection = selection,
        onSelectionChange = onSelectionChange,
        onTap = onTap,
        selecting = selecting,
        topInset = topInset,
    )

/** Where each photo tile currently is on screen, for [listDragSelect]. Not Compose state: it is only read by gestures. */
class DragSelectBounds {
    internal var host: LayoutCoordinates? = null
    internal val cells = HashMap<Long, LayoutCoordinates>()

    internal fun photoAt(pos: Offset): Long? {
        val host = host?.takeIf { it.isAttached } ?: return null
        for ((id, cell) in cells) {
            if (!cell.isAttached) continue
            val topLeft = host.localPositionOf(cell, Offset.Zero)
            val size = cell.size
            if (pos.x >= topLeft.x && pos.x < topLeft.x + size.width &&
                pos.y >= topLeft.y && pos.y < topLeft.y + size.height
            ) return id
        }
        return null
    }
}

@Composable
fun rememberDragSelectBounds(): DragSelectBounds = remember { DragSelectBounds() }

/** Marks this tile as the photo [id] for [listDragSelect]. Apply it to the tile's outer (unscaled) box. */
@Composable
fun Modifier.dragSelectCell(bounds: DragSelectBounds, id: Long): Modifier {
    DisposableEffect(bounds, id) { onDispose { bounds.cells.remove(id) } }
    return onGloballyPositioned { bounds.cells[id] = it }
}

/** The gesture itself, independent of how the photos are laid out: [hitTest] says which photo is at a position. */
@Composable
private fun Modifier.dragSelectCore(
    scrollState: ScrollableState,
    viewportHeight: () -> Int,
    hitTest: (Offset) -> Long?,
    orderedIds: List<Long>,
    isSelectable: (Long) -> Boolean,
    selection: () -> Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    onTap: (Long) -> Unit,
    selecting: () -> Boolean,
    topInset: Dp,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val touchSlopPx = LocalViewConfiguration.current.touchSlop
    val session = remember { DragSession() }

    val currentOrder by rememberUpdatedState(orderedIds)
    val currentSelectable by rememberUpdatedState(isSelectable)
    val currentSelection by rememberUpdatedState(selection)
    val currentOnChange by rememberUpdatedState(onSelectionChange)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentSelecting by rememberUpdatedState(selecting)
    val indexById = remember(orderedIds) { orderedIds.withIndex().associate { it.value to it.index } }
    val currentIndexById by rememberUpdatedState(indexById)

    val currentHitTest by rememberUpdatedState(hitTest)
    val currentViewportHeight by rememberUpdatedState(viewportHeight)
    fun photoAt(pos: Offset): Long? = currentHitTest(pos)

    /** Selects / un-selects everything between the anchor and the photo at [pos]. Returns true if the selection changed. */
    fun applyAt(pos: Offset): Boolean {
        val id = photoAt(pos) ?: return false
        val idx = currentIndexById[id] ?: return false
        if (idx == session.last) return false
        session.last = idx
        val range = currentOrder.subList(min(session.anchor, idx), max(session.anchor, idx) + 1)
        val ids = range.filter(currentSelectable)
        val next = if (session.adding) session.base + ids else session.base - ids.toSet()
        if (next == currentSelection()) return false
        currentOnChange(next)
        return true
    }

    // Auto-scroll while the finger rests near the top or bottom edge during a sweep.
    // Speed is per second (not per frame) so it feels the same on 60 / 90 / 120 Hz screens, and it eases in:
    // slow at the edge of the zone, fastest at the very edge of the screen (or beyond it).
    val topInsetPx = with(density) { topInset.toPx() }
    val zonePx = with(density) { 72.dp.toPx() }
    val bottomZonePx = with(density) { 120.dp.toPx() }
    val maxSpeedPxPerSec = with(density) { 900.dp.toPx() }
    LaunchedEffect(session.active, topInsetPx) {
        if (!session.active) return@LaunchedEffect
        var prev = withFrameNanos { it }
        // An edge only starts scrolling once the finger has been outside its zone or has moved toward that edge.
        // Without this, holding a photo that sits in the top / bottom row would scroll before you moved at all.
        var topArmed = false
        var bottomArmed = false
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - prev) / 1_000_000_000f).coerceAtMost(0.05f)
            prev = now
            val height = currentViewportHeight()
            val y = session.pointer.y
            if (y >= topInsetPx + zonePx || y < session.startY - touchSlopPx) topArmed = true
            if (y <= height - bottomZonePx || y > session.startY + touchSlopPx) bottomArmed = true
            val direction = when {
                topArmed && y < topInsetPx + zonePx ->
                    -(1f - ((y - topInsetPx) / zonePx).coerceIn(0f, 1f))
                bottomArmed && y > height - bottomZonePx ->
                    ((y - (height - bottomZonePx)) / bottomZonePx).coerceIn(0f, 1f)
                else -> 0f
            }
            val speed = direction * abs(direction)   // quadratic ease: gentle start, quick finish
            if (speed != 0f) {
                scrollState.scrollBy(speed * maxSpeedPxPerSec * dt)
                applyAt(session.pointer)   // the photo under the finger changed even though it didn't move
            }
        }
    }

    return pointerInput(scrollState) {
        val slop = viewConfiguration.touchSlop
        val longPressMs = viewConfiguration.longPressTimeoutMillis

        awaitEachGesture {
            val down = awaitFirstDown()
            val startId = photoAt(down.position)
            val startIdx = startId?.let { currentIndexById[it] }
            val canStart = startId != null && startIdx != null && currentSelectable(startId)
            val wasSelecting = currentSelecting()

            // ── Phase 1: tap, scroll, sweep or long press? ──
            // Watched on the Initial pass so a sweep can claim the moves before the grid's own scrolling does.
            var intent: Intent? = null
            var lastChange = down
            withTimeoutOrNull(longPressMs) {
                while (intent == null) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (event.changes.count { it.pressed } > 1) {
                        intent = Intent.Cancelled   // a second finger: that's a pinch, not a tap / sweep
                        break
                    }
                    if (change == null || change.isConsumed && !change.changedToUpIgnoreConsumed()) {
                        intent = Intent.Cancelled   // someone else (e.g. a fling stop) took this touch
                        break
                    }
                    lastChange = change
                    if (change.changedToUpIgnoreConsumed()) {
                        intent = Intent.Tap
                        break
                    }
                    val delta = change.position - down.position
                    if (delta.getDistance() > slop) {
                        // Mostly sideways while selecting = sweep; anything else = let the grid scroll
                        intent = if (wasSelecting && canStart && abs(delta.x) > abs(delta.y)) Intent.Sweep
                        else Intent.Scroll
                    }
                }
            }
            val resolved = intent ?: Intent.LongPress

            when (resolved) {
                Intent.Cancelled, Intent.Scroll -> return@awaitEachGesture
                Intent.Tap -> {
                    if (startId != null) {
                        lastChange.consume()
                        currentOnTap(startId)
                    }
                    return@awaitEachGesture
                }
                Intent.Sweep, Intent.LongPress -> Unit
            }

            // ── Phase 2: sweeping ──
            if (!canStart) return@awaitEachGesture
            haptics.performHapticFeedback(
                if (resolved == Intent.LongPress) HapticFeedbackType.LongPress
                else HapticFeedbackType.SegmentFrequentTick
            )

            session.base = currentSelection()
            session.adding = startId !in session.base
            session.anchor = startIdx!!
            session.last = -1
            session.pointer = lastChange.position
            session.startY = down.position.y
            session.active = true
            applyAt(down.position)        // the photo the finger landed on is always included
            if (resolved == Intent.Sweep) {
                applyAt(lastChange.position)
                lastChange.consume()
            }

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } > 1) break   // second finger: hand over to pinch zoom
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                        change.consume()   // don't let the release count as a tap on a tile
                        break
                    }
                    session.pointer = change.position
                    if (applyAt(change.position)) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    }
                    change.consume()
                }
            } finally {
                session.active = false
            }
        }
    }
}