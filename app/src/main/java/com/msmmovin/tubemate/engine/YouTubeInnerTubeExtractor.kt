package com.msmmovin.tubemate.engine

import android.util.Log
import com.msmmovin.tubemate.data.model.MediaCategory
import com.msmmovin.tubemate.data.model.MediaExtractionResult
import com.msmmovin.tubemate.data.model.MediaFormatOption
import com.msmmovin.tubemate.data.model.PlatformType
import com.msmmovin.tubemate.data.model.PlaylistEntryItem
import com.msmmovin.tubemate.data.model.SearchResultItem
import com.msmmovin.tubemate.util.UrlAndFileUtils
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Pure Kotlin YouTube InnerTube & Web JSON extractor.
 * Provides fast extraction (<0.5s) with real available qualities (144p..4K),
 * direct stream URLs, playlists, and search without Python/JS runtime dependencies.
 */
object YouTubeInnerTubeExtractor {

    private const val TAG = "YouTubeInnerTube"
    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private data class ClientProfile(
        val name: String,
        val version: String,
        val clientIdHeader: String,
        val userAgent: String,
        val deviceMake: String,
        val deviceModel: String,
        val osName: String,
        val osVersion: String,
        val androidSdkVersion: Int? = null
    )

    private val PLAYER_CLIENTS = listOf(
        ClientProfile(
            name = "ANDROID_VR",
            version = "1.65.10",
            clientIdHeader = "28",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            osName = "Android",
            osVersion = "12L",
            androidSdkVersion = 32
        ),
        ClientProfile(
            name = "IOS",
            version = "20.10.4",
            clientIdHeader = "5",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            osName = "iPhone",
            osVersion = "18.3.2.22D82"
        ),
        ClientProfile(
            name = "ANDROID",
            version = "20.10.38",
            clientIdHeader = "3",
            userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip",
            deviceMake = "Google",
            deviceModel = "Pixel 8",
            osName = "Android",
            osVersion = "14",
            androidSdkVersion = 34
        )
    )

    data class VideoFormatMeta(
        val containerExt: String,
        val codecTag: String,
        val codecPriority: Int
    )

    private data class ParsedVideoStream(
        val itag: Int,
        val url: String,
        val mimeType: String,
        val bucket: Int,
        val isPortrait: Boolean,
        val hasAudio: Boolean,
        val meta: VideoFormatMeta,
        val fps: Int,
        val bitrate: Long,
        val contentLength: Long
    )

    fun parseVideoContainerAndCodec(vcodecOrMime: String, rawExt: String = ""): VideoFormatMeta {
        val raw = vcodecOrMime.lowercase()
        val extLower = rawExt.lowercase().trim()
        val codecTag = when {
            "avc1" in raw || "h264" in raw || "avc" in raw -> "H.264"
            "vp9" in raw || "vp09" in raw -> "VP9"
            "hev1" in raw || "hvc1" in raw || "hevc" in raw -> "HEVC"
            "av01" in raw || "av1" in raw -> "AV1"
            "mp4v" in raw -> "MPEG-4"
            else -> ""
        }
        val container = when {
            extLower in setOf("mp4", "webm", "mkv", "mov", "3gp", "m4v") -> extLower
            "webm" in raw || codecTag == "VP9" -> "webm"
            else -> "mp4"
        }
        val score = when (codecTag) {
            "H.264" -> 4   // Hardware decoded everywhere, native MP4, zero lag
            "VP9" -> 3     // Hardware VP9 on arm64 WebM
            "HEVC" -> 2
            "AV1" -> 1     // Avoid software-decoded AV1 lag whenever H.264/VP9 exists
            else -> if (container == "mp4") 3 else 2
        }
        return VideoFormatMeta(containerExt = container, codecTag = codecTag, codecPriority = score)
    }

    fun buildPlaylistBatchPresets(): List<MediaFormatOption> = listOf(
        MediaFormatOption(
            id = "pl_360",
            label = "360p Fast",
            subtitle = "Up to 360p • H.264/MP4",
            category = MediaCategory.VIDEO,
            extension = "mp4",
            ytDlpFormatSelector = "bestvideo[height<=360][vcodec^=avc]+bestaudio[ext=m4a]/bestvideo[height<=360]+bestaudio/best[height<=360]/best",
            isPrimary = true
        ),
        MediaFormatOption(
            id = "pl_480",
            label = "480p",
            subtitle = "Up to 480p • H.264/MP4",
            category = MediaCategory.VIDEO,
            extension = "mp4",
            ytDlpFormatSelector = "bestvideo[height<=480][vcodec^=avc]+bestaudio[ext=m4a]/bestvideo[height<=480]+bestaudio/best[height<=480]/best",
            isPrimary = true
        ),
        MediaFormatOption(
            id = "pl_720",
            label = "720p HD",
            subtitle = "Up to 720p • H.264/MP4",
            category = MediaCategory.VIDEO,
            extension = "mp4",
            ytDlpFormatSelector = "bestvideo[height<=720][vcodec^=avc]+bestaudio[ext=m4a]/bestvideo[height<=720]+bestaudio/best[height<=720]/best",
            isPrimary = true
        ),
        MediaFormatOption(
            id = "pl_1080",
            label = "1080p Full HD",
            subtitle = "Up to 1080p • H.264/MP4",
            category = MediaCategory.VIDEO,
            extension = "mp4",
            ytDlpFormatSelector = "bestvideo[height<=1080][vcodec^=avc]+bestaudio[ext=m4a]/bestvideo[height<=1080]+bestaudio/best[height<=1080]/best",
            isPrimary = true
        ),
        MediaFormatOption(
            id = "pl_1440",
            label = "2K 1440p",
            subtitle = "Up to 2K • Real Format",
            category = MediaCategory.VIDEO,
            extension = "auto",
            ytDlpFormatSelector = "bestvideo[height<=1440]+bestaudio/best[height<=1440]/best",
            isPrimary = true
        ),
        MediaFormatOption(
            id = "pl_2160",
            label = "4K / Best",
            subtitle = "Top Quality • Real Format",
            category = MediaCategory.VIDEO,
            extension = "auto",
            ytDlpFormatSelector = "bestvideo[height<=2160]+bestaudio/best",
            isPrimary = true
        )
    )

    private data class ParsedAudioStream(
        val itag: Int,
        val url: String,
        val mimeType: String,
        val isM4a: Boolean,
        val bitrate: Long,
        val contentLength: Long
    )

    fun extractVideo(
        videoId: String,
        associatedPlaylistUrl: String?
    ): MediaExtractionResult? {
        var bestResult: MediaExtractionResult? = null
        var bestMaxRes = 0

        for (client in PLAYER_CLIENTS) {
            val result = runCatching {
                fetchFromPlayerClient(videoId, client, associatedPlaylistUrl)
            }.onFailure { err ->
                Log.w(TAG, "Client ${client.name} failed for $videoId: ${err.message}")
            }.getOrNull()

            if (result != null && (result.videoFormats.isNotEmpty() || result.audioFormats.any { it.directAudioUrl != null })) {
                val maxRes = result.videoFormats.maxOfOrNull { parseResolutionBucket(it.label) ?: 0 } ?: 0
                val hasAdaptive = result.videoFormats.any { !it.directAudioUrl.isNullOrBlank() }
                if (bestResult == null || maxRes > bestMaxRes) {
                    bestResult = result
                    bestMaxRes = maxRes
                }
                // Stop early once we have full HD/2K/4K adaptive tree; otherwise check IOS/ANDROID for higher quality!
                if (maxRes >= 1080 && hasAdaptive) {
                    return bestResult
                }
            }
        }
        return bestResult
    }

    fun parseResolutionBucket(label: String): Int? {
        val numeric = Regex("""\b(144|240|360|480|720|1080|1440|2160)\b""")
            .find(label)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (numeric != null) return numeric
        val lower = label.lowercase()
        return when {
            "4k" in lower || "2160p" in lower -> 2160
            "2k" in lower || "1440p" in lower -> 1440
            "1080p" in lower -> 1080
            "720p" in lower -> 720
            "480p" in lower -> 480
            "360p" in lower -> 360
            "240p" in lower -> 240
            "144p" in lower -> 144
            else -> null
        }
    }

    fun resolveMatchingFormatForDownload(
        videoUrl: String,
        requestedFormat: MediaFormatOption
    ): MediaFormatOption? {
        val videoId = UrlAndFileUtils.extractYouTubeVideoId(videoUrl) ?: return null
        val extracted = extractVideo(videoId, associatedPlaylistUrl = null) ?: return null
        if (requestedFormat.category == MediaCategory.AUDIO) {
            return extracted.audioFormats.firstOrNull {
                it.extension.equals(requestedFormat.extension, ignoreCase = true) && !it.directAudioUrl.isNullOrBlank()
            } ?: extracted.audioFormats.firstOrNull { !it.directAudioUrl.isNullOrBlank() }
        }

        val targetRes = parseResolutionBucket(requestedFormat.label)
        val withUrls = extracted.videoFormats
            .filter { !it.directVideoUrl.isNullOrBlank() }
            .sortedBy { parseResolutionBucket(it.label) ?: 0 }
        if (withUrls.isEmpty()) return null
        if (targetRes == null) return withUrls.lastOrNull()

        // 1. Exact selected quality if available
        withUrls.firstOrNull { (parseResolutionBucket(it.label) ?: 0) == targetRes }?.let { return it }
        // 2. Otherwise pick the video's TOP quality strictly below targetRes (e.g. 1080p selected -> picks 720p or 360p top!)
        withUrls.lastOrNull { (parseResolutionBucket(it.label) ?: 0) < targetRes }?.let { return it }
        // 3. Fallback to lowest available if all formats exceed targetRes
        return withUrls.first()
    }

    private fun fetchFromPlayerClient(
        videoId: String,
        client: ClientProfile,
        associatedPlaylistUrl: String?
    ): MediaExtractionResult? {
        val payload = JSONObject().apply {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject().apply {
                        put("clientName", client.name)
                        put("clientVersion", client.version)
                        put("deviceMake", client.deviceMake)
                        put("deviceModel", client.deviceModel)
                        put("osName", client.osName)
                        put("osVersion", client.osVersion)
                        client.androidSdkVersion?.let { put("androidSdkVersion", it) }
                        put("hl", "en")
                        put("gl", "US")
                    }
                )
            )
        }.toString()

        val responseText = httpPostJson(
            url = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
            jsonBody = payload,
            headers = mapOf(
                "User-Agent" to client.userAgent,
                "Origin" to "https://www.youtube.com",
                "X-YouTube-Client-Name" to client.clientIdHeader,
                "X-YouTube-Client-Version" to client.version
            )
        ) ?: return null

        val root = JSONObject(responseText)
        val status = root.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
        if (status != "OK") return null

        val streamingData = root.optJSONObject("streamingData") ?: return null
        val videoDetails = root.optJSONObject("videoDetails")

        val title = videoDetails?.optString("title").orEmpty().ifBlank { "YouTube Video" }
        val author = videoDetails?.optString("author").orEmpty().ifBlank { "YouTube" }
        val duration = videoDetails?.optString("lengthSeconds", "0")?.toLongOrNull() ?: 0L
        val thumbArr = videoDetails?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumbUrl = extractLastThumbUrl(thumbArr)
            .ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }

        val videoCandidates = mutableListOf<ParsedVideoStream>()
        val audioCandidates = mutableListOf<ParsedAudioStream>()

        fun parseList(arr: JSONArray?, hasMuxedAudio: Boolean) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val streamUrl = obj.optString("url")
                if (streamUrl.isBlank()) continue // Skip encrypted signatureCipher entries

                val mime = obj.optString("mimeType", "").lowercase()
                val itag = obj.optInt("itag", 0)
                val bitrate = obj.optLong("bitrate", 0L)
                val len = obj.optString("contentLength", "0").toLongOrNull() ?: 0L

                if (mime.startsWith("audio/")) {
                    audioCandidates.add(
                        ParsedAudioStream(
                            itag = itag,
                            url = streamUrl,
                            mimeType = mime,
                            isM4a = "mp4a" in mime || mime.startsWith("audio/mp4"),
                            bitrate = bitrate,
                            contentLength = len
                        )
                    )
                } else if (mime.startsWith("video/")) {
                    val width = obj.optInt("width", 0)
                    val height = obj.optInt("height", 0)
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

                    val meta = parseVideoContainerAndCodec(mime)

                    videoCandidates.add(
                        ParsedVideoStream(
                            itag = itag,
                            url = streamUrl,
                            mimeType = mime,
                            bucket = bucket,
                            isPortrait = height > width && width > 0,
                            hasAudio = hasMuxedAudio,
                            meta = meta,
                            fps = obj.optInt("fps", 30),
                            bitrate = bitrate,
                            contentLength = len
                        )
                    )
                }
            }
        }

        parseList(streamingData.optJSONArray("formats"), hasMuxedAudio = true)
        parseList(streamingData.optJSONArray("adaptiveFormats"), hasMuxedAudio = false)

        if (videoCandidates.isEmpty() && audioCandidates.isEmpty()) return null

        val bestMp4Audio = audioCandidates.filter { it.isM4a }.maxByOrNull { it.bitrate }
        val bestWebmAudio = audioCandidates.filter { !it.isM4a && "webm" in it.mimeType }.maxByOrNull { it.bitrate }
        val bestAnyAudio = bestMp4Audio ?: bestWebmAudio ?: audioCandidates.maxByOrNull { it.bitrate }

        val buckets = videoCandidates.groupBy { it.bucket }
        val videoFormats = buckets.keys.sorted().mapNotNull { bucket ->
            val streams = buckets[bucket].orEmpty()
            // If no adaptive audio exists, require a combined audio+video stream
            val eligible = if (bestAnyAudio == null) streams.filter { it.hasAudio } else streams
            val best = eligible.maxWithOrNull(
                compareBy<ParsedVideoStream>(
                    { it.meta.codecPriority },
                    { it.hasAudio && bucket <= 360 },
                    { it.fps >= 50 },
                    { it.bitrate }
                )
            ) ?: return@mapNotNull null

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

            val matchedAudio = when {
                best.hasAudio -> null
                best.meta.containerExt == "webm" -> bestWebmAudio ?: bestMp4Audio ?: bestAnyAudio
                else -> bestMp4Audio ?: bestAnyAudio
            }
            val realContainer = when {
                best.hasAudio -> best.meta.containerExt
                best.meta.containerExt == "webm" && matchedAudio != null && "webm" in matchedAudio.mimeType -> "webm"
                best.meta.containerExt == "webm" -> "mp4"
                else -> best.meta.containerExt
            }
            val containerUpper = realContainer.uppercase()
            val codecAndContainer = if (best.meta.codecTag.isNotBlank()) {
                "${best.meta.codecTag} • $containerUpper"
            } else {
                containerUpper
            }
            val fpsTag = if (best.fps >= 50) "60fps • $codecAndContainer" else codecAndContainer

            val dimFilter = if (best.isPortrait) "width<=$bucket" else "height<=$bucket"
            val audioSelExt = if (realContainer == "webm") "webm" else "m4a"
            val selector = if (best.hasAudio) {
                "${best.itag}/best[ext=$realContainer][$dimFilter]/best[$dimFilter]/best"
            } else {
                "${best.itag}+bestaudio[ext=$audioSelExt]/${best.itag}+bestaudio/bestvideo[$dimFilter]+bestaudio/best"
            }
            val estSize = when {
                best.contentLength > 0L && best.hasAudio -> best.contentLength
                best.contentLength > 0L && matchedAudio != null && matchedAudio.contentLength > 0L ->
                    best.contentLength + matchedAudio.contentLength
                best.contentLength > 0L -> best.contentLength
                duration > 0L && best.bitrate > 0L -> (duration * best.bitrate) / 8L
                else -> null
            }

            MediaFormatOption(
                id = "vid_$bucket",
                label = label,
                subtitle = fpsTag,
                category = MediaCategory.VIDEO,
                extension = realContainer,
                ytDlpFormatSelector = selector,
                estimatedSizeBytes = estSize,
                isPrimary = true,
                directVideoUrl = best.url,
                directAudioUrl = matchedAudio?.url,
                directUserAgent = client.userAgent,
                directVideoMimeType = best.mimeType,
                directAudioMimeType = matchedAudio?.mimeType
            )
        }

        val audioFormats = buildAudioFormatsWithDirect(
            durationSeconds = duration,
            directAudio = bestMp4Audio ?: bestAnyAudio,
            userAgent = client.userAgent
        )

        return MediaExtractionResult(
            title = title,
            uploader = author,
            durationSeconds = duration,
            thumbnailUrl = thumbUrl,
            webpageUrl = UrlAndFileUtils.buildYouTubeWatchUrl(videoId),
            platform = PlatformType.YOUTUBE,
            isPlaylist = false,
            associatedPlaylistUrl = associatedPlaylistUrl,
            playlistEntries = emptyList(),
            audioFormats = audioFormats,
            videoFormats = videoFormats
        )
    }

    private fun buildAudioFormatsWithDirect(
        durationSeconds: Long,
        directAudio: ParsedAudioStream?,
        userAgent: String
    ): List<MediaFormatOption> {
        fun estBytes(kbps: Int, isDirectM4a: Boolean = false): Long? {
            if (isDirectM4a && directAudio != null && directAudio.contentLength > 0L) {
                return directAudio.contentLength
            }
            if (durationSeconds <= 0L) return null
            return (durationSeconds * kbps * 1000L) / 8L
        }

        val audioUrl = directAudio?.url
        val audioSelector = if (directAudio != null) "${directAudio.itag}/bestaudio[ext=m4a]/bestaudio/best" else "bestaudio/best"
        return listOf(
            MediaFormatOption(
                id = "m4a_128",
                label = "Fast M4A",
                subtitle = "Original AAC Audio",
                category = MediaCategory.AUDIO,
                extension = "m4a",
                ytDlpFormatSelector = audioSelector,
                audioExtractFormat = "m4a",
                audioQualityArg = null,
                estimatedSizeBytes = estBytes(128, isDirectM4a = true),
                isPrimary = true,
                directAudioUrl = audioUrl,
                directUserAgent = userAgent,
                directAudioMimeType = directAudio?.mimeType
            ),
            MediaFormatOption(
                id = "mp3_128",
                label = "Classic MP3 (128K)",
                subtitle = "Audio Only MP3",
                category = MediaCategory.AUDIO,
                extension = "mp3",
                ytDlpFormatSelector = audioSelector,
                audioExtractFormat = "mp3",
                audioQualityArg = "128K",
                estimatedSizeBytes = estBytes(128),
                isPrimary = true,
                directAudioUrl = audioUrl,
                directUserAgent = userAgent,
                directAudioMimeType = directAudio?.mimeType
            ),
            MediaFormatOption(
                id = "mp3_70",
                label = "Lite MP3 (70K)",
                subtitle = "Data Saver MP3",
                category = MediaCategory.AUDIO,
                extension = "mp3",
                ytDlpFormatSelector = audioSelector,
                audioExtractFormat = "mp3",
                audioQualityArg = "64K",
                estimatedSizeBytes = estBytes(70),
                isPrimary = false,
                directAudioUrl = audioUrl,
                directUserAgent = userAgent,
                directAudioMimeType = directAudio?.mimeType
            ),
            MediaFormatOption(
                id = "mp3_160",
                label = "Balanced MP3 (160K)",
                subtitle = "Crisp MP3",
                category = MediaCategory.AUDIO,
                extension = "mp3",
                ytDlpFormatSelector = audioSelector,
                audioExtractFormat = "mp3",
                audioQualityArg = "160K",
                estimatedSizeBytes = estBytes(160),
                isPrimary = false,
                directAudioUrl = audioUrl,
                directUserAgent = userAgent,
                directAudioMimeType = directAudio?.mimeType
            ),
            MediaFormatOption(
                id = "mp3_320",
                label = "Hi-Fi MP3 (320K)",
                subtitle = "Studio MP3",
                category = MediaCategory.AUDIO,
                extension = "mp3",
                ytDlpFormatSelector = audioSelector,
                audioExtractFormat = "mp3",
                audioQualityArg = "320K",
                estimatedSizeBytes = estBytes(320),
                isPrimary = false,
                directAudioUrl = audioUrl,
                directUserAgent = userAgent,
                directAudioMimeType = directAudio?.mimeType
            )
        )
    }

    fun extractPlaylist(
        playlistId: String,
        seedVideoId: String? = null,
        maxEntries: Int = 1500,
        onProgress: ((String) -> Unit)? = null
    ): MediaExtractionResult? {
        val isMix = playlistId.startsWith("RD", ignoreCase = true) ||
            playlistId.startsWith("UL", ignoreCase = true)
        val playlistUrl = if (seedVideoId != null) {
            "https://www.youtube.com/watch?v=$seedVideoId&list=$playlistId"
        } else {
            UrlAndFileUtils.buildYouTubePlaylistUrl(playlistId)
        }

        val entries = mutableListOf<PlaylistEntryItem>()
        val seenIds = mutableSetOf<String>()
        var playlistTitle: String? = null
        var owner = "YouTube"
        var visitorData: String? = null

        fun paginateBrowsePlaylist(initialPage: JSONObject?) {
            var pageData = initialPage
            if (pageData == null) return

            val headerList = mutableListOf<JSONObject>()
            collectObjectsByKey(pageData, "playlistHeaderRenderer", headerList)
            playlistTitle = headerList.firstOrNull()?.let { readTextFromNode(it.optJSONObject("title")) }?.ifBlank { null }
                ?: pageData.optJSONObject("metadata")?.optJSONObject("playlistMetadataRenderer")?.optString("title")?.ifBlank { null }
                ?: playlistTitle
            owner = headerList.firstOrNull()?.let { readTextFromNode(it.optJSONObject("ownerText")) }?.ifBlank { null } ?: owner

            var pageCount = 0
            val seenTokens = mutableSetOf<String>()
            while (pageData != null && entries.size < maxEntries && pageCount < 40) {
                visitorData = pageData.optJSONObject("responseContext")
                    ?.optString("visitorData")
                    ?.takeIf { it.isNotBlank() }
                    ?: visitorData

                val before = entries.size
                parseStandardPlaylistEntries(pageData, seenIds, maxEntries, entries)
                onProgress?.invoke("Loaded ${entries.size} tracks...")

                val nextToken = extractPlaylistContinuationToken(pageData)
                if (nextToken.isNullOrBlank() || !seenTokens.add(nextToken) || (pageCount > 0 && entries.size == before)) {
                    break
                }
                pageData = runCatching { fetchBrowseContinuation(nextToken, visitorData) }.getOrNull()
                pageCount++
            }
        }

        // 1. Standard / Album / Channel playlists with full continuation pagination (supports 1000+ videos!)
        if (!isMix) {
            val webInitial = runCatching {
                fetchWebInitialData(UrlAndFileUtils.buildYouTubePlaylistUrl(playlistId))
            }.getOrNull()
            paginateBrowsePlaylist(webInitial)

            if (entries.isEmpty()) {
                val browseInitial = runCatching { fetchBrowseInitialData("VL$playlistId") }.getOrNull()
                paginateBrowsePlaylist(browseInitial)
            }
        }

        // 2. Mix / Radio / Watch-panel playlists (RD..., RDMM..., RDCLAK...) via /youtubei/v1/next
        if (entries.isEmpty()) {
            val mixTarget = minOf(maxEntries, 1000)
            val inferredSeed = seedVideoId ?: inferSeedVideoIdFromMix(playlistId)
            var nextData: JSONObject? = runCatching {
                fetchNextPlaylistData(playlistId, inferredSeed, index = 0, visitorData = visitorData)
            }.getOrNull() ?: inferredSeed?.let { vid ->
                runCatching { fetchWebInitialData("https://www.youtube.com/watch?v=$vid&list=$playlistId") }.getOrNull()
            }

            if (nextData != null) {
                val panels = mutableListOf<JSONObject>()
                collectObjectsByKey(nextData, "playlistPanelRenderer", panels)
                val panelTitle = panels.firstOrNull()?.optString("title")?.ifBlank { null }
                    ?: panels.firstOrNull()?.let { readTextFromNode(it.optJSONObject("titleText")) }?.ifBlank { null }
                if (!panelTitle.isNullOrBlank()) {
                    playlistTitle = panelTitle
                }
                val ownerText = panels.firstOrNull()?.let { readTextFromNode(it.optJSONObject("longBylineText")) }?.ifBlank { null }
                if (!ownerText.isNullOrBlank()) {
                    owner = ownerText
                }

                var pageCount = 0
                var emptyStreak = 0
                val seenTokens = mutableSetOf<String>()
                val triedSeeds = mutableSetOf<String>().apply {
                    inferredSeed?.let { add(it) }
                }
                while (nextData != null && entries.size < mixTarget && pageCount < 60) {
                    visitorData = nextData.optJSONObject("responseContext")
                        ?.optString("visitorData")
                        ?.takeIf { it.isNotBlank() }
                        ?: visitorData

                    val before = entries.size
                    parsePanelPlaylistEntries(nextData, seenIds, mixTarget, entries)
                    onProgress?.invoke("Loaded ${entries.size} tracks...")

                    val added = entries.size - before
                    if (entries.size >= mixTarget) break

                    val nextToken = extractPlaylistContinuationToken(nextData)
                    if (!nextToken.isNullOrBlank() && seenTokens.add(nextToken) && (pageCount == 0 || added > 0)) {
                        emptyStreak = 0
                        nextData = runCatching { fetchNextContinuation(nextToken, visitorData) }.getOrNull()
                    } else {
                        emptyStreak = if (pageCount > 0 && added == 0) emptyStreak + 1 else 0
                        if (emptyStreak >= 2) break

                        val candidateSeed = entries.asReversed()
                            .mapNotNull { UrlAndFileUtils.extractYouTubeVideoId(it.url) }
                            .firstOrNull { triedSeeds.add(it) }
                            ?: break
                        nextData = runCatching {
                            fetchNextPlaylistData(
                                playlistId = playlistId,
                                seedVideoId = candidateSeed,
                                index = entries.size - 1,
                                visitorData = visitorData
                            )
                        }.getOrNull()
                    }
                    pageCount++
                }
            }
        }

        if (entries.isEmpty()) return null

        val resolvedTitle = playlistTitle ?: if (isMix) {
            "YouTube Mix (${entries.size} tracks)"
        } else {
            "YouTube Playlist (${entries.size} videos)"
        }

        val batchVideoFormats = buildPlaylistBatchPresets()

        return MediaExtractionResult(
            title = resolvedTitle,
            uploader = owner,
            durationSeconds = 0L,
            thumbnailUrl = entries.firstOrNull()?.thumbnailUrl.orEmpty(),
            webpageUrl = playlistUrl,
            platform = PlatformType.YOUTUBE,
            isPlaylist = true,
            playlistEntries = entries,
            audioFormats = buildAudioFormatsWithDirect(0L, null, PLAYER_CLIENTS.first().userAgent),
            videoFormats = batchVideoFormats
        )
    }

    private fun inferSeedVideoIdFromMix(playlistId: String): String? {
        return when {
            playlistId.startsWith("RDAMVM") && playlistId.length >= 17 -> playlistId.substring(6, 17)
            playlistId.startsWith("RDMM") && playlistId.length >= 15 -> playlistId.substring(4, 15)
            playlistId.startsWith("RD") && !playlistId.startsWith("RDCLAK") && playlistId.length == 13 ->
                playlistId.substring(2, 13)
            else -> null
        }
    }

    private fun parseStandardPlaylistEntries(
        initialData: JSONObject,
        seenIds: MutableSet<String>,
        maxEntries: Int,
        out: MutableList<PlaylistEntryItem>
    ) {
        val renderers = mutableListOf<JSONObject>()
        collectObjectsByKey(initialData, "playlistVideoRenderer", renderers)
        for (renderer in renderers) {
            if (out.size >= maxEntries) break
            val vid = renderer.optString("videoId")
            if (vid.isBlank() || !seenIds.add(vid)) continue
            val title = readTextFromNode(renderer.optJSONObject("title")).ifBlank { "Track ${out.size + 1}" }
            val duration = renderer.optString("lengthSeconds", "").toLongOrNull()
                ?: parseClockDuration(readTextFromNode(renderer.optJSONObject("lengthText")))
            val thumb = extractLastThumbUrl(renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails"))
                .ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" }
            out.add(
                PlaylistEntryItem(
                    index = out.size + 1,
                    title = title,
                    url = UrlAndFileUtils.buildYouTubeWatchUrl(vid),
                    durationSeconds = duration,
                    thumbnailUrl = thumb
                )
            )
        }
    }

    private fun parsePanelPlaylistEntries(
        nextData: JSONObject,
        seenIds: MutableSet<String>,
        maxEntries: Int,
        out: MutableList<PlaylistEntryItem>
    ) {
        val renderers = mutableListOf<JSONObject>()
        collectObjectsByKey(nextData, "playlistPanelVideoRenderer", renderers)
        for (renderer in renderers) {
            if (out.size >= maxEntries) break
            val vid = renderer.optString("videoId")
            if (vid.isBlank() || !seenIds.add(vid)) continue
            val title = readTextFromNode(renderer.optJSONObject("title")).ifBlank { "Track ${out.size + 1}" }
            val duration = parseClockDuration(readTextFromNode(renderer.optJSONObject("lengthText")))
            val thumb = extractLastThumbUrl(renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails"))
                .ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" }
            out.add(
                PlaylistEntryItem(
                    index = out.size + 1,
                    title = title,
                    url = UrlAndFileUtils.buildYouTubeWatchUrl(vid),
                    durationSeconds = duration,
                    thumbnailUrl = thumb
                )
            )
        }
    }

    private fun extractPlaylistContinuationToken(data: JSONObject): String? {
        // Scope to playlist renderers / continuation actions so unrelated sidebars don't hijack pagination
        val scopedRoots = mutableListOf<JSONObject>()
        collectObjectsByKey(data, "playlistVideoListRenderer", scopedRoots)
        collectObjectsByKey(data, "appendContinuationItemsAction", scopedRoots)
        collectObjectsByKey(data, "playlistPanelRenderer", scopedRoots)

        val candidates = if (scopedRoots.isNotEmpty()) scopedRoots else listOf(data)
        for (root in candidates) {
            val radioConts = mutableListOf<JSONObject>()
            collectObjectsByKey(root, "nextRadioContinuationData", radioConts)
            for (rc in radioConts) {
                val token = rc.optString("continuation").takeIf { it.isNotBlank() }
                if (token != null) return token
            }

            val nextConts = mutableListOf<JSONObject>()
            collectObjectsByKey(root, "nextContinuationData", nextConts)
            for (nc in nextConts) {
                val token = nc.optString("continuation").takeIf { it.isNotBlank() }
                if (token != null) return token
            }

            val contItems = mutableListOf<JSONObject>()
            collectObjectsByKey(root, "continuationItemRenderer", contItems)
            for (item in contItems) {
                val endpoint = item.optJSONObject("continuationEndpoint")
                val directToken = endpoint
                    ?.optJSONObject("continuationCommand")
                    ?.optString("token")
                    ?.takeIf { it.isNotBlank() }
                if (directToken != null) return directToken

                val commands = endpoint
                    ?.optJSONObject("commandExecutorCommand")
                    ?.optJSONArray("commands")
                if (commands != null) {
                    for (i in 0 until commands.length()) {
                        val cmdToken = commands.optJSONObject(i)
                            ?.optJSONObject("continuationCommand")
                            ?.optString("token")
                            ?.takeIf { it.isNotBlank() }
                        if (cmdToken != null) return cmdToken
                    }
                }
            }
        }
        return null
    }

    private fun postWebInnerTube(
        endpoint: String,
        visitorData: String? = null,
        configureBody: JSONObject.() -> Unit
    ): JSONObject? {
        val webVersion = "2.20260101.00.00"
        val clientObj = JSONObject().apply {
            put("clientName", "WEB")
            put("clientVersion", webVersion)
            put("hl", "en")
            put("gl", "US")
            if (!visitorData.isNullOrBlank()) {
                put("visitorData", visitorData)
            }
        }
        val payload = JSONObject().apply {
            put("context", JSONObject().put("client", clientObj))
            configureBody()
        }.toString()

        val headers = buildMap {
            put("User-Agent", DESKTOP_UA)
            put("Origin", "https://www.youtube.com")
            put("X-YouTube-Client-Name", "1")
            put("X-YouTube-Client-Version", webVersion)
            if (!visitorData.isNullOrBlank()) {
                put("X-Goog-Visitor-Id", visitorData)
            }
        }
        val body = httpPostJson(
            url = "https://www.youtube.com/youtubei/v1/$endpoint?prettyPrint=false",
            jsonBody = payload,
            headers = headers
        ) ?: return null
        return JSONObject(body)
    }

    private fun fetchBrowseContinuation(token: String, visitorData: String? = null): JSONObject? =
        postWebInnerTube("browse", visitorData) {
            put("continuation", token)
        }

    private fun fetchNextContinuation(token: String, visitorData: String? = null): JSONObject? =
        postWebInnerTube("next", visitorData) {
            put("continuation", token)
        }

    private fun fetchNextPlaylistData(
        playlistId: String,
        seedVideoId: String?,
        index: Int = 0,
        visitorData: String? = null
    ): JSONObject? =
        postWebInnerTube("next", visitorData) {
            put("playlistId", playlistId)
            if (!seedVideoId.isNullOrBlank()) {
                put("videoId", seedVideoId)
                if (index > 0) put("index", index)
            }
        }

    fun searchVideos(query: String, limit: Int = 15): List<SearchResultItem>? {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val initialData = runCatching {
            fetchWebInitialData("https://www.youtube.com/results?search_query=$encoded")
        }.getOrNull() ?: return null

        val renderers = mutableListOf<JSONObject>()
        collectObjectsByKey(initialData, "videoRenderer", renderers)
        if (renderers.isEmpty()) return null

        val seenIds = mutableSetOf<String>()
        return buildList {
            for (r in renderers) {
                if (size >= limit) break
                val vid = r.optString("videoId")
                if (vid.isBlank() || !seenIds.add(vid)) continue
                val title = readTextFromNode(r.optJSONObject("title")).ifBlank { continue }
                val uploader = readTextFromNode(r.optJSONObject("ownerText"))
                    .ifBlank { readTextFromNode(r.optJSONObject("longBylineText")) }
                    .ifBlank { "YouTube" }
                val duration = parseClockDuration(readTextFromNode(r.optJSONObject("lengthText")))
                val thumb = extractLastThumbUrl(r.optJSONObject("thumbnail")?.optJSONArray("thumbnails"))
                    .ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" }
                val views = parseCompactCount(readTextFromNode(r.optJSONObject("viewCountText")))
                add(
                    SearchResultItem(
                        id = vid,
                        title = title,
                        uploader = uploader,
                        durationSeconds = duration,
                        viewCount = views,
                        thumbnailUrl = thumb,
                        webpageUrl = UrlAndFileUtils.buildYouTubeWatchUrl(vid),
                        platform = PlatformType.YOUTUBE
                    )
                )
            }
        }
    }

    private fun fetchWebInitialData(url: String): JSONObject? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 10000
            requestMethod = "GET"
            setRequestProperty("User-Agent", DESKTOP_UA)
            setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        }
        if (conn.responseCode !in 200..299) return null
        val html = conn.inputStream.bufferedReader().readText()
        val jsonText = extractBalancedJsonAfter(html, "ytInitialData = ")
            ?: extractBalancedJsonAfter(html, "window[\"ytInitialData\"] = ")
            ?: return null
        return JSONObject(jsonText)
    }

    private fun fetchBrowseInitialData(browseId: String): JSONObject? =
        postWebInnerTube("browse") {
            put("browseId", browseId)
        }

    private fun extractBalancedJsonAfter(source: String, marker: String): String? {
        val idx = source.indexOf(marker)
        if (idx < 0) return null
        var start = idx + marker.length
        while (start < source.length && source[start] != '{') start++
        if (start >= source.length) return null

        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until source.length) {
            val c = source[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (inString) {
                if (c == '\\') escaped = true
                else if (c == '"') inString = false
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return source.substring(start, i + 1)
                }
            }
        }
        return null
    }

    private fun collectObjectsByKey(node: Any?, targetKey: String, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                val matched = node.optJSONObject(targetKey)
                if (matched != null) {
                    out.add(matched)
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key != targetKey) {
                        collectObjectsByKey(node.opt(key), targetKey, out)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectObjectsByKey(node.opt(i), targetKey, out)
                }
            }
        }
    }

    private fun readTextFromNode(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText")
        if (simple.isNotBlank()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        return buildString {
            for (i in 0 until runs.length()) {
                append(runs.optJSONObject(i)?.optString("text").orEmpty())
            }
        }.trim()
    }

    private fun parseClockDuration(clock: String): Long {
        if (clock.isBlank()) return 0L
        val parts = clock.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            1 -> parts[0]
            else -> 0L
        }
    }

    private fun parseCompactCount(text: String): Long {
        val cleaned = text.lowercase().replace(",", "").replace("views", "").trim()
        val num = Regex("""([0-9]+(?:\.[0-9]+)?)""").find(cleaned)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            ?: return 0L
        return when {
            "b" in cleaned -> (num * 1_000_000_000).toLong()
            "m" in cleaned -> (num * 1_000_000).toLong()
            "k" in cleaned -> (num * 1_000).toLong()
            else -> num.toLong()
        }
    }

    private fun extractLastThumbUrl(arr: JSONArray?): String {
        if (arr == null || arr.length() == 0) return ""
        for (i in arr.length() - 1 downTo 0) {
            val u = arr.optJSONObject(i)?.optString("url").orEmpty()
            if (u.startsWith("http")) return u
        }
        return ""
    }

    private fun httpPostJson(
        url: String,
        jsonBody: String,
        headers: Map<String, String>
    ): String? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 10000
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) return null
        return conn.inputStream.bufferedReader().readText()
    }
}
