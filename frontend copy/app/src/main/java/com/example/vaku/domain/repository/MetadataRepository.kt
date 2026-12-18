package com.example.vaku.domain.repository

import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.model.MetaEdit
import com.example.vaku.domain.model.MetaInfo
import com.example.vaku.domain.model.MetaReport
import com.example.vaku.domain.model.Recovery

/**
 * Edits photos IN PLACE: removes metadata, sets or removes the location, renames. The system permission to change the
 * files is asked by the UI before [apply] is called (MediaStore.createWriteRequest).
 *
 * Editing the file changes its bytes, so its SHA-256 changes (the hash is what ties a phone photo to its cloud copy).
 * That is why a photo that is already uploaded is handled like this, per photo:
 *
 *   1. copy the original into the app's files (this is the backup) and build the new version next to it
 *   2. write a JOURNAL (what is about to happen), then overwrite the photo and hash it the way the indexer does
 *   3. tell the server (POST /images/rehash): old hash -> new hash. If that fails, the backup is put back (and the
 *      server is asked to move back, in case it did move and only the answer was lost)
 *   4. store the new hash locally, so the photo stays "uploaded" and is not uploaded again
 *   5. delete the journal and the backup
 *
 * If the app is killed or the phone dies between 2 and 5, the journal is still there at the next start:
 * [checkRecovery] finishes the job (new file fully written) or offers to put the original back (file cut in half).
 */
interface MetadataRepository {
    /** Current position (needs the ACCESS_MEDIA_LOCATION permission, otherwise Android hides it) and name parts. */
    suspend fun info(image: MediaImage): MetaInfo

    suspend fun apply(images: List<MediaImage>, edit: MetaEdit, onProgress: (done: Int) -> Unit = {}): MetaReport

    /**
     * Call when the app starts. If an edit was cut short:
     *  - the photo is still the original -> nothing to do
     *  - the new version was fully written -> finish the server and local steps now
     *  - anything else (cut in half) -> [Recovery.NeedsRestore]: the UI asks for the permission to put the original back
     */
    suspend fun checkRecovery(): Recovery

    /** The person agreed: put the original back. Needs the write permission, asked by the UI before this. */
    suspend fun restore(): Boolean
}
