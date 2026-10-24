package com.example.vaku.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import com.example.vaku.R
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Keeps the process alive (and shows a notification) while UploadManager has jobs.
 * The upload work itself runs inside UploadManager; this service only holds the "foreground" status.
 * It stops itself when the queue is empty.
 */
@AndroidEntryPoint
class UploadService : Service() {

    @Inject lateinit var uploads: UploadManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watching = false
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL_ID, "Uploads", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        // Must be called within a few seconds of startForegroundService()
        val notification = buildNotification(uploads.state.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        if (intent?.action == ACTION_CANCEL_ALL) uploads.cancelAll()

        if (!watching) {
            watching = true
            scope.launch {
                uploads.state.collect { s ->
                    if (!s.running) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        // Only stops if no newer start request arrived in the meantime
                        stopSelf(lastStartId)
                    } else {
                        getSystemService(NotificationManager::class.java)
                            .notify(NOTIFICATION_ID, buildNotification(s))
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(s: UploadState): Notification {
        val paused = s.active?.status == JobStatus.Paused
        val processed = s.done + s.failed
        val text = buildString {
            append(if (paused) "Paused · " else "")
            append("$processed of ${s.total}")
            if (s.jobs.size > 1) append(" · ${s.jobs.size} uploads")
        }
        val cancel = PendingIntent.getService(
            this, 1,
            Intent(this, UploadService::class.java).setAction(ACTION_CANCEL_ALL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.rounded_cloud_upload_24)
            .setContentTitle("Uploading photos")
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(s.total, processed, s.total == 0)
            .setContentIntent(open)
            .addAction(0, "Cancel all", cancel)
            .build()
    }

    private companion object {
        const val CHANNEL_ID = "uploads"
        const val NOTIFICATION_ID = 4711
        const val ACTION_CANCEL_ALL = "com.example.vaku.action.CANCEL_ALL_UPLOADS"
    }
}