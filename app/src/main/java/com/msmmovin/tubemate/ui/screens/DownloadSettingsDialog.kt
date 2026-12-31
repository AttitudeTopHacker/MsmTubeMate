package com.msmmovin.tubemate.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.data.model.DownloadItem
import com.msmmovin.tubemate.data.model.DownloadSettings
import com.msmmovin.tubemate.data.model.DownloadStatus
import com.msmmovin.tubemate.ui.components.GlassAccentButton
import com.msmmovin.tubemate.ui.components.GlassCard
import com.msmmovin.tubemate.ui.components.GlassChip
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils

@Composable
fun DownloadSettingsDialog(
    settings: DownloadSettings,
    downloads: List<DownloadItem>,
    onUpdateSettings: ((DownloadSettings) -> DownloadSettings) -> Unit,
    onClearFailedItems: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val completed = downloads.filter { it.status == DownloadStatus.COMPLETED }
    val videoCount = completed.count { !it.isAudio }
    val audioCount = completed.count { it.isAudio }
    val totalBytes = completed.sumOf { it.fileSizeBytes }
    val failedCount = downloads.count {
        it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELED
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(GlassPalette.DeepMidnight.copy(alpha = 0.97f))
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = GlassPalette.ElectricCyan,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Download Settings",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = GlassPalette.TextPrimary
                            )
                            Text(
                                text = "Defaults, Path & Download Items • ${AppConstants.ORG_COPYRIGHT}",
                                fontSize = 11.sp,
                                color = GlassPalette.ElectricCyan
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = GlassPalette.TextPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    // Storage & Download Items Summary
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp,
                            borderAccent = GlassPalette.ElectricCyan.copy(alpha = 0.55f)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = GlassPalette.ElectricCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Download Storage & Items",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GlassPalette.TextPrimary
                                    )
                                }

                                Text(
                                    text = "Videos Path: Movies/${AppConstants.DOWNLOAD_FOLDER_NAME}\n" +
                                        "Audio/MP3 Path: Music/${AppConstants.DOWNLOAD_FOLDER_NAME}\n" +
                                        "Saved Items: ${completed.size} total ($videoCount Videos, $audioCount Audio) • ${UrlAndFileUtils.formatBytes(totalBytes)}",
                                    fontSize = 12.sp,
                                    color = GlassPalette.TextSecondary
                                )

                                if (failedCount > 0) {
                                    GlassAccentButton(
                                        onClick = {
                                            onClearFailedItems()
                                            Toast.makeText(context, "Cleared $failedCount failed/canceled items", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteSweep,
                                            contentDescription = null,
                                            tint = GlassPalette.DeepMidnight,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Clear Failed / Canceled Items ($failedCount)",
                                            color = GlassPalette.DeepMidnight,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Default Video Quality Setting
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Videocam,
                                        contentDescription = null,
                                        tint = GlassPalette.AzureBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Default Video Quality",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GlassPalette.TextPrimary
                                    )
                                }
                                Text(
                                    text = "Choose default resolution preference when downloading videos:",
                                    fontSize = 12.sp,
                                    color = GlassPalette.TextSecondary
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        "ASK" to "Ask Always",
                                        "360p" to "360p",
                                        "480p" to "480p",
                                        "720p" to "720p HD",
                                        "1080p" to "1080p FHD",
                                        "1440p" to "2K 1440p",
                                        "2160p" to "4K 2160p"
                                    ).forEach { (key, label) ->
                                        GlassChip(
                                            label = label,
                                            selected = settings.defaultVideoQuality == key,
                                            onClick = {
                                                onUpdateSettings { it.copy(defaultVideoQuality = key) }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Default Audio / MP3 Setting
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Audiotrack,
                                        contentDescription = null,
                                        tint = GlassPalette.ElectricCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Default Audio Format (MP3 / M4A)",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GlassPalette.TextPrimary
                                    )
                                }
                                Text(
                                    text = "Choose default bitrate for music/audio-only downloads:",
                                    fontSize = 12.sp,
                                    color = GlassPalette.TextSecondary
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        "ASK" to "Ask Always",
                                        "m4a_128" to "M4A 128K",
                                        "mp3_128" to "MP3 128K",
                                        "mp3_160" to "MP3 160K",
                                        "mp3_320" to "MP3 320K"
                                    ).forEach { (key, label) ->
                                        GlassChip(
                                            label = label,
                                            selected = settings.defaultAudioFormat == key,
                                            onClick = {
                                                onUpdateSettings { it.copy(defaultAudioFormat = key) }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Concurrent Download Items
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Speed,
                                        contentDescription = null,
                                        tint = GlassPalette.ElectricCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Max Simultaneous Download Items",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GlassPalette.TextPrimary
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(1, 2, 3).forEach { count ->
                                        GlassChip(
                                            label = if (count == 1) "1 (Strict Series)" else "$count Tasks",
                                            selected = settings.maxConcurrentDownloads == count,
                                            onClick = {
                                                onUpdateSettings { it.copy(maxConcurrentDownloads = count) }
                                            }
                                        )
                                    }
                                }
                                Text(
                                    text = "Use 1 for strict one-by-one completion; 2–3 starts queued items in strict FIFO series order.",
                                    fontSize = 11.sp,
                                    color = GlassPalette.TextMuted
                                )
                            }
                        }
                    }

                    // Toggle Switches
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SettingSwitchRow(
                                    icon = Icons.Rounded.Bolt,
                                    title = "Fast Multi-Chunk Download (-N 4)",
                                    subtitle = "Accelerates large 1080p/4K streams",
                                    checked = settings.fastFragmentDownload,
                                    onCheckedChange = { checked ->
                                        onUpdateSettings { it.copy(fastFragmentDownload = checked) }
                                    }
                                )
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                SettingSwitchRow(
                                    icon = Icons.Rounded.Wifi,
                                    title = "Download Over Wi-Fi Only",
                                    subtitle = "Prevent mobile data usage during downloads",
                                    checked = settings.wifiOnly,
                                    onCheckedChange = { checked ->
                                        onUpdateSettings { it.copy(wifiOnly = checked) }
                                    }
                                )
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                SettingSwitchRow(
                                    icon = Icons.Rounded.Settings,
                                    title = "Auto-Detect Clipboard Links",
                                    subtitle = "Show download banner when a YouTube link is copied",
                                    checked = settings.autoDetectClipboard,
                                    onCheckedChange = { checked ->
                                        onUpdateSettings { it.copy(autoDetectClipboard = checked) }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = GlassPalette.ElectricCyan,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GlassPalette.TextPrimary
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = GlassPalette.TextSecondary
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = GlassPalette.DeepMidnight,
                checkedTrackColor = GlassPalette.ElectricCyan
            )
        )
    }
}
