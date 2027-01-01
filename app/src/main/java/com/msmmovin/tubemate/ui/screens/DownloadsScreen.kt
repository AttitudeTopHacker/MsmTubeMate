package com.msmmovin.tubemate.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.msmmovin.tubemate.ui.components.GlassCard
import com.msmmovin.tubemate.ui.components.GlassChip
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils
import java.io.File

@Composable
fun DownloadsScreen(
    downloads: List<DownloadItem>,
    isQueuePaused: Boolean,
    onToggleQueuePause: () -> Unit,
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
                                } else {
                                    playingItem = item
                                }
                            },
                            onShare = { shareDownloadedItem(context, item) },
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
            onDismiss = { playingItem = null }
        )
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
                        color = GlassPalette.TextSecondary
                    )
                    Text(
                        text = buildString {
                            when (item.status) {
                                DownloadStatus.EXTRACTING -> {
                                    append(item.statusDetail.ifBlank { item.status.label })
                                }
                                DownloadStatus.DOWNLOADING -> {
                                    val speedPart = item.statusDetail.substringAfter("•", "").trim()
                                    append("${item.status.label} ${(item.progress * 100).toInt()}%")
                                    if (speedPart.isNotBlank() && ("/s" in speedPart)) {
                                        append(" • $speedPart")
                                    }
                                    if (item.etaSeconds > 0) append(" • ETA ${item.etaSeconds}s")
                                }
                                DownloadStatus.FAILED -> {
                                    append(item.status.label)
                                    if (item.statusDetail.isNotBlank()) append(": ${item.statusDetail}")
                                }
                                DownloadStatus.QUEUED -> {
                                    append(item.status.label)
                                    if (item.statusDetail.isNotBlank()) append(" • ${item.statusDetail}")
                                }
                                else -> append(item.status.label)
                            }
                        },
                        fontSize = 11.sp,
                        color = if (item.status == DownloadStatus.FAILED) GlassPalette.CoralAccent else GlassPalette.ElectricCyan,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isFailedOrCanceled) {
                    IconButton(onClick = onRetry) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = GlassPalette.ElectricCyan)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = GlassPalette.TextSecondary)
                    }
                } else {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = GlassPalette.CoralAccent)
                    }
                }
            }

            if (isDownloadingNow) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { item.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = GlassPalette.ElectricCyan,
                    trackColor = Color.White.copy(alpha = 0.12f)
                )
            }
        }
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

private fun shareDownloadedItem(context: android.content.Context, item: DownloadItem) {
    if (item.filePath.isBlank()) {
        Toast.makeText(context, "File unavailable", Toast.LENGTH_SHORT).show()
        return
    }
    val mime = if (item.isAudio) "audio/*" else "video/*"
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
