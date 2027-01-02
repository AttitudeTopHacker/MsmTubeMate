package com.msmmovin.tubemate.download

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.msmmovin.tubemate.data.model.MediaCategory
import com.msmmovin.tubemate.data.model.MediaFormatOption
import com.yausername.ffmpeg.FFmpeg
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

object DirectMediaDownloader {

    class LowStoragePauseException(val freeMb: Long) : IllegalStateException("Low storage: $freeMb MB left")

    private const val BUFFER_BYTES = 64 * 1024
    private const val CHUNK_BYTES = 2L * 1024L * 1024L // 2 MB GoogleVideo range chunks
    private const val STORAGE_CHECK_STEP_BYTES = 10L * 1024L * 1024L // Only 1 StatFs syscall per 10 MB
    private const val MULTI_CONN_MIN_BYTES = 4L * 1024L * 1024L
    private const val CONCURRENT_CHUNKS = 3
    private val ffmpegMergeSemaphore = Semaphore(2, true)
    private const val DEFAULT_UA =
        "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"

    fun download(
        context: Context,
        format: MediaFormatOption,
        stagingDir: File,
        safeTitle: String,
        isCanceled: () -> Boolean,
        checkLowStorageMb: (() -> Long?)? = null,
        onProgress: (
            progress01: Float,
            downloadedBytes: Long,
            totalBytes: Long,
            speedText: String,
            etaSeconds: Long,
            stageDetail: String
        ) -> Unit
    ): File {
        val ua = format.directUserAgent?.takeIf { it.isNotBlank() } ?: DEFAULT_UA
        val referer = format.directReferer?.takeIf { it.isNotBlank() }
        val cookie = format.directCookie?.takeIf { it.isNotBlank() }

        if (format.category == MediaCategory.AUDIO) {
            val audioUrl = format.directAudioUrl
                ?: throw IllegalStateException("No direct audio stream available")
            val mimeLower = format.directAudioMimeType.orEmpty().lowercase()
            val extLower = format.extension.lowercase()
            val audioInExt = when {
                "webm" in mimeLower || extLower == "webm" -> "webm"
                "mp3" in mimeLower || "mpeg" in mimeLower || extLower == "mp3" -> "mp3"
                "aac" in mimeLower || extLower == "aac" -> "aac"
                "ogg" in mimeLower || extLower == "ogg" -> "ogg"
                "opus" in mimeLower || extLower == "opus" -> "opus"
                "flac" in mimeLower || extLower == "flac" -> "flac"
                "wav" in mimeLower || extLower == "wav" -> "wav"
                else -> "m4a"
            }
            val rawAudio = File(stagingDir, "${safeTitle}_raw.$audioInExt")
            downloadChunkedWithResume(
                url = audioUrl,
                userAgent = ua,
                referer = referer,
                cookie = cookie,
                destFile = rawAudio,
                isCanceled = isCanceled,
                checkLowStorageMb = checkLowStorageMb
            ) { pct, done, total, speed, eta ->
                onProgress((pct * 0.88f).coerceIn(0.03f, 0.88f), done, total, speed, eta, "Downloading audio")
            }

            if (extLower.isNotBlank() && audioInExt == extLower) {
                val outDirect = File(stagingDir, "$safeTitle.$extLower")
                rawAudio.renameTo(outDirect)
                if (!outDirect.exists() || outDirect.length() == 0L) {
                    throw IllegalStateException("Audio file empty")
                }
                return outDirect
            }

            val rawLen = rawAudio.length()
            if (format.extension.equals("m4a", ignoreCase = true)) {
                onProgress(0.92f, rawLen, rawLen, "", -1L, "Converting audio...")
                val outM4a = File(stagingDir, "$safeTitle.m4a")
                runFfmpeg(
                    context = context,
                    args = listOf("-y", "-i", rawAudio.absolutePath, "-vn", "-c:a", "aac", "-b:a", "192k", outM4a.absolutePath)
                )
                rawAudio.delete()
                if (!outM4a.exists() || outM4a.length() == 0L) {
                    throw IllegalStateException("M4A conversion failed")
                }
                return outM4a
            }

            onProgress(0.92f, rawLen, rawLen, "", -1L, "Converting to MP3...")
            val outMp3 = File(stagingDir, "$safeTitle.mp3")
            val bitrate = format.audioQualityArg ?: "128K"
            runFfmpeg(
                context = context,
                args = listOf("-y", "-i", rawAudio.absolutePath, "-vn", "-c:a", "libmp3lame", "-b:a", bitrate, outMp3.absolutePath)
            )
            rawAudio.delete()
            if (!outMp3.exists() || outMp3.length() == 0L) {
                throw IllegalStateException("MP3 conversion failed")
            }
            return outMp3
        }

        // VIDEO
        val videoUrl = format.directVideoUrl
            ?: throw IllegalStateException("No direct video stream available")
        val audioUrl = format.directAudioUrl
        val videoIsWebm = "webm" in format.directVideoMimeType.orEmpty().lowercase() ||
            format.extension.equals("webm", ignoreCase = true)

        if (audioUrl.isNullOrBlank()) {
            val combinedExt = if (videoIsWebm) "webm" else format.extension.ifBlank { "mp4" }
            val outCombined = File(stagingDir, "$safeTitle.$combinedExt")
            downloadChunkedWithResume(
                url = videoUrl,
                userAgent = ua,
                referer = referer,
                cookie = cookie,
                destFile = outCombined,
                isCanceled = isCanceled,
                checkLowStorageMb = checkLowStorageMb
            ) { pct, done, total, speed, eta ->
                onProgress(pct.coerceIn(0.03f, 0.98f), done, total, speed, eta, "Downloading file")
            }
            if (!outCombined.exists() || outCombined.length() == 0L) {
                throw IllegalStateException("Downloaded file is empty")
            }
            return outCombined
        }

        // Separate video + audio streams
        val videoExt = if (videoIsWebm) "webm" else "mp4"
        val audioIsWebm = "webm" in format.directAudioMimeType.orEmpty().lowercase()
        val audioExt = if (audioIsWebm) "webm" else "m4a"
        val targetExt = when {
            videoExt == "webm" && audioExt == "webm" -> "webm"
            format.extension.equals("webm", ignoreCase = true) && videoExt == "webm" -> "webm"
            else -> "mp4"
        }

        val videoPart = File(stagingDir, "${safeTitle}_video.$videoExt")
        val audioPart = File(stagingDir, "${safeTitle}_audio.$audioExt")
        val outFile = File(stagingDir, "$safeTitle.$targetExt")

        downloadChunkedWithResume(
            url = videoUrl,
            userAgent = ua,
            referer = referer,
            cookie = cookie,
            destFile = videoPart,
            isCanceled = isCanceled,
            checkLowStorageMb = checkLowStorageMb
        ) { pct, done, total, speed, eta ->
            onProgress((0.03f + pct * 0.75f).coerceIn(0.03f, 0.78f), done, total, speed, eta, "Downloading video")
        }

        val videoBytes = videoPart.length()
        downloadChunkedWithResume(
            url = audioUrl,
            userAgent = ua,
            referer = referer,
            cookie = cookie,
            destFile = audioPart,
            isCanceled = isCanceled,
            checkLowStorageMb = checkLowStorageMb
        ) { pct, done, total, speed, eta ->
            val combinedTotal = if (total > 0L) videoBytes + total else videoBytes
            onProgress(
                (0.78f + pct * 0.14f).coerceIn(0.78f, 0.92f),
                videoBytes + done,
                combinedTotal,
                speed,
                eta,
                "Downloading audio"
            )
        }

        val combinedSize = videoPart.length() + audioPart.length()
        onProgress(0.94f, combinedSize, combinedSize, "", -1L, "Merging Video & Audio...")

        // Primary: FFmpeg copy preserves exact B-frame timestamps & native container (zero lag!)
        val copyArgs = buildList {
            add("-y")
            add("-i"); add(videoPart.absolutePath)
            add("-i"); add(audioPart.absolutePath)
            add("-c"); add("copy")
            if (targetExt == "mp4") {
                add("-movflags"); add("+faststart")
            }
            add(outFile.absolutePath)
        }
        var mergedOk = runCatching {
            runFfmpeg(context = context, args = copyArgs)
            outFile.exists() && outFile.length() > 0L
        }.getOrDefault(false)

        if (!mergedOk) {
            outFile.delete()
            val compatArgs = buildList {
                add("-y")
                add("-i"); add(videoPart.absolutePath)
                add("-i"); add(audioPart.absolutePath)
                add("-c:v"); add("copy")
                add("-c:a"); add(if (targetExt == "webm") "libopus" else "aac")
                if (targetExt == "mp4") {
                    add("-movflags"); add("+faststart")
                }
                add(outFile.absolutePath)
            }
            mergedOk = runCatching {
                runFfmpeg(context = context, args = compatArgs)
                outFile.exists() && outFile.length() > 0L
            }.getOrDefault(false)
        }

        // Last-resort Android MediaMuxer fallback when source video is MP4 H.264/HEVC + M4A AAC
        if (!mergedOk && targetExt == "mp4" && videoExt == "mp4" && audioExt == "m4a") {
            outFile.delete()
            runCatching {
                muxMp4AndM4a(videoPart, audioPart, outFile)
            }
        }

        videoPart.delete()
        audioPart.delete()
        if (!outFile.exists() || outFile.length() == 0L) {
            throw IllegalStateException("Merged video output missing")
        }
        return outFile
    }

    private fun downloadChunkedWithResume(
        url: String,
        userAgent: String,
        referer: String?,
        cookie: String?,
        destFile: File,
        isCanceled: () -> Boolean,
        checkLowStorageMb: (() -> Long?)? = null,
        onProgress: (pct01: Float, downloadedBytes: Long, totalBytes: Long, speedText: String, etaSeconds: Long) -> Unit
    ) {
        destFile.parentFile?.mkdirs()
        if (destFile.exists()) destFile.delete()

        val startMs = System.currentTimeMillis()
        val emitLock = Any()
        var lastEmitMs = 0L
        var lastEmittedBytes = 0L
        var nextStorageCheckBytes = STORAGE_CHECK_STEP_BYTES
        val downloaded = AtomicLong(0L)

        fun emitStats(totalBytes: Long, force: Boolean = false) {
            synchronized(emitLock) {
                val now = System.currentTimeMillis()
                if (!force && now - lastEmitMs < 260L) return
                val done = downloaded.get()
                if (!force && done < lastEmittedBytes) return
                lastEmitMs = now
                lastEmittedBytes = done

                if (!force && checkLowStorageMb != null && done >= nextStorageCheckBytes) {
                    nextStorageCheckBytes = done + STORAGE_CHECK_STEP_BYTES
                    val lowFreeMb = checkLowStorageMb.invoke()
                    if (lowFreeMb != null) {
                        throw LowStoragePauseException(lowFreeMb)
                    }
                }

                val elapsedSec = maxOf(0.25, (now - startMs) / 1000.0)
                val bytesPerSec = done.toDouble() / elapsedSec
                val speedText = if (done > 32 * 1024L) formatTransferSpeed(bytesPerSec) else ""
                val pct = if (totalBytes > 0L) (done.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0.35f
                val eta = if (totalBytes > 0L && bytesPerSec > 2048.0) {
                    ((totalBytes - done).coerceAtLeast(0L) / bytesPerSec).toLong().coerceAtLeast(1L)
                } else -1L
                onProgress(pct, done, maxOf(0L, totalBytes), speedText, eta)
            }
        }

        // Probe and stream Chunk 0 with 2MB Range header; fall back cleanly to plain GET if third-party server rejects Range
        val firstEnd = CHUNK_BYTES - 1L
        var firstConn = openRangeConnection(url, userAgent, referer, cookie, rangeStart = 0L, rangeEnd = firstEnd)
        var code = firstConn.responseCode
        if (code == 400 || code == 416 || code == 501) {
            firstConn.disconnect()
            firstConn = openRangeConnection(url, userAgent, referer, cookie, rangeStart = null, rangeEnd = null)
            code = firstConn.responseCode
        }
        val totalBytes: Long

        try {
            if (code !in 200..299 && code != 206) {
                throw IllegalStateException("HTTP $code")
            }

            val respContentType = firstConn.contentType.orEmpty().lowercase()
            if (respContentType.startsWith("text/html") && !destFile.extension.equals("html", ignoreCase = true)) {
                throw IllegalStateException("Link returned an HTML page instead of downloadable media")
            }

            totalBytes = if (code == 206) {
                parseContentRangeTotal(firstConn.getHeaderField("Content-Range"))
                    ?: firstConn.getHeaderField("Content-Length")?.toLongOrNull()
                    ?: -1L
            } else {
                firstConn.getHeaderField("Content-Length")?.toLongOrNull()
                    ?: firstConn.contentLength.toLong().takeIf { it > 0L }
                    ?: -1L
            }

            val buf = ByteArray(BUFFER_BYTES)
            firstConn.inputStream.use { input ->
                FileOutputStream(destFile, false).use { output ->
                    while (true) {
                        if (isCanceled()) throw IllegalStateException("Canceled")
                        val n = input.read(buf)
                        if (n < 0) break
                        if (n > 0) {
                            output.write(buf, 0, n)
                            downloaded.addAndGet(n.toLong())
                            emitStats(totalBytes)
                        }
                    }
                }
            }
        } finally {
            firstConn.disconnect()
        }

        val initialWritten = downloaded.get()
        if (code == 206 && totalBytes > initialWritten) {
            RandomAccessFile(destFile, "rw").use { it.setLength(totalBytes) }

            val chunkQueue = ConcurrentLinkedQueue<Pair<Long, Long>>()
            var cursor = initialWritten
            while (cursor < totalBytes) {
                val chunkEnd = minOf(totalBytes - 1L, cursor + CHUNK_BYTES - 1L)
                chunkQueue.add(cursor to chunkEnd)
                cursor = chunkEnd + 1L
            }

            val workerCount = if (totalBytes >= MULTI_CONN_MIN_BYTES && chunkQueue.size > 1) {
                minOf(CONCURRENT_CHUNKS, chunkQueue.size)
            } else 1

            val failure = AtomicReference<Throwable?>(null)
            if (workerCount == 1) {
                while (failure.get() == null && !isCanceled()) {
                    val range = chunkQueue.poll() ?: break
                    try {
                        downloadSingleRangeChunk(
                            url = url,
                            userAgent = userAgent,
                            referer = referer,
                            cookie = cookie,
                            destFile = destFile,
                            rangeStart = range.first,
                            rangeEnd = range.second,
                            isCanceled = isCanceled,
                            onBytesAdded = { added ->
                                downloaded.addAndGet(added)
                                emitStats(totalBytes)
                            }
                        )
                    } catch (t: Throwable) {
                        failure.compareAndSet(null, t)
                    }
                }
            } else {
                val executor = Executors.newFixedThreadPool(workerCount)
                try {
                    val futures = (0 until workerCount).map {
                        executor.submit {
                            while (failure.get() == null && !isCanceled()) {
                                val range = chunkQueue.poll() ?: break
                                try {
                                    downloadSingleRangeChunk(
                                        url = url,
                                        userAgent = userAgent,
                                        referer = referer,
                                        cookie = cookie,
                                        destFile = destFile,
                                        rangeStart = range.first,
                                        rangeEnd = range.second,
                                        isCanceled = isCanceled,
                                        onBytesAdded = { added ->
                                            downloaded.addAndGet(added)
                                            emitStats(totalBytes)
                                        }
                                    )
                                } catch (t: Throwable) {
                                    failure.compareAndSet(null, t)
                                    break
                                }
                            }
                        }
                    }
                    futures.forEach { f ->
                        runCatching { f.get() }.onFailure { failure.compareAndSet(null, it) }
                    }
                } finally {
                    executor.shutdownNow()
                }
            }

            if (isCanceled()) throw IllegalStateException("Canceled")
            failure.get()?.let { throw it }
        }

        emitStats(totalBytes, force = true)
    }

    private fun downloadSingleRangeChunk(
        url: String,
        userAgent: String,
        referer: String?,
        cookie: String?,
        destFile: File,
        rangeStart: Long,
        rangeEnd: Long,
        isCanceled: () -> Boolean,
        onBytesAdded: (Long) -> Unit
    ) {
        var offsetInChunk = 0L
        val expectedBytes = (rangeEnd - rangeStart) + 1L
        var retries = 0

        while (offsetInChunk < expectedBytes) {
            if (isCanceled()) throw IllegalStateException("Canceled")
            val reqStart = rangeStart + offsetInChunk
            val conn = openRangeConnection(url, userAgent, referer, cookie, reqStart, rangeEnd)
            try {
                val code = conn.responseCode
                if (code !in 200..299 && code != 206) {
                    throw IllegalStateException("HTTP $code")
                }
                val buf = ByteArray(BUFFER_BYTES)
                RandomAccessFile(destFile, "rw").use { raf ->
                    raf.seek(reqStart)
                    conn.inputStream.use { input ->
                        while (offsetInChunk < expectedBytes) {
                            if (isCanceled()) throw IllegalStateException("Canceled")
                            val remaining = (expectedBytes - offsetInChunk).toInt()
                            val n = input.read(buf, 0, minOf(buf.size, remaining))
                            if (n < 0) break
                            if (n > 0) {
                                raf.write(buf, 0, n)
                                offsetInChunk += n
                                onBytesAdded(n.toLong())
                            }
                        }
                    }
                }
                if (offsetInChunk < expectedBytes) {
                    throw IllegalStateException("Truncated chunk at $offsetInChunk/$expectedBytes")
                }
            } catch (t: Throwable) {
                if (isCanceled() || retries >= 2 || isNonRetryableHttp(t)) {
                    throw t
                }
                retries++
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun openRangeConnection(
        url: String,
        userAgent: String,
        referer: String?,
        cookie: String?,
        rangeStart: Long?,
        rangeEnd: Long?
    ): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 9000
            readTimeout = 15000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", userAgent)
            if (!referer.isNullOrBlank()) {
                setRequestProperty("Referer", referer)
            }
            if (!cookie.isNullOrBlank()) {
                setRequestProperty("Cookie", cookie)
            }
            setRequestProperty("Accept", "*/*")
            setRequestProperty("Accept-Encoding", "identity")
            if (rangeStart != null) {
                val rangeSpec = if (rangeEnd != null) "bytes=$rangeStart-$rangeEnd" else "bytes=$rangeStart-"
                setRequestProperty("Range", rangeSpec)
            }
        }
    }

    private fun parseContentRangeTotal(contentRange: String?): Long? {
        if (contentRange.isNullOrBlank() || '/' !in contentRange) return null
        return contentRange.substringAfterLast('/').trim().toLongOrNull()?.takeIf { it > 0L }
    }

    private fun isNonRetryableHttp(t: Throwable): Boolean {
        if (t is LowStoragePauseException) return true
        val msg = t.message.orEmpty()
        return "HTTP 401" in msg || "HTTP 403" in msg || "HTTP 404" in msg || "HTTP 410" in msg || "HTTP 429" in msg
    }

    private fun formatTransferSpeed(bytesPerSec: Double): String {
        if (bytesPerSec <= 0.0) return ""
        val mb = bytesPerSec / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB/s", mb)
        } else {
            String.format(Locale.US, "%.0f KB/s", maxOf(1.0, bytesPerSec / 1024.0))
        }
    }

    private fun muxMp4AndM4a(videoFile: File, audioFile: File, outFile: File) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            var videoFormat: MediaFormat? = null
            var videoTrackIndex = -1
            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime == MediaFormat.MIMETYPE_VIDEO_AVC || mime == MediaFormat.MIMETYPE_VIDEO_HEVC) {
                    videoTrackIndex = i
                    videoFormat = fmt
                    break
                }
            }

            var audioFormat: MediaFormat? = null
            var audioTrackIndex = -1
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime == MediaFormat.MIMETYPE_AUDIO_AAC) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }

            if (videoFormat == null || audioFormat == null || videoTrackIndex < 0 || audioTrackIndex < 0) {
                throw IllegalStateException("Unsupported codec for MediaMuxer")
            }

            videoExtractor.selectTrack(videoTrackIndex)
            audioExtractor.selectTrack(audioTrackIndex)

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxVideoTrack = muxer.addTrack(videoFormat)
            val muxAudioTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val maxBuf = maxOf(
                1024 * 1024,
                if (videoFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) videoFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0,
                if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
            )
            val buffer = ByteBuffer.allocateDirect(maxBuf)
            val info = MediaCodec.BufferInfo()

            fun writeSamples(extractor: MediaExtractor, targetTrack: Int) {
                var lastPts = -1L
                while (true) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    val rawPts = extractor.sampleTime.coerceAtLeast(0L)
                    val safePts = if (rawPts <= lastPts) lastPts + 1L else rawPts
                    lastPts = safePts
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = safePts
                    info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    muxer.writeSampleData(targetTrack, buffer, info)
                    extractor.advance()
                }
            }

            writeSamples(videoExtractor, muxVideoTrack)
            writeSamples(audioExtractor, muxAudioTrack)
            muxer.stop()
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun runFfmpeg(context: Context, args: List<String>) {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val packagesDir = File(context.noBackupFilesDir, "youtubedl-android/packages")
        val ffmpegUsrLib = File(packagesDir, "ffmpeg/usr/lib")
        val pythonUsrLib = File(packagesDir, "python/usr/lib")
        val extractedFfmpegBin = File(packagesDir, "ffmpeg/usr/bin/ffmpeg")

        if (!ffmpegUsrLib.exists() && !extractedFfmpegBin.exists()) {
            runCatching { FFmpeg.getInstance().init(context) }
        }

        val ffmpegBin = listOf(
            File(nativeDir, "libffmpeg.so"),
            extractedFfmpegBin
        ).firstOrNull { it.exists() }
            ?: throw IllegalStateException("FFmpeg binary missing")

        val libPaths = buildList {
            add(nativeDir)
            if (ffmpegUsrLib.isDirectory) add(ffmpegUsrLib.absolutePath)
            if (pythonUsrLib.isDirectory) add(pythonUsrLib.absolutePath)
            System.getenv("LD_LIBRARY_PATH")?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.distinct().joinToString(":")

        ffmpegMergeSemaphore.acquire()
        try {
            val cmd = listOf(ffmpegBin.absolutePath) + args
            val pb = ProcessBuilder(cmd).redirectErrorStream(true)
            pb.environment()["LD_LIBRARY_PATH"] = libPaths
            val proc = pb.start()
            val output = proc.inputStream.bufferedReader().readText()
            val exitCode = proc.waitFor()
            if (exitCode != 0) {
                val tail = output.lineSequence().filter { it.isNotBlank() }.toList().takeLast(3).joinToString(" | ")
                throw IllegalStateException("FFmpeg exit $exitCode: $tail")
            }
        } finally {
            ffmpegMergeSemaphore.release()
        }
    }
}
