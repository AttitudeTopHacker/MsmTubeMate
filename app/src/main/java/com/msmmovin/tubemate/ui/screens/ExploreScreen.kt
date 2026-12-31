package com.msmmovin.tubemate.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.platform.LocalContext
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
import com.msmmovin.tubemate.ui.components.PRESET_SITE_ICONS
import com.msmmovin.tubemate.ui.components.PlatformLogoBadge
import com.msmmovin.tubemate.ui.components.PresetGeneratedIcon
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils

@Composable
fun ExploreScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    clipboardUrl: String?,
    onDismissClipboard: () -> Unit,
    onSubmitQueryOrUrl: (String) -> Unit,
    onExtractUrl: (String, Boolean) -> Unit,
    searchResults: List<SearchResultItem>,
    isSearching: Boolean,
    searchError: String?,
    searchHistory: List<String>,
    onClearHistory: () -> Unit,
    savedSites: List<SavedSite>,
    onOpenSiteBrowser: (SavedSite) -> Unit,
    onAddCustomSite: (String, String, String, Uri?) -> Unit,
    onRemoveCustomSite: (String) -> Unit,
    onOpenStatusSaver: () -> Unit
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    var activeChip by remember { mutableStateOf("Discover") }
    var showAddSiteDialog by remember { mutableStateOf(false) }

    val chips = listOf("Discover", "Trending", "Music Mixes", "Sites")
    val queryContainsUrl = remember(query) { UrlAndFileUtils.extractFirstUrl(query) }

    fun handlePasteFromClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
        val url = UrlAndFileUtils.extractFirstUrl(clipText)
        if (url != null) {
            onQueryChange(url)
            onExtractUrl(url, false)
        } else if (!clipText.isNullOrBlank()) {
            onQueryChange(clipText)
            Toast.makeText(context, "Pasted text — tap Go to search YouTube", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // App Brand Header + ORG: msm.movin 2022 + WA Status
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
                        onClick = { onExtractUrl(link, false) },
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
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (queryContainsUrl != null) Icons.Rounded.Link else Icons.Rounded.Search,
                        contentDescription = null,
                        tint = GlassPalette.ElectricCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search YouTube or paste URL (4K, Playlist, Insta, X)...",
                                fontSize = 12.sp,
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
                                    val detected = UrlAndFileUtils.extractFirstUrl(query)
                                    if (detected != null) {
                                        onExtractUrl(detected, false)
                                    } else if (query.isNotBlank()) {
                                        onSubmitQueryOrUrl(query)
                                    }
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                onClearSearch()
                            },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Clear",
                                tint = GlassPalette.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Dedicated 1-Tap Paste Button (only pastes when user explicitly taps Paste!)
                    IconButton(
                        onClick = { handlePasteFromClipboard() },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = "Paste Link",
                            tint = GlassPalette.ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))
                    GlassAccentButton(
                        onClick = {
                            keyboard?.hide()
                            val detected = UrlAndFileUtils.extractFirstUrl(query)
                            if (detected != null) {
                                onExtractUrl(detected, false)
                            } else if (query.isNotBlank()) {
                                onSubmitQueryOrUrl(query)
                            } else {
                                Toast.makeText(
                                    context,
                                    "Enter video name or tap Paste icon",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (queryContainsUrl != null) "Formats" else "Go",
                            color = GlassPalette.DeepMidnight,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Instant Download Pill when User Pasted a URL into Input
        queryContainsUrl?.let { pastedLink ->
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(GlassPalette.ElectricCyan.copy(alpha = 0.16f))
                        .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                        .clickable { onExtractUrl(pastedLink, false) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = GlassPalette.ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Link Ready — Tap for Video & MP3 Formats",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.ElectricCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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

        // Quick Platforms & Saved Sites (Real Brand Logos + Custom PNG Support!)
        if (activeChip == "Discover" || activeChip == "Sites") {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Supported Platforms & Saved Sites",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.TextPrimary
                            )
                            Text(
                                text = "Tap any platform icon to open in new window",
                                fontSize = 11.sp,
                                color = GlassPalette.TextMuted
                            )
                        }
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
                                val siteColor = Color(site.accentHex)
                                val isYt = site.id == "yt" || "youtube" == site.name.lowercase()
                                GlassCard(
                                    modifier = Modifier.weight(1f),
                                    cornerRadius = 14.dp,
                                    fillAlpha = 0.09f,
                                    borderAccent = siteColor.copy(alpha = 0.50f),
                                    onClick = { onOpenSiteBrowser(site) },
                                    contentPadding = PaddingValues(10.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        PlatformLogoBadge(
                                            site = site,
                                            size = 42.dp
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = site.name,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = GlassPalette.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isYt) {
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                    contentDescription = null,
                                                    tint = siteColor,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                            }
                                        }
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
                    onDownloadClick = { onExtractUrl(video.webpageUrl, false) }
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
            onSave = { name, url, iconKey, customImageUri ->
                onAddCustomSite(name, url, iconKey, customImageUri)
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
                    text = "How to Download Videos & MP3",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlassPalette.TextPrimary
                )
            }

            GuideStepRow("1", "Tap the YouTube icon above to open YouTube in a new window and tap Download.")
            GuideStepRow("2", "Or copy any link and tap the Paste icon on the search bar above.")
            GuideStepRow("3", "Or from YouTube/Insta/X app tap Share -> ${AppConstants.APP_NAME} for bottom format popup!")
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
    onSave: (name: String, url: String, iconKey: String, customImageUri: Uri?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var selectedIconKey by remember { mutableStateOf(PRESET_SITE_ICONS.first().key) }
    var customImageUri by remember { mutableStateOf<Uri?>(null) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { pickedUri ->
        if (pickedUri != null) {
            customImageUri = pickedUri
        }
    }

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

                Text(
                    text = "Choose Icon (5 Default Presets)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GlassPalette.TextSecondary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PRESET_SITE_ICONS.forEach { spec ->
                        val isSelected = customImageUri == null && selectedIconKey == spec.key
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) GlassPalette.ElectricCyan.copy(alpha = 0.16f)
                                    else Color.White.copy(alpha = 0.04f)
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) GlassPalette.ElectricCyan else Color.White.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    customImageUri = null
                                    selectedIconKey = spec.key
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            PresetGeneratedIcon(iconKey = spec.key, size = 34.dp)
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = spec.label,
                                fontSize = 10.sp,
                                color = if (isSelected) GlassPalette.ElectricCyan else GlassPalette.TextSecondary
                            )
                        }
                    }
                }

                // Custom PNG Icon Option
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(GlassPalette.ElectricCyan.copy(alpha = 0.10f))
                        .border(
                            1.dp,
                            if (customImageUri != null) GlassPalette.ElectricCyan else Color.White.copy(alpha = 0.15f),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { imagePickerLauncher.launch("image/*") }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val picked = customImageUri
                    if (picked != null) {
                        AsyncImage(
                            model = picked,
                            contentDescription = "Custom PNG",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Custom PNG Selected (Tap to change)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = GlassPalette.ElectricCyan,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = { customImageUri = null },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Use preset",
                                tint = GlassPalette.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = GlassPalette.ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Or Pick Custom PNG from Phone",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = GlassPalette.TextPrimary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isNotBlank() && url.isNotBlank()) {
                        onSave(name, url, selectedIconKey, customImageUri)
                    }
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
