package com.msmmovin.tubemate.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.msmmovin.tubemate.data.model.SavedSite
import com.msmmovin.tubemate.ui.components.PlatformLogoBadge
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils
import java.net.URI
import java.net.URLEncoder

private const val YOUTUBE_MOBILE_URL = "https://m.youtube.com/"

/**
 * Lightweight SPA URL tracker + self-correcting /watch 16:9 layout & spacer sync without timer thrashing.
 */
private const val YT_SPA_URL_HOOK_JS = """
    (function() {
        var resetWatchTweaks = function() {
            try {
                var els = document.querySelectorAll('[data-msm-vfix="1"]');
                for (var i = 0; i < els.length; i++) {
                    var el = els[i];
                    ['margin-top','padding-top','padding-bottom','top','left','width','height','transform','object-fit'].forEach(function(prop) {
                        el.style.removeProperty(prop);
                    });
                    el.removeAttribute('data-msm-vfix');
                }
                var topEls = document.querySelectorAll('[data-msm-topfix="1"]');
                for (var j = 0; j < topEls.length; j++) {
                    topEls[j].style.removeProperty('top');
                    topEls[j].removeAttribute('data-msm-topfix');
                }
                var sp = document.getElementById('msm-yt-spacer');
                if (sp && sp.parentNode) sp.parentNode.removeChild(sp);
                window.__msmLastPc = null;
                window.__msmLastVid = null;
                window.__msmLastBelow = null;
            } catch (e) {}
        };

        var syncWatchGeometry = function() {
            try {
                var pc = document.getElementById('player-container-id') || document.querySelector('ytm-watch .player-container');
                if (!pc) return;
                var vid = pc.querySelector('video');
                var below = document.querySelector('ytm-watch .watch-below-the-player')
                    || document.querySelector('ytm-watch ytm-single-column-watch-next-results-renderer')
                    || document.querySelector('.watch-below-the-player');

                var curHref = window.location.href || '';
                var curW = window.innerWidth || document.documentElement.clientWidth || 0;
                if (!window.__msmForceLayout &&
                    pc === window.__msmLastPc &&
                    vid === window.__msmLastVid &&
                    below === window.__msmLastBelow &&
                    curHref === window.__msmLastLayoutHref &&
                    curW === window.__msmLastLayoutW) {
                    return;
                }
                window.__msmForceLayout = false;
                window.__msmLastPc = pc;
                window.__msmLastVid = vid;
                window.__msmLastBelow = below;
                window.__msmLastLayoutHref = curHref;
                window.__msmLastLayoutW = curW;

                // Strip any inherited padding-top/margin-top/top offsets on ancestors between <video> and #player-container-id
                if (vid) {
                    var cur = vid;
                    while (cur && cur !== pc) {
                        cur.setAttribute('data-msm-vfix', '1');
                        cur.style.setProperty('margin-top', '0px', 'important');
                        cur.style.setProperty('padding-top', '0px', 'important');
                        cur.style.setProperty('padding-bottom', '0px', 'important');
                        cur.style.setProperty('top', '0px', 'important');
                        cur.style.setProperty('left', '0px', 'important');
                        cur.style.setProperty('width', '100%', 'important');
                        cur.style.setProperty('height', '100%', 'important');
                        cur.style.setProperty('transform', 'none', 'important');
                        if (cur.tagName === 'VIDEO') {
                            cur.style.setProperty('object-fit', 'contain', 'important');
                        }
                        cur = cur.parentElement;
                    }
                }

                var hdr = document.querySelector('#header-bar, ytm-mobile-topbar-renderer, header.mobile-topbar-header');
                var hdrRect = hdr ? hdr.getBoundingClientRect() : null;
                var pcStyle = window.getComputedStyle(pc);
                var pcRect = pc.getBoundingClientRect();

                if (pcStyle && pcStyle.position === 'fixed' && hdrRect && hdrRect.height > 10 && window.scrollY < 8) {
                    var expectedTop = (hdrRect.top >= -2 && hdrRect.bottom > 0) ? Math.round(hdrRect.bottom) : 0;
                    if (Math.abs(pcRect.top - expectedTop) > 3 && pcRect.top < expectedTop + 120) {
                        pc.setAttribute('data-msm-topfix', '1');
                        pc.style.setProperty('top', expectedTop + 'px', 'important');
                        pcRect = pc.getBoundingClientRect();
                    }
                }

                // Keep Title/Channel/Subscribe/Comments cleanly below fixed 16:9 player instead of getting covered
                if (below) {
                    var sp = document.getElementById('msm-yt-spacer');
                    if (pcStyle && pcStyle.position === 'fixed') {
                        var curSpH = sp ? (parseFloat(sp.style.height) || 0) : 0;
                        var belowRect = below.getBoundingClientRect();
                        var hdrH = (hdrRect && hdrRect.height > 10 && hdrRect.height < 96) ? Math.round(hdrRect.height) : 48;
                        var playerH = Math.round(pcRect.height || ((curW || 360) * 9 / 16));
                        var fixedBottomAtZero = (window.scrollY < 4)
                            ? Math.round(pcRect.bottom)
                            : Math.round(Math.max(hdrH, pcRect.top) + playerH);
                        var naturalBelowDocTop = belowRect.top + window.scrollY - curSpH;
                        var needed = Math.max(0, Math.round(fixedBottomAtZero - naturalBelowDocTop));
                        if (needed > 2) {
                            if (!sp) {
                                sp = document.createElement('div');
                                sp.id = 'msm-yt-spacer';
                                sp.style.cssText = 'display:block;width:100%;margin:0;padding:0;pointer-events:none;background:transparent;';
                                if (below.parentNode) below.parentNode.insertBefore(sp, below);
                            }
                            if (Math.abs(curSpH - needed) > 2) {
                                sp.style.height = needed + 'px';
                            }
                        } else if (sp && sp.style.height !== '0px') {
                            sp.style.height = '0px';
                        }
                    } else if (sp && sp.style.height !== '0px') {
                        sp.style.height = '0px';
                    }
                }
            } catch (e) {}
        };

        var applyPlayerLayout = function() {
            try {
                var isWatch = !!(window.location.pathname && window.location.pathname.indexOf('/watch') === 0);
                var wantState = (isWatch && !window.__msmIsFullscreen) ? 'watch' : 'none';

                var styleId = 'msm-yt-player-fix';
                var style = document.getElementById(styleId);
                if (!style && document.head) {
                    style = document.createElement('style');
                    style.id = styleId;
                    document.head.appendChild(style);
                }
                if (!style) return;

                if (window.__msmStyleState !== wantState) {
                    window.__msmStyleState = wantState;
                    window.__msmForceLayout = true;
                    if (wantState === 'watch') {
                        style.textContent = [
                            'ytm-watch #player-container-id, #player-container-id, ytm-watch .player-container { width: 100vw !important; max-width: 100vw !important; height: 56.25vw !important; min-height: 56.25vw !important; max-height: 56.25vw !important; padding: 0 !important; margin: 0 !important; box-sizing: border-box !important; overflow: hidden !important; background: #000 !important; }',
                            '#player-container-id ytm-player, #player-container-id .player-size, #player-container-id #player, #player-container-id #movie_player, #player-container-id .html5-video-player, #player-container-id .html5-video-container, ytm-watch .player-container ytm-player, ytm-watch .player-container .player-size, ytm-watch .player-container #player, ytm-watch .player-container #movie_player, ytm-watch .player-container .html5-video-player, ytm-watch .player-container .html5-video-container { width: 100% !important; height: 100% !important; min-height: 0 !important; max-height: none !important; left: 0 !important; top: 0 !important; margin: 0 !important; padding: 0 !important; box-sizing: border-box !important; transform: none !important; }',
                            '#movie_player video.html5-main-video, #player-container-id video.html5-main-video { position: absolute !important; width: 100% !important; height: 100% !important; left: 0 !important; top: 0 !important; margin: 0 !important; padding: 0 !important; transform: none !important; object-fit: contain !important; }'
                        ].join(' ');
                        setTimeout(function() {
                            try {
                                window.dispatchEvent(new Event('resize'));
                                window.__msmForceLayout = true;
                                syncWatchGeometry();
                            } catch (e) {}
                        }, 220);
                        setTimeout(function() {
                            try {
                                window.__msmForceLayout = true;
                                syncWatchGeometry();
                            } catch (e) {}
                        }, 750);
                    } else {
                        style.textContent = '';
                        resetWatchTweaks();
                        window.dispatchEvent(new Event('resize'));
                    }
                }

                if (wantState === 'watch') {
                    syncWatchGeometry();
                }
            } catch (e) {}
        };
        window.__msmApplyLayout = applyPlayerLayout;

        var reportPlaying = function() {
            try {
                var vids = document.querySelectorAll('video');
                var anyPlaying = false;
                for (var i = 0; i < vids.length; i++) {
                    var v = vids[i];
                    if (!v.paused && !v.ended) {
                        anyPlaying = true;
                        break;
                    }
                }
                if (window.__msmWasPlaying !== anyPlaying) {
                    window.__msmWasPlaying = anyPlaying;
                    if (window.MsmYtBridge && window.MsmYtBridge.onVideoPlayingChanged) {
                        window.MsmYtBridge.onVideoPlayingChanged(anyPlaying);
                    }
                }
            } catch (e) {}
        };

        var emitIfChanged = function() {
            applyPlayerLayout();
            reportPlaying();
            try {
                var href = window.location.href;
                if (href && href !== window.__msmLastHref) {
                    window.__msmLastHref = href;
                    window.__msmForceLayout = true;
                    setTimeout(applyPlayerLayout, 250);
                    setTimeout(applyPlayerLayout, 750);
                    if (window.MsmYtBridge) {
                        window.MsmYtBridge.onUrlChanged(href);
                    }
                }
            } catch (e) {}
        };
        if (window.__msmHookInstalled) {
            emitIfChanged();
            return;
        }
        window.__msmHookInstalled = true;
        ['play', 'playing', 'pause', 'ended', 'emptied', 'waiting'].forEach(function(evt) {
            document.addEventListener(evt, reportPlaying, true);
        });
        document.addEventListener('loadedmetadata', function() {
            window.__msmForceLayout = true;
            applyPlayerLayout();
        }, true);
        window.addEventListener('resize', function() {
            window.__msmForceLayout = true;
            applyPlayerLayout();
        });
        window.addEventListener('scroll', function() {
            if (window.__msmStyleState === 'watch') {
                var topFixEl = document.querySelector('[data-msm-topfix="1"]');
                if (topFixEl) {
                    var hdr = document.querySelector('#header-bar, ytm-mobile-topbar-renderer, header.mobile-topbar-header');
                    var hr = hdr ? hdr.getBoundingClientRect() : null;
                    var expTop = (hr && hr.top >= -2 && hr.bottom > 0) ? Math.round(hr.bottom) : 0;
                    topFixEl.style.setProperty('top', expTop + 'px', 'important');
                }
            }
        }, { passive: true });
        var origPush = history.pushState;
        history.pushState = function() {
            var res = origPush.apply(this, arguments);
            setTimeout(emitIfChanged, 60);
            return res;
        };
        var origReplace = history.replaceState;
        history.replaceState = function() {
            var res = origReplace.apply(this, arguments);
            setTimeout(emitIfChanged, 60);
            return res;
        };
        window.addEventListener('popstate', emitIfChanged);
        window.addEventListener('hashchange', emitIfChanged);
        window.addEventListener('yt-navigate-finish', function() {
            window.__msmForceLayout = true;
            emitIfChanged();
        });
        setInterval(emitIfChanged, 600);
        emitIfChanged();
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

private fun resolveBrowserInputToUrl(input: String, defaultSearchHost: String): String {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return YOUTUBE_MOBILE_URL
    if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
    if (!trimmed.contains(" ") && trimmed.contains(".")) return "https://$trimmed"
    val encoded = URLEncoder.encode(trimmed, "UTF-8")
    return if ("youtube" in defaultSearchHost.lowercase()) {
        "https://m.youtube.com/results?search_query=$encoded"
    } else {
        "https://www.google.com/search?q=$encoded"
    }
}

private fun extractIntentFallbackUrl(intentUrl: String): String? {
    if (!intentUrl.startsWith("intent://")) return null
    return runCatching {
        val marker = "S.browser_fallback_url="
        val idx = intentUrl.indexOf(marker)
        if (idx >= 0) {
            val start = idx + marker.length
            val end = intentUrl.indexOf(';', start).let { if (it < 0) intentUrl.length else it }
            Uri.decode(intentUrl.substring(start, end))
        } else {
            null
        }
    }.getOrNull()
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
    site: SavedSite,
    activeDownloadCount: Int,
    onOpenDownloadsTab: () -> Unit,
    onExtractVideoOrPlaylist: (url: String, forcePlaylist: Boolean) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { UrlAndFileUtils.findActivity(context) }
    val keyboard = LocalSoftwareKeyboardController.current
    val homeUrl = remember(site.url) { normalizeBrowserStartUrl(site.url) }
    var currentUrl by remember(homeUrl) { mutableStateOf(homeUrl) }
    var isEditingUrl by remember { mutableStateOf(false) }
    var urlInput by remember(homeUrl) { mutableStateOf(homeUrl) }
    val urlFocusRequester = remember { FocusRequester() }
    var canGoBack by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isWebVideoPlaying by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val transparentVideoPoster = remember {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.TRANSPARENT)
        }
    }

    val webView = remember(homeUrl) {
        WebView(context).apply {
            val targetWebView = this
            setBackgroundColor(android.graphics.Color.parseColor("#090D16"))
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(targetWebView, true)
            }
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = false
                displayZoomControls = false
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                // Strip WebView markers while preserving genuine Chromium version so YouTube serves real mobile web UI
                userAgentString = WebSettings.getDefaultUserAgent(context)
                    .replace(Regex(""";\s*wv\b"""), "")
                    .replace(Regex("""\bVersion/\d+\.\d+\s*"""), "")
            }
            addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun onUrlChanged(url: String?) {
                        if (!url.isNullOrBlank()) {
                            post {
                                currentUrl = url
                                if (!isEditingUrl) urlInput = url
                                canGoBack = canGoBack()
                            }
                        }
                    }

                    @JavascriptInterface
                    fun onVideoPlayingChanged(playing: Boolean) {
                        post {
                            isWebVideoPlaying = playing
                        }
                    }
                },
                "MsmYtBridge"
            )
            webChromeClient = object : WebChromeClient() {
                override fun getDefaultVideoPoster(): Bitmap = transparentVideoPoster

                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    loadProgress = newProgress
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null) return
                    customViewCallback?.onCustomViewHidden()
                    customFullscreenView = view
                    customViewCallback = callback
                    targetWebView.evaluateJavascript(
                        "window.__msmIsFullscreen=true;window.__msmForceLayout=true;window.__msmApplyLayout&&window.__msmApplyLayout();",
                        null
                    )
                    UrlAndFileUtils.setVideoFullscreenMode(activity, fullscreen = true)
                }

                override fun onHideCustomView() {
                    customViewCallback?.onCustomViewHidden()
                    customViewCallback = null
                    customFullscreenView = null
                    UrlAndFileUtils.setVideoFullscreenMode(activity, fullscreen = false)
                    targetWebView.evaluateJavascript(
                        "window.__msmIsFullscreen=false;window.__msmForceLayout=true;window.__msmApplyLayout&&window.__msmApplyLayout();",
                        null
                    )
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val reqUrl = request?.url?.toString() ?: return false
                    if (reqUrl.startsWith("http://") || reqUrl.startsWith("https://")) {
                        return false
                    }
                    // Keep intent:// links inside our WebView if they specify a browser fallback URL
                    extractIntentFallbackUrl(reqUrl)?.let { fallback ->
                        if (fallback.startsWith("http://") || fallback.startsWith("https://")) {
                            view?.loadUrl(fallback)
                        }
                    }
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                        if (!isEditingUrl) urlInput = url
                    }
                    canGoBack = view?.canGoBack() ?: false
                }

                override fun onPageCommitVisible(view: WebView?, url: String?) {
                    view?.evaluateJavascript(YT_SPA_URL_HOOK_JS, null)
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                        if (!isEditingUrl) urlInput = url
                    }
                    canGoBack = view?.canGoBack() ?: false
                    view?.evaluateJavascript(YT_SPA_URL_HOOK_JS, null)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                        if (!isEditingUrl) urlInput = url
                    }
                    canGoBack = view?.canGoBack() ?: false
                    view?.evaluateJavascript(YT_SPA_URL_HOOK_JS, null)
                    CookieManager.getInstance().flush()
                }
            }
            loadUrl(homeUrl)
        }
    }

    val keepScreenAwake = isWebVideoPlaying || customFullscreenView != null
    LaunchedEffect(keepScreenAwake) {
        webView.keepScreenOn = keepScreenAwake
        customFullscreenView?.keepScreenOn = keepScreenAwake
        UrlAndFileUtils.setKeepScreenOn(activity, keepScreenAwake)
    }

    DisposableEffect(webView) {
        onDispose {
            webView.keepScreenOn = false
            customFullscreenView?.keepScreenOn = false
            UrlAndFileUtils.setKeepScreenOn(activity, false)
            UrlAndFileUtils.setVideoFullscreenMode(activity, fullscreen = false)
            customViewCallback?.onCustomViewHidden()
            customViewCallback = null
            customFullscreenView = null
            CookieManager.getInstance().flush()
            webView.destroy()
        }
    }

    BackHandler {
        when {
            customFullscreenView != null -> {
                UrlAndFileUtils.setVideoFullscreenMode(activity, fullscreen = false)
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
                customFullscreenView = null
                webView.evaluateJavascript(
                    "window.__msmIsFullscreen=false;window.__msmForceLayout=true;window.__msmApplyLayout&&window.__msmApplyLayout();",
                    null
                )
            }
            isEditingUrl -> {
                isEditingUrl = false
                urlInput = currentUrl
            }
            webView.canGoBack() -> webView.goBack()
            else -> onClose()
        }
    }

    val isVideoPage = UrlAndFileUtils.extractYouTubeVideoId(currentUrl) != null
    val isPurePlaylist = UrlAndFileUtils.isPureYouTubePlaylistUrl(currentUrl)
    val playlistId = UrlAndFileUtils.extractYouTubePlaylistId(currentUrl)
    val isOtherDownloadablePage = !isVideoPage && !isPurePlaylist && isDeepNonYouTubeMediaUrl(currentUrl)
    val showDownloadDock = isVideoPage || isPurePlaylist || isOtherDownloadablePage

    fun submitUrlBar() {
        keyboard?.hide()
        isEditingUrl = false
        val target = resolveBrowserInputToUrl(urlInput, homeUrl)
        urlInput = target
        currentUrl = target
        webView.loadUrl(target)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GlassPalette.DeepMidnight)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Frosted Browser Chrome: Icons + Visible Editable URL Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GlassPalette.ModalSurface.copy(alpha = 0.96f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Window",
                            tint = GlassPalette.TextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))
                    PlatformLogoBadge(site = site, size = 24.dp)
                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = site.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    // Always-visible Downloads Queue Icon (with badge count when active)
                    IconButton(
                        onClick = onOpenDownloadsTab,
                        modifier = Modifier.size(34.dp)
                    ) {
                        BadgedBox(
                            badge = {
                                if (activeDownloadCount > 0) {
                                    Badge(containerColor = GlassPalette.ElectricCyan) {
                                        Text(
                                            text = activeDownloadCount.toString(),
                                            color = GlassPalette.DeepMidnight,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Downloads Queue",
                                tint = if (activeDownloadCount > 0) GlassPalette.ElectricCyan else GlassPalette.TextPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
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
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            isEditingUrl = false
                            webView.loadUrl(homeUrl)
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = "Home",
                            tint = GlassPalette.ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            isEditingUrl = false
                            webView.reload()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reload",
                            tint = GlassPalette.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Compact URL Bar Pill (Always shows live URL, 1-tap Copy, or tap to Edit/Search)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 7.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(
                            width = 1.dp,
                            color = if (isEditingUrl) GlassPalette.ElectricCyan.copy(alpha = 0.65f)
                            else Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            if (!isEditingUrl) {
                                urlInput = currentUrl
                                isEditingUrl = true
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = GlassPalette.ElectricCyan,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))

                    Box(modifier = Modifier.weight(1f)) {
                        if (isEditingUrl) {
                            LaunchedEffect(Unit) {
                                runCatching { urlFocusRequester.requestFocus() }
                            }
                            BasicTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = GlassPalette.TextPrimary,
                                    fontSize = 12.sp
                                ),
                                cursorBrush = SolidColor(GlassPalette.ElectricCyan),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(onGo = { submitUrlBar() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(urlFocusRequester)
                            )
                        } else {
                            Text(
                                text = currentUrl,
                                fontSize = 11.sp,
                                color = GlassPalette.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    if (isEditingUrl) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(GlassPalette.ElectricCyan.copy(alpha = 0.22f))
                                .clickable { submitUrlBar() }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Go",
                                    tint = GlassPalette.ElectricCyan,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = "Go",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GlassPalette.ElectricCyan
                                )
                            }
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy URL",
                            tint = GlassPalette.TextSecondary,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("URL", currentUrl))
                                    Toast.makeText(context, "URL copied", Toast.LENGTH_SHORT).show()
                                }
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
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

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Docked Non-Overlapping Download Bar (never covers Shorts Subscribe/Share buttons!)
            AnimatedVisibility(
                visible = showDownloadDock,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GlassPalette.ModalSurface.copy(alpha = 0.96f))
                ) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        playlistId?.takeIf { isVideoPage && it.isNotBlank() }?.let {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(GlassPalette.ElectricCyan.copy(alpha = 0.14f))
                                    .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                    .clickable {
                                        onExtractVideoOrPlaylist(currentUrl, true)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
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
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(GlassPalette.ElectricCyan, GlassPalette.AzureBlue)
                                    )
                                )
                                .clickable {
                                    onExtractVideoOrPlaylist(currentUrl, isPurePlaylist)
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isPurePlaylist) Icons.AutoMirrored.Rounded.PlaylistPlay else Icons.Rounded.Download,
                                contentDescription = "Download",
                                tint = GlassPalette.DeepMidnight,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    isPurePlaylist -> "Download Full Playlist"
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

        // Fullscreen WebView Video Overlay (onShowCustomView)
        customFullscreenView?.let { fsView ->
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        (fsView.parent as? ViewGroup)?.removeView(fsView)
                        addView(
                            fsView,
                            ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
