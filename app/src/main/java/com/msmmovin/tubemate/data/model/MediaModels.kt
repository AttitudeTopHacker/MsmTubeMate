package com.msmmovin.tubemate.data.model

import android.net.Uri

enum class PlatformType(val displayName: String, val badgeHex: Long) {
    YOUTUBE("YouTube", 0xFFFF3B5C),
    INSTAGRAM("Instagram", 0xFFE1306C),
    TWITTER("X / Twitter", 0xFF38BDF8),
    FACEBOOK("Facebook", 0xFF3B82F6),
    TIKTOK("TikTok", 0xFF00F5D4),
    WHATSAPP("WhatsApp", 0xFF22C55E),
    WEB("Web Media", 0xFFA855F7);

    companion object {
        fun detect(url: String): PlatformType {
            val lower = url.lowercase()
            return when {
                "youtube.com" in lower || "youtu.be" in lower -> YOUTUBE
                "instagram.com" in lower || "instagr.am" in lower -> INSTAGRAM
                "twitter.com" in lower || "x.com" in lower || "t.co/" in lower -> TWITTER
                "facebook.com" in lower || "fb.watch" in lower || "fb.com" in lower -> FACEBOOK
                "tiktok.com" in lower -> TIKTOK
                "whatsapp" in lower -> WHATSAPP
                else -> WEB
            }
        }
    }
}

enum class MediaCategory {
    AUDIO,
    VIDEO
}

data class MediaFormatOption(
    val id: String,
    val label: String,
    val subtitle: String,
    val category: MediaCategory,
    val extension: String,
    val ytDlpFormatSelector: String,
    val audioExtractFormat: String? = null,
    val audioQualityArg: String? = null,
    val estimatedSizeBytes: Long? = null,
    val isPrimary: Boolean = false,
    val directVideoUrl: String? = null,
    val directAudioUrl: String? = null,
    val directUserAgent: String? = null,
    val directVideoMimeType: String? = null,
    val directAudioMimeType: String? = null,
    val directReferer: String? = null,
    val directCookie: String? = null
)

data class PlaylistEntryItem(
    val index: Int,
    val title: String,
    val url: String,
    val durationSeconds: Long,
    val thumbnailUrl: String,
    val isSelected: Boolean = true
)

data class MediaExtractionResult(
    val title: String,
    val uploader: String,
    val durationSeconds: Long,
    val thumbnailUrl: String,
    val webpageUrl: String,
    val platform: PlatformType,
    val isPlaylist: Boolean,
    val associatedPlaylistUrl: String? = null,
    val playlistEntries: List<PlaylistEntryItem> = emptyList(),
    val audioFormats: List<MediaFormatOption> = emptyList(),
    val videoFormats: List<MediaFormatOption> = emptyList()
)

data class SearchResultItem(
    val id: String,
    val title: String,
    val uploader: String,
    val durationSeconds: Long,
    val viewCount: Long,
    val thumbnailUrl: String,
    val webpageUrl: String,
    val platform: PlatformType = PlatformType.YOUTUBE
)

enum class DownloadStatus(val label: String) {
    QUEUED("Queued"),
    EXTRACTING("Preparing stream..."),
    DOWNLOADING("Downloading"),
    MERGING("Merging Video & Audio..."),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELED("Canceled")
}

data class DownloadItem(
    val id: String,
    val title: String,
    val sourceUrl: String,
    val filePath: String = "",
    val formatLabel: String,
    val extension: String,
    val platform: String,
    val thumbnailUrl: String = "",
    val isAudio: Boolean = false,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val etaSeconds: Long = -1L,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedText: String = "",
    val statusDetail: String = "",
    val fileSizeBytes: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val sequenceOrder: Long = 0L,
    val playlistIndex: Int = 0,
    val playlistTotal: Int = 0,
    val formatSelector: String = "",
    val audioQualityArg: String = "",
    val supportsResume: Boolean = true,
    val activeChannels: Int = 1,
    val wifiOnlyOverride: Boolean = false,
    val refererUrl: String = "",
    val userAgent: String = "",
    val cookie: String = ""
)

data class DownloadSettings(
    val defaultVideoQuality: String = "ASK",
    val defaultAudioFormat: String = "ASK",
    val maxConcurrentDownloads: Int = 2,
    val directDownloadChannels: Int = 8, // 0 = Auto (Smart Ramp), 4, 8 (Default), 16, 32
    val minFreeStorageMb: Int = 500, // 0 = Off, 500 MB default, 1024 = 1 GB, 2048 = 2 GB
    val wifiOnly: Boolean = false,
    val fastFragmentDownload: Boolean = true,
    val autoDetectClipboard: Boolean = true,
    val homeLayoutStyle: String = "AURORA" // "AURORA" (Default), "BENTO", "STREAMHUB"
)

data class LowStorageBannerState(
    val freeMb: Long,
    val thresholdMb: Int
)

data class StatusItem(
    val uri: Uri,
    val fileName: String,
    val isVideo: Boolean,
    val lastModifiedMillis: Long,
    val sizeBytes: Long,
    val sourceApp: String
)

data class SavedSite(
    val id: String,
    val name: String,
    val url: String,
    val accentHex: Long,
    val isCustom: Boolean = false,
    val iconKey: String = "",
    val customIconPath: String = ""
)

data class BrowserTabRecord(
    val id: String,
    val title: String,
    val url: String,
    val hostKey: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class IdmMediaChoice(
    val id: String,
    val label: String,
    val qualityBadge: String,
    val resolutionText: String,
    val containerLabel: String,
    val sizeLabel: String,
    val sizeBytes: Long = 0L,
    val isAudio: Boolean = false,
    val isHlsVariant: Boolean = false,
    val streamUrl: String = "",
    val userAgent: String = "",
    val referer: String = "",
    val cookie: String = "",
    val mimeType: String = "",
    val extension: String = "mp4",
    val ytFormatOption: MediaFormatOption? = null,
    val ytExtractionResult: MediaExtractionResult? = null
)

data class IdmInspectionState(
    val pageUrl: String = "",
    val pageTitle: String = "",
    val isProbing: Boolean = false,
    val choices: List<IdmMediaChoice> = emptyList(),
    val errorMessage: String? = null
)

data class AddLinkProbeState(
    val url: String = "",
    val referer: String = "",
    val isProbing: Boolean = false,
    val isConnected: Boolean = false,
    val isExtractableMedia: Boolean = false,
    val fileName: String = "",
    val extension: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = -1L,
    val supportsResume: Boolean? = null,
    val detectedChannels: Int = 1,
    val titleHint: String = "",
    val uploaderHint: String = "",
    val thumbnailUrl: String = "",
    val choices: List<IdmMediaChoice> = emptyList(),
    val errorMessage: String? = null
)
