package com.example.vaku.data.repository

import android.util.Log
import com.example.vaku.data.pref.VakuPref
import com.example.vaku.data.remote.VakuApi
import com.example.vaku.data.remote.dto.image.PutTagsRequest
import com.example.vaku.data.remote.dto.image.TagRecordDto
import com.example.vaku.di.AuthState
import com.example.vaku.di.AuthStateManager
import com.example.vaku.feature.hashing.PhotoHashIndexer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import com.example.vaku.domain.repository.PhotoHashRepository
import com.example.vaku.domain.model.TagSnapshot
import com.example.vaku.domain.repository.ActivityRepository

/** Whether the account's tags have arrived on this phone yet. */
enum class TagLoad { Loading, Ready, Failed }

/**
 * Keeps the tags of uploaded photos in the user's account, so they survive a reinstall and show up on a second phone.
 *
 * The phone always reads and writes its own copy first (instant, works offline). This class only moves changes:
 *
 *  - PUSH: photos whose tags changed here (ActivityRepository.tagsDirty) are sent with PUT /images/tags, identified by
 *    the photo's SHA-256. Only photos the server already has can be sent; the others wait until they are uploaded.
 *  - PULL: GET /images/tags brings the account's tags down and matches them to local photos by SHA-256.
 *  - CONFLICTS: the newest edit wins (each record carries the time of its last edit).
 *
 * Runs only while the user is signed in, tags are switched on and "Sync tags" is on. Failures are silent: the changes
 * stay marked and go out the next time something triggers a sync.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@Singleton
class TagSyncManager @Inject constructor(
    private val activity: ActivityRepository,
    private val hashes: PhotoHashRepository,
    private val api: VakuApi,
    private val authStateManager: AuthStateManager,
    private val pref: VakuPref,
    private val indexer: PhotoHashIndexer,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var started = false

    private val _load = MutableStateFlow(TagLoad.Loading)
    val load: StateFlow<TagLoad> = _load.asStateFlow()

    // Only touched inside [mutex] / the single collector below.
    private var needPull = true
    private var lastPullServerTime: Long? = null

    /** Call once at app start. Does nothing the second time. */
    @Synchronized
    fun start() {
        if (started) return
        started = true
        scope.launch {
            combine(authStateManager.authState, pref.observeTagsEnabled(), pref.observeTagSyncEnabled()) { auth, tags, sync ->
                auth is AuthState.Authenticated && tags && sync
            }
                .distinctUntilChanged()
                .collectLatest { active ->
                    _load.value = TagLoad.Loading
                    if (!active) return@collectLatest
                    // Signed in (or just switched on): start with a full pull
                    needPull = true
                    lastPullServerTime = null
                    var lastSynced: Set<Long> = emptySet()
                    val indexing = indexer.progress.map { it.running }.distinctUntilChanged()
                    // Something to send, a photo became "on the server", or the photo check started / finished
                    combine(activity.tagsDirty, hashes.syncedMediaIds, indexing) { _, synced, busy -> synced to busy }
                        .debounce(DEBOUNCE_MS)
                        .collectLatest { (synced, busy) ->
                            // A newly matched photo may have tags that are older than the last pull,
                            // so ask for everything again, not only what changed since then
                            if (!lastSynced.containsAll(synced)) {
                                needPull = true
                                lastPullServerTime = null
                            }
                            lastSynced = synced
                            var wait = RETRY_MS
                            while (!syncNow(busy)) {
                                delay(wait)
                                wait = (wait * 2).coerceAtMost(MAX_RETRY_MS)
                            }
                        }
                }
        }
    }

    /** Pull first, so a tag the server refuses can never stop the download. False = try again later. */
    private suspend fun syncNow(indexing: Boolean): Boolean = mutex.withLock {
        try {
            if (needPull) pull()
            // While photos are still being checked, some tags cannot be matched to their photo yet
            _load.value = if (indexing) TagLoad.Loading else TagLoad.Ready
            push()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Tag sync failed, will retry: ${e.message}")
            if (needPull) _load.value = TagLoad.Failed
            false
        }
    }

    private suspend fun push() {
        val dirty = activity.dirtyTagSnapshots()
        if (dirty.isEmpty()) return

        val shaByMedia = hashes.hashesForMediaIds(dirty.map { it.id })
        val onServer = hashes.serverHashes()

        // One record per sha: if several local copies of the same bytes were edited, the newest edit is sent
        val bySha = HashMap<String, TagSnapshot>()
        for (d in dirty) {
            val sha = shaByMedia[d.id] ?: continue          // not hashed yet
            if (sha !in onServer) continue                   // not uploaded yet: stays marked
            val current = bySha[sha]
            if (current == null || d.stamp > current.stamp) bySha[sha] = d
        }
        if (bySha.isEmpty()) return

        for (chunk in bySha.entries.chunked(PUT_CHUNK)) {
            val response = api.putTags(PutTagsRequest(chunk.map { (sha, snap) -> TagRecordDto(sha, snap.tags, snap.stamp) }))
            // The answer is the final state (the account may already have had a newer edit): adopt it
            applyFromServer(response.items)
        }
    }

    private suspend fun pull() {
        val response = api.getTags(since = lastPullServerTime)
        applyFromServer(response.items)
        lastPullServerTime = response.serverTime ?: lastPullServerTime
        needPull = false
    }

    private suspend fun applyFromServer(items: List<TagRecordDto>) {
        if (items.isEmpty()) return
        val localBySha = hashes.mediaIdsBySha(items.map { it.shaId })
        val snapshots = items.flatMap { item ->
            localBySha[item.shaId.trim().lowercase()].orEmpty().map { mediaId ->
                TagSnapshot(mediaId, item.tags, item.updatedAt)
            }
        }
        activity.applyRemoteTags(snapshots)
    }

    private companion object {
        const val TAG = "TagSyncManager"
        const val DEBOUNCE_MS = 2_000L
        const val PUT_CHUNK = 200
        const val RETRY_MS = 5_000L
        const val MAX_RETRY_MS = 60_000L
    }
}