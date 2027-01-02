package com.msmmovin.tubemate.ui

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.msmmovin.tubemate.MsmTubeMateApp
import com.msmmovin.tubemate.data.model.DownloadItem
import com.msmmovin.tubemate.data.model.DownloadSettings
import com.msmmovin.tubemate.data.model.LowStorageBannerState
import com.msmmovin.tubemate.data.model.MediaCategory
import com.msmmovin.tubemate.data.model.MediaExtractionResult
import com.msmmovin.tubemate.data.model.MediaFormatOption
import com.msmmovin.tubemate.data.model.PlatformType
import com.msmmovin.tubemate.data.model.PlaylistEntryItem
import com.msmmovin.tubemate.data.model.SavedSite
import com.msmmovin.tubemate.data.model.SearchResultItem
import com.msmmovin.tubemate.util.UrlAndFileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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

    private var lastIgnoredClipboardUrl: String? = null

    init {
        refreshEngineVersion()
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
