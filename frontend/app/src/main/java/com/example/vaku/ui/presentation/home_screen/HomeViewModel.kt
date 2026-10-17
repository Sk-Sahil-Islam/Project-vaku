package com.example.vaku.ui.presentation.home_screen

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.data.ActivityRepository
import com.example.vaku.data.Album
import com.example.vaku.data.CustomCollection
import com.example.vaku.data.GalleryRepository
import com.example.vaku.data.MediaImage
import com.example.vaku.data.PhotoSection
import com.example.vaku.data.PrivacyRepository
import com.example.vaku.data.toAlbums
import com.example.vaku.ui.presentation.common.groupByDay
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
) {
    val selecting: Boolean get() = selectedIds.isNotEmpty()
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val gallery: GalleryRepository,
    private val privacy: PrivacyRepository,
    private val activity: ActivityRepository,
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

    /** Photos in Recently Deleted disappear from the gallery. */
    private val liveImages = combine(gallery.visibleImages, activity.trashed) { images, trashed ->
        if (trashed.isEmpty()) images else images.filter { it.id !in trashed }
    }

    private val content = combine(liveImages, selectedAlbumId) { images, albumId ->
        val albums = images.toAlbums()
        val selected = albums.firstOrNull { it.id == albumId }
        val photos = if (selected != null) images.filter { it.albumId == selected.id } else images
        Content(photos, photos.groupByDay(), albums, selected)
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

    val uiState: StateFlow<HomeUiState> = combine(base, privacy.customCollections, activity.favorites) { s, collections, favs ->
        s.copy(collections = collections, favorites = favs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun selectTab(newTab: HomeTab) {
        clearSelection()
        tab.update { newTab }
    }

    fun openAlbum(albumId: Long) {
        selectedAlbumId.value = albumId
        tab.value = HomeTab.Photos
        clearSelection()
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

    // ---- Recently Deleted / Favorites / history ----
    /** Moves photos to Recently Deleted. Nothing is erased from the device yet. */
    fun trash(ids: Set<Long>) {
        clearSelection()
        viewerIndex.value = null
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