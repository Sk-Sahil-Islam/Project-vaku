package com.example.vaku.data.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.vaku.R
import com.example.vaku.domain.model.LabelProgress
import com.example.vaku.domain.repository.PhotoLabelRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Analyses the gallery with ML Kit (see [PhotoLabelRepository.labelPending]). It runs as a foreground service
 * (like the upload worker), so the work carries on while the screen is off or the app is in the background, which
 * a plain coroutine in the app process does not.
 *
 * Being stopped and started again loses nothing: every finished batch is already saved.
 */
@HiltWorker
class PhotoLabelWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val labels: PhotoLabelRepository,
    private val notifications: PhotoLabelNotifications,
) : CoroutineWorker(context, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo = notifications.foregroundInfo(labels.progress.value)

    override suspend fun doWork(): Result = coroutineScope {
        val notifier = launch { keepNotificationFresh() }
        try {
            labels.labelPending()
            Result.success()
        } finally {
            notifier.cancel()
        }
    }

    /** Shows the foreground notification and keeps its progress up to date (at most once per second). */
    private suspend fun keepNotificationFresh() {
        var foregroundAllowed = true
        labels.progress.collect { p ->
            if (foregroundAllowed && p.running) {
                try {
                    setForeground(notifications.foregroundInfo(p))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Android 12+ does not let an app start a foreground service from the background. The work
                    // then simply continues without the notification.
                    foregroundAllowed = false
                    Log.w(TAG, "Running without a foreground notification: ${e.message}")
                }
            }
            delay(1_000)
        }
    }

    private companion object {
        const val TAG = "PhotoLabelWorker"
    }
}

/** The notification that WorkManager shows while [PhotoLabelWorker] runs. */
@Singleton
class PhotoLabelNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun foregroundInfo(p: LabelProgress): ForegroundInfo {
        createChannel()
        val notification = build(p)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Photo search", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun build(p: LabelProgress) = run {
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 2, it, PendingIntent.FLAG_IMMUTABLE)
        }
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.rounded_vaku_search_24)
            .setContentTitle("Getting photos ready for search")
            .setContentText("%,d of %,d".format(p.done, p.total))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(p.total, p.done, p.total == 0)
            .setContentIntent(open)
            .build()
    }

    private companion object {
        const val CHANNEL_ID = "photo_labels"
        const val NOTIFICATION_ID = 4712
    }
}
