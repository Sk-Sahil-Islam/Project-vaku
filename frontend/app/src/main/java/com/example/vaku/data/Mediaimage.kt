package com.example.vaku.data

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
)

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