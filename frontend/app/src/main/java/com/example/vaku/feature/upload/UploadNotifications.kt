package com.example.vaku.feature.upload

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import com.example.vaku.R
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

/** The notification that WorkManager shows while [UploadWorker] runs as a foreground service. */
@Singleton
class UploadNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun foregroundInfo(s: UploadState): ForegroundInfo {
        createChannel()
        val notification = build(s)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return   // channels exist from API 26 only
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Uploads", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun build(s: UploadState): Notification {
        val paused = s.active?.status == JobStatus.Paused
        val waiting = s.active?.status == JobStatus.Waiting
        val processed = s.done + s.failed
        val text = buildString {
            append(
                when {
                    paused -> "Paused · "
                    waiting -> "Waiting · "
                    else -> ""
                }
            )
            append("$processed of ${s.total}")
            if (s.jobs.size > 1) append(" · ${s.jobs.size} batches")
        }
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val cancel = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, UploadActionReceiver::class.java).setAction(ACTION_CANCEL_ALL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.rounded_vaku_search_24)
            .setContentTitle("Getting photos ready")
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(s.total, processed, s.total == 0)
            .setContentIntent(open)
            .addAction(0, "Cancel all", cancel)
            .build()
    }

    companion object {
        const val ACTION_CANCEL_ALL = "com.example.vaku.action.CANCEL_ALL_UPLOADS"
        private const val CHANNEL_ID = "uploads"
        private const val NOTIFICATION_ID = 4711
    }
}

/** The "Cancel all" button of the notification. */
class UploadActionReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun uploads(): UploadManager
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != UploadNotifications.ACTION_CANCEL_ALL) return
        EntryPointAccessors.fromApplication(context.applicationContext, Access::class.java)
            .uploads()
            .cancelAll()
    }
}