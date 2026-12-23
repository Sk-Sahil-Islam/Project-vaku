package com.example.vaku.feature.home

import com.example.vaku.data.repository.TagLoad
import com.example.vaku.data.repository.TagSyncManager
import com.example.vaku.di.AuthState
import com.example.vaku.di.AuthStateManager
import androidx.compose.runtime.Immutable
import com.example.vaku.core.util.allTagsByUse
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.domain.repository.ActivityRepository
import com.example.vaku.domain.model.CustomCollection
import com.example.vaku.domain.repository.GalleryRepository
import com.example.vaku.feature.hashing.IndexProgress
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.feature.hashing.PhotoHashIndexer
import com.example.vaku.domain.repository.PhotoHashRepository
import com.example.vaku.domain.model.PhotoSection
import com.example.vaku.domain.repository.PrivacyRepository
import com.example.vaku.feature.upload.UploadManager
import com.example.vaku.feature.upload.UploadState
import com.example.vaku.data.pref.VakuPref
import com.example.vaku.feature.collections.isCaptured
import com.example.vaku.core.util.groupByDay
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
import com.example.vaku.feature.search.label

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
    /**
     * How many photos each rating level has inside the current "Show" filter, ignoring the rating filter itself
     * (0 = Unrated, 1..5). The rating sheet shows these under each star so you know what a tap gives.
     */
    val ratingCounts: Map<Int, Int> = emptyMap(),
    /** Every tag in use, most used first (for the Tags filter). */
    val allTags: List<String> = emptyList(),
    /**
     * How many photos each tag has inside the current "Show" and rating filters, ignoring the tag filter itself
     * (key = the tag in lower case). The tag sheet shows these next to each tag.
     */
    val tagCounts: Map<String, Int> = emptyMap(),
    /** Tags Home is filtered to: photos with any of them are shown. */
    val tagFilter: Set<String> = emptySet(),
    val tagsEnabled: Boolean = false,
    val hasTags: Boolean = false,
    val tagLoad: TagLoad = TagLoad.Ready,
    val synced: Set<Long> = emptySet(),
    val upload: UploadState = UploadState(),
    val indexing: IndexProgress = IndexProgress(),
) {
    val selecting: Boolean get() = selectedIds.isNotEmpty()

    /** Anything narrowing the grid: a "Show" filter and / or ratings. */
    val filtersActive: Boolean get() = filter != HomeFilter.All || ratingFilter.isNotEmpty() || tagFilter.isNotEmpty()

    /** Name of what the grid is narrowed to ("Favorites · 4★, 5★"), null when nothing is. */
    val filterTitle: String?
        get() = listOfNotNull(
            filter.takeIf { it != HomeFilter.All }?.title,
            ratingFilterLabel(ratingFilter),
            tagFilter.sortedBy { it.lowercase() }.joinToString(", ").ifEmpty { null },
        ).joinToString(" · ").ifEmpty { null }

    /** Hashing / server check in progress: uploading is locked. */
    val uploadLocked: Boolean get() = indexing.running
}

/** "Unrated, 1–3★, 5★": runs of consecutive star levels are folded so the label stays short. */
internal fun ratingFilterLabel(ratings: Set<Int>): String? {
    if (ratings.isEmpty()) return null
    val parts = mutableListOf<String>()
    if (0 in ratings) parts += "Unrated"
    val stars = ratings.filter { it in 1..5 }.sorted()
    var i = 0
    while (i < stars.size) {
        var j = i
        while (j + 1 < stars.size && stars[j + 1] == stars[j] + 1) j++
        parts += if (j == i) "${stars[i]}★" else "${stars[i]}–${stars[j]}★"
        i = j + 1
    }
    return parts.joinToString(", ")
}

private data class RatingInfo(
    val enabled: Boolean,
    val ratings: Map<Long, Int>,
    val filter: Set<Int>,
    val counts: Map<Int, Int>,
)

private data class TagInfo(
    val all: List<String>,
    val counts: Map<String, Int>,
    val filter: Set<String>,
    val enabled: Boolean,
    /** Some photo has a tag, whether or not tags are switched on. */
    val hasTags: Boolean,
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
    authStateManager: AuthStateManager,
    tagSync: TagSyncManager,
) : ViewModel() {

    private val filter = MutableStateFlow(HomeFilter.All)
    private val viewerIndex = MutableStateFlow<Int?>(null)
    private val selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val ratingFilter = MutableStateFlow<Set<Int>>(emptySet())
    private val tagFilter = MutableStateFlow<Set<String>>(emptySet())
    private val ratingsEnabled = pref.observeRatingsEnabled()
    private val tagsEnabled = pref.observeTagsEnabled()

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

    // A tag filter for a tag that no longer exists (renamed / deleted) is ignored
    private val visibleTags = combine(activity.tags, tagsEnabled) { tags, on -> if (on) tags else emptyMap() }

    private val activeTagFilter = combine(visibleTags, tagFilter) { tags, tf ->
        val live = tags.values.flatten().mapTo(HashSet()) { it.lowercase() }
        tf.filterTo(HashSet()) { it.lowercase() in live }.toSet()
    }

    private val content = combine(liveImages, criteria, visibleTags, activeTagFilter) { images, c, tags, tf ->
        if (c.filter == HomeFilter.All && c.ratingFilter.isEmpty() && tf.isEmpty()) {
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
            }.let { list ->
                if (tf.isEmpty()) list
                else {
                    val wanted = tf.mapTo(HashSet()) { it.lowercase() }
                    list.filter { img -> tags[img.id]?.any { it.lowercase() in wanted } == true }
                }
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

    // Photos per rating level for the rating sheet. Counted inside the "Show" filter (Favorites ...) but not the
    // rating filter, so the numbers do not collapse to zero as you pick stars. Only while ratings are on.
    private val ratingCounts = combine(
        liveImages, activity.favorites, filter, activity.ratings, ratingsEnabled,
    ) { images, favs, f, ratings, enabled ->
        if (!enabled) {
            emptyMap<Int, Int>()
        } else {
            val counts = HashMap<Int, Int>(8)
            for (img in images) {
                val inScope = when (f) {
                    HomeFilter.All -> true
                    HomeFilter.Favorites -> img.id in favs
                    HomeFilter.CapturedByMe -> img.isCaptured()
                }
                if (inScope) {
                    val r = ratings[img.id] ?: 0
                    counts[r] = (counts[r] ?: 0) + 1
                }
            }
            counts
        }
    }.flowOn(Dispatchers.Default)

    // Photos per tag for the tag sheet. Counted inside the "Show" and rating filters but not the tag filter itself.
    private val tagCounts = combine(liveImages, criteria, visibleTags) { images, c, tags ->
        val counts = HashMap<String, Int>()
        for (img in images) {
            val inScope = when (c.filter) {
                HomeFilter.All -> true
                HomeFilter.Favorites -> img.id in c.favorites
                HomeFilter.CapturedByMe -> img.isCaptured()
            } && (c.ratingFilter.isEmpty() || (c.ratings[img.id] ?: 0) in c.ratingFilter)
            if (inScope) tags[img.id]?.forEach { t -> val k = t.lowercase(); counts[k] = (counts[k] ?: 0) + 1 }
        }
        counts
    }.flowOn(Dispatchers.Default)

    private val tagInfo = combine(
        visibleTags, activeTagFilter, tagCounts, tagsEnabled, activity.tags,
    ) { tags, tf, counts, on, saved ->
        TagInfo(allTagsByUse(tags), counts, tf, on, saved.values.any { it.isNotEmpty() })
    }

    private val ratingInfo = combine(
        ratingsEnabled, activity.ratings, ratingFilter, ratingCounts,
    ) { enabled, ratings, rf, counts -> RatingInfo(enabled, ratings, rf, counts) }

    // Nothing to wait for when signed out or when tag sync is off
    private val tagLoad = combine(
        authStateManager.authState, pref.observeTagSyncEnabled(), tagSync.load,
    ) { auth, sync, load -> if (auth is AuthState.Authenticated && sync) load else TagLoad.Ready }

    val uiState: StateFlow<HomeUiState> = combine(
        base, privacy.customCollections, activity.favorites, syncInfo, combine(ratingInfo, tagInfo, tagLoad) { r, t, l -> Triple(r, t, l) },
    ) { s, collections, favs, sync, extra ->
        val (rating, tagState, load) = extra
        s.copy(
            allTags = tagState.all,
            tagCounts = tagState.counts,
            tagFilter = tagState.filter,
            tagsEnabled = tagState.enabled,
            hasTags = tagState.hasTags,
            tagLoad = load,
            collections = collections,
            favorites = favs,
            ratingsEnabled = rating.enabled,
            ratings = if (rating.enabled) rating.ratings else emptyMap(),
            ratingFilter = if (rating.enabled) rating.filter else emptySet(),
            ratingCounts = if (rating.enabled) rating.counts else emptyMap(),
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

    /** Replaces the whole rating filter (the sheet's quick picks and Clear). */
    fun setRatingFilter(ratings: Set<Int>) {
        clearSelection()
        ratingFilter.value = ratings
    }

    /** Turns one tag on or off in the tag filter. */
    fun toggleTagFilter(tag: String) {
        clearSelection()
        tagFilter.update { set ->
            if (set.any { it.equals(tag, ignoreCase = true) }) set.filterNot { it.equals(tag, ignoreCase = true) }.toSet()
            else set + tag
        }
    }

    fun enableTags() {
        viewModelScope.launch { pref.setTagsEnabled(true) }
    }

    /** Replaces the whole tag filter (the sheet's Clear). */
    fun setTagFilter(tags: Set<String>) {
        clearSelection()
        tagFilter.value = tags
    }

    /** Back to everything: no "Show" filter, no rating filter, no tag filter. */
    fun clearFilters() {
        clearSelection()
        filter.value = HomeFilter.All
        ratingFilter.value = emptySet()
        tagFilter.value = emptySet()
    }

    /** Called when the person leaves the Home tab: next time it opens fresh. */
    fun resetScreen() {
        viewerIndex.value = null
        filter.value = HomeFilter.All
        ratingFilter.value = emptySet()
        tagFilter.value = emptySet()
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
                uploads.announce("Already added, or left out of Vaku Search.")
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

    /** After Android's trash dialog was approved: the photos are already in the system trash, only the app's side is left. */
    fun onMovedToSystemTrash(ids: Set<Long>) {
        clearSelection()
        viewerIndex.value = null
        uploads.dropFromQueue(ids)
        gallery.refresh()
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