package com.msmmovin.tubemate.download

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class DownloadCoordinator(
    private val context: Context,
    private val storageManager: LocalStorageManager,
    private val ytDlpEngine: YtDlpEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dispatchMutex = Mutex()
    private val nextSequence = AtomicLong(1L)
    private val sessionFormats = ConcurrentHashMap<String, MediaFormatOption>()

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    private val _isQueuePaused = MutableStateFlow(false)
    val isQueuePaused: StateFlow<Boolean> = _isQueuePaused.asStateFlow()

    init {
        scope.launch {
            val saved = storageManager.getSavedDownloadsSnapshot()
            val maxSeq = saved.maxOfOrNull { it.sequenceOrder } ?: 0L
            nextSequence.set(maxSeq + 1L)
            _downloads.value = saved
            if (saved.any { it.status == DownloadStatus.QUEUED }) {
                dispatchNextTasks()
            }
        }
    }

    fun enqueueSingle(
        extraction: MediaExtractionResult,
        format: MediaFormatOption
    ): DownloadItem {
        val seq = nextSequence.getAndIncrement()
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
            statusDetail = "Waiting in queue...",
            sequenceOrder = seq,
            playlistIndex = 0,
            playlistTotal = 0,
            formatSelector = format.ytDlpFormatSelector,
            audioQualityArg = format.audioQualityArg.orEmpty()
        )
        sessionFormats[task.id] = format
        _downloads.update { it + task }
        scope.launch { storageManager.saveDownloadRecords(_downloads.value) }
        dispatchNextTasks()
        return task
    }

    fun enqueuePlaylistBatch(
        entries: List<PlaylistEntryItem>,
        format: MediaFormatOption,
        platform: PlatformType
    ) {
        if (entries.isEmpty()) return
        val orderedEntries = entries.sortedBy { it.index }
        val totalCount = maxOf(orderedEntries.maxOfOrNull { it.index } ?: 0, orderedEntries.size)
        val tasks = orderedEntries.map { entry ->
            val seq = nextSequence.getAndIncrement()
            val task = DownloadItem(
                id = UUID.randomUUID().toString(),
                title = entry.title,
                sourceUrl = entry.url,
                formatLabel = format.label,
                extension = format.extension.ifBlank { "auto" },
                platform = platform.displayName,
                thumbnailUrl = entry.thumbnailUrl,
                isAudio = format.category == MediaCategory.AUDIO,
                status = DownloadStatus.QUEUED,
                statusDetail = "Series #${entry.index} in queue",
                sequenceOrder = seq,
                playlistIndex = entry.index,
                playlistTotal = totalCount,
                formatSelector = format.ytDlpFormatSelector,
                audioQualityArg = format.audioQualityArg.orEmpty()
            )
            sessionFormats[task.id] = format
            task
        }
        _downloads.update { it + tasks }
        scope.launch { storageManager.saveDownloadRecords(_downloads.value) }
        dispatchNextTasks()
    }

    fun toggleQueuePaused() {
        val next = !_isQueuePaused.value
        _isQueuePaused.value = next
        if (!next) {
            dispatchNextTasks()
        }
    }

    fun resumeQueueIfIdle() {
        if (_isQueuePaused.value) {
            _isQueuePaused.value = false
        }
        dispatchNextTasks()
    }

    fun notifySettingsChanged() {
        dispatchNextTasks()
    }

    fun cancelAllPending() {
        scope.launch {
            _downloads.update { list ->
                list.map { item ->
                    if (item.status == DownloadStatus.QUEUED) {
                        sessionFormats.remove(item.id)
                        item.copy(status = DownloadStatus.CANCELED, statusDetail = "Queue canceled")
                    } else {
                        item
                    }
                }
            }
            storageManager.saveDownloadRecords(_downloads.value)
        }
    }

    private fun dispatchNextTasks() {
        scope.launch {
            dispatchMutex.withLock {
                if (_isQueuePaused.value) return@withLock

                val settings = storageManager.getSettingsSnapshot()
                var running = _downloads.value.count {
                    it.status == DownloadStatus.EXTRACTING ||
                        it.status == DownloadStatus.DOWNLOADING ||
                        it.status == DownloadStatus.MERGING
                }

                // Strict FIFO ascending sequenceOrder guarantees tracks ALWAYS start in exact playlist series!
                val queuedInOrder = _downloads.value
                    .filter { it.status == DownloadStatus.QUEUED }
                    .sortedBy { it.sequenceOrder }

                var index = 0
                while (running < settings.maxConcurrentDownloads && index < queuedInOrder.size) {
                    val nextTask = queuedInOrder[index++]
                    updateTask(nextTask.id) {
                        it.copy(
                            status = DownloadStatus.EXTRACTING,
                            statusDetail = if (it.playlistIndex > 0) "Preparing #${it.playlistIndex}..." else "Preparing stream...",
                            progress = 0f,
                            downloadedBytes = 0L,
                            totalBytes = 0L,
                            speedText = "",
                            etaSeconds = -1L
                        )
                    }
                    running++
                    startForegroundServiceIfNeeded()

                    val format = sessionFormats[nextTask.id] ?: rebuildFormatFromItem(nextTask)
                    scope.launch {
                        try {
                            runTask(nextTask.id, format, settings.wifiOnly, settings.fastFragmentDownload)
                        } finally {
                            sessionFormats.remove(nextTask.id)
                            dispatchNextTasks()
                        }
                    }
                }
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

        try {
            val isYouTube = PlatformType.detect(current.sourceUrl) == PlatformType.YOUTUBE
            val directFormat = when {
                !format.directVideoUrl.isNullOrBlank() || !format.directAudioUrl.isNullOrBlank() -> format
                isYouTube -> YouTubeInnerTubeExtractor.resolveMatchingFormatForDownload(current.sourceUrl, format)
                else -> null
            }

            var producedFile: File? = null
            if (directFormat != null) {
                val requestedRes = YouTubeInnerTubeExtractor.parseResolutionBucket(format.label)
                val actualRes = YouTubeInnerTubeExtractor.parseResolutionBucket(directFormat.label)
                val resolvedLabel = when {
                    current.isAudio -> directFormat.label
                    requestedRes != null && actualRes != null && actualRes < requestedRes ->
                        "${directFormat.label} (Max)"
                    else -> directFormat.label
                }
                if (resolvedLabel != current.formatLabel) {
                    updateTask(taskId) { it.copy(formatLabel = resolvedLabel) }
                }

                producedFile = runCatching {
                    DirectMediaDownloader.download(
                        context = context,
                        format = directFormat,
                        stagingDir = stagingDir,
                        safeTitle = safeTitle,
                        isCanceled = {
                            _downloads.value.firstOrNull { it.id == taskId }?.status == DownloadStatus.CANCELED
                        }
                    ) { progress, doneBytes, totalBytes, speed, eta, stage ->
                        val isMerging = "Merging" in stage || "Converting" in stage
                        updateTask(taskId) {
                            if (it.status == DownloadStatus.CANCELED) {
                                it
                            } else {
                                it.copy(
                                    status = if (isMerging) DownloadStatus.MERGING else DownloadStatus.DOWNLOADING,
                                    progress = progress.coerceIn(0.03f, 0.99f),
                                    etaSeconds = eta,
                                    downloadedBytes = doneBytes,
                                    totalBytes = totalBytes,
                                    speedText = if (isMerging) "" else speed,
                                    statusDetail = stage
                                )
                            }
                        }
                    }
                }.onFailure { err ->
                    Log.w("DownloadCoordinator", "Direct download fallback for ${current.title}: ${err.message}")
                }.getOrNull()

                if (producedFile == null) {
                    updateTask(taskId) {
                        if (it.status == DownloadStatus.CANCELED) it
                        else it.copy(
                            formatLabel = format.label,
                            status = DownloadStatus.EXTRACTING,
                            etaSeconds = -1L,
                            downloadedBytes = 0L,
                            totalBytes = 0L,
                            speedText = "",
                            statusDetail = "Preparing stream..."
                        )
                    }
                }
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
                    val lowerLine = line.lowercase()
                    val isMerging = "ffmpeg" in lowerLine ||
                        "merging" in lowerLine ||
                        "merger" in lowerLine ||
                        "fixup" in lowerLine ||
                        "extractaudio" in lowerLine ||
                        "postprocess" in lowerLine
                    val hasRealDownloadProgress = progress > 0f || eta > 0L || "[download]" in lowerLine
                    val metrics = if (hasRealDownloadProgress && !isMerging) {
                        parseYtDlpMetrics(line, progress, eta)
                    } else null

                    updateTask(taskId) {
                        if (it.status == DownloadStatus.CANCELED) {
                            it
                        } else if (isMerging) {
                            val finalBytes = it.totalBytes.takeIf { b -> b > 0L } ?: it.downloadedBytes
                            it.copy(
                                status = DownloadStatus.MERGING,
                                progress = maxOf(it.progress, 0.94f),
                                etaSeconds = -1L,
                                downloadedBytes = finalBytes,
                                totalBytes = finalBytes,
                                speedText = "",
                                statusDetail = if (current.isAudio) "Converting audio..." else "Merging Video & Audio..."
                            )
                        } else if (!hasRealDownloadProgress) {
                            val prepLabel = when {
                                "info" in lowerLine || "format" in lowerLine -> "Selecting best quality..."
                                current.isAudio -> "Preparing audio..."
                                else -> "Preparing video..."
                            }
                            it.copy(
                                status = DownloadStatus.EXTRACTING,
                                etaSeconds = -1L,
                                speedText = "",
                                statusDetail = prepLabel
                            )
                        } else {
                            val nextProgress = if (progress > 0f && progress <= 100f) {
                                (progress / 100f).coerceIn(0.03f, 0.99f)
                            } else {
                                it.progress
                            }
                            val nextTotal = metrics?.totalBytes?.takeIf { b -> b > 0L } ?: it.totalBytes
                            val nextDone = metrics?.downloadedBytes?.takeIf { b -> b > 0L }
                                ?: if (nextTotal > 0L) (nextTotal * nextProgress).toLong() else it.downloadedBytes
                            val nextSpeed = metrics?.speedText?.takeIf { s -> s.isNotBlank() } ?: it.speedText
                            val nextEta = metrics?.etaSeconds?.takeIf { e -> e > 0L } ?: eta
                            it.copy(
                                status = DownloadStatus.DOWNLOADING,
                                progress = nextProgress,
                                etaSeconds = nextEta,
                                downloadedBytes = nextDone,
                                totalBytes = nextTotal,
                                speedText = nextSpeed,
                                statusDetail = "Downloading"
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
            val publishedLocation = publishToPublicMediaStorage(
                sourceFile = producedFile,
                cleanTitle = safeTitle,
                isAudio = current.isAudio,
                playlistIndex = current.playlistIndex,
                playlistTotal = current.playlistTotal
            )
            stagingDir.deleteRecursively()

            updateTask(taskId) {
                it.copy(
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    etaSeconds = 0L,
                    filePath = publishedLocation,
                    extension = producedFile.extension.ifBlank {
                        format.extension.takeIf { ext -> ext.isNotBlank() && !ext.equals("auto", ignoreCase = true) } ?: "mp4"
                    },
                    fileSizeBytes = fileSize,
                    statusDetail = "Saved"
                )
            }
        } catch (t: Throwable) {
            stagingDir.deleteRecursively()
            val wasCanceled = _downloads.value.firstOrNull { it.id == taskId }?.status == DownloadStatus.CANCELED
            if (!wasCanceled) {
                val rawErr = ytDlpEngine.extractCleanError(t)
                    .replace(Regex("""\[[^\]]+\]\s*"""), "")
                    .trim()
                    .ifBlank { "Download failed, tap Retry" }
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedText = "",
                        statusDetail = rawErr
                    )
                }
            }
        } finally {
            storageManager.saveDownloadRecords(_downloads.value)
        }
    }

    fun cancelTask(taskId: String) {
        sessionFormats.remove(taskId)
        updateTask(taskId) {
            it.copy(status = DownloadStatus.CANCELED, statusDetail = "Canceled")
        }
        ytDlpEngine.cancelDownload(taskId)
        scope.launch {
            storageManager.saveDownloadRecords(_downloads.value)
            dispatchNextTasks()
        }
    }

    fun deleteTaskRecord(item: DownloadItem) {
        sessionFormats.remove(item.id)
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

    fun retryAllFailed() {
        scope.launch {
            var count = 0
            _downloads.update { list ->
                list.map { item ->
                    if (item.status == DownloadStatus.FAILED || item.status == DownloadStatus.CANCELED) {
                        count++
                        sessionFormats[item.id] = rebuildFormatFromItem(item)
                        item.copy(
                            status = DownloadStatus.QUEUED,
                            progress = 0f,
                            etaSeconds = -1L,
                            downloadedBytes = 0L,
                            totalBytes = 0L,
                            speedText = "",
                            statusDetail = "Waiting in queue..."
                        )
                    } else {
                        item
                    }
                }
            }
            if (count > 0) {
                storageManager.saveDownloadRecords(_downloads.value)
                _isQueuePaused.value = false
                dispatchNextTasks()
            }
        }
    }

    fun retryTask(item: DownloadItem) {
        val format = rebuildFormatFromItem(item)
        sessionFormats[item.id] = format
        updateTask(item.id) {
            it.copy(
                status = DownloadStatus.QUEUED,
                progress = 0f,
                etaSeconds = -1L,
                downloadedBytes = 0L,
                totalBytes = 0L,
                speedText = "",
                statusDetail = "Waiting in queue..."
            )
        }
        scope.launch {
            storageManager.saveDownloadRecords(_downloads.value)
            _isQueuePaused.value = false
            dispatchNextTasks()
        }
    }

    private fun rebuildFormatFromItem(item: DownloadItem): MediaFormatOption {
        val selector = item.formatSelector.takeIf { it.isNotBlank() } ?: if (item.isAudio) {
            if (item.extension.equals("m4a", ignoreCase = true)) {
                "bestaudio[ext=m4a]/bestaudio/best"
            } else {
                "bestaudio/best"
            }
        } else {
            val resCap = YouTubeInnerTubeExtractor.parseResolutionBucket(item.formatLabel)
            if (resCap != null) {
                "bestvideo[height<=$resCap]+bestaudio[ext=m4a]/bestvideo[height<=$resCap]+bestaudio/best[height<=$resCap]/best"
            } else {
                "bestvideo+bestaudio[ext=m4a]/bestvideo+bestaudio/best"
            }
        }
        val audioQuality = item.audioQualityArg.takeIf { it.isNotBlank() }
            ?: if (item.isAudio && !item.extension.equals("m4a", ignoreCase = true)) "128K" else null
        return MediaFormatOption(
            id = "fmt_${item.id}",
            label = item.formatLabel,
            subtitle = if (item.isAudio) "Audio" else "Video",
            category = if (item.isAudio) MediaCategory.AUDIO else MediaCategory.VIDEO,
            extension = item.extension,
            ytDlpFormatSelector = selector,
            audioExtractFormat = if (item.isAudio) item.extension else null,
            audioQualityArg = audioQuality
        )
    }

    private fun publishToPublicMediaStorage(
        sourceFile: File,
        cleanTitle: String,
        isAudio: Boolean,
        playlistIndex: Int,
        playlistTotal: Int
    ): String {
        val ext = sourceFile.extension.ifBlank { if (isAudio) "mp3" else "mp4" }
        val mime = when (ext.lowercase()) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "webm" -> if (isAudio) "audio/webm" else "video/webm"
            else -> if (isAudio) "audio/*" else "video/mp4"
        }

        // Preserve deterministic alphabetical series ordering in phone Gallery/File Manager for playlists!
        val finalName = if (playlistIndex > 0) {
            val padWidth = maxOf(3, playlistTotal.toString().length)
            val prefix = playlistIndex.toString().padStart(padWidth, '0')
            "${prefix}_$cleanTitle.$ext"
        } else {
            "${cleanTitle}_${System.currentTimeMillis() % 10000}.$ext"
        }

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
            var dest = File(dir, finalName)
            if (dest.exists()) {
                dest = File(dir, "${dest.nameWithoutExtension}_${System.currentTimeMillis() % 1000}.$ext")
            }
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

    private data class YtDlpMetrics(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedText: String,
        val etaSeconds: Long
    )

    private fun parseYtDlpMetrics(line: String, progressPct: Float, rawEta: Long): YtDlpMetrics {
        fun unitToBytes(numStr: String?, unitStr: String?): Long {
            val v = numStr?.toDoubleOrNull() ?: return 0L
            return when (unitStr?.lowercase()) {
                "kib", "kb" -> (v * 1024.0).toLong()
                "mib", "mb" -> (v * 1024.0 * 1024.0).toLong()
                "gib", "gb" -> (v * 1024.0 * 1024.0 * 1024.0).toLong()
                "b" -> v.toLong()
                else -> 0L
            }
        }

        val sizeMatch = Regex("""\bof\s+~?\s*([0-9]+(?:\.[0-9]+)?)\s*(KiB|MiB|GiB|KB|MB|GB|B)\b""", RegexOption.IGNORE_CASE)
            .find(line)
        val totalBytes = unitToBytes(sizeMatch?.groupValues?.getOrNull(1), sizeMatch?.groupValues?.getOrNull(2))
        val downloadedBytes = if (totalBytes > 0L && progressPct > 0f) {
            (totalBytes * (progressPct / 100f)).toLong().coerceIn(0L, totalBytes)
        } else 0L

        val speedMatch = Regex("""\bat\s+([0-9]+(?:\.[0-9]+)?)\s*(KiB|MiB|GiB|KB|MB|GB|B)/s\b""", RegexOption.IGNORE_CASE)
            .find(line)
        val speedBytes = unitToBytes(speedMatch?.groupValues?.getOrNull(1), speedMatch?.groupValues?.getOrNull(2))
        val speedText = when {
            speedBytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB/s", speedBytes / (1024.0 * 1024.0))
            speedBytes > 0L -> String.format(java.util.Locale.US, "%.0f KB/s", maxOf(1.0, speedBytes / 1024.0))
            else -> ""
        }

        var parsedEta = rawEta
        if (parsedEta <= 0L) {
            val etaMatch = Regex("""\bETA\s+(?:(\d+):)?(\d+):(\d+)\b""").find(line)
            if (etaMatch != null) {
                val h = etaMatch.groupValues[1].toLongOrNull() ?: 0L
                val m = etaMatch.groupValues[2].toLongOrNull() ?: 0L
                val s = etaMatch.groupValues[3].toLongOrNull() ?: 0L
                parsedEta = h * 3600L + m * 60L + s
            }
        }

        return YtDlpMetrics(
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            speedText = speedText,
            etaSeconds = parsedEta
        )
    }
}
