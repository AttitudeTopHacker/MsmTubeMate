package com.msmmovin.tubemate.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.data.model.AddLinkProbeState
import com.msmmovin.tubemate.data.model.DownloadItem
import com.msmmovin.tubemate.data.model.DownloadStatus
import com.msmmovin.tubemate.data.model.IdmMediaChoice
import com.msmmovin.tubemate.data.model.LowStorageBannerState
import com.msmmovin.tubemate.ui.components.GlassCard
import com.msmmovin.tubemate.ui.components.GlassChip
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils
import java.io.File
import java.util.Locale

private val ARCHIVE_AND_DOC_EXTS = setOf(
    "iso", "zip", "rar", "7z", "tar", "gz", "apk", "pdf", "doc", "docx",
    "xls", "xlsx", "ppt", "pptx", "txt", "bin", "img", "exe", "deb", "dmg"
)
private val VIDEO_STREAM_EXTS = setOf("mp4", "webm", "mkv", "mov", "avi", "m4v", "3gp", "ts", "flv", "auto")

private fun isGeneralDirectFile(item: DownloadItem): Boolean {
    if (item.isAudio) return false
    val ext = item.extension.lowercase().trim().removePrefix(".")
    if (ext in ARCHIVE_AND_DOC_EXTS) return true
    val isWebSource = item.platform.equals("Web", ignoreCase = true) || item.platform.equals("Direct", ignoreCase = true)
    return isWebSource && ext.isNotBlank() && ext !in VIDEO_STREAM_EXTS
}

@Composable
fun DownloadsScreen(
    downloads: List<DownloadItem>,
    isQueuePaused: Boolean,
    lowStorageBanner: LowStorageBannerState?,
    configuredChannels: Int,
    addLinkProbeState: AddLinkProbeState?,
    onOpenAddLink: () -> Unit,
    onDismissAddLink: () -> Unit,
    onConnectAddLink: (url: String, referer: String) -> Unit,
    onInvalidateAddLink: (newUrl: String, newReferer: String) -> Unit,
    onSubmitAddLink: (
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
    ) -> Unit,
    onToggleQueuePause: () -> Unit,
    onPauseTask: (String) -> Unit,
    onResumeTask: (String) -> Unit,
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
    val focusManager = LocalFocusManager.current
    var showActiveTab by remember { mutableStateOf(true) }
    var libraryFilter by remember { mutableStateOf("All") }
    var sortMode by remember { mutableStateOf("Newest") }
    var itemSearchQuery by remember { mutableStateOf("") }
    var isSearchFocused by remember { mutableStateOf(false) }
    var playingItem by remember { mutableStateOf<DownloadItem?>(null) }
    var confirmStopNoResumeItem by remember { mutableStateOf<DownloadItem?>(null) }

    val isSearchExpanded = isSearchFocused || itemSearchQuery.isNotEmpty()

    BackHandler(enabled = isSearchFocused) {
        itemSearchQuery = ""
        focusManager.clearFocus()
    }

    // Strict series order: active downloading first -> waiting/paused -> failed/canceled
    val allActiveItems = remember(downloads) {
        downloads.filter {
            it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.EXTRACTING ||
                it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.MERGING ||
                it.status == DownloadStatus.PAUSED ||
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
                        DownloadStatus.PAUSED -> 2
                        DownloadStatus.FAILED,
                        DownloadStatus.CANCELED -> 3
                        else -> 4
                    }
                },
                { it.sequenceOrder }
            )
        )
    }

    val activeItems = remember(allActiveItems, libraryFilter, itemSearchQuery) {
        allActiveItems
            .filter {
                when (libraryFilter) {
                    "Video" -> !it.isAudio && !isGeneralDirectFile(it)
                    "Audio" -> it.isAudio
                    "Files" -> isGeneralDirectFile(it)
                    else -> true
                }
            }
            .filter {
                itemSearchQuery.isBlank() || it.title.contains(itemSearchQuery.trim(), ignoreCase = true)
            }
    }

    val downloadingCount = remember(allActiveItems) {
        allActiveItems.count {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.EXTRACTING ||
                it.status == DownloadStatus.MERGING
        }
    }
    val queuedCount = remember(allActiveItems) {
        allActiveItems.count { it.status == DownloadStatus.QUEUED }
    }
    val failedCount = remember(allActiveItems) {
        allActiveItems.count { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELED }
    }

    val allCompleted = remember(downloads) {
        downloads.filter { it.status == DownloadStatus.COMPLETED }
    }

    val completedItems = remember(allCompleted, libraryFilter, sortMode, itemSearchQuery) {
        allCompleted
            .filter {
                when (libraryFilter) {
                    "Video" -> !it.isAudio && !isGeneralDirectFile(it)
                    "Audio" -> it.isAudio
                    "Files" -> isGeneralDirectFile(it)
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

    val effectiveActive = if (allActiveItems.isEmpty() && showActiveTab && allCompleted.isNotEmpty()) false else showActiveTab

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
                    title = "Queue (${allActiveItems.size})",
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

        Spacer(modifier = Modifier.height(10.dp))

        // Unified Search Bar + Animated Slide-Hide "+ Add Link" Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Color.White.copy(alpha = 0.07f))
                    .border(
                        width = 1.dp,
                        color = if (isSearchFocused) {
                            GlassPalette.ElectricCyan.copy(alpha = 0.65f)
                        } else {
                            Color.White.copy(alpha = 0.14f)
                        },
                        shape = RoundedCornerShape(13.dp)
                    )
                    .padding(horizontal = 11.dp, vertical = 9.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = if (isSearchFocused) GlassPalette.ElectricCyan else GlassPalette.TextMuted,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (itemSearchQuery.isEmpty()) {
                            Text(
                                text = if (effectiveActive) "Search queue or files..." else "Search downloaded items...",
                                fontSize = 12.sp,
                                color = GlassPalette.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = itemSearchQuery,
                            onValueChange = { itemSearchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = GlassPalette.TextPrimary, fontSize = 12.sp),
                            cursorBrush = SolidColor(GlassPalette.ElectricCyan),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isSearchFocused = it.isFocused }
                        )
                    }
                    if (isSearchExpanded) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable {
                                    itemSearchQuery = ""
                                    focusManager.clearFocus()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Done Searching",
                                tint = GlassPalette.TextPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = !isSearchExpanded,
                enter = fadeIn(tween(180)) +
                    expandHorizontally(tween(240), expandFrom = Alignment.End) +
                    slideInHorizontally(tween(240)) { it / 2 },
                exit = fadeOut(tween(140)) +
                    shrinkHorizontally(tween(230), shrinkTowards = Alignment.End) +
                    slideOutHorizontally(tween(230)) { it / 2 }
            ) {
                Row(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(GlassPalette.ElectricCyan, GlassPalette.AzureBlue)
                            )
                        )
                        .clickable(onClick = onOpenAddLink)
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add Download Link",
                        tint = GlassPalette.DeepMidnight,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Add Link",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = GlassPalette.DeepMidnight,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Unified Filter Strip on Both Queue & Downloaded (All | Video | Audio | Files + Sort on Downloaded)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All", "Video", "Audio", "Files").forEach { f ->
                GlassChip(
                    label = if (f == "Files") "Files (.ISO/.ZIP)" else f,
                    selected = libraryFilter == f,
                    onClick = { libraryFilter = f }
                )
            }
            if (!effectiveActive) {
                Spacer(modifier = Modifier.width(4.dp))
                listOf("Newest", "Series", "Size", "Name").forEach { s ->
                    GlassChip(
                        label = "Sort: $s",
                        selected = sortMode == s,
                        onClick = { sortMode = s }
                    )
                }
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
        if (effectiveActive && allActiveItems.isNotEmpty()) {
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
                            text = "Tap + Add Link above for direct files (.ISO, .ZIP, .MKV, .MP4) or browse YouTube/social sites!",
                            fontSize = 12.sp,
                            color = GlassPalette.TextSecondary,
                            textAlign = TextAlign.Center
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
                            onPause = {
                                if (item.supportsResume) {
                                    onPauseTask(item.id)
                                } else {
                                    confirmStopNoResumeItem = item
                                }
                            },
                            onResume = { onResumeTask(item.id) },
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

    // Accidental Pause Warning on Non-Resumable Streams
    confirmStopNoResumeItem?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmStopNoResumeItem = null },
            containerColor = GlassPalette.ModalSurface,
            title = {
                Text(
                    text = "Server Does Not Support Resume",
                    color = GlassPalette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Text(
                    text = "\"${item.title}\" is downloading via a single No-Resume connection. Stopping it now will discard progress and restart from 0% later.",
                    color = GlassPalette.TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmStopNoResumeItem = null
                        onCancel(item.id)
                    }
                ) {
                    Text("Stop Download", color = GlassPalette.CoralAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmStopNoResumeItem = null }) {
                    Text("Keep Downloading", color = GlassPalette.ElectricCyan, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // 1DM+-Style Streamlined Add Download Link Popup
    addLinkProbeState?.let { probe ->
        AddDownloadLinkDialog(
            probeState = probe,
            configuredChannels = configuredChannels,
            onDismiss = onDismissAddLink,
            onConnect = onConnectAddLink,
            onInvalidate = onInvalidateAddLink,
            onSubmit = onSubmitAddLink
        )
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
private fun DownloadTypeThumbOrBadge(
    item: DownloadItem,
    showPlayOverlay: Boolean = false
) {
    val extUpper = item.extension
        .trim()
        .removePrefix(".")
        .takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) }
        ?.uppercase()
        ?.take(4)
        ?: if (item.isAudio) "MP3" else "FILE"

    val (badgeBg, badgeText) = when (extUpper) {
        "ISO", "IMG", "DMG" -> Color(0xFF8B5CF6).copy(alpha = 0.24f) to Color(0xFFC4B5FD)
        "ZIP", "RAR", "7Z", "TAR", "GZ" -> GlassPalette.EmeraldSuccess.copy(alpha = 0.22f) to Color(0xFF6EE7B7)
        "APK", "EXE", "DEB" -> GlassPalette.AmberWarning.copy(alpha = 0.22f) to Color(0xFFFCD34D)
        "PDF", "DOC", "DOCX", "TXT" -> GlassPalette.CoralAccent.copy(alpha = 0.22f) to Color(0xFFFCA5A5)
        "MP3", "M4A", "AAC", "OGG", "OPUS", "FLAC", "WAV" -> GlassPalette.NeonViolet.copy(alpha = 0.24f) to Color(0xFFF9A8D4)
        else -> GlassPalette.AzureBlue.copy(alpha = 0.24f) to GlassPalette.ElectricCyan
    }

    val seriesLabel = when {
        item.playlistIndex > 0 && item.playlistTotal > 0 -> "#${item.playlistIndex}/${item.playlistTotal}"
        item.playlistIndex > 0 -> "#${item.playlistIndex}"
        else -> ""
    }

    Box(
        modifier = Modifier
            .size(width = 58.dp, height = 44.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (item.thumbnailUrl.isNotBlank()) Color.White.copy(alpha = 0.08f) else badgeBg)
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (item.thumbnailUrl.isNotBlank()) {
            AsyncImage(
                model = item.thumbnailUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            if (showPlayOverlay) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        } else {
            Text(
                text = extUpper,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = badgeText,
                maxLines = 1
            )
        }

        if (seriesLabel.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(2.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.80f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = seriesLabel,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlassPalette.ElectricCyan
                )
            }
        }
    }
}

@Composable
private fun ActiveDownloadCard(
    item: DownloadItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val isFailedOrCanceled = item.status == DownloadStatus.FAILED || item.status == DownloadStatus.CANCELED
    val isPaused = item.status == DownloadStatus.PAUSED
    val isDownloadingNow = item.status == DownloadStatus.DOWNLOADING ||
        item.status == DownloadStatus.EXTRACTING ||
        item.status == DownloadStatus.MERGING
    val isActiveOrQueued = isDownloadingNow || item.status == DownloadStatus.QUEUED

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        borderAccent = when {
            item.status == DownloadStatus.FAILED -> GlassPalette.CoralAccent
            isDownloadingNow && !item.supportsResume -> GlassPalette.AmberWarning.copy(alpha = 0.65f)
            isDownloadingNow -> GlassPalette.ElectricCyan
            isPaused -> GlassPalette.AzureBlue.copy(alpha = 0.50f)
            else -> GlassPalette.ElectricCyan.copy(alpha = 0.28f)
        },
        contentPadding = PaddingValues(12.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DownloadTypeThumbOrBadge(item = item)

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
                    Spacer(modifier = Modifier.height(3.dp))
                    val extTag = item.extension
                        .takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) && !item.formatLabel.contains(it, ignoreCase = true) }
                        ?.uppercase()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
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
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        // Compact Resumable / No-Resume Status Pill (Fits inside exact same card height)
                        val resumeBg = if (item.supportsResume) {
                            GlassPalette.EmeraldSuccess.copy(alpha = 0.16f)
                        } else {
                            GlassPalette.AmberWarning.copy(alpha = 0.18f)
                        }
                        val resumeColor = if (item.supportsResume) GlassPalette.EmeraldSuccess else Color(0xFFFBBF24)
                        val resumeText = when {
                            !item.supportsResume -> "No Resume • 1 Ch"
                            item.activeChannels > 1 && isDownloadingNow -> "Resumable • ${item.activeChannels} Ch"
                            item.activeChannels > 1 -> "Resumable • ${item.activeChannels} Ch"
                            else -> "Resumable"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(resumeBg)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = resumeText,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = resumeColor,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                when {
                    isFailedOrCanceled -> {
                        IconButton(onClick = onRetry, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = GlassPalette.ElectricCyan, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = GlassPalette.TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                    isPaused -> {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(GlassPalette.EmeraldSuccess.copy(alpha = 0.18f))
                                .border(1.dp, GlassPalette.EmeraldSuccess.copy(alpha = 0.45f), CircleShape)
                                .clickable(onClick = onResume),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Resume Download",
                                tint = GlassPalette.EmeraldSuccess,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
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
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    isActiveOrQueued -> {
                        if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.QUEUED || item.status == DownloadStatus.EXTRACTING) {
                            val canSafelyPause = item.supportsResume
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (canSafelyPause) GlassPalette.ElectricCyan.copy(alpha = 0.14f)
                                        else GlassPalette.AmberWarning.copy(alpha = 0.16f)
                                    )
                                    .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                                    .clickable(onClick = onPause),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (canSafelyPause) Icons.Rounded.Pause else Icons.Rounded.Lock,
                                    contentDescription = if (canSafelyPause) "Pause Download" else "No-Resume Stream",
                                    tint = if (canSafelyPause) GlassPalette.ElectricCyan else Color(0xFFFBBF24),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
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
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // Uniform Design 5E-3 Bottom Progress / Status Zone
            when (item.status) {
                DownloadStatus.DOWNLOADING -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    if (item.totalBytes > 0L) {
                        val pct = (item.progress * 100).toInt().coerceIn(0, 100)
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
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = if (item.supportsResume) GlassPalette.ElectricCyan else GlassPalette.AmberWarning,
                            trackColor = Color.White.copy(alpha = 0.12f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val sizeRatio = if (item.totalBytes > 0L) {
                            UrlAndFileUtils.formatProgressBytesRatio(item.downloadedBytes, item.totalBytes)
                        } else if (item.downloadedBytes > 0L) {
                            "${UrlAndFileUtils.formatBytes(item.downloadedBytes)} / Unknown size"
                        } else {
                            "Downloading"
                        }
                        val etaText = UrlAndFileUtils.formatCompactEta(item.etaSeconds)
                        val leftMetrics = listOf(sizeRatio, etaText)
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")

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

                DownloadStatus.PAUSED -> {
                    val pct = (item.progress * 100).toInt().coerceIn(0, 99)
                    Spacer(modifier = Modifier.height(8.dp))
                    if (item.totalBytes > 0L && item.downloadedBytes > 0L) {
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
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.AzureBlue
                            )
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                    }
                    Text(
                        text = if (item.downloadedBytes > 0L && item.totalBytes > 0L) {
                            "Paused • ${UrlAndFileUtils.formatProgressBytesRatio(item.downloadedBytes, item.totalBytes)} saved — Tap ▶ to resume"
                        } else {
                            "Paused in queue — Tap ▶ to start"
                        },
                        fontSize = 11.sp,
                        color = GlassPalette.ElectricCyan.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                            ?: "Checking server & streams..."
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
                        item.downloadedBytes > 0L && item.supportsResume -> "Resuming from ${UrlAndFileUtils.formatBytes(item.downloadedBytes)}..."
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
    val isPlayable = isPlayableMediaItem(item)
    var showMenu by remember { mutableStateOf(false) }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        onClick = onPlay,
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DownloadTypeThumbOrBadge(item = item, showPlayOverlay = isPlayable)

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (item.playlistIndex > 0) "#${item.playlistIndex} • ${item.title}" else item.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GlassPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                val extLabel = item.extension
                    .takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) && !item.formatLabel.contains(it, ignoreCase = true) }
                    ?.uppercase()
                Text(
                    text = buildString {
                        append(item.formatLabel)
                        if (!extLabel.isNullOrBlank()) append(" ($extLabel)")
                        append(" • ${UrlAndFileUtils.formatBytes(item.fileSizeBytes)}")
                        append(" • ${item.platform}")
                    },
                    fontSize = 11.sp,
                    color = GlassPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isPlayable) {
                            Brush.horizontalGradient(listOf(GlassPalette.ElectricCyan, GlassPalette.AzureBlue))
                        } else {
                            Brush.horizontalGradient(
                                listOf(
                                    GlassPalette.AzureBlue.copy(alpha = 0.28f),
                                    GlassPalette.ElectricCyan.copy(alpha = 0.24f)
                                )
                            )
                        }
                    )
                    .clickable(onClick = onPlay)
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (isPlayable) "Play" else "Open",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isPlayable) GlassPalette.DeepMidnight else GlassPalette.ElectricCyan
                )
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "File Options",
                        tint = GlassPalette.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(GlassPalette.ModalSurface)
                ) {
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = GlassPalette.ElectricCyan, modifier = Modifier.size(18.dp))
                        },
                        text = { Text("Share File", color = GlassPalette.TextPrimary, fontSize = 13.sp) },
                        onClick = {
                            showMenu = false
                            onShare()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = GlassPalette.CoralAccent, modifier = Modifier.size(18.dp))
                        },
                        text = { Text("Delete", color = GlassPalette.CoralAccent, fontSize = 13.sp) },
                        onClick = {
                            showMenu = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AddDownloadLinkDialog(
    probeState: AddLinkProbeState,
    configuredChannels: Int,
    onDismiss: () -> Unit,
    onConnect: (url: String, referer: String) -> Unit,
    onInvalidate: (newUrl: String, newReferer: String) -> Unit,
    onSubmit: (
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
    ) -> Unit
) {
    val context = LocalContext.current
    var linkText by remember(probeState.url) { mutableStateOf(probeState.url) }
    var refererText by remember(probeState.referer) { mutableStateOf(probeState.referer) }
    var fileNameText by remember(probeState.fileName, probeState.isConnected) { mutableStateOf(probeState.fileName) }
    var extText by remember(probeState.extension, probeState.isConnected) { mutableStateOf(probeState.extension) }
    var wifiOnlyChecked by remember { mutableStateOf(false) }
    var autoRetryChecked by remember { mutableStateOf(true) }
    var selectedChoice by remember(probeState.choices) { mutableStateOf(probeState.choices.firstOrNull()) }

    val availableFreeMb = remember(probeState.isConnected) { UrlAndFileUtils.getAvailableStorageMb(context) }
    val storageFreeLabel = remember(availableFreeMb) {
        if (availableFreeMb >= 1024L) {
            String.format(Locale.US, "%.2f GB free", availableFreeMb / 1024.0)
        } else {
            "$availableFreeMb MB free"
        }
    }

    val effectiveSizeBytes = selectedChoice?.sizeBytes?.takeIf { it > 0L } ?: probeState.sizeBytes
    val sizeDisplayText = if (effectiveSizeBytes > 0L) {
        val formattedBytes = String.format(Locale.US, "%,d bytes", effectiveSizeBytes)
        "${UrlAndFileUtils.formatBytes(effectiveSizeBytes)} ($formattedBytes)"
    } else if (probeState.isConnected) {
        selectedChoice?.sizeLabel ?: "Unknown size"
    } else {
        "--"
    }

    val channelSummaryLabel = when {
        probeState.supportsResume == false -> "1 Ch (No Resume)"
        configuredChannels == 0 -> "Auto (${probeState.detectedChannels} Ch)"
        else -> "${probeState.detectedChannels} Ch"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 420.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(GlassPalette.ModalSurface.copy(alpha = 0.98f))
                .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.34f), RoundedCornerShape(22.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Modal Title + Action Strip (Copy / Share / Paste / Close)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Download file!",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = GlassPalette.TextPrimary
                    )
                    if (probeState.isConnected) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(GlassPalette.EmeraldSuccess.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Connected",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.EmeraldSuccess
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (linkText.isNotBlank()) {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Download URL", linkText.trim()))
                                Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = GlassPalette.TextSecondary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = {
                            if (linkText.isNotBlank()) {
                                UrlAndFileUtils.shareText(context, linkText.trim())
                            }
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share Link", tint = GlassPalette.TextSecondary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                            val extracted = UrlAndFileUtils.extractFirstUrl(clip) ?: clip
                            if (!extracted.isNullOrBlank()) {
                                linkText = extracted
                                onInvalidate(extracted, refererText)
                            } else {
                                Toast.makeText(context, "Clipboard empty", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", tint = GlassPalette.ElectricCyan, modifier = Modifier.size(17.dp))
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = GlassPalette.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Link Field + Resume Capability Badge
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Link:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GlassPalette.TextSecondary
                    )
                    when {
                        probeState.isProbing -> Text(
                            text = "Checking server...",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.ElectricCyan
                        )
                        probeState.supportsResume == true -> Text(
                            text = "Resume: Yes",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.EmeraldSuccess
                        )
                        probeState.supportsResume == false -> Text(
                            text = "Resume: N/A (1 Ch)",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.AmberWarning
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (linkText.isEmpty()) {
                                Text("Download link (MP4, MKV, ISO, ZIP, YouTube...)", fontSize = 12.sp, color = GlassPalette.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            BasicTextField(
                                value = linkText,
                                onValueChange = { next ->
                                    linkText = next
                                    if (probeState.isConnected || probeState.errorMessage != null) {
                                        onInvalidate(next, refererText)
                                    }
                                },
                                maxLines = 3,
                                textStyle = TextStyle(color = GlassPalette.TextPrimary, fontSize = 12.sp),
                                cursorBrush = SolidColor(GlassPalette.ElectricCyan),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (probeState.isProbing) {
                            Spacer(modifier = Modifier.width(6.dp))
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = GlassPalette.ElectricCyan
                            )
                        } else if (linkText.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Clear Link",
                                tint = GlassPalette.TextSecondary,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable {
                                        linkText = ""
                                        onInvalidate("", refererText)
                                    }
                            )
                        }
                    }
                }
            }

            // Optional Referrer Page Link
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Download/Referrer page link",
                    fontSize = 11.sp,
                    color = GlassPalette.TextSecondary
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(11.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    if (refererText.isEmpty()) {
                        Text("leave empty if not sure", fontSize = 11.sp, color = GlassPalette.TextMuted)
                    }
                    BasicTextField(
                        value = refererText,
                        onValueChange = { next ->
                            refererText = next
                            if (probeState.isConnected) {
                                onInvalidate(linkText, next)
                            }
                        },
                        singleLine = true,
                        textStyle = TextStyle(color = GlassPalette.TextPrimary, fontSize = 11.sp),
                        cursorBrush = SolidColor(GlassPalette.ElectricCyan),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Save As: File Name + Extension Split Row
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Save as:",
                    fontSize = 11.sp,
                    color = GlassPalette.TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(11.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        if (fileNameText.isEmpty()) {
                            Text("File name", fontSize = 12.sp, color = GlassPalette.TextMuted)
                        }
                        BasicTextField(
                            value = fileNameText,
                            onValueChange = { fileNameText = it },
                            singleLine = true,
                            textStyle = TextStyle(color = GlassPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            cursorBrush = SolidColor(GlassPalette.ElectricCyan),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(74.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(11.dp))
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (extText.isEmpty()) {
                            Text("Ext", fontSize = 12.sp, color = GlassPalette.TextMuted)
                        }
                        BasicTextField(
                            value = extText,
                            onValueChange = { extText = it.lowercase().take(6) },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = GlassPalette.ElectricCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            ),
                            cursorBrush = SolidColor(GlassPalette.ElectricCyan),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // If Connected URL Was YouTube / Instagram / HLS -> Quality Selector List
            if (probeState.isConnected && probeState.choices.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Select Quality:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.ElectricCyan
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 150.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(
                            items = probeState.choices,
                            key = { idx, c -> "${idx}_${c.id}" }
                        ) { _, choice ->
                            val isChosen = selectedChoice?.id == choice.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isChosen) GlassPalette.ElectricCyan.copy(alpha = 0.16f)
                                        else Color.White.copy(alpha = 0.04f)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isChosen) GlassPalette.ElectricCyan else Color.White.copy(alpha = 0.10f),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        selectedChoice = choice
                                        if (choice.extension.isNotBlank()) extText = choice.extension
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${choice.label} • ${choice.resolutionText.ifBlank { choice.containerLabel }}",
                                    fontSize = 11.sp,
                                    fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                                    color = GlassPalette.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = choice.sizeLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isChosen) GlassPalette.ElectricCyan else GlassPalette.TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Size + Phone Free Storage + Save To Summary Box
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Size:", fontSize = 11.sp, color = GlassPalette.TextSecondary)
                    Text(sizeDisplayText, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = GlassPalette.TextPrimary)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Storage:", fontSize = 11.sp, color = GlassPalette.TextSecondary)
                    Text(storageFreeLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFFBBF24))
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Save & Speed:", fontSize = 11.sp, color = GlassPalette.TextSecondary)
                    Text(
                        text = "${AppConstants.DOWNLOAD_FOLDER_NAME} • $channelSummaryLabel",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GlassPalette.ElectricCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            probeState.errorMessage?.let { err ->
                Text(
                    text = err,
                    fontSize = 11.sp,
                    color = GlassPalette.CoralAccent,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Only 2 Essential Checkboxes (No Proxy / Hidden File / Advance Clutter)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { wifiOnlyChecked = !wifiOnlyChecked }
                ) {
                    Checkbox(
                        checked = wifiOnlyChecked,
                        onCheckedChange = { wifiOnlyChecked = it },
                        colors = CheckboxDefaults.colors(checkedColor = GlassPalette.ElectricCyan, checkmarkColor = GlassPalette.DeepMidnight),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Wi-Fi only", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = GlassPalette.AmberWarning)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { autoRetryChecked = !autoRetryChecked }
                ) {
                    Checkbox(
                        checked = autoRetryChecked,
                        onCheckedChange = { autoRetryChecked = it },
                        colors = CheckboxDefaults.colors(checkedColor = GlassPalette.ElectricCyan, checkmarkColor = GlassPalette.DeepMidnight),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Auto Retry", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = GlassPalette.TextPrimary)
                }
            }

            // Bottom Actions: ADD | CANCEL | CONNECT -> START
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(11.dp))
                        .clickable(enabled = linkText.isNotBlank() && !probeState.isProbing) {
                            onSubmit(
                                linkText,
                                refererText,
                                fileNameText,
                                extText,
                                probeState.mimeType,
                                effectiveSizeBytes,
                                probeState.supportsResume ?: true,
                                wifiOnlyChecked,
                                selectedChoice,
                                false
                            )
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "ADD",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (linkText.isNotBlank() && !probeState.isProbing) GlassPalette.TextPrimary else GlassPalette.TextMuted
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "CANCEL",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.TextSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            when {
                                probeState.isProbing -> Brush.horizontalGradient(
                                    listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.10f))
                                )
                                probeState.isConnected -> Brush.horizontalGradient(
                                    listOf(GlassPalette.EmeraldSuccess, GlassPalette.ElectricCyan)
                                )
                                else -> Brush.horizontalGradient(
                                    listOf(GlassPalette.ElectricCyan, GlassPalette.AzureBlue)
                                )
                            }
                        )
                        .clickable(enabled = !probeState.isProbing && linkText.isNotBlank()) {
                            if (!probeState.isConnected) {
                                onConnect(linkText, refererText)
                            } else {
                                onSubmit(
                                    linkText,
                                    refererText,
                                    fileNameText,
                                    extText,
                                    probeState.mimeType,
                                    effectiveSizeBytes,
                                    probeState.supportsResume ?: true,
                                    wifiOnlyChecked,
                                    selectedChoice,
                                    true
                                )
                            }
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            probeState.isProbing -> "CONNECTING..."
                            probeState.isConnected -> "START"
                            else -> "CONNECT"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (probeState.isProbing) GlassPalette.TextSecondary else GlassPalette.DeepMidnight
                    )
                }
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
