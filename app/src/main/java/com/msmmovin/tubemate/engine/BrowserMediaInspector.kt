package com.msmmovin.tubemate.engine

import android.webkit.URLUtil
import com.msmmovin.tubemate.data.model.IdmMediaChoice
import com.msmmovin.tubemate.data.model.MediaCategory
import com.msmmovin.tubemate.data.model.MediaExtractionResult
import com.msmmovin.tubemate.util.UrlAndFileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

data class DirectLinkHeaderInfo(
    val resolvedUrl: String,
    val fileName: String,
    val baseTitle: String,
    val extension: String,
    val mimeType: String,
    val sizeBytes: Long,
    val supportsResume: Boolean,
    val isHtmlPage: Boolean
)

data class SniffedStreamProbeInput(
    val url: String,
    val title: String,
    val extension: String,
    val mimeType: String,
    val isHls: Boolean,
    val host: String,
    val sizeBytes: Long = 0L,
    val userAgent: String = "",
    val referer: String = "",
    val cookie: String = ""
)

object BrowserMediaInspector {

    private val RESOLUTION_REGEX = Regex("RESOLUTION=(\\d+)x(\\d+)", RegexOption.IGNORE_CASE)
    private val BANDWIDTH_REGEX = Regex("(?:AVERAGE-)?BANDWIDTH=(\\d+)", RegexOption.IGNORE_CASE)
    private val NAME_REGEX = Regex("NAME=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
    private val EXTINF_REGEX = Regex("#EXTINF:([0-9]+(?:\\.[0-9]+)?)", RegexOption.IGNORE_CASE)
    private val QUALITY_HINT_REGEX = Regex(
        "(?:^|[._\\-/\\[(])(\\d{3,4}x\\d{3,4}|4k|2k|2160p|1440p|1080p|720p|480p|360p|240p|144p)(?:[._\\-/\\])]|$)",
        RegexOption.IGNORE_CASE
    )

    private val KNOWN_YTDLP_HOSTS = listOf(
        "youtube.com",
        "youtu.be",
        "instagram.com",
        "tiktok.com",
        "twitter.com",
        "x.com",
        "facebook.com",
        "fb.watch",
        "vimeo.com",
        "dailymotion.com",
        "reddit.com",
        "twitch.tv",
        "soundcloud.com"
    )

    fun isKnownYtDlpPlatform(url: String): Boolean {
        val host = runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")
        return KNOWN_YTDLP_HOSTS.any { it in host }
    }

    fun isExtractableSocialOrVideoPage(url: String): Boolean {
        return try {
            val uri = URI(url)
            val host = uri.host?.lowercase().orEmpty()
            val path = uri.path.orEmpty().lowercase().trim('/')
            when {
                "youtube.com" in host || "youtu.be" in host -> {
                    UrlAndFileUtils.isDownloadableYouTubePage(url)
                }
                "instagram.com" in host -> {
                    path.startsWith("reel") || path.startsWith("reels") ||
                        path.startsWith("p/") || path.startsWith("tv/") ||
                        "/reel/" in path || "/p/" in path
                }
                "tiktok.com" in host -> "/video/" in path || path.startsWith("t/")
                "x.com" in host || "twitter.com" in host -> "/status/" in path || "/i/status/" in path
                "facebook.com" in host || "fb.watch" in host -> {
                    "fb.watch" in host || "watch" in path || "/reel/" in path ||
                        "/videos/" in path || "share/v/" in path || "share/r/" in path
                }
                "vimeo.com" in host -> path.firstOrNull()?.isDigit() == true
                "dailymotion.com" in host -> path.startsWith("video/")
                else -> false
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun probeDirectAndHlsStreams(
        inputs: List<SniffedStreamProbeInput>
    ): List<IdmMediaChoice> = withContext(Dispatchers.IO) {
        if (inputs.isEmpty()) return@withContext emptyList()
        val semaphore = Semaphore(4)
        val expanded = coroutineScope {
            inputs.take(16).map { input ->
                async {
                    semaphore.withPermit {
                        probeSingleStream(input)
                    }
                }
            }.awaitAll().flatten()
        }

        // Deduplicate by normalized URL + quality label, keeping highest info / largest size first
        val unique = linkedMapOf<String, IdmMediaChoice>()
        expanded.forEach { choice ->
            val key = "${choice.streamUrl.substringBefore('#')}|${choice.label}|${choice.resolutionText}"
            val existing = unique[key]
            if (existing == null || choice.sizeBytes > existing.sizeBytes) {
                unique[key] = choice
            }
        }
        unique.values.sortedWith(
            compareBy<IdmMediaChoice> { it.isAudio }
                .thenByDescending { parseSortResolutionScore(it.resolutionText, it.label) }
                .thenByDescending { it.sizeBytes }
        )
    }

    fun fromYtDlpExtraction(extraction: MediaExtractionResult): List<IdmMediaChoice> {
        val allFormats = extraction.videoFormats + extraction.audioFormats
        return allFormats.mapIndexed { idx, fmt ->
            val sizeBytes = fmt.estimatedSizeBytes ?: 0L
            val resMatch = Regex("(\\d{3,4}x\\d{3,4})").find("${fmt.label} ${fmt.subtitle}")
            val heightFromLabel = Regex("(\\d{3,4})p", RegexOption.IGNORE_CASE).find(fmt.label)
                ?.groupValues?.getOrNull(1)?.toIntOrNull()
            val resolutionText = when {
                resMatch != null -> resMatch.groupValues[1]
                fmt.category == MediaCategory.AUDIO -> "Audio Track"
                heightFromLabel != null -> "${heightFromLabel}p"
                "4K" in fmt.label.uppercase() -> "2160p"
                "2K" in fmt.label.uppercase() -> "1440p"
                else -> fmt.subtitle.take(28)
            }
            val sizeLabel = if (sizeBytes > 0L) {
                UrlAndFileUtils.formatBytes(sizeBytes)
            } else {
                "Size Unknown"
            }
            IdmMediaChoice(
                id = "yt_${idx}_${fmt.id}",
                label = fmt.label,
                qualityBadge = resolutionText.ifBlank { fmt.extension.uppercase() },
                resolutionText = resolutionText,
                containerLabel = fmt.extension.uppercase().ifBlank { "MP4" },
                sizeLabel = sizeLabel,
                sizeBytes = sizeBytes,
                isAudio = fmt.category == MediaCategory.AUDIO,
                isHlsVariant = false,
                streamUrl = fmt.directVideoUrl ?: fmt.directAudioUrl ?: extraction.webpageUrl,
                extension = fmt.extension,
                ytFormatOption = fmt,
                ytExtractionResult = extraction
            )
        }
    }

    private fun probeSingleStream(input: SniffedStreamProbeInput): List<IdmMediaChoice> {
        if (input.isHls || ".m3u8" in input.url.lowercase()) {
            val hlsChoices = runCatching { probeM3u8Variants(input) }.getOrNull()
            if (!hlsChoices.isNullOrEmpty()) return hlsChoices
        }

        val resolvedSize = if (input.sizeBytes > 0L) {
            input.sizeBytes
        } else {
            runCatching { probeHttpContentLength(input.url, input.userAgent, input.referer, input.cookie) }
                .getOrDefault(0L)
        }
        val hintMatch = QUALITY_HINT_REGEX.find(input.url)?.groupValues?.getOrNull(1)
            ?: QUALITY_HINT_REGEX.find(input.title)?.groupValues?.getOrNull(1)
        val normalizedLabel = normalizeHintToLabel(hintMatch, input.extension, input.mimeType, input.isHls)
        val resolutionText = hintMatch?.lowercase()?.takeIf { it.isNotBlank() }
            ?: if (input.mimeType.startsWith("audio/", ignoreCase = true)) "Audio" else input.host
        val isAudio = input.mimeType.startsWith("audio/", ignoreCase = true) ||
            input.extension.lowercase() in setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav")
        val sizeText = if (resolvedSize > 0L) UrlAndFileUtils.formatBytes(resolvedSize) else "Tap to download"

        return listOf(
            IdmMediaChoice(
                id = "direct_${input.url.hashCode()}",
                label = normalizedLabel,
                qualityBadge = normalizedLabel,
                resolutionText = resolutionText,
                containerLabel = input.extension.uppercase().ifBlank { "MP4" },
                sizeLabel = sizeText,
                sizeBytes = resolvedSize,
                isAudio = isAudio,
                isHlsVariant = input.isHls,
                streamUrl = input.url,
                userAgent = input.userAgent,
                referer = input.referer,
                cookie = input.cookie,
                mimeType = input.mimeType,
                extension = input.extension
            )
        )
    }

    private fun probeM3u8Variants(input: SniffedStreamProbeInput): List<IdmMediaChoice> {
        val manifest = fetchSmallText(input.url, input.userAgent, input.referer, input.cookie) ?: return emptyList()
        val lines = manifest.lineSequence().map { it.trim() }.toList()
        val variants = mutableListOf<Triple<String, Int, String>>() // url, bandwidth, resolution/name

        var idx = 0
        while (idx < lines.size) {
            val line = lines[idx]
            if (line.startsWith("#EXT-X-STREAM-INF:", ignoreCase = true)) {
                val resMatch = RESOLUTION_REGEX.find(line)
                val bwMatch = BANDWIDTH_REGEX.find(line)
                val nameMatch = NAME_REGEX.find(line)
                val bandwidth = bwMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val width = resMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val height = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0

                var nextUriIdx = idx + 1
                while (nextUriIdx < lines.size && (lines[nextUriIdx].isBlank() || lines[nextUriIdx].startsWith("#"))) {
                    nextUriIdx++
                }
                if (nextUriIdx < lines.size) {
                    val resolvedUri = runCatching { URI(input.url).resolve(lines[nextUriIdx]).toString() }
                        .getOrDefault(lines[nextUriIdx])
                    val rawName = when {
                        width > 0 && height > 0 -> "${width}x${height}"
                        !nameMatch?.groupValues?.getOrNull(1).isNullOrBlank() -> nameMatch!!.groupValues[1]
                        else -> ""
                    }
                    variants.add(Triple(resolvedUri, bandwidth, rawName))
                }
                idx = nextUriIdx
            }
            idx++
        }

        if (variants.isEmpty()) {
            // Single media playlist: estimate total duration from EXTINF segments
            val durationSec = sumExtInfSeconds(lines)
            val durationText = if (durationSec >= 1.0) {
                UrlAndFileUtils.formatDuration(durationSec.toLong())
            } else {
                "HLS Stream"
            }
            return listOf(
                IdmMediaChoice(
                    id = "hls_single_${input.url.hashCode()}",
                    label = input.title.ifBlank { "HLS Video" }.take(36),
                    qualityBadge = "HLS MP4",
                    resolutionText = durationText,
                    containerLabel = "MP4",
                    sizeLabel = durationText,
                    sizeBytes = 0L,
                    isAudio = false,
                    isHlsVariant = true,
                    streamUrl = input.url,
                    userAgent = input.userAgent,
                    referer = input.referer,
                    cookie = input.cookie,
                    mimeType = "application/vnd.apple.mpegurl",
                    extension = "mp4"
                )
            )
        }

        // Probe first/smallest variant playlist quickly to get real total duration -> estimate byte size per quality
        val durationSec = runCatching {
            val probeUri = variants.minByOrNull { it.second }?.first ?: variants.first().first
            val subText = fetchSmallText(probeUri, input.userAgent, input.referer, input.cookie)
            if (subText != null) sumExtInfSeconds(subText.lineSequence().toList()) else 0.0
        }.getOrDefault(0.0)

        return variants.mapIndexed { i, (variantUrl, bandwidth, resName) ->
            val dims = Regex("(\\d+)x(\\d+)").find(resName)
            val w = dims?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val h = dims?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
            val friendlyLabel = formatResolutionLabel(w, h, resName, i)
            val resDetail = when {
                w > 0 && h > 0 -> "${w}x${h}"
                resName.isNotBlank() -> resName
                bandwidth > 0 -> "${bandwidth / 1000} kbps"
                else -> "HLS Stream"
            }
            val estBytes = if (durationSec > 1.0 && bandwidth > 0) {
                ((bandwidth.toDouble() / 8.0) * durationSec).toLong()
            } else {
                0L
            }
            val sizeLabel = when {
                estBytes > 0L -> "~${UrlAndFileUtils.formatBytes(estBytes)}"
                bandwidth > 0 -> "~${bandwidth / 1000} kbps"
                else -> "HLS MP4"
            }
            IdmMediaChoice(
                id = "hls_var_${i}_${variantUrl.hashCode()}",
                label = friendlyLabel,
                qualityBadge = resDetail,
                resolutionText = resDetail,
                containerLabel = "MP4",
                sizeLabel = sizeLabel,
                sizeBytes = estBytes,
                isAudio = false,
                isHlsVariant = true,
                streamUrl = variantUrl,
                userAgent = input.userAgent,
                referer = input.referer,
                cookie = input.cookie,
                mimeType = "application/vnd.apple.mpegurl",
                extension = "mp4"
            )
        }
    }

    private fun sumExtInfSeconds(lines: List<String>): Double {
        var total = 0.0
        for (line in lines) {
            val m = EXTINF_REGEX.find(line) ?: continue
            total += m.groupValues[1].toDoubleOrNull() ?: 0.0
        }
        return total
    }

    private fun formatResolutionLabel(width: Int, height: Int, fallbackName: String, index: Int): String {
        if (width > 0 && height > 0) {
            // Preserve exact non-16:9 / portrait dims (e.g., 768x1080) prominently as requested
            if (width < height || (width * 10 / height) !in 15..20) {
                return "${width}x${height}"
            }
            return when {
                height >= 2160 -> "4K Ultra HD"
                height >= 1440 -> "2K QHD"
                height >= 1080 -> "1080p Full HD"
                height >= 720 -> "720p HD"
                else -> "${height}p"
            }
        }
        return fallbackName.ifBlank { "Quality ${index + 1}" }
    }

    private fun normalizeHintToLabel(
        hint: String?,
        ext: String,
        mime: String,
        isHls: Boolean
    ): String {
        val clean = hint?.lowercase(Locale.US)?.trim().orEmpty()
        return when {
            clean == "2160p" || clean == "4k" -> "4K Ultra HD"
            clean == "1440p" || clean == "2k" -> "2K QHD"
            clean == "1080p" -> "1080p Full HD"
            clean == "720p" -> "720p HD"
            clean.endsWith("p") || "x" in clean -> clean
            mime.startsWith("audio/", ignoreCase = true) || ext.lowercase() in setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav") -> {
                "Audio ${ext.uppercase().ifBlank { "MP3" }}"
            }
            isHls -> "HLS Video"
            else -> "Video ${ext.uppercase().ifBlank { "MP4" }}"
        }
    }

    private fun parseSortResolutionScore(res: String, label: String): Int {
        val combined = "$res $label".lowercase()
        val dimMatch = Regex("(\\d+)x(\\d+)").find(combined)
        if (dimMatch != null) {
            val w = dimMatch.groupValues[1].toIntOrNull() ?: 0
            val h = dimMatch.groupValues[2].toIntOrNull() ?: 0
            return minOf(w, h).coerceAtLeast(1) * 10000 + maxOf(w, h)
        }
        val pMatch = Regex("(\\d{3,4})p").find(combined)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (pMatch != null) return pMatch * 10000
        return when {
            "4k" in combined -> 2160 * 10000
            "2k" in combined -> 1440 * 10000
            else -> 0
        }
    }

    private fun fetchSmallText(
        targetUrl: String,
        userAgent: String,
        referer: String,
        cookie: String
    ): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
                if (userAgent.isNotBlank()) setRequestProperty("User-Agent", userAgent)
                if (referer.isNotBlank()) setRequestProperty("Referer", referer)
                if (cookie.isNotBlank()) setRequestProperty("Cookie", cookie)
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader().use { reader ->
                val sb = StringBuilder()
                val buf = CharArray(8192)
                var total = 0
                while (total < 262_144) {
                    val read = reader.read(buf)
                    if (read <= 0) break
                    sb.append(buf, 0, read)
                    total += read
                }
                sb.toString()
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun probeHttpContentLength(
        targetUrl: String,
        userAgent: String,
        referer: String,
        cookie: String
    ): Long {
        // Attempt 1: fast HTTP HEAD
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 4500
                readTimeout = 4500
                instanceFollowRedirects = true
                if (userAgent.isNotBlank()) setRequestProperty("User-Agent", userAgent)
                if (referer.isNotBlank()) setRequestProperty("Referer", referer)
                if (cookie.isNotBlank()) setRequestProperty("Cookie", cookie)
            }
            val code = conn.responseCode
            val len = conn.getHeaderField("Content-Length")?.toLongOrNull() ?: conn.contentLengthLong
            if (code in 200..299 && len > 0L) {
                return len
            }
        } catch (_: Exception) {
        } finally {
            conn?.disconnect()
        }

        // Attempt 2: 1-byte Range GET when HEAD returns 405 or omits Content-Length
        var rangeConn: HttpURLConnection? = null
        return try {
            rangeConn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4500
                readTimeout = 4500
                instanceFollowRedirects = true
                setRequestProperty("Range", "bytes=0-0")
                if (userAgent.isNotBlank()) setRequestProperty("User-Agent", userAgent)
                if (referer.isNotBlank()) setRequestProperty("Referer", referer)
                if (cookie.isNotBlank()) setRequestProperty("Cookie", cookie)
            }
            val code = rangeConn.responseCode
            val contentRange = rangeConn.getHeaderField("Content-Range")
            val totalFromRange = contentRange?.substringAfterLast('/')?.trim()?.toLongOrNull()
            if (totalFromRange != null && totalFromRange > 0L) {
                totalFromRange
            } else if (code in 200..299) {
                val len = rangeConn.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
                if (len > 1L) len else 0L
            } else {
                0L
            }
        } catch (_: Exception) {
            0L
        } finally {
            rangeConn?.disconnect()
        }
    }

    suspend fun probeDirectLinkHeader(
        targetUrl: String,
        referer: String = "",
        userAgent: String = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36",
        cookie: String = ""
    ): Result<DirectLinkHeaderInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTarget = targetUrl.trim()
            if (!cleanTarget.startsWith("http://") && !cleanTarget.startsWith("https://")) {
                throw IllegalArgumentException("Invalid URL (must start with http:// or https://)")
            }

            var resolvedUrl = cleanTarget
            var code = -1
            var contentDisp = ""
            var mime = ""
            var acceptRanges = ""
            var totalBytes = -1L

            var conn: HttpURLConnection? = null
            try {
                conn = (URL(cleanTarget).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 7000
                    readTimeout = 7000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", userAgent)
                    setRequestProperty("Range", "bytes=0-0")
                    setRequestProperty("Accept", "*/*")
                    setRequestProperty("Accept-Encoding", "identity")
                    if (referer.isNotBlank()) setRequestProperty("Referer", referer)
                    if (cookie.isNotBlank()) setRequestProperty("Cookie", cookie)
                }
                code = conn.responseCode
                resolvedUrl = conn.url?.toString()?.takeIf { it.isNotBlank() } ?: cleanTarget

                if (code == 400 || code == 405 || code == 416 || code == 501) {
                    conn.disconnect()
                    conn = (URL(cleanTarget).openConnection() as HttpURLConnection).apply {
                        requestMethod = "HEAD"
                        connectTimeout = 7000
                        readTimeout = 7000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", userAgent)
                        if (referer.isNotBlank()) setRequestProperty("Referer", referer)
                        if (cookie.isNotBlank()) setRequestProperty("Cookie", cookie)
                    }
                    code = conn.responseCode
                    resolvedUrl = conn.url?.toString()?.takeIf { it.isNotBlank() } ?: resolvedUrl
                }

                if (code !in 200..299 && code != 206) {
                    throw IllegalStateException("Server returned HTTP $code")
                }

                contentDisp = conn.getHeaderField("Content-Disposition").orEmpty()
                mime = conn.contentType.orEmpty().substringBefore(';').trim().lowercase()
                acceptRanges = conn.getHeaderField("Accept-Ranges").orEmpty().trim()
                val cr = conn.getHeaderField("Content-Range")
                totalBytes = cr?.substringAfterLast('/')?.trim()?.toLongOrNull()
                    ?: if (code != 206) (conn.getHeaderField("Content-Length")?.toLongOrNull() ?: conn.contentLengthLong) else -1L
                if (totalBytes <= 0L && code == 206) {
                    val lenField = conn.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
                    if (lenField > 1L) totalBytes = lenField
                }
            } finally {
                conn?.disconnect()
            }

            val supportsResume = (code == 206 || acceptRanges.equals("bytes", ignoreCase = true)) && totalBytes > 0L
            val guessedFull = URLUtil.guessFileName(resolvedUrl, contentDisp, mime)
                .ifBlank { "download.bin" }
            val extFromUrl = resolvedUrl.substringBefore('?').substringBefore('#')
                .substringAfterLast('/', "").substringAfterLast('.', "")
                .lowercase().takeIf { it.length in 2..6 && it.all(Char::isLetterOrDigit) }.orEmpty()
            val guessedExt = guessedFull.substringAfterLast('.', "")
                .lowercase().takeIf { it.length in 2..6 && it.all(Char::isLetterOrDigit) }.orEmpty()
            val finalExt = when {
                guessedExt.isNotBlank() && guessedExt != "bin" -> guessedExt
                extFromUrl.isNotBlank() -> extFromUrl
                mime == "application/zip" -> "zip"
                mime == "application/x-iso9660-image" || ".iso" in resolvedUrl.lowercase() -> "iso"
                mime == "application/vnd.android.package-archive" -> "apk"
                mime == "application/pdf" -> "pdf"
                mime == "video/x-matroska" -> "mkv"
                mime.startsWith("video/") -> "mp4"
                mime.startsWith("audio/") -> "mp3"
                else -> guessedExt.ifBlank { "bin" }
            }
            val cleanBase = guessedFull.substringBeforeLast('.')
                .ifBlank { "Download_${System.currentTimeMillis() % 10000}" }
            val isHtml = mime == "text/html" || mime == "application/xhtml+xml"

            DirectLinkHeaderInfo(
                resolvedUrl = resolvedUrl,
                fileName = guessedFull,
                baseTitle = cleanBase,
                extension = finalExt,
                mimeType = mime,
                sizeBytes = totalBytes,
                supportsResume = supportsResume,
                isHtmlPage = isHtml
            )
        }
    }
}
