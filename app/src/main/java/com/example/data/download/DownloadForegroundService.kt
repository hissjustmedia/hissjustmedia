package com.example.data.download

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.YouTubeGoApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val initialNotification = buildProgressNotification(
            title = "Yükləmə hazırlanır...",
            text = "Axın məlumatları yoxlanılır",
            progress = 0,
            indeterminate = true
        )
        startForegroundCompat(initialNotification)

        if (observerJob == null) {
            val app = application as YouTubeGoApp
            observerJob = serviceScope.launch {
                app.downloadManager.downloadsFlow.collectLatest { list ->
                    val active = list.filter {
                        it.status == DownloadStatus.DOWNLOADING.storageValue ||
                            it.status == DownloadStatus.MUXING.storageValue ||
                            it.status == DownloadStatus.QUEUED.storageValue
                    }
                    if (active.isEmpty()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@collectLatest
                    }
                    val current = active.firstOrNull {
                        it.status == DownloadStatus.DOWNLOADING.storageValue ||
                            it.status == DownloadStatus.MUXING.storageValue
                    } ?: active.first()

                    val speedStr = DownloadFormatters.formatSpeed(current.speedBytesPerSec)
                    val subtitle = buildString {
                        if (current.status == DownloadStatus.MUXING.storageValue) {
                            append("Birləşdirilir...")
                        } else {
                            append("${current.progressPercent}%")
                            if (current.expectedTotalBytes > 0L) {
                                append(" • ${DownloadFormatters.formatFileSizeMb(current.downloadedBytes)} / ")
                                append(DownloadFormatters.formatFileSizeMb(current.expectedTotalBytes))
                            }
                            if (speedStr.isNotBlank()) append(" • $speedStr")
                        }
                        if (active.size > 1) append(" (+${active.size - 1})")
                    }

                    val notification = buildProgressNotification(
                        title = current.title.ifBlank { "Endirilən fayl" },
                        text = subtitle,
                        progress = current.progressPercent.coerceIn(0, 100),
                        indeterminate = current.status == DownloadStatus.QUEUED.storageValue ||
                            current.status == DownloadStatus.MUXING.storageValue
                    )
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(PROGRESS_NOTIFICATION_ID, notification)
                }
            }
        }
        return START_STICKY
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                PROGRESS_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(PROGRESS_NOTIFICATION_ID, notification)
        }
    }

    private fun buildProgressNotification(
        title: String,
        text: String,
        progress: Int,
        indeterminate: Boolean
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_play)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, indeterminate)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        observerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "youtube_go_downloads_channel"
        private const val PROGRESS_NOTIFICATION_ID = 4091

        fun startServiceIfNeeded(context: Context) {
            runCatching {
                val intent = Intent(context, DownloadForegroundService::class.java)
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Endirilənlər",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Oflayn video, Shorts, musiqi və üz qabığı endirmə bildirişləri"
                    }
                    nm.createNotificationChannel(channel)
                }
            }
        }

        fun notifyCompleted(context: Context, title: String, qualityLabel: String, idHash: Int) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            ensureChannel(context)
            val openIntent = PendingIntent.getActivity(
                context,
                idHash,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_play)
                .setContentTitle("Endirmə tamamlandı")
                .setContentText("$title • $qualityLabel")
                .setContentIntent(openIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            runCatching {
                NotificationManagerCompat.from(context).notify(5000 + (idHash and 0x7FFF), notification)
            }
        }
    }
}
