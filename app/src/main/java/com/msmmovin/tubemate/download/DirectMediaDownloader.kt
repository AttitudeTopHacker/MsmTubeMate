package com.msmmovin.tubemate.download

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.msmmovin.tubemate.data.model.MediaCategory
import com.msmmovin.tubemate.data.model.MediaFormatOption
import com.yausername.ffmpeg.FFmpeg
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

object DirectMediaDownloader {

    class LowStoragePauseException(val freeMb: Long) : IllegalStateException("Low storage: $freeMb MB left")
    class UserPausedException : IllegalStateException("Paused by user")

    private const val BUFFER_BYTES = 256 * 1024 // High-throughput 256 KB buffer
    private const val STORAGE_CHECK_STEP_BYTES = 10L * 1024L * 1024L // 1 StatFs check per 10 MB
    private const val MIN_WORK_STEAL_BYTES = 2L * 1024L * 1024L
    private const val STEAL_SAFE_MARGIN_BYTES = 1024L * 1024L
    private const val CHECKPOINT_INTERVAL_MS = 1000L
    private val ffmpegMergeSemaphore = Semaphore(2, true)
    private const val DEFAULT_UA =
        "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"

    private val sharedHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(40, 90, TimeUnit.SECONDS))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private class SegmentSlice(
        var start: Long,
        var current: Long,
        var endInclusive: Long,
        var active: Boolean = false
    )

    fun download(
        context: Context,
        format: MediaFormatOption,
        stagingDir: File,
        safeTitle: String,
        requestedChannels: Int = 8,
        isCanceled: () -> Boolean,
        isPaused: () -> Boolean = { false },
        checkLowStorageMb: (() -> Long?)? = null,
        onCapabilitiesDetected: ((supportsResume: Boolean, activeChannels: Int, totalBytes: Long) -> Unit)? = null,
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
                requestedChannels = requestedChannels,
                isCanceled = isCanceled,
                isPaused = isPaused,
                checkLowStorageMb = checkLowStorageMb,
                onCapabilitiesDetected = onCapabilitiesDetected
            ) { pct, done, total, speed, eta ->
                onProgress((pct * 0.88f).coerceIn(0.03f, 0.88f), done, total, speed, eta, "Downloading audio")
            }

            if (extLower.isNotBlank() && audioInExt == extLower) {
                val outDirect = File(stagingDir, "$safeTitle.$extLower")
                if (outDirect.exists()) outDirect.delete()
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

        // VIDEO OR GENERAL FILE (MP4, MKV, ISO, ZIP, APK, PDF, etc.)
        val videoUrl = format.directVideoUrl
            ?: throw IllegalStateException("No direct stream available")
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
                requestedChannels = requestedChannels,
                isCanceled = isCanceled,
                isPaused = isPaused,
                checkLowStorageMb = checkLowStorageMb,
                onCapabilitiesDetected = onCapabilitiesDetected
            ) { pct, done, total, speed, eta ->
                onProgress(pct.coerceIn(0.02f, 0.99f), done, total, speed, eta, "Downloading")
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

        if (!videoPart.exists() || videoPart.length() == 0L) {
            downloadChunkedWithResume(
                url = videoUrl,
                userAgent = ua,
                referer = referer,
                cookie = cookie,
                destFile = videoPart,
                requestedChannels = requestedChannels,
                isCanceled = isCanceled,
                isPaused = isPaused,
                checkLowStorageMb = checkLowStorageMb,
                onCapabilitiesDetected = onCapabilitiesDetected
            ) { pct, done, total, speed, eta ->
                onProgress((0.03f + pct * 0.75f).coerceIn(0.03f, 0.78f), done, total, speed, eta, "Downloading video")
            }
        }

        val videoBytes = videoPart.length()
        if (!audioPart.exists() || audioPart.length() == 0L) {
            downloadChunkedWithResume(
                url = audioUrl,
                userAgent = ua,
                referer = referer,
                cookie = cookie,
                destFile = audioPart,
                requestedChannels = requestedChannels,
                isCanceled = isCanceled,
                isPaused = isPaused,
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
        }

        val combinedSize = videoPart.length() + audioPart.length()
        onProgress(0.94f, combinedSize, combinedSize, "", -1L, "Merging Video & Audio...")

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
        requestedChannels: Int,
        isCanceled: () -> Boolean,
        isPaused: () -> Boolean,
        checkLowStorageMb: (() -> Long?)? = null,
        onCapabilitiesDetected: ((supportsResume: Boolean, activeChannels: Int, totalBytes: Long) -> Unit)? = null,
        onProgress: (pct01: Float, downloadedBytes: Long, totalBytes: Long, speedText: String, etaSeconds: Long) -> Unit
    ) {
        destFile.parentFile?.mkdirs()
        if (destFile.exists() && destFile.length() > 0L) {
            val len = destFile.length()
            onProgress(1f, len, len, "", 0L)
            return
        }

        val partFile = File(destFile.parentFile, "${destFile.name}.part")
        val segFile = File(destFile.parentFile, "${destFile.name}.seg.json")

        val restored = loadSegmentCheckpoint(segFile, partFile, url)
        var effectiveUrl = url
        var totalBytes: Long
        var supportsResume: Boolean
        val segments: MutableList<SegmentSlice>
        var fallbackOpenResponse: Response? = null

        if (restored != null) {
            effectiveUrl = restored.first
            totalBytes = restored.second
            segments = restored.third
            supportsResume = totalBytes > 0L
        } else {
            partFile.delete()
            segFile.delete()

            // Single probe GET Range 0-0 determines HTTP 206 resume capability, size, final redirected URL, or non-resumable 200 stream
            var probeResp = executeOkHttpGet(effectiveUrl, userAgent, referer, cookie, rangeStart = 0L, rangeEnd = 0L)
            var probeCode = probeResp.code
            if (probeCode == 400 || probeCode == 416 || probeCode == 501) {
                probeResp.close()
                probeResp = executeOkHttpGet(effectiveUrl, userAgent, referer, cookie, rangeStart = null, rangeEnd = null)
                probeCode = probeResp.code
            }

            if (probeCode !in 200..299 && probeCode != 206) {
                probeResp.close()
                throw IllegalStateException("HTTP $probeCode")
            }

            val respContentType = probeResp.header("Content-Type").orEmpty().lowercase()
            if (respContentType.startsWith("text/html") && !destFile.extension.equals("html", ignoreCase = true)) {
                probeResp.close()
                throw IllegalStateException("Link returned an HTML webpage instead of downloadable file")
            }

            effectiveUrl = probeResp.request.url.toString()

            if (probeCode == 206) {
                val crTotal = parseContentRangeTotal(probeResp.header("Content-Range")) ?: -1L
                probeResp.close()
                if (crTotal > 0L) {
                    totalBytes = crTotal
                    supportsResume = true
                    val initialWorkers = chooseInitialChannels(requestedChannels, totalBytes)
                    segments = partitionInitialSegments(totalBytes, initialWorkers)
                } else {
                    // Range 206 without known total size -> fallback to single stream
                    supportsResume = false
                    totalBytes = -1L
                    fallbackOpenResponse = executeOkHttpGet(effectiveUrl, userAgent, referer, cookie, rangeStart = null, rangeEnd = null)
                    segments = mutableListOf()
                }
            } else {
                // Server returned 200 (ignores Range -> No Resume, keep stream open directly!)
                supportsResume = false
                totalBytes = probeResp.header("Content-Length")?.toLongOrNull()
                    ?: probeResp.body?.contentLength()?.takeIf { it > 0L }
                    ?: -1L
                fallbackOpenResponse = probeResp
                segments = mutableListOf()
            }
        }

        // Handle non-resumable single-channel stream directly
        if (!supportsResume || totalBytes <= 0L) {
            onCapabilitiesDetected?.invoke(false, 1, maxOf(0L, totalBytes))
            streamSingleNonResumable(
                openResponse = fallbackOpenResponse
                    ?: executeOkHttpGet(effectiveUrl, userAgent, referer, cookie, rangeStart = null, rangeEnd = null),
                partFile = partFile,
                destFile = destFile,
                totalBytes = totalBytes,
                isCanceled = isCanceled,
                isPaused = isPaused,
                checkLowStorageMb = checkLowStorageMb,
                onProgress = onProgress
            )
            return
        }

        fallbackOpenResponse?.close()

        val isGoogleVideo = "googlevideo.com" in effectiveUrl.lowercase() || "googlevideo.com" in url.lowercase()
        val effectiveRequested = if (isGoogleVideo) {
            if (requestedChannels == 0) 4 else minOf(requestedChannels, 4)
        } else {
            requestedChannels
        }
        val initialTargetChannels = chooseInitialChannels(effectiveRequested, totalBytes)
        val maxChannelsCap = when {
            isGoogleVideo -> minOf(4, initialTargetChannels)
            requestedChannels == 0 -> minOf(16, maxOf(initialTargetChannels, (totalBytes / (2L * 1024L * 1024L)).toInt()))
            else -> initialTargetChannels
        }

        val segLock = Any()
        val alreadyDoneBytes = computeAlreadyDownloaded(totalBytes, segments)
        val downloaded = AtomicLong(alreadyDoneBytes)
        val sessionBytesCounter = AtomicLong(0L)
        val startMs = System.currentTimeMillis()
        val emitLock = Any()
        var lastEmitMs = 0L
        var lastEmittedBytes = alreadyDoneBytes
        var nextStorageCheckBytes = alreadyDoneBytes + STORAGE_CHECK_STEP_BYTES

        val initialReportedChannels = maxOf(1, minOf(initialTargetChannels, segments.count { it.current <= it.endInclusive }.coerceAtLeast(1)))
        onCapabilitiesDetected?.invoke(true, initialReportedChannels, totalBytes)

        fun emitStats(force: Boolean = false) {
            synchronized(emitLock) {
                val now = System.currentTimeMillis()
                if (!force && now - lastEmitMs < 240L) return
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
                val sessionDone = sessionBytesCounter.get()
                val bytesPerSec = sessionDone.toDouble() / elapsedSec
                val speedText = if (sessionDone > 32 * 1024L) formatTransferSpeed(bytesPerSec) else ""
                val pct = (done.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                val eta = if (bytesPerSec > 2048.0) {
                    ((totalBytes - done).coerceAtLeast(0L) / bytesPerSec).toLong().coerceAtLeast(1L)
                } else -1L
                onProgress(pct, done, totalBytes, speedText, eta)
            }
        }

        // Fast check if checkpoint already had 100% written
        if (alreadyDoneBytes >= totalBytes) {
            segFile.delete()
            if (destFile.exists()) destFile.delete()
            if (!partFile.renameTo(destFile)) {
                partFile.copyTo(destFile, overwrite = true)
                partFile.delete()
            }
            emitStats(force = true)
            return
        }

        emitStats(force = true)

        val failureRef = AtomicReference<Throwable?>(null)
        val throttled = AtomicBoolean(false)
        val allowedWorkerCeiling = AtomicInteger(initialTargetChannels)
        val activeWorkers = AtomicInteger(0)
        val spawnedWorkers = AtomicInteger(0)
        val workerExecutor = Executors.newCachedThreadPool()
        val workerFutures = CopyOnWriteArrayList<java.util.concurrent.Future<*>>()

        fun spawnWorkerThread() {
            val workerIdx = spawnedWorkers.incrementAndGet()
            val f = workerExecutor.submit {
                activeWorkers.incrementAndGet()
                try {
                    RandomAccessFile(partFile, "rw").use { raf ->
                        val fileChannel = raf.channel
                        val buf = ByteArray(BUFFER_BYTES)

                        while (failureRef.get() == null && !isCanceled() && !isPaused()) {
                            if (activeWorkers.get() > allowedWorkerCeiling.get()) {
                                break
                            }

                            var assignedSeg: SegmentSlice? = null
                            synchronized(segLock) {
                                // First pick any unassigned unfinished segment
                                assignedSeg = segments.firstOrNull { !it.active && it.current <= it.endInclusive }
                                if (assignedSeg != null) {
                                    assignedSeg!!.active = true
                                } else {
                                    // Dynamic work-stealing: split largest running segment in half cleanly
                                    val donor = segments
                                        .filter { it.active && (it.endInclusive - it.current + 1L) >= MIN_WORK_STEAL_BYTES }
                                        .maxByOrNull { it.endInclusive - it.current + 1L }
                                    if (donor != null) {
                                        val rem = donor.endInclusive - donor.current + 1L
                                        val mid = maxOf(donor.current + STEAL_SAFE_MARGIN_BYTES, donor.current + rem / 2L)
                                        if (mid <= donor.endInclusive) {
                                            val stolen = SegmentSlice(
                                                start = mid,
                                                current = mid,
                                                endInclusive = donor.endInclusive,
                                                active = true
                                            )
                                            donor.endInclusive = mid - 1L
                                            segments.add(stolen)
                                            assignedSeg = stolen
                                        }
                                    }
                                }
                            }

                            val seg = assignedSeg ?: break
                            var segmentRetries = 0

                            while (failureRef.get() == null && !isCanceled() && !isPaused()) {
                                val reqStart: Long
                                val rawEnd: Long
                                synchronized(segLock) {
                                    reqStart = seg.current
                                    rawEnd = seg.endInclusive
                                }
                                if (reqStart > rawEnd) break
                                // GoogleVideo throttles large unchunked HTTP Range requests; cap per-request span at 2 MB while non-YT uses full contiguous ranges
                                val reqEnd = if (isGoogleVideo) {
                                    minOf(rawEnd, reqStart + 2L * 1024L * 1024L - 1L)
                                } else {
                                    rawEnd
                                }

                                var resp: Response? = null
                                try {
                                    resp = executeOkHttpGet(effectiveUrl, userAgent, referer, cookie, reqStart, reqEnd)
                                    val code = resp.code
                                    if (code == 429 || code == 503) {
                                        throttled.set(true)
                                        val currentAllowed = allowedWorkerCeiling.get()
                                        if (currentAllowed > 1) {
                                            allowedWorkerCeiling.compareAndSet(currentAllowed, maxOf(1, currentAllowed - 1))
                                            onCapabilitiesDetected?.invoke(true, allowedWorkerCeiling.get(), totalBytes)
                                            // Yield segment back cleanly if other workers are alive, or backoff briefly if solo
                                            if (activeWorkers.get() > 1) {
                                                synchronized(segLock) { seg.active = false }
                                                return@submit
                                            }
                                        }
                                        Thread.sleep(1200L + (workerIdx % 5) * 200L)
                                        throw IllegalStateException("HTTP $code")
                                    }
                                    if (code !in 200..299 && code != 206) {
                                        throw IllegalStateException("HTTP $code")
                                    }

                                    val stream = resp.body?.byteStream() ?: throw IllegalStateException("Empty body")
                                    stream.use { input ->
                                        while (!isCanceled() && !isPaused() && failureRef.get() == null) {
                                            val remBeforeRead: Long
                                            synchronized(segLock) {
                                                remBeforeRead = minOf(reqEnd, seg.endInclusive) - seg.current + 1L
                                            }
                                            if (remBeforeRead <= 0L) break

                                            val maxToRead = minOf(buf.size.toLong(), remBeforeRead).toInt()
                                            val n = input.read(buf, 0, maxToRead)
                                            if (n < 0) break
                                            if (n > 0) {
                                                val writePos: Long
                                                val allowedWrite: Int
                                                synchronized(segLock) {
                                                    val remNow = minOf(reqEnd, seg.endInclusive) - seg.current + 1L
                                                    allowedWrite = minOf(n.toLong(), maxOf(0L, remNow)).toInt()
                                                    writePos = seg.current
                                                    seg.current += allowedWrite
                                                }
                                                if (allowedWrite > 0) {
                                                    val bb = ByteBuffer.wrap(buf, 0, allowedWrite)
                                                    var p = writePos
                                                    while (bb.hasRemaining()) {
                                                        p += fileChannel.write(bb, p)
                                                    }
                                                    downloaded.addAndGet(allowedWrite.toLong())
                                                    sessionBytesCounter.addAndGet(allowedWrite.toLong())
                                                    emitStats()
                                                }
                                                if (allowedWrite < n) {
                                                    // Donor range was stolen cleanly; stop old stream & pull fresh work
                                                    break
                                                }
                                            }
                                        }
                                    }

                                    if (isPaused()) throw UserPausedException()
                                    if (isCanceled()) throw IllegalStateException("Canceled")

                                    val (segDone, subChunkDone) = synchronized(segLock) {
                                        (seg.current > seg.endInclusive) to (seg.current > reqEnd)
                                    }
                                    if (segDone) break
                                    if (subChunkDone) {
                                        segmentRetries = 0
                                        continue
                                    }
                                    if (segmentRetries >= 3) {
                                        throw IllegalStateException("Stream ended early")
                                    }
                                    segmentRetries++
                                } catch (t: Throwable) {
                                    if (t is LowStoragePauseException || t is UserPausedException) {
                                        synchronized(segLock) { seg.active = false }
                                        failureRef.compareAndSet(null, t)
                                        break
                                    }
                                    if (isPaused()) {
                                        synchronized(segLock) { seg.active = false }
                                        failureRef.compareAndSet(null, UserPausedException())
                                        break
                                    }
                                    if (isCanceled() || isNonRetryableHttp(t) || segmentRetries >= 3) {
                                        synchronized(segLock) { seg.active = false }
                                        failureRef.compareAndSet(null, t)
                                        break
                                    }
                                    segmentRetries++
                                    runCatching { Thread.sleep(450L * segmentRetries) }
                                } finally {
                                    resp?.close()
                                }
                            }
                            synchronized(segLock) { seg.active = false }
                        }
                    }
                } catch (t: Throwable) {
                    if (isPaused()) {
                        failureRef.compareAndSet(null, UserPausedException())
                    } else {
                        failureRef.compareAndSet(null, t)
                    }
                } finally {
                    activeWorkers.decrementAndGet()
                }
            }
            workerFutures.add(f)
        }

        // Launch initial channel workers
        repeat(initialTargetChannels) {
            spawnWorkerThread()
        }

        // Supervisor loop: periodic .seg.json checkpoint flush + Auto Dynamic Speed-Ramp (4 -> 8 -> 12 -> 16)
        var lastCheckpointMs = System.currentTimeMillis()
        var lastRampCheckMs = System.currentTimeMillis()
        var lastRampBytes = sessionBytesCounter.get()
        var prevWindowSpeed = 0.0

        try {
            while (true) {
                if (isCanceled()) {
                    failureRef.compareAndSet(null, IllegalStateException("Canceled"))
                    break
                }
                if (isPaused()) {
                    failureRef.compareAndSet(null, UserPausedException())
                    break
                }
                if (failureRef.get() != null) break

                val stillRunning = workerFutures.any { !it.isDone }
                val hasWorkLeft = synchronized(segLock) { segments.any { it.current <= it.endInclusive } }
                if (!stillRunning && !hasWorkLeft) break
                if (!stillRunning && hasWorkLeft) {
                    // Respawn if any segment remains incomplete and no fatal failure recorded
                    spawnWorkerThread()
                }

                val now = System.currentTimeMillis()
                if (now - lastCheckpointMs >= CHECKPOINT_INTERVAL_MS) {
                    lastCheckpointMs = now
                    saveSegmentCheckpoint(segFile, partFile, effectiveUrl, totalBytes, segments, segLock)
                }

                // Auto mode: dynamic speed-ramp by monitoring throughput every 1.7 seconds
                if (requestedChannels == 0 && !throttled.get() && now - lastRampCheckMs >= 1700L) {
                    val elapsedWin = (now - lastRampCheckMs) / 1000.0
                    val curBytes = sessionBytesCounter.get()
                    val winSpeed = (curBytes - lastRampBytes).toDouble() / maxOf(0.5, elapsedWin)
                    lastRampCheckMs = now
                    lastRampBytes = curBytes

                    val curCeil = allowedWorkerCeiling.get()
                    val speedStillScaling = prevWindowSpeed <= 1024.0 || winSpeed > prevWindowSpeed * 1.06
                    val largestRem = synchronized(segLock) {
                        segments.maxOfOrNull { it.endInclusive - it.current + 1L } ?: 0L
                    }
                    if (curCeil < maxChannelsCap && speedStillScaling && largestRem >= MIN_WORK_STEAL_BYTES * 2L) {
                        val step = minOf(2, maxChannelsCap - curCeil)
                        allowedWorkerCeiling.addAndGet(step)
                        repeat(step) { spawnWorkerThread() }
                        onCapabilitiesDetected?.invoke(true, allowedWorkerCeiling.get(), totalBytes)
                    }
                    prevWindowSpeed = maxOf(prevWindowSpeed * 0.6, winSpeed)
                }

                Thread.sleep(160L)
            }
        } finally {
            workerExecutor.shutdownNow()
            runCatching { workerExecutor.awaitTermination(2500L, TimeUnit.MILLISECONDS) }
            saveSegmentCheckpoint(segFile, partFile, effectiveUrl, totalBytes, segments, segLock)
        }

        if (isPaused()) throw UserPausedException()
        if (isCanceled()) throw IllegalStateException("Canceled")
        failureRef.get()?.let { err -> throw err }

        // Double check complete byte count before promoting .part -> destFile
        val missingBytes = synchronized(segLock) { segments.sumOf { maxOf(0L, it.endInclusive - it.current + 1L) } }
        if (missingBytes > 0L) {
            throw IllegalStateException("Download incomplete ($missingBytes bytes left)")
        }

        segFile.delete()
        if (destFile.exists()) destFile.delete()
        if (!partFile.renameTo(destFile)) {
            partFile.copyTo(destFile, overwrite = true)
            partFile.delete()
        }
        emitStats(force = true)
    }

    private fun streamSingleNonResumable(
        openResponse: Response,
        partFile: File,
        destFile: File,
        totalBytes: Long,
        isCanceled: () -> Boolean,
        isPaused: () -> Boolean,
        checkLowStorageMb: (() -> Long?)? = null,
        onProgress: (pct01: Float, downloadedBytes: Long, totalBytes: Long, speedText: String, etaSeconds: Long) -> Unit
    ) {
        val startMs = System.currentTimeMillis()
        var done = 0L
        var lastEmitMs = 0L
        var nextStorageCheckBytes = STORAGE_CHECK_STEP_BYTES

        openResponse.use { resp ->
            val stream = resp.body?.byteStream() ?: throw IllegalStateException("Empty stream")
            val buf = ByteArray(BUFFER_BYTES)
            partFile.outputStream().use { out ->
                stream.use { input ->
                    while (true) {
                        if (isCanceled()) throw IllegalStateException("Canceled")
                        if (isPaused()) throw UserPausedException()
                        val n = input.read(buf)
                        if (n < 0) break
                        if (n > 0) {
                            out.write(buf, 0, n)
                            done += n
                            val now = System.currentTimeMillis()
                            if (checkLowStorageMb != null && done >= nextStorageCheckBytes) {
                                nextStorageCheckBytes = done + STORAGE_CHECK_STEP_BYTES
                                val lowMb = checkLowStorageMb.invoke()
                                if (lowMb != null) throw LowStoragePauseException(lowMb)
                            }
                            if (now - lastEmitMs >= 240L) {
                                lastEmitMs = now
                                val elapsedSec = maxOf(0.25, (now - startMs) / 1000.0)
                                val bps = done.toDouble() / elapsedSec
                                val speed = if (done > 32 * 1024L) formatTransferSpeed(bps) else ""
                                val pct = if (totalBytes > 0L) (done.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0.35f
                                val eta = if (totalBytes > 0L && bps > 2048.0) {
                                    ((totalBytes - done).coerceAtLeast(0L) / bps).toLong().coerceAtLeast(1L)
                                } else -1L
                                onProgress(pct, done, maxOf(0L, totalBytes), speed, eta)
                            }
                        }
                    }
                }
            }
        }

        if (destFile.exists()) destFile.delete()
        if (!partFile.renameTo(destFile)) {
            partFile.copyTo(destFile, overwrite = true)
            partFile.delete()
        }
        val finalTotal = if (totalBytes > 0L) totalBytes else done
        onProgress(1f, done, finalTotal, "", 0L)
    }

    private fun chooseInitialChannels(requestedChannels: Int, totalBytes: Long): Int {
        if (totalBytes < 1L * 1024L * 1024L) return 1
        if (totalBytes < 8L * 1024L * 1024L) {
            return minOf(if (requestedChannels == 0) 4 else requestedChannels, 4)
        }
        return when (requestedChannels) {
            0 -> if (totalBytes >= 100L * 1024L * 1024L) 6 else 4 // Auto smart initial ramp
            4, 8, 16, 32 -> minOf(requestedChannels, maxOf(1, (totalBytes / (1024L * 1024L)).toInt()))
            else -> minOf(8, maxOf(1, (totalBytes / (1024L * 1024L)).toInt()))
        }
    }

    private fun partitionInitialSegments(totalBytes: Long, count: Int): MutableList<SegmentSlice> {
        val safeCount = count.coerceIn(1, 32)
        val chunk = totalBytes / safeCount
        val list = mutableListOf<SegmentSlice>()
        var cursor = 0L
        for (i in 0 until safeCount) {
            val end = if (i == safeCount - 1) totalBytes - 1L else (cursor + chunk - 1L)
            if (cursor <= end) {
                list.add(SegmentSlice(start = cursor, current = cursor, endInclusive = end))
            }
            cursor = end + 1L
        }
        return list
    }

    private fun computeAlreadyDownloaded(totalBytes: Long, segments: List<SegmentSlice>): Long {
        val remaining = segments.sumOf { maxOf(0L, it.endInclusive - it.current + 1L) }
        return (totalBytes - remaining).coerceIn(0L, totalBytes)
    }

    private fun saveSegmentCheckpoint(
        segFile: File,
        partFile: File,
        url: String,
        totalBytes: Long,
        segments: List<SegmentSlice>,
        segLock: Any
    ) {
        runCatching {
            val snapshotJson = synchronized(segLock) {
                val arr = JSONArray()
                segments.forEach { s ->
                    arr.put(
                        JSONObject().apply {
                            put("s", s.start)
                            put("c", s.current)
                            put("e", s.endInclusive)
                        }
                    )
                }
                JSONObject().apply {
                    put("url", url)
                    put("total", totalBytes)
                    put("partLen", partFile.length())
                    put("segments", arr)
                }.toString()
            }
            val tmp = File(segFile.parentFile, "${segFile.name}.tmp")
            tmp.writeText(snapshotJson)
            tmp.renameTo(segFile)
        }
    }

    private fun loadSegmentCheckpoint(
        segFile: File,
        partFile: File,
        url: String
    ): Triple<String, Long, MutableList<SegmentSlice>>? {
        if (!segFile.exists() || !partFile.exists()) return null
        return runCatching {
            val obj = JSONObject(segFile.readText())
            val savedTotal = obj.optLong("total", -1L)
            if (savedTotal <= 0L) return null
            val savedUrl = obj.optString("url", url)
            val useFreshUrl = "googlevideo.com" in url.lowercase()
            val resolvedCheckpointUrl = if (useFreshUrl) url else savedUrl.ifBlank { url }
            val arr = obj.optJSONArray("segments") ?: return null
            val segs = mutableListOf<SegmentSlice>()
            for (i in 0 until arr.length()) {
                val s = arr.getJSONObject(i)
                segs.add(
                    SegmentSlice(
                        start = s.getLong("s"),
                        current = s.getLong("c"),
                        endInclusive = s.getLong("e"),
                        active = false
                    )
                )
            }
            if (segs.isEmpty() || segs.all { it.current > it.endInclusive }) return null
            Triple(resolvedCheckpointUrl, savedTotal, segs)
        }.getOrNull()
    }

    private fun executeOkHttpGet(
        url: String,
        userAgent: String,
        referer: String?,
        cookie: String?,
        rangeStart: Long?,
        rangeEnd: Long?
    ): Response {
        val builder = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", userAgent)
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
        if (!referer.isNullOrBlank()) {
            builder.header("Referer", referer)
        }
        if (!cookie.isNullOrBlank()) {
            builder.header("Cookie", cookie)
        }
        if (rangeStart != null) {
            val rangeSpec = if (rangeEnd != null) "bytes=$rangeStart-$rangeEnd" else "bytes=$rangeStart-"
            builder.header("Range", rangeSpec)
        }
        return sharedHttpClient.newCall(builder.build()).execute()
    }

    private fun parseContentRangeTotal(contentRange: String?): Long? {
        if (contentRange.isNullOrBlank() || '/' !in contentRange) return null
        return contentRange.substringAfterLast('/').trim().toLongOrNull()?.takeIf { it > 0L }
    }

    private fun isNonRetryableHttp(t: Throwable): Boolean {
        if (t is LowStoragePauseException || t is UserPausedException) return true
        val msg = t.message.orEmpty()
        return "HTTP 401" in msg || "HTTP 403" in msg || "HTTP 404" in msg || "HTTP 410" in msg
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
