package com.msmmovin.tubemate.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.msmmovin.tubemate.data.model.DownloadItem
import com.msmmovin.tubemate.data.model.DownloadStatus
import com.msmmovin.tubemate.data.model.SavedSite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "msm_tubemate_local_prefs")

class LocalStorageManager(private val context: Context) {

    companion object {
        private val KEY_SEARCH_HISTORY = stringPreferencesKey("search_history_json")
        private val KEY_SAVED_SITES = stringPreferencesKey("saved_sites_json")
        private val KEY_DOWNLOAD_HISTORY = stringPreferencesKey("download_history_json")
        private val KEY_DEFAULT_QUALITY = stringPreferencesKey("default_quality")
        private val KEY_WA_TREE_URI = stringPreferencesKey("wa_tree_uri")
        private val KEY_WAB_TREE_URI = stringPreferencesKey("wab_tree_uri")

        val DEFAULT_SITES = listOf(
            SavedSite("yt", "YouTube", "https://m.youtube.com", 0xFFFF3B5C, false),
            SavedSite("ig", "Instagram", "https://www.instagram.com", 0xFFE1306C, false),
            SavedSite("x", "X / Twitter", "https://x.com", 0xFF38BDF8, false),
            SavedSite("fb", "Facebook", "https://m.facebook.com", 0xFF3B82F6, false),
            SavedSite("tt", "TikTok", "https://www.tiktok.com", 0xFF00F5D4, false)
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

    val defaultQualityFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_DEFAULT_QUALITY] ?: "720p"
    }

    val whatsappTreeUriFlow: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[KEY_WA_TREE_URI]
    }

    val whatsappBusinessTreeUriFlow: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[KEY_WAB_TREE_URI]
    }

    suspend fun addSearchQuery(query: String) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = decodeStringList(prefs[KEY_SEARCH_HISTORY]).toMutableList()
            current.removeAll { it.equals(cleaned, ignoreCase = true) }
            current.add(0, cleaned)
            val trimmed = current.take(15)
            prefs[KEY_SEARCH_HISTORY] = JSONArray(trimmed).toString()
        }
    }

    suspend fun clearSearchHistory() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_SEARCH_HISTORY)
        }
    }

    suspend fun addSavedSite(name: String, url: String) {
        val normalizedUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        context.dataStore.edit { prefs ->
            val current = (prefs[KEY_SAVED_SITES]?.let(::decodeSites) ?: DEFAULT_SITES).toMutableList()
            current.add(
                SavedSite(
                    id = "site_${System.currentTimeMillis()}",
                    name = name.trim(),
                    url = normalizedUrl.trim(),
                    accentHex = 0xFF00F5D4,
                    isCustom = true
                )
            )
            prefs[KEY_SAVED_SITES] = encodeSites(current)
        }
    }

    suspend fun removeSavedSite(siteId: String) {
        context.dataStore.edit { prefs ->
            val current = (prefs[KEY_SAVED_SITES]?.let(::decodeSites) ?: DEFAULT_SITES)
                .filterNot { it.id == siteId && it.isCustom }
            prefs[KEY_SAVED_SITES] = encodeSites(current)
        }
    }

    suspend fun setDefaultQuality(quality: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_DEFAULT_QUALITY] = quality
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

    suspend fun saveDownloadRecords(items: List<DownloadItem>) {
        val completedOrTerminal = items
            .filter {
                it.status == DownloadStatus.COMPLETED ||
                    it.status == DownloadStatus.FAILED ||
                    it.status == DownloadStatus.CANCELED
            }
            .take(150)
        context.dataStore.edit { prefs ->
            prefs[KEY_DOWNLOAD_HISTORY] = encodeDownloads(completedOrTerminal)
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
                }
            )
        }
        return arr.toString()
    }

    private fun decodeSites(raw: String): List<SavedSite> {
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        SavedSite(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            url = obj.getString("url"),
                            accentHex = obj.optLong("accentHex", 0xFF00F5D4),
                            isCustom = obj.optBoolean("isCustom", false)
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
                    val parsedStatus = DownloadStatus.entries.firstOrNull { it.name == statusName }
                        ?: DownloadStatus.COMPLETED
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
                            fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
