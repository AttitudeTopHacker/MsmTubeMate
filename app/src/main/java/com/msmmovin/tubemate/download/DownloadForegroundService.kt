package com.msmmovin.tubemate.download

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.msmmovin.tubemate.MainActivity
import com.msmmovin.tubemate.MsmTubeMateApp
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.data.model.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DownloadForegroundService : Service() {

    companion object {
        private const val NOTIFICATION_ID = 2022
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val initialNotification = buildNotification(
            title = AppConstants.APP_NAME,
            text = "Preparing download...",
            progressPercent = 0,
            indeterminate = true
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        val app = application as MsmTubeMateApp
        serviceScope.launch {
            app.downloadCoordinator.downloads.collectLatest { items ->
                val active = items.filter {
                    it.status == DownloadStatus.QUEUED ||
                        it.status == DownloadStatus.EXTRACTING ||
                        it.status == DownloadStatus.DOWNLOADING ||
                        it.status == DownloadStatus.MERGING
                }

                if (active.isEmpty()) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    val primary = active
                        .sortedBy { it.sequenceOrder }
                        .firstOrNull {
                            it.status == DownloadStatus.DOWNLOADING ||
                                it.status == DownloadStatus.MERGING ||
                                it.status == DownloadStatus.EXTRACTING
                        } ?: active.sortedBy { it.sequenceOrder }.first()
                    val pct = (primary.progress * 100).toInt().coerceIn(0, 100)
                    val seriesPrefix = if (primary.playlistIndex > 0) "#${primary.playlistIndex} • " else ""
                    val subtitle = when {
                        active.size > 1 -> "$seriesPrefix${primary.status.label} ($pct%) • ${active.size} in queue"
                        primary.etaSeconds > 0 -> "$seriesPrefix${primary.status.label} $pct% • ETA ${primary.etaSeconds}s"
                        else -> "$seriesPrefix${primary.status.label} $pct%"
                    }
                    val notification = buildNotification(
                        title = primary.title,
                        text = subtitle,
                        progressPercent = pct,
                        indeterminate = primary.status == DownloadStatus.EXTRACTING || primary.status == DownloadStatus.MERGING
                    )
                    runCatching {
                        NotificationManagerCompat.from(this@DownloadForegroundService)
                            .notify(NOTIFICATION_ID, notification)
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    private fun buildNotification(
        title: String,
        text: String,
        progressPercent: Int,
        indeterminate: Boolean
    ): Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, AppConstants.DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progressPercent, indeterminate)
            .build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
