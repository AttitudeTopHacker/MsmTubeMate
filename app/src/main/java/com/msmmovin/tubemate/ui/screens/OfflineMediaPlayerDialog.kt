package com.msmmovin.tubemate.ui.screens

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.msmmovin.tubemate.ui.components.GlassAccentButton
import com.msmmovin.tubemate.ui.components.GlassCard
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun OfflineMediaPlayerDialog(
    title: String,
    mediaUri: Uri,
    isAudioOnly: Boolean,
    onRemoveMissing: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { UrlAndFileUtils.findActivity(context) }
    var isVideoFullscreen by remember { mutableStateOf(false) }

    val exoPlayer = remember(mediaUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(mediaUri))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }

    val playerView = remember(context, exoPlayer) {
        PlayerView(context).apply {
            player = exoPlayer
            useController = true
            setFullscreenButtonClickListener { enterFs ->
                isVideoFullscreen = enterFs
                UrlAndFileUtils.setVideoFullscreenMode(activity, fullscreen = enterFs)
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var playbackError by remember(mediaUri) { mutableStateOf<String?>(null) }

    val keepVideoAwake = !isAudioOnly && playbackError == null && (isPlaying || isVideoFullscreen)
    LaunchedEffect(keepVideoAwake) {
        playerView.keepScreenOn = keepVideoAwake
        UrlAndFileUtils.setKeepScreenOn(activity, keepVideoAwake)
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                isVideoFullscreen = false
                UrlAndFileUtils.setVideoFullscreenMode(activity, fullscreen = false)
                playbackError = "This media file could not be loaded — it may have been moved or deleted from storage."
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            playerView.keepScreenOn = false
            UrlAndFileUtils.setKeepScreenOn(activity, false)
            UrlAndFileUtils.setVideoFullscreenMode(activity, fullscreen = false)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        while (true) {
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            delay(300)
        }
    }

    Dialog(
        onDismissRequest = {
            if (isVideoFullscreen) {
                isVideoFullscreen = false
                UrlAndFileUtils.setVideoFullscreenMode(activity, fullscreen = false)
            } else {
                UrlAndFileUtils.setVideoFullscreenMode(activity, fullscreen = false)
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        if (!isAudioOnly && isVideoFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = {
                        (playerView.parent as? ViewGroup)?.removeView(playerView)
                        playerView
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            return@Dialog
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.84f))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 26.dp,
                fillAlpha = 0.14f,
                borderAccent = GlassPalette.ElectricCyan
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isAudioOnly) "Audio Player" else "Video Player",
                                fontSize = 11.sp,
                                color = GlassPalette.ElectricCyan,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlassPalette.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = GlassPalette.TextPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (playbackError != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = GlassPalette.CoralAccent,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = playbackError.orEmpty(),
                                fontSize = 13.sp,
                                color = GlassPalette.TextSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (onRemoveMissing != null) {
                                    GlassAccentButton(
                                        onClick = {
                                            onRemoveMissing()
                                            onDismiss()
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "Remove Record",
                                            color = GlassPalette.DeepMidnight,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Close",
                                        color = GlassPalette.TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    } else if (isAudioOnly) {
                        Box(
                            modifier = Modifier
                                .size(150.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            GlassPalette.ElectricCyan.copy(alpha = 0.35f),
                                            GlassPalette.NeonViolet.copy(alpha = 0.25f),
                                            GlassPalette.DeepMidnight
                                        )
                                    )
                                )
                                .border(2.dp, GlassPalette.ElectricCyan.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = GlassPalette.ElectricCyan,
                                modifier = Modifier.size(64.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        val safeDuration = durationMs.coerceAtLeast(1L).toFloat()
                        Slider(
                            value = (currentPositionMs.toFloat() / safeDuration).coerceIn(0f, 1f),
                            onValueChange = { fraction ->
                                exoPlayer.seekTo((fraction * safeDuration).toLong())
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = GlassPalette.ElectricCyan,
                                activeTrackColor = GlassPalette.ElectricCyan,
                                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = UrlAndFileUtils.formatDuration(currentPositionMs / 1000L),
                                fontSize = 12.sp,
                                color = GlassPalette.TextSecondary
                            )
                            Text(
                                text = UrlAndFileUtils.formatDuration(durationMs / 1000L),
                                fontSize = 12.sp,
                                color = GlassPalette.TextSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            },
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(GlassPalette.ElectricCyan, GlassPalette.AzureBlue)
                                    )
                                )
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = GlassPalette.DeepMidnight,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    } else {
                        AndroidView(
                            factory = {
                                (playerView.parent as? ViewGroup)?.removeView(playerView)
                                playerView
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.Black)
                        )
                    }
                }
            }
        }
    }
}
