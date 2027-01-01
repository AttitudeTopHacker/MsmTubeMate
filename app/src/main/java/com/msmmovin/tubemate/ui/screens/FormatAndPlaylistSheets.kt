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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.msmmovin.tubemate.data.model.DownloadSettings
import com.msmmovin.tubemate.data.model.MediaCategory
import com.msmmovin.tubemate.data.model.MediaExtractionResult
import com.msmmovin.tubemate.data.model.MediaFormatOption
import com.msmmovin.tubemate.data.model.PlaylistEntryItem
import com.msmmovin.tubemate.engine.YouTubeInnerTubeExtractor
import com.msmmovin.tubemate.ui.components.GlassAccentButton
import com.msmmovin.tubemate.ui.components.GlassCard
import com.msmmovin.tubemate.ui.components.GlassChip
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatSelectionBottomSheet(
    extraction: MediaExtractionResult,
    downloadSettings: DownloadSettings = DownloadSettings(),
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
            downloadSettings = downloadSettings,
            onSelectFormat = onSelectFormat,
            onSwitchToPlaylist = onSwitchToPlaylist,
            onDismiss = onDismiss
        )
    }
}

private fun resolvePreferredSingleFormat(
    extraction: MediaExtractionResult,
    settings: DownloadSettings
): MediaFormatOption? {
    val vPref = settings.defaultVideoQuality
    if (vPref != "ASK" && extraction.videoFormats.isNotEmpty()) {
        val targetBucket = YouTubeInnerTubeExtractor.parseResolutionBucket(vPref)
        if (targetBucket != null) {
            val sorted = extraction.videoFormats.sortedBy {
                YouTubeInnerTubeExtractor.parseResolutionBucket(it.label) ?: 0
            }
            return sorted.firstOrNull { YouTubeInnerTubeExtractor.parseResolutionBucket(it.label) == targetBucket }
                ?: sorted.lastOrNull { (YouTubeInnerTubeExtractor.parseResolutionBucket(it.label) ?: 0) < targetBucket }
                ?: sorted.firstOrNull()
        }
    }
    val aPref = settings.defaultAudioFormat
    if (aPref != "ASK" && extraction.audioFormats.isNotEmpty()) {
        return when (aPref) {
            "m4a_128" -> extraction.audioFormats.firstOrNull { it.extension.equals("m4a", ignoreCase = true) }
            "mp3_320" -> extraction.audioFormats.firstOrNull { "320" in it.label || it.audioQualityArg == "320K" }
            "mp3_160" -> extraction.audioFormats.firstOrNull { "160" in it.label || it.audioQualityArg == "160K" }
            "mp3_128" -> extraction.audioFormats.firstOrNull { "128" in it.label && it.extension.equals("mp3", ignoreCase = true) }
            else -> null
        } ?: extraction.audioFormats.firstOrNull()
    }
    return null
}

private fun resolvePreferredPlaylistPreset(
    presets: List<MediaFormatOption>,
    settings: DownloadSettings
): MediaFormatOption? {
    val vPref = settings.defaultVideoQuality
    if (vPref != "ASK") {
        val expectedId = when (vPref) {
            "360p" -> "pl_360"
            "480p" -> "pl_480"
            "720p" -> "pl_720"
            "1080p" -> "pl_1080"
            "1440p" -> "pl_1440"
            "2160p" -> "pl_2160"
            else -> ""
        }
        if (expectedId.isNotBlank()) {
            presets.firstOrNull { it.id == expectedId }?.let { return it }
        }
    }
    val aPref = settings.defaultAudioFormat
    if (aPref != "ASK") {
        val matched = when (aPref) {
            "m4a_128" -> presets.firstOrNull { it.category == MediaCategory.AUDIO && it.extension.equals("m4a", ignoreCase = true) }
            "mp3_320" -> presets.firstOrNull { it.category == MediaCategory.AUDIO && ("320" in it.label || it.audioQualityArg == "320K") }
            "mp3_160" -> presets.firstOrNull { it.category == MediaCategory.AUDIO && ("160" in it.label || it.audioQualityArg == "160K") }
            "mp3_128" -> presets.firstOrNull { it.category == MediaCategory.AUDIO && "128" in it.label && it.extension.equals("mp3", ignoreCase = true) }
            else -> null
        }
        if (matched != null) return matched
    }
    return presets.firstOrNull { it.id == "pl_1080" }
        ?: presets.firstOrNull { it.id == "pl_720" }
        ?: presets.firstOrNull()
}

@Composable
fun FormatPickerContent(
    extraction: MediaExtractionResult,
    downloadSettings: DownloadSettings = DownloadSettings(),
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
    val preferredDefault = remember(extraction, downloadSettings) {
        resolvePreferredSingleFormat(extraction, downloadSettings)
    }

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

        // Optional 1-Tap Default Preference Quick Button
        preferredDefault?.let { pref ->
            Spacer(modifier = Modifier.height(10.dp))
            GlassAccentButton(
                onClick = { onSelectFormat(pref) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = GlassPalette.DeepMidnight,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Quick Download Default: ${pref.label}",
                    color = GlassPalette.DeepMidnight,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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

        FormatGridRows(formats = primaryAudio, preferredId = preferredDefault?.id, onSelectFormat = onSelectFormat)
        AnimatedVisibility(visible = showMoreAudio) {
            Column {
                Spacer(modifier = Modifier.height(8.dp))
                FormatGridRows(formats = moreAudio, preferredId = preferredDefault?.id, onSelectFormat = onSelectFormat)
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
                    text = "Video Formats (Real Stream Formats)",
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

        FormatGridRows(formats = primaryVideo, preferredId = preferredDefault?.id, onSelectFormat = onSelectFormat)
        AnimatedVisibility(visible = showMoreVideo) {
            Column {
                Spacer(modifier = Modifier.height(8.dp))
                FormatGridRows(formats = moreVideo, preferredId = preferredDefault?.id, onSelectFormat = onSelectFormat)
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
    }
}

@Composable
private fun FormatGridRows(
    formats: List<MediaFormatOption>,
    preferredId: String? = null,
    onSelectFormat: (MediaFormatOption) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        formats.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { option ->
                    val isDefault = option.id == preferredId
                    GlassCard(
                        modifier = Modifier.weight(1f),
                        cornerRadius = 14.dp,
                        fillAlpha = if (isDefault) 0.16f else 0.09f,
                        borderAccent = if (isDefault) GlassPalette.ElectricCyan else null,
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
    downloadSettings: DownloadSettings = DownloadSettings(),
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
            downloadSettings = downloadSettings,
            onDownloadSelected = onDownloadSelected,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun PlaylistPickerContent(
    extraction: MediaExtractionResult,
    downloadSettings: DownloadSettings = DownloadSettings(),
    onDownloadSelected: (List<PlaylistEntryItem>, MediaFormatOption) -> Unit,
    onDismiss: () -> Unit
) {
    val totalCount = extraction.playlistEntries.size
    val selectedState = remember(extraction) {
        mutableStateMapOf<Int, Boolean>().apply {
            extraction.playlistEntries.forEach { put(it.index, true) }
        }
    }
    val presets = remember(extraction) {
        (extraction.videoFormats.filter { it.isPrimary } + extraction.audioFormats.filter { it.isPrimary })
            .distinctBy { it.id }
    }
    var selectedPreset by remember(presets, downloadSettings) {
        mutableStateOf(
            resolvePreferredPlaylistPreset(presets, downloadSettings)
                ?: extraction.videoFormats.first()
        )
    }
    var filterQuery by remember(extraction) { mutableStateOf("") }
    var rangeFromText by remember(extraction) { mutableStateOf("1") }
    var rangeToText by remember(extraction) { mutableStateOf(totalCount.toString()) }

    val filteredEntries = remember(extraction.playlistEntries, filterQuery) {
        val q = filterQuery.trim().lowercase()
        if (q.isEmpty()) {
            extraction.playlistEntries
        } else {
            extraction.playlistEntries.filter {
                it.title.lowercase().contains(q) || it.index.toString().contains(q)
            }
        }
    }

    val selectedItems = extraction.playlistEntries.filter { selectedState[it.index] == true }
    val allSelected = selectedItems.size == totalCount && totalCount > 0

    fun applySelectionRange(fromIdx: Int, toIdx: Int) {
        val lo = minOf(fromIdx, toIdx).coerceIn(1, maxOf(1, totalCount))
        val hi = maxOf(fromIdx, toIdx).coerceIn(1, maxOf(1, totalCount))
        rangeFromText = lo.toString()
        rangeToText = hi.toString()
        extraction.playlistEntries.forEach { entry ->
            selectedState[entry.index] = entry.index in lo..hi
        }
    }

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
                        text = "$totalCount tracks • Strict series queue (#1 -> #$totalCount)",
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
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = if (selectedPreset.category == MediaCategory.VIDEO) {
                "Downloads ${selectedPreset.label} per video (uses top available quality if lower)"
            } else {
                "Extracts ${selectedPreset.label} audio for each selected track"
            },
            fontSize = 11.sp,
            color = GlassPalette.ElectricCyan.copy(alpha = 0.85f)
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

        // Large playlist helpers: Quick Range Selector (for 50..1000+ playlists) & Search Filter
        if (totalCount > 15) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassChip(
                    label = "All ($totalCount)",
                    selected = allSelected,
                    onClick = { applySelectionRange(1, totalCount) }
                )
                listOf(100, 250, 500, 1000).forEach { cap ->
                    if (totalCount > cap) {
                        GlassChip(
                            label = "1–$cap",
                            selected = selectedItems.size == cap &&
                                selectedItems.firstOrNull()?.index == 1 &&
                                selectedItems.lastOrNull()?.index == cap,
                            onClick = { applySelectionRange(1, cap) }
                        )
                    }
                }
                GlassChip(
                    label = "Clear All",
                    selected = selectedItems.isEmpty(),
                    onClick = {
                        extraction.playlistEntries.forEach { selectedState[it.index] = false }
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("From #", fontSize = 11.sp, color = GlassPalette.TextMuted)
                    Spacer(modifier = Modifier.width(4.dp))
                    BasicTextField(
                        value = rangeFromText,
                        onValueChange = { v -> rangeFromText = v.filter { it.isDigit() }.take(4) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = TextStyle(color = GlassPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(GlassPalette.ElectricCyan),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("To #", fontSize = 11.sp, color = GlassPalette.TextMuted)
                    Spacer(modifier = Modifier.width(4.dp))
                    BasicTextField(
                        value = rangeToText,
                        onValueChange = { v -> rangeToText = v.filter { it.isDigit() }.take(4) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = TextStyle(color = GlassPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(GlassPalette.ElectricCyan),
                        modifier = Modifier.weight(1f)
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(GlassPalette.ElectricCyan.copy(alpha = 0.2f))
                        .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .clickable {
                            val from = rangeFromText.toIntOrNull() ?: 1
                            val to = rangeToText.toIntOrNull() ?: totalCount
                            applySelectionRange(from, to)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("Range", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = GlassPalette.ElectricCyan)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = GlassPalette.TextMuted,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (filterQuery.isEmpty()) {
                        Text(
                            text = "Filter playlist by # or title...",
                            fontSize = 11.sp,
                            color = GlassPalette.TextMuted
                        )
                    }
                    BasicTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = GlassPalette.TextPrimary, fontSize = 12.sp),
                        cursorBrush = SolidColor(GlassPalette.ElectricCyan),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (filterQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = "Clear",
                        tint = GlassPalette.TextSecondary,
                        modifier = Modifier
                            .size(15.dp)
                            .clickable { filterQuery = "" }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .clickable {
                    val next = !allSelected
                    extraction.playlistEntries.forEach { selectedState[it.index] = next }
                }
                .padding(horizontal = 10.dp, vertical = 4.dp),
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
                text = "Select All (${selectedItems.size}/$totalCount)",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = GlassPalette.TextPrimary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 240.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(filteredEntries, key = { it.index }) { entry ->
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
                            text = "#${entry.index}  ${entry.title}",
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
                text = "Queue ${selectedItems.size} Tracks in Series • ${selectedPreset.label}",
                color = GlassPalette.DeepMidnight,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}
