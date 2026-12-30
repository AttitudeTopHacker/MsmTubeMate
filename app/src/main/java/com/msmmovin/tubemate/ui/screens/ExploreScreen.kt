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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.data.model.SavedSite
import com.msmmovin.tubemate.data.model.SearchResultItem
import com.msmmovin.tubemate.ui.components.GlassAccentButton
import com.msmmovin.tubemate.ui.components.GlassCard
import com.msmmovin.tubemate.ui.components.GlassChip
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils

@Composable
fun ExploreScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    clipboardUrl: String?,
    onDismissClipboard: () -> Unit,
    onSubmitQueryOrUrl: (String) -> Unit,
    onExtractUrl: (String) -> Unit,
    searchResults: List<SearchResultItem>,
    isSearching: Boolean,
    searchError: String?,
    searchHistory: List<String>,
    onClearHistory: () -> Unit,
    savedSites: List<SavedSite>,
    onAddCustomSite: (String, String) -> Unit,
    onRemoveCustomSite: (String) -> Unit,
    onOpenStatusSaver: () -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current
    var activeChip by remember { mutableStateOf("Discover") }
    var showAddSiteDialog by remember { mutableStateOf(false) }

    val chips = listOf("Discover", "Trending", "Music Mixes", "Sites")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // App Brand Header + ORG: msm.movin 2022
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = AppConstants.APP_NAME,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = GlassPalette.TextPrimary,
                        letterSpacing = (-0.5).sp
                    )
                    Text(
                        text = AppConstants.ORG_COPYRIGHT,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GlassPalette.ElectricCyan
                    )
                }

                GlassCard(
                    onClick = onOpenStatusSaver,
                    cornerRadius = 14.dp,
                    borderAccent = GlassPalette.EmeraldSuccess,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(GlassPalette.EmeraldSuccess)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "WA Status",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.TextPrimary
                        )
                    }
                }
            }
        }

        // Clipboard Auto-Detect Glass Banner
        item {
            AnimatedVisibility(visible = !clipboardUrl.isNullOrBlank()) {
                clipboardUrl?.let { link ->
                    GlassCard(
                        cornerRadius = 16.dp,
                        fillAlpha = 0.14f,
                        borderAccent = GlassPalette.ElectricCyan,
                        onClick = { onExtractUrl(link) },
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(GlassPalette.ElectricCyan.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = null,
                                    tint = GlassPalette.ElectricCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Link detected! Tap to Download",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GlassPalette.ElectricCyan
                                )
                                Text(
                                    text = link,
                                    fontSize = 11.sp,
                                    color = GlassPalette.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = onDismissClipboard) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = "Dismiss",
                                    tint = GlassPalette.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top Frosted Glass Search & Paste Bar
        item {
            GlassCard(
                cornerRadius = 18.dp,
                fillAlpha = 0.11f,
                borderAccent = GlassPalette.ElectricCyan.copy(alpha = 0.55f),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (UrlAndFileUtils.isHttpUrl(query)) Icons.Rounded.Link else Icons.Rounded.Search,
                        contentDescription = null,
                        tint = GlassPalette.ElectricCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search YouTube or paste URL (4K, Playlist, Insta, X)...",
                                fontSize = 13.sp,
                                color = GlassPalette.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = GlassPalette.TextPrimary,
                                fontSize = 14.sp
                            ),
                            cursorBrush = SolidColor(GlassPalette.ElectricCyan),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    keyboard?.hide()
                                    if (query.isNotBlank()) onSubmitQueryOrUrl(query)
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Clear",
                                tint = GlassPalette.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    GlassAccentButton(
                        onClick = {
                            keyboard?.hide()
                            if (query.isNotBlank()) onSubmitQueryOrUrl(query)
                        },
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (UrlAndFileUtils.isHttpUrl(query)) "Parse" else "Go",
                            color = GlassPalette.DeepMidnight,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Sub-Navigation Glass Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                chips.forEach { chip ->
                    GlassChip(
                        label = chip,
                        selected = activeChip == chip,
                        onClick = {
                            activeChip = chip
                            when (chip) {
                                "Trending" -> onSubmitQueryOrUrl("trending music videos 2026")
                                "Music Mixes" -> onSubmitQueryOrUrl("lofi chill music mix playlist")
                            }
                        }
                    )
                }
            }
        }

        // Search History Chips
        if (searchHistory.isNotEmpty() && activeChip != "Sites") {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent Searches",
                            fontSize = 12.sp,
                            color = GlassPalette.TextSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onClearHistory)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Clear",
                                tint = GlassPalette.TextMuted,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Clear", fontSize = 11.sp, color = GlassPalette.TextMuted)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        searchHistory.forEach { hist ->
                            GlassChip(
                                label = hist,
                                selected = false,
                                onClick = {
                                    onQueryChange(hist)
                                    onSubmitQueryOrUrl(hist)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Quick Platforms & Saved Sites
        if (activeChip == "Discover" || activeChip == "Sites") {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Supported Platforms & Saved Sites",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.TextPrimary
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(GlassPalette.ElectricCyan.copy(alpha = 0.16f))
                                .clickable { showAddSiteDialog = true }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = GlassPalette.ElectricCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Add Site",
                                fontSize = 11.sp,
                                color = GlassPalette.ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    savedSites.chunked(3).forEach { rowSites ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowSites.forEach { site ->
                                GlassCard(
                                    modifier = Modifier.weight(1f),
                                    cornerRadius = 14.dp,
                                    fillAlpha = 0.09f,
                                    borderAccent = Color(site.accentHex).copy(alpha = 0.55f),
                                    onClick = {
                                        onQueryChange(site.url)
                                    },
                                    contentPadding = PaddingValues(10.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color(site.accentHex).copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = site.name.take(2).uppercase(),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(site.accentHex)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = site.name,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = GlassPalette.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (site.isCustom) {
                                            Text(
                                                text = "Remove",
                                                fontSize = 9.sp,
                                                color = GlassPalette.CoralAccent,
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .clickable { onRemoveCustomSite(site.id) }
                                            )
                                        }
                                    }
                                }
                            }
                            repeat(3 - rowSites.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Loading / Error Banner for Search
        if (isSearching) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            color = GlassPalette.ElectricCyan,
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Searching via on-device yt-dlp engine...",
                            fontSize = 13.sp,
                            color = GlassPalette.TextPrimary
                        )
                    }
                }
            }
        } else if (!searchError.isNullOrBlank()) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 16.dp,
                    borderAccent = GlassPalette.CoralAccent
                ) {
                    Text(
                        text = searchError,
                        fontSize = 12.sp,
                        color = GlassPalette.CoralAccent
                    )
                }
            }
        }

        // Search Results
        if (searchResults.isNotEmpty() && activeChip != "Sites") {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Whatshot,
                        contentDescription = null,
                        tint = GlassPalette.ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Results (${searchResults.size})",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.TextPrimary
                    )
                }
            }

            items(searchResults, key = { it.id }) { video ->
                SearchResultCard(
                    item = video,
                    onDownloadClick = { onExtractUrl(video.webpageUrl) }
                )
            }
        }

        // Interactive How-To Guide when no search results are displayed
        if (searchResults.isEmpty() && !isSearching) {
            item {
                HowToShareDownloadGuideCard()
            }
        }
    }

    if (showAddSiteDialog) {
        AddCustomSiteDialog(
            onDismiss = { showAddSiteDialog = false },
            onSave = { name, url ->
                onAddCustomSite(name, url)
                showAddSiteDialog = false
            }
        )
    }
}

@Composable
private fun SearchResultCard(
    item: SearchResultItem,
    onDownloadClick: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        onClick = onDownloadClick,
        contentPadding = PaddingValues(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 128.dp, height = 76.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f))
            ) {
                if (item.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.thumbnailUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                }
                if (item.durationSeconds > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = UrlAndFileUtils.formatDuration(item.durationSeconds),
                            fontSize = 10.sp,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GlassPalette.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = buildString {
                        append(item.uploader)
                        val views = UrlAndFileUtils.formatViews(item.viewCount)
                        if (views.isNotBlank()) append(" • $views")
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
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(GlassPalette.ElectricCyan, GlassPalette.AzureBlue)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Download",
                    tint = GlassPalette.DeepMidnight,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun HowToShareDownloadGuideCard() {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        fillAlpha = 0.08f,
        borderAccent = GlassPalette.AzureBlue.copy(alpha = 0.45f)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = GlassPalette.ElectricCyan,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "How to Download from External Apps",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlassPalette.TextPrimary
                )
            }

            GuideStepRow("1", "Open YouTube, Instagram, X, or Facebook and tap Share.")
            GuideStepRow("2", "Choose More -> ${AppConstants.APP_NAME} from the Android sheet.")
            GuideStepRow("3", "A bottom popup opens immediately — pick 4K/1080p/720p, MP3, or whole Playlist!")
        }
    }
}

@Composable
private fun GuideStepRow(step: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(GlassPalette.ElectricCyan.copy(alpha = 0.2f))
                .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = GlassPalette.ElectricCyan
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            fontSize = 12.sp,
            color = GlassPalette.TextSecondary
        )
    }
}

@Composable
private fun AddCustomSiteDialog(
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GlassPalette.ModalSurface,
        title = {
            Text("Add Quick Site", color = GlassPalette.TextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Site Name (e.g. Vimeo)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL (e.g. https://vimeo.com)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isNotBlank() && url.isNotBlank()) onSave(name, url)
                }
            ) {
                Text("Save", color = GlassPalette.ElectricCyan, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = GlassPalette.TextSecondary)
            }
        }
    )
}
