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
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.msmmovin.tubemate.ui.components.GlassAccentButton
import com.msmmovin.tubemate.ui.components.GlassCard
import com.msmmovin.tubemate.ui.components.PlatformLogoBadge
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils
import java.net.URI
import java.net.URLEncoder

private const val YOUTUBE_MOBILE_URL = "https://m.youtube.com/"
private const val GOOGLE_HOME_URL = "https://www.google.com/"
private const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

/**
 * Lightweight SPA URL tracker + self-correcting /watch 16:9 layout & spacer sync + non-YouTube DOM media probe.
 */
private const val YT_SPA_URL_HOOK_JS = """
    (function() {
        var isYtHost = function() {
            var h = (window.location.hostname || '').toLowerCase();
            return h.indexOf('youtube.com') !== -1 || h.indexOf('youtu.be') !== -1;
        };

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
                var isWatch = !!(isYtHost() && window.location.pathname && window.location.pathname.indexOf('/watch') === 0);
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

        var scanDomMedia = function(includeLinks) {
            try {
                if (isYtHost()) return;
                if (!window.MsmYtBridge || !window.MsmYtBridge.onWebMediaDetected) return;
                var title = document.title || '';
                var seen = window.__msmSentMedia || (window.__msmSentMedia = {});
                var mediaNodes = document.querySelectorAll('video, source, audio');
                for (var i = 0; i < mediaNodes.length; i++) {
                    var el = mediaNodes[i];
                    var src = el.currentSrc || el.getAttribute('src') || el.src || '';
                    if (!src || src.indexOf('http') !== 0 || src.indexOf('blob:') === 0) continue;
                    if (seen[src]) continue;
                    seen[src] = true;
                    var t = el.getAttribute('type') || (el.tagName === 'AUDIO' ? 'audio/*' : 'video/mp4');
                    window.MsmYtBridge.onWebMediaDetected(src, title, t);
                }
                if (includeLinks) {
                    var anchors = document.querySelectorAll('a[href]');
                    var rx = /\.(mp4|mkv|webm|mov|avi|m4v|m3u8|mpd|mp3|m4a|aac|zip|pdf|apk)(\?|#|$)/i;
                    for (var j = 0; j < anchors.length && j < 250; j++) {
                        var href = anchors[j].href || '';
                        if (href.indexOf('http') === 0 && rx.test(href) && !seen[href]) {
                            seen[href] = true;
                            var linkTitle = (anchors[j].textContent || '').trim() || title;
                            window.MsmYtBridge.onWebMediaDetected(href, linkTitle, '');
                        }
                    }
                }
            } catch (e) {}
        };
        window.__msmScanDomMedia = function() {
            window.__msmSentMedia = {};
            scanDomMedia(true);
        };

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
                scanDomMedia(false);
            } catch (e) {}
        };

        var emitIfChanged = function() {
            applyPlayerLayout();
            reportPlaying();
            try {
                var href = window.location.href;
                if (href && href !== window.__msmLastHref) {
                    window.__msmLastHref = href;
                    window.__msmSentMedia = {};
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
            scanDomMedia(false);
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

private class BrowserRuntimeState(
    @Volatile var pageUrl: String,
    @Volatile var pageTitle: String,
    @Volatile var userAgent: String,
    @Volatile var lastMainPageKey: String
)

private data class DetectedWebMedia(
    val url: String,
    val title: String,
    val extension: String,
    val mimeType: String,
    val isHls: Boolean,
    val host: String,
    val userAgent: String,
    val referer: String,
    val cookie: String
)

private data class PendingDirectDownload(
    val url: String,
    val fileName: String,
    val baseTitle: String,
    val extension: String,
    val mimeType: String,
    val sizeBytes: Long,
    val userAgent: String,
    val referer: String,
    val cookie: String
)

private val MEDIA_STREAM_EXT_REGEX = Regex("""\.([a-z0-9]{2,5})(?:$|[?#])""", RegexOption.IGNORE_CASE)
private val DOWNLOADABLE_MEDIA_EXTS = setOf(
    "mp4", "m3u8", "mpd", "mkv", "webm", "mov", "avi", "m4v", "3gp", "flv",
    "mp3", "m4a", "aac", "ogg", "flac", "wav"
)
private val IGNORED_STATIC_EXTS = setOf(
    "js", "mjs", "css", "png", "jpg", "jpeg", "webp", "gif", "svg", "ico",
    "woff", "woff2", "ttf", "otf", "eot", "map", "vtt", "srt", "ts", "json", "xml", "html"
)
private val AD_OR_YT_HOSTS = listOf(
    "youtube.com", "youtu.be", "googlevideo.com", "ytimg.com", "ggpht.com",
    "doubleclick.net", "googlesyndication.com", "google-analytics.com", "googletagmanager.com"
)

private fun isYouTubeHost(url: String): Boolean {
    val host = runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")
    return "youtube.com" in host || "youtu.be" in host
}

private fun extractHostAndPathKey(url: String): String {
    return runCatching {
        val uri = URI(url)
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path.orEmpty()
        "$host$path"
    }.getOrDefault(url)
}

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

private fun resolveBrowserInputToUrl(input: String, currentPageUrl: String): String {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return currentPageUrl
    if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
    if (!trimmed.contains(" ") && trimmed.contains(".")) return "https://$trimmed"
    val encoded = URLEncoder.encode(trimmed, "UTF-8")
    return if (isYouTubeHost(currentPageUrl)) {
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
        // Skip search engine results pages unless user opens a target website or sniffer catches media
        if (("google." in host && (path.isBlank() || path == "search")) ||
            ("bing.com" in host && (path.isBlank() || path == "search")) ||
            ("duckduckgo.com" in host && path.isBlank())
        ) {
            return false
        }
        path.isNotBlank() || !uri.query.isNullOrBlank()
    } catch (_: Exception) {
        false
    }
}

private fun buildSniffedMediaCandidate(
    url: String,
    titleHint: String,
    mimeHint: String,
    referer: String,
    userAgent: String,
    cookie: String,
    allowUnknownPath: Boolean = false
): DetectedWebMedia? {
    if (!url.startsWith("http://") && !url.startsWith("https://")) return null
    val host = runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")
    if (host.isBlank() || AD_OR_YT_HOSTS.any { it in host }) return null

    val lowerUrl = url.lowercase()
    val pathOnly = lowerUrl.substringBefore('?').substringBefore('#')
    val extFromPath = MEDIA_STREAM_EXT_REGEX.find(pathOnly)?.groupValues?.getOrNull(1)?.lowercase().orEmpty()
    if (extFromPath in IGNORED_STATIC_EXTS) return null

    val lowerMime = mimeHint.lowercase()
    val matchedExt = when {
        extFromPath in DOWNLOADABLE_MEDIA_EXTS -> extFromPath
        "mpegurl" in lowerMime || ".m3u8" in lowerUrl -> "m3u8"
        "dash+xml" in lowerMime || ".mpd" in lowerUrl -> "mpd"
        "video/webm" in lowerMime -> "webm"
        "video/x-matroska" in lowerMime -> "mkv"
        "video/" in lowerMime || "mime=video" in lowerUrl -> "mp4"
        "audio/mpeg" in lowerMime -> "mp3"
        "audio/mp4" in lowerMime -> "m4a"
        "audio/" in lowerMime || "mime=audio" in lowerUrl -> "mp3"
        allowUnknownPath -> extFromPath.ifBlank { "mp4" }
        else -> return null
    }

    val cleanMime = when {
        lowerMime.isNotBlank() -> mimeHint
        matchedExt == "m3u8" -> "application/vnd.apple.mpegurl"
        matchedExt == "mpd" -> "application/dash+xml"
        matchedExt == "webm" -> "video/webm"
        matchedExt == "mkv" -> "video/x-matroska"
        matchedExt in setOf("mp3", "m4a", "aac", "ogg", "flac", "wav") -> "audio/$matchedExt"
        else -> "video/mp4"
    }

    val fileHint = pathOnly.substringAfterLast('/').substringBefore('.').takeIf {
        it.length in 2..60 && it != "master" && it != "index" && it != "playlist" && it != "video" && it != "stream"
    }
    val resolvedTitle = titleHint.trim()
        .ifBlank { fileHint ?: "${host.removePrefix("www.")} Media" }
        .take(90)

    return DetectedWebMedia(
        url = url,
        title = resolvedTitle,
        extension = matchedExt,
        mimeType = cleanMime,
        isHls = matchedExt == "m3u8" || matchedExt == "mpd",
        host = host.removePrefix("www."),
        userAgent = userAgent,
        referer = referer,
        cookie = cookie
    )
}

/**
 * Full-screen Frosted Glass In-App Browser Window with Snaptube-style 1-row Dark Glass header,
 * live Google/web search, WebView DownloadListener, and background MP4/MKV/M3U8 media sniffer.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppSiteBrowserWindow(
    site: SavedSite,
    savedSites: List<SavedSite>,
    activeDownloadCount: Int,
    onSwitchSite: (SavedSite) -> Unit,
    onOpenDownloadsTab: () -> Unit,
    onExtractVideoOrPlaylist: (url: String, forcePlaylist: Boolean) -> Unit,
    onStartDirectDownload: (
        title: String,
        streamUrl: String,
        extension: String,
        mimeType: String,
        sizeBytes: Long,
        userAgent: String,
        referer: String,
        cookie: String
    ) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { UrlAndFileUtils.findActivity(context) }
    val keyboard = LocalSoftwareKeyboardController.current
    val homeUrl = remember(site.url) { normalizeBrowserStartUrl(site.url) }

    val mobileUserAgent = remember(context) {
        WebSettings.getDefaultUserAgent(context)
            .replace(Regex(""";\s*wv\b"""), "")
            .replace(Regex("""\bVersion/\d+\.\d+\s*"""), "")
    }
    val runtimeState = remember {
        BrowserRuntimeState(
            pageUrl = homeUrl,
            pageTitle = site.name,
            userAgent = mobileUserAgent,
            lastMainPageKey = extractHostAndPathKey(homeUrl)
        )
    }

    var currentUrl by remember { mutableStateOf(homeUrl) }
    var isEditingUrl by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf(homeUrl) }
    val urlFocusRequester = remember { FocusRequester() }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var desktopMode by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var lastLoadedHomeUrl by remember { mutableStateOf("") }
    var isWebVideoPlaying by remember { mutableStateOf(false) }
    var showSitesMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showDetectedMediaSheet by remember { mutableStateOf(false) }
    var pendingDirectDownload by remember { mutableStateOf<PendingDirectDownload?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val detectedMediaList = remember { mutableStateListOf<DetectedWebMedia>() }

    fun pushDetectedMedia(item: DetectedWebMedia) {
        val cleanNew = item.url.substringBefore('#')
        val existingIdx = detectedMediaList.indexOfFirst { it.url.substringBefore('#') == cleanNew }
        if (existingIdx >= 0) {
            val prev = detectedMediaList[existingIdx]
            if (prev.title.isBlank() && item.title.isNotBlank()) {
                detectedMediaList[existingIdx] = prev.copy(title = item.title)
            }
            return
        }
        detectedMediaList.add(0, item)
        if (detectedMediaList.size > 25) {
            detectedMediaList.removeRange(25, detectedMediaList.size)
        }
    }

    val transparentVideoPoster = remember {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.TRANSPARENT)
        }
    }

    val webView = remember {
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
                userAgentString = mobileUserAgent
            }
            addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun onUrlChanged(url: String?) {
                        if (!url.isNullOrBlank()) {
                            post {
                                currentUrl = url
                                runtimeState.pageUrl = url
                                runtimeState.pageTitle = title.orEmpty()
                                if (!isEditingUrl) urlInput = url
                                canGoBack = canGoBack()
                                canGoForward = canGoForward()
                            }
                        }
                    }

                    @JavascriptInterface
                    fun onVideoPlayingChanged(playing: Boolean) {
                        post {
                            isWebVideoPlaying = playing
                        }
                    }

                    @JavascriptInterface
                    fun onWebMediaDetected(streamUrl: String?, pageTitle: String?, mimeType: String?) {
                        val rawUrl = streamUrl?.trim().orEmpty()
                        if (rawUrl.isBlank()) return
                        val pageReferer = runtimeState.pageUrl
                        if (isYouTubeHost(pageReferer)) return
                        val ua = runtimeState.userAgent
                        val cookie = runCatching { CookieManager.getInstance().getCookie(rawUrl) }.getOrNull().orEmpty()
                        val candidate = buildSniffedMediaCandidate(
                            url = rawUrl,
                            titleHint = pageTitle.orEmpty().ifBlank { runtimeState.pageTitle },
                            mimeHint = mimeType.orEmpty(),
                            referer = pageReferer,
                            userAgent = ua,
                            cookie = cookie,
                            allowUnknownPath = true
                        ) ?: return
                        post { pushDetectedMedia(candidate) }
                    }
                },
                "MsmYtBridge"
            )
            setDownloadListener { dlUrl, ua, contentDisposition, mimetype, contentLength ->
                if (dlUrl.startsWith("blob:") || dlUrl.startsWith("data:")) {
                    if (detectedMediaList.isNotEmpty()) {
                        showDetectedMediaSheet = true
                        Toast.makeText(context, "Select detected stream to download", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Protected blob link — try playing video or Deep Extract", Toast.LENGTH_LONG).show()
                    }
                    return@setDownloadListener
                }
                val guessedName = URLUtil.guessFileName(dlUrl, contentDisposition, mimetype).ifBlank { "Download.mp4" }
                val cleanExt = guessedName.substringAfterLast('.', "").lowercase().takeIf { it.length in 2..6 }
                    ?: buildSniffedMediaCandidate(dlUrl, "", mimetype.orEmpty(), runtimeState.pageUrl, ua.orEmpty(), "", allowUnknownPath = false)?.extension
                    ?: "bin"
                val baseName = guessedName.substringBeforeLast('.').ifBlank { guessedName }
                val cookie = runCatching { CookieManager.getInstance().getCookie(dlUrl) }.getOrNull().orEmpty()
                pendingDirectDownload = PendingDirectDownload(
                    url = dlUrl,
                    fileName = guessedName,
                    baseTitle = baseName,
                    extension = cleanExt,
                    mimeType = mimetype.orEmpty(),
                    sizeBytes = contentLength,
                    userAgent = ua?.takeIf { it.isNotBlank() } ?: runtimeState.userAgent,
                    referer = runtimeState.pageUrl,
                    cookie = cookie
                )
            }
            webChromeClient = object : WebChromeClient() {
                override fun getDefaultVideoPoster(): Bitmap = transparentVideoPoster

                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    loadProgress = newProgress
                }

                override fun onReceivedTitle(view: WebView?, pageTitle: String?) {
                    if (!pageTitle.isNullOrBlank()) {
                        runtimeState.pageTitle = pageTitle
                    }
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
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val reqUrl = request?.url?.toString()
                    val pageRef = runtimeState.pageUrl
                    if (!reqUrl.isNullOrBlank() && !isYouTubeHost(pageRef)) {
                        val reqUa = request.requestHeaders?.get("User-Agent")?.takeIf { it.isNotBlank() }
                            ?: runtimeState.userAgent
                        val candidate = buildSniffedMediaCandidate(
                            url = reqUrl,
                            titleHint = runtimeState.pageTitle,
                            mimeHint = "",
                            referer = pageRef,
                            userAgent = reqUa,
                            cookie = "",
                            allowUnknownPath = false
                        )
                        if (candidate != null) {
                            val cookie = runCatching { CookieManager.getInstance().getCookie(reqUrl) }.getOrNull().orEmpty()
                            val enriched = if (cookie.isNotBlank()) candidate.copy(cookie = cookie) else candidate
                            targetWebView.post { pushDetectedMedia(enriched) }
                        }
                    }
                    return null
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val reqUrl = request?.url?.toString() ?: return false
                    if (reqUrl.startsWith("http://") || reqUrl.startsWith("https://")) {
                        return false
                    }
                    extractIntentFallbackUrl(reqUrl)?.let { fallback ->
                        if (fallback.startsWith("http://") || fallback.startsWith("https://")) {
                            view?.loadUrl(fallback)
                        }
                    }
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    if (!url.isNullOrBlank()) {
                        val key = extractHostAndPathKey(url)
                        if (key != runtimeState.lastMainPageKey) {
                            runtimeState.lastMainPageKey = key
                            detectedMediaList.clear()
                        }
                        currentUrl = url
                        runtimeState.pageUrl = url
                        if (!isEditingUrl) urlInput = url
                    }
                    canGoBack = view?.canGoBack() ?: false
                    canGoForward = view?.canGoForward() ?: false
                }

                override fun onPageCommitVisible(view: WebView?, url: String?) {
                    view?.evaluateJavascript(YT_SPA_URL_HOOK_JS, null)
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                        runtimeState.pageUrl = url
                        if (!isEditingUrl) urlInput = url
                    }
                    canGoBack = view?.canGoBack() ?: false
                    canGoForward = view?.canGoForward() ?: false
                    view?.evaluateJavascript(YT_SPA_URL_HOOK_JS, null)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                        runtimeState.pageUrl = url
                        if (!isEditingUrl) urlInput = url
                    }
                    runtimeState.pageTitle = view?.title.orEmpty()
                    canGoBack = view?.canGoBack() ?: false
                    canGoForward = view?.canGoForward() ?: false
                    view?.evaluateJavascript(YT_SPA_URL_HOOK_JS, null)
                    if (!url.isNullOrBlank() && !isYouTubeHost(url)) {
                        view?.evaluateJavascript("window.__msmScanDomMedia&&window.__msmScanDomMedia();", null)
                    }
                    CookieManager.getInstance().flush()
                }
            }
        }
    }

    LaunchedEffect(homeUrl) {
        if (lastLoadedHomeUrl != homeUrl) {
            lastLoadedHomeUrl = homeUrl
            isEditingUrl = false
            detectedMediaList.clear()
            runtimeState.lastMainPageKey = extractHostAndPathKey(homeUrl)
            runtimeState.pageUrl = homeUrl
            runtimeState.pageTitle = site.name
            currentUrl = homeUrl
            urlInput = homeUrl
            webView.loadUrl(homeUrl)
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
            showDetectedMediaSheet -> showDetectedMediaSheet = false
            pendingDirectDownload != null -> pendingDirectDownload = null
            isEditingUrl -> {
                isEditingUrl = false
                urlInput = currentUrl
            }
            webView.canGoBack() -> webView.goBack()
            else -> onClose()
        }
    }

    val isYtCurrent = isYouTubeHost(currentUrl)
    val isVideoPage = isYtCurrent && UrlAndFileUtils.extractYouTubeVideoId(currentUrl) != null
    val isPurePlaylist = isYtCurrent && UrlAndFileUtils.isPureYouTubePlaylistUrl(currentUrl)
    val playlistId = if (isYtCurrent) UrlAndFileUtils.extractYouTubePlaylistId(currentUrl) else null
    val isOtherDownloadablePage = !isYtCurrent && isDeepNonYouTubeMediaUrl(currentUrl)
    val hasDetectedWebMedia = !isYtCurrent && detectedMediaList.isNotEmpty()
    val showDownloadDock = isVideoPage || isPurePlaylist || isOtherDownloadablePage || hasDetectedWebMedia
    val isHttps = currentUrl.startsWith("https://", ignoreCase = true)

    fun loadTargetUrl(targetUrl: String) {
        keyboard?.hide()
        isEditingUrl = false
        urlInput = targetUrl
        currentUrl = targetUrl
        runtimeState.pageUrl = targetUrl
        webView.loadUrl(targetUrl)
    }

    fun submitUrlBar() {
        val target = resolveBrowserInputToUrl(urlInput, currentUrl)
        loadTargetUrl(target)
    }

    fun toggleDesktopMode() {
        desktopMode = !desktopMode
        val nextUa = if (desktopMode) DESKTOP_CHROME_UA else mobileUserAgent
        runtimeState.userAgent = nextUa
        webView.settings.userAgentString = nextUa
        webView.reload()
        Toast.makeText(
            context,
            if (desktopMode) "Desktop mode enabled" else "Mobile mode restored",
            Toast.LENGTH_SHORT
        ).show()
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
            // Single-Row Snaptube-Style Top Chrome in Msm TubeMate Dark Frosted Glass
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GlassPalette.ModalSurface.copy(alpha = 0.96f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Left Quick Sites & App Home Switcher Badge ([12]-style rounded square)
                    Box {
                        Box(
                            modifier = Modifier
                                .size(29.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(
                                    width = 1.4.dp,
                                    color = GlassPalette.TextSecondary.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { showSitesMenu = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = savedSites.size.coerceAtLeast(1).toString(),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.TextPrimary
                            )
                        }

                        DropdownMenu(
                            expanded = showSitesMenu,
                            onDismissRequest = { showSitesMenu = false },
                            modifier = Modifier.background(GlassPalette.ModalSurface)
                        ) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Home,
                                        contentDescription = null,
                                        tint = GlassPalette.ElectricCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = {
                                    Text(
                                        text = "Back to Explore Home",
                                        color = GlassPalette.ElectricCyan,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {
                                    showSitesMenu = false
                                    onClose()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = GlassPalette.AzureBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = {
                                    Text(
                                        text = "Google Search",
                                        color = GlassPalette.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {
                                    showSitesMenu = false
                                    loadTargetUrl(GOOGLE_HOME_URL)
                                }
                            )
                            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                            savedSites.forEach { targetSite ->
                                DropdownMenuItem(
                                    leadingIcon = {
                                        PlatformLogoBadge(site = targetSite, size = 20.dp)
                                    },
                                    text = {
                                        Text(
                                            text = targetSite.name,
                                            color = if (targetSite.id == site.id) GlassPalette.ElectricCyan else GlassPalette.TextPrimary,
                                            fontWeight = if (targetSite.id == site.id) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 13.sp
                                        )
                                    },
                                    onClick = {
                                        showSitesMenu = false
                                        val nextHome = normalizeBrowserStartUrl(targetSite.url)
                                        if (targetSite.id == site.id) {
                                            loadTargetUrl(nextHome)
                                        } else {
                                            onSwitchSite(targetSite)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Center Spacious Dark Glass URL & Search Capsule
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.09f))
                            .border(
                                width = 1.dp,
                                color = if (isEditingUrl) GlassPalette.ElectricCyan.copy(alpha = 0.72f)
                                else Color.White.copy(alpha = 0.16f),
                                shape = CircleShape
                            )
                            .clickable {
                                if (!isEditingUrl) {
                                    urlInput = currentUrl
                                    isEditingUrl = true
                                }
                            }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isEditingUrl) Icons.Rounded.Search else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = when {
                                isEditingUrl -> GlassPalette.ElectricCyan
                                isHttps -> GlassPalette.EmeraldSuccess
                                else -> GlassPalette.AmberWarning
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))

                        Box(modifier = Modifier.weight(1f)) {
                            if (isEditingUrl) {
                                LaunchedEffect(Unit) {
                                    runCatching { urlFocusRequester.requestFocus() }
                                }
                                if (urlInput.isEmpty()) {
                                    Text(
                                        text = "Search Google or type URL...",
                                        fontSize = 13.sp,
                                        color = GlassPalette.TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = urlInput,
                                    onValueChange = { urlInput = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = GlassPalette.TextPrimary,
                                        fontSize = 13.sp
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
                                    fontSize = 13.sp,
                                    color = GlassPalette.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        if (isEditingUrl) {
                            if (urlInput.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = "Clear URL",
                                    tint = GlassPalette.TextSecondary,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { urlInput = "" }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(GlassPalette.ElectricCyan.copy(alpha = 0.22f))
                                    .clickable { submitUrlBar() }
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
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
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Reload Page",
                                tint = GlassPalette.TextSecondary,
                                modifier = Modifier
                                    .size(19.dp)
                                    .clickable { webView.reload() }
                            )
                        }
                    }

                    // Right #1: Downloads Icon (active queue badge, or green dot when page videos sniffed)
                    IconButton(
                        onClick = onOpenDownloadsTab,
                        modifier = Modifier.size(32.dp)
                    ) {
                        BadgedBox(
                            badge = {
                                when {
                                    activeDownloadCount > 0 -> {
                                        Badge(containerColor = GlassPalette.ElectricCyan) {
                                            Text(
                                                text = activeDownloadCount.toString(),
                                                color = GlassPalette.DeepMidnight,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                    hasDetectedWebMedia -> {
                                        Badge(containerColor = GlassPalette.EmeraldSuccess)
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Downloads Queue",
                                tint = when {
                                    activeDownloadCount > 0 -> GlassPalette.ElectricCyan
                                    hasDetectedWebMedia -> GlassPalette.EmeraldSuccess
                                    else -> GlassPalette.TextPrimary
                                },
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    // Right #2: More Options Menu (⋮)
                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Browser Options",
                                tint = GlassPalette.TextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                            modifier = Modifier.background(GlassPalette.ModalSurface)
                        ) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Videocam,
                                        contentDescription = null,
                                        tint = GlassPalette.ElectricCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = {
                                    Text(
                                        text = if (detectedMediaList.isNotEmpty()) {
                                            "Page Videos & Streams (${detectedMediaList.size})"
                                        } else {
                                            "Scan / Download Page Video"
                                        },
                                        color = GlassPalette.ElectricCyan,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    if (isYtCurrent && (isVideoPage || isPurePlaylist)) {
                                        onExtractVideoOrPlaylist(currentUrl, isPurePlaylist)
                                    } else {
                                        webView.evaluateJavascript("window.__msmScanDomMedia&&window.__msmScanDomMedia();", null)
                                        showDetectedMediaSheet = true
                                    }
                                }
                            )
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            DropdownMenuItem(
                                enabled = canGoBack,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = null,
                                        tint = if (canGoBack) GlassPalette.TextPrimary else GlassPalette.TextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = {
                                    Text(
                                        text = "Back",
                                        color = if (canGoBack) GlassPalette.TextPrimary else GlassPalette.TextMuted,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    if (webView.canGoBack()) webView.goBack()
                                }
                            )
                            DropdownMenuItem(
                                enabled = canGoForward,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = if (canGoForward) GlassPalette.TextPrimary else GlassPalette.TextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = {
                                    Text(
                                        text = "Forward",
                                        color = if (canGoForward) GlassPalette.TextPrimary else GlassPalette.TextMuted,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    if (webView.canGoForward()) webView.goForward()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = GlassPalette.AzureBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = {
                                    Text("Open Google Search", color = GlassPalette.TextPrimary, fontSize = 13.sp)
                                },
                                onClick = {
                                    showMoreMenu = false
                                    loadTargetUrl(GOOGLE_HOME_URL)
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Home,
                                        contentDescription = null,
                                        tint = GlassPalette.TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = {
                                    Text("${site.name} Home", color = GlassPalette.TextPrimary, fontSize = 13.sp)
                                },
                                onClick = {
                                    showMoreMenu = false
                                    loadTargetUrl(homeUrl)
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Public,
                                        contentDescription = null,
                                        tint = if (desktopMode) GlassPalette.EmeraldSuccess else GlassPalette.TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = {
                                    Text(
                                        text = if (desktopMode) "Desktop Site: ON" else "Desktop Site: OFF",
                                        color = if (desktopMode) GlassPalette.EmeraldSuccess else GlassPalette.TextPrimary,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    toggleDesktopMode()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        tint = GlassPalette.TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = {
                                    Text("Copy Page URL", color = GlassPalette.TextPrimary, fontSize = 13.sp)
                                },
                                onClick = {
                                    showMoreMenu = false
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("URL", currentUrl))
                                    Toast.makeText(context, "URL copied", Toast.LENGTH_SHORT).show()
                                }
                            )
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = GlassPalette.CoralAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = {
                                    Text("Exit Browser", color = GlassPalette.CoralAccent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                },
                                onClick = {
                                    showMoreMenu = false
                                    onClose()
                                }
                            )
                        }
                    }
                }

                // Quick Google / YouTube / Paste / Extract Suggestion Strip While Editing URL
                AnimatedVisibility(visible = isEditingUrl) {
                    val trimmedInput = urlInput.trim()
                    val directLinkInInput = UrlAndFileUtils.extractFirstUrl(trimmedInput)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 10.dp, end = 10.dp, bottom = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BrowserActionPill(
                            icon = Icons.Rounded.ContentPaste,
                            label = "Paste",
                            accent = GlassPalette.ElectricCyan
                        ) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                            if (!clip.isNullOrBlank()) {
                                urlInput = clip
                            } else {
                                Toast.makeText(context, "Clipboard empty", Toast.LENGTH_SHORT).show()
                            }
                        }

                        if (trimmedInput.isNotBlank() && directLinkInInput == null) {
                            BrowserActionPill(
                                icon = Icons.Rounded.Search,
                                label = "Google: \"${trimmedInput.take(16)}\"",
                                accent = GlassPalette.AzureBlue
                            ) {
                                val encoded = URLEncoder.encode(trimmedInput, "UTF-8")
                                loadTargetUrl("https://www.google.com/search?q=$encoded")
                            }
                            BrowserActionPill(
                                icon = Icons.Rounded.Videocam,
                                label = "YouTube: \"${trimmedInput.take(16)}\"",
                                accent = Color(0xFFFF3B5C)
                            ) {
                                val encoded = URLEncoder.encode(trimmedInput, "UTF-8")
                                loadTargetUrl("https://m.youtube.com/results?search_query=$encoded")
                            }
                        }

                        if (directLinkInInput != null) {
                            BrowserActionPill(
                                icon = Icons.Rounded.Download,
                                label = "Extract Formats",
                                accent = GlassPalette.EmeraldSuccess
                            ) {
                                keyboard?.hide()
                                isEditingUrl = false
                                onExtractVideoOrPlaylist(directLinkInInput, false)
                            }
                        }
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

            // Docked Non-Overlapping Download Bar (YouTube Watch/Playlist OR Non-YT Web Media/Extract)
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
                        if (isYtCurrent) {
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
                                    text = if (isPurePlaylist) "Download Full Playlist" else "Download Video / MP3",
                                    color = GlassPalette.DeepMidnight,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            // Non-YouTube Website Dock: Sniffed Videos Sheet + Deep Page Extract
                            if (isOtherDownloadablePage) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(GlassPalette.ElectricCyan.copy(alpha = 0.14f))
                                        .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.58f), RoundedCornerShape(14.dp))
                                        .clickable {
                                            onExtractVideoOrPlaylist(currentUrl, false)
                                        }
                                        .padding(horizontal = 13.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = "Extract Page",
                                        tint = GlassPalette.ElectricCyan,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Extract",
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
                                            if (hasDetectedWebMedia) {
                                                listOf(GlassPalette.EmeraldSuccess, GlassPalette.ElectricCyan)
                                            } else {
                                                listOf(GlassPalette.ElectricCyan, GlassPalette.AzureBlue)
                                            }
                                        )
                                    )
                                    .clickable {
                                        webView.evaluateJavascript("window.__msmScanDomMedia&&window.__msmScanDomMedia();", null)
                                        if (hasDetectedWebMedia) {
                                            showDetectedMediaSheet = true
                                        } else {
                                            onExtractVideoOrPlaylist(currentUrl, false)
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (hasDetectedWebMedia) Icons.Rounded.Videocam else Icons.Rounded.Download,
                                    contentDescription = "Download Media",
                                    tint = GlassPalette.DeepMidnight,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (hasDetectedWebMedia) {
                                        "Download Video (${detectedMediaList.size} Found)"
                                    } else {
                                        "Download Formats"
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

    // Direct Download Link Confirmation Dialog (from WebView DownloadListener)
    pendingDirectDownload?.let { pending ->
        var editableTitle by remember(pending.url) { mutableStateOf(pending.baseTitle) }
        val hostLabel = remember(pending.url) {
            runCatching { URI(pending.url).host?.removePrefix("www.") }.getOrNull().orEmpty()
        }
        AlertDialog(
            onDismissRequest = { pendingDirectDownload = null },
            containerColor = GlassPalette.ModalSurface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = GlassPalette.ElectricCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Download File",
                        color = GlassPalette.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editableTitle,
                        onValueChange = { editableTitle = it },
                        label = { Text("Save Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(GlassPalette.ElectricCyan.copy(alpha = 0.16f))
                                .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = pending.extension.uppercase(),
                                color = GlassPalette.ElectricCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Text(
                            text = if (pending.sizeBytes > 0L) {
                                UrlAndFileUtils.formatBytes(pending.sizeBytes)
                            } else {
                                "Direct stream"
                            },
                            color = GlassPalette.TextSecondary,
                            fontSize = 12.sp
                        )
                        if (hostLabel.isNotBlank()) {
                            Text(
                                text = "• $hostLabel",
                                color = GlassPalette.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                GlassAccentButton(
                    onClick = {
                        val finalName = editableTitle.trim().ifBlank { pending.baseTitle }
                        pendingDirectDownload = null
                        onStartDirectDownload(
                            finalName,
                            pending.url,
                            pending.extension,
                            pending.mimeType,
                            pending.sizeBytes,
                            pending.userAgent,
                            pending.referer,
                            pending.cookie
                        )
                    },
                    cornerRadius = 12.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = "Download Now",
                        color = GlassPalette.DeepMidnight,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDirectDownload = null }) {
                    Text("Cancel", color = GlassPalette.TextSecondary)
                }
            }
        )
    }

    // Detected Page Videos & Streams Modal Sheet (Non-YouTube Websites)
    if (showDetectedMediaSheet) {
        DetectedWebMediaSheet(
            pageUrl = currentUrl,
            items = detectedMediaList.toList(),
            onRescan = {
                webView.evaluateJavascript("window.__msmScanDomMedia&&window.__msmScanDomMedia();", null)
                Toast.makeText(context, "Scanning page videos...", Toast.LENGTH_SHORT).show()
            },
            onSelectItem = { chosen ->
                showDetectedMediaSheet = false
                onStartDirectDownload(
                    chosen.title,
                    chosen.url,
                    chosen.extension,
                    chosen.mimeType,
                    -1L,
                    chosen.userAgent,
                    chosen.referer,
                    chosen.cookie
                )
            },
            onDeepExtract = {
                showDetectedMediaSheet = false
                onExtractVideoOrPlaylist(currentUrl, false)
            },
            onDismiss = { showDetectedMediaSheet = false }
        )
    }
}

@Composable
private fun BrowserActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.45f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = GlassPalette.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetectedWebMediaSheet(
    pageUrl: String,
    items: List<DetectedWebMedia>,
    onRescan: () -> Unit,
    onSelectItem: (DetectedWebMedia) -> Unit,
    onDeepExtract: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GlassPalette.ModalSurface,
        contentColor = GlassPalette.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Page Videos & Direct Links",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = GlassPalette.TextPrimary
                    )
                    Text(
                        text = pageUrl,
                        fontSize = 11.sp,
                        color = GlassPalette.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(GlassPalette.ElectricCyan.copy(alpha = 0.14f))
                        .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .clickable(onClick = onRescan)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Rescan",
                        color = GlassPalette.ElectricCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (items.isEmpty()) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 16.dp,
                    fillAlpha = 0.08f,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "No direct video or file stream caught yet",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.TextPrimary
                        )
                        Text(
                            text = "Tip: Tap Play on the page video for 1 second (or tap a download server link) and streams appear here automatically. You can also try Deep Extract below.",
                            fontSize = 11.sp,
                            color = GlassPalette.TextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items, key = { it.url }) { media ->
                        val isAudio = media.mimeType.startsWith("audio/") ||
                            media.extension in setOf("mp3", "m4a", "aac", "ogg", "flac", "wav")
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 16.dp,
                            fillAlpha = 0.08f,
                            borderAccent = GlassPalette.ElectricCyan.copy(alpha = 0.42f),
                            onClick = { onSelectItem(media) },
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(GlassPalette.ElectricCyan.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isAudio) Icons.Rounded.Audiotrack else Icons.Rounded.Videocam,
                                        contentDescription = null,
                                        tint = GlassPalette.ElectricCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = media.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = GlassPalette.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = buildString {
                                            append(if (media.isHls) "HLS MP4" else media.extension.uppercase())
                                            if (media.host.isNotBlank()) append(" • ${media.host}")
                                        },
                                        fontSize = 11.sp,
                                        color = GlassPalette.ElectricCyan,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(GlassPalette.ElectricCyan, GlassPalette.AzureBlue)
                                            )
                                        )
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "Save",
                                        color = GlassPalette.DeepMidnight,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            GlassAccentButton(
                onClick = onDeepExtract,
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 14.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = GlassPalette.DeepMidnight,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Deep Extract Page (yt-dlp Formats)",
                    color = GlassPalette.DeepMidnight,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}
