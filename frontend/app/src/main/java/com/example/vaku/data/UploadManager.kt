package com.example.vaku.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.example.vaku.common.Resource
import com.example.vaku.di.AuthState
import com.example.vaku.di.AuthStateManager
import com.example.vaku.domain.repository.PhotoRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class UploadState(
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
) {
    val fraction: Float get() = if (total == 0) 0f else done / total.toFloat()
}

/**
 * Uploads photos to the backend in small batches and records every successful one with
 * PrivacyRepository.markSynced(), which is what drives the percentage on the Collections screen.
 *
 * It lives at app level (not in a ViewModel) so an upload keeps going if the user leaves the screen.
 * Callers must only pass photos that are allowed to leave the phone (not hidden, album included);
 * PrivacyViewModel does that filtering.
 */
@Singleton
class UploadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val photoRepository: PhotoRepository,
    private val privacy: PrivacyRepository,
    private val authStateManager: AuthStateManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    /** True when the upload was stopped because the session ended (MainActivity already shows that message). */
    @Volatile private var sessionEnded = false

    private val _state = MutableStateFlow(UploadState())
    val state: StateFlow<UploadState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    init {
        // Session ended mid-upload: stop at once instead of letting every remaining batch fail with 401
        scope.launch {
            authStateManager.authState.collect { auth ->
                if (auth is AuthState.Unauthenticated && job?.isActive == true) {
                    sessionEnded = true
                    job?.cancel()
                }
            }
        }
    }

    fun announce(message: String) { _events.tryEmit(message) }

    fun cancel() { job?.cancel() }

    fun start(images: List<MediaImage>) {
        if (images.isEmpty()) { announce("Nothing to upload"); return }
        if (authStateManager.authState.value !is AuthState.Authenticated) {
            announce("Log in to upload your photos"); return
        }
        if (job?.isActive == true) { announce("An upload is already running"); return }

        sessionEnded = false
        job = scope.launch {
            _state.value = UploadState(running = true, total = images.size)
            var done = 0
            var error: String? = null
            try {
                for (batch in images.chunked(BATCH_SIZE)) {
                    var failure: String? = null
                    photoRepository.uploadImage(batch.map(::toPart)).collect { result ->
                        when (result) {
                            is Resource.Success -> {
                                privacy.markSynced(batch.map { it.id }.toSet())
                                done += batch.size
                                _state.update { it.copy(done = done) }
                            }
                            is Resource.Error -> failure = result.message ?: "Upload failed"
                            else -> Unit
                        }
                    }
                    if (failure != null) { error = failure; break }
                }
            } catch (e: CancellationException) {
                // Session expiry already shows its own snackbar, so stay quiet in that case
                if (!sessionEnded) announce("Upload cancelled · ${count(done)} uploaded")
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Upload failed"
            } finally {
                _state.value = UploadState()
            }

            // A 401 error message right after logout would just be noise on the login screen
            if (authStateManager.authState.value is AuthState.Unauthenticated) return@launch
            announce(if (error == null) "Uploaded ${count(done)}" else "Uploaded $done of ${images.size} · $error")
        }
    }
    private fun count(n: Int) = "$n photo${if (n == 1) "" else "s"}"

    /**
     * The file name starts with the MediaStore id so the backend can send that id back in search results.
     * Streams the original file; nothing is loaded fully into memory.
     */
    private fun toPart(image: MediaImage): MultipartBody.Part {
        val resolver = context.contentResolver
        val mime = resolver.getType(image.uri) ?: "image/jpeg"
        return MultipartBody.Part.createFormData(FIELD_NAME, "${image.id}_${image.name}", UriRequestBody(resolver, image.uri, mime))
    }

    private companion object {
        const val BATCH_SIZE = 8
        /** Must match the field name your backend reads the files from. */
        const val FIELD_NAME = "files"
    }
}

private class UriRequestBody(
    private val resolver: ContentResolver,
    private val uri: Uri,
    private val mime: String,
) : RequestBody() {
    override fun contentType() = mime.toMediaTypeOrNull()

    // Computed once, not on every retry. -1 = unknown (falls back to chunked)
    private val size: Long = runCatching {
        resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
    }.getOrNull()?.takeIf { it >= 0 } ?: -1L

    override fun contentLength() = size

    override fun writeTo(sink: BufferedSink) {
        val input = resolver.openInputStream(uri) ?: throw IOException("Can't open $uri")
        input.use { sink.writeAll(it.source()) }
    }
}