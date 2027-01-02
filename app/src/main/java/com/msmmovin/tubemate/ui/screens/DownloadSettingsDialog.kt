package com.msmmovin.tubemate.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.data.model.DownloadItem
import com.msmmovin.tubemate.data.model.DownloadSettings
import com.msmmovin.tubemate.data.model.DownloadStatus
import com.msmmovin.tubemate.ui.components.GitHubDeveloperProfileCard
import com.msmmovin.tubemate.ui.components.GlassAccentButton
import com.msmmovin.tubemate.ui.components.GlassCard
import com.msmmovin.tubemate.ui.components.GlassChip
import com.msmmovin.tubemate.ui.components.HomeLayoutSelectorCard
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils

@Composable
fun DownloadSettingsDialog(
    settings: DownloadSettings,
    downloads: List<DownloadItem>,
    engineVersion: String = "",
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

                    // Concurrent Download Items (Custom 1..10, Default 2)
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Speed,
                                            contentDescription = null,
                                            tint = GlassPalette.ElectricCyan,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Simultaneous Downloads",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GlassPalette.TextPrimary
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(GlassPalette.ElectricCyan.copy(alpha = 0.16f))
                                            .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(50))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "${settings.maxConcurrentDownloads} / 10",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GlassPalette.ElectricCyan
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.08f))
                                            .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
                                            .clickable(enabled = settings.maxConcurrentDownloads > 1) {
                                                val next = (settings.maxConcurrentDownloads - 1).coerceIn(1, 10)
                                                onUpdateSettings { it.copy(maxConcurrentDownloads = next) }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Remove,
                                            contentDescription = "Decrease",
                                            tint = if (settings.maxConcurrentDownloads > 1) GlassPalette.TextPrimary else GlassPalette.TextMuted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    Slider(
                                        value = settings.maxConcurrentDownloads.toFloat(),
                                        onValueChange = { raw ->
                                            val snapped = raw.roundToInt().coerceIn(1, 10)
                                            if (snapped != settings.maxConcurrentDownloads) {
                                                onUpdateSettings { it.copy(maxConcurrentDownloads = snapped) }
                                            }
                                        },
                                        valueRange = 1f..10f,
                                        steps = 8,
                                        colors = SliderDefaults.colors(
                                            thumbColor = GlassPalette.ElectricCyan,
                                            activeTrackColor = GlassPalette.ElectricCyan,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.14f),
                                            activeTickColor = Color.Transparent,
                                            inactiveTickColor = Color.Transparent
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )

                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.08f))
                                            .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
                                            .clickable(enabled = settings.maxConcurrentDownloads < 10) {
                                                val next = (settings.maxConcurrentDownloads + 1).coerceIn(1, 10)
                                                onUpdateSettings { it.copy(maxConcurrentDownloads = next) }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "Increase",
                                            tint = if (settings.maxConcurrentDownloads < 10) GlassPalette.TextPrimary else GlassPalette.TextMuted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(1, 2, 3, 5, 8, 10).forEach { count ->
                                        GlassChip(
                                            label = when (count) {
                                                1 -> "1 (Strict)"
                                                2 -> "2 (Default)"
                                                else -> "$count"
                                            },
                                            selected = settings.maxConcurrentDownloads == count,
                                            onClick = {
                                                onUpdateSettings { it.copy(maxConcurrentDownloads = count) }
                                            }
                                        )
                                    }
                                }
                                Text(
                                    text = "Default is 2. Customize from 1 to 10 simultaneous tasks while keeping strict series queue order.",
                                    fontSize = 11.sp,
                                    color = GlassPalette.TextMuted
                                )
                            }
                        }
                    }

                    // IDM+-Style Direct File Download Channels (Auto / 4 / 8 Default / 16 / 32)
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                val selectedCh = settings.directDownloadChannels
                                val channelBadge = when (selectedCh) {
                                    0 -> "Auto (4→16)"
                                    8 -> "8 Ch (Default)"
                                    else -> "$selectedCh Channels"
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Bolt,
                                            contentDescription = null,
                                            tint = GlassPalette.EmeraldSuccess,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Fast Download Channels",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GlassPalette.TextPrimary
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(GlassPalette.EmeraldSuccess.copy(alpha = 0.16f))
                                            .border(1.dp, GlassPalette.EmeraldSuccess.copy(alpha = 0.45f), RoundedCornerShape(50))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = channelBadge,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GlassPalette.EmeraldSuccess
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        0 to "Auto (Smart)",
                                        4 to "4",
                                        8 to "8 (Default)",
                                        16 to "16",
                                        32 to "32"
                                    ).forEach { (ch, label) ->
                                        GlassChip(
                                            label = label,
                                            selected = selectedCh == ch,
                                            onClick = {
                                                onUpdateSettings { it.copy(directDownloadChannels = ch) }
                                            }
                                        )
                                    }
                                }
                                Text(
                                    text = "Resumable files (.ISO, .ZIP, .MKV, .MP4) split into parallel channels. Auto dynamically ramps 4→16 channels based on speed; No-Resume links safely use 1 channel.",
                                    fontSize = 11.sp,
                                    color = GlassPalette.TextMuted
                                )
                            }
                        }
                    }

                    // Storage Guard (Auto-Pause on Low Free Space)
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = GlassPalette.AmberWarning,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Storage Guard (Auto-Pause)",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GlassPalette.TextPrimary
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        0 to "Off",
                                        500 to "500 MB (Default)",
                                        1024 to "1 GB",
                                        2048 to "2 GB"
                                    ).forEach { (limitMb, label) ->
                                        GlassChip(
                                            label = label,
                                            selected = settings.minFreeStorageMb == limitMb,
                                            onClick = {
                                                onUpdateSettings { it.copy(minFreeStorageMb = limitMb) }
                                            }
                                        )
                                    }
                                }
                                Text(
                                    text = "Checks once per 10 MB written & via OS storage alert (zero lag) and pauses queue if phone free space drops below limit.",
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

                    // Main Page UI Switcher (Aurora Hero Default / Bento Glass / StreamHub)
                    item {
                        HomeLayoutSelectorCard(
                            selectedStyle = settings.homeLayoutStyle,
                            onSelectStyle = { style ->
                                onUpdateSettings { it.copy(homeLayoutStyle = style) }
                            }
                        )
                    }

                    // Developer GitHub Profile & Gmail Bug Report Card (Always Visible in Settings)
                    item {
                        GitHubDeveloperProfileCard(
                            engineVersion = engineVersion,
                            homeThemeName = UrlAndFileUtils.resolveHomeThemeDisplayName(settings.homeLayoutStyle)
                        )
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
