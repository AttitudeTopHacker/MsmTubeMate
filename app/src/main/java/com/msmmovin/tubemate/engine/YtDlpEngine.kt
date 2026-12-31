package com.msmmovin.tubemate.engine

import android.content.Context
import android.util.Log
import com.msmmovin.tubemate.data.local.LocalStorageManager
import com.msmmovin.tubemate.data.model.MediaCategory
import com.msmmovin.tubemate.data.model.MediaExtractionResult
import com.msmmovin.tubemate.data.model.MediaFormatOption
import com.msmmovin.tubemate.data.model.PlatformType
import com.msmmovin.tubemate.data.model.PlaylistEntryItem
import com.msmmovin.tubemate.data.model.SearchResultItem
import com.msmmovin.tubemate.util.UrlAndFileUtils
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class YtDlpEngine(
    private val context: Context,
    private val storageManager: LocalStorageManager
) {

    companion object {
        private const val TAG = "YtDlpEngine"
        private const val FALLBACK_PLAYER_ARGS = "youtube:player_client=android,tv"
    }

    private val initMutex = Mutex()
    private val updateMutex = Mutex()
    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _initError = MutableStateFlow<String?>(null)
    val initError: StateFlow<String?> = _initError.asStateFlow()

    @Volatile
    private var sessionAutoUpdated = false

    suspend fun ensureInitialized(): Boolean = withContext(Dispatchers.IO) {
        if (_isReady.value) return@withContext true
        initMutex.withLock {
            if (_isReady.value) return@withLock true
            try {
                YoutubeDL.getInstance().init(context)
                FFmpeg.getInstance().init(context)
                _isReady.value = true
                _initError.value = null
                true
            } catch (e: Throwable) {
                Log.e(TAG, "Failed to initialize yt-dlp/ffmpeg engine", e)
                _initError.value = e.message ?: "Engine initialization error"
                false
            }
        }
    }

    suspend fun autoUpdateIfStale() = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) return@withContext
        if (storageManager.shouldAutoUpdateEngine()) {
            updateEngineInternal()
        }
    }

    suspend fun getEngineVersion(): String = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) return@withContext "Initializing..."
        runCatching { YoutubeDL.getInstance().version(context) ?: "Installed" }
            .getOrElse { "Installed" }
    }

    suspend fun updateEngine(): Result<String> = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) return@withContext Result.failure(IllegalStateException("Engine not initialized"))
        updateEngineInternal()
    }

    private suspend fun updateEngineInternal(): Result<String> = updateMutex.withLock {
        val channels = listOf(YoutubeDL.UpdateChannel.STABLE, YoutubeDL.UpdateChannel.NIGHTLY)
        var lastError: Throwable? = null
        for (channel in channels) {
            val res = runCatching {
                val status = YoutubeDL.getInstance().updateYoutubeDL(context, channel)
                sessionAutoUpdated = true
                storageManager.markEngineUpdatedNow()
                val ver = YoutubeDL.getInstance().version(context) ?: "latest"
                when (status) {
                    YoutubeDL.UpdateStatus.DONE -> "yt-dlp updated to $ver"
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Already up to date ($ver)"
                    else -> "Engine synced ($ver)"
                }
            }
            if (res.isSuccess) return@withLock res
            lastError = res.exceptionOrNull()
            Log.w(TAG, "Update on $channel failed: ${lastError?.message}")
        }
        Result.failure(lastError ?: IllegalStateException("Engine update failed"))
    }

    private fun applyCommonOptions(
        request: YoutubeDLRequest,
        enableRemoteEjs: Boolean,
        playerClientArgs: String? = null
    ) {
        request.addOption("--no-warnings")
        request.addOption("--no-check-certificates")
        if (enableRemoteEjs) {
            val qjsFile = File(context.applicationInfo.nativeLibraryDir, "libqjs.so")
            if (qjsFile.exists()) {
                request.addOption("--js-runtimes", "quickjs:${qjsFile.absolutePath}")
                request.addOption("--remote-components", "ejs:github")
            }
        }
        if (!playerClientArgs.isNullOrBlank()) {
            request.addOption("--extractor-args", playerClientArgs)
        }
    }

    suspend fun searchYouTube(query: String, limit: Int = 15): Result<List<SearchResultItem>> =
        withContext(Dispatchers.IO) {
            // Primary: Fast pure Kotlin YouTube Web search (<0.5s)
            val directResults = YouTubeInnerTubeExtractor.searchVideos(query, limit)
            if (!directResults.isNullOrEmpty()) {
                return@withContext Result.success(directResults)
            }

            if (!ensureInitialized()) {
                return@withContext Result.failure(IllegalStateException(_initError.value ?: "Engine unavailable"))
            }
            runCatching {
                val request = YoutubeDLRequest("ytsearch$limit:$query").apply {
                    addOption("--dump-single-json")
                    addOption("--flat-playlist")
                    addOption("--ignore-errors")
                    applyCommonOptions(this, enableRemoteEjs = false)
                }
                val response = YoutubeDL.getInstance().execute(request)
                val jsonText = extractJsonPayload(response.out)
                val root = JSONObject(jsonText)
                val entries = root.optJSONArray("entries") ?: JSONArray()
                buildList {
                    for (i in 0 until entries.length()) {
                        val obj = entries.optJSONObject(i) ?: continue
                        val id = obj.optString("id")
                        val rawUrl = obj.optString("url").ifBlank { obj.optString("webpage_url") }
                        val webpageUrl = when {
                            rawUrl.startsWith("http") -> rawUrl
                            id.isNotBlank() -> UrlAndFileUtils.buildYouTubeWatchUrl(id)
                            else -> continue
                        }
                        val thumb = extractBestThumbnail(obj, id)
                        add(
                            SearchResultItem(
                                id = id.ifBlank { webpageUrl },
                                title = obj.optString("title", "Untitled Video"),
                                uploader = obj.optString("channel").ifBlank {
                                    obj.optString("uploader", "YouTube")
                                },
                                durationSeconds = obj.optLong("duration", 0L),
                                viewCount = obj.optLong("view_count", 0L),
                                thumbnailUrl = thumb,
                                webpageUrl = webpageUrl,
                                platform = PlatformType.YOUTUBE
                            )
                        )
                    }
                }
            }
        }

    suspend fun extractMedia(
        rawInput: String,
        forcePlaylist: Boolean = false,
        onStatus: ((String) -> Unit)? = null
    ): Result<MediaExtractionResult> = withContext(Dispatchers.IO) {
        val extractedUrl = UrlAndFileUtils.extractFirstUrl(rawInput) ?: rawInput.trim()
        val platform = PlatformType.detect(extractedUrl)

        val videoId = if (platform == PlatformType.YOUTUBE) {
            UrlAndFileUtils.extractYouTubeVideoId(extractedUrl)
        } else null
        val playlistId = if (platform == PlatformType.YOUTUBE) {
            UrlAndFileUtils.extractYouTubePlaylistId(extractedUrl)
        } else null

        val isPlaylistTarget = forcePlaylist ||
            (platform == PlatformType.YOUTUBE && UrlAndFileUtils.isPureYouTubePlaylistUrl(extractedUrl))

        val targetUrl = when {
            isPlaylistTarget && playlistId != null && videoId != null && playlistId.startsWith("RD", ignoreCase = true) ->
                "https://www.youtube.com/watch?v=$videoId&list=$playlistId"
            isPlaylistTarget && playlistId != null -> UrlAndFileUtils.buildYouTubePlaylistUrl(playlistId)
            videoId != null -> UrlAndFileUtils.buildYouTubeWatchUrl(videoId)
            else -> extractedUrl
        }

        val associatedPlaylistUrl = if (!isPlaylistTarget && playlistId != null && videoId != null) {
            "https://www.youtube.com/watch?v=$videoId&list=$playlistId"
        } else null

        // Primary for YouTube: Pure Kotlin InnerTube & Web JSON (<0.5s, immune to Python/JS issues)
        if (platform == PlatformType.YOUTUBE) {
            if (isPlaylistTarget && playlistId != null) {
                onStatus?.invoke("Loading playlist tracks...")
                val directPlaylist = YouTubeInnerTubeExtractor.extractPlaylist(
                    playlistId = playlistId,
                    seedVideoId = videoId,
                    onProgress = onStatus
                )
                if (directPlaylist != null) {
                    return@withContext Result.success(directPlaylist)
                }
            } else if (!isPlaylistTarget && videoId != null) {
                val directVideo = YouTubeInnerTubeExtractor.extractVideo(videoId, associatedPlaylistUrl)
                if (directVideo != null) {
                    return@withContext Result.success(directVideo)
                }
            }
        }

        if (!ensureInitialized()) {
            return@withContext Result.failure(IllegalStateException(_initError.value ?: "Engine unavailable"))
        }

        // Fallback via yt-dlp: Attempt 1 (native 0.18.1 defaults, no extra remote-components)
        var result = runYtDlpExtract(
            targetUrl = targetUrl,
            isPlaylistTarget = isPlaylistTarget,
            associatedPlaylistUrl = associatedPlaylistUrl,
            fallbackVideoId = videoId,
            enableRemoteEjs = false,
            playerClientArgs = null
        )

        // Attempt 2: Update yt-dlp binary and retry cleanly
        if (result.isFailure && !sessionAutoUpdated) {
            val updateRes = updateEngineInternal()
            if (updateRes.isSuccess) {
                result = runYtDlpExtract(
                    targetUrl = targetUrl,
                    isPlaylistTarget = isPlaylistTarget,
                    associatedPlaylistUrl = associatedPlaylistUrl,
                    fallbackVideoId = videoId,
                    enableRemoteEjs = false,
                    playerClientArgs = null
                )
            }
        }

        // Attempt 3: Explicit QuickJS + EJS + fallback YouTube client
        if (result.isFailure && platform == PlatformType.YOUTUBE) {
            val fallbackRes = runYtDlpExtract(
                targetUrl = targetUrl,
                isPlaylistTarget = isPlaylistTarget,
                associatedPlaylistUrl = associatedPlaylistUrl,
                fallbackVideoId = videoId,
                enableRemoteEjs = true,
                playerClientArgs = FALLBACK_PLAYER_ARGS
            )
            if (fallbackRes.isSuccess) {
                result = fallbackRes
            }
        }

        result.fold(
            onSuccess = { Result.success(it) },
            onFailure = { err ->
                Result.failure(IllegalStateException(extractCleanError(err)))
            }
        )
    }

    private fun runYtDlpExtract(
        targetUrl: String,
        isPlaylistTarget: Boolean,
        associatedPlaylistUrl: String?,
        fallbackVideoId: String?,
        enableRemoteEjs: Boolean,
        playerClientArgs: String?
    ): Result<MediaExtractionResult> = runCatching {
        val request = YoutubeDLRequest(targetUrl).apply {
            addOption("--dump-single-json")
            applyCommonOptions(this, enableRemoteEjs = enableRemoteEjs, playerClientArgs = playerClientArgs)
            if (isPlaylistTarget) {
                addOption("--yes-playlist")
                addOption("--flat-playlist")
                addOption("--playlist-items", "1-2000")
            } else {
                addOption("--no-playlist")
            }
        }

        val response = YoutubeDL.getInstance().execute(request)
        val jsonText = extractJsonPayload(response.out)
        val root = JSONObject(jsonText)
        val platform = PlatformType.detect(targetUrl)

        val entriesArr = root.optJSONArray("entries")
        if (isPlaylistTarget && entriesArr != null && entriesArr.length() > 0) {
            val entries = buildList {
                for (i in 0 until entriesArr.length()) {
                    val obj = entriesArr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val entryUrl = obj.optString("url").ifBlank { obj.optString("webpage_url") }
                    val resolvedUrl = when {
                        entryUrl.startsWith("http") -> entryUrl
                        id.isNotBlank() && platform == PlatformType.YOUTUBE -> UrlAndFileUtils.buildYouTubeWatchUrl(id)
                        else -> continue
                    }
                    add(
                        PlaylistEntryItem(
                            index = size + 1,
                            title = obj.optString("title", "Track ${size + 1}"),
                            url = resolvedUrl,
                            durationSeconds = obj.optLong("duration", 0L),
                            thumbnailUrl = extractBestThumbnail(obj, id)
                        )
                    )
                }
            }

            val playlistTitle = root.optString("title", "YouTube Playlist (${entries.size} videos)")
            val firstThumb = entries.firstOrNull()?.thumbnailUrl
                ?: extractBestThumbnail(root, root.optString("id"))

            MediaExtractionResult(
                title = playlistTitle,
                uploader = root.optString("uploader").ifBlank { root.optString("channel", platform.displayName) },
                durationSeconds = 0L,
                thumbnailUrl = firstThumb,
                webpageUrl = targetUrl,
                platform = platform,
                isPlaylist = true,
                playlistEntries = entries,
                audioFormats = buildDefaultAudioFormats(0L),
                videoFormats = buildPlaylistBatchVideoFormats()
            )
        } else {
            val duration = root.optLong("duration", 0L)
            val formatsArr = root.optJSONArray("formats")
            val parsedId = root.optString("id").ifBlank { fallbackVideoId.orEmpty() }
            val videoFormats = buildRealVideoFormatsFromJson(formatsArr, root, duration)
            MediaExtractionResult(
                title = root.optString("title", "Media Video"),
                uploader = root.optString("uploader").ifBlank {
                    root.optString("channel", platform.displayName)
                },
                durationSeconds = duration,
                thumbnailUrl = extractBestThumbnail(root, parsedId),
                webpageUrl = root.optString("webpage_url", targetUrl).ifBlank { targetUrl },
                platform = platform,
                isPlaylist = false,
                associatedPlaylistUrl = associatedPlaylistUrl,
                playlistEntries = emptyList(),
                audioFormats = buildDefaultAudioFormats(duration),
                videoFormats = videoFormats
            )
        }
    }

    fun executeDownload(
        url: String,
        outputTemplate: String,
        format: MediaFormatOption,
        processId: String,
        fastFragments: Boolean = true,
        onProgress: (Float, Long, String) -> Unit
    ) {
        fun buildRequest(
            selector: String,
            useFragments: Boolean,
            enableRemoteEjs: Boolean,
            playerClientArgs: String?
        ): YoutubeDLRequest = YoutubeDLRequest(url).apply {
            addOption("-o", outputTemplate)
            addOption("--no-playlist")
            addOption("--no-mtime")
            addOption("--no-part")
            addOption("--force-overwrites")
            addOption("--newline")
            applyCommonOptions(this, enableRemoteEjs = enableRemoteEjs, playerClientArgs = playerClientArgs)

            if (useFragments) {
                addOption("-N", "4")
            }

            if (format.category == MediaCategory.AUDIO) {
                addOption("-f", selector)
                addOption("-x")
                val audioFmt = format.audioExtractFormat ?: "mp3"
                addOption("--audio-format", audioFmt)
                if (!audioFmt.equals("m4a", ignoreCase = true)) {
                    format.audioQualityArg?.let { addOption("--audio-quality", it) }
                }
            } else {
                addOption("-f", selector)
                addOption("--merge-output-format", "mp4")
            }
        }

        try {
            YoutubeDL.getInstance().execute(
                buildRequest(format.ytDlpFormatSelector, fastFragments, enableRemoteEjs = false, null),
                processId,
                onProgress
            )
            return
        } catch (firstErr: Throwable) {
            Log.w(TAG, "Download attempt 1 failed: ${firstErr.message}")

            if (!sessionAutoUpdated) {
                val updated = runCatching {
                    YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
                    sessionAutoUpdated = true
                    true
                }.getOrElse {
                    runCatching {
                        YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.NIGHTLY)
                        sessionAutoUpdated = true
                        true
                    }.getOrDefault(false)
                }
                if (updated) {
                    runCatching {
                        YoutubeDL.getInstance().execute(
                            buildRequest(format.ytDlpFormatSelector, false, enableRemoteEjs = false, null),
                            processId,
                            onProgress
                        )
                        return
                    }
                }
            }

            val fallbackSelector = if (format.category == MediaCategory.AUDIO) {
                "bestaudio[ext=m4a]/bestaudio/best"
            } else {
                val resCap = YouTubeInnerTubeExtractor.parseResolutionBucket(format.label)
                if (resCap != null) {
                    "${format.ytDlpFormatSelector}/bestvideo[height<=$resCap]+bestaudio/best[height<=$resCap]/best"
                } else {
                    "bestvideo+bestaudio/best[ext=mp4]/best"
                }
            }

            val clientArgs = if (PlatformType.detect(url) == PlatformType.YOUTUBE) FALLBACK_PLAYER_ARGS else null
            try {
                YoutubeDL.getInstance().execute(
                    buildRequest(fallbackSelector, false, enableRemoteEjs = true, clientArgs),
                    processId,
                    onProgress
                )
                return
            } catch (finalErr: Throwable) {
                throw IllegalStateException(extractCleanError(finalErr), finalErr)
            }
        }
    }

    fun cancelDownload(processId: String): Boolean {
        return runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
            .getOrDefault(false)
    }

    fun extractCleanError(throwable: Throwable): String {
        val raw = throwable.message?.trim().orEmpty()
        if (raw.isBlank()) return throwable.javaClass.simpleName
        val lines = raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("WARNING:", ignoreCase = true) }
            .toList()
        val errorLine = lines.lastOrNull { "ERROR:" in it }?.substringAfter("ERROR:")?.trim()
        if (!errorLine.isNullOrBlank()) return errorLine.take(260)
        val joined = lines.takeLast(3).joinToString(" | ")
        return joined.ifBlank { raw }.take(260)
    }

    private fun extractJsonPayload(rawOut: String): String {
        return rawOut.lineSequence()
            .lastOrNull { it.trim().startsWith("{") }
            ?: rawOut.trim()
    }

    private fun extractBestThumbnail(obj: JSONObject, videoId: String): String {
        val direct = obj.optString("thumbnail")
        if (direct.startsWith("http")) return direct
        val arr = obj.optJSONArray("thumbnails")
        if (arr != null && arr.length() > 0) {
            for (i in arr.length() - 1 downTo 0) {
                val url = arr.optJSONObject(i)?.optString("url").orEmpty()
                if (url.startsWith("http")) return url
            }
        }
        if (videoId.length in 9..13) {
            return "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }
        return ""
    }

    private fun buildDefaultAudioFormats(durationSeconds: Long): List<MediaFormatOption> {
        fun estimateBytes(kbps: Int): Long? {
            if (durationSeconds <= 0L) return null
            return (durationSeconds * kbps * 1000L) / 8L
        }
        return listOf(
            MediaFormatOption(
                id = "m4a_128",
                label = "Fast M4A",
                subtitle = "Original AAC Audio",
                category = MediaCategory.AUDIO,
                extension = "m4a",
                ytDlpFormatSelector = "bestaudio[ext=m4a]/bestaudio/best",
                audioExtractFormat = "m4a",
                audioQualityArg = null,
                estimatedSizeBytes = estimateBytes(128),
                isPrimary = true
            ),
            MediaFormatOption(
                id = "mp3_128",
                label = "Classic MP3 (128K)",
                subtitle = "Audio Only MP3",
                category = MediaCategory.AUDIO,
                extension = "mp3",
                ytDlpFormatSelector = "bestaudio/best",
                audioExtractFormat = "mp3",
                audioQualityArg = "128K",
                estimatedSizeBytes = estimateBytes(128),
                isPrimary = true
            ),
            MediaFormatOption(
                id = "mp3_70",
                label = "Lite MP3 (70K)",
                subtitle = "Data Saver MP3",
                category = MediaCategory.AUDIO,
                extension = "mp3",
                ytDlpFormatSelector = "bestaudio/best",
                audioExtractFormat = "mp3",
                audioQualityArg = "64K",
                estimatedSizeBytes = estimateBytes(70),
                isPrimary = false
            ),
            MediaFormatOption(
                id = "mp3_160",
                label = "Balanced MP3 (160K)",
                subtitle = "Crisp MP3",
                category = MediaCategory.AUDIO,
                extension = "mp3",
                ytDlpFormatSelector = "bestaudio/best",
                audioExtractFormat = "mp3",
                audioQualityArg = "160K",
                estimatedSizeBytes = estimateBytes(160),
                isPrimary = false
            ),
            MediaFormatOption(
                id = "mp3_320",
                label = "Hi-Fi MP3 (320K)",
                subtitle = "Studio MP3",
                category = MediaCategory.AUDIO,
                extension = "mp3",
                ytDlpFormatSelector = "bestaudio/best",
                audioExtractFormat = "mp3",
                audioQualityArg = "320K",
                estimatedSizeBytes = estimateBytes(320),
                isPrimary = false
            )
        )
    }

    private fun buildPlaylistBatchVideoFormats(): List<MediaFormatOption> {
        return listOf(
            MediaFormatOption(
                id = "pl_360",
                label = "360p Fast",
                subtitle = "Up to 360p MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=360]+bestaudio[ext=m4a]/bestvideo[height<=360]+bestaudio/best[height<=360]/best",
                isPrimary = true
            ),
            MediaFormatOption(
                id = "pl_480",
                label = "480p",
                subtitle = "Up to 480p MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=480]+bestaudio[ext=m4a]/bestvideo[height<=480]+bestaudio/best[height<=480]/best",
                isPrimary = true
            ),
            MediaFormatOption(
                id = "pl_720",
                label = "720p HD",
                subtitle = "Up to 720p MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=720]+bestaudio[ext=m4a]/bestvideo[height<=720]+bestaudio/best[height<=720]/best",
                isPrimary = true
            ),
            MediaFormatOption(
                id = "pl_1080",
                label = "1080p Full HD",
                subtitle = "Up to 1080p MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=1080]+bestaudio[ext=m4a]/bestvideo[height<=1080]+bestaudio/best[height<=1080]/best",
                isPrimary = true
            ),
            MediaFormatOption(
                id = "pl_1440",
                label = "2K 1440p",
                subtitle = "Up to 2K MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=1440]+bestaudio[ext=m4a]/bestvideo[height<=1440]+bestaudio/best[height<=1440]/best",
                isPrimary = true
            ),
            MediaFormatOption(
                id = "pl_2160",
                label = "4K / Best",
                subtitle = "Top quality up to 4K",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=2160]+bestaudio[ext=m4a]/bestvideo[height<=2160]+bestaudio/best",
                isPrimary = true
            )
        )
    }

    private data class CandidateVideoStream(
        val formatId: String,
        val bucket: Int,
        val isPortrait: Boolean,
        val hasAudio: Boolean,
        val codecPriority: Int,
        val fps: Double,
        val tbr: Double,
        val estimatedBytes: Long
    )

    private fun buildRealVideoFormatsFromJson(
        formatsArr: JSONArray?,
        rootObj: JSONObject,
        durationSeconds: Long
    ): List<MediaFormatOption> {
        var bestAudioBytes = 0L
        val candidatesByBucket = mutableMapOf<Int, MutableList<CandidateVideoStream>>()

        if (formatsArr != null) {
            for (i in 0 until formatsArr.length()) {
                val f = formatsArr.optJSONObject(i) ?: continue
                val ext = f.optString("ext", "").lowercase()
                if (ext == "mhtml") continue

                val vcodec = f.optString("vcodec", "none")
                val acodec = f.optString("acodec", "none")
                val size = f.optLong("filesize", 0L).let {
                    if (it > 0L) it else f.optLong("filesize_approx", 0L)
                }

                if (vcodec == "none" && acodec != "none") {
                    if (size > bestAudioBytes) bestAudioBytes = size
                    continue
                }
                if (vcodec == "none") continue

                val formatId = f.optString("format_id", "").trim()
                if (formatId.isBlank()) continue

                val width = f.optInt("width", 0)
                val height = f.optInt("height", 0)
                val res = when {
                    width > 0 && height > 0 -> minOf(width, height)
                    height > 0 -> height
                    width > 0 -> width
                    else -> 0
                }
                if (res <= 0) continue

                val bucket = when {
                    res <= 160 -> 144
                    res <= 260 -> 240
                    res <= 380 -> 360
                    res <= 520 -> 480
                    res <= 760 -> 720
                    res <= 1120 -> 1080
                    res <= 1500 -> 1440
                    else -> 2160
                }

                val hasAudio = acodec != "none"
                val combinedBytes = when {
                    size > 0L && !hasAudio -> size + bestAudioBytes
                    size > 0L -> size
                    else -> 0L
                }

                val vcodecLower = vcodec.lowercase()
                val codecScore = when {
                    "avc1" in vcodecLower || "h264" in vcodecLower -> 4
                    "vp9" in vcodecLower || "vp09" in vcodecLower -> 3
                    "hev1" in vcodecLower || "hvc1" in vcodecLower -> 2
                    "av01" in vcodecLower -> 1
                    ext == "mp4" -> 3
                    else -> 2
                }

                candidatesByBucket.getOrPut(bucket) { mutableListOf() }.add(
                    CandidateVideoStream(
                        formatId = formatId,
                        bucket = bucket,
                        isPortrait = height > width && width > 0,
                        hasAudio = hasAudio,
                        codecPriority = codecScore,
                        fps = f.optDouble("fps", 30.0),
                        tbr = f.optDouble("tbr", 0.0),
                        estimatedBytes = combinedBytes
                    )
                )
            }
        }

        if (candidatesByBucket.isEmpty()) {
            val width = rootObj.optInt("width", 0)
            val height = rootObj.optInt("height", 0)
            val singleRes = when {
                width > 0 && height > 0 -> minOf(width, height)
                height > 0 -> height
                else -> 0
            }
            val label = if (singleRes > 0) "${singleRes}p MP4" else "Original Quality"
            return listOf(
                MediaFormatOption(
                    id = "vid_original",
                    label = label,
                    subtitle = "Real Source MP4",
                    category = MediaCategory.VIDEO,
                    extension = "mp4",
                    ytDlpFormatSelector = "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best",
                    estimatedSizeBytes = rootObj.optLong("filesize", 0L).takeIf { it > 0L },
                    isPrimary = true
                )
            )
        }

        val orderedBuckets = candidatesByBucket.keys.sorted()
        return orderedBuckets.map { bucket ->
            val streams = candidatesByBucket.getValue(bucket)
            val best = streams.maxWithOrNull(
                compareBy<CandidateVideoStream>(
                    { it.codecPriority },
                    { it.hasAudio && bucket <= 480 },
                    { it.fps >= 50.0 },
                    { it.estimatedBytes > 0L },
                    { it.tbr }
                )
            )!!

            val label = when (bucket) {
                144 -> "144p"
                240 -> "240p"
                360 -> "360p"
                480 -> "480p"
                720 -> "720p HD"
                1080 -> "1080p Full HD"
                1440 -> "2K 1440p"
                else -> "4K 2160p"
            }
            val fpsTag = if (best.fps >= 50.0) "60fps MP4" else "Video MP4"

            val dimFilter = if (best.isPortrait) "width<=$bucket" else "height<=$bucket"
            val selector = if (best.hasAudio) {
                "${best.formatId}/best[ext=mp4][$dimFilter]/best[$dimFilter]/best"
            } else {
                "${best.formatId}+bestaudio[ext=m4a]/${best.formatId}+bestaudio/bestvideo[$dimFilter]+bestaudio/best"
            }

            val estBytes = if (best.estimatedBytes > 0L) {
                best.estimatedBytes
            } else if (durationSeconds > 0L) {
                val kbps = when (bucket) {
                    2160 -> 14000L
                    1440 -> 8000L
                    1080 -> 3800L
                    720 -> 2000L
                    480 -> 950L
                    360 -> 550L
                    240 -> 320L
                    else -> 180L
                }
                (durationSeconds * kbps * 1000L) / 8L
            } else null

            MediaFormatOption(
                id = "vid_$bucket",
                label = label,
                subtitle = fpsTag,
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = selector,
                estimatedSizeBytes = estBytes,
                isPrimary = true
            )
        }
    }
}
