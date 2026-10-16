package com.example.vaku.ui.presentation.privacy_screen

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.data.MediaImage
import com.example.vaku.data.MediaRepository
import com.example.vaku.data.PrivacyRepository
import com.example.vaku.data.CustomCollection
import com.example.vaku.data.toAlbums
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Id of the virtual "Hidden" album. MediaStore bucket ids are 32-bit hashes, so this can never clash. */
const val HIDDEN_ALBUM_ID = Long.MIN_VALUE

@Immutable
data class AlbumUi(
    val id: Long,
    val name: String,
    /** Photos that are still in the album / collection (photos moved to Hidden are not counted). */
    val count: Int,
    val cover: Uri?,
    val included: Boolean,
    /** How many photos from this album were moved to Hidden. */
    val hiddenPhotoCount: Int,
    /** True only for the virtual "Hidden" album. */
    val isHiddenAlbum: Boolean = false,
    /** True for collections the user created. They only group photos; they have no visibility switch. */
    val isCustom: Boolean = false,
) {
    /** Real device albums are the only ones that can be bulk hidden / shown. */
    val selectable: Boolean get() = !isHiddenAlbum && !isCustom
}

@Immutable
data class AlbumDetailUi(
    val album: AlbumUi,
    val photos: List<MediaImage>,
    val selectedIds: Set<Long>,
)

@Immutable
data class PrivacyUiState(
    val isLoading: Boolean = true,
    /** Order: user collections, device albums, Hidden (last). The screen splits them into sections. */
    val albums: List<AlbumUi> = emptyList(),
    val totalPhotos: Int = 0,
    /** Photos Vaku is allowed to use: not in a hidden album and not moved to Hidden. */
    val shareablePhotos: Int = 0,
    /** Shareable photos the backend already has. */
    val syncedPhotos: Int = 0,
    val hiddenAlbums: Int = 0,
    val hiddenPhotos: Int = 0,
    val albumSelectionMode: Boolean = false,
    val selectedAlbumIds: Set<Long> = emptySet(),
    val detail: AlbumDetailUi? = null,
) {
    val pendingPhotos: Int get() = (shareablePhotos - syncedPhotos).coerceAtLeast(0)

    /** Hidden photos are NOT part of this: 5 hidden + 5 shareable & synced = 100%. */
    val syncFraction: Float get() = if (shareablePhotos == 0) 1f else syncedPhotos / shareablePhotos.toFloat()
}

private data class LocalState(
    val openAlbumId: Long? = null,
    val albumSelectionMode: Boolean = false,
    val selectedAlbumIds: Set<Long> = emptySet(),
    val selectedPhotoIds: Set<Long> = emptySet(),
)

private data class Snapshot(
    val images: List<MediaImage>,
    val excludedAlbums: Set<Long>,
    val hiddenPhotos: Set<Long>,
    val syncedPhotos: Set<Long>,
    val loaded: Boolean,
    val collections: List<CustomCollection> = emptyList(),
    /** collectionId -> photo ids */
    val collectionItems: Map<Long, Set<Long>> = emptyMap(),
)

@HiltViewModel
class PrivacyViewModel @Inject constructor(
    private val media: MediaRepository,
    private val privacy: PrivacyRepository,
) : ViewModel() {

    private val local = MutableStateFlow(LocalState())

    private val baseSnapshot = combine(
        media.images,
        privacy.excludedAlbumIds,
        privacy.hiddenPhotoIds,
        privacy.syncedPhotoIds,
        media.isLoaded,
    ) { images, excluded, hidden, synced, loaded -> Snapshot(images, excluded, hidden, synced, loaded) }

    private val snapshot = combine(
        baseSnapshot,
        privacy.customCollections,
        privacy.collectionItems,
    ) { s, collections, items -> s.copy(collections = collections, collectionItems = items) }

    val uiState: StateFlow<PrivacyUiState> = combine(snapshot, local) { s, l -> build(s, l) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrivacyUiState())

    private fun build(s: Snapshot, l: LocalState): PrivacyUiState {
        val hiddenPerAlbum = HashMap<Long, Int>()
        val visibleCover = HashMap<Long, Uri>()
        var hiddenTotal = 0
        var shareable = 0
        var synced = 0

        for (img in s.images) {
            if (img.id in s.hiddenPhotos) {
                hiddenTotal++
                hiddenPerAlbum[img.albumId] = (hiddenPerAlbum[img.albumId] ?: 0) + 1
                continue
            }
            // A cover must never be a hidden photo
            if (img.albumId !in visibleCover) visibleCover[img.albumId] = img.uri
            if (img.albumId !in s.excludedAlbums) {
                shareable++
                if (img.id in s.syncedPhotos) synced++
            }
        }

        val realAlbums = s.images.toAlbums().mapNotNull { a ->
            val hiddenIn = hiddenPerAlbum[a.id] ?: 0
            val remaining = a.count - hiddenIn
            if (remaining <= 0) null // everything moved to Hidden
            else AlbumUi(a.id, a.name, remaining, visibleCover[a.id], a.id !in s.excludedAlbums, hiddenIn)
        }

        /** Photos of a user collection, in gallery order, never including hidden photos. */
        fun collectionPhotos(id: Long): List<MediaImage> {
            val ids = s.collectionItems[id].orEmpty()
            return if (ids.isEmpty()) emptyList() else s.images.filter { it.id in ids && it.id !in s.hiddenPhotos }
        }

        val customAlbums = s.collections.map { c ->
            val photos = collectionPhotos(c.id)
            AlbumUi(c.id, c.name, photos.size, photos.firstOrNull()?.uri, included = true, hiddenPhotoCount = 0, isCustom = true)
        }

        val hiddenAlbum = AlbumUi(HIDDEN_ALBUM_ID, "Hidden", hiddenTotal, null, included = true, hiddenPhotoCount = 0, isHiddenAlbum = true)
        val albums = customAlbums + realAlbums + hiddenAlbum

        val detail = l.openAlbumId?.let { id ->
            albums.firstOrNull { it.id == id }?.let { album ->
                val photos = when {
                    album.isHiddenAlbum -> s.images.filter { it.id in s.hiddenPhotos }
                    album.isCustom -> collectionPhotos(id)
                    else -> s.images.filter { it.albumId == id && it.id !in s.hiddenPhotos }
                }
                AlbumDetailUi(album, photos, l.selectedPhotoIds)
            }
        }

        return PrivacyUiState(
            isLoading = !s.loaded,
            albums = albums,
            totalPhotos = s.images.size,
            shareablePhotos = shareable,
            syncedPhotos = synced,
            hiddenAlbums = realAlbums.count { !it.included },
            hiddenPhotos = hiddenTotal,
            albumSelectionMode = l.albumSelectionMode,
            selectedAlbumIds = l.selectedAlbumIds,
            detail = detail,
        )
    }

    // ---- Album selection (overview) ----
    fun startAlbumSelection(firstId: Long? = null) {
        if (firstId == HIDDEN_ALBUM_ID) return
        local.update { it.copy(albumSelectionMode = true, selectedAlbumIds = firstId?.let(::setOf) ?: emptySet()) }
    }

    fun toggleAlbumSelected(id: Long) {
        if (id == HIDDEN_ALBUM_ID) return
        local.update {
            if (!it.albumSelectionMode) it
            else it.copy(selectedAlbumIds = if (id in it.selectedAlbumIds) it.selectedAlbumIds - id else it.selectedAlbumIds + id)
        }
    }

    fun selectAllAlbums() = local.update {
        it.copy(selectedAlbumIds = uiState.value.albums.filter { a -> a.selectable }.map { a -> a.id }.toSet())
    }

    fun clearAlbumSelection() = local.update { it.copy(albumSelectionMode = false, selectedAlbumIds = emptySet()) }

    fun setAlbumsIncluded(ids: Set<Long>, included: Boolean) {
        viewModelScope.launch { privacy.setAlbumsIncluded(ids - HIDDEN_ALBUM_ID, included) }
    }

    // ---- Album detail ----
    fun openAlbum(id: Long) = local.update {
        it.copy(openAlbumId = id, selectedPhotoIds = emptySet(), albumSelectionMode = false, selectedAlbumIds = emptySet())
    }

    fun closeAlbum() = local.update { it.copy(openAlbumId = null, selectedPhotoIds = emptySet()) }

    fun togglePhotoSelected(id: Long) = local.update {
        it.copy(selectedPhotoIds = if (id in it.selectedPhotoIds) it.selectedPhotoIds - id else it.selectedPhotoIds + id)
    }

    fun selectPhotos(ids: Collection<Long>) = local.update { it.copy(selectedPhotoIds = ids.toSet()) }

    fun clearPhotoSelection() = local.update { it.copy(selectedPhotoIds = emptySet()) }

    /** hidden = true moves photos into the Hidden album, false moves them back to where they came from. */
    fun setPhotosHidden(ids: Set<Long>, hidden: Boolean) {
        viewModelScope.launch { privacy.setPhotosHidden(ids, hidden) }
    }

    // ---- User collections ----
    fun createCollection(name: String, initialPhotos: Set<Long> = emptySet()) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val id = privacy.createCollection(clean)
            if (initialPhotos.isNotEmpty()) privacy.addToCollection(id, initialPhotos)
        }
    }

    fun renameCollection(id: Long, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { privacy.renameCollection(id, clean) }
    }

    fun deleteCollection(id: Long) {
        closeAlbum()
        viewModelScope.launch { privacy.deleteCollection(id) }
    }

    fun addToCollection(collectionId: Long, photoIds: Set<Long>) {
        viewModelScope.launch { privacy.addToCollection(collectionId, photoIds) }
    }

    fun removeFromCollection(collectionId: Long, photoIds: Set<Long>) {
        viewModelScope.launch { privacy.removeFromCollection(collectionId, photoIds) }
    }

    fun refresh() = media.refresh()
}