package com.msmmovin.tubemate.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.msmmovin.tubemate.data.model.MediaExtractionResult
import com.msmmovin.tubemate.data.model.MediaFormatOption
import com.msmmovin.tubemate.data.model.PlaylistEntryItem
import com.msmmovin.tubemate.ui.components.GlassAccentButton
import com.msmmovin.tubemate.ui.components.GlassCard
import com.msmmovin.tubemate.ui.components.GlassChip
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatSelectionBottomSheet(
    extraction: MediaExtractionResult,
    onSelectFormat: (MediaFormatOption) -> Unit,
    onSwitchToPlaylist: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GlassPalette.ModalSurface.copy(alpha = 0.96f),
        dragHandle = null
    ) {
        FormatPickerContent(
            extraction = extraction,
            onSelectFormat = onSelectFormat,
            onSwitchToPlaylist = onSwitchToPlaylist,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun FormatPickerContent(
    extraction: MediaExtractionResult,
    onSelectFormat: (MediaFormatOption) -> Unit,
    onSwitchToPlaylist: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var showMoreAudio by remember { mutableStateOf(false) }
    var showMoreVideo by remember { mutableStateOf(false) }

    val primaryAudio = extraction.audioFormats.filter { it.isPrimary }
    val moreAudio = extraction.audioFormats.filter { !it.isPrimary }
    val primaryVideo = extraction.videoFormats.filter { it.isPrimary }
    val moreVideo = extraction.videoFormats.filter { !it.isPrimary }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        // Header with Thumbnail & Info
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 104.dp, height = 64.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
            ) {
                if (extraction.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = extraction.thumbnailUrl,
                        contentDescription = extraction.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(extraction.platform.badgeHex).copy(alpha = 0.22f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = extraction.platform.displayName,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(extraction.platform.badgeHex)
                        )
                    }
                    if (extraction.durationSeconds > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = UrlAndFileUtils.formatDuration(extraction.durationSeconds),
                            fontSize = 11.sp,
                            color = GlassPalette.TextSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = extraction.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GlassPalette.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (extraction.uploader.isNotBlank()) {
                    Text(
                        text = extraction.uploader,
                        fontSize = 12.sp,
                        color = GlassPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = GlassPalette.TextSecondary
                )
            }
        }

        // Optional Playlist Switch if URL also carried a playlist (&list=...)
        if (!extraction.associatedPlaylistUrl.isNullOrBlank() && onSwitchToPlaylist != null) {
            Spacer(modifier = Modifier.height(10.dp))
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 14.dp,
                fillAlpha = 0.12f,
                borderAccent = GlassPalette.ElectricCyan,
                onClick = { onSwitchToPlaylist(extraction.associatedPlaylistUrl) },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                            contentDescription = null,
                            tint = GlassPalette.ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "This video is inside a Playlist — Download Full Playlist?",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = GlassPalette.ElectricCyan
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
        Spacer(modifier = Modifier.height(14.dp))

        // Music / Audio Section (MP3 / M4A Audio Only)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Audiotrack,
                    contentDescription = null,
                    tint = GlassPalette.ElectricCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Music / Audio Only (MP3 & M4A)",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlassPalette.TextPrimary
                )
            }
            if (moreAudio.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showMoreAudio = !showMoreAudio }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showMoreAudio) "Less" else "More MP3",
                        fontSize = 12.sp,
                        color = GlassPalette.ElectricCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = if (showMoreAudio) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = GlassPalette.ElectricCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        FormatGridRows(formats = primaryAudio, onSelectFormat = onSelectFormat)
        AnimatedVisibility(visible = showMoreAudio) {
            Column {
                Spacer(modifier = Modifier.height(8.dp))
                FormatGridRows(formats = moreAudio, onSelectFormat = onSelectFormat)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Video Formats Section (MP4 with Video + Audio)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    tint = GlassPalette.AzureBlue,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Video Formats (MP4 • Available Qualities)",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlassPalette.TextPrimary
                )
            }
            if (moreVideo.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showMoreVideo = !showMoreVideo }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showMoreVideo) "Less" else "All Res",
                        fontSize = 12.sp,
                        color = GlassPalette.AzureBlue,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = if (showMoreVideo) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = GlassPalette.AzureBlue,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        FormatGridRows(formats = primaryVideo, onSelectFormat = onSelectFormat)
        AnimatedVisibility(visible = showMoreVideo) {
            Column {
                Spacer(modifier = Modifier.height(8.dp))
                FormatGridRows(formats = moreVideo, onSelectFormat = onSelectFormat)
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
    }
}

@Composable
private fun FormatGridRows(
    formats: List<MediaFormatOption>,
    onSelectFormat: (MediaFormatOption) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        formats.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { option ->
                    GlassCard(
                        modifier = Modifier.weight(1f),
                        cornerRadius = 14.dp,
                        fillAlpha = 0.09f,
                        onClick = { onSelectFormat(option) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.label,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GlassPalette.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${option.subtitle} • ${UrlAndFileUtils.formatBytes(option.estimatedSizeBytes)}",
                                    fontSize = 11.sp,
                                    color = GlassPalette.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Download",
                                tint = GlassPalette.ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistBatchBottomSheet(
    extraction: MediaExtractionResult,
    onDownloadSelected: (List<PlaylistEntryItem>, MediaFormatOption) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GlassPalette.ModalSurface.copy(alpha = 0.96f),
        dragHandle = null
    ) {
        PlaylistPickerContent(
            extraction = extraction,
            onDownloadSelected = onDownloadSelected,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun PlaylistPickerContent(
    extraction: MediaExtractionResult,
    onDownloadSelected: (List<PlaylistEntryItem>, MediaFormatOption) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedState = remember(extraction) {
        mutableStateMapOf<Int, Boolean>().apply {
            extraction.playlistEntries.forEach { put(it.index, true) }
        }
    }
    val presets = remember(extraction) {
        (extraction.videoFormats.filter { it.isPrimary } + extraction.audioFormats.filter { it.isPrimary })
            .distinctBy { it.id }
    }
    var selectedPreset by remember(presets) {
        mutableStateOf(presets.firstOrNull() ?: extraction.videoFormats.first())
    }

    val selectedItems = extraction.playlistEntries.filter { selectedState[it.index] == true }
    val allSelected = selectedItems.size == extraction.playlistEntries.size && extraction.playlistEntries.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    contentDescription = null,
                    tint = GlassPalette.ElectricCyan,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = extraction.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${extraction.playlistEntries.size} tracks detected",
                        fontSize = 12.sp,
                        color = GlassPalette.TextSecondary
                    )
                }
            }

            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = GlassPalette.TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Choose Batch Video / Audio Format",
            fontSize = 12.sp,
            color = GlassPalette.TextSecondary,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { fmt ->
                GlassChip(
                    label = fmt.label,
                    selected = selectedPreset.id == fmt.id,
                    onClick = { selectedPreset = fmt }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .clickable {
                    val next = !allSelected
                    extraction.playlistEntries.forEach { selectedState[it.index] = next }
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = allSelected,
                onCheckedChange = { checked ->
                    extraction.playlistEntries.forEach { selectedState[it.index] = checked }
                },
                colors = CheckboxDefaults.colors(
                    checkedColor = GlassPalette.ElectricCyan,
                    checkmarkColor = GlassPalette.DeepMidnight
                )
            )
            Text(
                text = "Select All (${selectedItems.size}/${extraction.playlistEntries.size})",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = GlassPalette.TextPrimary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(extraction.playlistEntries, key = { it.index }) { entry ->
                val checked = selectedState[entry.index] == true
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = if (checked) 0.09f else 0.04f))
                        .clickable { selectedState[entry.index] = !checked }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { selectedState[entry.index] = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = GlassPalette.ElectricCyan,
                            checkmarkColor = GlassPalette.DeepMidnight
                        )
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${entry.index}. ${entry.title}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = GlassPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (entry.durationSeconds > 0) {
                            Text(
                                text = UrlAndFileUtils.formatDuration(entry.durationSeconds),
                                fontSize = 11.sp,
                                color = GlassPalette.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        GlassAccentButton(
            onClick = { onDownloadSelected(selectedItems, selectedPreset) },
            enabled = selectedItems.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                tint = GlassPalette.DeepMidnight,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Download (${selectedItems.size}) • ${selectedPreset.label}",
                color = GlassPalette.DeepMidnight,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}
