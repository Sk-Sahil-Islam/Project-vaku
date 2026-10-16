package com.example.vaku.ui.presentation.search_screen

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.data.GalleryRepository
import com.example.vaku.data.MediaImage
import com.example.vaku.data.PrivacyRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

@Immutable
data class SearchUiState(
    val query: String = "",
    val results: List<MediaImage> = emptyList(),
    val recent: List<String> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val viewerIndex: Int? = null,
)

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    gallery: GalleryRepository,
    private val privacy: PrivacyRepository,
) : ViewModel() {

    private val rawQuery = MutableStateFlow("")
    private val viewerIndex = MutableStateFlow<Int?>(null)

    private val activeQuery = rawQuery.debounce(200).distinctUntilChanged()

    // TODO: when the backend is ready, replace this local match with the natural-language search API call.
    private val results = combine(activeQuery, gallery.visibleImages) { q, images ->
        val tokens = q.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) emptyList()
        else images.filter { img -> tokens.all { img.searchText.contains(it) } }
    }.flowOn(Dispatchers.Default)

    private val suggestions = gallery.visibleImages.map { buildSuggestions(it) }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<SearchUiState> = combine(
        rawQuery, results, suggestions, privacy.recentSearches, viewerIndex,
    ) { query, res, sugg, recent, viewer ->
        SearchUiState(query, res, recent, sugg, viewer)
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
}