package com.msmmovin.tubemate.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.ui.components.AmbientGlassBackground
import com.msmmovin.tubemate.ui.components.OrgShimmerText
import com.msmmovin.tubemate.ui.components.PrismPlayDropAppEmblem
import com.msmmovin.tubemate.ui.theme.GlassPalette
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(1500)
        onFinished()
    }

    val infiniteTransition = rememberInfiniteTransition(label = "sp3Splash")

    val logoScale by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logoScale"
    )

    val bar1Fraction by infiniteTransition.animateFloat(
        initialValue = 0.40f,
        targetValue = 1.00f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar1"
    )
    val bar2Fraction by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(680, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar2"
    )
    val bar3Fraction by infiniteTransition.animateFloat(
        initialValue = 0.48f,
        targetValue = 1.00f,
        animationSpec = infiniteRepeatable(
            animation = tween(820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar3"
    )

    AmbientGlassBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp)
        ) {
            // Center SP3: Animated Soundwave Bars + Signature App Icon Emblem
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        SoundwaveBar(maxHeight = 28.dp, fraction = bar1Fraction, color = GlassPalette.ElectricCyan)
                        SoundwaveBar(maxHeight = 42.dp, fraction = bar2Fraction, color = Color(0xFF38BDF8))
                        SoundwaveBar(maxHeight = 56.dp, fraction = bar3Fraction, color = GlassPalette.AzureBlue)
                    }

                    PrismPlayDropAppEmblem(
                        size = 96.dp,
                        modifier = Modifier.scale(logoScale)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        SoundwaveBar(maxHeight = 56.dp, fraction = bar3Fraction, color = GlassPalette.AzureBlue)
                        SoundwaveBar(maxHeight = 42.dp, fraction = bar2Fraction, color = Color(0xFF38BDF8))
                        SoundwaveBar(maxHeight = 28.dp, fraction = bar1Fraction, color = GlassPalette.ElectricCyan)
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = GlassPalette.TextPrimary)) {
                            append("Msm ")
                        }
                        withStyle(SpanStyle(color = GlassPalette.ElectricCyan)) {
                            append("TubeMate")
                        }
                    },
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "4K Video • 320K MP3 • Playlists • Status",
                    fontSize = 12.sp,
                    color = GlassPalette.TextSecondary
                )
            }

            // Bottom Brand Signature with Animated Shimmer Text on ORG: msm.movin 2022
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier.padding(bottom = 14.dp)
                )
                OrgShimmerText(fontSize = 14.sp, letterSpacing = 0.9.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "v${AppConstants.VERSION_NAME} • Native Android Edition",
                    fontSize = 11.sp,
                    color = GlassPalette.TextMuted
                )
            }
        }
    }
}

@Composable
private fun SoundwaveBar(
    maxHeight: Dp,
    fraction: Float,
    color: Color
) {
    Box(
        modifier = Modifier
            .width(5.dp)
            .height((maxHeight.value * fraction.coerceIn(0.32f, 1f)).dp)
            .clip(CircleShape)
            .background(color)
    )
}
