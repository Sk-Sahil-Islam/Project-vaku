package com.example.vaku.ui.presentation.home_screen

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.data.ActivityRepository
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
import com.example.vaku.ui.presentation.collections_screen.isCaptured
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

/** What the Home grid shows. Picked from the three-dot menu in the header. */
enum class HomeFilter(val title: String) {
    All("All photos"),
    Favorites("Favorites"),
    CapturedByMe("Captured by Me"),
}

/** How Home lays the photos out. Picked from the three-dot menu in the header and remembered between launches. */
enum class HomeLayout(val title: String) {
    Grid("Grid"),
    List("List"),
    Calendar("Calendar"),
}

@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val filter: HomeFilter = HomeFilter.All,
    val photos: List<MediaImage> = emptyList(),
    val sections: List<PhotoSection> = emptyList(),
    val viewerIndex: Int? = null,
    val selectedIds: Set<Long> = emptySet(),
    val collections: List<CustomCollection> = emptyList(),
    val favorites: Set<Long> = emptySet(),
    /** Star ratings are on (Profile > Star ratings). Everything below is empty / false while they are off. */
    val ratingsEnabled: Boolean = false,
    /** photo id -> 1..5 */
    val ratings: Map<Long, Int> = emptyMap(),
    /** Ratings Home is filtered to: 0 = Unrated, 1..5 = that many stars. Several can be on at once. */
    val ratingFilter: Set<Int> = emptySet(),
    val synced: Set<Long> = emptySet(),
    val upload: UploadState = UploadState(),
    val indexing: IndexProgress = IndexProgress(),
) {
    val selecting: Boolean get() = selectedIds.isNotEmpty()

    /** Anything narrowing the grid: a "Show" filter and / or ratings. */
    val filtersActive: Boolean get() = filter != HomeFilter.All || ratingFilter.isNotEmpty()

    /** Name of what the grid is narrowed to ("Favorites · 4★, 5★"), null when nothing is. */
    val filterTitle: String?
        get() = listOfNotNull(
            filter.takeIf { it != HomeFilter.All }?.title,
            ratingFilter.sorted().takeIf { it.isNotEmpty() }
                ?.joinToString(", ") { if (it == 0) "Unrated" else "$it★" },
        ).joinToString(" · ").ifEmpty { null }

    /** Hashing / server check in progress: uploading is locked. */
    val uploadLocked: Boolean get() = indexing.running
}

private data class RatingInfo(
    val enabled: Boolean,
    val ratings: Map<Long, Int>,
    val filter: Set<Int>,
)

private data class Criteria(
    val filter: HomeFilter,
    val favorites: Set<Long>,
    val ratings: Map<Long, Int>,
    val ratingFilter: Set<Int>,
)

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

    private val filter = MutableStateFlow(HomeFilter.All)
    private val viewerIndex = MutableStateFlow<Int?>(null)
    private val selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val ratingFilter = MutableStateFlow<Set<Int>>(emptySet())
    private val ratingsEnabled = pref.observeRatingsEnabled()

    private data class Content(
        val photos: List<MediaImage>,
        val sections: List<PhotoSection>,
    )

    /** Saved email of the signed-in user (null when nothing is saved). */
    val userEmail: StateFlow<String?> = pref.observeUserEmail()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Photos in Recently Deleted disappear from the gallery. */
    private val liveImages = combine(gallery.visibleImages, activity.trashed) { images, trashed ->
        if (trashed.isEmpty()) images else images.filter { it.id !in trashed }
    }

    // The rating filter only counts while star ratings are switched on in Profile.
    private val criteria = combine(
        filter, activity.favorites, activity.ratings, ratingFilter, ratingsEnabled,
    ) { f, favs, ratings, rf, enabled -> Criteria(f, favs, ratings, if (enabled) rf else emptySet()) }

    private val content = combine(liveImages, criteria) { images, c ->
        if (c.filter == HomeFilter.All && c.ratingFilter.isEmpty()) {
            // Sections of the whole gallery are usually already built (the splash screen does it).
            Content(images, gallery.layoutFor(images).sections)
        } else {
            val shown = when (c.filter) {
                HomeFilter.All -> images
                HomeFilter.Favorites -> images.filter { it.id in c.favorites }
                HomeFilter.CapturedByMe -> images.filter { it.isCaptured() }
            }.let { list ->
                if (c.ratingFilter.isEmpty()) list
                else list.filter { (c.ratings[it.id] ?: 0) in c.ratingFilter }
            }
            Content(shown, shown.groupByDay())
        }
    }.flowOn(Dispatchers.Default)

    private val base = combine(
        content, gallery.isLoaded, filter, viewerIndex, selectedIds,
    ) { c, loaded, f, viewer, selected ->
        HomeUiState(
            isLoading = !loaded,
            filter = f,
            photos = c.photos,
            sections = c.sections,
            viewerIndex = viewer,
            selectedIds = selected,
        )
    }

    // "Synced" now comes from Room (same source as the Collections screen), not from the old DataStore set.
    private val syncInfo = combine(
        hashes.syncedMediaIds, uploads.state, indexer.progress,
    ) { synced, up, idx -> SyncInfo(synced, up, idx) }

    private val ratingInfo = combine(
        ratingsEnabled, activity.ratings, ratingFilter,
    ) { enabled, ratings, rf -> RatingInfo(enabled, ratings, rf) }

    val uiState: StateFlow<HomeUiState> = combine(
        base, privacy.customCollections, activity.favorites, syncInfo, ratingInfo,
    ) { s, collections, favs, sync, rating ->
        s.copy(
            collections = collections,
            favorites = favs,
            ratingsEnabled = rating.enabled,
            ratings = if (rating.enabled) rating.ratings else emptyMap(),
            ratingFilter = if (rating.enabled) rating.filter else emptySet(),
            // Photos the upload manager just finished count as synced right away (see UploadState.uploadedIds)
            synced = if (sync.upload.uploadedIds.isEmpty()) sync.synced else sync.synced + sync.upload.uploadedIds,
            upload = sync.upload,
            indexing = sync.indexing,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Upload results and errors ("Uploaded 12 photos", ...). */
    val uploadEvents = uploads.events

    // ---- Layout (Grid / List / Calendar) ----
    // Kept here, not in the screen, so leaving the Home tab and coming back shows it straight away.
    private val _layout = MutableStateFlow(HomeLayout.Grid)
    val layout: StateFlow<HomeLayout> = _layout
    private var layoutChosen = false

    init {
        // The layout from last time. A choice made before it is read wins.
        viewModelScope.launch {
            val saved = pref.getHomeLayout()?.let { name -> HomeLayout.entries.firstOrNull { it.name == name } }
            if (saved != null && !layoutChosen) _layout.value = saved
        }
    }

    fun setLayout(newLayout: HomeLayout) {
        layoutChosen = true
        _layout.value = newLayout
        viewModelScope.launch { pref.setHomeLayout(newLayout.name) }
    }

    fun setFilter(newFilter: HomeFilter) {
        clearSelection()
        filter.value = newFilter
    }

    /** Turns one rating (0 = Unrated, 1..5) on or off in the rating filter. */
    fun toggleRatingFilter(rating: Int) {
        clearSelection()
        ratingFilter.update { if (rating in it) it - rating else it + rating }
    }

    /** Back to everything: no "Show" filter and no rating filter. */
    fun clearFilters() {
        clearSelection()
        filter.value = HomeFilter.All
        ratingFilter.value = emptySet()
    }

    /** Called when the person leaves the Home tab: next time it opens fresh. */
    fun resetScreen() {
        viewerIndex.value = null
        filter.value = HomeFilter.All
        ratingFilter.value = emptySet()
        selectedIds.value = emptySet()
    }

    fun openViewer(index: Int) {
        viewerIndex.value = index
    }

    fun closeViewer() {
        viewerIndex.value = null
    }

    // ---- Selection ----
    fun toggleSelected(id: Long) = selectedIds.update { if (id in it) it - id else it + id }

    /** Replaces the whole selection (used by drag-to-select). */
    fun setSelection(ids: Set<Long>) {
        selectedIds.value = ids
    }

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