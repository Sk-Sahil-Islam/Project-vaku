package com.example.vaku.feature.upload

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.vaku.data.pref.VakuPref
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hands the upload queue to WorkManager. There is ONE unique work for the whole queue; the worker
 * ([UploadWorker]) runs every job in it, one after another.
 *
 * Constraints (Android only starts the worker while all of them hold, and stops it when one is lost):
 *  - network connected, or unmetered (Wi-Fi) if the "Upload on Wi-Fi only" setting is on
 *  - battery not low
 */
@Singleton
class UploadScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pref: VakuPref,
) {
    /**
     * @param policy APPEND_OR_REPLACE (default): safe while a worker is running or finishing; a new worker runs
     *   after it, so a job added at the very last moment is never left without one.
     *   KEEP: for app start, leave an already scheduled worker alone.
     *   REPLACE: after a constraint change (Wi-Fi only on/off); cancels the running worker, which is fine
     *   because the queue is saved and the next worker continues from it.
     */
    suspend fun schedule(policy: ExistingWorkPolicy = ExistingWorkPolicy.APPEND_OR_REPLACE) {
        val wifiOnly = pref.isWifiOnlyUploads()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = OneTimeWorkRequestBuilder<UploadWorker>()
            .setConstraints(constraints)
            // Used when the worker asks to be retried (network trouble that outlasted our own retries)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, policy, request)
    }

    /** Cancels the worker (and with it the request that is on the wire). The saved queue is not touched here. */
    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
    }

    private companion object {
        const val UNIQUE_NAME = "vaku_upload_queue"
    }
}