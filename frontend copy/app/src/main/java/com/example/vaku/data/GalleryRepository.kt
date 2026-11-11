package com.example.vaku.data

import com.example.vaku.ui.presentation.common.groupByDay
import com.example.vaku.ui.presentation.common.startOfDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.shareIn
import javax.inject.Inject
import javax.inject.Singleton

/** The Home screen's day sections and albums for one list of photos, built once. */
class GalleryLayout(
    val source: List<MediaImage>,
    val sections: List<PhotoSection>,
    val albums: List<Album>,
    /** Day the section titles ("Today", "Yesterday") were written for. */
    val day: Long,
)

/** Photos the user allows Vaku to use: hidden albums and hidden photos are filtered out. */
@Singleton
class GalleryRepository @Inject constructor(
    private val media: MediaRepository,
    privacy: PrivacyRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val isLoaded: StateFlow<Boolean> = media.isLoaded

    /**
     * Shared and replayed: the splash screen, Home, Search and Collections all receive the very same list instance,
     * so work done on it once (see [layoutFor]) is not repeated.
     */
    val visibleImages: Flow<List<MediaImage>> = combine(
        media.images, privacy.excludedAlbumIds, privacy.hiddenPhotoIds,
    ) { all, excludedAlbums, hiddenPhotos ->
        if (excludedAlbums.isEmpty() && hiddenPhotos.isEmpty()) all
        else all.filter { it.albumId !in excludedAlbums && it.id !in hiddenPhotos }
    }
        .flowOn(Dispatchers.Default)
        .shareIn(scope, SharingStarted.Eagerly, replay = 1)

    @Volatile
    private var cachedLayout: GalleryLayout? = null

    /**
     * Sections and albums for [images] (newest first). The splash screen computes this while it plays; Home then gets
     * the finished result. Only the last list is remembered, and only for the day it was built.
     */
    fun layoutFor(images: List<MediaImage>): GalleryLayout {
        val today = startOfDay(System.currentTimeMillis())
        cachedLayout?.let { if (it.source === images && it.day == today) return it }
        val layout = GalleryLayout(images, images.groupByDay(), images.toAlbums(), today)
        cachedLayout = layout
        return layout
    }

    fun refresh() = media.refresh()
}