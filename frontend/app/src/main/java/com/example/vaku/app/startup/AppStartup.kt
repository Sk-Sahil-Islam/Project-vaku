package com.example.vaku.app.startup

import android.content.Context
import androidx.compose.runtime.Immutable
import coil.imageLoader
import coil.request.ImageRequest
import com.example.vaku.core.common.Constants
import com.example.vaku.domain.repository.GalleryRepository
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.repository.MediaRepository
import com.example.vaku.feature.hashing.PhotoHashIndexer
import com.example.vaku.domain.repository.PhotoLabelRepository
import com.example.vaku.domain.repository.PlaceRepository
import com.example.vaku.data.repository.TagSyncManager
import com.example.vaku.ui.components.ThumbTier
import com.example.vaku.ui.components.thumbnailRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Authenticator
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/** What the splash screen shows. Every field is a real measurement, nothing is faked. */
@Immutable
data class StartupState(
    /** 0..1 per task. */
    val gallery: Float = 0f,
    val layout: Float = 0f,
    val thumbnails: Float = 0f,
    val index: Float = 0f,
    val warmUp: Float = 0f,
    /** Photos hashed so far / photos that need hashing in this pass (0 / 0 when there is nothing to hash). */
    val indexDone: Int = 0,
    val indexTotal: Int = 0,
    /** Everything is ready, or the time budget ran out and the rest continues in the background. */
    val finished: Boolean = false,
) {
    enum class Stage { Gallery, Layout, Index, Thumbnails, WarmUp, Ready }

    val progress: Float
        get() = if (finished) 1f else (
                gallery * W_GALLERY + layout * W_LAYOUT + thumbnails * W_THUMBS + index * W_INDEX + warmUp * W_WARM
                ).coerceIn(0f, 1f)

    /** The first task that is still running, in the order a person would expect them. */
    val stage: Stage
        get() = when {
            finished -> Stage.Ready
            gallery < 1f -> Stage.Gallery
            layout < 1f -> Stage.Layout
            index < 1f && indexTotal > 0 -> Stage.Index
            thumbnails < 1f -> Stage.Thumbnails
            warmUp < 1f -> Stage.WarmUp
            index < 1f -> Stage.Index
            else -> Stage.Ready
        }

    private companion object {
        const val W_GALLERY = 0.25f
        const val W_LAYOUT = 0.15f
        const val W_THUMBS = 0.20f
        const val W_INDEX = 0.30f
        const val W_WARM = 0.10f
    }
}

/**
 * Everything the app can prepare while the splash screen is playing, run in parallel:
 *
 *  1. read the photo list from MediaStore (needed by every screen)
 *  2. build the Home screen's day sections and albums once, so Home opens with its data already laid out
 *  3. hash new/changed photos (PhotoHashIndexer), the work that used to start only after the UI was up
 *  4. decode the first screenful of thumbnails into Coil's memory cache (and warm Android's thumbnail cache)
 *  5. open the network connection to the server (DNS + TLS) so the first real request doesn't pay for it
 *  6. start the places scan (photo locations) and the photo labeling (what the on-device model sees: "beach", "dog")
 *     in the background
 *
 * Nothing here blocks the app for long: indexing a big library for the first time can take minutes, so it only gets a
 * head start ([INDEX_BUDGET_MS]). After that the splash opens and the indexer carries on in the background exactly as
 * before (the Home screen shows its own "indexing" status). [MAX_TOTAL_MS] is a hard stop for the whole splash.
 */
@Singleton
class AppStartup @Inject constructor(
    @ApplicationContext private val context: Context,
    private val media: MediaRepository,
    private val gallery: GalleryRepository,
    private val indexer: PhotoHashIndexer,
    private val places: PlaceRepository,
    private val photoLabels: PhotoLabelRepository,
    private val okHttp: OkHttpClient,
    private val tagSync: TagSyncManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false

    private val _state = MutableStateFlow(StartupState())
    val state: StateFlow<StartupState> = _state.asStateFlow()

    /** Call once from MainActivity.onCreate. Does nothing the second time (rotation, re-launch in the same process). */
    @Synchronized
    fun begin() {
        if (started) return
        started = true
        // Saves tags to the account and fetches them back (only when signed in and tags + sync are on)
        tagSync.start()
        scope.launch {
            try {
                withTimeoutOrNull(MAX_TOTAL_MS) { execute() }
            } finally {
                // Whatever happened (timeout, error), the splash may open now. Unfinished work keeps running.
                _state.update { it.copy(finished = true) }
            }
        }
    }

    private suspend fun execute() = coroutineScope {
        launch { warmNetwork() }

        // 1. The photo list. Everything else needs it.
        runCatching { media.isLoaded.first { it } }
        _state.update { it.copy(gallery = 1f) }
        val images: List<MediaImage> = runCatching { gallery.visibleImages.first() }.getOrDefault(emptyList())

        // 2-6 in parallel
        val tasks = listOf(
            async { runCatching { precomputeLayout(images) }; _state.update { it.copy(layout = 1f) } },
            async { runCatching { preloadThumbnails(images) }; _state.update { it.copy(thumbnails = 1f) } },
            async { runCatching { awaitIndexing(media.images.value.isNotEmpty()) }; _state.update { it.copy(index = 1f) } },
            async {
                runCatching { places.start(media.images) }
                // Hidden photos and albums are not part of visibleImages, so they are never analysed
                runCatching { photoLabels.start(gallery.visibleImages) }
                _state.update { it.copy(warmUp = 1f) }
            },
        )
        tasks.awaitAll()
    }

    // ---- 2. Home layout --------------------------------------------------------------------------------------

    private suspend fun precomputeLayout(images: List<MediaImage>) = withContext(Dispatchers.Default) {
        gallery.layoutFor(images)
    }

    // ---- 3. Hashing ------------------------------------------------------------------------------------------

    private suspend fun awaitIndexing(hasPhotos: Boolean) {
        // No photos (or no permission yet): nothing to index.
        if (!hasPhotos) return
        withTimeoutOrNull(INDEX_BUDGET_MS) {
            combine(indexer.hashPasses, indexer.progress) { passes, progress -> passes to progress }
                .onEach { (passes, progress) ->
                    val fraction = when {
                        passes >= 1 -> 1f
                        progress.total > 0 -> (progress.done.toFloat() / progress.total).coerceIn(0f, 0.98f)
                        else -> 0f
                    }
                    _state.update { it.copy(index = fraction, indexDone = progress.done, indexTotal = progress.total) }
                }
                .first { (passes, _) -> passes >= 1 }
        }
    }

    // ---- 4. Thumbnails ---------------------------------------------------------------------------------------

    /**
     * Loads the thumbnails the Home grid shows first. The request matches the grid (3 columns, 2dp gaps, thumbnail
     * parameter), so Coil finds them in its memory cache when Home asks for them.
     */
    private suspend fun preloadThumbnails(images: List<MediaImage>) {
        if (images.isEmpty()) return
        val metrics = context.resources.displayMetrics
        val gap = (2f * metrics.density).roundToInt()
        val cell = ((metrics.widthPixels - 2 * gap) / 3).coerceAtLeast(64)
        val rows = ceil(metrics.heightPixels.toFloat() / cell).toInt() + 1
        val wanted = images.take(min(rows * 3, MAX_PRELOAD))
        if (wanted.isEmpty()) return

        val loader = context.imageLoader
        val gate = Semaphore(6)
        var finished = 0
        coroutineScope {
            wanted.map { img ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        // Same request (same tier, same cache key) as the 3-column grid on Home
                        val request = thumbnailRequest(context, img.uri, ThumbTier.forColumns(3))
                        runCatching { loader.execute(request) }
                    }
                    val done = synchronized(this@AppStartup) { ++finished }
                    _state.update { it.copy(thumbnails = done.toFloat() / wanted.size) }
                }
            }.awaitAll()
        }
    }

    // ---- 5. Network ------------------------------------------------------------------------------------------

    /**
     * Opens the connection to the server (DNS, TCP, TLS) on a client that shares the app's connection pool but has no
     * interceptors and no authenticator: it can never send a token or trigger a token refresh. The first real
     * request then reuses the warm connection. Failure (offline, server asleep) is ignored.
     */
    private suspend fun warmNetwork() = withContext(Dispatchers.IO) {
        runCatching {
            val client = okHttp.newBuilder()
                .apply {
                    interceptors().clear()
                    networkInterceptors().clear()
                }
                .authenticator(Authenticator.NONE)
                .callTimeout(NETWORK_WARMUP_MS, TimeUnit.MILLISECONDS)
                .build()
            client.newCall(Request.Builder().url(Constants.BASE_URL).head().build()).execute().close()
        }
    }

    private companion object {
        /** How long the splash waits for hashing to finish; a first launch on a big library continues afterwards. */
        const val INDEX_BUDGET_MS = 4_000L

        /** Hard limit for the whole startup work. */
        const val MAX_TOTAL_MS = 7_000L

        const val NETWORK_WARMUP_MS = 2_500L
        const val MAX_PRELOAD = 60
    }
}