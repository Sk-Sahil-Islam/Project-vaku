package com.example.vaku.feature.upload

import android.content.ContentResolver
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.Immutable
import androidx.work.ExistingWorkPolicy
import com.example.vaku.core.common.Resource
import com.example.vaku.data.local.UploadJobEntity
import com.example.vaku.data.local.UploadQueueDao
import com.example.vaku.data.pref.VakuPref
import com.example.vaku.data.remote.dto.image.ImageEncodeResponse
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
import kotlinx.coroutines.channels.Channel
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random
import com.example.vaku.core.util.ImageDownscaler
import com.example.vaku.domain.repository.ActivityRepository
import com.example.vaku.domain.repository.MediaRepository
import com.example.vaku.domain.repository.PrivacyRepository
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.feature.hashing.PhotoHashIndexer
import com.example.vaku.domain.repository.PhotoHashRepository

enum class JobStatus {
    /** Behind another job, or about to start. */
    Queued,
    Running,
    Paused,

    /**
     * Has work to do but cannot run right now: no suitable network (or Wi-Fi only is on), low battery, or the
     * system stopped the worker. It continues by itself as soon as it can.
     */
    Waiting,
}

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
    /**
     * Photos that finished uploading in this session. They are added in the SAME state update that removes them
     * from [inFlightIds], so a screen that treats them as synced never sees a moment where a photo is neither
     * "uploading" nor "synced", however late its Room-derived synced set catches up. Dropped about
     * [UploadManager] UPLOADED_HOLD_MS after the queue is empty, when Room is long up to date.
     */
    val uploadedIds: Set<Long> = emptySet(),
) {
    val running: Boolean get() = jobs.isNotEmpty()
    val active: UploadJob? get() = jobs.firstOrNull()

    /** Totals over ALL jobs. */
    val done: Int get() = jobs.sumOf { it.done }
    val failed: Int get() = jobs.sumOf { it.failed }
    val total: Int get() = jobs.sumOf { it.total }
    val fraction: Float get() = if (total == 0) 0f else ((done + failed) / total.toFloat()).coerceIn(0f, 1f)
}

/** How one run of the queue ended. */
enum class RunOutcome {
    /** Nothing left to run now (finished, or the first job is paused). */
    Done,

    /** Network / server trouble: the job is kept, WorkManager runs the queue again later. */
    Waiting,
}

private enum class JobResult { Finished, Waiting, Paused }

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

    /** [retryable] = the failure looks temporary (network, 408/429/5xx) and our own retries ran out. */
    data class Failed(val message: String, val retryable: Boolean) : SendOutcome
}

/**
 * Upload queue. Every call to [enqueue] creates a job. Jobs run one after another, each in batches of 8 files.
 * Every file is sent together with its SHA-256 (files=<bytes> x N, then hashes=<hex> x N, same order).
 *
 * Durability: the work itself runs inside [UploadWorker] (WorkManager), not in this class.
 *  - The queue is saved in Room (upload_job / upload_item). After the app is killed or the phone restarts,
 *    [prepare] rebuilds it: saved photos minus the ones whose hash the server already has, minus photos that
 *    were hidden / deleted / trashed meanwhile.
 *  - WorkManager only runs the worker while there is a network (unmetered if "Wi-Fi only" is on) and the battery
 *    is not low, and stops it when that stops being true. A stopped job shows as [JobStatus.Waiting].
 *  - If the network (or the server) keeps failing after [MAX_ATTEMPTS] tries, the job is NOT failed: the worker
 *    asks WorkManager to run it again later ([RunOutcome.Waiting]).
 *
 * Unchanged behaviour:
 *  - [state].inFlightIds is the single source of truth for "queued or uploading". [enqueue] filters against it
 *    atomically, so a photo can never be in two jobs.
 *  - Pause: the current batches finish, then the job waits (and blocks the queue behind it).
 *  - Cancel: the job is removed at once and its request is aborted. Photos already uploaded stay uploaded.
 *  - Temporary failures are retried with backoff (safe: the server is idempotent). Only [CONCURRENCY] requests
 *    are on the wire at once.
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
    private val queueDao: UploadQueueDao,
    private val scheduler: UploadScheduler,
    private val media: MediaRepository,
    private val privacy: PrivacyRepository,
    private val activity: ActivityRepository,
    private val pref: VakuPref,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()

    // Time-based, so ids stay unique across app restarts without asking the database first
    private val nextId = AtomicLong(System.currentTimeMillis())

    // All of these are guarded by `lock`
    private var queue: List<JobData> = emptyList()

    /** True while [runQueue] is running (it re-checks the queue under `lock` before it leaves). */
    private var runnerActive = false
    private var currentJobId: Long = -1
    private var currentCoroutine: Job? = null
    private var uploadedIds: Set<Long> = emptySet()
    private var pruneJob: Job? = null

    @Volatile private var wifiOnly = false
    @Volatile private var restored = false
    @Volatile private var waitingAnnounced = false
    private val restoreMutex = Mutex()

    /** Database writes, strictly in the order they were requested (an insert must come before its deletes). */
    private val dbOps = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    private val _state = MutableStateFlow(UploadState())
    val state: StateFlow<UploadState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    /** True while photos are being hashed / checked with the server. Uploading is not allowed then. */
    val isLocked: Boolean get() = indexer.progress.value.running

    init {
        scope.launch {
            for (op in dbOps) {
                try {
                    op()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Saving the upload queue failed: ${e.message}")
                }
            }
        }

        // Clear the queue when the user LOGS OUT or the session ends. The very first value is "Unauthenticated"
        // (before the saved tokens were checked), and that must not wipe the saved queue at every app start.
        scope.launch {
            var wasAuthenticated = false
            authStateManager.authState.collect { auth ->
                when (auth) {
                    is AuthState.Authenticated -> wasAuthenticated = true
                    is AuthState.Unauthenticated -> if (wasAuthenticated) {
                        wasAuthenticated = false
                        clearAll(null)
                    }
                }
            }
        }

        // "Upload on Wi-Fi only" changed: WorkManager constraints are fixed per request, so schedule it again
        scope.launch {
            var first = true
            pref.observeWifiOnlyUploads().collect { value ->
                val changed = !first && value != wifiOnly
                first = false
                wifiOnly = value
                if (changed && locked { queue.isNotEmpty() }) scheduler.schedule(ExistingWorkPolicy.REPLACE)
            }
        }
    }

    fun announce(message: String) { _events.tryEmit(message) }

    // ───────────── public API (used by the screens) ─────────────

    /** Adds one job. Photos that are already queued / uploading are skipped. */
    fun enqueue(label: String, images: List<MediaImage>) {
        if (images.isEmpty()) { announce("Nothing to upload"); return }
        if (authStateManager.authState.value !is AuthState.Authenticated) {
            announce("Log in to upload your photos"); return
        }
        val distinct = images.distinctBy { it.id }
        val startsWaiting = !networkLooksOk()
        var created: JobData? = null
        locked {
            val inFlight = HashSet<Long>()
            queue.forEach { d -> d.pending.forEach { inFlight += it.id } }
            val fresh = distinct.filter { it.id !in inFlight }
            if (fresh.isNotEmpty()) {
                val status = if (queue.isEmpty() && startsWaiting) JobStatus.Waiting else JobStatus.Queued
                val data = JobData(
                    UploadJob(nextId.incrementAndGet(), label, fresh.size, status = status),
                    fresh,
                )
                queue = queue + data
                created = data
                publish()
            }
        }
        val data = created
        val skipped = distinct.size - (data?.pending?.size ?: 0)
        if (skipped > 0) announce("Skipped $skipped already uploading")
        if (data != null) {
            // Saved first, so a kill right after the tap still keeps the job
            persist {
                queueDao.insertJobWithItems(
                    UploadJobEntity(data.job.id, data.job.title, data.job.total, 0, 0, false),
                    data.pending.map { it.id },
                )
            }
            kick()
        }
    }

    fun pause(jobId: Long) {
        setStatus(jobId, setOf(JobStatus.Running, JobStatus.Queued, JobStatus.Waiting), JobStatus.Paused)
        persist { queueDao.setPaused(jobId, true) }
    }

    fun resume(jobId: Long) {
        val running = locked { runnerActive }
        setStatus(jobId, setOf(JobStatus.Paused), if (running) JobStatus.Running else restingStatus())
        persist { queueDao.setPaused(jobId, false) }
        kick()
    }

    fun cancel(jobId: Long) {
        val removed = locked {
            val d = queue.firstOrNull { it.job.id == jobId } ?: return@locked null
            queue = queue.filterNot { it.job.id == jobId }
            publish()
            if (currentJobId == jobId) currentCoroutine?.cancel()
            d
        } ?: return
        persist { queueDao.deleteJob(jobId) }
        schedulePrune()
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
                    rest.isEmpty() && d.batchIds.isEmpty() && d.job.done + d.job.failed == 0 -> {
                        persist { queueDao.deleteJob(d.job.id) }
                        null
                    }
                    else -> d.copy(job = d.job.copy(total = d.job.total - removable), pending = rest)
                }
            }
            if (changed) publish()
        }
        persist { ids.chunked(DB_CHUNK).forEach { queueDao.deleteItemsEverywhere(it) } }
    }

    /**
     * Call once the user is logged in (app start). Brings back a queue that was interrupted (app killed, phone
     * restarted) and makes sure a worker is scheduled for it. Does nothing if there is nothing saved.
     */
    fun resumeIfNeeded() {
        scope.launch {
            if (!prepareQuietly()) return@launch
            if (locked { !runnerActive }) scheduler.schedule(ExistingWorkPolicy.KEEP)
        }
    }

    // ───────────── used by UploadWorker ─────────────

    /**
     * Called at the start of every worker run: makes sure the login state is known (this process may have been
     * started by WorkManager alone) and rebuilds the queue from the database.
     * @return true if there is something to run now.
     */
    suspend fun prepare(): Boolean = prepareQuietly()

    private suspend fun prepareQuietly(): Boolean {
        if (authStateManager.authState.value !is AuthState.Authenticated) authStateManager.checkAuthStatus()
        if (authStateManager.authState.value !is AuthState.Authenticated) {
            clearAll(null)   // logged out: nothing may be uploaded
            return false
        }
        restoreFromDb()
        return hasRunnableWork()
    }

    fun hasRunnableWork(): Boolean = locked {
        val head = queue.firstOrNull()
        head != null && head.job.status != JobStatus.Paused
    }

    /**
     * Runs the queue until it is empty, the first job is paused, or the network / server keeps failing.
     * If the calling coroutine is cancelled (WorkManager stops the worker), the jobs stay saved and show as
     * Waiting; the next worker continues them.
     */
    suspend fun runQueue(): RunOutcome {
        val started = locked {
            if (runnerActive) false else { runnerActive = true; true }
        }
        if (!started) return RunOutcome.Done   // another run is already working on it

        var outcome = RunOutcome.Done
        try {
            while (true) {
                val next = locked {
                    val head = queue.firstOrNull()
                    if (head == null || head.job.status == JobStatus.Paused) {
                        // Decided under the same lock enqueue() uses to look at runnerActive: a job added a
                        // moment later sees "not running" and schedules a new worker, one added earlier is
                        // seen here.
                        runnerActive = false
                        null
                    } else head.job.id
                } ?: break

                if (runJob(next) == JobResult.Waiting) {
                    outcome = RunOutcome.Waiting
                    break
                }
            }
        } finally {
            locked { runnerActive = false }
            settleAfterRun()
        }
        return outcome
    }

    // ───────────── internals ─────────────

    private inline fun <T> locked(block: () -> T): T = synchronized(lock, block)

    private fun persist(op: suspend () -> Unit) { dbOps.trySend(op) }

    /** Call with `lock` held. */
    private fun publish() {
        val ids = HashSet<Long>()
        queue.forEach { d -> d.pending.forEach { ids += it.id } }
        _state.value = UploadState(jobs = queue.map { it.job }, inFlightIds = ids, uploadedIds = uploadedIds)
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

    private fun setStatus(jobId: Long, from: Set<JobStatus>, to: JobStatus) {
        updateJob(jobId) { d -> if (d.job.status in from) d.copy(job = d.job.copy(status = to)) else d }
    }

    private fun statusOf(jobId: Long): JobStatus? = locked { queue.firstOrNull { it.job.id == jobId }?.job?.status }

    private fun find(jobId: Long): JobData? = locked { queue.firstOrNull { it.job.id == jobId } }

    /** What a job that is not running right now should show. */
    private fun restingStatus() = if (networkLooksOk()) JobStatus.Queued else JobStatus.Waiting

    /** A quick look at the connection, only used to choose between "Queued" and "Waiting" on screen. */
    private fun networkLooksOk(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        return !wifiOnly || caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /** Makes sure a worker will run the queue. Does nothing while one is already running it. */
    private fun kick() {
        val needed = locked { !runnerActive && queue.isNotEmpty() }
        if (needed) scope.launch { scheduler.schedule(ExistingWorkPolicy.APPEND_OR_REPLACE) }
    }

    private fun clearAll(message: String?) {
        val had = locked {
            val h = queue.isNotEmpty()
            queue = emptyList()
            uploadedIds = emptySet()
            publish()
            currentCoroutine?.cancel()
            h
        }
        restored = false
        persist { queueDao.clearAll() }
        scheduler.cancel()
        if (had && message != null) announce(message)
    }

    /**
     * Rebuilds the jobs that were saved when the app was killed. Per job: the saved photos that the server does
     * not have yet, still on the phone, and still allowed to leave it (not hidden, album included, not trashed).
     * Photos that no longer qualify are removed from the saved queue.
     */
    suspend fun restoreFromDb() {
        if (restored) return
        restoreMutex.withLock {
            if (restored) return

            val saved = queueDao.jobs()
            if (saved.isEmpty()) { restored = true; return }

            media.isLoaded.first { it }
            val images = media.images.value
            // No access to the gallery right now (permission revoked?): keep the saved queue untouched
            if (images.isEmpty()) return

            val byId = images.associateBy { it.id }
            val hidden = privacy.hiddenPhotoIds.first()
            val excluded = privacy.excludedAlbumIds.first()
            val trashed = activity.trashed.first()
            val resting = restingStatus()

            val rebuilt = ArrayList<JobData>()
            for (job in saved) {
                val wanted = queueDao.pendingMediaIds(job.id)
                val live = wanted.mapNotNull { byId[it] }
                    .filter { it.id !in hidden && it.albumId !in excluded && it.id !in trashed }

                if (live.size < wanted.size) {
                    val liveIds = live.mapTo(HashSet()) { it.id }
                    val gone = wanted.filter { it !in liveIds }
                    persist { gone.chunked(DB_CHUNK).forEach { queueDao.deleteItems(job.id, it) } }
                }
                if (live.isEmpty()) {
                    persist { queueDao.deleteJob(job.id) }
                    continue
                }
                rebuilt += JobData(
                    UploadJob(
                        id = job.id,
                        title = job.label,
                        total = job.done + job.failed + live.size,
                        done = job.done,
                        failed = job.failed,
                        status = if (job.paused) JobStatus.Paused else resting,
                    ),
                    live,
                )
            }

            locked {
                // A job tapped before this finished is already in memory: keep it, add the older ones after it
                val known = queue.map { it.job.id }.toSet()
                val onTheWire = HashSet<Long>()
                queue.forEach { d -> d.pending.forEach { onTheWire += it.id } }
                val add = rebuilt
                    .filter { it.job.id !in known }
                    .map { d -> d.copy(pending = d.pending.filter { it.id !in onTheWire }) }
                    .filter { it.pending.isNotEmpty() }
                if (add.isNotEmpty()) {
                    queue = queue + add
                    publish()
                }
                restored = true
            }
        }
    }

    /**
     * One run is over (finished, waiting, or cancelled by WorkManager). Nothing is on the wire any more, so the
     * "on the wire" marks must go, or those photos would never be sent again. A job that was running is now
     * waiting for the next run.
     */
    private fun settleAfterRun() {
        locked {
            if (queue.isEmpty()) return@locked
            queue = queue.mapIndexed { i, d ->
                val status = if (i == 0 && d.job.status == JobStatus.Running) JobStatus.Waiting else d.job.status
                d.copy(job = d.job.copy(status = status), batchIds = emptySet())
            }
            publish()
        }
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

    private suspend fun runJob(jobId: Long): JobResult = coroutineScope {
        val result = AtomicReference(JobResult.Finished)
        val child = launch { result.set(processJob(jobId)) }
        locked {
            currentJobId = jobId
            currentCoroutine = child
        }
        try {
            child.join()
        } finally {
            locked {
                if (currentCoroutine === child) {
                    currentJobId = -1
                    currentCoroutine = null
                }
            }
        }
        result.get()
    }

    private suspend fun processJob(jobId: Long): JobResult {
        val errorRef = AtomicReference<String?>(null)
        val transientRef = AtomicBoolean(false)
        val failures: MutableList<Failure> = Collections.synchronizedList(ArrayList())
        try {
            updateJob(jobId) { d ->
                if (d.job.status == JobStatus.Queued || d.job.status == JobStatus.Waiting) {
                    d.copy(job = d.job.copy(status = JobStatus.Running))
                } else d
            }

            // Resolve photos the server may already have, so we never upload a duplicate
            hashes.checkWithServer()
            val known: MutableSet<String> = ConcurrentHashMap.newKeySet()
            known.addAll(hashes.serverHashes())

            // CONCURRENCY workers, each takes the next unclaimed batch until nothing is left.
            // If one worker fails, coroutineScope cancels the others.
            while (true) {
                coroutineScope {
                    repeat(CONCURRENCY) { launch { uploadLoop(jobId, known, failures, errorRef, transientRef) } }
                }
                val current = find(jobId) ?: return JobResult.Finished   // cancelled
                if (errorRef.get() != null || transientRef.get()) break
                if (current.pending.isEmpty()) break                     // everything resolved
                if (current.job.status == JobStatus.Paused) return JobResult.Paused
                // Paused and resumed while the last batches were finishing: go around again
            }
        } catch (e: CancellationException) {
            throw e   // cancel() / clearAll() already removed the job; a stopped worker keeps it saved
        } catch (e: Exception) {
            errorRef.compareAndSet(null, e.message ?: "Upload failed")
        }

        val error = errorRef.get()
        val last = find(jobId) ?: return JobResult.Finished

        // Network or server trouble that outlasted our retries: keep the job and wait, do not fail it
        if (error == null && transientRef.get() && last.pending.isNotEmpty()) {
            if (!waitingAnnounced) {
                waitingAnnounced = true
                announce("Can't reach the server right now. Uploads will continue automatically.")
            }
            return JobResult.Waiting
        }

        locked {
            queue = queue.filterNot { it.job.id == jobId }
            publish()
        }
        persist { queueDao.deleteJob(jobId) }
        schedulePrune()
        if (authStateManager.authState.value is AuthState.Unauthenticated) return JobResult.Finished

        val job = last.job
        announce(
            when {
                error != null -> "Uploaded ${job.done} of ${job.total} · $error"
                failures.isEmpty() -> "Uploaded ${count(job.done)}"
                else -> "Uploaded ${count(job.done)} · ${failures.size} failed"
            }
        )
        if (failures.isNotEmpty()) showFailureToast(failures.toList())
        return JobResult.Finished
    }

    /** One of the parallel workers of a job. Sends batches until no unclaimed photo is left. */
    private suspend fun uploadLoop(
        jobId: Long,
        known: MutableSet<String>,
        failures: MutableList<Failure>,
        errorRef: AtomicReference<String?>,
        transientRef: AtomicBoolean,
    ) {
        while (true) {
            currentCoroutineContext().ensureActive()
            // Paused: send nothing new. Batches already on the wire finish; processJob / runQueue handle the rest.
            if (statusOf(jobId) == JobStatus.Paused) return
            if (errorRef.get() != null || transientRef.get()) return   // another worker hit a request error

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
                val prepared = withContext(Dispatchers.IO) {
                    toSend.map { (img, hash) -> Triple(img, hash, toFilePart(img)) }
                }

                // A photo that couldn't be shrunk AND that the server would refuse as it is (HEIC, over 10 MB) is
                // failed here, with a clear reason, instead of making a request that is certain to be rejected
                val sendable = ArrayList<Pair<MediaImage, String>>(prepared.size)
                val fileParts = ArrayList<MultipartBody.Part>(prepared.size)
                for ((img, hash, part) in prepared) {
                    if (part == null) failures += Failure(img.name, "Unsupported format or too large to upload")
                    else { sendable += img to hash; fileParts += part }
                }

                if (sendable.isNotEmpty()) {
                    val parts = fileParts + sendable.map { toHashPart(it.second) }
                    val outcome = sendWithRetry(parts)

                    if (outcome is SendOutcome.Failed) {
                        // Temporary (network / 5xx / 429): the job waits and is run again later.
                        // Permanent (400, 401, 413 ...): the job stops with this error.
                        if (outcome.retryable) transientRef.set(true) else errorRef.compareAndSet(null, outcome.message)
                        return
                    }
                    val results = (outcome as SendOutcome.Ok).results
                    // DEBUG: shows exactly what the server answered and what the app expected (remove when fixed)
                    Log.i(
                        TAG,
                        "Upload answer: sent=${sendable.size} got=${results.size} " +
                                "statuses=${results.groupingBy { it.status }.eachCount()} " +
                                "messages=${results.mapNotNull { it.message }.distinct().take(3)} " +
                                "sentHash=${sendable.firstOrNull()?.second?.take(10)} gotHash=${results.firstOrNull()?.sha256?.take(10)}"
                    )

                    // Per-file answers, matched to our photos by hash
                    val byHash = results.associateBy { it.sha256.trim().lowercase() }
                    val accepted = HashSet<String>()
                    for ((img, hash) in sendable) {
                        val r = byHash[hash]
                        when {
                            r != null && r.isSuccess -> accepted += hash
                            r == null -> {
                                Log.w(TAG, "No result matched ${img.name} (hash ${hash.take(10)})")
                                failures += Failure(img.name, "No answer from the server")
                            }
                            else -> {
                                Log.w(TAG, "Server said '${r.status}' for ${img.name}: ${r.message}")
                                failures += Failure(img.name, r.message?.takeIf { it.isNotBlank() } ?: "Upload failed")
                            }
                        }
                    }
                    hashes.markUploaded(accepted)
                    known.addAll(accepted)
                }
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

            // Photos that are on the server now: removed from "uploading" and added to "uploaded" in ONE state
            // update, so the screens never see them as neither (that was the flicker at every batch).
            finishBatch(
                jobId = jobId,
                doneNow = doneNow,
                failedNow = failedNow,
                batchIds = batchIds,
                uploadedMediaIds = hashed.filter { (_, hash) -> hash in known }.mapTo(HashSet()) { it.first.id },
            )
            waitingAnnounced = false   // the connection works again

            // Saved queue: this batch is resolved (done or failed), so it must not be offered again after a restart
            persist {
                batchIds.toList().chunked(DB_CHUNK).forEach { queueDao.deleteItems(jobId, it) }
                queueDao.addProgress(jobId, doneNow, failedNow)
            }
        }
    }

    /**
     * One batch is resolved: count it, take its photos out of "queued / uploading", and (in the same state
     * update) record the successful ones in [uploadedIds].
     */
    private fun finishBatch(
        jobId: Long,
        doneNow: Int,
        failedNow: Int,
        batchIds: Set<Long>,
        uploadedMediaIds: Set<Long>,
    ) {
        locked {
            val i = queue.indexOfFirst { it.job.id == jobId }
            if (i >= 0) {
                val d = queue[i]
                queue = queue.toMutableList().also {
                    it[i] = d.copy(
                        job = d.job.copy(done = d.job.done + doneNow, failed = d.job.failed + failedNow),
                        pending = d.pending.filterNot { img -> img.id in batchIds },
                        batchIds = d.batchIds - batchIds,
                    )
                }
            }
            // Even if the job was cancelled meanwhile, these photos ARE on the server now
            if (uploadedMediaIds.isNotEmpty()) uploadedIds = uploadedIds + uploadedMediaIds
            publish()
        }
    }

    /**
     * Drops [uploadedIds] [UPLOADED_HOLD_MS] after the queue becomes empty. By then every screen has long since
     * received the synced set from Room, so nothing can flicker. If a new job is running at that time, the
     * next job's end schedules it again.
     */
    private fun schedulePrune() {
        locked {
            pruneJob?.cancel()
            pruneJob = scope.launch {
                delay(UPLOADED_HOLD_MS)
                locked {
                    if (queue.isEmpty() && uploadedIds.isNotEmpty()) {
                        uploadedIds = emptySet()
                        publish()
                    }
                }
            }
        }
    }

    /**
     * Sends one request. Whether a failure is worth retrying is decided by [Resource.Error.isRetryable]:
     * a network error (timeout, connection lost) or HTTP 408 / 429 / 500 / 502 / 503 / 504. Anything else
     * (400, 401, 403, 413, 422 ...) fails at once. A temporary failure is retried up to [MAX_ATTEMPTS] times,
     * waiting for the server's Retry-After if it sent one, otherwise exponential backoff + jitter.
     * If it still fails, the result is "Failed, retryable": the job is NOT failed, it waits for the next run.
     * Cancelling the job (or stopping the worker) cancels the wait immediately.
     *
     * Retrying is safe: the server is idempotent (same user + same hash = same point -> "already_existed").
     */
    private suspend fun sendWithRetry(parts: List<MultipartBody.Part>): SendOutcome {
        var attempt = 0
        while (true) {
            currentCoroutineContext().ensureActive()

            var results: List<ImageResult>? = null
            var failure: Resource.Error<ImageEncodeResponse>? = null

            photoRepository.uploadImage(parts).collect { result ->
                when (result) {
                    is Resource.Success -> results = result.data?.results.orEmpty()
                    is Resource.Error -> failure = result
                    else -> Unit
                }
            }

            val error = failure ?: return SendOutcome.Ok(results.orEmpty())

            attempt++
            val message = error.message ?: "Upload failed"
            if (!error.isRetryable) return SendOutcome.Failed(message, retryable = false)
            if (attempt >= MAX_ATTEMPTS) return SendOutcome.Failed(message, retryable = true)

            val wait = (error.retryAfterMs ?: (BASE_BACKOFF_MS shl (attempt - 1)))
                .coerceAtMost(MAX_BACKOFF_MS)
            Log.w(
                TAG,
                "Upload request failed (HTTP ${error.httpCode ?: "none"}: $message), " +
                        "retry $attempt/${MAX_ATTEMPTS - 1} in ~${wait}ms"
            )
            delay(wait + Random.nextLong(0, JITTER_MS))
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

    /**
     * Uploads a small JPEG copy. The hash sent with it is still the ORIGINAL file's hash.
     * Null = the photo can't be sent: it couldn't be shrunk and the original is something the server refuses.
     */
    private fun toFilePart(image: MediaImage): MultipartBody.Part? {
        val resolver = context.contentResolver
        val small = ImageDownscaler.toJpeg(resolver, image.uri)
        val extension = image.name.substringAfterLast('.', "").lowercase()

        val body: RequestBody = if (small != null) {
            small.toRequestBody("image/jpeg".toMediaType())
        } else {
            // Couldn't decode on the phone: the original bytes are only worth sending if the server accepts them
            if (extension !in SERVER_EXTENSIONS || image.size > MAX_SERVER_FILE_BYTES) return null
            UriRequestBody(resolver, image.uri, resolver.getType(image.uri) ?: "image/jpeg")
        }

        // The server only accepts jpg/jpeg/png/webp/bmp names, so a downscaled HEIC
        // (for example) must be renamed. The "<id>_" prefix is kept.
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
        private const val BATCH_SIZE = 16

        /**
         * Requests on the wire at once, per device. The server encodes with CLIP one batch at a time, so 2 is
         * enough to overlap network transfer with encoding; more only makes requests wait in line and time out.
         */
        private const val CONCURRENCY = 2

        /** First try + 3 retries, then the job waits for WorkManager's next run. */
        private const val MAX_ATTEMPTS = 4
        private const val BASE_BACKOFF_MS = 1_000L
        private const val MAX_BACKOFF_MS = 30_000L
        private const val JITTER_MS = 500L

        /** How long finished photos stay in [UploadState.uploadedIds] after the queue is empty. */
        private const val UPLOADED_HOLD_MS = 10_000L

        /** Ids per SQL statement (SQLite limits the number of "?" in one statement). */
        private const val DB_CHUNK = 500

        private const val MAX_TOAST_LINES = 5
        private const val FILE_FIELD = "files"

        /** Repeated once per file, in the same order as the files. Must match what your backend reads. */
        private const val HASH_FIELD = "hashes"
        private val SERVER_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp")

        /** The server's per-file limit (MAX_FILE_SIZE in images.py). */
        private const val MAX_SERVER_FILE_BYTES = 10L * 1024 * 1024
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