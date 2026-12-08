package com.example.vaku.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.example.vaku.data.remote.VakuApi
import com.example.vaku.data.remote.dto.image.RehashItemDto
import com.example.vaku.data.remote.dto.image.RehashRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.Properties
import javax.inject.Inject
import javax.inject.Singleton

// ───────────────────────────── What can be changed ─────────────────────────────

sealed interface LocationChange {
    data class Set(val latitude: Double, val longitude: Double) : LocationChange
    data object Clear : LocationChange
}

/** [keepDate]: keep the date taken, so the photo stays where it is in the gallery. */
data class StripOptions(val keepDate: Boolean = true)

/** One edit. Any part can be left null. The photo file is rewritten at most once. */
data class MetaEdit(
    /** New file name WITHOUT the extension (the extension stays). */
    val newBaseName: String? = null,
    val location: LocationChange? = null,
    val strip: StripOptions? = null,
    /** New date taken (epoch milliseconds). The gallery moves the photo; JPEG photos also get it written into the file. */
    val takenAt: Long? = null,
)

/** What the edit dialog needs to know about a photo. */
data class MetaInfo(
    val latitude: Double?,
    val longitude: Double?,
    /** Only JPEG photos can get or lose a position. */
    val canEditLocation: Boolean,
    val baseName: String,
    val extension: String,
)

data class MetaFailure(val name: String, val reason: String)

data class MetaReport(val changed: Int, val unchanged: Int, val failures: List<MetaFailure>)

/** An edit that was cut short (app killed, phone off) and needs the person's OK to put the original photo back. */
sealed interface Recovery {
    data object None : Recovery
    data class NeedsRestore(val name: String, val uri: Uri) : Recovery
}

private sealed interface Outcome {
    data object Changed : Outcome
    data object Unchanged : Outcome
    data class Failed(val reason: String) : Outcome
}

// ───────────────────────────── Repository ─────────────────────────────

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
@Singleton
class MetadataRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val hashes: PhotoHashRepository,
    private val api: VakuApi,
) {
    private val resolver: ContentResolver get() = context.contentResolver
    private val mutex = Mutex()   // one edit at a time

    /** Backups, the new versions and the journal live here (NOT in the cache: Android may empty that any time). */
    private val workDir: File get() = File(context.filesDir, "meta_edit").apply { mkdirs() }
    private val journalFile: File get() = File(workDir, "journal.properties")

    // ───────────────────────────── info ─────────────────────────────

    /** Current position (needs the ACCESS_MEDIA_LOCATION permission, otherwise Android hides it) and name parts. */
    suspend fun info(image: MediaImage): MetaInfo = withContext(Dispatchers.IO) {
        val dot = image.name.lastIndexOf('.')
        val base = if (dot > 0) image.name.substring(0, dot) else image.name
        val ext = if (dot > 0) image.name.substring(dot) else ""
        var latitude: Double? = null
        var longitude: Double? = null
        try {
            openOriginal(image.uri)?.stream?.use { stream ->
                ExifInterface(stream).latLong?.let { latitude = it[0]; longitude = it[1] }
            }
        } catch (_: Exception) {
            // no permission or not an image Exif can read: the field just starts empty
        }
        MetaInfo(latitude, longitude, ext.lowercase() in JPEG_EXTENSIONS, base, ext)
    }

    // ───────────────────────────── apply ─────────────────────────────

    suspend fun apply(images: List<MediaImage>, edit: MetaEdit, onProgress: (done: Int) -> Unit = {}): MetaReport =
        mutex.withLock {
            var changed = 0
            var unchanged = 0
            val failures = mutableListOf<MetaFailure>()
            images.forEachIndexed { index, image ->
                val outcome = try {
                    applyOne(image, edit)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Edit failed for ${image.name}", e)
                    Outcome.Failed(friendly(e))
                }
                when (outcome) {
                    Outcome.Changed -> changed++
                    Outcome.Unchanged -> unchanged++
                    is Outcome.Failed -> failures += MetaFailure(image.name, outcome.reason)
                }
                onProgress(index + 1)
            }
            MetaReport(changed, unchanged, failures)
        }

    private suspend fun applyOne(image: MediaImage, edit: MetaEdit): Outcome {
        var changed = false
        val newTaken = edit.takenAt?.let { it / 1000 * 1000 }   // EXIF keeps whole seconds; keep both in step
        val dateInFile = newTaken != null && image.name.substringAfterLast('.', "").lowercase().let { ".$it" in JPEG_EXTENSIONS }
        if (edit.location != null || edit.strip != null || dateInFile) {
            when (val result = editBytes(image, edit.copy(takenAt = newTaken))) {
                is Outcome.Failed -> return result
                Outcome.Changed -> changed = true
                Outcome.Unchanged -> Unit
            }
        }
        if (newTaken != null) {
            when (val result = setTakenAt(image, newTaken)) {
                is Outcome.Failed -> return result
                Outcome.Changed -> changed = true
                Outcome.Unchanged -> Unit
            }
        }
        edit.newBaseName?.let { name ->
            when (val result = rename(image, name)) {
                is Outcome.Failed -> return result
                Outcome.Changed -> changed = true
                Outcome.Unchanged -> Unit
            }
        }
        return if (changed) Outcome.Changed else Outcome.Unchanged
    }

    // ───────────────────────────── file contents ─────────────────────────────

    private suspend fun editBytes(image: MediaImage, edit: MetaEdit): Outcome = withContext(Dispatchers.IO) {
        // An earlier edit that was cut short must be settled first, its journal is the only record of the backup
        if (loadJournal() != null) {
            return@withContext Outcome.Failed(
                "An earlier photo edit is still being finished. Check your connection, reopen Vaku and try again.",
            )
        }
        val original = File(workDir, "orig_${image.id}")
        val work = File(workDir, "new_${image.id}")
        try {
            // 1. The original bytes, with their GPS (Android hides it unless the original is requested)
            val opened = openOriginal(image.uri) ?: return@withContext Outcome.Failed("Couldn't read the photo")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !opened.original) {
                opened.stream.close()
                // Without the real original, putting the photo back after a problem could lose its location
                return@withContext Outcome.Failed(
                    "Vaku needs access to the location info of photos to edit them safely. " +
                            "Allow it in Settings > Apps > Vaku > Permissions.",
                )
            }
            opened.stream.use { input -> FileOutputStream(original).use { input.copyTo(it) } }

            // 2. The new version
            val format = ImageMetadata.detectFormat(original)
            val strip = edit.strip
            val location = edit.location
            val newTaken = edit.takenAt
            when {
                strip != null -> when (format) {
                    ImageFormat.JPEG -> ImageMetadata.stripJpeg(original, work, strip.keepDate)
                    ImageFormat.PNG -> ImageMetadata.stripPng(original, work)
                    ImageFormat.OTHER -> return@withContext Outcome.Failed("Only JPEG and PNG photos can be cleaned")
                }
                location != null || newTaken != null -> {
                    if (format != ImageFormat.JPEG) {
                        // Only the date was asked for: the gallery date is changed separately, the file stays as it is
                        if (location == null) return@withContext Outcome.Unchanged
                        return@withContext Outcome.Failed("A location can only be added to JPEG photos")
                    }
                    original.copyTo(work, overwrite = true)
                    when (location) {
                        is LocationChange.Set -> ImageMetadata.setLocation(work, location.latitude, location.longitude)
                        LocationChange.Clear -> ImageMetadata.clearLocation(work)
                        null -> Unit
                    }
                    if (newTaken != null) ImageMetadata.setDateTaken(work, newTaken)
                }
                else -> return@withContext Outcome.Unchanged
            }

            // The new file must be a readable picture of the same size before it ever replaces the original
            if (!isSamePicture(original, work)) {
                return@withContext Outcome.Failed("The edited photo didn't pass the safety check, so nothing was changed")
            }

            // Nothing to remove / the same position again: leave the file alone
            val originalSha = sha256(original)
            val workSha = sha256(work)
            if (workSha == originalSha) return@withContext Outcome.Unchanged

            // 3-5. Write it, tell the server, store the new hash. Must not be cut in half.
            withContext(NonCancellable) {
                commit(
                    image, originalSha, workSha, original, work,
                    // The date the gallery should show once the file is written (0 = leave it to Android)
                    takenAtAfter = newTaken ?: if (strip?.keepDate == true) image.takenAt else 0L,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't edit ${image.name}", e)
            Outcome.Failed(friendly(e))
        } finally {
            // Keep the backup while the journal still points at it (the original could not be put back yet)
            if (loadJournal()?.mediaId != image.id) {
                original.delete()
                work.delete()
            }
        }
    }

    private suspend fun commit(
        image: MediaImage,
        originalSha: String,
        workSha: String,
        original: File,
        work: File,
        takenAtAfter: Long,
    ): Outcome {
        // The hash the indexer computed (and the server knows) is the one of the bytes as Android serves them
        val oldSha = FileHasher.sha256(resolver, image.uri)
        val onServer = oldSha != null && oldSha in hashes.serverHashes()

        val journal = Journal(
            mediaId = image.id,
            uri = image.uri.toString(),
            name = image.name,
            origRawSha = originalSha,
            newRawSha = workSha,
            oldViewSha = oldSha,
            onServer = onServer,
            takenAt = takenAtAfter,
        )
        saveJournal(journal)

        try {
            overwrite(image.uri, work)
        } catch (e: Exception) {
            return abort(journal, original, "Couldn't save the photo: ${friendly(e)}")
        }

        val newSha = FileHasher.sha256(resolver, image.uri)
            ?: return abort(journal, original, "Couldn't read the photo after saving.")

        var stillOnServer = onServer
        if (onServer && oldSha != null && newSha != oldSha) {
            when (rehash(oldSha, newSha, filename = null)) {
                RehashOutcome.Done -> Unit
                RehashOutcome.NotOnServer -> stillOnServer = false     // the server never had it: nothing to keep in step
                RehashOutcome.Failed -> {
                    // The server may have moved the photo and only the answer got lost: ask it to move back (harmless otherwise)
                    val outcome = abort(
                        journal, original,
                        "Couldn't update your cloud copy, so nothing was changed. Check your connection and try again.",
                    )
                    rehash(newSha, oldSha, filename = null)
                    return outcome
                }
            }
        }

        finishLocal(image.id, image.uri, newSha, stillOnServer, journal.takenAt)
        clearJournal(journal)
        return Outcome.Changed
    }

    /** The last local steps of an edit (also used when finishing an interrupted one). */
    private suspend fun finishLocal(mediaId: Long, uri: Uri, newSha: String, onServer: Boolean, keepTakenAt: Long) {
        if (keepTakenAt > 0) {
            runCatching {
                val values = ContentValues().apply { put(MediaStore.Images.Media.DATE_TAKEN, keepTakenAt) }
                resolver.update(uri, values, null, null)
            }
        }
        val (size, modified) = fileState(uri)
        hashes.replaceHash(mediaId, newSha, size, modified, onServer = onServer)
    }

    /** Puts the original back. If that worked the journal is done; if not it stays, so the next start can try again. */
    private fun abort(journal: Journal, original: File, reason: String): Outcome {
        val restored = restoreOriginal(Uri.parse(journal.uri), original, journal.origRawSha)
        if (restored) clearJournal(journal)
        return Outcome.Failed(
            if (restored) reason
            else "$reason The original couldn't be put back automatically. Vaku will offer to restore it the next time you open the app.",
        )
    }

    private fun restoreOriginal(uri: Uri, original: File, expectedRawSha: String): Boolean = try {
        overwrite(uri, original)
        rawSha(uri) == expectedRawSha
    } catch (e: Exception) {
        Log.w(TAG, "Couldn't restore the original", e)
        false
    }

    private fun overwrite(uri: Uri, source: File) {
        val out = resolver.openOutputStream(uri, "wt") ?: throw IOException("Couldn't open the photo for writing")
        out.use { stream -> source.inputStream().use { it.copyTo(stream) } }
    }

    /** True when [edited] is a readable image with the same width and height as [original]. */
    private fun isSamePicture(original: File, edited: File): Boolean {
        fun size(file: File): Pair<Int, Int>? {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, options)
            return if (options.outWidth > 0 && options.outHeight > 0) options.outWidth to options.outHeight else null
        }
        val a = size(original) ?: return false
        return a == size(edited)
    }

    // ───────────────────────────── recovery ─────────────────────────────

    /**
     * Call when the app starts. If an edit was cut short:
     *  - the photo is still the original -> nothing to do
     *  - the new version was fully written -> finish the server and local steps now
     *  - anything else (cut in half) -> [Recovery.NeedsRestore]: the UI asks for the permission to put the original back
     */
    suspend fun checkRecovery(): Recovery = mutex.withLock {
        withContext(Dispatchers.IO + NonCancellable) {
            val journal = loadJournal() ?: return@withContext Recovery.None
            val uri = Uri.parse(journal.uri)
            val backup = File(workDir, "orig_${journal.mediaId}")

            val current = rawSha(uri)
            when {
                current == null -> { clearJournal(journal); Recovery.None }                 // the photo is gone
                current == journal.origRawSha -> { clearJournal(journal); Recovery.None }   // never changed / already back
                current == journal.newRawSha -> {                                             // fully written: finish
                    if (finishInterrupted(journal, uri)) clearJournal(journal)
                    Recovery.None                                                              // no network: tried again next start
                }
                backup.exists() -> Recovery.NeedsRestore(journal.name, uri)
                else -> { clearJournal(journal); Recovery.None }                             // nothing to restore from
            }
        }
    }

    /** The person agreed: put the original back. Needs the write permission, asked by the UI before this. */
    suspend fun restore(): Boolean = mutex.withLock {
        withContext(Dispatchers.IO + NonCancellable) {
            val journal = loadJournal() ?: return@withContext true
            val backup = File(workDir, "orig_${journal.mediaId}")
            val restored = backup.exists() && restoreOriginal(Uri.parse(journal.uri), backup, journal.origRawSha)
            if (restored) clearJournal(journal)
            restored
        }
    }

    private suspend fun finishInterrupted(journal: Journal, uri: Uri): Boolean {
        val newSha = FileHasher.sha256(resolver, uri) ?: return false
        var onServer = journal.onServer
        val oldSha = journal.oldViewSha
        if (onServer && oldSha != null && newSha != oldSha) {
            when (rehash(oldSha, newSha, filename = null)) {
                RehashOutcome.Done -> Unit
                RehashOutcome.NotOnServer -> onServer = false
                RehashOutcome.Failed -> return false
            }
        }
        finishLocal(journal.mediaId, uri, newSha, onServer, journal.takenAt)
        return true
    }

    // ───────────────────────────── journal ─────────────────────────────

    private class Journal(
        val mediaId: Long,
        val uri: String,
        val name: String,
        val origRawSha: String,
        val newRawSha: String,
        val oldViewSha: String?,
        val onServer: Boolean,
        val takenAt: Long,
    )

    private fun saveJournal(j: Journal) {
        val p = Properties().apply {
            setProperty("mediaId", j.mediaId.toString())
            setProperty("uri", j.uri)
            setProperty("name", j.name)
            setProperty("origRawSha", j.origRawSha)
            setProperty("newRawSha", j.newRawSha)
            setProperty("oldViewSha", j.oldViewSha ?: "")
            setProperty("onServer", j.onServer.toString())
            setProperty("takenAt", j.takenAt.toString())
        }
        // Write to a temp file and rename, so a crash can't leave a half-written journal
        val tmp = File(workDir, "journal.tmp")
        FileOutputStream(tmp).use { out ->
            p.store(out, null)
            out.fd.sync()
        }
        if (!tmp.renameTo(journalFile)) throw IOException("Couldn't write the edit journal")
    }

    private fun loadJournal(): Journal? {
        val file = journalFile
        if (!file.exists()) return null
        return try {
            val p = Properties().apply { file.inputStream().use { load(it) } }
            Journal(
                mediaId = p.getProperty("mediaId").toLong(),
                uri = p.getProperty("uri"),
                name = p.getProperty("name") ?: "",
                origRawSha = p.getProperty("origRawSha"),
                newRawSha = p.getProperty("newRawSha"),
                oldViewSha = p.getProperty("oldViewSha")?.takeIf { it.isNotEmpty() },
                onServer = p.getProperty("onServer") == "true",
                takenAt = p.getProperty("takenAt")?.toLongOrNull() ?: 0L,
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unreadable edit journal, dropping it", e)
            file.delete()
            null
        }
    }

    private fun clearJournal(j: Journal) {
        journalFile.delete()
        File(workDir, "orig_${j.mediaId}").delete()
        File(workDir, "new_${j.mediaId}").delete()
    }

    // ───────────────────────────── date taken ─────────────────────────────

    /** The date the gallery sorts and groups by. Works for every photo type, the file itself is not touched here. */
    private suspend fun setTakenAt(image: MediaImage, takenAt: Long): Outcome = withContext(Dispatchers.IO) {
        val current = resolver.query(
            image.uri, arrayOf(MediaStore.Images.Media.DATE_TAKEN), null, null, null,
        )?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }
        if (current == takenAt) return@withContext Outcome.Unchanged
        val values = ContentValues().apply { put(MediaStore.Images.Media.DATE_TAKEN, takenAt) }
        val rows = resolver.update(image.uri, values, null, null)
        if (rows < 1) Outcome.Failed("Couldn't change the date of the photo") else Outcome.Changed
    }

    // ───────────────────────────── rename ─────────────────────────────

    private suspend fun rename(image: MediaImage, baseName: String): Outcome = withContext(Dispatchers.IO) {
        val clean = sanitizeName(baseName) ?: return@withContext Outcome.Failed("That name isn't valid")
        val dot = image.name.lastIndexOf('.')
        val extension = if (dot > 0) image.name.substring(dot) else ""
        val newName = clean + extension
        if (newName == image.name) return@withContext Outcome.Unchanged
        if (nameTaken(image, newName)) {
            return@withContext Outcome.Failed("A photo called \"$newName\" already exists in this folder")
        }

        val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, newName) }
        val rows = resolver.update(image.uri, values, null, null)
        if (rows < 1) return@withContext Outcome.Failed("Couldn't rename the photo")

        // The server keeps the file name too. Best effort: it is only informational there.
        val sha = hashes.hashesForMediaIds(listOf(image.id))[image.id]
        if (sha != null && sha in hashes.serverHashes()) rehash(sha, sha, newName)
        Outcome.Changed
    }

    /** Is there already another photo with this name in the same folder? (Android 10+, where folders are known.) */
    private fun nameTaken(image: MediaImage, newName: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val folder = resolver.query(
            image.uri, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH), null, null, null,
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: return false
        return resolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns._ID} != ?",
            arrayOf(newName, folder, image.id.toString()),
            null,
        )?.use { it.moveToFirst() } ?: false
    }

    private fun sanitizeName(name: String): String? =
        name.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "")
            .trim().trim('.').trim()
            .take(100)
            .ifEmpty { null }

    // ───────────────────────────── server ─────────────────────────────

    private enum class RehashOutcome { Done, NotOnServer, Failed }

    private suspend fun rehash(old: String, new: String, filename: String?): RehashOutcome = try {
        val response = api.rehash(RehashRequest(listOf(RehashItemDto(old, new, filename))))
        when (response.results.firstOrNull()?.status) {
            "rekeyed", "renamed", "already_done" -> RehashOutcome.Done
            "not_found" -> RehashOutcome.NotOnServer
            else -> RehashOutcome.Failed
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "rehash failed: ${e.message}")
        RehashOutcome.Failed
    }

    // ───────────────────────────── helpers ─────────────────────────────

    private class Opened(val stream: InputStream, val original: Boolean)

    /**
     * The file with its real EXIF (including GPS) when Android allows it ([Opened.original] = true). Android hides the
     * location unless the original is requested, and that needs the ACCESS_MEDIA_LOCATION permission.
     */
    private fun openOriginal(uri: Uri): Opened? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val stream = resolver.openInputStream(MediaStore.setRequireOriginal(uri))
                if (stream != null) return Opened(stream, original = true)
            } catch (_: Exception) {
                // ACCESS_MEDIA_LOCATION not granted
            }
        }
        return resolver.openInputStream(uri)?.let { Opened(it, original = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) }
    }

    /** SHA-256 of the photo's real bytes (not the redacted view). */
    private fun rawSha(uri: Uri): String? = try {
        openOriginal(uri)?.stream?.use { sha256(it) }
    } catch (_: Exception) {
        null
    }

    private fun fileState(uri: Uri): Pair<Long, Long> {
        resolver.query(
            uri, arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED), null, null, null,
        )?.use { c -> if (c.moveToFirst()) return c.getLong(0) to c.getLong(1) }
        return 0L to 0L
    }

    private fun sha256(file: File): String = file.inputStream().use { sha256(it) }

    private fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun friendly(e: Throwable): String = when (e) {
        is SecurityException -> "Android didn't allow changing this photo"
        is IOException -> e.message?.takeIf { it.isNotBlank() } ?: "The file couldn't be read or written"
        else -> e.message?.takeIf { it.isNotBlank() } ?: "Something went wrong"
    }

    private companion object {
        const val TAG = "MetadataRepository"
        val JPEG_EXTENSIONS = setOf(".jpg", ".jpeg")
    }
}