package com.example.vaku.data.repository

import android.content.Context
import android.util.Log
import com.example.vaku.data.local.PhotoHashDao
import com.example.vaku.data.local.PhotoHashEntity
import com.example.vaku.data.remote.VakuApi
import com.example.vaku.data.remote.dto.image.CheckImagesRequest
import com.example.vaku.di.AuthState
import com.example.vaku.di.AuthStateManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import com.example.vaku.domain.repository.PrivacyRepository
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.feature.upload.UploadManager
import com.example.vaku.core.util.FileHasher
import com.example.vaku.domain.repository.PhotoHashRepository

/**
 * Single source of truth for "which local photo has which SHA-256" and "which of those the server has".
 * A photo counts as synced when its hash is in server_hash. That survives clearing app data
 * (re-hash the gallery, then POST /images/check) and renaming (the bytes don't change).
 */
@Singleton
class PhotoHashRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: PhotoHashDao,
    private val api: VakuApi,
    private val authStateManager: AuthStateManager,
) : PhotoHashRepository {
    private val checkMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * MediaStore ids of local photos that exist on the server. Replaces PrivacyRepository.syncedPhotoIds.
     *
     * ONE query is shared by every collector (Home, Collections, UploadManager) and the latest set is replayed
     * to new collectors. Before, each collector ran its own Room query, so after an upload batch they learned
     * "these photos are synced" at slightly different moments, and the UI flickered in between.
     */
    override val syncedMediaIds: Flow<Set<Long>> = dao.syncedMediaIds()
        .map { it.toSet() }
        .distinctUntilChanged()
        .shareIn(scope, SharingStarted.Eagerly, replay = 1)

    /** Hash of one photo: from Room if the file is unchanged, otherwise computed now and stored. */
    override suspend fun hashFor(image: MediaImage): String? = withContext(Dispatchers.IO) {
        val cached = dao.get(image.id)
        if (cached != null && cached.fileSize == image.size && cached.dateModified == image.dateModified) {
            return@withContext cached.sha256
        }
        FileHasher.sha256(context.contentResolver, image.uri)?.also {
            dao.upsert(listOf(PhotoHashEntity(image.id, it, image.size, image.dateModified)))
        }
    }

    /**
     * Brings Room in line with MediaStore:
     *  - photo no longer on the phone  -> its row is deleted
     *  - new or modified photo         -> hashed and saved (newest first, written in batches of 25)
     * [onProgress] is called after every photo; it may suspend (e.g. to run a server check).
     */
    override suspend fun reconcile(
        images: List<MediaImage>,
        onProgress: suspend (done: Int, total: Int) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val known = dao.allMeta().associateBy { it.mediaId }
        val present = images.mapTo(HashSet(images.size)) { it.id }

        known.keys.filter { it !in present }.chunked(500).forEach { dao.deleteByIds(it) }

        val todo = images.filter { img ->
            known[img.id]?.let { it.fileSize == img.size && it.dateModified == img.dateModified } != true
        }
        onProgress(0, todo.size)

        // Hash several photos at once (the work is mostly I/O + SHA-256, so it scales with a few threads).
        // Each window is hashed in parallel, then written to Room in ONE call, then progress is reported.
        val gate = Semaphore(HASH_PARALLELISM)
        var done = 0
        for (window in todo.chunked(WINDOW)) {
            ensureActive()
            val rows = coroutineScope {
                window.map { img ->
                    async {
                        gate.withPermit {
                            FileHasher.sha256(context.contentResolver, img.uri)
                                ?.let { PhotoHashEntity(img.id, it, img.size, img.dateModified) }
                        }
                    }
                }.awaitAll()
            }.filterNotNull()
            if (rows.isNotEmpty()) dao.upsert(rows)
            done += window.size
            onProgress(done, todo.size)
        }
    }

    override suspend fun serverHashes(): Set<String> = dao.serverHashes().toHashSet()

    /** Call after the server accepted these hashes. */
    override suspend fun markUploaded(hashes: Collection<String>) {
        if (hashes.isEmpty()) return
        dao.recordUploaded(hashes.toList())
    }

    /**
     * Asks POST /images/check which of our hashes the server has.
     *  - full = false: only hashes never checked before (new photos). Cheap, safe to call often.
     *  - full = true : every local hash. Also notices photos that were removed on the server. Use at login / app start.
     * Each chunk is committed on its own. If a call fails, the cache is left as it was and the unchecked rows
     * are simply retried next time (offline never makes photos look un-uploaded).
     */
    override suspend fun checkWithServer(full: Boolean): Boolean {
        if (authStateManager.authState.value !is AuthState.Authenticated) return false
        return checkMutex.withLock {
            try {
                val hashes = if (full) dao.allLocalHashes() else dao.uncheckedHashes()
                for (chunk in hashes.chunked(CHECK_CHUNK)) {
                    val sent = chunk.toHashSet()
                    val existing = api.checkImages(CheckImagesRequest(chunk)).existing
                        .map { it.trim().lowercase() }
                        .filter { it in sent }
                    dao.applyCheck(chunk, existing)
                }
                if (full) dao.pruneServer()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Server check failed, will retry later: ${e.message}")
                false
            }
        }
    }

    /** Logout, session expiry or "delete my data": the cached server state is no longer true. */
    // Under the lock, so a server check that is still running can't write its old answer back afterwards
    override suspend fun clearServerHashes() = checkMutex.withLock { dao.clearServerState() }

    /** Local photos for server sha ids, in the order given. Photos with identical bytes all match. */
    override suspend fun mediaIdsFor(shaIds: List<String>): List<Long> = withContext(Dispatchers.IO) {
        val wanted = shaIds.map { it.trim().lowercase() }
        val rows = wanted.distinct().chunked(500).flatMap { dao.mediaIdsForHashes(it) }
        val byHash = rows.groupBy({ it.sha256 }, { it.mediaId })
        wanted.flatMap { byHash[it].orEmpty() }.distinct()
    }

    /**
     * The photo with this MediaStore id was edited in place (metadata removed, location added): store its new hash.
     * [onServer] = the server has (now) the photo under the new hash, so it keeps counting as synced.
     */
    override suspend fun replaceHash(mediaId: Long, sha256: String, fileSize: Long, dateModified: Long, onServer: Boolean) =
        withContext(Dispatchers.IO) {
            dao.replaceHash(PhotoHashEntity(mediaId, sha256, fileSize, dateModified, checked = onServer), onServer)
        }

    /** SHA-256 of local photos by MediaStore id. Photos that are not hashed yet are missing from the result. */
    override suspend fun hashesForMediaIds(ids: Collection<Long>): Map<Long, String> = withContext(Dispatchers.IO) {
        ids.distinct().chunked(500).flatMap { dao.hashesForMediaIds(it) }.associate { it.mediaId to it.sha256 }
    }

    /** Local photos by server sha id (photos with identical bytes all match). */
    override suspend fun mediaIdsBySha(shaIds: Collection<String>): Map<String, List<Long>> = withContext(Dispatchers.IO) {
        shaIds.map { it.trim().lowercase() }.distinct().chunked(500)
            .flatMap { dao.mediaIdsForHashes(it) }
            .groupBy({ it.sha256 }, { it.mediaId })
    }

    private companion object {
        const val TAG = "PhotoHashRepository"
        /** Photos hashed at the same time. 4 is a good fit for phones; more only heats the device. */
        val HASH_PARALLELISM = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        /** Photos per Room write / progress update. */
        const val WINDOW = 24
        /** The server rejects more than 1,000 hashes per POST /images/check (422), so never send more. ~70 KB per request. */
        const val CHECK_CHUNK = 1_000
    }
}