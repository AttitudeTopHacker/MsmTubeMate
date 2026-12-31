package com.msmmovin.tubemate.download

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.msmmovin.tubemate.data.model.MediaCategory
import com.msmmovin.tubemate.data.model.MediaFormatOption
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer

object DirectMediaDownloader {

    private const val BUFFER_BYTES = 64 * 1024
    private const val DEFAULT_UA =
        "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"

    fun download(
        context: Context,
        format: MediaFormatOption,
        stagingDir: File,
        safeTitle: String,
        isCanceled: () -> Boolean,
        onProgress: (progress01: Float, detail: String) -> Unit
    ): File {
        val ua = format.directUserAgent?.takeIf { it.isNotBlank() } ?: DEFAULT_UA

        if (format.category == MediaCategory.AUDIO) {
            val audioUrl = format.directAudioUrl
                ?: throw IllegalStateException("No direct audio stream available")
            val rawAudio = File(stagingDir, "${safeTitle}_raw.m4a")
            downloadWithResume(
                url = audioUrl,
                userAgent = ua,
                destFile = rawAudio,
                isCanceled = isCanceled
            ) { pct ->
                onProgress((pct * 0.85f).coerceIn(0.02f, 0.85f), "Downloading audio ${(pct * 100).toInt()}%")
            }

            if (format.extension.equals("m4a", ignoreCase = true)) {
                val outM4a = File(stagingDir, "$safeTitle.m4a")
                rawAudio.renameTo(outM4a)
                if (!outM4a.exists() || outM4a.length() == 0L) {
                    throw IllegalStateException("Audio file empty")
                }
                return outM4a
            }

            onProgress(0.90f, "Converting to MP3...")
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

        if (audioUrl.isNullOrBlank()) {
            // Combined audio+video stream
            val outMp4 = File(stagingDir, "$safeTitle.mp4")
            downloadWithResume(
                url = videoUrl,
                userAgent = ua,
                destFile = outMp4,
                isCanceled = isCanceled
            ) { pct ->
                onProgress(pct.coerceIn(0.02f, 0.98f), "Downloading video ${(pct * 100).toInt()}%")
            }
            if (!outMp4.exists() || outMp4.length() == 0L) {
                throw IllegalStateException("Downloaded video file is empty")
            }
            return outMp4
        }

        // Separate video + audio streams
        val videoExt = if ("webm" in format.directVideoMimeType.orEmpty().lowercase()) "webm" else "mp4"
        val videoPart = File(stagingDir, "${safeTitle}_video.$videoExt")
        val audioPart = File(stagingDir, "${safeTitle}_audio.m4a")
        val outMp4 = File(stagingDir, "$safeTitle.mp4")

        downloadWithResume(
            url = videoUrl,
            userAgent = ua,
            destFile = videoPart,
            isCanceled = isCanceled
        ) { pct ->
            onProgress((pct * 0.55f).coerceIn(0.02f, 0.55f), "Downloading video ${(pct * 100).toInt()}%")
        }

        downloadWithResume(
            url = audioUrl,
            userAgent = ua,
            destFile = audioPart,
            isCanceled = isCanceled
        ) { pct ->
            onProgress((0.55f + pct * 0.35f).coerceIn(0.55f, 0.90f), "Downloading audio ${(pct * 100).toInt()}%")
        }

        onProgress(0.93f, "Merging video & audio (faststart)...")

        // Primary: FFmpeg copy + faststart preserves exact B-frame PTS/DTS & proper A/V interleaving (zero lag!)
        var mergedOk = runCatching {
            runFfmpeg(
                context = context,
                args = listOf(
                    "-y",
                    "-i", videoPart.absolutePath,
                    "-i", audioPart.absolutePath,
                    "-c", "copy",
                    "-movflags", "+faststart",
                    outMp4.absolutePath
                )
            )
            outMp4.exists() && outMp4.length() > 0L
        }.getOrDefault(false)

        if (!mergedOk) {
            outMp4.delete()
            mergedOk = runCatching {
                runFfmpeg(
                    context = context,
                    args = listOf(
                        "-y",
                        "-i", videoPart.absolutePath,
                        "-i", audioPart.absolutePath,
                        "-c:v", "copy",
                        "-c:a", "aac",
                        "-movflags", "+faststart",
                        outMp4.absolutePath
                    )
                )
                outMp4.exists() && outMp4.length() > 0L
            }.getOrDefault(false)
        }

        // Last-resort Android MediaMuxer fallback only if FFmpeg unavailable
        if (!mergedOk && videoExt == "mp4") {
            outMp4.delete()
            runCatching {
                muxMp4AndM4a(videoPart, audioPart, outMp4)
            }
        }

        videoPart.delete()
        audioPart.delete()
        if (!outMp4.exists() || outMp4.length() == 0L) {
            throw IllegalStateException("Merged video output missing")
        }
        return outMp4
    }

    private fun downloadWithResume(
        url: String,
        userAgent: String,
        destFile: File,
        isCanceled: () -> Boolean,
        onPct: (Float) -> Unit
    ) {
        destFile.parentFile?.mkdirs()
        if (destFile.exists()) destFile.delete()

        var downloaded = 0L
        var totalBytes = -1L
        var retries = 0

        while (true) {
            if (isCanceled()) throw IllegalStateException("Canceled")

            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 20000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Encoding", "identity")
                if (downloaded > 0L) {
                    setRequestProperty("Range", "bytes=$downloaded-")
                }
            }

            try {
                val code = conn.responseCode
                if (code !in 200..299 && code != 206) {
                    throw IllegalStateException("HTTP $code")
                }

                if (totalBytes <= 0L) {
                    val contentLen = conn.getHeaderField("Content-Length")?.toLongOrNull()
                        ?: conn.contentLength.toLong()
                    totalBytes = if (code == 206 && downloaded > 0L && contentLen > 0L) {
                        downloaded + contentLen
                    } else if (contentLen > 0L) {
                        contentLen
                    } else -1L
                }

                val append = code == 206 && downloaded > 0L
                val buf = ByteArray(BUFFER_BYTES)
                conn.inputStream.use { input ->
                    FileOutputStream(destFile, append).use { output ->
                        while (true) {
                            if (isCanceled()) throw IllegalStateException("Canceled")
                            val n = input.read(buf)
                            if (n < 0) break
                            if (n > 0) {
                                output.write(buf, 0, n)
                                downloaded += n
                                if (totalBytes > 0L) {
                                    onPct((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                                } else {
                                    onPct(0.35f)
                                }
                            }
                        }
                    }
                }
                if (totalBytes <= 0L || downloaded >= totalBytes) {
                    onPct(1f)
                    break
                }
            } catch (e: Throwable) {
                if (isCanceled() || retries >= 3 || "HTTP 403" in e.message.orEmpty() || "HTTP 404" in e.message.orEmpty()) {
                    throw e
                }
                retries++
            } finally {
                conn.disconnect()
            }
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
        val ffmpeg = File(nativeDir, "libffmpeg.so")
        if (!ffmpeg.exists()) {
            throw IllegalStateException("FFmpeg binary missing")
        }
        val cmd = listOf(ffmpeg.absolutePath) + args
        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        val env = pb.environment()
        val prevLd = env["LD_LIBRARY_PATH"].orEmpty()
        env["LD_LIBRARY_PATH"] = if (prevLd.isBlank()) nativeDir else "$nativeDir:$prevLd"
        val proc = pb.start()
        val output = proc.inputStream.bufferedReader().readText()
        val exitCode = proc.waitFor()
        if (exitCode != 0) {
            val tail = output.lineSequence().filter { it.isNotBlank() }.toList().takeLast(3).joinToString(" | ")
            throw IllegalStateException("FFmpeg exit $exitCode: $tail")
        }
    }
}
