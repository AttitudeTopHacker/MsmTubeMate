package com.msmmovin.tubemate.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.data.model.DownloadStatus
import com.msmmovin.tubemate.data.model.SavedSite
import com.msmmovin.tubemate.ui.components.AmbientGlassBackground
import com.msmmovin.tubemate.ui.components.GlassCard
import com.msmmovin.tubemate.ui.screens.DownloadSettingsDialog
import com.msmmovin.tubemate.ui.screens.DownloadsScreen
import com.msmmovin.tubemate.ui.screens.ExploreScreen
import com.msmmovin.tubemate.ui.screens.FormatSelectionBottomSheet
import com.msmmovin.tubemate.ui.screens.InAppSiteBrowserWindow
import com.msmmovin.tubemate.ui.screens.PlaylistBatchBottomSheet
import com.msmmovin.tubemate.ui.screens.SplashScreen
import com.msmmovin.tubemate.ui.screens.StatusSaverDialog
import com.msmmovin.tubemate.ui.screens.ToolsScreen
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils

@Composable
fun MainShellScreen(viewModel: MainViewModel) {
    var showSplash by remember { mutableStateOf(true) }

    if (showSplash) {
        SplashScreen(onFinished = { showSplash = false })
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    var activeBrowserSite by remember { mutableStateOf<SavedSite?>(null) }
    var showStatusSaver by remember { mutableStateOf(false) }
    var showDownloadSettings by remember { mutableStateOf(false) }

    val query by viewModel.searchQuery.collectAsState()
    val clipboardUrl by viewModel.clipboardUrl.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val searchError by viewModel.searchError.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val savedSites by viewModel.savedSites.collectAsState()
    val browserTabs by viewModel.browserTabs.collectAsState()
    val activeBrowserTabId by viewModel.activeBrowserTabId.collectAsState()
    val idmInspectionState by viewModel.idmInspectionState.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val isQueuePaused by viewModel.isQueuePaused.collectAsState()
    val lowStorageBanner by viewModel.lowStorageBanner.collectAsState()
    val isExtracting by viewModel.isExtracting.collectAsState()
    val extractionStatus by viewModel.extractionStatus.collectAsState()
    val extractionResult by viewModel.extractionResult.collectAsState()
    val extractionError by viewModel.extractionError.collectAsState()
    val engineVersion by viewModel.engineVersion.collectAsState()
    val isUpdatingEngine by viewModel.isUpdatingEngine.collectAsState()
    val downloadSettings by viewModel.downloadSettings.collectAsState()
    val waTreeUri by viewModel.waTreeUri.collectAsState()
    val wabTreeUri by viewModel.wabTreeUri.collectAsState()

    val activeDownloadCount = remember(downloads) {
        downloads.count {
            it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.EXTRACTING ||
                it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.MERGING
        }
    }
    val addLinkProbeState by viewModel.addLinkProbeState.collectAsState()

    AmbientGlassBackground {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                when (selectedTab) {
                    0 -> ExploreScreen(
                        query = query,
                        onQueryChange = viewModel::updateSearchQuery,
                        onClearSearch = viewModel::clearSearchInput,
                        clipboardUrl = clipboardUrl,
                        onDismissClipboard = viewModel::dismissClipboardBanner,
                        onSubmitQueryOrUrl = viewModel::submitQueryOrUrl,
                        onExtractUrl = viewModel::extractUrl,
                        searchResults = searchResults,
                        isSearching = isSearching,
                        searchError = searchError,
                        searchHistory = searchHistory,
                        onClearHistory = viewModel::clearSearchHistory,
                        onClearResults = viewModel::clearSearchResults,
                        savedSites = savedSites,
                        downloadSettings = downloadSettings,
                        onOpenSiteBrowser = { site ->
                            viewModel.openSiteTab(site)
                            activeBrowserSite = site
                        },
                        onAddCustomSite = viewModel::addCustomSite,
                        onRemoveCustomSite = viewModel::removeCustomSite,
                        onOpenStatusSaver = { showStatusSaver = true },
                        onOpenDownloadSettings = { showDownloadSettings = true }
                    )

                    1 -> DownloadsScreen(
                        downloads = downloads,
                        isQueuePaused = isQueuePaused,
                        lowStorageBanner = lowStorageBanner,
                        configuredChannels = downloadSettings.directDownloadChannels,
                        addLinkProbeState = addLinkProbeState,
                        onOpenAddLink = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                            val clipUrl = UrlAndFileUtils.extractFirstUrl(clipText)
                            viewModel.openAddLinkDialog(clipUrl)
                        },
                        onDismissAddLink = viewModel::dismissAddLinkDialog,
                        onConnectAddLink = viewModel::connectAddLink,
                        onInvalidateAddLink = viewModel::invalidateAddLinkProbe,
                        onSubmitAddLink = viewModel::submitAddLinkDownload,
                        onToggleQueuePause = viewModel.downloadCoordinator::toggleQueuePaused,
                        onPauseTask = viewModel.downloadCoordinator::pauseTask,
                        onResumeTask = viewModel.downloadCoordinator::resumeTask,
                        onResumeLowStorage = viewModel::resumeFromLowStorage,
                        onCancel = viewModel.downloadCoordinator::cancelTask,
                        onRetry = viewModel.downloadCoordinator::retryTask,
                        onDelete = viewModel.downloadCoordinator::deleteTaskRecord,
                        onClearFailed = viewModel.downloadCoordinator::clearFailedAndCanceled,
                        onRetryAllFailed = viewModel.downloadCoordinator::retryAllFailed,
                        onCancelAllPending = viewModel.downloadCoordinator::cancelAllPending,
                        onOpenDownloadSettings = { showDownloadSettings = true }
                    )

                    2 -> ToolsScreen(
                        engineVersion = engineVersion,
                        isUpdatingEngine = isUpdatingEngine,
                        downloadSettings = downloadSettings,
                        onUpdateSettings = viewModel::updateDownloadSettings,
                        onOpenDownloadSettings = { showDownloadSettings = true },
                        onOpenStatusSaver = { showStatusSaver = true },
                        onUpdateEngine = viewModel::updateYtDlpEngine
                    )
                }

                // Floating Pill Frosted Glass Bottom Navigation Dock
                FloatingGlassNavDock(
                    selectedTab = selectedTab,
                    activeDownloadCount = activeDownloadCount,
                    onSelectTab = { selectedTab = it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                )
            }

            // Full-Screen New Window for Multi-Tab Browsing
            AnimatedVisibility(
                visible = activeBrowserSite != null,
                enter = slideInVertically { it / 8 } + fadeIn(),
                exit = slideOutVertically { it / 8 } + fadeOut()
            ) {
                activeBrowserSite?.let { site ->
                    InAppSiteBrowserWindow(
                        site = site,
                        savedSites = savedSites,
                        tabs = browserTabs,
                        activeTabId = activeBrowserTabId,
                        activeDownloadCount = activeDownloadCount,
                        idmInspectionState = idmInspectionState,
                        onSelectTab = viewModel::selectBrowserTab,
                        onCreateNewTab = viewModel::createNewBrowserTab,
                        onUpdateTabMeta = viewModel::updateBrowserTabMeta,
                        onCloseTab = viewModel::closeBrowserTab,
                        onOpenIdmMenu = viewModel::openIdmMenuAndInspect,
                        onDismissIdmMenu = viewModel::dismissIdmMenu,
                        onSelectIdmChoice = viewModel::downloadIdmChoice,
                        onOpenDownloadsTab = {
                            activeBrowserSite = null
                            selectedTab = 1
                        },
                        onExtractVideoOrPlaylist = viewModel::extractUrl,
                        onStartDirectDownload = viewModel::startDirectBrowserDownload,
                        onClose = {
                            viewModel.dismissIdmMenu()
                            activeBrowserSite = null
                        }
                    )
                }
            }

            // Extracting Progress Overlay — Design L5 (Dual Neon Ring + Deep Scrim + Rich Opaque Frost)
            if (isExtracting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF04070E).copy(alpha = 0.84f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val modalShape = RoundedCornerShape(26.dp)
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 28.dp)
                            .widthIn(min = 264.dp, max = 326.dp)
                            .clip(modalShape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF161F34).copy(alpha = 0.97f),
                                        Color(0xFF0B1120).copy(alpha = 0.98f)
                                    )
                                )
                            )
                            .border(
                                width = 1.2.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        GlassPalette.NeonViolet.copy(alpha = 0.72f),
                                        GlassPalette.ElectricCyan.copy(alpha = 0.55f),
                                        GlassPalette.AzureBlue.copy(alpha = 0.48f)
                                    )
                                ),
                                shape = modalShape
                            )
                            .padding(horizontal = 22.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        DualOrbitalLoader()
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = AppConstants.APP_NAME,
                            color = GlassPalette.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = extractionStatus,
                            color = Color(0xFFCBD5E1),
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Finding real MP4, WebM & MP3 streams...",
                            color = GlassPalette.TextSecondary,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(GlassPalette.CoralAccent.copy(alpha = 0.16f))
                                .border(1.dp, GlassPalette.CoralAccent.copy(alpha = 0.45f), CircleShape)
                                .clickable(onClick = viewModel::cancelExtraction)
                                .padding(horizontal = 18.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "Cancel",
                                color = GlassPalette.CoralAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    extractionResult?.let { result ->
        if (result.isPlaylist) {
            PlaylistBatchBottomSheet(
                extraction = result,
                downloadSettings = downloadSettings,
                onDownloadSelected = { entries, format ->
                    viewModel.startPlaylistDownload(result, entries, format)
                    if (activeBrowserSite == null) {
                        selectedTab = 1
                    }
                },
                onDismiss = viewModel::dismissExtractionSheet
            )
        } else {
            FormatSelectionBottomSheet(
                extraction = result,
                downloadSettings = downloadSettings,
                onSelectFormat = { format ->
                    viewModel.startSingleDownload(result, format)
                    if (activeBrowserSite == null) {
                        selectedTab = 1
                    }
                },
                onSwitchToPlaylist = { playlistUrl ->
                    viewModel.extractUrl(playlistUrl, forcePlaylist = true)
                },
                onDismiss = viewModel::dismissExtractionSheet
            )
        }
    }

    if (showStatusSaver) {
        StatusSaverDialog(
            repository = viewModel.statusRepository,
            waTreeUri = waTreeUri,
            wabTreeUri = wabTreeUri,
            onDismiss = { showStatusSaver = false }
        )
    }

    if (showDownloadSettings) {
        DownloadSettingsDialog(
            settings = downloadSettings,
            downloads = downloads,
            engineVersion = engineVersion,
            onUpdateSettings = viewModel::updateDownloadSettings,
            onClearFailedItems = viewModel.downloadCoordinator::clearFailedAndCanceled,
            onDismiss = { showDownloadSettings = false }
        )
    }

    extractionError?.let { errorMsg ->
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = viewModel::dismissExtractionError,
            containerColor = GlassPalette.ModalSurface,
            title = {
                Text(
                    text = "Extraction Notice",
                    color = GlassPalette.CoralAccent,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = errorMsg,
                        color = GlassPalette.TextPrimary,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "Tip: You can Retry, Sync yt-dlp engine, or Report this bug via Gmail.",
                        color = GlassPalette.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.dismissExtractionError()
                        viewModel.retryLastExtraction()
                    }
                ) {
                    Text("Retry", color = GlassPalette.ElectricCyan, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            UrlAndFileUtils.openBugReportInGmail(
                                context = context,
                                engineVersion = engineVersion,
                                homeTheme = UrlAndFileUtils.resolveHomeThemeDisplayName(downloadSettings.homeLayoutStyle),
                                failedUrl = viewModel.lastFailedUrlSnapshot,
                                errorDetail = errorMsg
                            )
                        }
                    ) {
                        Text("Report Bug", color = GlassPalette.CoralAccent, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Error", errorMsg))
                            Toast.makeText(context, "Error copied", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("Copy", color = GlassPalette.TextSecondary)
                    }
                    TextButton(onClick = viewModel::dismissExtractionError) {
                        Text("Close", color = GlassPalette.TextSecondary)
                    }
                }
            }
        )
    }
}

@Composable
private fun FloatingGlassNavDock(
    selectedTab: Int,
    activeDownloadCount: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        GlassPalette.ModalSurface.copy(alpha = 0.88f),
                        Color(0xFF172036).copy(alpha = 0.90f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.25f),
                        GlassPalette.ElectricCyan.copy(alpha = 0.25f),
                        Color.White.copy(alpha = 0.08f)
                    )
                ),
                shape = shape
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DockNavItem(
            icon = Icons.Rounded.Explore,
            label = "Explore",
            selected = selectedTab == 0,
            badgeCount = 0,
            onClick = { onSelectTab(0) },
            modifier = Modifier.weight(1f)
        )
        DockNavItem(
            icon = Icons.Rounded.Download,
            label = "Downloads",
            selected = selectedTab == 1,
            badgeCount = activeDownloadCount,
            onClick = { onSelectTab(1) },
            modifier = Modifier.weight(1f)
        )
        DockNavItem(
            icon = Icons.Rounded.Build,
            label = "Tools",
            selected = selectedTab == 2,
            badgeCount = 0,
            onClick = { onSelectTab(2) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun DockNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillBrush = if (selected) {
        Brush.horizontalGradient(
            listOf(
                GlassPalette.ElectricCyan.copy(alpha = 0.22f),
                GlassPalette.AzureBlue.copy(alpha = 0.22f)
            )
        )
    } else {
        Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    }

    Column(
        modifier = modifier
            .clip(CircleShape)
            .background(pillBrush)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BadgedBox(
            badge = {
                if (badgeCount > 0) {
                    Badge(containerColor = GlassPalette.ElectricCyan) {
                        Text(
                            text = badgeCount.toString(),
                            color = GlassPalette.DeepMidnight,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) GlassPalette.ElectricCyan else GlassPalette.TextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) GlassPalette.ElectricCyan else GlassPalette.TextSecondary
        )
    }
}

@Composable
private fun DualOrbitalLoader(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "l5_orbital")
    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing)
        ),
        label = "outer_angle"
    )
    val innerAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing)
        ),
        label = "inner_angle"
    )

    Canvas(modifier = modifier.size(52.dp)) {
        val outerStroke = 3.dp.toPx()
        val innerStroke = 2.5.dp.toPx()

        drawCircle(
            color = GlassPalette.ElectricCyan.copy(alpha = 0.10f),
            radius = size.minDimension / 2f
        )

        drawCircle(
            color = Color.White.copy(alpha = 0.08f),
            radius = (size.minDimension - outerStroke) / 2f,
            style = Stroke(width = outerStroke)
        )

        drawArc(
            brush = Brush.sweepGradient(
                listOf(GlassPalette.ElectricCyan, GlassPalette.AzureBlue, GlassPalette.ElectricCyan)
            ),
            startAngle = outerAngle,
            sweepAngle = 225f,
            useCenter = false,
            topLeft = Offset(outerStroke / 2f, outerStroke / 2f),
            size = Size(size.width - outerStroke, size.height - outerStroke),
            style = Stroke(width = outerStroke, cap = StrokeCap.Round)
        )

        val inset = 11.dp.toPx()
        drawArc(
            brush = Brush.sweepGradient(
                listOf(GlassPalette.NeonViolet, GlassPalette.ElectricCyan, GlassPalette.NeonViolet)
            ),
            startAngle = innerAngle,
            sweepAngle = 210f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2f, size.height - inset * 2f),
            style = Stroke(width = innerStroke, cap = StrokeCap.Round)
        )
    }
}
