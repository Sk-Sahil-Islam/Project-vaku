package com.example.vaku.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import javax.inject.Singleton

/** Photos the user allows Vaku to use: hidden albums and hidden photos are filtered out. */
@Singleton
class GalleryRepository @Inject constructor(
    private val media: MediaRepository,
    privacy: PrivacyRepository,
) {
    val isLoaded: StateFlow<Boolean> = media.isLoaded

    val visibleImages: Flow<List<MediaImage>> = combine(
        media.images, privacy.excludedAlbumIds, privacy.hiddenPhotoIds,
    ) { all, excludedAlbums, hiddenPhotos ->
        if (excludedAlbums.isEmpty() && hiddenPhotos.isEmpty()) all
        else all.filter { it.albumId !in excludedAlbums && it.id !in hiddenPhotos }
    }.flowOn(Dispatchers.Default)

    fun refresh() = media.refresh()
}