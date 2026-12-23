package com.example.vaku.feature.home

import com.example.vaku.ui.theme.VakuShape
import com.example.vaku.core.util.plural
import com.example.vaku.ui.theme.StarGold
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.example.vaku.ui.selection.SelectionBadges
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vaku.R
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.ui.components.MediaThumbnail
import com.example.vaku.ui.selection.SelectionBadge
import com.example.vaku.ui.components.ThumbTier
import com.example.vaku.feature.upload.UploadingOverlay
import com.example.vaku.ui.selection.dragSelectCell
import com.example.vaku.core.util.formatFullDate
import com.example.vaku.ui.selection.listDragSelect
import com.example.vaku.ui.selection.rememberDragSelectBounds
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import androidx.compose.ui.semantics.onClick as semanticsOnClick
import com.example.vaku.feature.search.label


/** Small "★ 4" label in the corner of a grid tile. [compact] for the tiny tiles. */
@Composable
internal fun RatingBadge(rating: Int, compact: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = if (compact) 3.dp else 5.dp, vertical = if (compact) 1.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.rounded_star_24), null,
            Modifier.size(if (compact) 8.dp else 11.dp), tint = StarGold,
        )
        Spacer(Modifier.width(1.dp))
        Text(
            rating.toString(),
            color = Color.White,
            fontSize = if (compact) 8.sp else 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

// ═════════════════════════════════════════ List layout ═════════════════════════════════════════

/**
 * One photo per row: a thumbnail with its name, date and size. No zoom here.
 * Selecting works like in the grid: tap opens (or toggles while selecting), press and hold starts selecting, then
 * glide over other rows, or swipe sideways across them while selecting.
 */
@Composable
internal fun PhotosList(
    listState: LazyListState,
    topPadding: Dp,
    bottomPadding: Dp,
    state: HomeUiState,
    inFlightIds: Set<Long>,
    onPhotoClick: (Int) -> Unit,
    onToggleSelected: (Long) -> Unit,
    onSetSelection: (Set<Long>) -> Unit,
) {
    val bounds = rememberDragSelectBounds()
    val orderedIds = remember(state.photos) { state.photos.map { it.id } }
    val indexById = remember(state.photos) { state.photos.withIndex().associate { it.value.id to it.index } }
    val bottom = if (state.selecting) bottomPadding + 110.dp else bottomPadding

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().listDragSelect(
            listState = listState,
            bounds = bounds,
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
        contentPadding = PaddingValues(top = topPadding, bottom = bottom),
    ) {
        items(state.photos, key = { it.id }, contentType = { "photo" }) { photo ->
            PhotoRow(
                // Rows slide to their new places when photos are deleted, filtered or sorted
                modifier = Modifier.animateItem().dragSelectCell(bounds, photo.id),
                photo = photo,
                selected = photo.id in state.selectedIds,
                selecting = state.selecting,
                uploading = photo.id in inFlightIds,
                favorite = photo.id in state.favorites,
                rating = state.ratings[photo.id] ?: 0,
                onClick = {
                    if (state.selecting) onToggleSelected(photo.id)
                    else indexById[photo.id]?.let(onPhotoClick)
                },
            )
        }
    }
}

/** Taps and press-and-hold are handled by the list's listDragSelect; [onClick] is only for accessibility. */
@Composable
private fun PhotoRow(
    modifier: Modifier,
    photo: MediaImage,
    selected: Boolean,
    selecting: Boolean,
    uploading: Boolean,
    favorite: Boolean,
    rating: Int,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val details = remember(photo.id, photo.size, photo.width, photo.height) {
        buildList {
            if (photo.size > 0) add(Formatter.formatShortFileSize(context, photo.size))
            if (photo.width > 0 && photo.height > 0) add("${photo.width} × ${photo.height}")
        }.joinToString("  ·  ")
    }

    Row(
        modifier
            .fillMaxWidth()
            .background(if (selected) colors.primary.copy(alpha = 0.12f) else Color.Transparent)
            .semantics { semanticsOnClick { onClick(); true } }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(64.dp)) {
            MediaThumbnail(
                uri = photo.uri,
                contentDescription = photo.name,
                sizePx = ThumbTier.Small,
                hero = 12.dp,
                modifier = Modifier.fillMaxSize().clip(VakuShape.Small),
            )
            if (uploading) UploadingOverlay()
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                photo.name,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                formatFullDate(photo.takenAt),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
            if (details.isNotEmpty()) {
                Text(
                    details,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (rating in 1..5) {
            Spacer(Modifier.width(8.dp))
            Icon(painterResource(R.drawable.rounded_star_24), null, Modifier.size(14.dp), tint = StarGold)
            Spacer(Modifier.width(2.dp))
            Text(
                rating.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
        }
        if (favorite) {
            Spacer(Modifier.width(8.dp))
            Icon(
                painterResource(R.drawable.rounded_favorite_24), "Favorite",
                Modifier.size(16.dp), tint = colors.primary,
            )
        }
        if (selecting || SelectionBadges.fading) {
            Spacer(Modifier.width(12.dp))
            SelectionBadge(selected, shared = true)
        }
    }
}

// ═════════════════════════════════════════ Calendar layout ═════════════════════════════════════════

/** The photos taken on one day. [indices] are positions in the gallery list, newest first. */
@Immutable
internal class CalendarDay(val firstIndex: Int, val indices: IntArray)

/** One month of the calendar. [days] is indexed by day of month - 1; a day without photos is null. */
@Immutable
internal class CalendarMonth(
    val year: Int,
    val month: Int,                 // 0 = January
    val title: String,              // "November 2026"
    val startOffset: Int,           // empty cells before the 1st (depends on the first day of the week)
    val days: Array<CalendarDay?>,
    val photoCount: Int,
    val firstPhotoIndex: Int,       // the newest photo of the month
    val startMillis: Long,
) {
    val rows: Int get() = (startOffset + days.size + 6) / 7
    val key: Int get() = year * 12 + month
}

/** Every month that has photos, newest first. Built off the main thread, like the Months / Years index. */
@Immutable
internal class CalendarIndex(
    val source: List<MediaImage>,
    val months: List<CalendarMonth>,
    val monthOfPhoto: IntArray,
    val weekdayLabels: List<String>,
)

internal fun buildCalendar(photos: List<MediaImage>): CalendarIndex {
    val locale = Locale.getDefault()
    val cal = Calendar.getInstance()
    val firstDow = cal.firstDayOfWeek
    val n = photos.size

    val keyOfPhoto = IntArray(n)
    val perMonth = HashMap<Int, HashMap<Int, ArrayList<Int>>>()      // month key -> day of month -> photo positions
    for (i in 0 until n) {
        cal.timeInMillis = photos[i].takenAt
        val key = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
        keyOfPhoto[i] = key
        perMonth.getOrPut(key) { HashMap() }.getOrPut(cal.get(Calendar.DAY_OF_MONTH)) { ArrayList() }.add(i)
    }

    val keys = perMonth.keys.sortedDescending()
    val monthIndexOfKey = HashMap<Int, Int>(keys.size)
    keys.forEachIndexed { index, key -> monthIndexOfKey[key] = index }

    val titleFormat = SimpleDateFormat("MMMM yyyy", locale)
    val months = keys.map { key ->
        val year = key / 12
        val month = key % 12
        cal.clear()
        cal.set(year, month, 1)
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val startOffset = (cal.get(Calendar.DAY_OF_WEEK) - firstDow + 7) % 7
        val startMillis = cal.timeInMillis

        val days = arrayOfNulls<CalendarDay>(daysInMonth)
        var count = 0
        var first = Int.MAX_VALUE
        for ((day, list) in perMonth.getValue(key)) {
            if (day !in 1..daysInMonth) continue
            days[day - 1] = CalendarDay(firstIndex = list[0], indices = list.toIntArray())
            count += list.size
            if (list[0] < first) first = list[0]
        }
        CalendarMonth(
            year = year,
            month = month,
            title = titleFormat.format(Date(startMillis)),
            startOffset = startOffset,
            days = days,
            photoCount = count,
            firstPhotoIndex = if (first == Int.MAX_VALUE) 0 else first,
            startMillis = startMillis,
        )
    }

    val shortDays = DateFormatSymbols.getInstance(locale).shortWeekdays      // index 1 = Sunday … 7 = Saturday
    val weekdayLabels = (0 until 7).map { k ->
        val dow = (firstDow - 1 + k) % 7 + 1
        shortDays[dow].take(1).uppercase(locale)
    }

    return CalendarIndex(
        source = photos,
        months = months,
        monthOfPhoto = IntArray(n) { monthIndexOfKey.getValue(keyOfPhoto[it]) },
        weekdayLabels = weekdayLabels,
    )
}

private val CalendarGap = 3.dp

/**
 * Months, newest first. Each day that has photos shows one of them with the day number and how many were taken.
 * Tap a day to open its first photo (swipe on from there); press and hold, or tap while selecting, to select all of that
 * day's photos. No zoom here.
 */
@Composable
internal fun PhotosCalendar(
    calendar: CalendarIndex,
    listState: LazyListState,
    topPadding: Dp,
    bottomPadding: Dp,
    state: HomeUiState,
    onOpenPhoto: (Int) -> Unit,
    /** A day with several photos: opens the viewer on just that day's photos. */
    onOpenDay: (CalendarDay) -> Unit,
    onSetSelection: (Set<Long>) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val bottom = if (state.selecting) bottomPadding + 110.dp else bottomPadding

    // A whole day in, or a whole day out (when all of it is selected already)
    fun toggleDay(day: CalendarDay) {
        val ids = day.indices.map { state.photos[it].id }
        val selected = state.selectedIds
        onSetSelection(if (ids.all { it in selected }) selected - ids.toSet() else selected + ids)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topPadding + 4.dp, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        items(calendar.months, key = { it.key }, contentType = { "month" }) { month ->
            MonthBlock(
                month = month,
                weekdayLabels = calendar.weekdayLabels,
                state = state,
                onDayClick = { day ->
                    when {
                        state.selecting -> toggleDay(day)
                        day.indices.size > 1 -> onOpenDay(day)
                        else -> onOpenPhoto(day.firstIndex)
                    }
                },
                onDayLongClick = { day ->
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    toggleDay(day)
                },
            )
        }
    }
}

@Composable
private fun MonthBlock(
    month: CalendarMonth,
    weekdayLabels: List<String>,
    state: HomeUiState,
    onDayClick: (CalendarDay) -> Unit,
    onDayLongClick: (CalendarDay) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                month.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                plural(month.photoCount, "photo"),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CalendarGap)) {
            weekdayLabels.forEach { label ->
                Text(
                    label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(CalendarGap)) {
            repeat(month.rows) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CalendarGap)) {
                    repeat(7) { col ->
                        val dayNumber = row * 7 + col - month.startOffset + 1
                        val cellModifier = Modifier.weight(1f).aspectRatio(1f)
                        if (dayNumber < 1 || dayNumber > month.days.size) {
                            Spacer(cellModifier)       // before the 1st / after the last day
                        } else {
                            val day = month.days[dayNumber - 1]
                            if (day == null) EmptyDay(cellModifier, dayNumber)
                            else DayCell(
                                modifier = cellModifier,
                                dayNumber = dayNumber,
                                day = day,
                                state = state,
                                onClick = { onDayClick(day) },
                                onLongClick = { onDayLongClick(day) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDay(modifier: Modifier, dayNumber: Int) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surfaceVariant.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            dayNumber.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant.copy(alpha = 0.55f),
        )
    }
}

@Composable
private fun DayCell(
    modifier: Modifier,
    dayNumber: Int,
    day: CalendarDay,
    state: HomeUiState,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    val photo = state.photos[day.firstIndex]
    // How much of the day is selected: none, some or all of it
    val selectedCount = if (!state.selecting) 0 else day.indices.count { state.photos[it].id in state.selectedIds }
    val all = selectedCount == day.indices.size
    val some = selectedCount > 0 && !all

    Box(
        modifier
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        MediaThumbnail(
            uri = photo.uri,
            contentDescription = "$dayNumber, ${plural(day.indices.size, "photo")}",
            sizePx = ThumbTier.Small,
            hero = 8.dp,
            modifier = Modifier.fillMaxSize(),
        )
        // A soft shade behind the day number, so it reads on bright photos
        Box(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .height(24.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent))),
        )
        Text(
            dayNumber.toString(),
            modifier = Modifier.align(Alignment.TopStart).padding(start = 5.dp, top = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
        if (day.indices.size > 1) {
            Text(
                day.indices.size.toString(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        }
        if (all) Box(Modifier.fillMaxSize().background(colors.primary.copy(alpha = 0.30f)))
        if (some) Box(Modifier.fillMaxSize().border(2.dp, colors.primary, shape))
        if (state.selecting || SelectionBadges.fading) {
            SelectionBadge(all, Modifier.align(Alignment.TopEnd).padding(3.dp), shared = true)
        }
    }
}