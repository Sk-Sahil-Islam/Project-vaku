package com.example.vaku.feature.upload

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Runs the upload queue. WorkManager starts it when the constraints hold (network, battery, Wi-Fi only if
 * chosen), restarts it after the process was killed, and stops it when a constraint is lost.
 *
 * Every start rebuilds the queue from the database ([UploadManager.prepare]) and continues where the last run
 * stopped, so being stopped and restarted any number of times is normal and loses nothing.
 */
@HiltWorker
class UploadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val uploads: UploadManager,
    private val notifications: UploadNotifications,
) : CoroutineWorker(context, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo = notifications.foregroundInfo(uploads.state.value)

    override suspend fun doWork(): Result {
        if (!uploads.prepare()) return Result.success()   // nothing to upload (or everything is paused)

        return coroutineScope {
            val notifier = launch { keepNotificationFresh() }
            try {
                when (uploads.runQueue()) {
                    RunOutcome.Done -> Result.success()
                    // Network or server trouble that outlasted the in-app retries: wait, then run again
                    RunOutcome.Waiting -> Result.retry()
                }
            } finally {
                notifier.cancel()
            }
        }
    }

    /** Shows the foreground notification and keeps its progress up to date (at most once per second). */
    private suspend fun keepNotificationFresh() {
        var foregroundAllowed = true
        uploads.state.collect { s ->   // a StateFlow already keeps only the latest value
            if (foregroundAllowed && s.running) {
                try {
                    setForeground(notifications.foregroundInfo(s))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Android 12+ does not let an app start a foreground service while it is in the background
                    // (e.g. WorkManager restarted us after the process was killed). The upload simply continues
                    // without the notification; if Android stops it, the next run picks the queue up again.
                    foregroundAllowed = false
                    Log.w(TAG, "Running without a foreground notification: ${e.message}")
                }
            }
            delay(1_000)
        }
    }

    private companion object {
        const val TAG = "UploadWorker"
    }
}