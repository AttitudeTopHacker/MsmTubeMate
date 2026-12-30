package com.msmmovin.tubemate.engine

import android.content.Context
import android.util.Log
import com.msmmovin.tubemate.data.model.MediaCategory
import com.msmmovin.tubemate.data.model.MediaExtractionResult
import com.msmmovin.tubemate.data.model.MediaFormatOption
import com.msmmovin.tubemate.data.model.PlatformType
import com.msmmovin.tubemate.data.model.PlaylistEntryItem
import com.msmmovin.tubemate.data.model.SearchResultItem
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

class YtDlpEngine(private val context: Context) {

    companion object {
        private const val TAG = "YtDlpEngine"
    }

    private val initMutex = Mutex()
    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _initError = MutableStateFlow<String?>(null)
    val initError: StateFlow<String?> = _initError.asStateFlow()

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

    suspend fun getEngineVersion(): String = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) return@withContext "Unavailable"
        runCatching { YoutubeDL.getInstance().version(context) ?: "Installed" }
            .getOrElse { "Installed" }
    }

    suspend fun updateEngine(): Result<String> = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) return@withContext Result.failure(IllegalStateException("Engine not initialized"))
        runCatching {
            val status = YoutubeDL.getInstance().updateYoutubeDL(
                context,
                YoutubeDL.UpdateChannel.STABLE
            )
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> "yt-dlp updated to ${YoutubeDL.getInstance().version(context) ?: "latest"}"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Already on latest yt-dlp (${YoutubeDL.getInstance().version(context) ?: ""})"
                else -> "Update check complete"
            }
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
                val root = JSONObject(response.out.trim())
                val entries = root.optJSONArray("entries") ?: JSONArray()
                buildList {
                    for (i in 0 until entries.length()) {
                        val obj = entries.optJSONObject(i) ?: continue
                        val id = obj.optString("id")
                        val rawUrl = obj.optString("url").ifBlank { obj.optString("webpage_url") }
                        val webpageUrl = when {
                            rawUrl.startsWith("http") -> rawUrl
                            id.isNotBlank() -> "https://www.youtube.com/watch?v=$id"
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

    suspend fun extractMedia(url: String): Result<MediaExtractionResult> =
        withContext(Dispatchers.IO) {
            if (!ensureInitialized()) {
                return@withContext Result.failure(IllegalStateException(_initError.value ?: "Engine unavailable"))
            }
            runCatching {
                val request = YoutubeDLRequest(url).apply {
                    addOption("--dump-single-json")
                    addOption("--flat-playlist")
                    addOption("--no-warnings")
                    addOption("--no-check-certificates")
                }
                val response = YoutubeDL.getInstance().execute(request)
                val jsonText = response.out.lineSequence()
                    .lastOrNull { it.trim().startsWith("{") }
                    ?: response.out.trim()
                val root = JSONObject(jsonText)
                val platform = PlatformType.detect(url)

                val entriesArr = root.optJSONArray("entries")
                if (entriesArr != null && entriesArr.length() > 1) {
                    val entries = buildList {
                        for (i in 0 until entriesArr.length()) {
                            val obj = entriesArr.optJSONObject(i) ?: continue
                            val id = obj.optString("id")
                            val entryUrl = obj.optString("url").ifBlank { obj.optString("webpage_url") }
                            val resolvedUrl = when {
                                entryUrl.startsWith("http") -> entryUrl
                                id.isNotBlank() && platform == PlatformType.YOUTUBE -> "https://www.youtube.com/watch?v=$id"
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

                    val playlistTitle = root.optString("title", "Playlist (${entries.size} videos)")
                    val firstThumb = entries.firstOrNull()?.thumbnailUrl
                        ?: extractBestThumbnail(root, root.optString("id"))

                    MediaExtractionResult(
                        title = playlistTitle,
                        uploader = root.optString("uploader").ifBlank { root.optString("channel", platform.displayName) },
                        durationSeconds = 0L,
                        thumbnailUrl = firstThumb,
                        webpageUrl = root.optString("webpage_url", url),
                        platform = platform,
                        isPlaylist = true,
                        playlistEntries = entries,
                        audioFormats = buildDefaultAudioFormats(0L),
                        videoFormats = buildVideoFormatsFromJson(null, 0L)
                    )
                } else {
                    // Single video (or single-item wrapper)
                    val targetJson = if (entriesArr != null && entriesArr.length() == 1) {
                        val singleEntry = entriesArr.optJSONObject(0)
                        if (singleEntry != null && singleEntry.has("formats")) singleEntry else root
                    } else {
                        root
                    }

                    val duration = targetJson.optLong("duration", 0L)
                    val formatsArr = targetJson.optJSONArray("formats")
                    MediaExtractionResult(
                        title = targetJson.optString("title", "Media Video"),
                        uploader = targetJson.optString("uploader").ifBlank {
                            targetJson.optString("channel", platform.displayName)
                        },
                        durationSeconds = duration,
                        thumbnailUrl = extractBestThumbnail(targetJson, targetJson.optString("id")),
                        webpageUrl = targetJson.optString("webpage_url", url),
                        platform = platform,
                        isPlaylist = false,
                        playlistEntries = emptyList(),
                        audioFormats = buildDefaultAudioFormats(duration),
                        videoFormats = buildVideoFormatsFromJson(formatsArr, duration)
                    )
                }
            }
        }

    fun executeDownload(
        url: String,
        outputTemplate: String,
        format: MediaFormatOption,
        processId: String,
        onProgress: (Float, Long, String) -> Unit
    ) {
        val request = YoutubeDLRequest(url).apply {
            addOption("-o", outputTemplate)
            addOption("--no-warnings")
            addOption("--no-check-certificates")
            addOption("--newline")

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

        YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
            onProgress(progress, etaInSeconds, line)
        }
    }

    fun cancelDownload(processId: String): Boolean {
        return runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
            .getOrDefault(false)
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
                subtitle = "Mobile Play",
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
                subtitle = "Universal",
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
                subtitle = "Data Saver",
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
                subtitle = "Crisp Audio",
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
                subtitle = "Studio Quality",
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
            // Nearest parsed height match (+/- 40px for 1080/1440/2160 variants)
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
                subtitle = "Quick Play MP4",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=360]+bestaudio/best[height<=360]/best",
                estimatedSizeBytes = estSizeForHeight(360),
                isPrimary = true
            ),
            MediaFormatOption(
                id = "vid_720",
                label = "720p HD",
                subtitle = "High Definition",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=720]+bestaudio/best[height<=720]/best",
                estimatedSizeBytes = estSizeForHeight(720),
                isPrimary = true
            ),
            MediaFormatOption(
                id = "vid_1080",
                label = "1080p Full HD",
                subtitle = "Sharp Detail",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=1080]+bestaudio/best[height<=1080]/best",
                estimatedSizeBytes = estSizeForHeight(1080),
                isPrimary = true
            ),
            MediaFormatOption(
                id = "vid_best",
                label = "Best Source",
                subtitle = "Auto Max Quality",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo+bestaudio/best",
                estimatedSizeBytes = sizeByHeight.values.maxOrNull()?.takeIf { it > 0L },
                isPrimary = true
            ),
            MediaFormatOption(
                id = "vid_144",
                label = "144p Saver",
                subtitle = "Minimal Data",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=144]+bestaudio/best[height<=144]/worst",
                estimatedSizeBytes = estSizeForHeight(144),
                isPrimary = false
            ),
            MediaFormatOption(
                id = "vid_240",
                label = "240p Low",
                subtitle = "Smooth Stream",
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
                subtitle = "Quad HD",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=1440]+bestaudio/best[height<=1440]",
                estimatedSizeBytes = estSizeForHeight(1440),
                isPrimary = false
            ),
            MediaFormatOption(
                id = "vid_2160",
                label = "4K 2160p",
                subtitle = "Ultra HD",
                category = MediaCategory.VIDEO,
                extension = "mp4",
                ytDlpFormatSelector = "bestvideo[height<=2160]+bestaudio/best[height<=2160]",
                estimatedSizeBytes = estSizeForHeight(2160),
                isPrimary = false
            )
        )

        // Include standard tiers plus 2K/4K whenever detected or when formats metadata is unavailable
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
