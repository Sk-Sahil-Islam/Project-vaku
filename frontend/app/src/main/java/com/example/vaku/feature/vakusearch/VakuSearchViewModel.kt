package com.example.vaku.feature.vakusearch

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.example.vaku.core.common.Resource
import com.example.vaku.data.remote.dto.image.SearchImagesResponse
import com.example.vaku.data.remote.dto.image.SearchQuotaDto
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
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Where the Vaku search for the text in the box stands. */
enum class VakuSearchPhase { Idle, SignedOut, Searching, Failed, LimitReached, Done }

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
    data class LimitReached(val query: String) : Remote
}

/** Searching is only allowed once the daily limit is known ([Ready]). */
enum class QuotaStatus { Loading, Ready, Failed }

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

    /** The testing-phase daily limit. Null while unknown, or when there is none. */
    private val _quota = MutableStateFlow<SearchQuotaDto?>(null)
    val quota: StateFlow<SearchQuotaDto?> = _quota.asStateFlow()

    private val _quotaStatus = MutableStateFlow(QuotaStatus.Loading)
    val quotaStatus: StateFlow<QuotaStatus> = _quotaStatus.asStateFlow()

    /** True once the server has told us the limit (or that there is none). */
    private var quotaFetched = false

    /** The last answer. The flow restarts after the app was in the background, and that must not use up a search. */
    @Volatile
    private var answered: Pair<Submitted, Remote.Done>? = null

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
                answered?.let { (previous, done) ->
                    if (previous == sub) {
                        emit(done)
                        return@flow
                    }
                }
                emit(Remote.Loading(q))
                var response: SearchImagesResponse? = null
                var errorCode: Int? = null
                photos.searchImages(q, SEARCH_LIMIT).collect { r ->
                    if (r is Resource.Success) response = r.data
                    if (r is Resource.Error) errorCode = r.httpCode
                }
                val resp = response
                if (resp == null) {
                    val latest = loadQuota()
                    val usedUp = errorCode == 429 && latest?.remaining == 0
                    emit(if (usedUp) Remote.LimitReached(q) else Remote.Failed(q))
                } else {
                    _quota.value = resp.quota
                    // Keep the server's order (best match first)
                    val shaIds = resp.results.orEmpty().mapNotNull { it.shaId }
                    val done = Remote.Done(q, hashes.mediaIdsFor(shaIds))
                    answered = sub to done
                    emit(done)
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
            r is Remote.LimitReached && r.query == trimmed -> VakuSearchUiState(query, VakuSearchPhase.LimitReached, viewerIndex = viewer)
            // Sent, and the server has not answered yet
            else -> VakuSearchUiState(query, VakuSearchPhase.Searching, viewerIndex = viewer)
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VakuSearchUiState())

    /** Called when the screen opens, and by "Try again" when the limit could not be loaded. */
    fun refreshQuota() {
        // Guests have no quota: searching only shows them the login message
        if (authStateManager.authState.value !is AuthState.Authenticated) {
            _quotaStatus.value = QuotaStatus.Ready
            return
        }
        if (!quotaFetched) _quotaStatus.value = QuotaStatus.Loading
        viewModelScope.launch { loadQuota() }
    }

    /** Keeps the last known value if the server cannot be reached. */
    private suspend fun loadQuota(): SearchQuotaDto? {
        val response = photos.searchQuota()
        if (response == null) {
            if (!quotaFetched) _quotaStatus.value = QuotaStatus.Failed
            return _quota.value
        }
        _quota.value = response.quota
        quotaFetched = true
        _quotaStatus.value = QuotaStatus.Ready
        return response.quota
    }

    /**
     * What the search box shows. Compose state, so it changes in the same frame as the keystroke: a box fed from
     * [uiState] gets the text back late, and the cursor lands in the wrong place.
     */
    var queryText by mutableStateOf("")
        private set

    fun onQueryChange(text: String) {
        queryText = text
        rawQuery.value = text
    }

    /** The search key (and "Try again"). */
    fun onSubmit() {
        if (_quotaStatus.value != QuotaStatus.Ready) return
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