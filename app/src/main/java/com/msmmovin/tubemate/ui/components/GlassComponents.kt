package com.msmmovin.tubemate.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.ui.theme.GlassPalette
import com.msmmovin.tubemate.util.UrlAndFileUtils

@Composable
fun AmbientGlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        GlassPalette.DeepMidnight,
                        GlassPalette.SlateMidnight,
                        GlassPalette.IndigoMidnight
                    ),
                    start = Offset.Zero,
                    end = Offset(1200f, 2200f)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        GlassPalette.ElectricCyan.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.15f, size.height * 0.12f),
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.15f, size.height * 0.12f)
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        GlassPalette.NeonViolet.copy(alpha = 0.20f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.36f),
                    radius = size.width * 0.78f
                ),
                radius = size.width * 0.78f,
                center = Offset(size.width * 0.88f, size.height * 0.36f)
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        GlassPalette.AzureBlue.copy(alpha = 0.15f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.3f, size.height * 0.86f),
                    radius = size.width * 0.68f
                ),
                radius = size.width * 0.68f,
                center = Offset(size.width * 0.3f, size.height * 0.86f)
            )
        }
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    fillAlpha: Float = 0.08f,
    borderAccent: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val borderBrush = if (borderAccent != null) {
        Brush.linearGradient(
            listOf(
                borderAccent.copy(alpha = 0.55f),
                GlassPalette.GlassBorderEnd
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                GlassPalette.GlassBorderStart,
                GlassPalette.GlassBorderEnd
            )
        )
    }

    val clickableModifier = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = fillAlpha + 0.03f),
                        Color.White.copy(alpha = fillAlpha * 0.7f)
                    )
                )
            )
            .border(width = 1.dp, brush = borderBrush, shape = shape)
            .then(clickableModifier)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun GlassAccentButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    cornerRadius: Dp = 16.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val brush = if (enabled) {
        Brush.horizontalGradient(
            listOf(GlassPalette.ElectricCyan, GlassPalette.AzureBlue)
        )
    } else {
        Brush.horizontalGradient(
            listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.10f))
        )
    }
    Row(
        modifier = modifier
            .clip(shape)
            .background(brush)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
fun GlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = CircleShape
    val bgBrush = if (selected) {
        Brush.horizontalGradient(
            listOf(
                GlassPalette.ElectricCyan.copy(alpha = 0.25f),
                GlassPalette.AzureBlue.copy(alpha = 0.25f)
            )
        )
    } else {
        Brush.horizontalGradient(
            listOf(
                GlassPalette.GlassFill,
                GlassPalette.GlassFill
            )
        )
    }
    val borderBrush = if (selected) {
        Brush.horizontalGradient(
            listOf(GlassPalette.ElectricCyan, GlassPalette.AzureBlue)
        )
    } else {
        Brush.linearGradient(
            listOf(GlassPalette.GlassBorderStart, GlassPalette.GlassBorderEnd)
        )
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, borderBrush, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) GlassPalette.ElectricCyan else GlassPalette.TextSecondary
        )
    }
}

@Composable
fun OrgShimmerText(
    fontSize: TextUnit = 11.sp,
    letterSpacing: TextUnit = 0.6.sp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "orgShimmerShared")
    val shimmerProgress = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1750, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerProgress"
    )
    Text(
        text = AppConstants.ORG_COPYRIGHT,
        style = TextStyle(
            color = GlassPalette.ElectricCyan,
            fontSize = fontSize,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = letterSpacing
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (size.width > 0f && size.height > 0f) {
                    val band = size.width * 0.55f
                    val startX = -band + shimmerProgress.value * (size.width + band * 2f)
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                GlassPalette.ElectricCyan.copy(alpha = 0.72f),
                                Color.White,
                                Color(0xFF38BDF8),
                                GlassPalette.ElectricCyan.copy(alpha = 0.72f)
                            ),
                            start = Offset(startX, 0f),
                            end = Offset(startX + band, size.height)
                        ),
                        blendMode = BlendMode.SrcIn
                    )
                }
            }
    )
}

@Composable
fun PrismPlayDropAppEmblem(
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val badgeShape = RoundedCornerShape(size * 0.27f)
    val strokeW = (size.value * 0.018f).coerceIn(1.0f, 2.0f).dp
    Box(
        modifier = modifier
            .size(size)
            .clip(badgeShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF070B14),
                        Color(0xFF111936),
                        Color(0xFF22174F)
                    )
                )
            )
            .border(
                width = strokeW,
                brush = Brush.linearGradient(
                    listOf(
                        GlassPalette.ElectricCyan.copy(alpha = 0.90f),
                        Color.White.copy(alpha = 0.25f),
                        GlassPalette.NeonViolet.copy(alpha = 0.78f)
                    )
                ),
                shape = badgeShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        GlassPalette.ElectricCyan.copy(alpha = 0.30f),
                        GlassPalette.AzureBlue.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.48f),
                    radius = w * 0.46f
                ),
                radius = w * 0.46f,
                center = Offset(w * 0.5f, h * 0.48f)
            )

            val boxInset = w * 0.17f
            drawRoundRect(
                color = Color.White.copy(alpha = 0.08f),
                topLeft = Offset(boxInset, boxInset),
                size = Size(w - boxInset * 2f, h - boxInset * 2f),
                cornerRadius = CornerRadius(w * 0.18f, w * 0.18f)
            )
            drawRoundRect(
                color = GlassPalette.ElectricCyan.copy(alpha = 0.45f),
                topLeft = Offset(boxInset, boxInset),
                size = Size(w - boxInset * 2f, h - boxInset * 2f),
                cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
                style = Stroke(width = w * 0.022f)
            )

            val playPath = Path().apply {
                moveTo(w * 0.36f, h * 0.27f)
                lineTo(w * 0.72f, h * 0.48f)
                lineTo(w * 0.36f, h * 0.69f)
                close()
            }
            drawPath(path = playPath, color = Color.White.copy(alpha = 0.12f))
            drawPath(
                path = playPath,
                color = Color.White.copy(alpha = 0.28f),
                style = Stroke(width = w * 0.016f, join = StrokeJoin.Round, cap = StrokeCap.Round)
            )

            val arrowPath = Path().apply {
                moveTo(w * 0.46f, h * 0.26f)
                lineTo(w * 0.54f, h * 0.26f)
                lineTo(w * 0.54f, h * 0.47f)
                lineTo(w * 0.63f, h * 0.47f)
                lineTo(w * 0.50f, h * 0.63f)
                lineTo(w * 0.37f, h * 0.47f)
                lineTo(w * 0.46f, h * 0.47f)
                close()
            }
            drawPath(
                path = arrowPath,
                brush = Brush.linearGradient(
                    colors = listOf(GlassPalette.ElectricCyan, Color(0xFF38BDF8), GlassPalette.AzureBlue),
                    start = Offset(w * 0.38f, h * 0.26f),
                    end = Offset(w * 0.62f, h * 0.63f)
                )
            )

            drawRoundRect(
                color = GlassPalette.TextPrimary,
                topLeft = Offset(w * 0.34f, h * 0.68f),
                size = Size(w * 0.32f, h * 0.048f),
                cornerRadius = CornerRadius(h * 0.024f, h * 0.024f)
            )
            drawRoundRect(
                color = GlassPalette.ElectricCyan,
                topLeft = Offset(w * 0.42f, h * 0.68f),
                size = Size(w * 0.16f, h * 0.048f),
                cornerRadius = CornerRadius(h * 0.024f, h * 0.024f)
            )
        }
    }
}

@Composable
fun HomeLayoutSelectorCard(
    selectedStyle: String,
    onSelectStyle: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        borderAccent = GlassPalette.ElectricCyan.copy(alpha = 0.55f)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.GridView,
                    contentDescription = null,
                    tint = GlassPalette.ElectricCyan,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Main Page UI Theme",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.TextPrimary
                    )
                    Text(
                        text = "Switch Explore screen layout anytime",
                        fontSize = 11.sp,
                        color = GlassPalette.TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val normalizedSelected = when (selectedStyle) {
                    "BENTO", "H2" -> "BENTO"
                    "STREAMHUB", "H3" -> "STREAMHUB"
                    else -> "AURORA"
                }
                val layouts = listOf(
                    Triple("AURORA", "Aurora Hero", "Default") to Icons.Rounded.AutoAwesome,
                    Triple("BENTO", "Bento Glass", "Dashboard") to Icons.Rounded.GridView,
                    Triple("STREAMHUB", "StreamHub", "Video Feed") to Icons.Rounded.ViewAgenda
                )
                layouts.forEach { (spec, iconVec) ->
                    val (key, title, sub) = spec
                    val isSelected = normalizedSelected == key
                    val shape = RoundedCornerShape(14.dp)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(shape)
                            .background(
                                if (isSelected) GlassPalette.ElectricCyan.copy(alpha = 0.16f)
                                else Color.White.copy(alpha = 0.05f)
                            )
                            .border(
                                width = if (isSelected) 1.4.dp else 1.dp,
                                color = if (isSelected) GlassPalette.ElectricCyan else Color.White.copy(alpha = 0.14f),
                                shape = shape
                            )
                            .clickable { onSelectStyle(key) }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = iconVec,
                            contentDescription = null,
                            tint = if (isSelected) GlassPalette.ElectricCyan else GlassPalette.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = title,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) GlassPalette.ElectricCyan else GlassPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = sub,
                            fontSize = 10.sp,
                            color = if (isSelected) GlassPalette.ElectricCyan.copy(alpha = 0.85f) else GlassPalette.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GitHubDeveloperProfileCard(
    engineVersion: String = "",
    homeThemeName: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var avatarLoaded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        GlassPalette.ElectricCyan.copy(alpha = 0.12f),
                        Color(0xFF111936).copy(alpha = 0.92f),
                        GlassPalette.NeonViolet.copy(alpha = 0.20f)
                    )
                )
            )
            .border(
                width = 1.2.dp,
                brush = Brush.linearGradient(
                    listOf(
                        GlassPalette.ElectricCyan.copy(alpha = 0.60f),
                        GlassPalette.AzureBlue.copy(alpha = 0.45f),
                        GlassPalette.NeonViolet.copy(alpha = 0.55f)
                    )
                ),
                shape = shape
            )
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    GlassPalette.ElectricCyan,
                                    GlassPalette.AzureBlue,
                                    GlassPalette.NeonViolet
                                )
                            )
                        )
                        .padding(2.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Color(0xFF090D16)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!avatarLoaded) {
                        GitHubOctocatMark(size = 24.dp, tint = GlassPalette.ElectricCyan)
                    }
                    AsyncImage(
                        model = AppConstants.GITHUB_AVATAR_URL,
                        contentDescription = "@${AppConstants.GITHUB_HANDLE}",
                        contentScale = ContentScale.Crop,
                        onSuccess = { avatarLoaded = true },
                        onError = { avatarLoaded = false },
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (avatarLoaded) 1f else 0f)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "@${AppConstants.GITHUB_HANDLE}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GlassPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(GlassPalette.ElectricCyan.copy(alpha = 0.18f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "DEV",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = GlassPalette.ElectricCyan
                            )
                        }
                    }
                    OrgShimmerText(fontSize = 11.sp, letterSpacing = 0.5.sp)
                    Text(
                        text = "Creator of ${AppConstants.APP_NAME} • Open Source (arm64-v8a)",
                        fontSize = 11.sp,
                        color = GlassPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0D1117).copy(alpha = 0.85f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                        .clickable {
                            UrlAndFileUtils.openExternalUrl(context, AppConstants.GITHUB_PROFILE_URL)
                        }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = GlassPalette.TextPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Profile",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.TextPrimary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = GlassPalette.TextSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(GlassPalette.ElectricCyan.copy(alpha = 0.18f))
                        .border(1.dp, GlassPalette.ElectricCyan.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .clickable {
                            UrlAndFileUtils.openExternalUrl(context, AppConstants.GITHUB_RELEASES_URL)
                        }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = GlassPalette.ElectricCyan,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Repo / APK",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlassPalette.ElectricCyan
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = GlassPalette.ElectricCyan,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            // Bug Report via Official Gmail App (pre-filled letter)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(GlassPalette.CoralAccent.copy(alpha = 0.14f))
                    .border(1.dp, GlassPalette.CoralAccent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .clickable {
                        UrlAndFileUtils.openBugReportInGmail(
                            context = context,
                            engineVersion = engineVersion,
                            homeTheme = homeThemeName
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.BugReport,
                    contentDescription = null,
                    tint = GlassPalette.CoralAccent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Report App Bug / Feedback (Gmail)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlassPalette.TextPrimary
                )
                Spacer(modifier = Modifier.width(5.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = GlassPalette.CoralAccent,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}
