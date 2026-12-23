package com.example.vaku.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.example.vaku.core.util.ImageDownscaler
import com.example.vaku.data.work.PhotoLabelWorker
import com.example.vaku.data.local.LABEL_SEPARATOR
import com.example.vaku.data.local.PhotoLabelDao
import com.example.vaku.data.local.PhotoLabelEditEntity
import com.example.vaku.data.local.PhotoLabelEntity
import com.example.vaku.domain.model.LabelProgress
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.repository.PhotoLabelRepository
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeler
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Labels every photo once with ML Kit's on-device image labeling (bundled model, works offline) and keeps the
 * result in labels.db, so search can find "beach", "dog" or "food" without anybody typing a tag.
 *
 *  1. photos that are new or changed ([MediaImage.dateModified]) are labelled, newest first, a few at a time;
 *  2. each finished batch is saved at once, so an interrupted pass (app closed, phone restarted) carries on where it
 *     stopped, and the labels show up in search while the pass is still running;
 *  3. photos that left the gallery (deleted, or hidden in Vaku) lose their labels.
 *
 * The photo is shrunk first (the same small upright copy the upload makes), so a 12 MP photo is never decoded in
 * full. Nothing leaves the phone.
 */
@Singleton
class PhotoLabelRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: PhotoLabelDao,
) : PhotoLabelRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false

    private val _progress = MutableStateFlow(LabelProgress())
    override val progress: StateFlow<LabelProgress> = _progress.asStateFlow()

    override val labels: Flow<Map<Long, List<String>>> = kotlinx.coroutines.flow.combine(
        dao.observeLabels(),
        dao.observeEdits(),
    ) { rows, edits ->
        val result = HashMap<Long, List<String>>(rows.size + edits.size)
        rows.forEach { result[it.mediaId] = it.labels.split(LABEL_SEPARATOR) }
        // The user's changes on top: what the model got wrong is left out, what the user added comes last
        edits.forEach { e ->
            val removed = e.removed.splitLabels().toSet()
            val merged = (result[e.mediaId].orEmpty().filter { it !in removed } + e.added.splitLabels()).distinct()
            if (merged.isEmpty()) result.remove(e.mediaId) else result[e.mediaId] = merged
        }
        result as Map<Long, List<String>>
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()

    override val corrected: Flow<Set<Long>> = dao.observeEdits()
        .map { edits -> edits.mapTo(HashSet()) { it.mediaId } as Set<Long> }
        .distinctUntilChanged()

    override suspend fun setLabels(mediaId: Long, labels: List<String>) {
        val wanted = labels
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() && LABEL_SEPARATOR !in it }
            .distinct()
            .take(MAX_USER_LABELS)
        val model = dao.mlLabels(mediaId).orEmpty().splitLabels()
        val removed = model.filter { it !in wanted }
        val added = wanted.filter { it !in model }
        if (removed.isEmpty() && added.isEmpty()) {
            dao.deleteEdit(mediaId) // same as the model's: nothing to remember
        } else {
            dao.upsertEdit(
                PhotoLabelEditEntity(mediaId, removed.joinToString(LABEL_SEPARATOR), added.joinToString(LABEL_SEPARATOR)),
            )
        }
    }

    override suspend fun resetLabels(mediaId: Long) = dao.deleteEdit(mediaId)

    private fun String.splitLabels(): List<String> = if (isEmpty()) emptyList() else split(LABEL_SEPARATOR)

    /** Created the first time a photo is labelled, so the model is not loaded for people who never get that far. */
    private val labeler: ImageLabeler by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder().setConfidenceThreshold(MIN_CONFIDENCE).build(),
        )
    }

    @Volatile
    private var source: Flow<List<MediaImage>>? = null
    private val passLock = Mutex()

    @Synchronized
    override fun start(images: Flow<List<MediaImage>>) {
        if (started) return
        started = true
        source = images
        scope.launch {
            // The splash screen, hashing and the first thumbnails go first
            delay(START_DELAY_MS)
            images
                // The same gallery again (some other part of the app updated it) is no reason to look again
                .map { list -> list.map { it.id to it.dateModified } }
                .distinctUntilChanged()
                .collect { keys ->
                    // Empty usually means "no permission yet" or a failed query: never wipe the labels for that
                    if (keys.isEmpty()) return@collect
                    schedulePass()
                }
        }
    }

    /**
     * The scan runs in WorkManager ([PhotoLabelWorker]): it is a foreground service, so it keeps going when the
     * screen is switched off or the app is in the background. If WorkManager is not available for some reason, the
     * scan runs here instead (it then stops with the app).
     */
    private suspend fun schedulePass() {
        try {
            val request = OneTimeWorkRequestBuilder<PhotoLabelWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "WorkManager not available, labeling in-process", e)
            labelPending()
        }
    }

    override suspend fun labelPending() {
        passLock.withLock {
            val flow = source ?: return
            try {
                // A pass that found work is followed by another one, in case the gallery changed in the meantime
                var rounds = 0
                while (rounds++ < MAX_ROUNDS) {
                    val list = withTimeoutOrNull(SOURCE_TIMEOUT_MS) { flow.first { it.isNotEmpty() } } ?: return
                    if (!reconcile(list)) return
                }
            } catch (e: CancellationException) {
                throw e // stopped (or a newer pass): finished batches are kept
            } catch (e: Exception) {
                Log.w(TAG, "Labeling pass failed", e)
            }
        }
    }

    /** @return true if at least one batch was labelled (so another look for new photos is worth it) */
    private suspend fun reconcile(images: List<MediaImage>): Boolean {
        val known = dao.allMeta().associate { it.mediaId to it.dateModified }
        val live = images.mapTo(HashSet()) { it.id }
        known.keys.filter { it !in live }.chunked(500).forEach { dao.delete(it) }
        // The user's changes of photos that are gone go too, or they would count in the label lists
        dao.editIds().filter { it !in live }.chunked(500).forEach { dao.deleteEdits(it) }

        // `images` is newest first, so the photos people look at most become searchable first
        val todo = images.filter { known[it.id] != it.dateModified }
        val total = images.size
        val done = total - todo.size
        if (todo.isEmpty()) {
            _progress.value = LabelProgress(done = total, total = total, running = false)
            return false
        }
        _progress.value = LabelProgress(done, total, running = true)

        var failedBatches = 0
        var labelledAny = false
        try {
            for (batch in todo.chunked(BATCH)) {
                currentCoroutineContext().ensureActive()
                val rows = labelBatch(batch)
                if (rows.isNotEmpty()) {
                    dao.upsert(rows)
                    failedBatches = 0
                    labelledAny = true
                } else if (++failedBatches >= MAX_FAILED_BATCHES) {
                    return false // the model is not working right now: do not hammer it, try again on the next change
                }
            }
        } finally {
            _progress.update { it.copy(running = false) }
        }
        return labelledAny
    }

    private suspend fun labelBatch(batch: List<MediaImage>): List<PhotoLabelEntity> = coroutineScope {
        // A few at a time: some photos are decoded while others are analysed
        val gate = Semaphore(CONCURRENCY)
        // Progress moves photo by photo (not once per saved batch), so the time estimate can start within seconds
        batch.map { img ->
            async {
                gate.withPermit {
                    labelOne(img)?.also { _progress.update { p -> p.copy(done = p.done + 1) } }
                }
            }
        }.awaitAll().filterNotNull()
    }

    /**
     * The row to save for this photo. null = the model failed, so nothing is saved and the photo is tried again
     * later. A photo that cannot be read gets an empty row instead, so a broken file is not tried over and over.
     */
    private suspend fun labelOne(img: MediaImage): PhotoLabelEntity? {
        val bitmap = withContext(Dispatchers.IO) { loadBitmap(img) }
            ?: return PhotoLabelEntity(img.id, img.dateModified, "")
        return try {
            val found = labeler.process(InputImage.fromBitmap(bitmap, 0)).await()
            val names = found
                .sortedByDescending { it.confidence }
                .map { it.text.trim().lowercase(Locale.ROOT) }
                .filter { it.isNotEmpty() && LABEL_SEPARATOR !in it }
                .distinct()
                .take(MAX_LABELS)
            PhotoLabelEntity(img.id, img.dateModified, names.joinToString(LABEL_SEPARATOR))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "ML Kit failed for photo ${img.id}", e)
            null
        }
        // The bitmap is not recycled by hand: a cancelled analysis may still be reading it. The GC takes care of it.
    }

    /**
     * Small, upright copy of the photo (EXIF rotation applied, HEIC and transparency handled), straight from the
     * decoder: no JPEG encode and decode in between.
     */
    private fun loadBitmap(img: MediaImage): Bitmap? =
        ImageDownscaler.toBitmap(context.contentResolver, img.uri)

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }

    private companion object {
        const val TAG = "PhotoLabel"

        /** Wait this long after app start before the first photo is analysed. */
        const val START_DELAY_MS = 1_000L

        /** Photos per saved batch. */
        const val BATCH = 300
        const val CONCURRENCY = 4

        /** Labels kept per photo. */
        const val MAX_LABELS = 8

        /** Labels one photo can have once the user added their own. */
        const val MAX_USER_LABELS = 20

        /**
         * ML Kit's default is 0.5 (according to testing 0.9 is the best). A little higher keeps the vague guesses out of search; lower it to find more
         * (and wronger) photos. Changing it does not relabel photos that are already done.
         */
        const val MIN_CONFIDENCE = 0.9f

        const val MAX_FAILED_BATCHES = 3
        const val MAX_ROUNDS = 20
        const val SOURCE_TIMEOUT_MS = 10_000L
        const val UNIQUE_WORK = "vaku_photo_labels"
    }
}