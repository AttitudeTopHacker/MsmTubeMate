package com.msmmovin.tubemate.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.view.WindowManager
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.msmmovin.tubemate.config.AppConstants
import java.io.File
import java.util.Locale

object UrlAndFileUtils {

    private val URL_REGEX = Regex("""https?://[^\s<>"'\])+]+""", RegexOption.IGNORE_CASE)
    private val YT_SHORT_OR_WATCH_REGEX = Regex(
        """(?:youtu\.be/|youtube\.com/(?:watch\?.*v=|shorts/|live/|embed/)|music\.youtube\.com/watch\?.*v=)([A-Za-z0-9_-]{11})""",
        RegexOption.IGNORE_CASE
    )
    private val YT_LIST_REGEX = Regex("""[?&]list=([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)

    fun extractFirstUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val match = URL_REGEX.find(rawText.trim()) ?: return null
        return match.value.trimEnd('.', ',', ';', ')', ']')
    }

    fun isHttpUrl(input: String): Boolean {
        return extractFirstUrl(input) != null
    }

    fun extractYouTubeVideoId(url: String): String? {
        return YT_SHORT_OR_WATCH_REGEX.find(url)?.groupValues?.getOrNull(1)
    }

    fun extractYouTubePlaylistId(url: String): String? {
        return YT_LIST_REGEX.find(url)?.groupValues?.getOrNull(1)
    }

    fun isPureYouTubePlaylistUrl(url: String): Boolean {
        val listId = extractYouTubePlaylistId(url) ?: return false
        val hasVideoId = extractYouTubeVideoId(url) != null
        return "/playlist" in url.lowercase() || (!hasVideoId && listId.isNotBlank())
    }

    fun isDownloadableYouTubePage(url: String): Boolean {
        return extractYouTubeVideoId(url) != null || isPureYouTubePlaylistUrl(url)
    }

    fun buildYouTubeWatchUrl(videoId: String): String =
        "https://www.youtube.com/watch?v=$videoId"

    fun buildYouTubePlaylistUrl(playlistId: String): String =
        "https://www.youtube.com/playlist?list=$playlistId"

    fun isWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun isNetworkConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun getAvailableStorageMb(context: Context): Long {
        return runCatching {
            val target = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: Environment.getDataDirectory()
            val stat = StatFs(target.absolutePath)
            stat.availableBytes / (1024L * 1024L)
        }.getOrDefault(Long.MAX_VALUE)
    }

    fun sanitizeFileName(name: String, maxLength: Int = 80): String {
        val cleaned = name
            .replace(Regex("""[%\\/:*?"<>|\r\n\t]"""), "_")
            .replace(Regex("""_+"""), "_")
            .trim('_', ' ', '-')
        val fallback = if (cleaned.isBlank()) "MsmTubeMate_${System.currentTimeMillis()}" else cleaned
        return if (fallback.length > maxLength) fallback.substring(0, maxLength).trimEnd('_', ' ') else fallback
    }

    fun copyImageToAppIconsDir(context: Context, sourceUri: Uri): String? {
        return runCatching {
            val iconsDir = File(context.filesDir, "site_icons").apply { mkdirs() }
            val dest = File(iconsDir, "site_icon_${System.currentTimeMillis()}.png")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            if (dest.exists() && dest.length() > 0L) dest.absolutePath else null
        }.getOrNull()
    }

    fun getPublicDownloadDir(): File {
        val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val folder = File(base, AppConstants.DOWNLOAD_FOLDER_NAME)
        if (!folder.exists()) {
            folder.mkdirs()
        }
        return folder
    }

    fun scanMediaFile(context: Context, file: File) {
        if (file.exists()) {
            MediaScannerConnection.scanFile(
                context,
                arrayOf(file.absolutePath),
                null,
                null
            )
        }
    }

    fun shareLocalFile(context: Context, file: File, mimeType: String) {
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Downloaded with ${AppConstants.APP_NAME} (${AppConstants.ORG_COPYRIGHT})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share via")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun shareText(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(intent, "Share ${AppConstants.APP_NAME}")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun openExternalUrl(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            android.widget.Toast.makeText(
                context,
                "Could not open browser for $url",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun resolveHomeThemeDisplayName(style: String): String {
        return when (style) {
            "BENTO", "H2" -> "Bento Glass"
            "STREAMHUB", "H3" -> "StreamHub"
            else -> "Aurora Hero"
        }
    }

    fun openBugReportInGmail(
        context: Context,
        engineVersion: String = "",
        homeTheme: String = "",
        failedUrl: String? = null,
        errorDetail: String? = null
    ) {
        val subject = "[Bug Report] ${AppConstants.APP_NAME} v${AppConstants.VERSION_NAME}"
        val body = buildString {
            appendLine("Namaste Developer,")
            appendLine()
            appendLine("App me neeche di gayi problem / bug report kar raha hoon:")
            appendLine()
            appendLine("1. Problem / Bug Kya Aa Rahi Hai:")
            if (!errorDetail.isNullOrBlank()) {
                appendLine("Error Notice: ${errorDetail.trim()}")
                appendLine("(Yahan aur detail likhein agar zaroori ho)")
            } else {
                appendLine("[Yahan batayein app me kya problem ya crash/error aa raha hai]")
            }
            appendLine()
            appendLine("2. Affected Video / Playlist Link (agar koi ho):")
            appendLine(failedUrl?.takeIf { it.isNotBlank() } ?: "[Yahan link paste karein — optional]")
            appendLine()
            appendLine("3. Kaise Reproduce Karein (Steps):")
            appendLine("[e.g., Download tap kiya / Playlist khola / Player open kiya]")
            appendLine()
            appendLine("--- App & Device Diagnostics ---")
            appendLine("App: ${AppConstants.APP_NAME} v${AppConstants.VERSION_NAME} (${AppConstants.ORG_COPYRIGHT})")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            if (homeTheme.isNotBlank()) appendLine("Home Theme: $homeTheme")
            if (engineVersion.isNotBlank()) appendLine("Extractor Engine: $engineVersion")
        }

        val gmailIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(AppConstants.FEEDBACK_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            setPackage("com.google.android.gm")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val canOpenGmail = gmailIntent.resolveActivity(context.packageManager) != null
        if (canOpenGmail) {
            runCatching {
                context.startActivity(gmailIntent)
                return
            }
        }

        // Fallback to any installed email client if Gmail app is disabled/missing
        val fallbackIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(AppConstants.FEEDBACK_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        runCatching {
            val chooser = Intent.createChooser(fallbackIntent, "Send Bug Report via Gmail / Email").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure {
            android.widget.Toast.makeText(
                context,
                "Gmail ya Email app nahi mila. Email: ${AppConstants.FEEDBACK_EMAIL}",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    fun formatBytes(bytes: Long?): String {
        if (bytes == null || bytes <= 0L) return "Auto size"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
        }
    }

    fun formatDuration(seconds: Long): String {
        if (seconds <= 0L) return "--:--"
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hrs > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatViews(views: Long): String {
        if (views <= 0L) return ""
        return when {
            views >= 1_000_000_000 -> String.format(Locale.US, "%.1fB views", views / 1_000_000_000.0)
            views >= 1_000_000 -> String.format(Locale.US, "%.1fM views", views / 1_000_000.0)
            views >= 1_000 -> String.format(Locale.US, "%.1fK views", views / 1_000.0)
            else -> "$views views"
        }
    }

    fun formatProgressBytesRatio(downloadedBytes: Long, totalBytes: Long): String {
        if (totalBytes <= 0L && downloadedBytes <= 0L) return ""
        if (totalBytes <= 0L) return formatBytes(downloadedBytes)
        val clampedDone = downloadedBytes.coerceIn(0L, totalBytes)
        val gb = 1024.0 * 1024.0 * 1024.0
        val mb = 1024.0 * 1024.0
        val kb = 1024.0
        return when {
            totalBytes >= gb -> String.format(Locale.US, "%.2f / %.2f GB", clampedDone / gb, totalBytes / gb)
            totalBytes >= mb -> String.format(Locale.US, "%.1f / %.1f MB", clampedDone / mb, totalBytes / mb)
            else -> String.format(Locale.US, "%.0f / %.0f KB", clampedDone / kb, maxOf(1.0, totalBytes / kb))
        }
    }

    fun formatCompactEta(etaSeconds: Long): String {
        if (etaSeconds <= 0L) return ""
        val mins = etaSeconds / 60L
        val secs = etaSeconds % 60L
        val hrs = mins / 60L
        val remMins = mins % 60L
        return when {
            hrs > 0L -> "${hrs}h ${remMins}m left"
            mins > 0L -> "${mins}m ${secs}s left"
            else -> "${secs}s left"
        }
    }

    fun findActivity(context: Context): Activity? {
        var ctx: Context? = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }

    fun setKeepScreenOn(activity: Activity?, keepOn: Boolean) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) return
        val window = activity.window ?: return
        if (keepOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    /**
     * App remains Portrait everywhere. Landscape orientation + hidden system bars activate ONLY
     * when the user explicitly taps Fullscreen on a video player, then lock back to Portrait on exit.
     */
    fun setVideoFullscreenMode(activity: Activity?, fullscreen: Boolean) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) return
        val window = activity.window ?: return
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (fullscreen) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
}
