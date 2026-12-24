package com.example.vaku.domain.repository

import com.example.vaku.domain.model.MediaImage
import kotlinx.coroutines.flow.Flow

/**
 * Single source of truth for "which local photo has which SHA-256" and "which of those the server has".
 * A photo counts as synced when its hash is in server_hash. That survives clearing app data
 * (re-hash the gallery, then POST /images/check) and renaming (the bytes don't change).
 */
interface PhotoHashRepository {
    /**
     * MediaStore ids of local photos that exist on the server. Replaces PrivacyRepository.syncedPhotoIds.
     *
     * ONE query is shared by every collector (Home, Collections, UploadManager) and the latest set is replayed
     * to new collectors. Before, each collector ran its own Room query, so after an upload batch they learned
     * "these photos are synced" at slightly different moments, and the UI flickered in between.
     */
    val syncedMediaIds: Flow<Set<Long>>

    /** Hash of one photo: from Room if the file is unchanged, otherwise computed now and stored. */
    suspend fun hashFor(image: MediaImage): String?

    /**
     * Brings Room in line with MediaStore:
     *  - photo no longer on the phone  -> its row is deleted
     *  - new or modified photo         -> hashed and saved (newest first, written in batches of 25)
     * [onProgress] is called after every photo; it may suspend (e.g. to run a server check).
     */
    suspend fun reconcile(
        images: List<MediaImage>,
        onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> },
    )

    suspend fun serverHashes(): Set<String>

    /** Call after the server accepted these hashes. */
    suspend fun markUploaded(hashes: Collection<String>)

    /**
     * Asks POST /images/check which of our hashes the server has.
     *  - full = false: only hashes never checked before (new photos). Cheap, safe to call often.
     *  - full = true : every local hash. Also notices photos that were removed on the server. Use at login / app start.
     * Each chunk is committed on its own. If a call fails, the cache is left as it was and the unchecked rows
     * are simply retried next time (offline never makes photos look un-uploaded).
     */
    suspend fun checkWithServer(full: Boolean = false): Boolean

    /** Logout, session expiry or "delete my data": forget which photos the server has. */
    suspend fun clearServerHashes()

    /** Local photos for server sha ids, in the order given. Photos with identical bytes all match. */
    suspend fun mediaIdsFor(shaIds: List<String>): List<Long>

    /**
     * The photo with this MediaStore id was edited in place (metadata removed, location added): store its new hash.
     * [onServer] = the server has (now) the photo under the new hash, so it keeps counting as synced.
     */
    suspend fun replaceHash(mediaId: Long, sha256: String, fileSize: Long, dateModified: Long, onServer: Boolean)

    /** SHA-256 of local photos by MediaStore id. Photos that are not hashed yet are missing from the result. */
    suspend fun hashesForMediaIds(ids: Collection<Long>): Map<Long, String>

    /** Local photos by server sha id (photos with identical bytes all match). */
    suspend fun mediaIdsBySha(shaIds: Collection<String>): Map<String, List<Long>>
}
