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
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class YtDlpEngine(
    private val context: Context,
    private val storageManager: LocalStorageManager
) {

    companion object {
        private const val TAG = "YtDlpEngine"
    }

    private val initMutex = Mutex()
    private val updateMutex = Mutex()
    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _initError = MutableStateFlow<String?>(null)
    val initError: StateFlow<String?> = _initError.asStateFlow()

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
        runCatching {
            val status = YoutubeDL.getInstance().updateYoutubeDL(
                context,
                YoutubeDL.UpdateChannel.STABLE
            )
            sessionAutoUpdated = true
            storageManager.markEngineUpdatedNow()
            val ver = YoutubeDL.getInstance().version(context) ?: "latest"
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> "yt-dlp updated to $ver"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Already up to date ($ver)"
                else -> "Engine synced ($ver)"
            }
        }.onFailure { err ->
            Log.w(TAG, "Auto-update yt-dlp failed: ${err.message}")
        }
    }

    suspend fun searchYouTube(query: String, limit: Int = 15): Result<List<SearchResultItem>> =
        withContext(Dispatchers.IO) {
            if (!ensureInitialized()) {
                return@withContext Result.failure(IllegalStateException(_initError.value ?: "Engine unavailable"))
            }
            runCatching {
                val request = YoutubeDLRequest("ytsearch$limit:$query").apply {
                    addOption("--dump-single-json")
                    addOption("--flat-playlist")
                    addOption("--no-warnings")
                    addOption("--ignore-errors")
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
        forcePlaylist: Boolean = false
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
            isPlaylistTarget && playlistId != null -> UrlAndFileUtils.buildYouTubePlaylistUrl(playlistId)
            videoId != null -> UrlAndFileUtils.buildYouTubeWatchUrl(videoId)
            else -> extractedUrl
        }

        val associatedPlaylistUrl = if (!isPlaylistTarget && playlistId != null && videoId != null) {
            UrlAndFileUtils.buildYouTubePlaylistUrl(playlistId)
        } else null

        // Fast YouTube oEmbed lookup (~300ms) ensures real title & thumbnail even if yt-dlp needs fallback
        val oEmbedMeta = if (!isPlaylistTarget && platform == PlatformType.YOUTUBE) {
            fetchYouTubeOEmbed(targetUrl)
        } else null

        if (!ensureInitialized()) {
            if (oEmbedMeta != null) {
                return@withContext Result.success(
                    buildFallbackYouTubeResult(targetUrl, videoId, oEmbedMeta, associatedPlaylistUrl)
                )
            }
            return@withContext Result.failure(IllegalStateException(_initError.value ?: "Engine unavailable"))
        }

        // Attempt 1: Full yt-dlp extraction
        var ytdlpResult = runYtDlpExtract(targetUrl, isPlaylistTarget, associatedPlaylistUrl, videoId)

        // If first attempt failed on YouTube and we haven't updated yt-dlp this session, update & retry once!
        if (ytdlpResult.isFailure && !sessionAutoUpdated) {
            val updateRes = updateEngineInternal()
            if (updateRes.isSuccess) {
                ytdlpResult = runYtDlpExtract(targetUrl, isPlaylistTarget, associatedPlaylistUrl, videoId)
            }
        }

        // If yt-dlp still failed on a single YouTube video while oEmbed succeeded, return clean format sheet via fallback!
        if (ytdlpResult.isFailure && oEmbedMeta != null && !isPlaylistTarget) {
            return@withContext Result.success(
                buildFallbackYouTubeResult(targetUrl, videoId, oEmbedMeta, associatedPlaylistUrl)
            )
        }

        ytdlpResult
    }

    private fun runYtDlpExtract(
        targetUrl: String,
        isPlaylistTarget: Boolean,
        associatedPlaylistUrl: String?,
        fallbackVideoId: String?
    ): Result<MediaExtractionResult> = runCatching {
        val request = YoutubeDLRequest(targetUrl).apply {
            addOption("--dump-single-json")
            addOption("--no-warnings")
            addOption("--no-check-certificates")
            if (isPlaylistTarget) {
                addOption("--flat-playlist")
                addOption("--playlist-items", "1-50")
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
                videoFormats = buildVideoFormatsFromJson(null, 0L)
            )
        } else {
            val duration = root.optLong("duration", 0L)
            val formatsArr = root.optJSONArray("formats")
            val parsedId = root.optString("id").ifBlank { fallbackVideoId.orEmpty() }
            MediaExtractionResult(
                title = root.optString("title", "YouTube Video"),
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
                videoFormats = buildVideoFormatsFromJson(formatsArr, duration)
            )
        }
    }

    private data class OEmbedMetadata(
        val title: String,
        val authorName: String,
        val thumbnailUrl: String
    )

    private fun fetchYouTubeOEmbed(videoUrl: String): OEmbedMetadata? {
        return runCatching {
            val encoded = URLEncoder.encode(videoUrl, "UTF-8")
            val conn = URL("https://www.youtube.com/oembed?url=$encoded&format=json").openConnection() as HttpURLConnection
            conn.connectTimeout = 4000
            conn.readTimeout = 4000
            conn.requestMethod = "GET"
            if (conn.responseCode == 200) {
                val body = conn.inputStream.bufferedReader().readText()
                val json = JSONObject(body)
                OEmbedMetadata(
                    title = json.optString("title", "YouTube Video"),
                    authorName = json.optString("author_name", "YouTube"),
                    thumbnailUrl = json.optString("thumbnail_url", "")
                )
            } else {
                null
            }
        }.getOrNull()
    }

    private fun buildFallbackYouTubeResult(
        targetUrl: String,
        videoId: String?,
        meta: OEmbedMetadata,
        associatedPlaylistUrl: String?
    ): MediaExtractionResult {
        val thumb = meta.thumbnailUrl.ifBlank {
            if (!videoId.isNullOrBlank()) "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" else ""
        }
        return MediaExtractionResult(
            title = meta.title,
            uploader = meta.authorName,
            durationSeconds = 0L,
            thumbnailUrl = thumb,
            webpageUrl = targetUrl,
            platform = PlatformType.YOUTUBE,
            isPlaylist = false,
            associatedPlaylistUrl = associatedPlaylistUrl,
            audioFormats = buildDefaultAudioFormats(0L),
            videoFormats = buildVideoFormatsFromJson(null, 0L)
        )
    }

    fun executeDownload(
        url: String,
        outputTemplate: String,
        format: MediaFormatOption,
        processId: String,
        fastFragments: Boolean = true,
        onProgress: (Float, Long, String) -> Unit
    ) {
        val request = YoutubeDLRequest(url).apply {
            addOption("-o", outputTemplate)
            addOption("--no-playlist")
            addOption("--no-warnings")
            addOption("--no-check-certificates")
            addOption("--newline")
            if (fastFragments) {
                addOption("-N", "4")
            }

            if (format.category == MediaCategory.AUDIO) {
                addOption("-f", format.ytDlpFormatSelector)
                addOption("-x")
                format.audioExtractFormat?.let { addOption("--audio-format", it) }
                format.audioQualityArg?.let { addOption("--audio-quality", it) }
            } else {
                addOption("-f", format.ytDlpFormatSelector)
                addOption("--merge-output-format", "mp4")
            }
        }

        try {
            YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
                onProgress(progress, etaInSeconds, line)
            }
        } catch (t: Throwable) {
            // Auto-update yt-dlp and retry once if YouTube extractor changed
            if (!sessionAutoUpdated) {
                val updated = runCatching {
                    YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
                    sessionAutoUpdated = true
                    true
                }.getOrDefault(false)
                if (updated) {
                    YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
                        onProgress(progress, etaInSeconds, line)
                    }
                    return
                }
            }
            throw t
        }
    }

    fun cancelDownload(processId: String): Boolean {
        return runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
            .getOrDefault(false)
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
                label = "Fast M4A (128K)",
                subtitle = "Mobile Audio",
                category = MediaCategory.AUDIO,
                extension = "m4a",
                ytDlpFormatSelector = "bestaudio[ext=m4a]/bestaudio",
                audioExtractFormat = "m4a",
                audioQualityArg = "128K",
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

    private fun buildVideoFormatsFromJson(
        formatsArr: JSONArray?,
        durationSeconds: Long
    ): List<MediaFormatOption> {
        val availableHeights = mutableSetOf<Int>()
        val sizeByHeight = mutableMapOf<Int, Long>()
        var bestAudioBytes = 0L

        if (formatsArr != null) {
            for (i in 0 until formatsArr.length()) {
                val f = formatsArr.optJSONObject(i) ?: continue
                val vcodec = f.optString("vcodec", "none")
                val acodec = f.optString("acodec", "none")
                val height = f.optInt("height", 0)
                val size = f.optLong("filesize", 0L).let {
                    if (it > 0L) it else f.optLong("filesize_approx", 0L)
                }

                if (vcodec == "none" && acodec != "none") {
                    if (size > bestAudioBytes) bestAudioBytes = size
                } else if (vcodec != "none" && height > 0) {
                    availableHeights.add(height)
                    val combinedSize = if (acodec == "none" && size > 0L) size + bestAudioBytes else size
                    val existing = sizeByHeight[height] ?: 0L
                    if (combinedSize > existing) {
                        sizeByHeight[height] = combinedSize
                    }
                }
            }
        }

        fun estSizeForHeight(height: Int): Long? {
            sizeByHeight[height]?.takeIf { it > 0L }?.let { return it }
            sizeByHeight.entries
                .firstOrNull { kotlin.math.abs(it.key - height) <= 40 }
                ?.value
                ?.takeIf { it > 0L }
                ?.let { return it }
            if (durationSeconds <= 0L) return null
            val kbps = when (height) {
                2160 -> 14000L
                1440 -> 8000L
                1080 -> 3800L
                720 -> 2000L
                480 -> 950L
                360 -> 550L
                240 -> 320L
                else -> 180L
            }
            return (durationSeconds * kbps * 1000L) / 8L
        }

        val allTiers = listOf(
            MediaFormatOption(
                id = "vid_360",
                label = "360p Fast",
                subtitle = "Video MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=360]+bestaudio/best[height<=360]/best",
                estimatedSizeBytes = estSizeForHeight(360),
                isPrimary = true
            ),
            MediaFormatOption(
                id = "vid_720",
                label = "720p HD",
                subtitle = "HD Video MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=720]+bestaudio/best[height<=720]/best",
                estimatedSizeBytes = estSizeForHeight(720),
                isPrimary = true
            ),
            MediaFormatOption(
                id = "vid_1080",
                label = "1080p Full HD",
                subtitle = "Full HD MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=1080]+bestaudio/best[height<=1080]/best",
                estimatedSizeBytes = estSizeForHeight(1080),
                isPrimary = true
            ),
            MediaFormatOption(
                id = "vid_best",
                label = "Best Source",
                subtitle = "Max Quality MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo+bestaudio/best",
                estimatedSizeBytes = sizeByHeight.values.maxOrNull()?.takeIf { it > 0L },
                isPrimary = true
            ),
            MediaFormatOption(
                id = "vid_144",
                label = "144p Saver",
                subtitle = "Minimal Data MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=144]+bestaudio/best[height<=144]/worst",
                estimatedSizeBytes = estSizeForHeight(144),
                isPrimary = false
            ),
            MediaFormatOption(
                id = "vid_240",
                label = "240p Low",
                subtitle = "Smooth MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=240]+bestaudio/best[height<=240]",
                estimatedSizeBytes = estSizeForHeight(240),
                isPrimary = false
            ),
            MediaFormatOption(
                id = "vid_480",
                label = "480p SD",
                subtitle = "Balanced MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=480]+bestaudio/best[height<=480]/best",
                estimatedSizeBytes = estSizeForHeight(480),
                isPrimary = false
            ),
            MediaFormatOption(
                id = "vid_1440",
                label = "2K 1440p",
                subtitle = "Quad HD MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=1440]+bestaudio/best[height<=1440]",
                estimatedSizeBytes = estSizeForHeight(1440),
                isPrimary = false
            ),
            MediaFormatOption(
                id = "vid_2160",
                label = "4K 2160p",
                subtitle = "Ultra HD MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=2160]+bestaudio/best[height<=2160]",
                estimatedSizeBytes = estSizeForHeight(2160),
                isPrimary = false
            )
        )

        val maxHeight = availableHeights.maxOrNull() ?: 2160
        return allTiers.filter { opt ->
            when (opt.id) {
                "vid_2160" -> availableHeights.isEmpty() || maxHeight >= 1800
                "vid_1440" -> availableHeights.isEmpty() || maxHeight >= 1200
                else -> true
            }
        }
    }
}
