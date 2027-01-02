package com.msmmovin.tubemate.download

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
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
import com.msmmovin.tubemate.data.model.LowStorageBannerState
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
import kotlinx.coroutines.withContext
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
    private val pausedTaskIds = ConcurrentHashMap.newKeySet<String>()

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    private val _isQueuePaused = MutableStateFlow(false)
    val isQueuePaused: StateFlow<Boolean> = _isQueuePaused.asStateFlow()

    private val _lowStorageBanner = MutableStateFlow<LowStorageBannerState?>(null)
    val lowStorageBanner: StateFlow<LowStorageBannerState?> = _lowStorageBanner.asStateFlow()

    @Volatile
    private var pausedForOffline = false

    @Volatile
    private var pausedForLowStorage = false

    @Volatile
    private var systemStorageLow = false

    @Volatile
    private var cachedStorageLimitMb = 500

    init {
        registerNetworkRecoveryObserver()
        registerStorageBroadcastObserver()
        scope.launch {
            cachedStorageLimitMb = storageManager.getSettingsSnapshot().minFreeStorageMb
            val saved = storageManager.getSavedDownloadsSnapshot()
            val maxSeq = saved.maxOfOrNull { it.sequenceOrder } ?: 0L
            nextSequence.set(maxSeq + 1L)
            _downloads.value = saved
            if (saved.any { it.status == DownloadStatus.QUEUED }) {
                dispatchNextTasks()
            }
        }
    }

    private fun registerStorageBroadcastObserver() {
        runCatching {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_DEVICE_STORAGE_LOW)
                addAction(Intent.ACTION_DEVICE_STORAGE_OK)
            }
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    when (intent?.action) {
                        Intent.ACTION_DEVICE_STORAGE_LOW -> {
                            systemStorageLow = true
                            scope.launch {
                                val limitMb = storageManager.getSettingsSnapshot().minFreeStorageMb
                                cachedStorageLimitMb = limitMb
                                if (limitMb > 0) {
                                    val freeMb = UrlAndFileUtils.getAvailableStorageMb(context)
                                    pauseAllForLowStorage(freeMb, limitMb, interruptedTaskId = null)
                                }
                            }
                        }
                        Intent.ACTION_DEVICE_STORAGE_OK -> {
                            systemStorageLow = false
                            if (pausedForLowStorage) {
                                scope.launch {
                                    val limitMb = storageManager.getSettingsSnapshot().minFreeStorageMb
                                    val freeMb = UrlAndFileUtils.getAvailableStorageMb(context)
                                    if (limitMb <= 0 || freeMb >= limitMb) {
                                        clearLowStoragePauseAndResume()
                                    }
                                }
                            }
                        }
                    }
                }
            }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }

    private fun registerNetworkRecoveryObserver() {
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (pausedForOffline) {
                        pausedForOffline = false
                        _isQueuePaused.value = false
                        _downloads.update { list ->
                            list.map { item ->
                                if (item.status == DownloadStatus.QUEUED && "internet" in item.statusDetail.lowercase()) {
                                    item.copy(statusDetail = "Waiting in queue...")
                                } else {
                                    item
                                }
                            }
                        }
                        dispatchNextTasks()
                    }
                }
            })
        }
    }

    fun enqueueSingle(
        extraction: MediaExtractionResult,
        format: MediaFormatOption,
        startImmediately: Boolean = true,
        supportsResumeHint: Boolean = true,
        initialChannelsHint: Int = 1,
        wifiOnlyOverride: Boolean = false
    ): DownloadItem {
        val seq = nextSequence.getAndIncrement()
        val initialStatus = if (startImmediately) DownloadStatus.QUEUED else DownloadStatus.PAUSED
        val initialDetail = if (startImmediately) "Waiting in queue..." else "Added to queue (Paused)"
        val task = DownloadItem(
            id = UUID.randomUUID().toString(),
            title = extraction.title,
            sourceUrl = extraction.webpageUrl,
            formatLabel = format.label,
            extension = format.extension,
            platform = extraction.platform.displayName,
            thumbnailUrl = extraction.thumbnailUrl,
            isAudio = format.category == MediaCategory.AUDIO,
            status = initialStatus,
            statusDetail = initialDetail,
            totalBytes = format.estimatedSizeBytes ?: 0L,
            sequenceOrder = seq,
            playlistIndex = 0,
            playlistTotal = 0,
            formatSelector = format.ytDlpFormatSelector,
            audioQualityArg = format.audioQualityArg.orEmpty(),
            supportsResume = supportsResumeHint,
            activeChannels = initialChannelsHint.coerceAtLeast(1),
            wifiOnlyOverride = wifiOnlyOverride,
            refererUrl = format.directReferer.orEmpty(),
            userAgent = format.directUserAgent.orEmpty(),
            cookie = format.directCookie.orEmpty()
        )
        sessionFormats[task.id] = format
        if (!startImmediately) {
            pausedTaskIds.add(task.id)
        }
        _downloads.update { it + task }
        scope.launch { storageManager.saveDownloadRecords(_downloads.value) }
        if (startImmediately) {
            dispatchNextTasks()
        }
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
        pausedForOffline = false
        val next = !_isQueuePaused.value
        if (!next && pausedForLowStorage) {
            scope.launch {
                val limitMb = storageManager.getSettingsSnapshot().minFreeStorageMb
                cachedStorageLimitMb = limitMb
                val freeMb = UrlAndFileUtils.getAvailableStorageMb(context)
                if (limitMb > 0 && freeMb < limitMb) {
                    _lowStorageBanner.value = LowStorageBannerState(freeMb, limitMb)
                    return@launch
                }
                clearLowStoragePauseAndResume()
            }
            return
        }
        _isQueuePaused.value = next
        if (!next) {
            dispatchNextTasks()
        }
    }

    fun resumeCheckingStorage(onStillLow: ((freeMb: Long, thresholdMb: Int) -> Unit)? = null) {
        scope.launch {
            val limitMb = storageManager.getSettingsSnapshot().minFreeStorageMb
            cachedStorageLimitMb = limitMb
            val freeMb = UrlAndFileUtils.getAvailableStorageMb(context)
            if (limitMb > 0 && (systemStorageLow && freeMb < limitMb || freeMb < limitMb)) {
                _lowStorageBanner.value = LowStorageBannerState(freeMb, limitMb)
                withContext(Dispatchers.Main) {
                    onStillLow?.invoke(freeMb, limitMb)
                }
            } else {
                systemStorageLow = false
                clearLowStoragePauseAndResume()
            }
        }
    }

    fun recheckStorageIfPaused(onAutoResumed: ((freeMb: Long) -> Unit)? = null) {
        if (!pausedForLowStorage && _lowStorageBanner.value == null) return
        scope.launch {
            val limitMb = storageManager.getSettingsSnapshot().minFreeStorageMb
            cachedStorageLimitMb = limitMb
            val freeMb = UrlAndFileUtils.getAvailableStorageMb(context)
            if (limitMb <= 0 || freeMb >= limitMb) {
                systemStorageLow = false
                clearLowStoragePauseAndResume()
                withContext(Dispatchers.Main) {
                    onAutoResumed?.invoke(freeMb)
                }
            } else {
                _lowStorageBanner.value = LowStorageBannerState(freeMb = freeMb, thresholdMb = limitMb)
                val updatedDetail = "Paused • Low Storage ($freeMb MB left)"
                _downloads.update { list ->
                    list.map { item ->
                        if (item.status == DownloadStatus.QUEUED && "low storage" in item.statusDetail.lowercase()) {
                            item.copy(statusDetail = updatedDetail)
                        } else {
                            item
                        }
                    }
                }
            }
        }
    }

    private fun clearLowStoragePauseAndResume() {
        pausedForLowStorage = false
        _lowStorageBanner.value = null
        _isQueuePaused.value = false
        _downloads.update { list ->
            list.map { item ->
                if (item.status == DownloadStatus.QUEUED && "low storage" in item.statusDetail.lowercase()) {
                    item.copy(statusDetail = "Waiting in queue...")
                } else {
                    item
                }
            }
        }
        dispatchNextTasks()
    }

    fun resumeQueueIfIdle() {
        pausedForOffline = false
        if (pausedForLowStorage) {
            resumeCheckingStorage()
            return
        }
        if (_isQueuePaused.value) {
            _isQueuePaused.value = false
        }
        dispatchNextTasks()
    }

    fun notifySettingsChanged() {
        scope.launch {
            val settings = storageManager.getSettingsSnapshot()
            cachedStorageLimitMb = settings.minFreeStorageMb
            if (pausedForLowStorage) {
                val freeMb = UrlAndFileUtils.getAvailableStorageMb(context)
                if (settings.minFreeStorageMb <= 0 || freeMb >= settings.minFreeStorageMb) {
                    clearLowStoragePauseAndResume()
                    return@launch
                } else {
                    _lowStorageBanner.value = LowStorageBannerState(freeMb, settings.minFreeStorageMb)
                }
            }
            dispatchNextTasks()
        }
    }

    fun cancelAllPending() {
        scope.launch {
            _downloads.update { list ->
                list.map { item ->
                    if (item.status == DownloadStatus.QUEUED) {
                        sessionFormats.remove(item.id)
                        File(context.filesDir, "ytdl_staging/${item.id}").deleteRecursively()
                        item.copy(status = DownloadStatus.CANCELED, speedText = "", statusDetail = "Queue canceled")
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
                cachedStorageLimitMb = settings.minFreeStorageMb
                // Only active network downloads count against concurrency slots so slow FFmpeg merges never block downloads!
                var activeDownloading = _downloads.value.count {
                    it.status == DownloadStatus.EXTRACTING ||
                        it.status == DownloadStatus.DOWNLOADING
                }
                val mergingCount = _downloads.value.count { it.status == DownloadStatus.MERGING }
                val maxPendingMerges = maxOf(4, settings.maxConcurrentDownloads)

                // Strict FIFO ascending sequenceOrder guarantees tracks ALWAYS start in exact playlist series!
                val queuedInOrder = _downloads.value
                    .filter { it.status == DownloadStatus.QUEUED }
                    .sortedBy { it.sequenceOrder }

                if (queuedInOrder.isNotEmpty() && settings.minFreeStorageMb > 0) {
                    val freeMb = UrlAndFileUtils.getAvailableStorageMb(context)
                    if (systemStorageLow || freeMb < settings.minFreeStorageMb) {
                        pauseAllForLowStorage(freeMb, settings.minFreeStorageMb, interruptedTaskId = null)
                        return@withLock
                    }
                }

                if (queuedInOrder.isNotEmpty() && !UrlAndFileUtils.isNetworkConnected(context)) {
                    pauseAllForOffline(interruptedTaskId = null)
                    return@withLock
                }

                var index = 0
                while (activeDownloading < settings.maxConcurrentDownloads &&
                    mergingCount < maxPendingMerges &&
                    index < queuedInOrder.size
                ) {
                    val nextTask = queuedInOrder[index++]
                    pausedTaskIds.remove(nextTask.id)
                    updateTask(nextTask.id) {
                        it.copy(
                            status = DownloadStatus.EXTRACTING,
                            statusDetail = if (it.playlistIndex > 0) "Preparing #${it.playlistIndex}..." else "Preparing stream...",
                            speedText = "",
                            etaSeconds = -1L
                        )
                    }
                    activeDownloading++
                    startForegroundServiceIfNeeded()

                    val format = sessionFormats[nextTask.id] ?: rebuildFormatFromItem(nextTask)
                    scope.launch {
                        try {
                            runTask(
                                taskId = nextTask.id,
                                format = format,
                                wifiOnly = settings.wifiOnly,
                                fastFragments = settings.fastFragmentDownload,
                                directChannels = settings.directDownloadChannels
                            )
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
        fastFragments: Boolean,
        directChannels: Int
    ) {
        val current = _downloads.value.firstOrNull { it.id == taskId } ?: return
        if (current.status == DownloadStatus.CANCELED) return
        if (pausedTaskIds.contains(taskId) || current.status == DownloadStatus.PAUSED) {
            updateTask(taskId) { it.copy(status = DownloadStatus.PAUSED, speedText = "", statusDetail = "Paused") }
            storageManager.saveDownloadRecords(_downloads.value)
            return
        }

        if ((wifiOnly || current.wifiOnlyOverride) && !UrlAndFileUtils.isWifiConnected(context)) {
            updateTask(taskId) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    statusDetail = "Wi-Fi Only mode enabled — Connect Wi-Fi & tap Retry"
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
            val directStreamUrl = format.directVideoUrl ?: format.directAudioUrl
            val isHlsOrDash = directStreamUrl?.let { u ->
                val lu = u.lowercase()
                val lm = (format.directVideoMimeType ?: format.directAudioMimeType).orEmpty().lowercase()
                ".m3u8" in lu || ".mpd" in lu || "mpegurl" in lm || "dash+xml" in lm
            } == true

            val directFormat = when {
                isHlsOrDash -> null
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

                var directMaxProgress = current.progress
                var directMaxDownloaded = current.downloadedBytes
                var directMaxTotal = current.totalBytes
                var directDispatchedNextOnMerge = false

                producedFile = runCatching {
                    DirectMediaDownloader.download(
                        context = context,
                        format = directFormat,
                        stagingDir = stagingDir,
                        safeTitle = safeTitle,
                        requestedChannels = directChannels,
                        isCanceled = {
                            _downloads.value.firstOrNull { it.id == taskId }?.status == DownloadStatus.CANCELED
                        },
                        isPaused = {
                            pausedTaskIds.contains(taskId) ||
                                _downloads.value.firstOrNull { it.id == taskId }?.status == DownloadStatus.PAUSED
                        },
                        checkLowStorageMb = {
                            val limit = cachedStorageLimitMb
                            if (limit <= 0) null
                            else {
                                val free = UrlAndFileUtils.getAvailableStorageMb(context)
                                if (systemStorageLow || free < limit) free else null
                            }
                        },
                        onCapabilitiesDetected = { supportsResume, activeCh, detectedTotal ->
                            updateTask(taskId) {
                                it.copy(
                                    supportsResume = supportsResume,
                                    activeChannels = activeCh,
                                    totalBytes = if (detectedTotal > 0L) maxOf(it.totalBytes, detectedTotal) else it.totalBytes
                                )
                            }
                        }
                    ) { progress, doneBytes, totalBytes, speed, eta, stage ->
                        val isMerging = "Merging" in stage || "Converting" in stage
                        directMaxProgress = maxOf(directMaxProgress, progress).coerceIn(0.02f, 0.99f)
                        directMaxTotal = maxOf(directMaxTotal, totalBytes)
                        directMaxDownloaded = maxOf(directMaxDownloaded, doneBytes).let { d ->
                            if (directMaxTotal > 0L) d.coerceAtMost(directMaxTotal) else d
                        }
                        updateTask(taskId) {
                            if (it.status == DownloadStatus.CANCELED || pausedTaskIds.contains(taskId)) {
                                it
                            } else {
                                it.copy(
                                    status = if (isMerging) DownloadStatus.MERGING else DownloadStatus.DOWNLOADING,
                                    progress = directMaxProgress,
                                    etaSeconds = eta,
                                    downloadedBytes = directMaxDownloaded,
                                    totalBytes = directMaxTotal,
                                    speedText = if (isMerging) "" else speed,
                                    statusDetail = stage
                                )
                            }
                        }
                        if (isMerging && !directDispatchedNextOnMerge) {
                            directDispatchedNextOnMerge = true
                            dispatchNextTasks()
                        }
                    }
                }.onFailure { err ->
                    if (err is DirectMediaDownloader.LowStoragePauseException ||
                        err is DirectMediaDownloader.UserPausedException
                    ) {
                        throw err
                    }
                    // For explicit direct file URLs (ISO/ZIP/APK/MKV/MP4), fail immediately with exact HTTP/network message instead of falling back to yt-dlp
                    val isExplicitWebFile = format.id.startsWith("web_direct_") || format.id.startsWith("add_link_")
                    if (isExplicitWebFile && !isHlsOrDash) {
                        throw err
                    }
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
                val limitMb = cachedStorageLimitMb
                if (limitMb > 0) {
                    val freeMb = UrlAndFileUtils.getAvailableStorageMb(context)
                    if (systemStorageLow || freeMb < limitMb) {
                        throw DirectMediaDownloader.LowStoragePauseException(freeMb)
                    }
                }
                if (!UrlAndFileUtils.isNetworkConnected(context)) {
                    throw IllegalStateException("No internet connection")
                }
                if (!ytDlpEngine.ensureInitialized()) {
                    throw IllegalStateException("Failed to initialize yt-dlp runtime")
                }

                var streamPhase = 0 // 1 = primary/video stream, 2 = secondary audio stream
                var maxRawStream1Pct = 0f
                var stream1LockedBytes = 0L
                var monoProgress = 0f
                var monoDownloaded = 0L
                var monoTotal = 0L
                var lastYtDlpStorageCheckBytes = 0L
                var lastYtDlpEmitMs = 0L
                var ytDlpDispatchedNextOnMerge = false
                var interruptedForLowStorageMb: Long? = null
                val isSingleProgressive = current.isAudio ||
                    format.ytDlpFormatSelector.startsWith("best[") ||
                    "+" !in format.ytDlpFormatSelector

                try {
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

                        if ("[download] destination:" in lowerLine) {
                            if (streamPhase == 0) {
                                streamPhase = 1
                            } else if (streamPhase == 1 && !isSingleProgressive) {
                                streamPhase = 2
                                stream1LockedBytes = maxOf(monoTotal, monoDownloaded)
                            }
                        } else if (!isSingleProgressive && streamPhase <= 1 && maxRawStream1Pct >= 82f && progress in 0.1f..30f) {
                            streamPhase = 2
                            stream1LockedBytes = maxOf(monoTotal, monoDownloaded)
                        }

                        val hasRealDownloadProgress = progress > 0f || eta > 0L || "[download]" in lowerLine
                        val nowMs = System.currentTimeMillis()
                        if (!isMerging && hasRealDownloadProgress && nowMs - lastYtDlpEmitMs < 240L && progress < 99.5f) {
                            return@executeDownload
                        }
                        lastYtDlpEmitMs = nowMs
                        val metrics = if (hasRealDownloadProgress && !isMerging) {
                            parseYtDlpMetrics(line, progress, eta)
                        } else null

                        updateTask(taskId) {
                            if (it.status == DownloadStatus.CANCELED) {
                                it
                            } else if (isMerging) {
                                monoProgress = maxOf(monoProgress, 0.94f)
                                val finalBytes = maxOf(monoTotal, monoDownloaded)
                                monoTotal = finalBytes
                                monoDownloaded = finalBytes
                                it.copy(
                                    status = DownloadStatus.MERGING,
                                    progress = monoProgress,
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
                                if (streamPhase == 0) streamPhase = 1
                                val rawPct = progress.coerceIn(0f, 100f)
                                if (streamPhase == 1) {
                                    maxRawStream1Pct = maxOf(maxRawStream1Pct, rawPct)
                                }

                                val candidateProgress = if (progress > 0f && progress <= 100f) {
                                    when {
                                        isSingleProgressive -> (0.03f + (rawPct / 100f) * 0.95f)
                                        streamPhase == 1 -> (0.03f + (rawPct / 100f) * 0.75f)
                                        else -> (0.78f + (rawPct / 100f) * 0.14f)
                                    }
                                } else {
                                    monoProgress
                                }

                                val rawTotal = metrics?.totalBytes ?: 0L
                                val rawDone = metrics?.downloadedBytes ?: 0L
                                val candidateTotal = when {
                                    streamPhase == 2 && rawTotal > 0L -> stream1LockedBytes + rawTotal
                                    rawTotal > 0L -> rawTotal
                                    else -> monoTotal
                                }
                                val candidateDone = when {
                                    streamPhase == 2 -> stream1LockedBytes + rawDone
                                    rawDone > 0L -> rawDone
                                    candidateTotal > 0L -> (candidateTotal * (rawPct / 100f)).toLong()
                                    else -> monoDownloaded
                                }

                                // Strict monotonic lock: percentage & MB never bounce backwards
                                monoProgress = maxOf(monoProgress, candidateProgress).coerceIn(0.03f, 0.99f)
                                monoTotal = maxOf(monoTotal, candidateTotal)
                                monoDownloaded = maxOf(monoDownloaded, candidateDone).let { d ->
                                    if (monoTotal > 0L) d.coerceAtMost(monoTotal) else d
                                }

                                val activeLimit = cachedStorageLimitMb
                                if (activeLimit > 0 && monoDownloaded - lastYtDlpStorageCheckBytes >= 10L * 1024L * 1024L) {
                                    lastYtDlpStorageCheckBytes = monoDownloaded
                                    val freeMb = UrlAndFileUtils.getAvailableStorageMb(context)
                                    if (systemStorageLow || freeMb < activeLimit) {
                                        interruptedForLowStorageMb = freeMb
                                        ytDlpEngine.cancelDownload(taskId)
                                    }
                                }

                                val nextSpeed = metrics?.speedText?.takeIf { s -> s.isNotBlank() } ?: it.speedText
                                val nextEta = metrics?.etaSeconds?.takeIf { e -> e > 0L } ?: eta
                                it.copy(
                                    status = DownloadStatus.DOWNLOADING,
                                    progress = monoProgress,
                                    etaSeconds = nextEta,
                                    downloadedBytes = monoDownloaded,
                                    totalBytes = monoTotal,
                                    speedText = nextSpeed,
                                    statusDetail = "Downloading"
                                )
                            }
                        }
                        if (isMerging && !ytDlpDispatchedNextOnMerge) {
                            ytDlpDispatchedNextOnMerge = true
                            dispatchNextTasks()
                        }
                    }
                } catch (err: Throwable) {
                    interruptedForLowStorageMb?.let { throw DirectMediaDownloader.LowStoragePauseException(it) }
                    throw err
                }
                interruptedForLowStorageMb?.let { throw DirectMediaDownloader.LowStoragePauseException(it) }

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
            val userPausedErr = t is DirectMediaDownloader.UserPausedException ||
                t.cause is DirectMediaDownloader.UserPausedException ||
                pausedTaskIds.contains(taskId)
            if (userPausedErr) {
                updateTask(taskId) {
                    if (it.status == DownloadStatus.CANCELED) it
                    else it.copy(status = DownloadStatus.PAUSED, speedText = "", statusDetail = "Paused")
                }
                return
            }
            val lowStorageErr = t as? DirectMediaDownloader.LowStoragePauseException
                ?: (t.cause as? DirectMediaDownloader.LowStoragePauseException)
            if (lowStorageErr != null) {
                pauseAllForLowStorage(lowStorageErr.freeMb, cachedStorageLimitMb, interruptedTaskId = taskId)
                return
            }
            val wasCanceled = _downloads.value.firstOrNull { it.id == taskId }?.status == DownloadStatus.CANCELED
            val keepPartForRetry = !wasCanceled && (_downloads.value.firstOrNull { it.id == taskId }?.supportsResume == true)
            if (!keepPartForRetry) {
                stagingDir.deleteRecursively()
            }
            if (!wasCanceled) {
                if (!UrlAndFileUtils.isNetworkConnected(context)) {
                    pauseAllForOffline(interruptedTaskId = taskId)
                    return
                }
                val friendlyErr = formatFriendlyDownloadError(t, context)
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedText = "",
                        statusDetail = friendlyErr
                    )
                }
            }
        } finally {
            storageManager.saveDownloadRecords(_downloads.value)
        }
    }

    private fun pauseAllForOffline(interruptedTaskId: String?) {
        pausedForOffline = true
        _isQueuePaused.value = true
        _downloads.update { list ->
            list.map { item ->
                when {
                    item.id == interruptedTaskId -> item.copy(
                        status = DownloadStatus.QUEUED,
                        speedText = "",
                        etaSeconds = -1L,
                        statusDetail = "Waiting for internet..."
                    )
                    item.status == DownloadStatus.QUEUED -> item.copy(statusDetail = "Waiting for internet...")
                    else -> item
                }
            }
        }
    }

    private fun pauseAllForLowStorage(freeMb: Long, thresholdMb: Int, interruptedTaskId: String?) {
        pausedForLowStorage = true
        _isQueuePaused.value = true
        _lowStorageBanner.value = LowStorageBannerState(freeMb = freeMb, thresholdMb = thresholdMb)
        val pauseDetail = "Paused • Low Storage (${freeMb} MB left)"
        _downloads.update { list ->
            list.map { item ->
                when {
                    item.id == interruptedTaskId -> item.copy(
                        status = DownloadStatus.QUEUED,
                        speedText = "",
                        etaSeconds = -1L,
                        statusDetail = pauseDetail
                    )
                    item.status == DownloadStatus.QUEUED -> item.copy(statusDetail = pauseDetail)
                    else -> item
                }
            }
        }
        scope.launch { storageManager.saveDownloadRecords(_downloads.value) }
    }

    fun pauseTask(taskId: String) {
        val current = _downloads.value.firstOrNull { it.id == taskId } ?: return
        if (!current.supportsResume && current.status == DownloadStatus.DOWNLOADING) {
            // Non-resumable active downloads cannot pause mid-stream; caller confirms cancel or keeps running
            return
        }
        pausedTaskIds.add(taskId)
        updateTask(taskId) {
            it.copy(
                status = DownloadStatus.PAUSED,
                speedText = "",
                etaSeconds = -1L,
                statusDetail = "Paused"
            )
        }
        ytDlpEngine.cancelDownload(taskId)
        scope.launch {
            storageManager.saveDownloadRecords(_downloads.value)
            dispatchNextTasks()
        }
    }

    fun resumeTask(taskId: String) {
        val current = _downloads.value.firstOrNull { it.id == taskId } ?: return
        pausedTaskIds.remove(taskId)
        val format = sessionFormats[taskId] ?: rebuildFormatFromItem(current)
        sessionFormats[taskId] = format
        val resetZero = !current.supportsResume || current.downloadedBytes <= 0L
        updateTask(taskId) {
            it.copy(
                status = DownloadStatus.QUEUED,
                progress = if (resetZero) 0f else it.progress,
                downloadedBytes = if (resetZero) 0L else it.downloadedBytes,
                etaSeconds = -1L,
                speedText = "",
                statusDetail = if (!resetZero) "Resuming download..." else "Waiting in queue..."
            )
        }
        scope.launch {
            storageManager.saveDownloadRecords(_downloads.value)
            pausedForLowStorage = false
            _lowStorageBanner.value = null
            _isQueuePaused.value = false
            dispatchNextTasks()
        }
    }

    fun cancelTask(taskId: String) {
        pausedTaskIds.remove(taskId)
        sessionFormats.remove(taskId)
        updateTask(taskId) {
            it.copy(status = DownloadStatus.CANCELED, speedText = "", statusDetail = "Canceled")
        }
        ytDlpEngine.cancelDownload(taskId)
        File(context.filesDir, "ytdl_staging/$taskId").deleteRecursively()
        scope.launch {
            storageManager.saveDownloadRecords(_downloads.value)
            dispatchNextTasks()
        }
    }

    fun deleteTaskRecord(item: DownloadItem) {
        pausedTaskIds.remove(item.id)
        sessionFormats.remove(item.id)
        scope.launch {
            runCatching {
                File(context.filesDir, "ytdl_staging/${item.id}").deleteRecursively()
                if (item.filePath.startsWith("content://")) {
                    context.contentResolver.delete(Uri.parse(item.filePath), null, null)
                } else if (item.filePath.isNotBlank()) {
                    File(item.filePath).delete()
                }
            }
            _downloads.update { list -> list.filterNot { it.id == item.id } }
            storageManager.saveDownloadRecords(_downloads.value)
            recheckStorageIfPaused()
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
                pausedForLowStorage = false
                _lowStorageBanner.value = null
                _isQueuePaused.value = false
                dispatchNextTasks()
            }
        }
    }

    fun retryTask(item: DownloadItem) {
        pausedTaskIds.remove(item.id)
        val format = rebuildFormatFromItem(item)
        sessionFormats[item.id] = format
        val resetZero = !item.supportsResume || item.downloadedBytes <= 0L
        updateTask(item.id) {
            it.copy(
                status = DownloadStatus.QUEUED,
                progress = if (resetZero) 0f else it.progress,
                etaSeconds = -1L,
                downloadedBytes = if (resetZero) 0L else it.downloadedBytes,
                speedText = "",
                statusDetail = if (!resetZero) "Resuming download..." else "Waiting in queue..."
            )
        }
        scope.launch {
            storageManager.saveDownloadRecords(_downloads.value)
            pausedForLowStorage = false
            _lowStorageBanner.value = null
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
        val isDirectWebMedia = (item.platform == PlatformType.WEB.displayName || item.platform == "Direct") &&
            item.sourceUrl.startsWith("http")
        return MediaFormatOption(
            id = "fmt_${item.id}",
            label = item.formatLabel,
            subtitle = if (item.isAudio) "Audio" else "Video",
            category = if (item.isAudio) MediaCategory.AUDIO else MediaCategory.VIDEO,
            extension = item.extension,
            ytDlpFormatSelector = selector,
            audioExtractFormat = if (item.isAudio) item.extension else null,
            audioQualityArg = audioQuality,
            estimatedSizeBytes = item.totalBytes.takeIf { it > 0L },
            directVideoUrl = if (isDirectWebMedia && !item.isAudio) item.sourceUrl else null,
            directAudioUrl = if (isDirectWebMedia && item.isAudio) item.sourceUrl else null,
            directUserAgent = item.userAgent.takeIf { it.isNotBlank() },
            directReferer = item.refererUrl.takeIf { it.isNotBlank() },
            directCookie = item.cookie.takeIf { it.isNotBlank() }
        )
    }

    private fun publishToPublicMediaStorage(
        sourceFile: File,
        cleanTitle: String,
        isAudio: Boolean,
        playlistIndex: Int,
        playlistTotal: Int
    ): String {
        val ext = sourceFile.extension.ifBlank { if (isAudio) "mp3" else "mp4" }.lowercase()
        val videoExts = setOf("mp4", "webm", "mkv", "mov", "avi", "m4v", "3gp", "ts", "flv")
        val audioExts = setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav")
        val isActualAudio = isAudio || ext in audioExts
        val isActualVideo = !isActualAudio && ext in videoExts
        val mime = when (ext) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "aac" -> "audio/aac"
            "ogg" -> "audio/ogg"
            "opus" -> "audio/opus"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "webm" -> if (isActualAudio) "audio/webm" else "video/webm"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "3gp" -> "video/3gpp"
            "ts" -> "video/mp2t"
            "mp4", "m4v" -> "video/mp4"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "apk" -> "application/vnd.android.package-archive"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            else -> if (isActualAudio) "audio/*" else if (isActualVideo) "video/*" else "application/octet-stream"
        }

        val finalName = if (playlistIndex > 0) {
            val padWidth = maxOf(3, playlistTotal.toString().length)
            val prefix = playlistIndex.toString().padStart(padWidth, '0')
            "${prefix}_$cleanTitle.$ext"
        } else {
            "$cleanTitle.$ext"
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = when {
                isActualAudio -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                isActualVideo -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                else -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relativePath = when {
                isActualAudio -> "${Environment.DIRECTORY_MUSIC}/${AppConstants.DOWNLOAD_FOLDER_NAME}"
                isActualVideo -> "${Environment.DIRECTORY_MOVIES}/${AppConstants.DOWNLOAD_FOLDER_NAME}"
                else -> "${Environment.DIRECTORY_DOWNLOADS}/${AppConstants.DOWNLOAD_FOLDER_NAME}"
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

    private fun formatFriendlyDownloadError(t: Throwable, context: Context): String {
        if (!UrlAndFileUtils.isNetworkConnected(context)) {
            return "No internet connection — Turn on Data/Wi-Fi & tap Retry"
        }
        val combined = buildString {
            var cur: Throwable? = t
            var depth = 0
            while (cur != null && depth < 5) {
                cur.message?.let { append(it).append(' ') }
                append(cur.javaClass.simpleName).append(' ')
                cur = cur.cause
                depth++
            }
        }
        val lower = combined.lowercase()
        return when {
            "no address associated with hostname" in lower ||
                "unknownhostexception" in lower ||
                "unable to resolve host" in lower ||
                "unable to download api page" in lower ||
                "network is unreachable" in lower ||
                "failed to connect" in lower ||
                "connectexception" in lower ||
                "no internet connection" in lower ->
                "No internet connection — Check network & tap Retry"
            "timed out" in lower || "timeout" in lower || "connection reset" in lower || "broken pipe" in lower || "eof" in lower ->
                "Connection lost or timed out — Tap Retry"
            "http 403" in lower || "forbidden" in lower || "429" in lower || "too many requests" in lower ->
                "Stream blocked or expired — Tap Retry"
            "private video" in lower || "unavailable" in lower || "removed" in lower ->
                "This video is private or unavailable"
            "sign in" in lower || "age" in lower ->
                "Video requires YouTube login / age check"
            "wi-fi only" in lower ->
                "Wi-Fi Only mode enabled in Settings"
            else -> {
                ytDlpEngine.extractCleanError(t)
                    .replace(Regex("""\[[^\]]+\]\s*"""), "")
                    .replace(Regex("""^[A-Za-z0-9_-]{8,14}:\s*"""), "")
                    .substringBefore("(caused by")
                    .trim()
                    .take(85)
                    .ifBlank { "Download failed — Tap Retry" }
            }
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
