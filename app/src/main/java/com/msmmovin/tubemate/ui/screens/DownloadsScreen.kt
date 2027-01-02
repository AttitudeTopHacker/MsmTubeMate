package com.msmmovin.tubemate.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.data.model.DownloadItem
import com.msmmovin.tubemate.data.model.DownloadStatus
import com.msmmovin.tubemate.data.model.LowStorageBannerState
import com.msmmovin.tubemate.ui.components.GlassCard
import com.msmmovin.tubemate.ui.components.GlassChip
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils
import java.io.File

@Composable
fun DownloadsScreen(
    downloads: List<DownloadItem>,
    isQueuePaused: Boolean,
    lowStorageBanner: LowStorageBannerState?,
    onToggleQueuePause: () -> Unit,
    onResumeLowStorage: () -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (DownloadItem) -> Unit,
    onDelete: (DownloadItem) -> Unit,
    onClearFailed: () -> Unit,
    onRetryAllFailed: () -> Unit,
    onCancelAllPending: () -> Unit,
    onOpenDownloadSettings: () -> Unit
) {
    val context = LocalContext.current
    var showActiveTab by remember { mutableStateOf(true) }
    var libraryFilter by remember { mutableStateOf("All") }
    var sortMode by remember { mutableStateOf("Newest") }
    var itemSearchQuery by remember { mutableStateOf("") }
    var playingItem by remember { mutableStateOf<DownloadItem?>(null) }

    // Strict series order: active downloading first -> waiting queue in sequenceOrder -> failed/canceled
    val activeItems = remember(downloads) {
        downloads.filter {
            it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.EXTRACTING ||
                it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.MERGING ||
                it.status == DownloadStatus.FAILED ||
                it.status == DownloadStatus.CANCELED
        }.sortedWith(
            compareBy<DownloadItem>(
                {
                    when (it.status) {
                        DownloadStatus.DOWNLOADING,
                        DownloadStatus.MERGING,
                        DownloadStatus.EXTRACTING -> 0
                        DownloadStatus.QUEUED -> 1
                        DownloadStatus.FAILED,
                        DownloadStatus.CANCELED -> 2
                        else -> 3
                    }
                },
                { it.sequenceOrder }
            )
        )
    }

    val downloadingCount = remember(activeItems) {
        activeItems.count {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.EXTRACTING ||
                it.status == DownloadStatus.MERGING
        }
    }
    val queuedCount = remember(activeItems) {
        activeItems.count { it.status == DownloadStatus.QUEUED }
    }
    val failedCount = remember(activeItems) {
        activeItems.count { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELED }
    }

    val allCompleted = remember(downloads) {
        downloads.filter { it.status == DownloadStatus.COMPLETED }
    }

    val completedItems = remember(allCompleted, libraryFilter, sortMode, itemSearchQuery) {
        allCompleted
            .filter {
                when (libraryFilter) {
                    "Video" -> !it.isAudio
                    "Audio" -> it.isAudio
                    else -> true
                }
            }
            .filter {
                itemSearchQuery.isBlank() || it.title.contains(itemSearchQuery.trim(), ignoreCase = true)
            }
            .let { filtered ->
                when (sortMode) {
                    "Series" -> filtered.sortedBy { it.sequenceOrder }
                    "Size" -> filtered.sortedByDescending { it.fileSizeBytes }
                    "Name" -> filtered.sortedBy { it.title.lowercase() }
                    else -> filtered.sortedByDescending { it.createdAtMillis }
                }
            }
    }

    val effectiveActive = if (activeItems.isEmpty() && showActiveTab && allCompleted.isNotEmpty()) false else showActiveTab

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Header with Settings Gear
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Downloads & Items",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = GlassPalette.TextPrimary
                )
                Text(
                    text = "${allCompleted.size} Saved • ${UrlAndFileUtils.formatBytes(allCompleted.sumOf { it.fileSizeBytes })}",
                    fontSize = 11.sp,
                    color = GlassPalette.ElectricCyan
                )
            }

            GlassCard(
                onClick = onOpenDownloadSettings,
                cornerRadius = 14.dp,
                borderAccent = GlassPalette.ElectricCyan.copy(alpha = 0.55f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Download Settings",
                        tint = GlassPalette.ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Settings",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.TextPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Segmented Glass Toggle
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 16.dp,
            contentPadding = PaddingValues(4.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                SegmentPill(
                    title = "Queue (${activeItems.size})",
                    selected = effectiveActive,
                    onClick = { showActiveTab = true },
                    modifier = Modifier.weight(1f)
                )
                SegmentPill(
                    title = "Downloaded (${allCompleted.size})",
                    selected = !effectiveActive,
                    onClick = { showActiveTab = false },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Option S2: Top Warning Banner when Storage Guard pauses downloads
        if (effectiveActive && lowStorageBanner != null) {
            val limitLabel = when {
                lowStorageBanner.thresholdMb >= 1024 && lowStorageBanner.thresholdMb % 1024 == 0 ->
                    "${lowStorageBanner.thresholdMb / 1024} GB"
                else -> "${lowStorageBanner.thresholdMb} MB"
            }
            Spacer(modifier = Modifier.height(8.dp))
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 16.dp,
                fillAlpha = 0.14f,
                borderAccent = GlassPalette.AmberWarning,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Paused: Storage Below $limitLabel",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFCD34D)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Only ${lowStorageBanner.freeMb} MB free. Free space or lower limit to resume.",
                            fontSize = 11.sp,
                            color = GlassPalette.TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(GlassPalette.AmberWarning)
                            .clickable(onClick = onResumeLowStorage)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "Resume",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GlassPalette.DeepMidnight
                        )
                    }
                }
            }
        }

        // Queue Control Bar (Strict Series Progress + Pause/Resume + Retry/Clear Failed + Stop Queue)
        if (effectiveActive && activeItems.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 14.dp,
                fillAlpha = 0.07f,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = buildString {
                            append("Downloading: $downloadingCount • Waiting in series: $queuedCount")
                            if (failedCount > 0) append(" • Failed/Canceled: $failedCount")
                            if (isQueuePaused) append(" (PAUSED)")
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isQueuePaused) GlassPalette.CoralAccent else GlassPalette.ElectricCyan
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (queuedCount > 0 || downloadingCount > 0) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(GlassPalette.ElectricCyan.copy(alpha = 0.16f))
                                    .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .clickable { onToggleQueuePause() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isQueuePaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = null,
                                    tint = GlassPalette.ElectricCyan,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isQueuePaused) "Resume Queue" else "Pause Queue",
                                    fontSize = 11.sp,
                                    color = GlassPalette.ElectricCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (queuedCount > 0) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .clickable { onCancelAllPending() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = null,
                                    tint = GlassPalette.TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Stop Pending",
                                    fontSize = 11.sp,
                                    color = GlassPalette.TextSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        if (failedCount > 0) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(GlassPalette.ElectricCyan.copy(alpha = 0.14f))
                                    .clickable { onRetryAllFailed() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = GlassPalette.ElectricCyan,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Retry Failed ($failedCount)",
                                    fontSize = 11.sp,
                                    color = GlassPalette.ElectricCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .clickable { onClearFailed() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = null,
                                    tint = GlassPalette.CoralAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Clear Failed",
                                    fontSize = 11.sp,
                                    color = GlassPalette.CoralAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!effectiveActive) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("All", "Video", "Audio").forEach { f ->
                    GlassChip(
                        label = f,
                        selected = libraryFilter == f,
                        onClick = { libraryFilter = f }
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                listOf("Newest", "Series", "Size", "Name").forEach { s ->
                    GlassChip(
                        label = "Sort: $s",
                        selected = sortMode == s,
                        onClick = { sortMode = s }
                    )
                }
            }

            if (allCompleted.size >= 3) {
                Spacer(modifier = Modifier.height(8.dp))
                GlassCard(
                    cornerRadius = 12.dp,
                    fillAlpha = 0.07f,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = GlassPalette.TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (itemSearchQuery.isEmpty()) {
                                Text(
                                    text = "Filter downloaded items...",
                                    fontSize = 12.sp,
                                    color = GlassPalette.TextMuted
                                )
                            }
                            BasicTextField(
                                value = itemSearchQuery,
                                onValueChange = { itemSearchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = GlassPalette.TextPrimary, fontSize = 12.sp),
                                cursorBrush = SolidColor(GlassPalette.ElectricCyan),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (itemSearchQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Clear",
                                tint = GlassPalette.TextSecondary,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { itemSearchQuery = "" }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        val listToDisplay = if (effectiveActive) activeItems else completedItems
        if (listToDisplay.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 90.dp),
                contentAlignment = Alignment.Center
            ) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 20.dp
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DownloadDone,
                            contentDescription = null,
                            tint = GlassPalette.ElectricCyan,
                            modifier = Modifier.size(46.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (effectiveActive) "Queue is empty" else "No matching offline items",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Browse YouTube tab, paste a link, or pick a playlist (up to 1000+ videos) to queue in strict series!",
                            fontSize = 12.sp,
                            color = GlassPalette.TextSecondary
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(listToDisplay, key = { it.id }) { item ->
                    if (effectiveActive) {
                        ActiveDownloadCard(
                            item = item,
                            onCancel = { onCancel(item.id) },
                            onRetry = { onRetry(item) },
                            onDelete = { onDelete(item) }
                        )
                    } else {
                        CompletedDownloadCard(
                            item = item,
                            onPlay = {
                                if (item.filePath.isBlank()) {
                                    Toast.makeText(context, "File not found on storage", Toast.LENGTH_SHORT).show()
                                } else if (isPlayableMediaItem(item)) {
                                    playingItem = item
                                } else {
                                    openDownloadedItemExternally(context, item)
                                }
                            },
                            onShare = {
                                if (!isDownloadFileAvailable(context, item)) {
                                    Toast.makeText(context, "File was deleted or moved from storage", Toast.LENGTH_SHORT).show()
                                } else {
                                    shareDownloadedItem(context, item)
                                }
                            },
                            onDelete = { onDelete(item) }
                        )
                    }
                }
            }
        }
    }

    playingItem?.let { item ->
        val mediaUri = if (item.filePath.startsWith("content://")) {
            Uri.parse(item.filePath)
        } else {
            Uri.fromFile(File(item.filePath))
        }
        OfflineMediaPlayerDialog(
            title = item.title,
            mediaUri = mediaUri,
            isAudioOnly = item.isAudio,
            onRemoveMissing = { onDelete(item) },
            onDismiss = { playingItem = null }
        )
    }
}

private fun isDownloadFileAvailable(context: android.content.Context, item: DownloadItem): Boolean {
    if (item.filePath.isBlank()) return false
    return if (item.filePath.startsWith("content://")) {
        runCatching {
            context.contentResolver.openAssetFileDescriptor(Uri.parse(item.filePath), "r")?.use { true } ?: false
        }.getOrDefault(false)
    } else {
        File(item.filePath).exists()
    }
}

@Composable
private fun SegmentPill(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) {
                    Brush.horizontalGradient(listOf(GlassPalette.ElectricCyan, GlassPalette.AzureBlue))
                } else {
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                }
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) GlassPalette.DeepMidnight else GlassPalette.TextSecondary
        )
    }
}

@Composable
private fun ActiveDownloadCard(
    item: DownloadItem,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val isFailedOrCanceled = item.status == DownloadStatus.FAILED || item.status == DownloadStatus.CANCELED
    val isDownloadingNow = item.status == DownloadStatus.DOWNLOADING ||
        item.status == DownloadStatus.EXTRACTING ||
        item.status == DownloadStatus.MERGING
    val seriesLabel = when {
        item.playlistIndex > 0 && item.playlistTotal > 0 -> "#${item.playlistIndex}/${item.playlistTotal}"
        item.playlistIndex > 0 -> "#${item.playlistIndex}"
        item.sequenceOrder > 0L -> "Q#${item.sequenceOrder}"
        else -> ""
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        borderAccent = when {
            item.status == DownloadStatus.FAILED -> GlassPalette.CoralAccent
            isDownloadingNow -> GlassPalette.ElectricCyan
            else -> GlassPalette.ElectricCyan.copy(alpha = 0.28f)
        },
        contentPadding = PaddingValues(12.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(width = 76.dp, height = 50.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (item.thumbnailUrl.isNotBlank()) {
                        AsyncImage(
                            model = item.thumbnailUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    } else {
                        Icon(
                            imageVector = if (item.isAudio) Icons.Rounded.Audiotrack else Icons.Rounded.Videocam,
                            contentDescription = null,
                            tint = GlassPalette.ElectricCyan
                        )
                    }
                    if (seriesLabel.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(3.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color.Black.copy(alpha = 0.78f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = seriesLabel,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.ElectricCyan
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GlassPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val extTag = item.extension
                        .takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) && !item.formatLabel.contains(it, ignoreCase = true) }
                        ?.uppercase()
                    Text(
                        text = buildString {
                            append(item.platform)
                            append(" • ")
                            append(item.formatLabel)
                            if (!extTag.isNullOrBlank()) append(" ($extTag)")
                        },
                        fontSize = 11.sp,
                        color = GlassPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isFailedOrCanceled) {
                    IconButton(onClick = onRetry, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = GlassPalette.ElectricCyan, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = GlassPalette.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(GlassPalette.CoralAccent.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                            .clickable(onClick = onCancel),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel",
                            tint = GlassPalette.CoralAccent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Design 5E-3: Sleek Glowing Progress Line + % Right + Compact Bottom Metrics
            when (item.status) {
                DownloadStatus.DOWNLOADING -> {
                    val pct = (item.progress * 100).toInt().coerceIn(0, 100)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassProgressBarWithTip(
                            progress = item.progress,
                            isMerging = false,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$pct%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.ElectricCyan
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val sizeRatio = UrlAndFileUtils.formatProgressBytesRatio(item.downloadedBytes, item.totalBytes)
                        val etaText = UrlAndFileUtils.formatCompactEta(item.etaSeconds)
                        val leftMetrics = listOf(
                            sizeRatio.ifBlank { "Downloading" },
                            etaText
                        ).filter { it.isNotBlank() }.joinToString(" • ")

                        Text(
                            text = leftMetrics,
                            fontSize = 11.sp,
                            color = Color(0xFFCBD5E1),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (item.speedText.isNotBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(GlassPalette.ElectricCyan.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "↓ ${item.speedText}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GlassPalette.ElectricCyan
                                )
                            }
                        }
                    }
                }

                DownloadStatus.MERGING -> {
                    val pct = (item.progress * 100).toInt().coerceIn(90, 99)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassProgressBarWithTip(
                            progress = item.progress.coerceAtLeast(0.94f),
                            isMerging = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$pct%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.EmeraldSuccess
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(GlassPalette.EmeraldSuccess)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = item.statusDetail.ifBlank { "Merging Video & Audio..." },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF86EFAC),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val totalText = UrlAndFileUtils.formatProgressBytesRatio(item.downloadedBytes, item.totalBytes)
                        if (totalText.isNotBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = totalText,
                                fontSize = 11.sp,
                                color = GlassPalette.TextSecondary
                            )
                        }
                    }
                }

                DownloadStatus.EXTRACTING -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape),
                        color = GlassPalette.ElectricCyan,
                        trackColor = Color.White.copy(alpha = 0.12f)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.6.dp,
                            color = GlassPalette.ElectricCyan
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val prepText = item.statusDetail
                            .takeIf { it.isNotBlank() && "[" !in it }
                            ?: "Preparing stream..."
                        Text(
                            text = if (item.playlistIndex > 0) "$prepText • #${item.playlistIndex}" else prepText,
                            fontSize = 11.sp,
                            color = GlassPalette.ElectricCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                DownloadStatus.QUEUED -> {
                    Spacer(modifier = Modifier.height(6.dp))
                    val lowerDetail = item.statusDetail.lowercase()
                    val waitingOffline = "internet" in lowerDetail
                    val waitingStorage = "low storage" in lowerDetail
                    val queueText = when {
                        waitingStorage && item.playlistIndex > 0 -> "${item.statusDetail} • #${item.playlistIndex}"
                        waitingStorage -> item.statusDetail
                        waitingOffline && item.playlistIndex > 0 -> "Waiting for internet... • #${item.playlistIndex}"
                        waitingOffline -> "Waiting for internet..."
                        item.playlistIndex > 0 -> "Waiting in queue • #${item.playlistIndex}"
                        else -> "Waiting in queue..."
                    }
                    Text(
                        text = queueText,
                        fontSize = 11.sp,
                        color = if (waitingOffline || waitingStorage) GlassPalette.AmberWarning else GlassPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                DownloadStatus.FAILED, DownloadStatus.CANCELED -> {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = buildString {
                            append(item.status.label)
                            if (item.status == DownloadStatus.FAILED && item.statusDetail.isNotBlank()) {
                                append(": ${item.statusDetail}")
                            }
                        },
                        fontSize = 11.sp,
                        color = if (item.status == DownloadStatus.FAILED) GlassPalette.CoralAccent else GlassPalette.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                else -> Unit
            }
        }
    }
}

@Composable
private fun GlassProgressBarWithTip(
    progress: Float,
    isMerging: Boolean,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0.02f, 1f)
    val startColor = if (isMerging) GlassPalette.EmeraldSuccess else GlassPalette.ElectricCyan
    val endColor = if (isMerging) GlassPalette.ElectricCyan else GlassPalette.AzureBlue
    val dotColor = if (isMerging) GlassPalette.EmeraldSuccess else GlassPalette.ElectricCyan

    Canvas(
        modifier = modifier
            .height(14.dp)
    ) {
        if (size.width <= 0f) return@Canvas
        val centerY = size.height / 2f
        val barStroke = 4.dp.toPx()
        val endX = (size.width * clamped).coerceIn(0f, size.width)

        drawLine(
            color = Color.White.copy(alpha = 0.13f),
            start = Offset(0f, centerY),
            end = Offset(size.width, centerY),
            strokeWidth = barStroke,
            cap = StrokeCap.Round
        )

        drawLine(
            brush = Brush.horizontalGradient(listOf(startColor, endColor), startX = 0f, endX = endX),
            start = Offset(0f, centerY),
            end = Offset(endX, centerY),
            strokeWidth = barStroke,
            cap = StrokeCap.Round
        )

        drawCircle(
            color = dotColor.copy(alpha = 0.32f),
            radius = 6.5.dp.toPx(),
            center = Offset(endX, centerY)
        )
        drawCircle(
            color = dotColor,
            radius = 3.5.dp.toPx(),
            center = Offset(endX, centerY)
        )
    }
}

@Composable
private fun CompletedDownloadCard(
    item: DownloadItem,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        onClick = onPlay,
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = 86.dp, height = 56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                if (item.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.thumbnailUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                } else {
                    Icon(
                        imageVector = if (item.isAudio) Icons.Rounded.Audiotrack else Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = GlassPalette.ElectricCyan
                    )
                }
                if (item.playlistIndex > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(3.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "#${item.playlistIndex}",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.ElectricCyan
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (item.playlistIndex > 0) "#${item.playlistIndex} • ${item.title}" else item.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GlassPalette.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                val extLabel = item.extension
                    .takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) && !item.formatLabel.contains(it, ignoreCase = true) }
                    ?.uppercase()
                Text(
                    text = buildString {
                        append(if (item.isAudio) "Audio" else "Video")
                        append(" • ${item.formatLabel}")
                        if (!extLabel.isNullOrBlank()) append(" ($extLabel)")
                        append(" • ${UrlAndFileUtils.formatBytes(item.fileSizeBytes)}")
                    },
                    fontSize = 11.sp,
                    color = GlassPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onShare) {
                Icon(Icons.Rounded.Share, contentDescription = "Share", tint = GlassPalette.ElectricCyan)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = GlassPalette.CoralAccent)
            }
        }
    }
}

private fun isPlayableMediaItem(item: DownloadItem): Boolean {
    if (item.isAudio) return true
    val ext = item.extension.lowercase().trim().removePrefix(".")
    return ext.isBlank() || ext in setOf("mp4", "webm", "mkv", "mov", "avi", "m4v", "3gp", "ts", "flv", "auto")
}

private fun resolveItemMimeType(item: DownloadItem): String {
    val ext = item.extension.lowercase().trim().removePrefix(".")
    return when (ext) {
        "mp3", "m4a", "aac", "ogg", "opus", "flac", "wav" -> "audio/*"
        "mp4", "webm", "mkv", "mov", "avi", "m4v", "3gp", "ts", "flv" -> "video/*"
        "pdf" -> "application/pdf"
        "zip" -> "application/zip"
        "apk" -> "application/vnd.android.package-archive"
        "jpg", "jpeg", "png", "webp" -> "image/*"
        else -> if (item.isAudio) "audio/*" else "*/*"
    }
}

private fun openDownloadedItemExternally(context: android.content.Context, item: DownloadItem) {
    val mime = resolveItemMimeType(item)
    val uri = if (item.filePath.startsWith("content://")) {
        Uri.parse(item.filePath)
    } else {
        androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            File(item.filePath)
        )
    }
    runCatching {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(viewIntent)
    }.onFailure {
        Toast.makeText(context, "No app found to open .${item.extension} file — use Share", Toast.LENGTH_SHORT).show()
    }
}

private fun shareDownloadedItem(context: android.content.Context, item: DownloadItem) {
    if (item.filePath.isBlank()) {
        Toast.makeText(context, "File unavailable", Toast.LENGTH_SHORT).show()
        return
    }
    val mime = resolveItemMimeType(item)
    if (item.filePath.startsWith("content://")) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, Uri.parse(item.filePath))
            putExtra(Intent.EXTRA_TEXT, "${item.title} — ${AppConstants.APP_NAME}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share ${item.title}")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    } else {
        UrlAndFileUtils.shareLocalFile(context, File(item.filePath), mime)
    }
}
