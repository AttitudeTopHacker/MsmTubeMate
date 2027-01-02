package com.msmmovin.tubemate.ui

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.msmmovin.tubemate.MsmTubeMateApp
import com.msmmovin.tubemate.data.model.AddLinkProbeState
import com.msmmovin.tubemate.data.model.BrowserTabRecord
import com.msmmovin.tubemate.data.model.DownloadItem
import com.msmmovin.tubemate.data.model.DownloadSettings
import com.msmmovin.tubemate.data.model.IdmInspectionState
import com.msmmovin.tubemate.data.model.IdmMediaChoice
import com.msmmovin.tubemate.data.model.LowStorageBannerState
import com.msmmovin.tubemate.data.model.MediaCategory
import com.msmmovin.tubemate.data.model.MediaExtractionResult
import com.msmmovin.tubemate.data.model.MediaFormatOption
import com.msmmovin.tubemate.data.model.PlatformType
import com.msmmovin.tubemate.data.model.PlaylistEntryItem
import com.msmmovin.tubemate.data.model.SavedSite
import com.msmmovin.tubemate.data.model.SearchResultItem
import com.msmmovin.tubemate.engine.BrowserMediaInspector
import com.msmmovin.tubemate.engine.SniffedStreamProbeInput
import com.msmmovin.tubemate.util.UrlAndFileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.URI

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MsmTubeMateApp
    val storageManager = app.storageManager
    val ytDlpEngine = app.ytDlpEngine
    val downloadCoordinator = app.downloadCoordinator
    val statusRepository = app.statusRepository

    val downloads: StateFlow<List<DownloadItem>> = downloadCoordinator.downloads
    val isQueuePaused: StateFlow<Boolean> = downloadCoordinator.isQueuePaused
    val lowStorageBanner: StateFlow<LowStorageBannerState?> = downloadCoordinator.lowStorageBanner

    val searchHistory: StateFlow<List<String>> = storageManager.searchHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedSites: StateFlow<List<SavedSite>> = storageManager.savedSitesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadSettings: StateFlow<DownloadSettings> = storageManager.downloadSettingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DownloadSettings())

    val waTreeUri: StateFlow<String?> = storageManager.whatsappTreeUriFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val wabTreeUri: StateFlow<String?> = storageManager.whatsappBusinessTreeUriFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _clipboardUrl = MutableStateFlow<String?>(null)
    val clipboardUrl: StateFlow<String?> = _clipboardUrl.asStateFlow()

    private val _searchResults = MutableStateFlow<List<SearchResultItem>>(emptyList())
    val searchResults: StateFlow<List<SearchResultItem>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private val _isExtracting = MutableStateFlow(false)
    val isExtracting: StateFlow<Boolean> = _isExtracting.asStateFlow()

    private val _extractionResult = MutableStateFlow<MediaExtractionResult?>(null)
    val extractionResult: StateFlow<MediaExtractionResult?> = _extractionResult.asStateFlow()

    private val _extractionError = MutableStateFlow<String?>(null)
    val extractionError: StateFlow<String?> = _extractionError.asStateFlow()

    private val _extractionStatus = MutableStateFlow("Fetching Video & Audio Formats...")
    val extractionStatus: StateFlow<String> = _extractionStatus.asStateFlow()

    private var lastFailedUrl: String? = null
    private var lastFailedPlaylistFlag: Boolean = false
    private var extractJob: Job? = null

    val lastFailedUrlSnapshot: String?
        get() = lastFailedUrl

    private val _engineVersion = MutableStateFlow("Checking...")
    val engineVersion: StateFlow<String> = _engineVersion.asStateFlow()

    private val _isUpdatingEngine = MutableStateFlow(false)
    val isUpdatingEngine: StateFlow<Boolean> = _isUpdatingEngine.asStateFlow()

    private val _browserTabs = MutableStateFlow<List<BrowserTabRecord>>(emptyList())
    val browserTabs: StateFlow<List<BrowserTabRecord>> = _browserTabs.asStateFlow()

    private val _activeBrowserTabId = MutableStateFlow<String?>(null)
    val activeBrowserTabId: StateFlow<String?> = _activeBrowserTabId.asStateFlow()

    private val _idmInspectionState = MutableStateFlow<IdmInspectionState?>(null)
    val idmInspectionState: StateFlow<IdmInspectionState?> = _idmInspectionState.asStateFlow()

    private val _addLinkProbeState = MutableStateFlow<AddLinkProbeState?>(null)
    val addLinkProbeState: StateFlow<AddLinkProbeState?> = _addLinkProbeState.asStateFlow()

    private var idmProbeJob: Job? = null
    private var addLinkProbeJob: Job? = null
    private var nextTabSeq: Long = 0L
    private val idmUrlCache = object : LinkedHashMap<String, List<IdmMediaChoice>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<IdmMediaChoice>>?): Boolean {
            return size > 24
        }
    }

    private var lastIgnoredClipboardUrl: String? = null

    init {
        refreshEngineVersion()
        viewModelScope.launch {
            val (savedTabs, savedActiveId) = storageManager.getSavedBrowserTabsSnapshot()
            if (savedTabs.isNotEmpty()) {
                val inMemTabs = _browserTabs.value
                val merged = (savedTabs + inMemTabs).distinctBy { it.id }.takeLast(40)
                _browserTabs.value = merged
                if (_activeBrowserTabId.value == null) {
                    _activeBrowserTabId.value = savedActiveId?.takeIf { id -> merged.any { it.id == id } }
                        ?: merged.lastOrNull()?.id
                }
            }
        }
    }

    fun refreshEngineVersion() {
        viewModelScope.launch {
            _engineVersion.value = ytDlpEngine.getEngineVersion()
        }
    }

    fun updateSearchQuery(value: String) {
        _searchQuery.value = value
    }

    fun clearSearchInput() {
        val previous = _searchQuery.value
        _searchQuery.value = ""
        _searchError.value = null
        val prevUrl = UrlAndFileUtils.extractFirstUrl(previous)
        if (prevUrl != null) {
            lastIgnoredClipboardUrl = prevUrl
            if (_clipboardUrl.value == prevUrl) {
                _clipboardUrl.value = null
            }
        } else {
            _searchResults.value = emptyList()
        }
        _clipboardUrl.value?.let {
            lastIgnoredClipboardUrl = it
            _clipboardUrl.value = null
        }
    }

    fun clearSearchResults() {
        _searchResults.value = emptyList()
        _searchError.value = null
    }

    fun onClipboardDetected(rawText: String?) {
        if (!downloadSettings.value.autoDetectClipboard) return
        val url = UrlAndFileUtils.extractFirstUrl(rawText) ?: return
        val currentQueryUrl = UrlAndFileUtils.extractFirstUrl(_searchQuery.value)
        if (url == lastIgnoredClipboardUrl || url == currentQueryUrl) return
        _clipboardUrl.value = url
    }

    fun dismissClipboardBanner() {
        _clipboardUrl.value?.let { lastIgnoredClipboardUrl = it }
        _clipboardUrl.value = null
    }

    fun submitQueryOrUrl(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return

        val extractedUrl = UrlAndFileUtils.extractFirstUrl(trimmed)
        if (extractedUrl != null) {
            extractUrl(extractedUrl, forcePlaylist = false)
        } else {
            searchYouTube(trimmed)
        }
    }

    fun searchYouTube(query: String) {
        viewModelScope.launch {
            _isSearching.value = true
            _searchError.value = null
            storageManager.addSearchQuery(query)

            val res = ytDlpEngine.searchYouTube(query, limit = 15)
            _isSearching.value = false
            res.fold(
                onSuccess = { list ->
                    _searchResults.value = list
                    if (list.isEmpty()) {
                        _searchError.value = "No videos found for \"$query\"."
                    }
                },
                onFailure = { err ->
                    _searchError.value = "Search failed: ${err.message}"
                }
            )
        }
    }

    fun extractUrl(url: String, forcePlaylist: Boolean = false) {
        extractJob?.cancel()
        extractJob = viewModelScope.launch {
            _clipboardUrl.value = null
            _extractionError.value = null
            _extractionStatus.value = if (forcePlaylist) {
                "Loading playlist tracks..."
            } else {
                "Fetching Video & Audio Formats..."
            }
            lastIgnoredClipboardUrl = url
            lastFailedUrl = url
            lastFailedPlaylistFlag = forcePlaylist
            _isExtracting.value = true
            try {
                val res = ytDlpEngine.extractMedia(
                    rawInput = url,
                    forcePlaylist = forcePlaylist,
                    onStatus = { status -> _extractionStatus.value = status }
                )
                if (!isActive) return@launch
                res.fold(
                    onSuccess = { result ->
                        _extractionResult.value = result
                    },
                    onFailure = { err ->
                        val detail = err.message?.takeIf { it.isNotBlank() } ?: "Extraction failed"
                        _extractionError.value = detail
                        Toast.makeText(
                            app,
                            "Could not extract media: ${detail.take(80)}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            } finally {
                _isExtracting.value = false
            }
        }
    }

    fun cancelExtraction() {
        extractJob?.cancel()
        extractJob = null
        _isExtracting.value = false
    }

    fun dismissExtractionError() {
        _extractionError.value = null
    }

    fun retryLastExtraction() {
        val url = lastFailedUrl ?: return
        extractUrl(url, lastFailedPlaylistFlag)
    }

    fun dismissExtractionSheet() {
        _extractionResult.value = null
    }

    fun startSingleDownload(extraction: MediaExtractionResult, format: MediaFormatOption) {
        downloadCoordinator.enqueueSingle(extraction, format)
        _extractionResult.value = null
        Toast.makeText(app, "Downloading ${format.label}: ${extraction.title}", Toast.LENGTH_SHORT).show()
    }

    fun startPlaylistDownload(
        extraction: MediaExtractionResult,
        entries: List<PlaylistEntryItem>,
        format: MediaFormatOption
    ) {
        downloadCoordinator.enqueuePlaylistBatch(entries, format, extraction.platform)
        _extractionResult.value = null
        Toast.makeText(app, "Queued ${entries.size} tracks in series", Toast.LENGTH_SHORT).show()
    }

    fun startDirectBrowserDownload(
        title: String,
        streamUrl: String,
        extension: String,
        mimeType: String,
        sizeBytes: Long,
        userAgent: String,
        referer: String,
        cookie: String
    ) {
        val rawCleanExt = extension.lowercase().trim().removePrefix(".")
            .ifBlank {
                when {
                    "m3u8" in mimeType.lowercase() || ".m3u8" in streamUrl.lowercase() -> "mp4"
                    "mp3" in mimeType.lowercase() || "audio/mpeg" in mimeType.lowercase() -> "mp3"
                    "audio/mp4" in mimeType.lowercase() -> "m4a"
                    "webm" in mimeType.lowercase() -> "webm"
                    "matroska" in mimeType.lowercase() -> "mkv"
                    "pdf" in mimeType.lowercase() -> "pdf"
                    "zip" in mimeType.lowercase() -> "zip"
                    "android.package-archive" in mimeType.lowercase() -> "apk"
                    else -> "mp4"
                }
            }
        val finalExt = if (rawCleanExt in setOf("m3u8", "mpd", "mpegurl")) "mp4" else rawCleanExt
        val isHls = rawCleanExt in setOf("m3u8", "mpd", "mpegurl") ||
            ".m3u8" in streamUrl.lowercase() || ".mpd" in streamUrl.lowercase()
        val isAudio = finalExt in setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav") ||
            mimeType.startsWith("audio/", ignoreCase = true)
        val cleanTitle = title.trim().ifBlank { "Web_${System.currentTimeMillis() % 100000}" }
        val hostLabel = runCatching { java.net.URI(streamUrl).host?.removePrefix("www.") }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: "Web Download"

        val format = MediaFormatOption(
            id = "web_direct_${System.currentTimeMillis()}",
            label = if (isHls) "HLS MP4" else finalExt.uppercase(),
            subtitle = hostLabel,
            category = if (isAudio) MediaCategory.AUDIO else MediaCategory.VIDEO,
            extension = finalExt,
            ytDlpFormatSelector = if (isAudio) "bestaudio/best" else "bestvideo+bestaudio/best",
            audioExtractFormat = if (isAudio) finalExt else null,
            estimatedSizeBytes = sizeBytes.takeIf { it > 0L },
            isPrimary = true,
            directVideoUrl = if (!isAudio) streamUrl else null,
            directAudioUrl = if (isAudio) streamUrl else null,
            directUserAgent = userAgent.takeIf { it.isNotBlank() },
            directVideoMimeType = if (!isAudio) mimeType.takeIf { it.isNotBlank() } else null,
            directAudioMimeType = if (isAudio) mimeType.takeIf { it.isNotBlank() } else null,
            directReferer = referer.takeIf { it.isNotBlank() },
            directCookie = cookie.takeIf { it.isNotBlank() }
        )

        val extraction = MediaExtractionResult(
            title = cleanTitle,
            uploader = hostLabel,
            durationSeconds = 0L,
            thumbnailUrl = "",
            webpageUrl = streamUrl,
            platform = PlatformType.WEB,
            isPlaylist = false
        )
        downloadCoordinator.enqueueSingle(extraction, format)
        Toast.makeText(app, "Downloading: $cleanTitle (${format.label})", Toast.LENGTH_SHORT).show()
    }

    private fun normalizeTabStartUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.equals("about:blank", ignoreCase = true)) return "about:blank"
        if (trimmed.isBlank()) return "https://www.google.com/"
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
        return try {
            val uri = URI(withScheme)
            val host = uri.host?.lowercase().orEmpty()
            if ("youtube.com" in host && "music." !in host) {
                val path = uri.path.orEmpty()
                if (path.isBlank() || path == "/") "https://m.youtube.com/" else withScheme
            } else {
                withScheme
            }
        } catch (_: Exception) {
            withScheme
        }
    }

    private fun extractSiteHostKey(url: String): String {
        return try {
            val host = URI(url).host?.lowercase().orEmpty()
                .removePrefix("www.")
                .removePrefix("m.")
            host
        } catch (_: Exception) {
            ""
        }
    }

    private fun persistBrowserTabsSnapshot() {
        val snapshotTabs = _browserTabs.value.filter { it.url != "about:blank" }
        val snapshotActive = _activeBrowserTabId.value
        viewModelScope.launch {
            storageManager.saveBrowserTabs(snapshotTabs, snapshotActive)
        }
    }

    fun openSiteTab(site: SavedSite): BrowserTabRecord {
        val startUrl = normalizeTabStartUrl(site.url)
        val hostKey = extractSiteHostKey(startUrl)
        val current = _browserTabs.value
        val existing = current.firstOrNull { tab ->
            (hostKey.isNotBlank() && tab.hostKey == hostKey) || tab.url == startUrl
        }
        return if (existing != null) {
            _activeBrowserTabId.value = existing.id
            persistBrowserTabsSnapshot()
            existing
        } else {
            val newTab = BrowserTabRecord(
                id = "tab_${System.currentTimeMillis()}_${++nextTabSeq}",
                title = site.name.ifBlank { hostKey.ifBlank { "Browser" } },
                url = startUrl,
                hostKey = hostKey,
                updatedAtMillis = System.currentTimeMillis()
            )
            _browserTabs.value = (current + newTab).takeLast(40)
            _activeBrowserTabId.value = newTab.id
            persistBrowserTabsSnapshot()
            newTab
        }
    }

    fun createNewBrowserTab(
        initialUrl: String = "https://www.google.com/",
        initialTitle: String = "Google",
        activate: Boolean = true
    ): BrowserTabRecord {
        dismissIdmMenu()
        val normalized = normalizeTabStartUrl(initialUrl)
        val hostKey = extractSiteHostKey(normalized)
        val current = _browserTabs.value
        val tab = BrowserTabRecord(
            id = "tab_${System.currentTimeMillis()}_${++nextTabSeq}",
            title = initialTitle.ifBlank { hostKey.ifBlank { "New Tab" } },
            url = normalized,
            hostKey = hostKey,
            updatedAtMillis = System.currentTimeMillis()
        )
        _browserTabs.value = (current + tab).takeLast(40)
        if (activate) {
            _activeBrowserTabId.value = tab.id
        }
        persistBrowserTabsSnapshot()
        return tab
    }

    fun selectBrowserTab(tabId: String) {
        if (_browserTabs.value.any { it.id == tabId }) {
            dismissIdmMenu()
            _activeBrowserTabId.value = tabId
            persistBrowserTabsSnapshot()
        }
    }

    fun updateBrowserTabMeta(tabId: String, url: String, title: String) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) return
        val hostKey = extractSiteHostKey(cleanUrl)
        val cleanTitle = title.trim().ifBlank { hostKey.ifBlank { cleanUrl } }.take(90)
        var changed = false
        val updated = _browserTabs.value.map { tab ->
            if (tab.id == tabId) {
                if (tab.url != cleanUrl || tab.title != cleanTitle) {
                    changed = true
                    tab.copy(
                        url = cleanUrl,
                        title = cleanTitle,
                        hostKey = hostKey.ifBlank { tab.hostKey },
                        updatedAtMillis = System.currentTimeMillis()
                    )
                } else {
                    tab
                }
            } else {
                tab
            }
        }
        if (changed) {
            _browserTabs.value = updated
            persistBrowserTabsSnapshot()
        }
    }

    fun closeBrowserTab(tabId: String): Boolean {
        dismissIdmMenu()
        val current = _browserTabs.value
        val removeIdx = current.indexOfFirst { it.id == tabId }
        if (removeIdx < 0) return current.isEmpty()
        val remaining = current.filterNot { it.id == tabId }
        val nextActive = when {
            remaining.isEmpty() -> null
            _activeBrowserTabId.value == tabId -> {
                remaining.getOrNull(removeIdx.coerceAtMost(remaining.lastIndex))?.id
            }
            else -> _activeBrowserTabId.value
        }
        _browserTabs.value = remaining
        _activeBrowserTabId.value = nextActive
        persistBrowserTabsSnapshot()
        return remaining.isEmpty()
    }

    fun openIdmMenuAndInspect(
        pageUrl: String,
        pageTitle: String,
        sniffedInputs: List<SniffedStreamProbeInput>
    ) {
        idmProbeJob?.cancel()
        val cleanUrl = pageUrl.trim()
        val cachedYt = synchronized(idmUrlCache) { idmUrlCache[cleanUrl] }.orEmpty()

        val initialPreview = if (cachedYt.isNotEmpty()) {
            cachedYt
        } else {
            sniffedInputs.map { input ->
                IdmMediaChoice(
                    id = "preview_${input.url.hashCode()}",
                    label = input.title.ifBlank { "Video ${input.extension.uppercase()}" }.take(40),
                    qualityBadge = input.extension.uppercase().ifBlank { "MP4" },
                    resolutionText = if (input.isHls) "Probing qualities..." else "Checking size...",
                    containerLabel = input.extension.uppercase().ifBlank { "MP4" },
                    sizeLabel = if (input.sizeBytes > 0L) UrlAndFileUtils.formatBytes(input.sizeBytes) else "...",
                    sizeBytes = input.sizeBytes,
                    isAudio = input.extension.lowercase() in setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav"),
                    isHlsVariant = input.isHls,
                    streamUrl = input.url,
                    userAgent = input.userAgent,
                    referer = input.referer,
                    cookie = input.cookie,
                    mimeType = input.mimeType,
                    extension = input.extension
                )
            }
        }

        _idmInspectionState.value = IdmInspectionState(
            pageUrl = cleanUrl,
            pageTitle = pageTitle.ifBlank { cleanUrl },
            isProbing = true,
            choices = initialPreview
        )

        idmProbeJob = viewModelScope.launch(Dispatchers.IO) {
            val directDeferred = async {
                BrowserMediaInspector.probeDirectAndHlsStreams(sniffedInputs)
            }

            val isSearchPage = isSearchResultsOrHomePage(cleanUrl)
            val isExtractablePage = BrowserMediaInspector.isExtractableSocialOrVideoPage(cleanUrl)
            val needYtDlpFallback = isExtractablePage || (
                cachedYt.isEmpty() &&
                    sniffedInputs.isEmpty() &&
                    !isSearchPage &&
                    !cleanUrl.contains("youtube.com", ignoreCase = true) &&
                    cleanUrl.startsWith("http")
                )

            val ytDeferred = async {
                if (cachedYt.isNotEmpty()) {
                    cachedYt
                } else if (needYtDlpFallback) {
                    val res = ytDlpEngine.extractMedia(cleanUrl, forcePlaylist = false)
                    val extracted = res.getOrNull()?.let { BrowserMediaInspector.fromYtDlpExtraction(it) }.orEmpty()
                    if (extracted.isNotEmpty()) {
                        synchronized(idmUrlCache) {
                            idmUrlCache[cleanUrl] = extracted
                        }
                    }
                    extracted
                } else {
                    emptyList()
                }
            }

            val directChoices = directDeferred.await()
            if (isActive && directChoices.isNotEmpty()) {
                _idmInspectionState.value = _idmInspectionState.value?.copy(
                    isProbing = needYtDlpFallback && cachedYt.isEmpty(),
                    choices = mergeIdmChoices(cachedYt, directChoices)
                )
            }

            val ytChoices = ytDeferred.await()
            if (!isActive) return@launch

            val merged = mergeIdmChoices(ytChoices, directChoices)
            _idmInspectionState.value = IdmInspectionState(
                pageUrl = cleanUrl,
                pageTitle = ytChoices.firstOrNull()?.ytExtractionResult?.title?.ifBlank { pageTitle }
                    ?: pageTitle.ifBlank { cleanUrl },
                isProbing = false,
                choices = merged,
                errorMessage = if (merged.isEmpty()) {
                    "No downloadable video/audio streams found yet. Play the video for 1 second and tap ⬇ again."
                } else null
            )
        }
    }

    fun dismissIdmMenu() {
        idmProbeJob?.cancel()
        _idmInspectionState.value = null
    }

    fun downloadIdmChoice(choice: IdmMediaChoice, fallbackTitle: String) {
        _idmInspectionState.value = null
        idmProbeJob?.cancel()
        if (choice.ytExtractionResult != null && choice.ytFormatOption != null) {
            downloadCoordinator.enqueueSingle(choice.ytExtractionResult, choice.ytFormatOption)
            Toast.makeText(
                app,
                "Downloading ${choice.label}: ${choice.ytExtractionResult.title}",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            startDirectBrowserDownload(
                title = fallbackTitle,
                streamUrl = choice.streamUrl,
                extension = choice.extension,
                mimeType = choice.mimeType,
                sizeBytes = choice.sizeBytes,
                userAgent = choice.userAgent,
                referer = choice.referer,
                cookie = choice.cookie
            )
        }
    }

    private fun mergeIdmChoices(
        ytChoices: List<IdmMediaChoice>,
        directChoices: List<IdmMediaChoice>
    ): List<IdmMediaChoice> {
        if (ytChoices.isEmpty()) return directChoices
        if (directChoices.isEmpty()) return ytChoices
        // For extracted social/YouTube links, keep clean yt-dlp muxed qualities first and add non-duplicate direct links
        val seenUrls = ytChoices.map { it.streamUrl.substringBefore('?') }.toHashSet()
        val extraDirect = directChoices.filterNot { it.streamUrl.substringBefore('?') in seenUrls }
        return ytChoices + extraDirect
    }

    private fun isSearchResultsOrHomePage(url: String): Boolean {
        return try {
            val uri = URI(url)
            val host = uri.host?.lowercase().orEmpty()
            val path = uri.path.orEmpty().trim('/')
            if (path.isBlank()) return true
            ("google." in host || "bing.com" in host || "duckduckgo.com" in host) &&
                (path == "search" || path == "webhp" || path == "imghp")
        } catch (_: Exception) {
            false
        }
    }

    private fun computePlannedDisplayChannels(configuredChannels: Int, supportsResume: Boolean, sizeBytes: Long): Int {
        if (!supportsResume || (sizeBytes in 1L..1_048_575L)) return 1
        val base = when (configuredChannels) {
            0 -> if (sizeBytes >= 100L * 1024L * 1024L) 6 else 4
            4, 8, 16, 32 -> configuredChannels
            else -> 8
        }
        return if (sizeBytes > 0L) minOf(base, maxOf(1, (sizeBytes / (1024L * 1024L)).toInt())) else base
    }

    fun openAddLinkDialog(initialClipboardUrl: String?) {
        addLinkProbeJob?.cancel()
        val prefilled = initialClipboardUrl?.trim().orEmpty()
        _addLinkProbeState.value = AddLinkProbeState(url = prefilled)
        if (prefilled.startsWith("http://") || prefilled.startsWith("https://")) {
            connectAddLink(prefilled, referer = "")
        }
    }

    fun dismissAddLinkDialog() {
        addLinkProbeJob?.cancel()
        _addLinkProbeState.value = null
    }

    fun invalidateAddLinkProbe(newUrl: String, newReferer: String) {
        val current = _addLinkProbeState.value ?: return
        addLinkProbeJob?.cancel()
        _addLinkProbeState.value = current.copy(
            url = newUrl,
            referer = newReferer,
            isProbing = false,
            isConnected = false,
            isExtractableMedia = false,
            supportsResume = null,
            choices = emptyList(),
            errorMessage = null
        )
    }

    fun connectAddLink(rawUrl: String, referer: String) {
        val cleanUrl = rawUrl.trim().let { u ->
            if (u.startsWith("http://") || u.startsWith("https://")) u
            else if (u.isNotBlank()) "https://$u" else ""
        }
        val cleanReferer = referer.trim()
        if (cleanUrl.isBlank()) {
            _addLinkProbeState.value = (_addLinkProbeState.value ?: AddLinkProbeState()).copy(
                errorMessage = "Please enter or paste a valid URL"
            )
            return
        }

        addLinkProbeJob?.cancel()
        _addLinkProbeState.value = (_addLinkProbeState.value ?: AddLinkProbeState()).copy(
            url = cleanUrl,
            referer = cleanReferer,
            isProbing = true,
            isConnected = false,
            errorMessage = null
        )

        addLinkProbeJob = viewModelScope.launch(Dispatchers.IO) {
            val lower = cleanUrl.lowercase()
            val isHls = ".m3u8" in lower || ".mpd" in lower
            val isSocialOrVideo = BrowserMediaInspector.isExtractableSocialOrVideoPage(cleanUrl)

            if (isHls) {
                val choices = BrowserMediaInspector.probeDirectAndHlsStreams(
                    listOf(
                        SniffedStreamProbeInput(
                            url = cleanUrl,
                            title = "Stream",
                            extension = "mp4",
                            mimeType = "application/vnd.apple.mpegurl",
                            isHls = true,
                            host = runCatching { URI(cleanUrl).host?.removePrefix("www.") }.getOrNull().orEmpty(),
                            referer = cleanReferer
                        )
                    )
                )
                if (!isActive) return@launch
                if (choices.isNotEmpty()) {
                    _addLinkProbeState.value = AddLinkProbeState(
                        url = cleanUrl,
                        referer = cleanReferer,
                        isProbing = false,
                        isConnected = true,
                        isExtractableMedia = true,
                        fileName = choices.first().label,
                        extension = "mp4",
                        sizeBytes = choices.first().sizeBytes.takeIf { it > 0L } ?: -1L,
                        supportsResume = true,
                        detectedChannels = 4,
                        choices = choices
                    )
                    return@launch
                }
            }

            if (isSocialOrVideo) {
                val res = ytDlpEngine.extractMedia(cleanUrl, forcePlaylist = false).getOrNull()
                if (!isActive) return@launch
                if (res != null) {
                    val choices = BrowserMediaInspector.fromYtDlpExtraction(res)
                    val firstChoice = choices.firstOrNull()
                    _addLinkProbeState.value = AddLinkProbeState(
                        url = cleanUrl,
                        referer = cleanReferer,
                        isProbing = false,
                        isConnected = true,
                        isExtractableMedia = true,
                        fileName = res.title,
                        extension = firstChoice?.extension ?: "mp4",
                        sizeBytes = firstChoice?.sizeBytes ?: -1L,
                        supportsResume = true,
                        detectedChannels = computePlannedDisplayChannels(
                            downloadSettings.value.directDownloadChannels,
                            supportsResume = true,
                            sizeBytes = firstChoice?.sizeBytes ?: -1L
                        ),
                        titleHint = res.title,
                        uploaderHint = res.uploader,
                        thumbnailUrl = res.thumbnailUrl,
                        choices = choices
                    )
                    return@launch
                }
            }

            // Direct HTTP Header Probe (ISO, ZIP, MKV, MP4, APK, PDF, CDN worker links)
            val probeResult = BrowserMediaInspector.probeDirectLinkHeader(
                targetUrl = cleanUrl,
                referer = cleanReferer
            )
            if (!isActive) return@launch

            probeResult.onSuccess { info ->
                if (info.isHtmlPage) {
                    // HTML link pasted directly -> give yt-dlp one attempt before rejecting HTML page
                    val extracted = ytDlpEngine.extractMedia(info.resolvedUrl, forcePlaylist = false).getOrNull()
                    if (!isActive) return@launch
                    if (extracted != null) {
                        val choices = BrowserMediaInspector.fromYtDlpExtraction(extracted)
                        if (choices.isNotEmpty()) {
                            _addLinkProbeState.value = AddLinkProbeState(
                                url = info.resolvedUrl,
                                referer = cleanReferer,
                                isProbing = false,
                                isConnected = true,
                                isExtractableMedia = true,
                                fileName = extracted.title,
                                extension = choices.first().extension,
                                sizeBytes = choices.first().sizeBytes,
                                supportsResume = true,
                                detectedChannels = 4,
                                titleHint = extracted.title,
                                uploaderHint = extracted.uploader,
                                thumbnailUrl = extracted.thumbnailUrl,
                                choices = choices
                            )
                            return@launch
                        }
                    }
                    _addLinkProbeState.value = AddLinkProbeState(
                        url = info.resolvedUrl,
                        referer = cleanReferer,
                        isProbing = false,
                        isConnected = false,
                        errorMessage = "URL opens an HTML page instead of a downloadable file/video."
                    )
                    return@launch
                }

                val configuredChannels = downloadSettings.value.directDownloadChannels
                val planned = computePlannedDisplayChannels(
                    configuredChannels = configuredChannels,
                    supportsResume = info.supportsResume,
                    sizeBytes = info.sizeBytes
                )
                _addLinkProbeState.value = AddLinkProbeState(
                    url = info.resolvedUrl,
                    referer = cleanReferer,
                    isProbing = false,
                    isConnected = true,
                    isExtractableMedia = false,
                    fileName = info.baseTitle,
                    extension = info.extension,
                    mimeType = info.mimeType,
                    sizeBytes = info.sizeBytes,
                    supportsResume = info.supportsResume,
                    detectedChannels = planned
                )
            }.onFailure { err ->
                if (!isActive) return@launch
                _addLinkProbeState.value = AddLinkProbeState(
                    url = cleanUrl,
                    referer = cleanReferer,
                    isProbing = false,
                    isConnected = false,
                    errorMessage = err.message ?: "Could not connect to server"
                )
            }
        }
    }

    fun submitAddLinkDownload(
        rawUrl: String,
        referer: String,
        fileTitle: String,
        extension: String,
        mimeType: String,
        sizeBytes: Long,
        supportsResume: Boolean,
        wifiOnly: Boolean,
        selectedChoice: IdmMediaChoice?,
        startImmediately: Boolean
    ) {
        val cleanUrl = rawUrl.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            Toast.makeText(app, "Enter a valid HTTP/HTTPS link first", Toast.LENGTH_SHORT).show()
            return
        }
        dismissAddLinkDialog()

        if (selectedChoice != null && selectedChoice.ytExtractionResult != null && selectedChoice.ytFormatOption != null) {
            val renamedExtraction = if (fileTitle.isNotBlank()) {
                selectedChoice.ytExtractionResult.copy(title = fileTitle.trim())
            } else {
                selectedChoice.ytExtractionResult
            }
            downloadCoordinator.enqueueSingle(
                extraction = renamedExtraction,
                format = selectedChoice.ytFormatOption,
                startImmediately = startImmediately,
                supportsResumeHint = true,
                initialChannelsHint = 1,
                wifiOnlyOverride = wifiOnly
            )
            val msg = if (startImmediately) "Downloading: ${renamedExtraction.title}" else "Added to queue: ${renamedExtraction.title}"
            Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
            return
        }

        val chosenStream = selectedChoice?.streamUrl?.takeIf { it.isNotBlank() } ?: cleanUrl
        val rawExt = extension.lowercase().trim().removePrefix(".")
            .ifBlank { selectedChoice?.extension?.lowercase().orEmpty() }
            .ifBlank { "bin" }
        val finalExt = if (rawExt in setOf("m3u8", "mpd", "mpegurl")) "mp4" else rawExt
        val isHls = selectedChoice?.isHlsVariant == true || ".m3u8" in chosenStream.lowercase() || ".mpd" in chosenStream.lowercase()
        val isAudio = selectedChoice?.isAudio == true ||
            finalExt in setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav") ||
            mimeType.startsWith("audio/", ignoreCase = true)
        val cleanTitle = fileTitle.trim().ifBlank { "Download_${System.currentTimeMillis() % 10000}" }
        val hostLabel = runCatching { URI(chosenStream).host?.removePrefix("www.") }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: "Direct"

        val configuredChannels = downloadSettings.value.directDownloadChannels
        val plannedCh = computePlannedDisplayChannels(configuredChannels, supportsResume, sizeBytes)
        val cleanMime = selectedChoice?.mimeType?.ifBlank { mimeType } ?: mimeType

        val format = MediaFormatOption(
            id = "add_link_${System.currentTimeMillis()}",
            label = if (isHls) (selectedChoice?.label ?: "HLS MP4") else finalExt.uppercase(),
            subtitle = hostLabel,
            category = if (isAudio) MediaCategory.AUDIO else MediaCategory.VIDEO,
            extension = finalExt,
            ytDlpFormatSelector = if (isAudio) "bestaudio/best" else "bestvideo+bestaudio/best",
            audioExtractFormat = if (isAudio) finalExt else null,
            estimatedSizeBytes = (selectedChoice?.sizeBytes?.takeIf { it > 0L } ?: sizeBytes).takeIf { it > 0L },
            isPrimary = true,
            directVideoUrl = if (!isAudio) chosenStream else null,
            directAudioUrl = if (isAudio) chosenStream else null,
            directVideoMimeType = if (!isAudio) cleanMime.takeIf { it.isNotBlank() } else null,
            directAudioMimeType = if (isAudio) cleanMime.takeIf { it.isNotBlank() } else null,
            directReferer = referer.trim().takeIf { it.isNotBlank() }
        )
        val extraction = MediaExtractionResult(
            title = cleanTitle,
            uploader = hostLabel,
            durationSeconds = 0L,
            thumbnailUrl = "",
            webpageUrl = chosenStream,
            platform = PlatformType.WEB,
            isPlaylist = false
        )
        downloadCoordinator.enqueueSingle(
            extraction = extraction,
            format = format,
            startImmediately = startImmediately,
            supportsResumeHint = supportsResume,
            initialChannelsHint = plannedCh,
            wifiOnlyOverride = wifiOnly
        )
        val toastMsg = if (startImmediately) {
            "Started ($plannedCh Ch): $cleanTitle.$finalExt"
        } else {
            "Added to queue (Paused): $cleanTitle.$finalExt"
        }
        Toast.makeText(app, toastMsg, Toast.LENGTH_SHORT).show()
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            storageManager.clearSearchHistory()
        }
    }

    fun addCustomSite(name: String, url: String, iconKey: String, customIconUri: Uri?) {
        viewModelScope.launch(Dispatchers.IO) {
            val savedIconPath = customIconUri?.let { uri ->
                UrlAndFileUtils.copyImageToAppIconsDir(app, uri).orEmpty()
            }.orEmpty()
            storageManager.addSavedSite(
                name = name,
                url = url,
                iconKey = iconKey,
                customIconPath = savedIconPath
            )
        }
    }

    fun removeCustomSite(siteId: String) {
        viewModelScope.launch {
            storageManager.removeSavedSite(siteId)
        }
    }

    fun updateDownloadSettings(transform: (DownloadSettings) -> DownloadSettings) {
        viewModelScope.launch {
            storageManager.updateDownloadSettings(transform)
            downloadCoordinator.notifySettingsChanged()
        }
    }

    fun resumeFromLowStorage() {
        downloadCoordinator.resumeCheckingStorage { freeMb, thresholdMb ->
            Toast.makeText(
                app,
                "Only $freeMb MB free (need $thresholdMb MB). Delete files or lower limit in Settings.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun onAppForegrounded() {
        downloadCoordinator.recheckStorageIfPaused { freeMb ->
            Toast.makeText(
                app,
                "Storage freed ($freeMb MB available) — Resuming downloads!",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun updateYtDlpEngine() {
        viewModelScope.launch {
            _isUpdatingEngine.value = true
            val res = ytDlpEngine.updateEngine()
            _isUpdatingEngine.value = false
            _engineVersion.value = ytDlpEngine.getEngineVersion()
            Toast.makeText(
                app,
                res.fold(
                    onSuccess = { it },
                    onFailure = { "Update failed: ${it.message}" }
                ),
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
