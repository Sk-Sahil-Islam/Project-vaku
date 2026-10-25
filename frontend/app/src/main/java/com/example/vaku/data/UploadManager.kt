package com.example.vaku.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.example.vaku.common.Resource
import com.example.vaku.data.remote.dto.image.ImageResult
import com.example.vaku.di.AuthState
import com.example.vaku.di.AuthStateManager
import com.example.vaku.domain.repository.PhotoRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import java.io.IOException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

enum class JobStatus { Queued, Running, Paused }

/** One tap on "Upload" (a selection, an album, "upload pending"). */
@Immutable
data class UploadJob(
    val id: Long,
    /** "Screenshots", "5 photos", ... The UI adds the photo count. */
    val title: String,
    /** Photos in this job. Shrinks if photos are hidden / deleted before they are sent. */
    val total: Int,
    /** Photos that are on the server now (uploaded, or already there). */
    val done: Int = 0,
    /** Photos the server (or the phone) could not process. They still advance the progress bar. */
    val failed: Int = 0,
    val status: JobStatus = JobStatus.Queued,
) {
    val fraction: Float get() = if (total == 0) 0f else ((done + failed) / total.toFloat()).coerceIn(0f, 1f)
}

@Immutable
data class UploadState(
    /** Queue order. The first job is the active one. */
    val jobs: List<UploadJob> = emptyList(),
    /** MediaStore ids that are queued or being uploaded right now (in any job). */
    val inFlightIds: Set<Long> = emptySet(),
) {
    val running: Boolean get() = jobs.isNotEmpty()
    val active: UploadJob? get() = jobs.firstOrNull()

    /** Totals over ALL jobs. */
    val done: Int get() = jobs.sumOf { it.done }
    val failed: Int get() = jobs.sumOf { it.failed }
    val total: Int get() = jobs.sumOf { it.total }
    val fraction: Float get() = if (total == 0) 0f else ((done + failed) / total.toFloat()).coerceIn(0f, 1f)
}

private data class Failure(val name: String, val reason: String)

private data class JobData(
    val job: UploadJob,
    /** Photos not resolved yet. Includes the batch that is being sent right now. */
    val pending: List<MediaImage>,
    /** Photos of ALL batches on the wire right now. These can't be removed any more. */
    val batchIds: Set<Long> = emptySet(),
)

/** Result of sending ONE multipart request, after retries. */
private sealed interface SendOutcome {
    data class Ok(val results: List<ImageResult>) : SendOutcome
    data class Failed(val message: String) : SendOutcome
}

/**
 * Upload queue. Every call to [enqueue] creates a job. Jobs run one after another, each in batches of 8 files.
 * Every file is sent together with its SHA-256 (files=<bytes> x N, then hashes=<hex> x N, same order).
 *
 *  - [state].inFlightIds is the single source of truth for "queued or uploading". [enqueue] filters against it
 *    atomically, so a photo can never be in two jobs.
 *  - Pause: the current batch finishes, then the job waits. A paused job blocks the queue behind it.
 *  - Cancel: the job is removed at once and its request is aborted. Photos already uploaded stay uploaded,
 *    the rest are uploadable again immediately. (If the aborted request was stored by the server anyway, the
 *    next upload answers "already_existed" and the next server check marks it synced.)
 *  - Network / server hiccups (timeouts, 5xx, 429, "server busy") are retried with exponential backoff.
 *    This is safe because the server is idempotent (same user + same hash = same point).
 *  - Only [CONCURRENCY] requests are on the wire at once: the server encodes images one batch at a time,
 *    so more parallel requests only add queueing and timeouts.
 *  - A foreground service keeps the process alive while the queue is not empty (uploads continue in background).
 *
 * Callers must only pass photos that are allowed to leave the phone (not hidden, album included, not synced).
 */
@Singleton
class UploadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val photoRepository: PhotoRepository,
    private val hashes: PhotoHashRepository,
    private val authStateManager: AuthStateManager,
    private val indexer: PhotoHashIndexer,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private val nextId = AtomicLong(0)

    // All of these are guarded by `lock`
    private var queue: List<JobData> = emptyList()
    private var worker: Job? = null
    private var currentJobId: Long = -1
    private var currentCoroutine: Job? = null

    private val _state = MutableStateFlow(UploadState())
    val state: StateFlow<UploadState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    /** True while photos are being hashed / checked with the server. Uploading is not allowed then. */
    val isLocked: Boolean get() = indexer.progress.value.running

    init {
        scope.launch {
            authStateManager.authState.collect { auth ->
                if (auth is AuthState.Unauthenticated) clearAll(null)
            }
        }
    }

    fun announce(message: String) { _events.tryEmit(message) }

    // ───────────── public API ─────────────

    /** Adds one job. Photos that are already queued / uploading are skipped. */
    fun enqueue(label: String, images: List<MediaImage>) {
        if (images.isEmpty()) { announce("Nothing to upload"); return }
        if (authStateManager.authState.value !is AuthState.Authenticated) {
            announce("Log in to upload your photos"); return
        }
        val distinct = images.distinctBy { it.id }
        var queued = 0
        locked {
            val inFlight = HashSet<Long>()
            queue.forEach { d -> d.pending.forEach { inFlight += it.id } }
            val fresh = distinct.filter { it.id !in inFlight }
            queued = fresh.size
            if (fresh.isNotEmpty()) {
                queue = queue + JobData(UploadJob(nextId.incrementAndGet(), label, fresh.size), fresh)
                publish()
            }
        }
        val skipped = distinct.size - queued
        if (skipped > 0) announce("Skipped $skipped already uploading")
        if (queued > 0) {
            startService()
            ensureWorker()
        }
    }

    fun pause(jobId: Long) = setStatus(jobId, JobStatus.Running, JobStatus.Paused)

    fun resume(jobId: Long) = setStatus(jobId, JobStatus.Paused, JobStatus.Running)

    fun cancel(jobId: Long) {
        val removed = locked {
            val d = queue.firstOrNull { it.job.id == jobId } ?: return@locked null
            queue = queue.filterNot { it.job.id == jobId }
            publish()
            if (currentJobId == jobId) currentCoroutine?.cancel()
            d
        } ?: return
        announce("Upload cancelled · ${count(removed.job.done)} uploaded")
    }

    fun cancelAll() = clearAll("Uploads cancelled")

    /**
     * The user hid or deleted these photos: they must not be uploaded any more.
     * Photos inside the batch that is already being sent can't be stopped and finish normally.
     */
    fun dropFromQueue(ids: Set<Long>) {
        if (ids.isEmpty()) return
        locked {
            var changed = false
            queue = queue.mapNotNull { d ->
                val removable = d.pending.count { it.id in ids && it.id !in d.batchIds }
                if (removable == 0) return@mapNotNull d
                changed = true
                val rest = d.pending.filterNot { it.id in ids && it.id !in d.batchIds }
                when {
                    // Nothing was sent yet and nothing is left: the job disappears
                    rest.isEmpty() && d.batchIds.isEmpty() && d.job.done + d.job.failed == 0 -> null
                    else -> d.copy(job = d.job.copy(total = d.job.total - removable), pending = rest)
                }
            }
            if (changed) publish()
        }
    }

    // ───────────── internals ─────────────

    private inline fun <T> locked(block: () -> T): T = synchronized(lock, block)

    /** Call with `lock` held. */
    private fun publish() {
        val ids = HashSet<Long>()
        queue.forEach { d -> d.pending.forEach { ids += it.id } }
        _state.value = UploadState(jobs = queue.map { it.job }, inFlightIds = ids)
    }

    private fun updateJob(jobId: Long, change: (JobData) -> JobData) {
        locked {
            val i = queue.indexOfFirst { it.job.id == jobId }
            if (i >= 0) {
                queue = queue.toMutableList().also { it[i] = change(it[i]) }
                publish()
            }
        }
    }

    private fun setStatus(jobId: Long, from: JobStatus, to: JobStatus) {
        updateJob(jobId) { d -> if (d.job.status == from) d.copy(job = d.job.copy(status = to)) else d }
    }

    private fun find(jobId: Long): JobData? = locked { queue.firstOrNull { it.job.id == jobId } }

    private fun clearAll(message: String?) {
        val had = locked {
            val h = queue.isNotEmpty()
            queue = emptyList()
            publish()
            currentCoroutine?.cancel()
            h
        }
        if (had && message != null) announce(message)
    }

    /**
     * Takes the next batch of photos that are not on the wire yet and marks them as "on the wire", atomically.
     * Null = the job is gone. Empty = everything left is already being sent by other batches.
     */
    private fun beginBatch(jobId: Long): List<MediaImage>? = locked {
        val i = queue.indexOfFirst { it.job.id == jobId }
        if (i < 0) return@locked null
        val d = queue[i]
        val batch = d.pending.asSequence().filter { it.id !in d.batchIds }.take(BATCH_SIZE).toList()
        if (batch.isNotEmpty()) {
            queue = queue.toMutableList().also {
                it[i] = d.copy(batchIds = d.batchIds + batch.map { img -> img.id })
            }
        }
        batch
    }

    private fun ensureWorker() {
        locked {
            if (worker != null) return
            worker = scope.launch {
                while (true) {
                    val next = locked {
                        val id = queue.firstOrNull()?.job?.id
                        if (id == null) worker = null
                        id
                    } ?: break
                    runJob(next)
                }
            }
        }
    }

    private suspend fun runJob(jobId: Long) {
        val child = scope.launch { processJob(jobId) }
        locked {
            currentJobId = jobId
            currentCoroutine = child
        }
        child.join()
        locked {
            if (currentCoroutine === child) {
                currentJobId = -1
                currentCoroutine = null
            }
        }
    }

    private suspend fun processJob(jobId: Long) {
        val errorRef = AtomicReference<String?>(null)
        val failures: MutableList<Failure> = Collections.synchronizedList(ArrayList())
        try {
            updateJob(jobId) { d ->
                if (d.job.status == JobStatus.Queued) d.copy(job = d.job.copy(status = JobStatus.Running)) else d
            }

            // Resolve photos the server may already have, so we never upload a duplicate
            hashes.checkWithServer()
            val known: MutableSet<String> = ConcurrentHashMap.newKeySet()
            known.addAll(hashes.serverHashes())

            // CONCURRENCY workers, each takes the next unclaimed batch until nothing is left.
            // If one worker fails, coroutineScope cancels the others.
            coroutineScope {
                repeat(CONCURRENCY) { launch { uploadLoop(jobId, known, failures, errorRef) } }
            }
        } catch (e: CancellationException) {
            throw e   // cancel() / clearAll() already removed the job and announced
        } catch (e: Exception) {
            errorRef.compareAndSet(null, e.message ?: "Upload failed")
        }

        val error = errorRef.get()
        val last = find(jobId) ?: return
        locked {
            queue = queue.filterNot { it.job.id == jobId }
            publish()
        }
        if (authStateManager.authState.value is AuthState.Unauthenticated) return

        val job = last.job
        announce(
            when {
                error != null -> "Uploaded ${job.done} of ${job.total} · $error"
                failures.isEmpty() -> "Uploaded ${count(job.done)}"
                else -> "Uploaded ${count(job.done)} · ${failures.size} failed"
            }
        )
        if (failures.isNotEmpty()) showFailureToast(failures.toList())
    }

    /** One of the parallel workers of a job. Sends batches until no unclaimed photo is left. */
    private suspend fun uploadLoop(
        jobId: Long,
        known: MutableSet<String>,
        failures: MutableList<Failure>,
        errorRef: AtomicReference<String?>,
    ) {
        while (true) {
            // Paused: wait here, between batches. Batches already on the wire finish.
            state.first { s -> s.jobs.firstOrNull { it.id == jobId }?.status != JobStatus.Paused }
            if (errorRef.get() != null) return   // another worker hit a request error

            val batch = beginBatch(jobId) ?: return   // cancelled / removed
            if (batch.isEmpty()) return
            val batchIds = batch.mapTo(HashSet()) { it.id }

            // 1. Hashes (normally already in Room, so this is instant)
            val hashed = ArrayList<Pair<MediaImage, String>>(batch.size)
            var failedNow = 0
            for (img in batch) {
                currentCoroutineContext().ensureActive()
                val hash = hashes.hashFor(img)
                if (hash != null) hashed += img to hash
                else {
                    failures += Failure(img.name, "Can't read the file")
                    failedNow++
                }
            }

            // 2. Skip what the server has, and duplicates inside this batch (same bytes under another name)
            val seen = HashSet<String>()
            val toSend = hashed.filter { (_, hash) -> hash !in known && seen.add(hash) }

            // 3. Upload
            if (toSend.isNotEmpty()) {
                // Downscaling is blocking CPU + disk work: keep it off the Default dispatcher.
                // The parts are built ONCE and reused if the request has to be retried.
                val parts = withContext(Dispatchers.IO) {
                    toSend.map { toFilePart(it.first) } + toSend.map { toHashPart(it.second) }
                }

                val outcome = sendWithRetry(parts)

                // The whole request was rejected (network down for good, 401, 4xx...): stop this job
                if (outcome is SendOutcome.Failed) {
                    errorRef.compareAndSet(null, outcome.message)
                    return
                }
                val results = (outcome as SendOutcome.Ok).results

                // Per-file answers, matched to our photos by hash
                val byHash = results.associateBy { it.sha256.trim().lowercase() }
                val accepted = HashSet<String>()
                for ((img, hash) in toSend) {
                    val r = byHash[hash]
                    when {
                        r != null && r.isSuccess -> accepted += hash
                        r == null -> failures += Failure(img.name, "No answer from the server")
                        else -> failures += Failure(img.name, r.message?.takeIf { it.isNotBlank() } ?: "Upload failed")
                    }
                }
                hashes.markUploaded(accepted)
                known.addAll(accepted)
            }

            // 4. Count the batch
            val sentIds = toSend.mapTo(HashSet()) { it.first.id }
            var doneNow = 0
            for ((img, hash) in hashed) {
                if (hash in known) doneNow++
                else {
                    failedNow++
                    if (img.id !in sentIds) failures += Failure(img.name, "Same file as one that failed")
                }
            }
            updateJob(jobId) { d ->
                d.copy(
                    job = d.job.copy(done = d.job.done + doneNow, failed = d.job.failed + failedNow),
                    pending = d.pending.filterNot { it.id in batchIds },
                    batchIds = d.batchIds - batchIds,
                )
            }
        }
    }

    /**
     * Sends one request. Transient failures (timeouts, dropped connections, 408/429/5xx, "server busy") are
     * retried up to [MAX_ATTEMPTS] times with exponential backoff + jitter. Permanent ones (400/401/403/413/422)
     * fail at once. Cancelling the job cancels the wait immediately.
     */
    private suspend fun sendWithRetry(parts: List<MultipartBody.Part>): SendOutcome {
        var attempt = 0
        while (true) {
            currentCoroutineContext().ensureActive()

            var results: List<ImageResult>? = null
            var errorMessage: String? = null
            var gotError = false

            photoRepository.uploadImage(parts).collect { result ->
                when (result) {
                    is Resource.Success -> results = result.data?.results.orEmpty()
                    is Resource.Error -> {
                        gotError = true
                        errorMessage = result.message
                    }
                    else -> Unit
                }
            }

            if (!gotError) return SendOutcome.Ok(results.orEmpty())

            attempt++
            val message = errorMessage ?: "Upload failed"
            if (!isRetryable(message) || attempt >= MAX_ATTEMPTS) return SendOutcome.Failed(message)

            val backoff = minOf(MAX_BACKOFF_MS, BASE_BACKOFF_MS shl (attempt - 1))
            Log.w(TAG, "Upload request failed ($message), retry $attempt/${MAX_ATTEMPTS - 1} in ~${backoff}ms")
            delay(backoff + Random.nextLong(0, JITTER_MS))
        }
    }

    /**
     * TODO(recommended): replace this message check with the real HTTP status. Add `httpCode: Int?` to
     * Resource.Error (null = IOException / timeout) and use:
     *     code == null || code in setOf(408, 429, 500, 502, 503, 504)
     * until then, anything that does not look like a permanent client error is retried.
     */
    private fun isRetryable(message: String): Boolean {
        val m = message.lowercase()
        return PERMANENT_MARKERS.none { it in m }
    }

    private fun startService() {
        try {
            ContextCompat.startForegroundService(context, Intent(context, UploadService::class.java))
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't start the upload service: ${e.message}")
        }
    }

    private fun count(n: Int) = "$n photo${if (n == 1) "" else "s"}"

    /** Toast (not the snackbar) so it is visible on whichever screen the user is on. Lists at most 5 photos. */
    private fun showFailureToast(failures: List<Failure>) {
        val lines = failures.take(MAX_TOAST_LINES).joinToString("\n") { "• ${it.name}: ${it.reason}" }
        val more = if (failures.size > MAX_TOAST_LINES) "\n…and ${failures.size - MAX_TOAST_LINES} more" else ""
        val text = "Couldn't upload ${count(failures.size)}:\n$lines$more"
        Handler(Looper.getMainLooper()).post { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
    }

    /** Uploads a small JPEG copy. The hash sent with it is still the ORIGINAL file's hash. */
    private fun toFilePart(image: MediaImage): MultipartBody.Part {
        val resolver = context.contentResolver
        val small = ImageDownscaler.toJpeg(resolver, image.uri)

        val body: RequestBody = if (small != null) {
            small.toRequestBody("image/jpeg".toMediaType())
        } else {
            // Couldn't decode on the phone: fall back to the original bytes
            UriRequestBody(resolver, image.uri, resolver.getType(image.uri) ?: "image/jpeg")
        }

        // The server only accepts jpg/jpeg/png/webp/bmp names, so a downscaled HEIC
        // (for example) must be renamed. The "<id>_" prefix is kept.
        val extension = image.name.substringAfterLast('.', "").lowercase()
        val name = if (small != null && extension !in SERVER_EXTENSIONS) {
            "${image.name.substringBeforeLast('.')}.jpg"
        } else {
            image.name
        }

        return MultipartBody.Part.createFormData(FILE_FIELD, "${image.id}_$name", body)
    }

    private fun toHashPart(sha256: String): MultipartBody.Part =
        MultipartBody.Part.createFormData(HASH_FIELD, sha256)

    companion object {
        const val LOCKED_MESSAGE = "Still checking your photos. Try again in a moment."

        private const val TAG = "UploadManager"

        /** Must stay <= the server's MAX_FILES_PER_REQUEST (16). */
        private const val BATCH_SIZE = 8

        /**
         * Requests on the wire at once, per device. The server encodes with CLIP one batch at a time, so 2 is
         * enough to overlap network transfer with encoding; more only makes requests wait in line and time out.
         */
        private const val CONCURRENCY = 2

        /** First try + 3 retries. */
        private const val MAX_ATTEMPTS = 4
        private const val BASE_BACKOFF_MS = 1_000L
        private const val MAX_BACKOFF_MS = 30_000L
        private const val JITTER_MS = 500L

        private const val MAX_TOAST_LINES = 5
        private const val FILE_FIELD = "files"

        /** Repeated once per file, in the same order as the files. Must match what your backend reads. */
        private const val HASH_FIELD = "hashes"
        private val SERVER_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp")

        /** Substrings of error messages that mean "retrying will not help". */
        private val PERMANENT_MARKERS = listOf(
            "400", "401", "403", "404", "413", "422",
            "unauthorized", "forbidden", "too large", "unsupported",
        )
    }
}

private class UriRequestBody(
    private val resolver: ContentResolver,
    private val uri: Uri,
    private val mime: String,
) : RequestBody() {
    override fun contentType() = mime.toMediaTypeOrNull()

    private val size: Long = runCatching {
        resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
    }.getOrNull()?.takeIf { it >= 0 } ?: -1L

    override fun contentLength() = size

    override fun writeTo(sink: BufferedSink) {
        val input = resolver.openInputStream(uri) ?: throw IOException("Can't open $uri")
        input.use { sink.writeAll(it.source()) }
    }
}