package com.msmmovin.tubemate

import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.data.model.DownloadSettings
import com.msmmovin.tubemate.data.model.MediaExtractionResult
import com.msmmovin.tubemate.ui.components.GlassAccentButton
import com.msmmovin.tubemate.ui.screens.FormatPickerContent
import com.msmmovin.tubemate.ui.screens.PlaylistPickerContent
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.ui.theme.MsmTubeMateTheme
import com.msmmovin.tubemate.util.UrlAndFileUtils
import kotlinx.coroutines.launch

/**
 * Transparent Floating Bottom-Sheet Activity launched from Android System Share Sheet (ACTION_SEND).
 * Lets user inspect Video (MP4) & Audio (MP3/M4A) formats and download right over the source app.
 */
class ShareReceiverActivity : ComponentActivity() {

    private var sharedUrlState by mutableStateOf<String?>(null)
    private var isLoadingState by mutableStateOf(true)
    private var loadingStatusState by mutableStateOf("Loading Video (MP4) & Audio (MP3) Formats...")
    private var errorState by mutableStateOf<String?>(null)
    private var extractionState by mutableStateOf<MediaExtractionResult?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 8.0 (API 26) throws if translucent activities request fixed orientation
        if (Build.VERSION.SDK_INT != Build.VERSION_CODES.O) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        handleIncomingIntent(intent)

        setContent {
            MsmTubeMateTheme {
                val app = application as MsmTubeMateApp
                val settings by app.storageManager.downloadSettingsFlow.collectAsState(initial = DownloadSettings())
                SharePopupSheetHost(
                    sharedUrl = sharedUrlState,
                    isLoading = isLoadingState,
                    loadingStatus = loadingStatusState,
                    error = errorState,
                    extraction = extractionState,
                    downloadSettings = settings,
                    onRetry = {
                        sharedUrlState?.let { extractSharedUrl(it, forcePlaylist = false) }
                    },
                    onSwitchToPlaylist = { playlistUrl ->
                        extractSharedUrl(playlistUrl, forcePlaylist = true)
                    },
                    onDismiss = { finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) {
            finish()
            return
        }

        val candidateTexts = listOfNotNull(
            intent.getStringExtra(Intent.EXTRA_TEXT),
            intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
            intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString(),
            intent.getStringExtra(Intent.EXTRA_SUBJECT),
            intent.dataString
        )

        val url = candidateTexts.firstNotNullOfOrNull { UrlAndFileUtils.extractFirstUrl(it) }
        if (url == null) {
            Toast.makeText(this, "No valid YouTube or media link found", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        sharedUrlState = url
        extractSharedUrl(url, forcePlaylist = false)
    }

    private fun extractSharedUrl(url: String, forcePlaylist: Boolean) {
        val app = application as MsmTubeMateApp
        isLoadingState = true
        loadingStatusState = if (forcePlaylist) {
            "Loading playlist tracks..."
        } else {
            "Loading Video (MP4) & Audio (MP3) Formats..."
        }
        errorState = null
        extractionState = null

        lifecycleScope.launch {
            val result = app.ytDlpEngine.extractMedia(
                rawInput = url,
                forcePlaylist = forcePlaylist,
                onStatus = { status -> loadingStatusState = status }
            )
            isLoadingState = false
            result.fold(
                onSuccess = { extractionState = it },
                onFailure = { errorState = it.message ?: "Failed to parse media link" }
            )
        }
    }

    @Composable
    private fun SharePopupSheetHost(
        sharedUrl: String?,
        isLoading: Boolean,
        loadingStatus: String,
        error: String?,
        extraction: MediaExtractionResult?,
        downloadSettings: DownloadSettings,
        onRetry: () -> Unit,
        onSwitchToPlaylist: (String) -> Unit,
        onDismiss: () -> Unit
    ) {
        val app = application as MsmTubeMateApp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(sheetShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                GlassPalette.ModalSurface.copy(alpha = 0.97f),
                                GlassPalette.DeepMidnight.copy(alpha = 0.98f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                GlassPalette.ElectricCyan.copy(alpha = 0.65f),
                                GlassPalette.AzureBlue.copy(alpha = 0.25f)
                            )
                        ),
                        shape = sheetShape
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .navigationBarsPadding()
            ) {
                when {
                    isLoading -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${AppConstants.APP_NAME} Quick Download",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GlassPalette.ElectricCyan
                                )
                                IconButton(onClick = onDismiss) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Close",
                                        tint = GlassPalette.TextSecondary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            CircularProgressIndicator(
                                color = GlassPalette.ElectricCyan,
                                strokeWidth = 3.dp
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = loadingStatus,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = GlassPalette.TextPrimary
                            )
                            if (!sharedUrl.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = sharedUrl,
                                    fontSize = 11.sp,
                                    color = GlassPalette.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(18.dp))
                        }
                    }

                    error != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = GlassPalette.CoralAccent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Could Not Extract Link",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GlassPalette.TextPrimary
                                    )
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
                                text = error,
                                fontSize = 12.sp,
                                color = GlassPalette.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            GlassAccentButton(
                                onClick = onRetry,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Retry Extraction",
                                    color = GlassPalette.DeepMidnight,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(
                                onClick = {
                                    UrlAndFileUtils.openBugReportInGmail(
                                        context = this@ShareReceiverActivity,
                                        homeTheme = UrlAndFileUtils.resolveHomeThemeDisplayName(downloadSettings.homeLayoutStyle),
                                        failedUrl = sharedUrl,
                                        errorDetail = error
                                    )
                                }
                            ) {
                                Text(
                                    text = "Report App Bug via Gmail",
                                    color = GlassPalette.CoralAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    extraction != null -> {
                        if (extraction.isPlaylist) {
                            PlaylistPickerContent(
                                extraction = extraction,
                                downloadSettings = downloadSettings,
                                onDownloadSelected = { entries, format ->
                                    app.downloadCoordinator.enqueuePlaylistBatch(
                                        entries,
                                        format,
                                        extraction.platform
                                    )
                                    Toast.makeText(
                                        this@ShareReceiverActivity,
                                        "Queued ${entries.size} tracks in background",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    finish()
                                },
                                onDismiss = onDismiss
                            )
                        } else {
                            FormatPickerContent(
                                extraction = extraction,
                                downloadSettings = downloadSettings,
                                onSelectFormat = { format ->
                                    app.downloadCoordinator.enqueueSingle(extraction, format)
                                    Toast.makeText(
                                        this@ShareReceiverActivity,
                                        "Downloading ${format.label} in background",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    finish()
                                },
                                onSwitchToPlaylist = onSwitchToPlaylist,
                                onDismiss = onDismiss
                            )
                        }
                    }
                }
            }
        }
    }
}
