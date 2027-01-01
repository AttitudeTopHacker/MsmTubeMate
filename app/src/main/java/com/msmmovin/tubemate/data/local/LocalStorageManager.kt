package com.msmmovin.tubemate.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.msmmovin.tubemate.data.model.DownloadItem
import com.msmmovin.tubemate.data.model.DownloadSettings
import com.msmmovin.tubemate.data.model.DownloadStatus
import com.msmmovin.tubemate.data.model.SavedSite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "msm_tubemate_local_prefs")

class LocalStorageManager(private val context: Context) {
    private val downloadsSaveMutex = Mutex()

    companion object {
        private val KEY_SEARCH_HISTORY = stringPreferencesKey("search_history_json")
        private val KEY_SAVED_SITES = stringPreferencesKey("saved_sites_json")
        private val KEY_DOWNLOAD_HISTORY = stringPreferencesKey("download_history_json")
        private val KEY_DEFAULT_VIDEO_QUALITY = stringPreferencesKey("default_video_quality")
        private val KEY_DEFAULT_AUDIO_FORMAT = stringPreferencesKey("default_audio_format")
        private val KEY_MAX_CONCURRENT = intPreferencesKey("max_concurrent_downloads")
        private val KEY_MIN_FREE_STORAGE_MB = intPreferencesKey("min_free_storage_mb")
        private val KEY_WIFI_ONLY = booleanPreferencesKey("wifi_only_downloads")
        private val KEY_FAST_FRAGMENT = booleanPreferencesKey("fast_fragment_download")
        private val KEY_AUTO_CLIPBOARD = booleanPreferencesKey("auto_detect_clipboard")
        private val KEY_HOME_LAYOUT_THEME = stringPreferencesKey("home_layout_theme")
        private val KEY_WA_TREE_URI = stringPreferencesKey("wa_tree_uri")
        private val KEY_WAB_TREE_URI = stringPreferencesKey("wab_tree_uri")
        private val KEY_LAST_YTDLP_UPDATE = longPreferencesKey("last_ytdlp_update_ms")

        val DEFAULT_SITES = listOf(
            SavedSite("yt", "YouTube", "https://m.youtube.com", 0xFFFF3B5C, false, "yt"),
            SavedSite("ytm", "YT Music", "https://music.youtube.com", 0xFFFF006E, false, "ytm"),
            SavedSite("ig", "Instagram", "https://www.instagram.com", 0xFFE1306C, false, "ig"),
            SavedSite("x", "X / Twitter", "https://x.com", 0xFF38BDF8, false, "x"),
            SavedSite("fb", "Facebook", "https://m.facebook.com", 0xFF3B82F6, false, "fb"),
            SavedSite("tt", "TikTok", "https://www.tiktok.com", 0xFF00F5D4, false, "tt")
        )
    }

    val searchHistoryFlow: Flow<List<String>> = context.dataStore.data.map { prefs ->
        decodeStringList(prefs[KEY_SEARCH_HISTORY])
    }

    val savedSitesFlow: Flow<List<SavedSite>> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_SAVED_SITES]
        if (raw.isNullOrBlank()) DEFAULT_SITES else decodeSites(raw)
    }

    val downloadHistoryFlow: Flow<List<DownloadItem>> = context.dataStore.data.map { prefs ->
        decodeDownloads(prefs[KEY_DOWNLOAD_HISTORY])
    }

    private fun normalizeHomeLayout(raw: String?): String {
        return when (raw) {
            "BENTO", "H2" -> "BENTO"
            "STREAMHUB", "H3" -> "STREAMHUB"
            else -> "AURORA"
        }
    }

    val downloadSettingsFlow: Flow<DownloadSettings> = context.dataStore.data.map { prefs ->
        DownloadSettings(
            defaultVideoQuality = prefs[KEY_DEFAULT_VIDEO_QUALITY] ?: "ASK",
            defaultAudioFormat = prefs[KEY_DEFAULT_AUDIO_FORMAT] ?: "ASK",
            maxConcurrentDownloads = (prefs[KEY_MAX_CONCURRENT] ?: 2).coerceIn(1, 10),
            minFreeStorageMb = (prefs[KEY_MIN_FREE_STORAGE_MB] ?: 500).coerceIn(0, 4096),
            wifiOnly = prefs[KEY_WIFI_ONLY] ?: false,
            fastFragmentDownload = prefs[KEY_FAST_FRAGMENT] ?: true,
            autoDetectClipboard = prefs[KEY_AUTO_CLIPBOARD] ?: true,
            homeLayoutStyle = normalizeHomeLayout(prefs[KEY_HOME_LAYOUT_THEME])
        )
    }

    val whatsappTreeUriFlow: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[KEY_WA_TREE_URI]
    }

    val whatsappBusinessTreeUriFlow: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[KEY_WAB_TREE_URI]
    }

    suspend fun getSettingsSnapshot(): DownloadSettings = downloadSettingsFlow.first()

    suspend fun updateDownloadSettings(transform: (DownloadSettings) -> DownloadSettings) {
        context.dataStore.edit { prefs ->
            val current = DownloadSettings(
                defaultVideoQuality = prefs[KEY_DEFAULT_VIDEO_QUALITY] ?: "ASK",
                defaultAudioFormat = prefs[KEY_DEFAULT_AUDIO_FORMAT] ?: "ASK",
                maxConcurrentDownloads = (prefs[KEY_MAX_CONCURRENT] ?: 2).coerceIn(1, 10),
                minFreeStorageMb = (prefs[KEY_MIN_FREE_STORAGE_MB] ?: 500).coerceIn(0, 4096),
                wifiOnly = prefs[KEY_WIFI_ONLY] ?: false,
                fastFragmentDownload = prefs[KEY_FAST_FRAGMENT] ?: true,
                autoDetectClipboard = prefs[KEY_AUTO_CLIPBOARD] ?: true,
                homeLayoutStyle = normalizeHomeLayout(prefs[KEY_HOME_LAYOUT_THEME])
            )
            val updated = transform(current)
            prefs[KEY_DEFAULT_VIDEO_QUALITY] = updated.defaultVideoQuality
            prefs[KEY_DEFAULT_AUDIO_FORMAT] = updated.defaultAudioFormat
            prefs[KEY_MAX_CONCURRENT] = updated.maxConcurrentDownloads.coerceIn(1, 10)
            prefs[KEY_MIN_FREE_STORAGE_MB] = updated.minFreeStorageMb.coerceIn(0, 4096)
            prefs[KEY_WIFI_ONLY] = updated.wifiOnly
            prefs[KEY_FAST_FRAGMENT] = updated.fastFragmentDownload
            prefs[KEY_AUTO_CLIPBOARD] = updated.autoDetectClipboard
            prefs[KEY_HOME_LAYOUT_THEME] = normalizeHomeLayout(updated.homeLayoutStyle)
        }
    }

    suspend fun shouldAutoUpdateEngine(): Boolean {
        val last = context.dataStore.data.first()[KEY_LAST_YTDLP_UPDATE] ?: 0L
        val twelveHoursMs = 12L * 60L * 60L * 1000L
        return (System.currentTimeMillis() - last) > twelveHoursMs
    }

    suspend fun markEngineUpdatedNow() {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_YTDLP_UPDATE] = System.currentTimeMillis()
        }
    }

    suspend fun addSearchQuery(query: String) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = decodeStringList(prefs[KEY_SEARCH_HISTORY]).toMutableList()
            current.removeAll { it.equals(cleaned, ignoreCase = true) }
            current.add(0, cleaned)
            prefs[KEY_SEARCH_HISTORY] = JSONArray(current.take(15)).toString()
        }
    }

    suspend fun clearSearchHistory() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_SEARCH_HISTORY)
        }
    }

    suspend fun addSavedSite(
        name: String,
        url: String,
        iconKey: String = "preset_globe",
        customIconPath: String = ""
    ) {
        val normalizedUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        context.dataStore.edit { prefs ->
            val current = (prefs[KEY_SAVED_SITES]?.let(::decodeSites) ?: DEFAULT_SITES).toMutableList()
            current.add(
                SavedSite(
                    id = "site_${System.currentTimeMillis()}",
                    name = name.trim(),
                    url = normalizedUrl.trim(),
                    accentHex = 0xFF00F5D4,
                    isCustom = true,
                    iconKey = iconKey,
                    customIconPath = customIconPath
                )
            )
            prefs[KEY_SAVED_SITES] = encodeSites(current)
        }
    }

    suspend fun removeSavedSite(siteId: String) {
        var iconToDelete: String? = null
        context.dataStore.edit { prefs ->
            val existing = prefs[KEY_SAVED_SITES]?.let(::decodeSites) ?: DEFAULT_SITES
            iconToDelete = existing.firstOrNull { it.id == siteId && it.isCustom }?.customIconPath
            val current = existing.filterNot { it.id == siteId && it.isCustom }
            prefs[KEY_SAVED_SITES] = encodeSites(current)
        }
        if (!iconToDelete.isNullOrBlank()) {
            runCatching { java.io.File(iconToDelete!!).delete() }
        }
    }

    suspend fun setWhatsAppTreeUri(uri: String, isBusiness: Boolean) {
        context.dataStore.edit { prefs ->
            if (isBusiness) {
                prefs[KEY_WAB_TREE_URI] = uri
            } else {
                prefs[KEY_WA_TREE_URI] = uri
            }
        }
    }

    suspend fun getSavedDownloadsSnapshot(): List<DownloadItem> {
        return downloadHistoryFlow.first()
    }

    suspend fun saveDownloadRecords(items: List<DownloadItem>) = downloadsSaveMutex.withLock {
        val persisted = items
            .map { item ->
                if (item.status == DownloadStatus.EXTRACTING ||
                    item.status == DownloadStatus.DOWNLOADING ||
                    item.status == DownloadStatus.MERGING
                ) {
                    item.copy(status = DownloadStatus.QUEUED, statusDetail = "Resuming in series...")
                } else {
                    item
                }
            }
            .take(2500)
        context.dataStore.edit { prefs ->
            prefs[KEY_DOWNLOAD_HISTORY] = encodeDownloads(persisted)
        }
    }

    private fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    add(arr.getString(i))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeSites(sites: List<SavedSite>): String {
        val arr = JSONArray()
        sites.forEach { site ->
            arr.put(
                JSONObject().apply {
                    put("id", site.id)
                    put("name", site.name)
                    put("url", site.url)
                    put("accentHex", site.accentHex)
                    put("isCustom", site.isCustom)
                    put("iconKey", site.iconKey)
                    put("customIconPath", site.customIconPath)
                }
            )
        }
        return arr.toString()
    }

    private fun inferSiteIconKey(id: String, url: String, isCustom: Boolean): String {
        val lowerUrl = url.lowercase()
        return when {
            id == "yt" || "youtube.com" in lowerUrl && "music." !in lowerUrl -> "yt"
            id == "ytm" || "music.youtube.com" in lowerUrl -> "ytm"
            id == "ig" || "instagram.com" in lowerUrl -> "ig"
            id == "x" || "x.com" in lowerUrl || "twitter.com" in lowerUrl -> "x"
            id == "fb" || "facebook.com" in lowerUrl -> "fb"
            id == "tt" || "tiktok.com" in lowerUrl -> "tt"
            isCustom -> "preset_globe"
            else -> id
        }
    }

    private fun decodeSites(raw: String): List<SavedSite> {
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.getString("id")
                    val url = obj.getString("url")
                    val isCustom = obj.optBoolean("isCustom", false)
                    val storedKey = obj.optString("iconKey", "")
                    add(
                        SavedSite(
                            id = id,
                            name = obj.getString("name"),
                            url = url,
                            accentHex = obj.optLong("accentHex", 0xFF00F5D4),
                            isCustom = isCustom,
                            iconKey = storedKey.ifBlank { inferSiteIconKey(id, url, isCustom) },
                            customIconPath = obj.optString("customIconPath", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            DEFAULT_SITES
        }
    }

    private fun encodeDownloads(items: List<DownloadItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("sourceUrl", item.sourceUrl)
                    put("filePath", item.filePath)
                    put("formatLabel", item.formatLabel)
                    put("extension", item.extension)
                    put("platform", item.platform)
                    put("thumbnailUrl", item.thumbnailUrl)
                    put("isAudio", item.isAudio)
                    put("status", item.status.name)
                    put("fileSizeBytes", item.fileSizeBytes)
                    put("createdAtMillis", item.createdAtMillis)
                    put("sequenceOrder", item.sequenceOrder)
                    put("playlistIndex", item.playlistIndex)
                    put("playlistTotal", item.playlistTotal)
                    put("formatSelector", item.formatSelector)
                    put("audioQualityArg", item.audioQualityArg)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeDownloads(raw: String?): List<DownloadItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val statusName = obj.optString("status", DownloadStatus.COMPLETED.name)
                    val rawStatus = DownloadStatus.entries.firstOrNull { it.name == statusName }
                        ?: DownloadStatus.COMPLETED
                    val parsedStatus = if (rawStatus == DownloadStatus.EXTRACTING ||
                        rawStatus == DownloadStatus.DOWNLOADING ||
                        rawStatus == DownloadStatus.MERGING
                    ) {
                        DownloadStatus.QUEUED
                    } else {
                        rawStatus
                    }
                    add(
                        DownloadItem(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            sourceUrl = obj.getString("sourceUrl"),
                            filePath = obj.optString("filePath", ""),
                            formatLabel = obj.optString("formatLabel", "MP4"),
                            extension = obj.optString("extension", "mp4"),
                            platform = obj.optString("platform", "YouTube"),
                            thumbnailUrl = obj.optString("thumbnailUrl", ""),
                            isAudio = obj.optBoolean("isAudio", false),
                            status = parsedStatus,
                            progress = if (parsedStatus == DownloadStatus.COMPLETED) 1f else 0f,
                            statusDetail = if (parsedStatus == DownloadStatus.QUEUED) "Waiting in series..." else "",
                            fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                            sequenceOrder = obj.optLong("sequenceOrder", (i + 1).toLong()),
                            playlistIndex = obj.optInt("playlistIndex", 0),
                            playlistTotal = obj.optInt("playlistTotal", 0),
                            formatSelector = obj.optString("formatSelector", ""),
                            audioQualityArg = obj.optString("audioQualityArg", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
