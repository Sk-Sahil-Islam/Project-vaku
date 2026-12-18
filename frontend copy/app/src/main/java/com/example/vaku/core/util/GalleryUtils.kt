package com.example.vaku.core.util

import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.model.PhotoSection
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun startOfDay(millis: Long): Long =
    Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

fun sectionTitle(dayStart: Long): String {
    val today = startOfDay(System.currentTimeMillis())
    val yesterday = startOfDay(today - 1)
    return when (dayStart) {
        today -> "Today"
        yesterday -> "Yesterday"
        else -> {
            val thisYear = Calendar.getInstance().get(Calendar.YEAR)
            val year = Calendar.getInstance().apply { timeInMillis = dayStart }.get(Calendar.YEAR)
            val pattern = if (year == thisYear) "EEE, d MMM" else "EEE, d MMM yyyy"
            SimpleDateFormat(pattern, Locale.getDefault()).format(Date(dayStart))
        }
    }
}

fun formatFullDate(millis: Long): String =
    SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(millis))

/** Date only, no time (the photo info card shows the time on its own line). */
fun formatDateOnly(millis: Long): String =
    SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(millis))

/** Input must be sorted newest-first. */
fun List<MediaImage>.groupByDay(): List<PhotoSection> {
    val cal = Calendar.getInstance()
    val groups = LinkedHashMap<Long, MutableList<MediaImage>>()
    for (img in this) {
        cal.timeInMillis = img.takenAt
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        groups.getOrPut(cal.timeInMillis) { ArrayList() }.add(img)
    }
    return groups.map { (day, list) -> PhotoSection(day, sectionTitle(day), list) }
}