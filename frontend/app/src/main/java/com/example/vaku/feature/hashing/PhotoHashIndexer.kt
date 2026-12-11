package com.example.vaku.feature.hashing

import com.example.vaku.di.AuthState
import com.example.vaku.di.AuthStateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import com.example.vaku.domain.repository.MediaRepository
import com.example.vaku.domain.repository.PhotoHashRepository

/**
 * [done] / [total]: photos hashed in this pass. [checking]: the server check (POST /images/check) is running
 * or about to run. Uploading is locked while [running].
 */
data class IndexProgress(
    val done: Int = 0,
    val total: Int = 0,
    val checking: Boolean = false,
) {
    val hashing: Boolean get() = done < total
    val running: Boolean get() = hashing || checking
}

/**
 * App-level background job. Call start() once (MainActivity.onCreate).
 *
 * ONE pipeline, so the steps can never run out of order:
 *   photo list or login state changes  ->  hash new/changed photos  ->  ask the server about the hashes.
 *
 *  - First pass after login (or app start while logged in) = FULL check. Incremental checks after that.
 *  - A new photo list / auth change cancels the running pass; rows already saved are skipped next time.
 *  - If the server check fails (offline, 5xx) it is retried with a growing delay. The lock is released after
 *    the first failure, so a broken server never blocks the app.
 *  - Logout (Authenticated -> Unauthenticated): the cached server state is forgotten.
 */
@Singleton
class PhotoHashIndexer @Inject constructor(
    private val media: MediaRepository,
    private val hashes: PhotoHashRepository,
    private val authStateManager: AuthStateManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false

    private val _progress = MutableStateFlow(IndexProgress())

    /** Drives the "Checking your photos" UI and the upload lock. */
    val progress: StateFlow<IndexProgress> = _progress.asStateFlow()

    private val _hashPasses = MutableStateFlow(0)

    /**
     * How many hashing passes have finished over a non-empty gallery (the server check that follows a pass is not
     * included). The splash screen waits for the first one.
     */
    val hashPasses: StateFlow<Int> = _hashPasses.asStateFlow()

    @Synchronized
    fun start() {
        if (started) return
        started = true
        scope.launch {
            var wasAuthenticated = false
            var needFullCheck = true

            combine(media.images, authStateManager.authState) { images, auth -> images to auth }
                .collectLatest { (images, auth) ->
                    val authed = auth is AuthState.Authenticated

                    if (!authed && wasAuthenticated) {
                        hashes.clearServerHashes()
                        needFullCheck = true
                    }
                    wasAuthenticated = authed

                    // Empty usually means "no permission yet" or a failed query. Never wipe the hashes for that.
                    if (images.isEmpty()) return@collectLatest

                    try {
                        _progress.value = IndexProgress(checking = authed)
                        hashes.reconcile(images) { done, total ->
                            _progress.value = IndexProgress(done, total, checking = authed)
                        }
                        // Hashing is finished, only now is the server asked
                        _progress.value = IndexProgress(checking = authed)
                        _hashPasses.update { it + 1 }

                        if (authed) {
                            var attempt = 0
                            while (true) {
                                if (hashes.checkWithServer(full = needFullCheck)) {
                                    needFullCheck = false
                                    break
                                }
                                _progress.value = IndexProgress()   // release the lock, keep retrying quietly
                                delay(minOf(60_000L, 3_000L shl attempt.coerceAtMost(4)))
                                attempt++
                            }
                        }
                    } finally {
                        _progress.value = IndexProgress()
                    }
                }
        }
    }
}