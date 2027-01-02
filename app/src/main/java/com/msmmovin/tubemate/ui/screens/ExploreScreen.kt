package com.msmmovin.tubemate.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import com.msmmovin.tubemate.data.model.DownloadSettings
import com.msmmovin.tubemate.data.model.SavedSite
import com.msmmovin.tubemate.data.model.SearchResultItem
import com.msmmovin.tubemate.ui.components.GlassAccentButton
import com.msmmovin.tubemate.ui.components.GlassCard
import com.msmmovin.tubemate.ui.components.GlassChip
import com.msmmovin.tubemate.ui.components.OrgShimmerText
import com.msmmovin.tubemate.ui.components.PRESET_SITE_ICONS
import com.msmmovin.tubemate.ui.components.PlatformLogoBadge
import com.msmmovin.tubemate.ui.components.PresetGeneratedIcon
import com.msmmovin.tubemate.ui.components.PrismPlayDropAppEmblem
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils
import java.util.Locale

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
    onClearResults: () -> Unit = {},
    savedSites: List<SavedSite>,
    downloadSettings: DownloadSettings,
    onOpenSiteBrowser: (SavedSite) -> Unit,
    onAddCustomSite: (String, String, String, Uri?) -> Unit,
    onRemoveCustomSite: (String) -> Unit,
    onOpenStatusSaver: () -> Unit,
    onOpenDownloadSettings: () -> Unit
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    var showAddSiteDialog by remember { mutableStateOf(false) }

    val queryContainsUrl = remember(query) { UrlAndFileUtils.extractFirstUrl(query) }
    var freeStorageText by remember { mutableStateOf("Ready") }
    LaunchedEffect(savedSites.size, downloadSettings.minFreeStorageMb) {
        val freeMb = withContext(Dispatchers.IO) {
            UrlAndFileUtils.getAvailableStorageMb(context)
        }
        freeStorageText = if (freeMb == Long.MAX_VALUE) {
            "Ready"
        } else if (freeMb >= 1024L) {
            String.format(Locale.US, "%.1f GB Free", freeMb / 1024.0)
        } else {
            "$freeMb MB Free"
        }
    }

    val youtubeSite = remember(savedSites) {
        savedSites.firstOrNull { it.id == "yt" || it.name.equals("YouTube", ignoreCase = true) }
            ?: SavedSite("yt", "YouTube", "https://m.youtube.com", 0xFFFF3B5C, false, "yt")
    }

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

    fun handleSubmitSearch() {
        keyboard?.hide()
        val detected = UrlAndFileUtils.extractFirstUrl(query)
        if (detected != null) {
            onExtractUrl(detected, false)
        } else if (query.isNotBlank()) {
            onSubmitQueryOrUrl(query)
        } else {
            Toast.makeText(context, "Enter video name or tap Paste icon", Toast.LENGTH_SHORT).show()
        }
    }

    when (downloadSettings.homeLayoutStyle) {
        "BENTO", "H2" -> BentoGlassExploreLayout(
            query = query,
            queryContainsUrl = queryContainsUrl,
            freeStorageText = freeStorageText,
            onQueryChange = onQueryChange,
            onClearSearch = onClearSearch,
            onPasteClick = ::handlePasteFromClipboard,
            onSubmitClick = ::handleSubmitSearch,
            clipboardUrl = clipboardUrl,
            onDismissClipboard = onDismissClipboard,
            onExtractUrl = onExtractUrl,
            onSubmitQueryOrUrl = onSubmitQueryOrUrl,
            searchResults = searchResults,
            isSearching = isSearching,
            searchError = searchError,
            searchHistory = searchHistory,
            onClearHistory = onClearHistory,
            onClearResults = onClearResults,
            savedSites = savedSites,
            youtubeSite = youtubeSite,
            downloadSettings = downloadSettings,
            onOpenSiteBrowser = onOpenSiteBrowser,
            onShowAddSiteDialog = { showAddSiteDialog = true },
            onRemoveCustomSite = onRemoveCustomSite,
            onOpenStatusSaver = onOpenStatusSaver,
            onOpenDownloadSettings = onOpenDownloadSettings
        )

        "STREAMHUB", "H3" -> StreamHubExploreLayout(
            query = query,
            queryContainsUrl = queryContainsUrl,
            onQueryChange = onQueryChange,
            onClearSearch = onClearSearch,
            onPasteClick = ::handlePasteFromClipboard,
            onSubmitClick = ::handleSubmitSearch,
            clipboardUrl = clipboardUrl,
            onDismissClipboard = onDismissClipboard,
            onExtractUrl = onExtractUrl,
            onSubmitQueryOrUrl = onSubmitQueryOrUrl,
            searchResults = searchResults,
            isSearching = isSearching,
            searchError = searchError,
            searchHistory = searchHistory,
            onClearHistory = onClearHistory,
            onClearResults = onClearResults,
            savedSites = savedSites,
            youtubeSite = youtubeSite,
            onOpenSiteBrowser = onOpenSiteBrowser,
            onShowAddSiteDialog = { showAddSiteDialog = true },
            onRemoveCustomSite = onRemoveCustomSite,
            onOpenStatusSaver = onOpenStatusSaver
        )

        else -> AuroraHeroExploreLayout(
            query = query,
            queryContainsUrl = queryContainsUrl,
            freeStorageText = freeStorageText,
            onQueryChange = onQueryChange,
            onClearSearch = onClearSearch,
            onPasteClick = ::handlePasteFromClipboard,
            onSubmitClick = ::handleSubmitSearch,
            clipboardUrl = clipboardUrl,
            onDismissClipboard = onDismissClipboard,
            onExtractUrl = onExtractUrl,
            onSubmitQueryOrUrl = onSubmitQueryOrUrl,
            searchResults = searchResults,
            isSearching = isSearching,
            searchError = searchError,
            searchHistory = searchHistory,
            onClearHistory = onClearHistory,
            onClearResults = onClearResults,
            savedSites = savedSites,
            youtubeSite = youtubeSite,
            onOpenSiteBrowser = onOpenSiteBrowser,
            onShowAddSiteDialog = { showAddSiteDialog = true },
            onRemoveCustomSite = onRemoveCustomSite,
            onOpenStatusSaver = onOpenStatusSaver,
            onOpenDownloadSettings = onOpenDownloadSettings
        )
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
private fun AuroraHeroExploreLayout(
    query: String,
    queryContainsUrl: String?,
    freeStorageText: String,
    onQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onPasteClick: () -> Unit,
    onSubmitClick: () -> Unit,
    clipboardUrl: String?,
    onDismissClipboard: () -> Unit,
    onExtractUrl: (String, Boolean) -> Unit,
    onSubmitQueryOrUrl: (String) -> Unit,
    searchResults: List<SearchResultItem>,
    isSearching: Boolean,
    searchError: String?,
    searchHistory: List<String>,
    onClearHistory: () -> Unit,
    onClearResults: () -> Unit,
    savedSites: List<SavedSite>,
    youtubeSite: SavedSite,
    onOpenSiteBrowser: (SavedSite) -> Unit,
    onShowAddSiteDialog: () -> Unit,
    onRemoveCustomSite: (String) -> Unit,
    onOpenStatusSaver: () -> Unit,
    onOpenDownloadSettings: () -> Unit
) {
    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Aurora Header with Prism Badge + Shimmer ORG + WA Status & Storage Pill
        item(key = "aurora_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    PrismPlayDropAppEmblem(size = 38.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = AppConstants.APP_NAME,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GlassPalette.TextPrimary,
                            letterSpacing = (-0.4).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        OrgShimmerText(fontSize = 10.sp, letterSpacing = 0.5.sp)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenDownloadSettings)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = freeStorageText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = GlassPalette.TextSecondary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(GlassPalette.EmeraldSuccess.copy(alpha = 0.18f))
                            .border(1.dp, GlassPalette.EmeraldSuccess.copy(alpha = 0.50f), RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenStatusSaver)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "WA Status",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.EmeraldSuccess
                        )
                    }
                }
            }
        }

        // Aurora Hero Link & Playlist Grabber Card
        item(key = "aurora_hero", contentType = "hero") {
            val heroShape = RoundedCornerShape(22.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(heroShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                GlassPalette.ElectricCyan.copy(alpha = 0.18f),
                                GlassPalette.AzureBlue.copy(alpha = 0.14f),
                                GlassPalette.NeonViolet.copy(alpha = 0.20f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = GlassPalette.ElectricCyan.copy(alpha = 0.45f),
                        shape = heroShape
                    )
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Smart Link & Playlist Grabber",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = GlassPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(GlassPalette.ElectricCyan.copy(alpha = 0.18f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "4K • MP3 • 1000+",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.ElectricCyan
                        )
                    }
                }

                SearchAndPasteCapsule(
                    query = query,
                    queryContainsUrl = queryContainsUrl,
                    onQueryChange = onQueryChange,
                    onClearSearch = onClearSearch,
                    onPasteClick = onPasteClick,
                    onSubmitClick = onSubmitClick,
                    cornerRadius = 16,
                    compact = false
                )
            }
        }

        clipboardUrl?.takeIf { it.isNotBlank() }?.let { detectedUrl ->
            item(key = "clipboard_banner", contentType = "clipboard") {
                ClipboardDetectBanner(
                    clipboardUrl = detectedUrl,
                    onExtractUrl = { onExtractUrl(it, false) },
                    onDismissClipboard = onDismissClipboard
                )
            }
        }

        queryContainsUrl?.let { pastedLink ->
            item(key = "link_ready_pill", contentType = "link_pill") {
                LinkReadyPill(onClick = { onExtractUrl(pastedLink, false) })
            }
        }

        // Single-Row Horizontal Quick Apps Rail
        item(key = "aurora_quick_apps", contentType = "quick_apps") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Quick Apps",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.TextPrimary
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(GlassPalette.ElectricCyan.copy(alpha = 0.14f))
                            .clickable(onClick = onShowAddSiteDialog)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = GlassPalette.ElectricCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "Custom Site",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.ElectricCyan
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    savedSites.forEach { site ->
                        Column(
                            modifier = Modifier
                                .width(56.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenSiteBrowser(site) }
                                .padding(vertical = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box {
                                PlatformLogoBadge(site = site, size = 44.dp)
                                if (site.isCustom) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(15.dp)
                                            .clip(CircleShape)
                                            .background(GlassPalette.CoralAccent)
                                            .clickable { onRemoveCustomSite(site.id) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove",
                                            tint = Color.White,
                                            modifier = Modifier.size(10.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = site.name,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = GlassPalette.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Trending & Discovery Cards on Home when Idle
        if (searchResults.isEmpty() && !isSearching) {
            item(key = "aurora_trending_idle", contentType = "trending_idle") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Trending Now • Tap to Browse or Save",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.TextPrimary
                        )
                        Text(
                            text = "Load Feed ›",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = GlassPalette.ElectricCyan,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSubmitQueryOrUrl("trending music videos 2026") }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    AuroraQuickPickRowCard(
                        title = "YouTube 4K Player & Playlists",
                        subtitle = "Open full-width browser window & grab up to 1000+ tracks",
                        badge = "YT App",
                        accentColors = listOf(Color(0xFFFF3B5C).copy(alpha = 0.42f), GlassPalette.NeonViolet.copy(alpha = 0.42f)),
                        icon = Icons.Rounded.PlayArrow,
                        onClick = { onOpenSiteBrowser(youtubeSite) }
                    )

                    AuroraQuickPickRowCard(
                        title = "Trending 4K Videos & Chill Mixes",
                        subtitle = "Fetch live YouTube MP4 & 320K MP3 tracks right here",
                        badge = "Mix 50+",
                        accentColors = listOf(GlassPalette.AzureBlue.copy(alpha = 0.42f), GlassPalette.ElectricCyan.copy(alpha = 0.34f)),
                        icon = Icons.Rounded.MusicNote,
                        onClick = { onSubmitQueryOrUrl("trending music videos 2026") }
                    )
                }
            }
        }

        recentSearchesAndResultsSection(
            searchHistory = searchHistory,
            isSearching = isSearching,
            searchError = searchError,
            searchResults = searchResults,
            useLargeStreamCards = false,
            onQueryChange = onQueryChange,
            onSubmitQueryOrUrl = onSubmitQueryOrUrl,
            onClearHistory = onClearHistory,
            onClearResults = onClearResults,
            onExtractUrl = onExtractUrl
        )
    }
}

@Composable
private fun AuroraQuickPickRowCard(
    title: String,
    subtitle: String,
    badge: String,
    accentColors: List<Color>,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        fillAlpha = 0.09f,
        onClick = onClick,
        contentPadding = PaddingValues(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 100.dp, height = 60.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(accentColors))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = badge,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.ElectricCyan
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlassPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = GlassPalette.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(34.dp)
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
                    contentDescription = "Open",
                    tint = GlassPalette.DeepMidnight,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun BentoGlassExploreLayout(
    query: String,
    queryContainsUrl: String?,
    freeStorageText: String,
    onQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onPasteClick: () -> Unit,
    onSubmitClick: () -> Unit,
    clipboardUrl: String?,
    onDismissClipboard: () -> Unit,
    onExtractUrl: (String, Boolean) -> Unit,
    onSubmitQueryOrUrl: (String) -> Unit,
    searchResults: List<SearchResultItem>,
    isSearching: Boolean,
    searchError: String?,
    searchHistory: List<String>,
    onClearHistory: () -> Unit,
    onClearResults: () -> Unit,
    savedSites: List<SavedSite>,
    youtubeSite: SavedSite,
    downloadSettings: DownloadSettings,
    onOpenSiteBrowser: (SavedSite) -> Unit,
    onShowAddSiteDialog: () -> Unit,
    onRemoveCustomSite: (String) -> Unit,
    onOpenStatusSaver: () -> Unit,
    onOpenDownloadSettings: () -> Unit
) {
    val secondarySites = remember(savedSites) {
        savedSites.filterNot { it.id == youtubeSite.id }
    }
    val storageGuardLabel = when (downloadSettings.minFreeStorageMb) {
        0 -> "Guard Off"
        1024 -> "Storage Guard 1 GB"
        2048 -> "Storage Guard 2 GB"
        else -> "Storage Guard ${downloadSettings.minFreeStorageMb} MB"
    }

    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Bento Top Slim Header (Icon + Msm TubeMate + Shimmer ORG + Free Storage Pill)
        item(key = "bento_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PrismPlayDropAppEmblem(size = 38.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = AppConstants.APP_NAME,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GlassPalette.TextPrimary,
                            letterSpacing = (-0.4).sp
                        )
                        OrgShimmerText(fontSize = 10.sp, letterSpacing = 0.5.sp)
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(GlassPalette.EmeraldSuccess.copy(alpha = 0.14f))
                        .border(1.dp, GlassPalette.EmeraldSuccess.copy(alpha = 0.45f), CircleShape)
                        .clickable(onClick = onOpenDownloadSettings)
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = freeStorageText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.EmeraldSuccess
                    )
                }
            }
        }

        // Bento Search Capsule Pill
        item(key = "bento_search", contentType = "search") {
            SearchAndPasteCapsule(
                query = query,
                queryContainsUrl = queryContainsUrl,
                onQueryChange = onQueryChange,
                onClearSearch = onClearSearch,
                onPasteClick = onPasteClick,
                onSubmitClick = onSubmitClick,
                cornerRadius = 50
            )
        }

        clipboardUrl?.takeIf { it.isNotBlank() }?.let { detectedUrl ->
            item(key = "clipboard_banner", contentType = "clipboard") {
                ClipboardDetectBanner(
                    clipboardUrl = detectedUrl,
                    onExtractUrl = { onExtractUrl(it, false) },
                    onDismissClipboard = onDismissClipboard
                )
            }
        }

        queryContainsUrl?.let { pastedLink ->
            item(key = "link_ready_pill", contentType = "link_pill") {
                LinkReadyPill(onClick = { onExtractUrl(pastedLink, false) })
            }
        }

        // Asymmetric Bento Row: YouTube App Hero + Stacked (WA Status & 1-Tap Paste)
        item(key = "bento_hero_row", contentType = "bento_hero") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val ytShape = RoundedCornerShape(22.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(ytShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFFFF3B5C).copy(alpha = 0.28f),
                                    Color(0xFFFF0033).copy(alpha = 0.11f)
                                )
                            )
                        )
                        .border(1.dp, Color(0xFFFF3B5C).copy(alpha = 0.50f), ytShape)
                        .clickable { onOpenSiteBrowser(youtubeSite) }
                        .padding(14.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PlatformLogoBadge(site = youtubeSite, size = 42.dp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Open",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GlassPalette.TextPrimary.copy(alpha = 0.85f)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = GlassPalette.TextPrimary.copy(alpha = 0.85f),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        Column {
                            Text(
                                text = "YouTube App",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = GlassPalette.TextPrimary
                            )
                            Text(
                                text = "Browse & 1000+ Playlist",
                                fontSize = 11.sp,
                                color = Color(0xFFFECDD3),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val waShape = RoundedCornerShape(18.dp)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(waShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        GlassPalette.EmeraldSuccess.copy(alpha = 0.24f),
                                        Color(0xFF059669).copy(alpha = 0.10f)
                                    )
                                )
                            )
                            .border(1.dp, GlassPalette.EmeraldSuccess.copy(alpha = 0.48f), waShape)
                            .clickable(onClick = onOpenStatusSaver)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(GlassPalette.EmeraldSuccess.copy(alpha = 0.22f))
                                .border(1.dp, GlassPalette.EmeraldSuccess.copy(alpha = 0.55f), RoundedCornerShape(11.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "W",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = GlassPalette.EmeraldSuccess
                            )
                        }
                        Spacer(modifier = Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "WA Status",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Save Reels & Pics",
                                fontSize = 10.sp,
                                color = Color(0xFF86EFAC),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    GlassCard(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        cornerRadius = 18.dp,
                        fillAlpha = 0.13f,
                        borderAccent = GlassPalette.ElectricCyan.copy(alpha = 0.55f),
                        onClick = onPasteClick,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(GlassPalette.ElectricCyan.copy(alpha = 0.20f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = null,
                                    tint = GlassPalette.ElectricCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(9.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "1-Tap Paste",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GlassPalette.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Extract Clipboard",
                                    fontSize = 10.sp,
                                    color = GlassPalette.ElectricCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bento Social Strip: More Platforms + Add Custom Site
        item(key = "bento_more_platforms", contentType = "quick_apps") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                fillAlpha = 0.09f,
                contentPadding = PaddingValues(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "More Platforms",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.TextPrimary
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(GlassPalette.ElectricCyan.copy(alpha = 0.14f))
                                .clickable(onClick = onShowAddSiteDialog)
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = GlassPalette.ElectricCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Add Custom Site",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.ElectricCyan
                            )
                        }
                    }

                    secondarySites.chunked(5).forEach { rowSites ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowSites.forEach { site ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenSiteBrowser(site) }
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box {
                                        PlatformLogoBadge(site = site, size = 38.dp)
                                        if (site.isCustom) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(15.dp)
                                                    .clip(CircleShape)
                                                    .background(GlassPalette.CoralAccent)
                                                    .clickable { onRemoveCustomSite(site.id) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Remove",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(10.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(5.dp))
                                    Text(
                                        text = site.name,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = GlassPalette.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            repeat(5 - rowSites.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Bottom Bento Card: Default Engine Mode (No GitHub card on Main Page)
        item(key = "bento_engine_mode", contentType = "engine_mode") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp,
                fillAlpha = 0.09f,
                borderAccent = GlassPalette.NeonViolet.copy(alpha = 0.50f),
                onClick = onOpenDownloadSettings,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(GlassPalette.NeonViolet.copy(alpha = 0.24f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = Color(0xFFD8B4FE),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Default Engine Mode",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.TextPrimary
                            )
                            Text(
                                text = "Up to ${downloadSettings.maxConcurrentDownloads} concurrent • $storageGuardLabel",
                                fontSize = 11.sp,
                                color = GlassPalette.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(GlassPalette.NeonViolet.copy(alpha = 0.30f))
                            .border(1.dp, GlassPalette.NeonViolet.copy(alpha = 0.60f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "Pro",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE9D5FF)
                        )
                    }
                }
            }
        }

        // Quick Discovery & Recent Search Results Section
        recentSearchesAndResultsSection(
            searchHistory = searchHistory,
            isSearching = isSearching,
            searchError = searchError,
            searchResults = searchResults,
            useLargeStreamCards = false,
            onQueryChange = onQueryChange,
            onSubmitQueryOrUrl = onSubmitQueryOrUrl,
            onClearHistory = onClearHistory,
            onClearResults = onClearResults,
            onExtractUrl = onExtractUrl
        )
    }
}

@Composable
private fun StreamHubExploreLayout(
    query: String,
    queryContainsUrl: String?,
    onQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onPasteClick: () -> Unit,
    onSubmitClick: () -> Unit,
    clipboardUrl: String?,
    onDismissClipboard: () -> Unit,
    onExtractUrl: (String, Boolean) -> Unit,
    onSubmitQueryOrUrl: (String) -> Unit,
    searchResults: List<SearchResultItem>,
    isSearching: Boolean,
    searchError: String?,
    searchHistory: List<String>,
    onClearHistory: () -> Unit,
    onClearResults: () -> Unit,
    savedSites: List<SavedSite>,
    youtubeSite: SavedSite,
    onOpenSiteBrowser: (SavedSite) -> Unit,
    onShowAddSiteDialog: () -> Unit,
    onRemoveCustomSite: (String) -> Unit,
    onOpenStatusSaver: () -> Unit
) {
    var activeTab by remember { mutableStateOf("For You") }
    val tabs = listOf("For You", "Trending", "Music Mix", "Playlists")
    val listState = rememberLazyListState()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // StreamHub Unified Top Header + Search Bar + WA Pill
        item(key = "streamhub_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PrismPlayDropAppEmblem(size = 36.dp)
                Box(modifier = Modifier.weight(1f)) {
                    SearchAndPasteCapsule(
                        query = query,
                        queryContainsUrl = queryContainsUrl,
                        onQueryChange = onQueryChange,
                        onClearSearch = onClearSearch,
                        onPasteClick = onPasteClick,
                        onSubmitClick = onSubmitClick,
                        cornerRadius = 50,
                        compact = true
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(GlassPalette.EmeraldSuccess.copy(alpha = 0.20f))
                        .border(1.dp, GlassPalette.EmeraldSuccess.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenStatusSaver)
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = "WA",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = GlassPalette.EmeraldSuccess
                    )
                }
            }
        }

        clipboardUrl?.takeIf { it.isNotBlank() }?.let { detectedUrl ->
            item(key = "clipboard_banner", contentType = "clipboard") {
                ClipboardDetectBanner(
                    clipboardUrl = detectedUrl,
                    onExtractUrl = { onExtractUrl(it, false) },
                    onDismissClipboard = onDismissClipboard
                )
            }
        }

        queryContainsUrl?.let { pastedLink ->
            item(key = "link_ready_pill", contentType = "link_pill") {
                LinkReadyPill(onClick = { onExtractUrl(pastedLink, false) })
            }
        }

        // StreamHub Horizontal Platform Icon Pill Bar
        item(key = "streamhub_platforms", contentType = "quick_apps") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                savedSites.forEach { site ->
                    val accent = Color(site.accentHex)
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f))
                            .border(1.dp, accent.copy(alpha = 0.48f), CircleShape)
                            .clickable { onOpenSiteBrowser(site) }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PlatformLogoBadge(site = site, size = 18.dp)
                        Text(
                            text = site.name,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.TextPrimary
                        )
                        if (site.isCustom) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove",
                                tint = GlassPalette.CoralAccent,
                                modifier = Modifier
                                    .size(13.dp)
                                    .clickable { onRemoveCustomSite(site.id) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(GlassPalette.NeonViolet.copy(alpha = 0.20f))
                        .border(1.dp, GlassPalette.NeonViolet.copy(alpha = 0.50f), CircleShape)
                        .clickable(onClick = onShowAddSiteDialog)
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = GlassPalette.ElectricCyan,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "Add",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.ElectricCyan
                    )
                }
            }
        }

        // StreamHub Category Tabs with Cyan Bottom Indicator
        item(key = "streamhub_tabs", contentType = "tabs") {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    tabs.forEach { tab ->
                        val selected = activeTab == tab
                        Column(
                            modifier = Modifier
                                .clickable {
                                    activeTab = tab
                                    when (tab) {
                                        "Trending" -> onSubmitQueryOrUrl("trending music videos 2026")
                                        "Music Mix" -> onSubmitQueryOrUrl("lofi chill music mix playlist")
                                        "Playlists" -> onSubmitQueryOrUrl("top bollywood 4k playlist")
                                    }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = tab,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) GlassPalette.ElectricCyan else GlassPalette.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .width(40.dp)
                                    .height(2.5.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) GlassPalette.ElectricCyan else Color.Transparent)
                            )
                        }
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            }
        }

        // Quick 16:9 Featured Launch Cards when no active search results yet
        if (searchResults.isEmpty() && !isSearching) {
            item(key = "streamhub_banner_yt", contentType = "banner") {
                StreamHubFeaturedBanner(
                    title = "YouTube Browser • 4K UHD & 1000+ Playlists",
                    subtitle = "Tap to open full-width player and grab single videos or full mixes",
                    badgeText = "4K UHD",
                    accentStart = Color(0xFF7F1D1D),
                    accentEnd = Color(0xFF1E1B4B),
                    ctaText = "Open YT",
                    onClick = { onOpenSiteBrowser(youtubeSite) }
                )
            }
            item(key = "streamhub_banner_feed", contentType = "banner") {
                StreamHubFeaturedBanner(
                    title = "Load Trending Music & Playlists Feed",
                    subtitle = "Fetch live MP4 / MP3 streamable video cards right here",
                    badgeText = "LIVE FEED",
                    accentStart = Color(0xFF164E63),
                    accentEnd = Color(0xFF3B0764),
                    ctaText = "Load Now",
                    onClick = {
                        activeTab = "Trending"
                        onSubmitQueryOrUrl("trending music videos 2026")
                    }
                )
            }
        }

        recentSearchesAndResultsSection(
            searchHistory = searchHistory,
            isSearching = isSearching,
            searchError = searchError,
            searchResults = searchResults,
            useLargeStreamCards = true,
            onQueryChange = onQueryChange,
            onSubmitQueryOrUrl = onSubmitQueryOrUrl,
            onClearHistory = onClearHistory,
            onClearResults = onClearResults,
            onExtractUrl = onExtractUrl
        )
    }
}

private fun LazyListScope.recentSearchesAndResultsSection(
    searchHistory: List<String>,
    isSearching: Boolean,
    searchError: String?,
    searchResults: List<SearchResultItem>,
    useLargeStreamCards: Boolean,
    onQueryChange: (String) -> Unit,
    onSubmitQueryOrUrl: (String) -> Unit,
    onClearHistory: () -> Unit,
    onClearResults: () -> Unit,
    onExtractUrl: (String, Boolean) -> Unit
) {
    if (searchHistory.isNotEmpty()) {
        item(key = "recent_searches", contentType = "recent_searches") {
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

    if (isSearching) {
        item(key = "search_loading", contentType = "search_loading") {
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
        item(key = "search_error", contentType = "search_error") {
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

    if (searchResults.isNotEmpty()) {
        item(key = "results_header", contentType = "results_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClearResults)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = "Clear Results",
                        tint = GlassPalette.TextMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Clear", fontSize = 11.sp, color = GlassPalette.TextMuted)
                }
            }
        }

        items(
            items = searchResults,
            key = { it.id },
            contentType = { "search_result" }
        ) { video ->
            if (useLargeStreamCards) {
                StreamHubVideoCard(
                    item = video,
                    onDownloadClick = { onExtractUrl(video.webpageUrl, false) }
                )
            } else {
                SearchResultCard(
                    item = video,
                    onDownloadClick = { onExtractUrl(video.webpageUrl, false) }
                )
            }
        }
    }
}

@Composable
private fun SearchAndPasteCapsule(
    query: String,
    queryContainsUrl: String?,
    onQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onPasteClick: () -> Unit,
    onSubmitClick: () -> Unit,
    cornerRadius: Int = 50,
    compact: Boolean = false
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = cornerRadius.dp,
        fillAlpha = 0.11f,
        borderAccent = GlassPalette.ElectricCyan.copy(alpha = 0.50f),
        contentPadding = PaddingValues(
            horizontal = if (compact) 10.dp else 12.dp,
            vertical = if (compact) 6.dp else 8.dp
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (queryContainsUrl != null) Icons.Rounded.Link else Icons.Rounded.Search,
                contentDescription = null,
                tint = GlassPalette.ElectricCyan,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = if (compact) "Search YT or paste link..." else "Search / Paste YouTube, Insta, X link...",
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
                        fontSize = 13.sp
                    ),
                    cursorBrush = SolidColor(GlassPalette.ElectricCyan),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmitClick() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = onClearSearch,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = "Clear",
                        tint = GlassPalette.TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            IconButton(
                onClick = onPasteClick,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = "Paste Link",
                    tint = GlassPalette.ElectricCyan,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            GlassAccentButton(
                onClick = onSubmitClick,
                cornerRadius = 50.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (queryContainsUrl != null) "Formats" else "Go",
                    color = GlassPalette.DeepMidnight,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun ClipboardDetectBanner(
    clipboardUrl: String?,
    onExtractUrl: (String) -> Unit,
    onDismissClipboard: () -> Unit
) {
    clipboardUrl?.takeIf { it.isNotBlank() }?.let { link ->
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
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
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(GlassPalette.ElectricCyan.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        tint = GlassPalette.ElectricCyan,
                        modifier = Modifier.size(18.dp)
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

@Composable
private fun LinkReadyPill(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(GlassPalette.ElectricCyan.copy(alpha = 0.16f))
            .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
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

@Composable
private fun StreamHubFeaturedBanner(
    title: String,
    subtitle: String,
    badgeText: String,
    accentStart: Color,
    accentEnd: Color,
    ctaText: String,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        fillAlpha = 0.08f,
        onClick = onClick,
        contentPadding = PaddingValues(0.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp)
                    .background(Brush.linearGradient(listOf(accentStart, Color(0xFF0F172A), accentEnd)))
                    .padding(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.48f))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.ElectricCyan
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = GlassPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                GlassAccentButton(
                    onClick = onClick,
                    cornerRadius = 12.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = ctaText,
                        color = GlassPalette.DeepMidnight,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamHubVideoCard(
    item: SearchResultItem,
    onDownloadClick: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        onClick = onDownloadClick,
        contentPadding = PaddingValues(0.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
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
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.70f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "MP4 / MP3",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.ElectricCyan
                    )
                }
                if (item.durationSeconds > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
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

                GlassAccentButton(
                    onClick = onDownloadClick,
                    cornerRadius = 12.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = GlassPalette.DeepMidnight,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Save",
                        color = GlassPalette.DeepMidnight,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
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
