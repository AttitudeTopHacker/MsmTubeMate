package com.msmmovin.tubemate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.data.model.DownloadSettings
import com.msmmovin.tubemate.ui.components.GitHubDeveloperProfileCard
import com.msmmovin.tubemate.ui.components.GlassAccentButton
import com.msmmovin.tubemate.ui.components.GlassCard
import com.msmmovin.tubemate.ui.components.GlassChip
import com.msmmovin.tubemate.ui.components.HomeLayoutSelectorCard
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils

@Composable
fun ToolsScreen(
    engineVersion: String,
    isUpdatingEngine: Boolean,
    downloadSettings: DownloadSettings,
    onUpdateSettings: ((DownloadSettings) -> DownloadSettings) -> Unit,
    onOpenDownloadSettings: () -> Unit,
    onOpenStatusSaver: () -> Unit,
    onUpdateEngine: () -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Settings & Tools",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = GlassPalette.TextPrimary
                )
                Text(
                    text = "Download Settings, Status Saver & Engine",
                    fontSize = 12.sp,
                    color = GlassPalette.TextSecondary
                )
            }
        }

        // Snaptube-Style Download Settings Card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                fillAlpha = 0.11f,
                borderAccent = GlassPalette.ElectricCyan,
                onClick = onOpenDownloadSettings
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(GlassPalette.ElectricCyan.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = GlassPalette.ElectricCyan,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Download Settings",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.TextPrimary
                            )
                            Text(
                                text = "Video: ${downloadSettings.defaultVideoQuality} • Audio: ${downloadSettings.defaultAudioFormat} • Max ${downloadSettings.maxConcurrentDownloads} tasks",
                                fontSize = 12.sp,
                                color = GlassPalette.TextSecondary
                            )
                        }
                    }

                    GlassAccentButton(
                        onClick = onOpenDownloadSettings,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Open Download & Default Settings",
                            color = GlassPalette.DeepMidnight,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // Main Page UI Theme Switcher (Aurora Hero Default / Bento Glass / StreamHub)
        item {
            HomeLayoutSelectorCard(
                selectedStyle = downloadSettings.homeLayoutStyle,
                onSelectStyle = { style ->
                    onUpdateSettings { it.copy(homeLayoutStyle = style) }
                }
            )
        }

        // WhatsApp Status Saver Card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                fillAlpha = 0.11f,
                borderAccent = GlassPalette.EmeraldSuccess,
                onClick = onOpenStatusSaver
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(GlassPalette.EmeraldSuccess.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                tint = GlassPalette.EmeraldSuccess,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "WhatsApp Status Saver",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.TextPrimary
                            )
                            Text(
                                text = "WhatsApp & WhatsApp Business (Save photos & videos)",
                                fontSize = 12.sp,
                                color = GlassPalette.TextSecondary
                            )
                        }
                    }

                    GlassAccentButton(
                        onClick = onOpenStatusSaver,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Open Status Gallery",
                            color = GlassPalette.DeepMidnight,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // On-Device yt-dlp Engine Update Card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                borderAccent = GlassPalette.AzureBlue.copy(alpha = 0.5f)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdateAlt,
                                contentDescription = null,
                                tint = GlassPalette.ElectricCyan,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "YouTube Extractor Engine (yt-dlp)",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GlassPalette.TextPrimary
                                )
                                Text(
                                    text = "Version: $engineVersion",
                                    fontSize = 12.sp,
                                    color = GlassPalette.ElectricCyan
                                )
                            }
                        }

                        if (isUpdatingEngine) {
                            CircularProgressIndicator(
                                color = GlassPalette.ElectricCyan,
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp
                            )
                        } else {
                            GlassChip(
                                label = "Update",
                                selected = true,
                                onClick = onUpdateEngine
                            )
                        }
                    }

                    Text(
                        text = "Auto-updates in background so YouTube 4K, Playlists, and MP3 extraction keep working reliably.",
                        fontSize = 12.sp,
                        color = GlassPalette.TextSecondary
                    )
                }
            }
        }

        // Developer GitHub Profile & Gmail Bug Report Card (Always Visible in Settings)
        item {
            GitHubDeveloperProfileCard(
                engineVersion = engineVersion,
                homeThemeName = UrlAndFileUtils.resolveHomeThemeDisplayName(downloadSettings.homeLayoutStyle)
            )
        }

        // About & Mandatory Branding Section
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                borderAccent = GlassPalette.NeonViolet.copy(alpha = 0.55f)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = GlassPalette.ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "About ${AppConstants.APP_NAME}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.TextPrimary
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(GlassPalette.ElectricCyan.copy(alpha = 0.16f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "v${AppConstants.VERSION_NAME}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.ElectricCyan
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = GlassPalette.ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = AppConstants.ORG_COPYRIGHT,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GlassPalette.ElectricCyan,
                            letterSpacing = 0.4.sp
                        )
                    }

                    Text(
                        text = "100% Native Android (arm64-v8a) Kotlin + Jetpack Compose smart downloader using local storage.",
                        fontSize = 12.sp,
                        color = GlassPalette.TextSecondary
                    )

                    GlassAccentButton(
                        onClick = {
                            UrlAndFileUtils.shareText(
                                context,
                                "Check out ${AppConstants.APP_NAME} — YouTube 4K, Playlists, MP3 Downloader & WhatsApp Status Saver! (${AppConstants.ORG_COPYRIGHT})"
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            tint = GlassPalette.DeepMidnight,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Share ${AppConstants.APP_NAME}",
                            color = GlassPalette.DeepMidnight,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}
