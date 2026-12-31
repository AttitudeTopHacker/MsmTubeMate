package com.msmmovin.tubemate.download

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.data.local.LocalStorageManager
import com.msmmovin.tubemate.data.model.DownloadItem
import com.msmmovin.tubemate.data.model.DownloadStatus
import com.msmmovin.tubemate.data.model.MediaCategory
import com.msmmovin.tubemate.data.model.MediaExtractionResult
import com.msmmovin.tubemate.data.model.MediaFormatOption
import com.msmmovin.tubemate.data.model.PlatformType
import com.msmmovin.tubemate.data.model.PlaylistEntryItem
import com.msmmovin.tubemate.engine.YouTubeInnerTubeExtractor
import com.msmmovin.tubemate.engine.YtDlpEngine
import com.msmmovin.tubemate.util.UrlAndFileUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

class DownloadCoordinator(
    private val context: Context,
    private val storageManager: LocalStorageManager,
    private val ytDlpEngine: YtDlpEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeRunningCount = AtomicInteger(0)

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    init {
        scope.launch {
            val saved = storageManager.getSavedDownloadsSnapshot()
            _downloads.value = saved
        }
    }

    fun enqueueSingle(
        extraction: MediaExtractionResult,
        format: MediaFormatOption
    ): DownloadItem {
        val task = DownloadItem(
            id = UUID.randomUUID().toString(),
            title = extraction.title,
            sourceUrl = extraction.webpageUrl,
            formatLabel = format.label,
            extension = format.extension,
            platform = extraction.platform.displayName,
            thumbnailUrl = extraction.thumbnailUrl,
            isAudio = format.category == MediaCategory.AUDIO,
            status = DownloadStatus.QUEUED,
            statusDetail = "Waiting in queue..."
        )
        addAndStartTask(task, format)
        return task
    }

    fun enqueuePlaylistBatch(
        entries: List<PlaylistEntryItem>,
        format: MediaFormatOption,
        platform: PlatformType
    ) {
        if (entries.isEmpty()) return
        val tasks = entries.map { entry ->
            DownloadItem(
                id = UUID.randomUUID().toString(),
                title = entry.title,
                sourceUrl = entry.url,
                formatLabel = format.label,
                extension = format.extension,
                platform = platform.displayName,
                thumbnailUrl = entry.thumbnailUrl,
                isAudio = format.category == MediaCategory.AUDIO,
                status = DownloadStatus.QUEUED,
                statusDetail = "Playlist queued (#${entry.index})..."
            )
        }
        _downloads.update { tasks + it }
        startForegroundServiceIfNeeded()
        tasks.forEach { task ->
            launchWorker(task.id, format)
        }
    }

    private fun addAndStartTask(task: DownloadItem, format: MediaFormatOption) {
        _downloads.update { listOf(task) + it }
        startForegroundServiceIfNeeded()
        launchWorker(task.id, format)
    }

    private fun launchWorker(taskId: String, format: MediaFormatOption) {
        scope.launch {
            while (true) {
                val settings = storageManager.getSettingsSnapshot()
                val currentTask = _downloads.value.firstOrNull { it.id == taskId } ?: return@launch
                if (currentTask.status == DownloadStatus.CANCELED) return@launch

                val currentRunning = activeRunningCount.get()
                if (currentRunning < settings.maxConcurrentDownloads &&
                    activeRunningCount.compareAndSet(currentRunning, currentRunning + 1)
                ) {
                    try {
                        runTask(taskId, format, settings.wifiOnly, settings.fastFragmentDownload)
                    } finally {
                        activeRunningCount.decrementAndGet()
                    }
                    break
                }
                delay(400)
            }
        }
    }

    private suspend fun runTask(
        taskId: String,
        format: MediaFormatOption,
        wifiOnly: Boolean,
        fastFragments: Boolean
    ) {
        val current = _downloads.value.firstOrNull { it.id == taskId } ?: return
        if (current.status == DownloadStatus.CANCELED) return

        if (wifiOnly && !UrlAndFileUtils.isWifiConnected(context)) {
            updateTask(taskId) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    statusDetail = "Wi-Fi Only mode enabled in Download Settings"
                )
            }
            storageManager.saveDownloadRecords(_downloads.value)
            return
        }

        val stagingDir = File(context.filesDir, "ytdl_staging/$taskId").apply { mkdirs() }
        val safeTitle = UrlAndFileUtils.sanitizeFileName(current.title)
        val outputTemplate = "${stagingDir.absolutePath}/$safeTitle.%(ext)s"

        updateTask(taskId) {
            it.copy(
                status = DownloadStatus.EXTRACTING,
                statusDetail = "Preparing stream...",
                progress = 0.02f
            )
        }

        try {
            // Fast path for YouTube: Direct InnerTube HTTPS stream + Android MediaMuxer/FFmpeg
            val isYouTube = PlatformType.detect(current.sourceUrl) == PlatformType.YOUTUBE
            val directFormat = when {
                !format.directVideoUrl.isNullOrBlank() || !format.directAudioUrl.isNullOrBlank() -> format
                isYouTube -> YouTubeInnerTubeExtractor.resolveMatchingFormatForDownload(current.sourceUrl, format)
                else -> null
            }

            var producedFile: File? = null
            if (directFormat != null) {
                producedFile = runCatching {
                    DirectMediaDownloader.download(
                        context = context,
                        format = directFormat,
                        stagingDir = stagingDir,
                        safeTitle = safeTitle,
                        isCanceled = {
                            _downloads.value.firstOrNull { it.id == taskId }?.status == DownloadStatus.CANCELED
                        }
                    ) { progress, detail ->
                        val isMerging = "Merging" in detail || "Converting" in detail
                        updateTask(taskId) {
                            if (it.status == DownloadStatus.CANCELED) {
                                it
                            } else {
                                it.copy(
                                    status = if (isMerging) DownloadStatus.MERGING else DownloadStatus.DOWNLOADING,
                                    progress = progress.coerceIn(0.02f, 0.99f),
                                    etaSeconds = -1L,
                                    statusDetail = detail
                                )
                            }
                        }
                    }
                }.getOrNull()
            }

            if (producedFile == null) {
                if (_downloads.value.firstOrNull { it.id == taskId }?.status == DownloadStatus.CANCELED) {
                    stagingDir.deleteRecursively()
                    return
                }
                if (!ytDlpEngine.ensureInitialized()) {
                    throw IllegalStateException("Failed to initialize yt-dlp runtime")
                }

                ytDlpEngine.executeDownload(
                    url = current.sourceUrl,
                    outputTemplate = outputTemplate,
                    format = format,
                    processId = taskId,
                    fastFragments = fastFragments
                ) { progress, eta, line ->
                    val isMerging = "ffmpeg" in line.lowercase() ||
                        "merging" in line.lowercase() ||
                        "extractaudio" in line.lowercase()
                    updateTask(taskId) {
                        if (it.status == DownloadStatus.CANCELED) {
                            it
                        } else {
                            val nextProgress = if (progress in 0f..100f) {
                                (progress / 100f).coerceIn(0.02f, 0.99f)
                            } else {
                                it.progress
                            }
                            it.copy(
                                status = if (isMerging) DownloadStatus.MERGING else DownloadStatus.DOWNLOADING,
                                progress = nextProgress,
                                etaSeconds = eta,
                                statusDetail = line.take(64)
                            )
                        }
                    }
                }

                producedFile = stagingDir.listFiles()
                    ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                    ?.maxByOrNull { it.length() }
            }

            if (producedFile == null || !producedFile.exists() || producedFile.length() == 0L) {
                throw IllegalStateException("Output file was not created")
            }

            val fileSize = producedFile.length()
            val publishedLocation = publishToPublicMediaStorage(producedFile, safeTitle, current.isAudio)
            stagingDir.deleteRecursively()

            updateTask(taskId) {
                it.copy(
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    etaSeconds = 0L,
                    filePath = publishedLocation,
                    extension = producedFile.extension.ifBlank { format.extension },
                    fileSizeBytes = fileSize,
                    statusDetail = "Saved"
                )
            }
        } catch (t: Throwable) {
            stagingDir.deleteRecursively()
            val wasCanceled = _downloads.value.firstOrNull { it.id == taskId }?.status == DownloadStatus.CANCELED
            if (!wasCanceled) {
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        statusDetail = ytDlpEngine.extractCleanError(t)
                    )
                }
            }
        } finally {
            storageManager.saveDownloadRecords(_downloads.value)
        }
    }

    fun cancelTask(taskId: String) {
        updateTask(taskId) {
            it.copy(status = DownloadStatus.CANCELED, statusDetail = "Canceled")
        }
        ytDlpEngine.cancelDownload(taskId)
        scope.launch {
            storageManager.saveDownloadRecords(_downloads.value)
        }
    }

    fun deleteTaskRecord(item: DownloadItem) {
        scope.launch {
            runCatching {
                if (item.filePath.startsWith("content://")) {
                    context.contentResolver.delete(Uri.parse(item.filePath), null, null)
                } else if (item.filePath.isNotBlank()) {
                    File(item.filePath).delete()
                }
            }
            _downloads.update { list -> list.filterNot { it.id == item.id } }
            storageManager.saveDownloadRecords(_downloads.value)
        }
    }

    fun clearFailedAndCanceled() {
        scope.launch {
            _downloads.update { list ->
                list.filterNot {
                    it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELED
                }
            }
            storageManager.saveDownloadRecords(_downloads.value)
        }
    }

    fun retryTask(item: DownloadItem) {
        val selector = if (item.isAudio) {
            if (item.extension.equals("m4a", ignoreCase = true)) {
                "bestaudio[ext=m4a]/bestaudio/best"
            } else {
                "bestaudio/best"
            }
        } else {
            val resCap = Regex("""\b(144|240|360|480|720|1080|1440|2160)\b""")
                .find(item.formatLabel)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (resCap != null) {
                "bestvideo[height<=$resCap]+bestaudio[ext=m4a]/bestvideo[height<=$resCap]+bestaudio/best[height<=$resCap]/best"
            } else {
                "bestvideo+bestaudio[ext=m4a]/bestvideo+bestaudio/best"
            }
        }
        val format = MediaFormatOption(
            id = "retry_${item.id}",
            label = item.formatLabel,
            subtitle = "Retry",
            category = if (item.isAudio) MediaCategory.AUDIO else MediaCategory.VIDEO,
            extension = item.extension,
            ytDlpFormatSelector = selector,
            audioExtractFormat = if (item.isAudio) item.extension else null,
            audioQualityArg = if (item.isAudio && !item.extension.equals("m4a", ignoreCase = true)) "128K" else null
        )
        _downloads.update { list -> list.filterNot { it.id == item.id } }
        addAndStartTask(
            item.copy(
                status = DownloadStatus.QUEUED,
                progress = 0f,
                etaSeconds = -1L,
                statusDetail = "Retrying..."
            ),
            format
        )
    }

    private fun publishToPublicMediaStorage(
        sourceFile: File,
        cleanTitle: String,
        isAudio: Boolean
    ): String {
        val ext = sourceFile.extension.ifBlank { if (isAudio) "mp3" else "mp4" }
        val mime = when (ext.lowercase()) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "webm" -> if (isAudio) "audio/webm" else "video/webm"
            else -> if (isAudio) "audio/*" else "video/mp4"
        }
        val finalName = "${cleanTitle}_${System.currentTimeMillis() % 10000}.$ext"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (isAudio) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relativePath = if (isAudio) {
                "${Environment.DIRECTORY_MUSIC}/${AppConstants.DOWNLOAD_FOLDER_NAME}"
            } else {
                "${Environment.DIRECTORY_MOVIES}/${AppConstants.DOWNLOAD_FOLDER_NAME}"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, finalName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(collection, values)
                ?: return copyToAppFallback(sourceFile, finalName)

            val outStream = context.contentResolver.openOutputStream(uri)
                ?: return copyToAppFallback(sourceFile, finalName)
            FileInputStream(sourceFile).use { input ->
                outStream.use { output ->
                    input.copyTo(output)
                }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            uri.toString()
        } else {
            val dir = UrlAndFileUtils.getPublicDownloadDir()
            val dest = File(dir, finalName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            }
            UrlAndFileUtils.scanMediaFile(context, dest)
            dest.absolutePath
        }
    }

    private fun copyToAppFallback(sourceFile: File, finalName: String): String {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val dest = File(dir, finalName)
        sourceFile.copyTo(dest, overwrite = true)
        return dest.absolutePath
    }

    private fun updateTask(taskId: String, transform: (DownloadItem) -> DownloadItem) {
        _downloads.update { list ->
            list.map { item -> if (item.id == taskId) transform(item) else item }
        }
    }

    private fun startForegroundServiceIfNeeded() {
        val intent = Intent(context, DownloadForegroundService::class.java)
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
