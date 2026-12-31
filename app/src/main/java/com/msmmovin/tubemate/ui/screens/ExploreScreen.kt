package com.msmmovin.tubemate.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.data.model.SearchResultItem
import com.msmmovin.tubemate.ui.components.GlassAccentButton
import com.msmmovin.tubemate.ui.components.GlassCard
import com.msmmovin.tubemate.ui.components.GlassChip
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils
import java.net.URLEncoder

@Composable
fun ExploreScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    clipboardUrl: String?,
    onDismissClipboard: () -> Unit,
    onSubmitQueryOrUrl: (String) -> Unit,
    onExtractUrl: (String, Boolean) -> Unit,
    searchResults: List<SearchResultItem>,
    isSearching: Boolean,
    searchError: String?,
    searchHistory: List<String>,
    onClearHistory: () -> Unit,
    onOpenStatusSaver: () -> Unit
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current

    // Default to Interactive YouTube Live Interface so user can browse & download videos/playlists directly!
    var useYouTubeBrowser by remember { mutableStateOf(true) }
    var pendingWebViewUrl by remember { mutableStateOf<String?>(null) }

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
            Toast.makeText(context, "Pasted text — tap Search to search YouTube", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Compact Top Brand + Search / Paste URL Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = AppConstants.APP_NAME,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = GlassPalette.TextPrimary,
                        letterSpacing = (-0.4).sp
                    )
                    Text(
                        text = AppConstants.ORG_COPYRIGHT,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GlassPalette.ElectricCyan
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassChip(
                        label = "YouTube Live",
                        selected = useYouTubeBrowser,
                        onClick = { useYouTubeBrowser = true }
                    )
                    GlassChip(
                        label = "Quick Search",
                        selected = !useYouTubeBrowser,
                        onClick = { useYouTubeBrowser = false }
                    )
                }
            }

            // Paste Link & Search Box
            GlassCard(
                cornerRadius = 16.dp,
                fillAlpha = 0.11f,
                borderAccent = GlassPalette.ElectricCyan.copy(alpha = 0.55f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (queryContainsUrl != null) Icons.Rounded.Link else Icons.Rounded.Search,
                        contentDescription = null,
                        tint = GlassPalette.ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Paste YouTube link or search video...",
                                fontSize = 12.sp,
                                color = GlassPalette.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { next ->
                                onQueryChange(next)
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = GlassPalette.TextPrimary,
                                fontSize = 13.sp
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
                                        if (useYouTubeBrowser) {
                                            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
                                            pendingWebViewUrl = "https://m.youtube.com/results?search_query=$encoded"
                                        } else {
                                            onSubmitQueryOrUrl(query)
                                        }
                                    }
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Clear",
                                tint = GlassPalette.TextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    // 1-Tap Clipboard Paste Button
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
                                if (useYouTubeBrowser) {
                                    val encoded = URLEncoder.encode(query.trim(), "UTF-8")
                                    pendingWebViewUrl = "https://m.youtube.com/results?search_query=$encoded"
                                } else {
                                    onSubmitQueryOrUrl(query)
                                }
                            } else {
                                handlePasteFromClipboard()
                            }
                        },
                        cornerRadius = 11.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = if (queryContainsUrl != null) "Formats" else "Go",
                            color = GlassPalette.DeepMidnight,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Instant Download Pill when User Pasted a URL into the Search Input
            AnimatedVisibility(visible = queryContainsUrl != null) {
                queryContainsUrl?.let { pastedLink ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(GlassPalette.ElectricCyan.copy(alpha = 0.16f))
                            .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                            .clickable { onExtractUrl(pastedLink, false) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = GlassPalette.ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "YouTube Link Ready — Tap for Video & MP3 Formats",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.ElectricCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Auto-Detected Clipboard Banner (when different from query)
            AnimatedVisibility(visible = !clipboardUrl.isNullOrBlank() && clipboardUrl != queryContainsUrl) {
                clipboardUrl?.let { link ->
                    GlassCard(
                        cornerRadius = 14.dp,
                        fillAlpha = 0.14f,
                        borderAccent = GlassPalette.ElectricCyan,
                        onClick = { onExtractUrl(link, false) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                tint = GlassPalette.ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Copied Link Detected — Tap for Video / MP3",
                                    fontSize = 12.sp,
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
                            IconButton(
                                onClick = onDismissClipboard,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = "Dismiss",
                                    tint = GlassPalette.TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (useYouTubeBrowser) {
            YouTubeBrowserView(
                targetUrlToLoad = pendingWebViewUrl,
                onTargetUrlConsumed = { pendingWebViewUrl = null },
                onExtractVideoOrPlaylist = onExtractUrl,
                modifier = Modifier.weight(1f)
            )
        } else {
            QuickSearchAndGuideContent(
                query = query,
                onQueryChange = onQueryChange,
                onSubmitQueryOrUrl = onSubmitQueryOrUrl,
                onExtractUrl = onExtractUrl,
                searchResults = searchResults,
                isSearching = isSearching,
                searchError = searchError,
                searchHistory = searchHistory,
                onClearHistory = onClearHistory,
                onOpenYouTubeBrowser = { useYouTubeBrowser = true },
                onOpenStatusSaver = onOpenStatusSaver,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun QuickSearchAndGuideContent(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmitQueryOrUrl: (String) -> Unit,
    onExtractUrl: (String, Boolean) -> Unit,
    searchResults: List<SearchResultItem>,
    isSearching: Boolean,
    searchError: String?,
    searchHistory: List<String>,
    onClearHistory: () -> Unit,
    onOpenYouTubeBrowser: () -> Unit,
    onOpenStatusSaver: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (searchHistory.isNotEmpty()) {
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

        // Quick Shortcut Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassCard(
                    modifier = Modifier.weight(1f),
                    cornerRadius = 16.dp,
                    borderAccent = GlassPalette.CoralAccent.copy(alpha = 0.6f),
                    onClick = onOpenYouTubeBrowser,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircle,
                            contentDescription = null,
                            tint = GlassPalette.CoralAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "YouTube Browser",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.TextPrimary
                        )
                    }
                }
                GlassCard(
                    modifier = Modifier.weight(1f),
                    cornerRadius = 16.dp,
                    borderAccent = GlassPalette.EmeraldSuccess.copy(alpha = 0.6f),
                    onClick = onOpenStatusSaver,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(GlassPalette.EmeraldSuccess)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "WA Status Saver",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.TextPrimary
                        )
                    }
                }
            }
        }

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
                            text = "Searching YouTube...",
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
                    Text(text = searchError, fontSize = 12.sp, color = GlassPalette.CoralAccent)
                }
            }
        }

        if (searchResults.isNotEmpty()) {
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
                        text = "YouTube Results (${searchResults.size})",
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
        } else if (!isSearching) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 20.dp,
                    borderAccent = GlassPalette.AzureBlue.copy(alpha = 0.45f)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = GlassPalette.ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "3 Ways to Download YouTube Videos & MP3",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.TextPrimary
                            )
                        }
                        Text(
                            text = "1. Open YouTube Live tab above, play any video/playlist & tap Download.\n" +
                                "2. Copy any YouTube video/Shorts/Playlist link & tap Paste icon.\n" +
                                "3. In official YouTube app tap Share -> ${AppConstants.APP_NAME} to open the bottom format sheet!",
                            fontSize = 12.sp,
                            color = GlassPalette.TextSecondary
                        )
                    }
                }
            }
        }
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
                    .size(width = 124.dp, height = 72.dp)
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
