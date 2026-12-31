package com.msmmovin.tubemate

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.data.local.LocalStorageManager
import com.msmmovin.tubemate.data.status.WhatsAppStatusRepository
import com.msmmovin.tubemate.download.DownloadCoordinator
import com.msmmovin.tubemate.engine.YtDlpEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MsmTubeMateApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var storageManager: LocalStorageManager
        private set

    lateinit var ytDlpEngine: YtDlpEngine
        private set

    lateinit var downloadCoordinator: DownloadCoordinator
        private set

    lateinit var statusRepository: WhatsAppStatusRepository
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        storageManager = LocalStorageManager(this)
        ytDlpEngine = YtDlpEngine(this, storageManager)
        downloadCoordinator = DownloadCoordinator(this, storageManager, ytDlpEngine)
        statusRepository = WhatsAppStatusRepository(this, storageManager)

        appScope.launch {
            ytDlpEngine.ensureInitialized()
            ytDlpEngine.autoUpdateIfStale()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                AppConstants.DOWNLOAD_CHANNEL_ID,
                "${AppConstants.APP_NAME} Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows progress for background video & audio downloads"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }
}
