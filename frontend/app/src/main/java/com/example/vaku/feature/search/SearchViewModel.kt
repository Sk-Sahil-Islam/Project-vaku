package com.example.vaku.feature.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.domain.repository.ActivityRepository
import com.example.vaku.data.pref.VakuPref
import com.example.vaku.domain.repository.GalleryRepository
import com.example.vaku.core.util.allTagsByUse
import com.example.vaku.domain.model.LabelProgress
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.repository.PhotoLabelRepository
import com.example.vaku.domain.repository.PrivacyRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

enum class PhotoSort(val title: String) { NEWEST("Newest"), OLDEST("Oldest"), NAME("Name"), SIZE("Largest"), BEST("Best match") }

@Immutable
data class SearchFilters(
    val labels: Set<String> = emptySet(), // lower case
    val tags: Set<String> = emptySet(),
    val year: Int? = null,
    val sort: PhotoSort = PhotoSort.NEWEST,
) {
    val active: Boolean get() = labels.isNotEmpty() || tags.isNotEmpty() || year != null
}

/** What the gallery offers to filter by. Label keys are lower case. */
@Immutable
data class SearchCatalog(
    val ready: Boolean = false,
    val labelCounts: Map<String, Int> = emptyMap(),
    val covers: Map<String, Uri> = emptyMap(),
    val tags: List<String> = emptyList(),
    val years: List<Int> = emptyList(),
)

@Immutable
data class SearchUiState(
    val query: String = "",
    val results: List<MediaImage> = emptyList(),
    val recent: List<String> = emptyList(),
    /** True once a search was sent or a filter is on. Until then the screen shows the start page, not the whole gallery. */
    val searching: Boolean = false,
    val viewerIndex: Int? = null,
    /** False until the first list is ready, so "No photos" does not flash. */
    val loaded: Boolean = false,
    /** On-device photo labeling: while it runs, photos that are not analysed yet cannot match a label. */
    val indexing: LabelProgress = LabelProgress(),
    val filters: SearchFilters = SearchFilters(),
    val catalog: SearchCatalog = SearchCatalog(),
    /** Photos that the labels ticked (but not yet applied) in the label sheet would show. null = no sheet open. */
    val previewCount: Int? = null,
)

/** The query the person sent with the search key (or by tapping a suggestion). [nonce] lets the same text run again. */
private data class Submitted(val query: String, val nonce: Int)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    gallery: GalleryRepository,
    private val privacy: PrivacyRepository,
    private val activity: ActivityRepository,
    photoLabels: PhotoLabelRepository,
    pref: VakuPref,
) : ViewModel() {

    /** Photos in Recently Deleted are not searchable. */
    private val liveImages = combine(gallery.visibleImages, activity.trashed) { images, trashed ->
        if (trashed.isEmpty()) images else images.filter { it.id !in trashed }
    }

    /** Tags are searchable only while they are switched on in Profile. */
    private val tagsForSearch = combine(activity.tags, pref.observeTagsEnabled()) { tags, on -> if (on) tags else emptyMap() }

    /**
     * The saved labels grow batch by batch while the gallery is being analysed. Passing every batch on would rebuild
     * the whole result list over and over, so changes are let through at most once per [LABEL_THROTTLE_MS]
     * (the first value is not delayed).
     */
    private val labels = photoLabels.labels.throttleLatest(LABEL_THROTTLE_MS)

    private val rawQuery = MutableStateFlow("")

    /**
     * The text in the search box. The box has to get its own typing back at once: [uiState] arrives a moment later
     * (it is combined from several flows), and an out-of-date text there makes the cursor jump while typing.
     */
    var queryText by mutableStateOf("")
        private set
    private val viewerIndex = MutableStateFlow<Int?>(null)

    /** Nothing is searched while typing. The search key (or a tapped suggestion / recent search) sets this. */
    private val submitted = MutableStateFlow(Submitted("", 0))

    private val filters = MutableStateFlow(SearchFilters())

    /** Labels ticked in the label sheet but not applied yet. null while the sheet is closed, so nothing is counted. */
    private val previewLabels = MutableStateFlow<Set<String>?>(null)

    /** The sent text, only while the box still holds it. */
    private val activeQuery = combine(rawQuery, submitted) { q, s -> if (s.query == q.trim()) s else Submitted("", s.nonce) }
        .distinctUntilChanged()

    /** Basic search: text, labels, tags, year and sort, all on the phone. */
    private val results = combine(activeQuery, liveImages, tagsForSearch, labels, filters) { sub, images, tags, labels, f ->
        val found = matching(sub, images, tags, labels, f)
        when (f.sort) {
            PhotoSort.NEWEST -> found.sortedByDescending { it.takenAt }
            PhotoSort.OLDEST -> found.sortedBy { it.takenAt }
            PhotoSort.NAME -> found.sortedBy { it.name.lowercase() }
            PhotoSort.SIZE -> found.sortedByDescending { it.size }
            PhotoSort.BEST -> found
        }
    }.flowOn(Dispatchers.Default)

    /** How many photos the label sheet's "Show n photos" button will show for the ticked labels. */
    private val previewFilters = combine(previewLabels, filters) { p, f -> p?.let { f.copy(labels = it) } }
    private val previewCount: Flow<Int?> =
        combine(activeQuery, liveImages, tagsForSearch, labels, previewFilters) { sub, images, tags, labels, pf ->
            if (pf == null) null else matching(sub, images, tags, labels, pf).size
        }.flowOn(Dispatchers.Default)

    private val catalog = combine(liveImages, tagsForSearch, labels) { images, tags, labels ->
        val counts = HashMap<String, Int>()
        val covers = HashMap<String, Uri>()
        val years = sortedSetOf<Int>()
        val cal = Calendar.getInstance()
        images.forEach { img ->
            cal.timeInMillis = img.takenAt
            years += cal.get(Calendar.YEAR)
            labels[img.id]?.forEach { l ->
                counts[l] = (counts[l] ?: 0) + 1
                covers.putIfAbsent(l, img.uri)
            }
        }
        SearchCatalog(true, counts, covers, allTagsByUse(tags), years.sortedDescending())
    }.flowOn(Dispatchers.Default)
        // The screen and the label sheet do not wait for the counting to finish
        .onStart { emit(SearchCatalog()) }

    private val base = combine(
        rawQuery,
        results, privacy.recentSearches,
        combine(viewerIndex, photoLabels.progress, activeQuery) { v, p, a -> Triple(v, p, a) },
        filters,
    ) { query, res, recent, (viewer, indexing, sent), f ->
        SearchUiState(
            query = query,
            results = res,
            recent = recent,
            searching = sent.query.isNotEmpty() || f.active,
            viewerIndex = viewer,
            loaded = true,
            indexing = indexing,
            filters = f,
        )
    }

    val uiState: StateFlow<SearchUiState> = combine(base, catalog, previewCount) { state, c, n -> state.copy(catalog = c, previewCount = n) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun onFilters(change: SearchFilters) {
        filters.value = change
    }

    /** The label sheet tells which labels are ticked (not applied yet), or null when it closes. */
    fun onLabelPreview(labels: Set<String>?) {
        previewLabels.value = labels
    }

    fun onQueryChange(text: String) {
        queryText = text
        rawQuery.value = text
    }

    /** The search key: remember the search and show the local matches. */
    fun onSubmit() = submit(rawQuery.value)

    fun onSuggestionClick(text: String) {
        onQueryChange(text)
        submit(text)
    }

    private fun submit(text: String) {
        viewModelScope.launch { privacy.addRecentSearch(text) }
        val q = text.trim()
        if (q.isNotEmpty()) submitted.update { Submitted(q, it.nonce + 1) }
    }

    fun removeRecent(text: String) {
        viewModelScope.launch { privacy.removeRecentSearch(text) }
    }

    /** Undo of "Clear". [items] is newest first, so they are added back oldest first. */
    fun restoreRecent(items: List<String>) {
        viewModelScope.launch { items.asReversed().forEach { privacy.addRecentSearch(it) } }
    }

    fun clearRecent() {
        viewModelScope.launch { privacy.clearRecentSearches() }
    }

    fun openViewer(index: Int) {
        viewerIndex.value = index
    }

    fun closeViewer() {
        viewerIndex.value = null
    }

    /** The photos that match the text, labels, tags and year (not sorted). Nothing asked yet = no photos (the start page is shown). */
    private fun matching(
        sub: Submitted,
        images: List<MediaImage>,
        tags: Map<Long, List<String>>,
        labels: Map<Long, List<String>>,
        f: SearchFilters,
    ): List<MediaImage> {
        if (sub.query.isEmpty() && !f.active) return emptyList()
        val cal = Calendar.getInstance()
        return (if (sub.query.isEmpty()) images else localMatches(sub.query, images, tags, labels)).filter { img ->
            (f.labels.isEmpty() || labels[img.id]?.any { it in f.labels } == true) &&
                    (f.tags.isEmpty() || tags[img.id]?.any { it in f.tags } == true) &&
                    (f.year == null || cal.run { timeInMillis = img.takenAt; get(Calendar.YEAR) } == f.year)
        }
    }

    /**
     * Photos whose name / album / date, tags or on-device labels ("beach", "dog": what the image labeler sees in the
     * photo) contain every word of the query. Tags work like iPhone keywords.
     */
    private fun localMatches(
        query: String,
        images: List<MediaImage>,
        tags: Map<Long, List<String>>,
        labels: Map<Long, List<String>>,
    ): List<MediaImage> {
        val tokens = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        val matches = images.filter { img ->
            val text = buildString {
                append(img.searchText)
                tags[img.id]?.forEach { append(' ').append(it.lowercase()) }
                labels[img.id]?.forEach { append(' ').append(it) } // already lower case
            }
            tokens.all { text.contains(it) }
        }
        // A photo that carries the searched tag comes before photos that only match by name / date
        val tagged = matches.filter { img -> tags[img.id]?.any { t -> tokens.all { t.lowercase().contains(it) } } == true }
        val taggedIds = tagged.mapTo(HashSet()) { it.id }
        return tagged + matches.filter { it.id !in taggedIds }
    }

    private companion object {
        /** At most one refresh of the label-based results per this many ms while photos are being analysed. */
        const val LABEL_THROTTLE_MS = 1_200L

    }
}

/** Emits the first value at once, then the latest value at most once per [periodMs]. */
private fun <T> Flow<T>.throttleLatest(periodMs: Long): Flow<T> = channelFlow {
    var lastEmit = 0L
    collectLatest { value ->
        val wait = periodMs - (System.currentTimeMillis() - lastEmit)
        if (wait > 0) delay(wait) // a newer value cancels this wait and starts over with the newer value
        lastEmit = System.currentTimeMillis()
        send(value)
    }
}