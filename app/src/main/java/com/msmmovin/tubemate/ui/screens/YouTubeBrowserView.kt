package com.msmmovin.tubemate.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils
import java.net.URI

private const val YOUTUBE_MOBILE_URL = "https://m.youtube.com/"

private const val YT_NAV_HOOK_JS = """
    (function() {
        if (window.__msmHookInstalled) {
            if (window.MsmYtBridge) { window.MsmYtBridge.onUrlChanged(window.location.href); }
            return;
        }
        window.__msmHookInstalled = true;
        var notify = function() {
            try {
                if (window.MsmYtBridge) {
                    window.MsmYtBridge.onUrlChanged(window.location.href);
                }
            } catch (e) {}
        };
        var origPush = history.pushState;
        history.pushState = function() {
            var res = origPush.apply(this, arguments);
            setTimeout(notify, 80);
            return res;
        };
        var origReplace = history.replaceState;
        history.replaceState = function() {
            var res = origReplace.apply(this, arguments);
            setTimeout(notify, 80);
            return res;
        };
        window.addEventListener('popstate', notify);
        window.addEventListener('yt-navigate-finish', notify);
        setInterval(notify, 900);
        notify();
    })();
"""

private fun normalizeBrowserStartUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    val lower = trimmed.lowercase()
    return when {
        lower == "https://youtube.com" ||
            lower == "https://youtube.com/" ||
            lower == "https://www.youtube.com" ||
            lower == "https://www.youtube.com/" -> YOUTUBE_MOBILE_URL
        trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
        else -> "https://$trimmed"
    }
}

private fun isDeepNonYouTubeMediaUrl(url: String): Boolean {
    return try {
        val uri = URI(url)
        val host = uri.host?.lowercase().orEmpty()
        if ("youtube.com" in host || "youtu.be" in host) return false
        val path = uri.path.orEmpty().trim('/')
        path.isNotBlank() || !uri.query.isNullOrBlank()
    } catch (_: Exception) {
        false
    }
}

/**
 * Full-screen Frosted Glass In-App Browser Window opened when tapping YouTube or any platform card.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppSiteBrowserWindow(
    siteTitle: String,
    initialUrl: String,
    accentColor: Color,
    activeDownloadCount: Int,
    onOpenDownloadsTab: () -> Unit,
    onExtractVideoOrPlaylist: (url: String, forcePlaylist: Boolean) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val homeUrl = remember(initialUrl) { normalizeBrowserStartUrl(initialUrl) }
    var currentUrl by remember(homeUrl) { mutableStateOf(homeUrl) }
    var canGoBack by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }

    val webView = remember(homeUrl) {
        WebView(context).apply {
            setBackgroundColor(android.graphics.Color.parseColor("#090D16"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }
            addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun onUrlChanged(url: String?) {
                        if (!url.isNullOrBlank()) {
                            post {
                                currentUrl = url
                                canGoBack = canGoBack()
                            }
                        }
                    }
                },
                "MsmYtBridge"
            )
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    loadProgress = newProgress
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val reqUrl = request?.url?.toString() ?: return false
                    return !reqUrl.startsWith("http://") && !reqUrl.startsWith("https://")
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    if (!url.isNullOrBlank()) currentUrl = url
                    canGoBack = view?.canGoBack() ?: false
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    if (!url.isNullOrBlank()) currentUrl = url
                    canGoBack = view?.canGoBack() ?: false
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!url.isNullOrBlank()) currentUrl = url
                    canGoBack = view?.canGoBack() ?: false
                    view?.evaluateJavascript(YT_NAV_HOOK_JS, null)
                }
            }
            loadUrl(homeUrl)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.destroy()
        }
    }

    BackHandler {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            onClose()
        }
    }

    val isVideoPage = UrlAndFileUtils.extractYouTubeVideoId(currentUrl) != null
    val isPurePlaylist = UrlAndFileUtils.isPureYouTubePlaylistUrl(currentUrl)
    val playlistId = UrlAndFileUtils.extractYouTubePlaylistId(currentUrl)
    val isOtherDownloadablePage = !isVideoPage && !isPurePlaylist && isDeepNonYouTubeMediaUrl(currentUrl)
    val showDownloadFab = isVideoPage || isPurePlaylist || isOtherDownloadablePage

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GlassPalette.DeepMidnight)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Frosted Window Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(GlassPalette.ModalSurface.copy(alpha = 0.96f))
                .border(1.dp, Color.White.copy(alpha = 0.10f))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close Window",
                    tint = GlassPalette.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accentColor.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                if ("youtube" in siteTitle.lowercase()) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(
                        text = siteTitle.take(2).uppercase(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = siteTitle,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlassPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = currentUrl,
                    fontSize = 10.sp,
                    color = GlassPalette.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (activeDownloadCount > 0) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(GlassPalette.ElectricCyan.copy(alpha = 0.18f))
                        .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.6f), CircleShape)
                        .clickable(onClick = onOpenDownloadsTab)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Downloads",
                        tint = GlassPalette.ElectricCyan,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = activeDownloadCount.toString(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.ElectricCyan
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
            }

            IconButton(
                onClick = { if (webView.canGoBack()) webView.goBack() },
                enabled = canGoBack,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = if (canGoBack) GlassPalette.TextPrimary else GlassPalette.TextMuted,
                    modifier = Modifier.size(17.dp)
                )
            }

            IconButton(
                onClick = { webView.loadUrl(homeUrl) },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Home,
                    contentDescription = "Home",
                    tint = GlassPalette.ElectricCyan,
                    modifier = Modifier.size(17.dp)
                )
            }

            IconButton(
                onClick = { webView.reload() },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reload",
                    tint = GlassPalette.TextPrimary,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = GlassPalette.ElectricCyan,
                trackColor = Color.Transparent
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { webView },
                modifier = Modifier.fillMaxSize()
            )

            // Floating Download Action Pill when user opens ANY Video / Short / Playlist / Post
            AnimatedVisibility(
                visible = showDownloadFab,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 22.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    playlistId?.takeIf { isVideoPage && it.isNotBlank() }?.let { listId ->
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(GlassPalette.ModalSurface.copy(alpha = 0.94f))
                                .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.7f), CircleShape)
                                .clickable {
                                    onExtractVideoOrPlaylist(
                                        UrlAndFileUtils.buildYouTubePlaylistUrl(listId),
                                        true
                                    )
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                contentDescription = "Download Playlist",
                                tint = GlassPalette.ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Playlist",
                                color = GlassPalette.ElectricCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(GlassPalette.ElectricCyan, GlassPalette.AzureBlue)
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                            .clickable {
                                onExtractVideoOrPlaylist(currentUrl, isPurePlaylist)
                            }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isPurePlaylist) Icons.AutoMirrored.Rounded.PlaylistPlay else Icons.Rounded.Download,
                            contentDescription = "Download",
                            tint = GlassPalette.DeepMidnight,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                isPurePlaylist -> "Download Playlist"
                                isVideoPage -> "Download Video / MP3"
                                else -> "Download Formats"
                            },
                            color = GlassPalette.DeepMidnight,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
