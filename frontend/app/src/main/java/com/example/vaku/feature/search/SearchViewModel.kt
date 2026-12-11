package com.example.vaku.feature.search

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.core.common.Resource
import com.example.vaku.domain.repository.ActivityRepository
import com.example.vaku.data.pref.VakuPref
import com.example.vaku.domain.repository.GalleryRepository
import com.example.vaku.core.util.allTagsByUse
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.repository.PhotoHashRepository
import com.example.vaku.domain.repository.PrivacyRepository
import com.example.vaku.data.remote.dto.image.SearchImagesResponse
import com.example.vaku.di.AuthState
import com.example.vaku.di.AuthStateManager
import com.example.vaku.domain.repository.PhotoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

@Immutable
data class SearchUiState(
    val query: String = "",
    val results: List<MediaImage> = emptyList(),
    /** The server search for the current query is still running. */
    val searching: Boolean = false,
    val recent: List<String> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val viewerIndex: Int? = null,
    /** The results belong to the text in the box (it was sent with the search key). While typing something new: false. */
    val showResults: Boolean = false,
)

private data class ResultState(val results: List<MediaImage>, val searching: Boolean)

/** The query the person sent with the search key (or by tapping a suggestion). [nonce] lets the same text run again. */
private data class Submitted(val query: String, val nonce: Int)

/** Outcome of the server search for one (trimmed) query. */
private sealed interface Remote {
    data object Idle : Remote
    data class Loading(val query: String) : Remote
    /** [mediaIds] are the LOCAL photos that match, best first. */
    data class Done(val query: String, val mediaIds: List<Long>) : Remote
    /** Not logged in, offline, or the server said no: only the local match is shown. */
    data class Failed(val query: String) : Remote
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    gallery: GalleryRepository,
    private val privacy: PrivacyRepository,
    private val photos: PhotoRepository,
    private val hashes: PhotoHashRepository,
    private val activity: ActivityRepository,
    private val authStateManager: AuthStateManager,
    pref: VakuPref,
) : ViewModel() {

    /** Tags are searchable only while they are switched on in Profile. */
    private val tagsForSearch = combine(activity.tags, pref.observeTagsEnabled()) { tags, on -> if (on) tags else emptyMap() }

    private val rawQuery = MutableStateFlow("")
    private val viewerIndex = MutableStateFlow<Int?>(null)

    /** Nothing is searched while typing. The search key (or a tapped suggestion / recent search) sets this. */
    private val submitted = MutableStateFlow(Submitted("", 0))

    /**
     * Server search: POST /images/search, together with the local match, ONLY after the search key was pressed
     * (or a suggestion / recent search was tapped), never while typing. Every returned sha_id is mapped to the photos on THIS phone that have that
     * hash (Room photo_hash). Results that are not on this phone are dropped. A newer search cancels the running one.
     */
    private val remote: Flow<Remote> = submitted
        .flatMapLatest { sub ->
            val q = sub.query
            flow {
                if (q.isEmpty()) {
                    emit(Remote.Idle)
                    return@flow
                }
                if (authStateManager.authState.value !is AuthState.Authenticated) {
                    emit(Remote.Failed(q))
                    return@flow
                }
                emit(Remote.Loading(q))
                var response: SearchImagesResponse? = null
                photos.searchImages(q, SEARCH_LIMIT).collect { r ->
                    if (r is Resource.Success) response = r.data
                }
                val resp = response
                if (resp == null) {
                    emit(Remote.Failed(q))
                } else {
                    // Keep the server's order (best match first)
                    val shaIds = resp.results.orEmpty().mapNotNull { it.shaId }
                    emit(Remote.Done(q, hashes.mediaIdsFor(shaIds)))
                }
            }
        }
        .onStart { emit(Remote.Idle) }

    /**
     * Server matches first (best first), then local text matches that the server did not return.
     * The server only knows photos that were uploaded, so local matches keep the rest searchable.
     */
    private val resultState = combine(remote, submitted, gallery.visibleImages, tagsForSearch) { r, sub, images, tags ->
        val trimmed = sub.query.trim()
        val local = localMatches(trimmed, images, tags)
        when {
            trimmed.isEmpty() -> ResultState(emptyList(), searching = false)

            r is Remote.Done && r.query == trimmed -> {
                val byId = images.associateBy { it.id }
                val fromServer = r.mediaIds.mapNotNull { byId[it] }
                val seen = fromServer.mapTo(HashSet()) { it.id }
                ResultState(fromServer + local.filter { it.id !in seen }, searching = false)
            }

            r is Remote.Failed && r.query == trimmed -> ResultState(local, searching = false)

            // The server search for this exact text is running: local matches now, server matches when they arrive
            r is Remote.Loading && r.query == trimmed -> ResultState(local, searching = true)

            // The search was just sent and the server has not answered yet: show the local matches, no "No matches" flash
            else -> ResultState(local, searching = true)
        }
    }.flowOn(Dispatchers.Default)

    private val suggestions = combine(gallery.visibleImages, tagsForSearch) { images, tags ->
        buildSuggestions(images, allTagsByUse(tags))
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<SearchUiState> = combine(
        combine(rawQuery, submitted) { q, s -> q to s },
        resultState, suggestions, privacy.recentSearches, viewerIndex,
    ) { (query, sub), res, sugg, recent, viewer ->
        // Results only while the box still holds the text that was searched; typing something else brings the suggestions back
        val showResults = sub.query.isNotEmpty() && sub.query == query.trim()
        SearchUiState(
            query = query,
            results = if (showResults) res.results else emptyList(),
            searching = showResults && res.searching,
            recent = recent,
            suggestions = sugg,
            viewerIndex = viewer,
            showResults = showResults,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun onQueryChange(text: String) {
        rawQuery.value = text
    }

    /** The search key: remember the search and ask the server (when signed in). */
    fun onSubmit() = submit(rawQuery.value)

    fun onSuggestionClick(text: String) {
        rawQuery.value = text
        submit(text)
    }

    private fun submit(text: String) {
        viewModelScope.launch { privacy.addRecentSearch(text) }
        val q = text.trim()
        if (q.isNotEmpty()) submitted.update { Submitted(q, it.nonce + 1) }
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

    /** Photos whose name / album / date or tags contain every word of the query (tags work like iPhone keywords). */
    private fun localMatches(query: String, images: List<MediaImage>, tags: Map<Long, List<String>>): List<MediaImage> {
        val tokens = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        val matches = images.filter { img ->
            val text = tags[img.id]?.joinToString(" ", prefix = img.searchText + " ") { it.lowercase() } ?: img.searchText
            tokens.all { text.contains(it) }
        }
        // A photo that carries the searched tag comes before photos that only match by name / date
        val tagged = matches.filter { img -> tags[img.id]?.any { t -> tokens.all { t.lowercase().contains(it) } } == true }
        val taggedIds = tagged.mapTo(HashSet()) { it.id }
        return tagged + matches.filter { it.id !in taggedIds }
    }

    private fun buildSuggestions(images: List<MediaImage>, tags: List<String>): List<String> {
        if (images.isEmpty()) return tags.take(8)
        val albums = images.groupingBy { it.albumName }.eachCount()
            .entries.sortedByDescending { it.value }.take(5).map { it.key }
        val cal = Calendar.getInstance()
        val years = images
            .map { cal.timeInMillis = it.takenAt; cal.get(Calendar.YEAR) }
            .distinct().take(3).map { it.toString() }
        return tags.take(8) + albums + years
    }

    private companion object {
        /** `limit` sent to POST /images/search. */
        const val SEARCH_LIMIT = 50
    }
}