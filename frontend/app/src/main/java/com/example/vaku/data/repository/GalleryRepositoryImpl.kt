package com.example.vaku.data.repository

import com.example.vaku.core.util.groupByDay
import com.example.vaku.core.util.startOfDay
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
import com.example.vaku.domain.model.Album
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.model.PhotoSection
import com.example.vaku.domain.model.toAlbums
import com.example.vaku.domain.model.GalleryLayout
import com.example.vaku.domain.repository.GalleryRepository
import com.example.vaku.domain.repository.MediaRepository
import com.example.vaku.domain.repository.PrivacyRepository

/** Photos the user allows Vaku to use: hidden albums and hidden photos are filtered out. */
@Singleton
class GalleryRepositoryImpl @Inject constructor(
    private val media: MediaRepository,
    privacy: PrivacyRepository,
) : GalleryRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val isLoaded: StateFlow<Boolean> = media.isLoaded

    /**
     * Shared and replayed: the splash screen, Home, Search and Collections all receive the very same list instance,
     * so work done on it once (see [layoutFor]) is not repeated.
     */
    override val visibleImages: Flow<List<MediaImage>> = combine(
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
    override fun layoutFor(images: List<MediaImage>): GalleryLayout {
        val today = startOfDay(System.currentTimeMillis())
        cachedLayout?.let { if (it.source === images && it.day == today) return it }
        val layout = GalleryLayout(images, images.groupByDay(), images.toAlbums(), today)
        cachedLayout = layout
        return layout
    }

    override fun refresh() = media.refresh()
}