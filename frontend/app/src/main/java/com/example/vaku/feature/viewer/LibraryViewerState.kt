package com.example.vaku.feature.viewer

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.di.AuthState
import com.example.vaku.di.AuthStateManager
import com.example.vaku.domain.model.CustomCollection
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.repository.ActivityRepository
import com.example.vaku.domain.repository.GalleryRepository
import com.example.vaku.domain.repository.PhotoHashRepository
import com.example.vaku.domain.repository.PrivacyRepository
import com.example.vaku.feature.hashing.PhotoHashIndexer
import com.example.vaku.feature.upload.UploadManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class LibraryViewerState(
    /** Every photo that can be shown, by id. null until the first load. */
    val live: Map<Long, MediaImage>? = null,
    val favorites: Set<Long> = emptySet(),
    val synced: Set<Long> = emptySet(),
    val inFlight: Set<Long> = emptySet(),
    val uploadLocked: Boolean = false,
    val collections: List<CustomCollection> = emptyList(),
    val signedIn: Boolean = false,
)

/** The viewer actions for screens outside Home (see [LibraryPhotoViewer]). */
@HiltViewModel
class LibraryViewerViewModel @Inject constructor(
    private val gallery: GalleryRepository,
    private val privacy: PrivacyRepository,
    private val activity: ActivityRepository,
    private val uploads: UploadManager,
    private val hashes: PhotoHashRepository,
    indexer: PhotoHashIndexer,
    authStateManager: AuthStateManager,
) : ViewModel() {

    private val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Short messages the viewer shows: upload results and collection changes. */
    val events = merge(uploads.events, messages)

    private val liveImages = combine(gallery.visibleImages, activity.trashed) { images, trashed ->
        if (trashed.isEmpty()) images else images.filter { it.id !in trashed }
    }

    private val sync = combine(hashes.syncedMediaIds, uploads.state, indexer.progress) { synced, up, idx ->
        Triple(synced + up.uploadedIds, up.inFlightIds, idx.running)
    }

    val state: StateFlow<LibraryViewerState> = combine(
        liveImages, activity.favorites, sync, privacy.customCollections, authStateManager.authState,
    ) { images, favorites, (synced, inFlight, locked), collections, auth ->
        LibraryViewerState(
            live = images.associateBy { it.id },
            favorites = favorites,
            synced = synced,
            inFlight = inFlight,
            uploadLocked = locked,
            collections = collections,
            signedIn = auth is AuthState.Authenticated,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryViewerState())

    fun toggleFavorite(id: Long) {
        val isFavorite = id in state.value.favorites
        viewModelScope.launch { activity.setFavorite(setOf(id), !isFavorite) }
    }

    fun recordViewed(id: Long) {
        viewModelScope.launch { activity.recordViewed(id) }
    }

    fun recordShared(id: Long) {
        viewModelScope.launch { activity.recordShared(setOf(id)) }
    }

    fun addToCollection(collection: CustomCollection, photoId: Long) {
        viewModelScope.launch {
            privacy.addToCollection(collection.id, setOf(photoId))
            messages.emit("Added to “${collection.name}”")
        }
    }

    fun createCollection(name: String, photoId: Long) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val id = privacy.createCollection(clean)
            privacy.addToCollection(id, setOf(photoId))
            messages.emit("Created “$clean”")
        }
    }

    /** Same rules as Home: nothing hidden, left out or already uploaded leaves the phone. */
    fun upload(id: Long) {
        if (uploads.isLocked) {
            uploads.announce(UploadManager.LOCKED_MESSAGE)
            return
        }
        viewModelScope.launch {
            val excluded = privacy.excludedAlbumIds.first()
            val synced = hashes.syncedMediaIds.first() + uploads.state.value.uploadedIds
            val photo = liveImages.first().firstOrNull {
                it.id == id && it.albumId !in excluded && it.id !in synced
            }
            if (photo == null) uploads.announce("Already added, or left out of Vaku Search.")
            else uploads.enqueue(photo.name, listOf(photo))
        }
    }

    fun hide(id: Long) {
        uploads.dropFromQueue(setOf(id))
        viewModelScope.launch { privacy.setPhotosHidden(setOf(id), true) }
    }

    fun unhide(id: Long) {
        viewModelScope.launch { privacy.setPhotosHidden(setOf(id), false) }
    }

    /** Older phones: the app's own Recently Deleted. */
    fun trash(id: Long) {
        uploads.dropFromQueue(setOf(id))
        viewModelScope.launch { activity.moveToTrash(setOf(id)) }
    }

    /** After Android's trash dialog was approved. */
    fun onMovedToSystemTrash(id: Long) {
        uploads.dropFromQueue(setOf(id))
        gallery.refresh()
    }
}