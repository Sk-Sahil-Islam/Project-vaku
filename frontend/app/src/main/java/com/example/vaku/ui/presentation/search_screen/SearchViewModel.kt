package com.example.vaku.ui.presentation.search_screen

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.common.Resource
import com.example.vaku.data.GalleryRepository
import com.example.vaku.data.MediaImage
import com.example.vaku.data.PhotoHashRepository
import com.example.vaku.data.PrivacyRepository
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
)

private data class ResultState(val results: List<MediaImage>, val searching: Boolean)

/** Outcome of the server search for one (trimmed) query. */
private sealed interface Remote {
    data object Idle : Remote
    data object Loading : Remote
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
    private val authStateManager: AuthStateManager,
) : ViewModel() {

    private val rawQuery = MutableStateFlow("")
    private val viewerIndex = MutableStateFlow<Int?>(null)

    /** Local text match: instant. */
    private val localQuery = rawQuery.debounce(LOCAL_DEBOUNCE_MS).distinctUntilChanged()

    /**
     * Server search: POST /images/search, then every returned sha_id is mapped to the photos on THIS phone
     * that have that hash (Room photo_hash). Results that are not on this phone are dropped.
     * A newer query cancels the running request.
     */
    private val remote: Flow<Remote> = rawQuery
        .debounce(REMOTE_DEBOUNCE_MS)
        .map { it.trim() }
        .distinctUntilChanged()
        .flatMapLatest { q ->
            flow {
                if (q.isEmpty()) {
                    emit(Remote.Idle)
                    return@flow
                }
                if (authStateManager.authState.value !is AuthState.Authenticated) {
                    emit(Remote.Failed(q))
                    return@flow
                }
                emit(Remote.Loading)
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
    private val resultState = combine(remote, localQuery, gallery.visibleImages) { r, q, images ->
        val trimmed = q.trim()
        val local = localMatches(trimmed, images)
        when {
            trimmed.isEmpty() -> ResultState(emptyList(), searching = false)

            r is Remote.Done && r.query == trimmed -> {
                val byId = images.associateBy { it.id }
                val fromServer = r.mediaIds.mapNotNull { byId[it] }
                val seen = fromServer.mapTo(HashSet()) { it.id }
                ResultState(fromServer + local.filter { it.id !in seen }, searching = false)
            }

            r is Remote.Failed && r.query == trimmed -> ResultState(local, searching = false)

            // Request pending (or typing): show the local matches right away
            else -> ResultState(local, searching = true)
        }
    }.flowOn(Dispatchers.Default)

    private val suggestions = gallery.visibleImages.map { buildSuggestions(it) }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<SearchUiState> = combine(
        rawQuery, resultState, suggestions, privacy.recentSearches, viewerIndex,
    ) { query, res, sugg, recent, viewer ->
        SearchUiState(query, res.results, res.searching, recent, sugg, viewer)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun onQueryChange(text: String) {
        rawQuery.value = text
    }

    fun onSubmit() {
        val q = rawQuery.value
        viewModelScope.launch { privacy.addRecentSearch(q) }
    }

    fun onSuggestionClick(text: String) {
        rawQuery.value = text
        viewModelScope.launch { privacy.addRecentSearch(text) }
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

    private fun localMatches(query: String, images: List<MediaImage>): List<MediaImage> {
        val tokens = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return if (tokens.isEmpty()) emptyList()
        else images.filter { img -> tokens.all { img.searchText.contains(it) } }
    }

    private fun buildSuggestions(images: List<MediaImage>): List<String> {
        if (images.isEmpty()) return emptyList()
        val albums = images.groupingBy { it.albumName }.eachCount()
            .entries.sortedByDescending { it.value }.take(5).map { it.key }
        val cal = Calendar.getInstance()
        val years = images
            .map { cal.timeInMillis = it.takenAt; cal.get(Calendar.YEAR) }
            .distinct().take(3).map { it.toString() }
        return albums + years
    }

    private companion object {
        const val LOCAL_DEBOUNCE_MS = 200L
        /** Longer than the local one, so the server isn't called on every keystroke. */
        const val REMOTE_DEBOUNCE_MS = 450L
        /** `limit` sent to POST /images/search. */
        const val SEARCH_LIMIT = 50
    }
}