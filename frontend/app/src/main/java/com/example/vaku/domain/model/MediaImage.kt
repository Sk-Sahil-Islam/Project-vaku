package com.example.vaku.domain.model

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class MediaImage(
    val id: Long,
    val uri: Uri,
    val name: String,
    val takenAt: Long,
    val albumId: Long,
    val albumName: String,
    /** Lower-cased text used by the local search (name, album, month, weekday, year). */
    val searchText: String,
    val size: Long = 0L,
    val dateModified: Long = 0L,
    /** Display width/height in px (EXIF rotation already applied); 0 when MediaStore doesn't know. */
    val width: Int = 0,
    val height: Int = 0,
) {
    /** width / height, clamped so a panorama or a screenshot can't make a tile absurdly wide or tall. */
    val aspectRatio: Float
        get() = if (width > 0 && height > 0) (width.toFloat() / height).coerceIn(0.5f, 2f) else 1f
}

@Immutable
data class Album(
    val id: Long,
    val name: String,
    val count: Int,
    val cover: Uri?,
)

@Immutable
data class PhotoSection(
    val dayStart: Long,
    val title: String,
    val photos: List<MediaImage>,
)

/** Input list must already be sorted newest-first, so the first item is the cover. */
fun List<MediaImage>.toAlbums(): List<Album> =
    groupBy { it.albumId }
        .map { (id, list) ->
            Album(id = id, name = list.first().albumName, count = list.size, cover = list.first().uri)
        }
        .sortedByDescending { it.count }