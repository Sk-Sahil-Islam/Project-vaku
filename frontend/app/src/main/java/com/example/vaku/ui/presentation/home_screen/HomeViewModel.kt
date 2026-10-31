package com.example.vaku.ui.presentation.home_screen

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.data.ActivityRepository
import com.example.vaku.data.Album
import com.example.vaku.data.CustomCollection
import com.example.vaku.data.GalleryRepository
import com.example.vaku.data.IndexProgress
import com.example.vaku.data.MediaImage
import com.example.vaku.data.PhotoHashIndexer
import com.example.vaku.data.PhotoHashRepository
import com.example.vaku.data.PhotoSection
import com.example.vaku.data.PrivacyRepository
import com.example.vaku.data.UploadManager
import com.example.vaku.data.UploadState
import com.example.vaku.data.pref.VakuPref
import com.example.vaku.ui.presentation.common.groupByDay
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class HomeTab { Photos, Albums }

@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val tab: HomeTab = HomeTab.Photos,
    val photos: List<MediaImage> = emptyList(),
    val sections: List<PhotoSection> = emptyList(),
    val albums: List<Album> = emptyList(),
    val selectedAlbum: Album? = null,
    val viewerIndex: Int? = null,
    val selectedIds: Set<Long> = emptySet(),
    val collections: List<CustomCollection> = emptyList(),
    val favorites: Set<Long> = emptySet(),
    val synced: Set<Long> = emptySet(),
    val upload: UploadState = UploadState(),
    val indexing: IndexProgress = IndexProgress(),
) {
    val selecting: Boolean get() = selectedIds.isNotEmpty()

    /** Hashing / server check in progress: uploading is locked. */
    val uploadLocked: Boolean get() = indexing.running
}

private data class SyncInfo(
    val synced: Set<Long>,
    val upload: UploadState,
    val indexing: IndexProgress,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val gallery: GalleryRepository,
    private val privacy: PrivacyRepository,
    private val activity: ActivityRepository,
    private val uploads: UploadManager,
    private val hashes: PhotoHashRepository,
    private val pref: VakuPref,

    indexer: PhotoHashIndexer,
) : ViewModel() {

    private val tab = MutableStateFlow(HomeTab.Photos)
    private val selectedAlbumId = MutableStateFlow<Long?>(null)
    private val viewerIndex = MutableStateFlow<Int?>(null)
    private val selectedIds = MutableStateFlow<Set<Long>>(emptySet())

    private data class Content(
        val photos: List<MediaImage>,
        val sections: List<PhotoSection>,
        val albums: List<Album>,
        val selectedAlbum: Album?,
    )

    /** Saved email of the signed-in user (null when nothing is saved). */
    val userEmail: StateFlow<String?> = pref.observeUserEmail()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Photos in Recently Deleted disappear from the gallery. */
    private val liveImages = combine(gallery.visibleImages, activity.trashed) { images, trashed ->
        if (trashed.isEmpty()) images else images.filter { it.id !in trashed }
    }

    private val content = combine(liveImages, selectedAlbumId) { images, albumId ->
        // Sections and albums of the whole gallery are usually already built (the splash screen does it).
        val layout = gallery.layoutFor(images)
        val selected = layout.albums.firstOrNull { it.id == albumId }
        if (selected == null) {
            Content(images, layout.sections, layout.albums, null)
        } else {
            val photos = images.filter { it.albumId == selected.id }
            Content(photos, photos.groupByDay(), layout.albums, selected)
        }
    }.flowOn(Dispatchers.Default)

    private val base = combine(
        content, gallery.isLoaded, tab, viewerIndex, selectedIds,
    ) { c, loaded, t, viewer, selected ->
        HomeUiState(
            isLoading = !loaded,
            tab = t,
            photos = c.photos,
            sections = c.sections,
            albums = c.albums,
            selectedAlbum = c.selectedAlbum,
            viewerIndex = viewer,
            selectedIds = selected,
        )
    }

    // "Synced" now comes from Room (same source as the Collections screen), not from the old DataStore set.
    private val syncInfo = combine(
        hashes.syncedMediaIds, uploads.state, indexer.progress,
    ) { synced, up, idx -> SyncInfo(synced, up, idx) }

    val uiState: StateFlow<HomeUiState> = combine(
        base, privacy.customCollections, activity.favorites, syncInfo,
    ) { s, collections, favs, sync ->
        s.copy(
            collections = collections,
            favorites = favs,
            // Photos the upload manager just finished count as synced right away (see UploadState.uploadedIds)
            synced = if (sync.upload.uploadedIds.isEmpty()) sync.synced else sync.synced + sync.upload.uploadedIds,
            upload = sync.upload,
            indexing = sync.indexing,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Upload results and errors ("Uploaded 12 photos", ...). */
    val uploadEvents = uploads.events

    fun selectTab(newTab: HomeTab) {
        clearSelection()
        tab.update { newTab }
    }

    fun openAlbum(albumId: Long) {
        selectedAlbumId.value = albumId
        tab.value = HomeTab.Photos
        clearSelection()
    }

    /** Called when the person leaves the Home tab: next time it opens fresh. */
    fun resetScreen() {
        viewerIndex.value = null
        selectedAlbumId.value = null
        selectedIds.value = emptySet()
    }

    fun clearAlbum() {
        selectedAlbumId.value = null
        clearSelection()
    }

    fun openViewer(index: Int) {
        viewerIndex.value = index
    }

    fun closeViewer() {
        viewerIndex.value = null
    }

    // ---- Selection ----
    fun toggleSelected(id: Long) = selectedIds.update { if (id in it) it - id else it + id }

    fun clearSelection() {
        selectedIds.value = emptySet()
    }

    // ---- Collections ----
    fun addToCollection(collectionId: Long, ids: Set<Long>) {
        viewModelScope.launch { privacy.addToCollection(collectionId, ids) }
    }

    fun removeFromCollection(collectionId: Long, ids: Set<Long>) {
        viewModelScope.launch { privacy.removeFromCollection(collectionId, ids) }
    }

    fun createCollection(name: String, ids: Set<Long>) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val id = privacy.createCollection(clean)
            if (ids.isNotEmpty()) privacy.addToCollection(id, ids)
        }
    }

    // ---- Upload ----
    /**
     * Only photos that may leave the phone are sent: not hidden, not deleted, album included, not uploaded yet.
     * (Hidden photos are already missing from gallery.visibleImages.)
     * Photos that are already queued / uploading are skipped by the UploadManager ("Skipped N already uploading").
     */
    fun uploadPhotos(ids: Set<Long>) {
        if (uploads.isLocked) {
            uploads.announce(UploadManager.LOCKED_MESSAGE)
            return
        }
        viewModelScope.launch {
            val excluded = privacy.excludedAlbumIds.first()
            val synced = hashes.syncedMediaIds.first() + uploads.state.value.uploadedIds
            val toUpload = liveImages.first().filter {
                it.id in ids && it.albumId !in excluded && it.id !in synced
            }
            if (toUpload.isEmpty()) {
                uploads.announce("Already uploaded, or not allowed to be sent.")
                return@launch
            }
            val label = if (toUpload.size == 1) toUpload.first().name else "%,d photos".format(toUpload.size)
            uploads.enqueue(label, toUpload)
        }
    }

    fun pauseUpload(jobId: Long) = uploads.pause(jobId)

    fun resumeUpload(jobId: Long) = uploads.resume(jobId)

    fun cancelUpload(jobId: Long) = uploads.cancel(jobId)

    fun hidePhotos(ids: Set<Long>) {
        uploads.dropFromQueue(ids)
        viewModelScope.launch { privacy.setPhotosHidden(ids, true) }
    }

    fun unhidePhotos(ids: Set<Long>) {
        viewModelScope.launch { privacy.setPhotosHidden(ids, false) }
    }

    // ---- Recently Deleted / Favorites / history ----
    /** Moves photos to Recently Deleted. Nothing is erased from the device yet. */
    fun trash(ids: Set<Long>) {
        clearSelection()
        viewerIndex.value = null
        uploads.dropFromQueue(ids)
        viewModelScope.launch { activity.moveToTrash(ids) }
    }

    fun restore(ids: Set<Long>) {
        viewModelScope.launch { activity.restore(ids) }
    }

    fun toggleFavorite(id: Long) {
        val isFav = id in uiState.value.favorites
        viewModelScope.launch { activity.setFavorite(setOf(id), !isFav) }
    }

    fun recordViewed(id: Long) {
        viewModelScope.launch { activity.recordViewed(id) }
    }

    fun recordShared(ids: Set<Long>) {
        viewModelScope.launch { activity.recordShared(ids) }
    }

    fun refresh() = gallery.refresh()
}