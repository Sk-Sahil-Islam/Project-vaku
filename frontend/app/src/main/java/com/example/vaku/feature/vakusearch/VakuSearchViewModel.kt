package com.example.vaku.feature.vakusearch

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.example.vaku.core.common.Resource
import com.example.vaku.data.remote.dto.image.SearchImagesResponse
import com.example.vaku.di.AuthState
import com.example.vaku.di.AuthStateManager
import com.example.vaku.domain.repository.ActivityRepository
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.repository.GalleryRepository
import com.example.vaku.domain.repository.PhotoHashRepository
import com.example.vaku.domain.repository.PhotoRepository
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/** Where the Vaku search for the text in the box stands. */
enum class VakuSearchPhase { Idle, SignedOut, Searching, Failed, Done }

@Immutable
data class VakuSearchUiState(
    val query: String = "",
    val phase: VakuSearchPhase = VakuSearchPhase.Idle,
    /** Photos ON THIS PHONE that the server matched, best match first. */
    val results: List<MediaImage> = emptyList(),
    val viewerIndex: Int? = null,
)

/** The query sent with the search key. [nonce] lets the same text run again (try again). */
private data class Submitted(val query: String, val nonce: Int)

private sealed interface Remote {
    data object Idle : Remote
    data class SignedOut(val query: String) : Remote
    data class Loading(val query: String) : Remote
    /** [mediaIds] are the LOCAL photos that match, best first. */
    data class Done(val query: String, val mediaIds: List<Long>) : Remote
    data class Failed(val query: String) : Remote
}

/**
 * Vaku search: "find photos by describing them", answered by the server (POST /images/search). It is the only search
 * that calls the API, and it never looks at the on-device labels: the basic search on Home does the opposite
 * (see SearchViewModel).
 *
 * Every sha_id the server returns is mapped to the photos on THIS phone that have that hash (Room photo_hash).
 * Results that are not on this phone are dropped. A newer search cancels the running one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class VakuSearchViewModel @Inject constructor(
    gallery: GalleryRepository,
    private val photos: PhotoRepository,
    private val hashes: PhotoHashRepository,
    private val authStateManager: AuthStateManager,
    activity: ActivityRepository,
) : ViewModel() {

    private val rawQuery = MutableStateFlow("")
    private val submitted = MutableStateFlow(Submitted("", 0))
    private val viewerIndex = MutableStateFlow<Int?>(null)

    /** Photos in Recently Deleted do not show up in the results. */
    private val liveImages = combine(gallery.visibleImages, activity.trashed) { images, trashed ->
        if (trashed.isEmpty()) images else images.filter { it.id !in trashed }
    }

    private val remote: Flow<Remote> = submitted
        .flatMapLatest { sub ->
            val q = sub.query
            flow {
                if (q.isEmpty()) {
                    emit(Remote.Idle)
                    return@flow
                }
                if (authStateManager.authState.value !is AuthState.Authenticated) {
                    emit(Remote.SignedOut(q))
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

    val uiState: StateFlow<VakuSearchUiState> = combine(
        rawQuery, submitted, remote, liveImages, viewerIndex,
    ) { query, sub, r, images, viewer ->
        val trimmed = sub.query
        // Results only while the box still holds the text that was searched
        val current = trimmed.isNotEmpty() && trimmed == query.trim()
        if (!current) {
            return@combine VakuSearchUiState(query = query, viewerIndex = viewer)
        }
        when {
            r is Remote.Done && r.query == trimmed -> {
                val byId = images.associateBy { it.id }
                VakuSearchUiState(query, VakuSearchPhase.Done, r.mediaIds.mapNotNull { byId[it] }, viewer)
            }
            r is Remote.SignedOut && r.query == trimmed -> VakuSearchUiState(query, VakuSearchPhase.SignedOut, viewerIndex = viewer)
            r is Remote.Failed && r.query == trimmed -> VakuSearchUiState(query, VakuSearchPhase.Failed, viewerIndex = viewer)
            // Sent, and the server has not answered yet
            else -> VakuSearchUiState(query, VakuSearchPhase.Searching, viewerIndex = viewer)
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VakuSearchUiState())

    fun onQueryChange(text: String) {
        rawQuery.value = text
    }

    /** The search key (and "Try again"). */
    fun onSubmit() {
        val q = rawQuery.value.trim()
        if (q.isNotEmpty()) submitted.update { Submitted(q, it.nonce + 1) }
    }

    fun openViewer(index: Int) {
        viewerIndex.value = index
    }

    fun closeViewer() {
        viewerIndex.value = null
    }

    private companion object {
        /** `limit` sent to POST /images/search. */
        const val SEARCH_LIMIT = 50
    }
}