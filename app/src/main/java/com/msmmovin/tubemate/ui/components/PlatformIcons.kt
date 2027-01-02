package com.msmmovin.tubemate.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.msmmovin.tubemate.data.model.SavedSite
import java.io.File

data class PresetSiteIconSpec(
    val key: String,
    val label: String,
    val colorHex: Long
)

val PRESET_SITE_ICONS = listOf(
    PresetSiteIconSpec("preset_video", "Video", 0xFF00F5D4),
    PresetSiteIconSpec("preset_music", "Music", 0xFFEC4899),
    PresetSiteIconSpec("preset_social", "Social", 0xFF38BDF8),
    PresetSiteIconSpec("preset_globe", "Web", 0xFF3B82F6),
    PresetSiteIconSpec("preset_star", "Star", 0xFFF59E0B)
)

fun resolveSiteIconKey(site: SavedSite): String {
    if (site.iconKey.isNotBlank()) return site.iconKey
    val url = site.url.lowercase()
    val name = site.name.lowercase()
    return when {
        site.id == "yt" || ("youtube.com" in url && "music." !in url) || name == "youtube" -> "yt"
        site.id == "google" || "google." in url || name == "google" -> "google"
        site.id == "ytm" || "music.youtube.com" in url || name == "yt music" -> "ytm"
        site.id == "ig" || "instagram.com" in url || name == "instagram" -> "ig"
        site.id == "x" || "x.com" in url || "twitter.com" in url || "twitter" in name -> "x"
        site.id == "fb" || "facebook.com" in url || name == "facebook" -> "fb"
        site.id == "tt" || "tiktok.com" in url || name == "tiktok" -> "tt"
        else -> "preset_globe"
    }
}

@Composable
fun PlatformLogoBadge(
    site: SavedSite,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val customFile = site.customIconPath.takeIf { it.isNotBlank() }?.let(::File)
    if (customFile != null && customFile.exists()) {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(size * 0.28f))
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(size * 0.28f))
        ) {
            AsyncImage(
                model = customFile,
                contentDescription = site.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    PlatformLogoByKey(
        iconKey = resolveSiteIconKey(site),
        fallbackLabel = site.name,
        accentHex = site.accentHex,
        size = size,
        modifier = modifier
    )
}

@Composable
fun PlatformLogoByKey(
    iconKey: String,
    fallbackLabel: String = "",
    accentHex: Long = 0xFF00F5D4,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    when (iconKey) {
        "yt" -> YouTubeBrandLogo(size = size, modifier = modifier)
        "google" -> GoogleBrandLogo(size = size, modifier = modifier)
        "ytm" -> YouTubeMusicBrandLogo(size = size, modifier = modifier)
        "ig" -> InstagramBrandLogo(size = size, modifier = modifier)
        "x" -> XBrandLogo(size = size, modifier = modifier)
        "fb" -> FacebookBrandLogo(size = size, modifier = modifier)
        "tt" -> TikTokBrandLogo(size = size, modifier = modifier)
        "preset_video", "preset_music", "preset_social", "preset_globe", "preset_star" ->
            PresetGeneratedIcon(iconKey = iconKey, size = size, modifier = modifier)
        else -> {
            val accent = Color(accentHex)
            Box(
                modifier = modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.22f))
                    .border(1.dp, accent.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (fallbackLabel.isNotBlank()) {
                    Text(
                        text = fallbackLabel.take(2).uppercase(),
                        fontSize = (size.value * 0.32f).sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(size * 0.58f)
                    )
                }
            }
        }
    }
}

@Composable
fun PresetGeneratedIcon(
    iconKey: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val (colors, iconVector, contentDesc) = when (iconKey) {
        "preset_video" -> Triple(
            listOf(Color(0xFF00F5D4), Color(0xFF0EA5E9)),
            Icons.Rounded.PlayArrow,
            "Video Preset"
        )
        "preset_music" -> Triple(
            listOf(Color(0xFFEC4899), Color(0xFF8B5CF6)),
            Icons.Rounded.MusicNote,
            "Music Preset"
        )
        "preset_social" -> Triple(
            listOf(Color(0xFF38BDF8), Color(0xFF6366F1)),
            Icons.Rounded.Share,
            "Social Preset"
        )
        "preset_star" -> Triple(
            listOf(Color(0xFFF59E0B), Color(0xFFEF4444)),
            Icons.Rounded.Star,
            "Favorite Preset"
        )
        else -> Triple(
            listOf(Color(0xFF3B82F6), Color(0xFF06B6D4)),
            Icons.Rounded.Public,
            "Web Preset"
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = iconVector,
            contentDescription = contentDesc,
            tint = Color.White,
            modifier = Modifier.size(size * 0.56f)
        )
    }
}

@Composable
private fun YouTubeBrandLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val rectTop = h * 0.14f
        val rectH = h * 0.72f
        drawRoundRect(
            color = Color(0xFFFF0033),
            topLeft = Offset(0f, rectTop),
            size = Size(w, rectH),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f)
        )
        val triangle = Path().apply {
            moveTo(w * 0.40f, h * 0.33f)
            lineTo(w * 0.70f, h * 0.50f)
            lineTo(w * 0.40f, h * 0.67f)
            close()
        }
        drawPath(path = triangle, color = Color.White)
    }
}

@Composable
private fun GoogleBrandLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val corner = w * 0.28f
        drawRoundRect(
            color = Color.White,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(corner, corner)
        )

        val cx = w * 0.5f
        val cy = h * 0.5f
        val r = w * 0.255f
        val sw = w * 0.145f
        val arcTopLeft = Offset(cx - r, cy - r)
        val arcSize = Size(r * 2f, r * 2f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Butt)

        // Red (top-left -> top-right)
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 212f,
            sweepAngle = 108f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = stroke
        )
        // Yellow (left)
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 144f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = stroke
        )
        // Green (bottom)
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 44f,
            sweepAngle = 102f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = stroke
        )
        // Blue (right lower curve + crossbar)
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -5f,
            sweepAngle = 52f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = stroke
        )
        drawRect(
            color = Color(0xFF4285F4),
            topLeft = Offset(cx - sw * 0.04f, cy - sw * 0.42f),
            size = Size(r + sw * 0.52f, sw * 0.86f)
        )
    }
}

@Composable
private fun YouTubeMusicBrandLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(color = Color(0xFFFF0033), radius = w * 0.48f)
        drawCircle(
            color = Color.White,
            radius = w * 0.29f,
            style = Stroke(width = w * 0.06f)
        )
        val triangle = Path().apply {
            moveTo(w * 0.43f, h * 0.37f)
            lineTo(w * 0.65f, h * 0.50f)
            lineTo(w * 0.43f, h * 0.63f)
            close()
        }
        drawPath(path = triangle, color = Color.White)
    }
}

@Composable
private fun InstagramBrandLogo(size: Dp, modifier: Modifier = Modifier) {
    val igColors = listOf(
        Color(0xFFFEDA75),
        Color(0xFFFA7E1E),
        Color(0xFFD62976),
        Color(0xFF962FBF),
        Color(0xFF4F5BD5)
    )
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val brush = Brush.linearGradient(
            colors = igColors,
            start = Offset(0f, h),
            end = Offset(w, 0f)
        )
        drawRoundRect(
            brush = brush,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(w * 0.28f, w * 0.28f)
        )
        val pad = w * 0.19f
        val innerSize = w - pad * 2f
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(pad, pad),
            size = Size(innerSize, innerSize),
            cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
            style = Stroke(width = w * 0.075f)
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.155f,
            style = Stroke(width = w * 0.075f)
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.048f,
            center = Offset(w * 0.70f, h * 0.30f)
        )
    }
}

@Composable
private fun XBrandLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRoundRect(
            color = Color(0xFF0A0F1A),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(w * 0.26f, w * 0.26f)
        )
        drawRoundRect(
            color = Color(0xFF38BDF8).copy(alpha = 0.55f),
            topLeft = Offset(w * 0.02f, h * 0.02f),
            size = Size(w * 0.96f, h * 0.96f),
            cornerRadius = CornerRadius(w * 0.25f, w * 0.25f),
            style = Stroke(width = w * 0.04f)
        )
        val stroke = w * 0.11f
        // Primary diagonal
        drawLine(
            color = Color.White,
            start = Offset(w * 0.26f, h * 0.24f),
            end = Offset(w * 0.74f, h * 0.76f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        // Secondary diagonal
        drawLine(
            color = Color.White,
            start = Offset(w * 0.74f, h * 0.24f),
            end = Offset(w * 0.26f, h * 0.76f),
            strokeWidth = stroke * 0.78f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun FacebookBrandLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(color = Color(0xFF1877F2), radius = w * 0.48f)
        val stemPath = Path().apply {
            moveTo(w * 0.50f, h * 0.88f)
            lineTo(w * 0.50f, h * 0.36f)
            cubicTo(
                w * 0.50f, h * 0.23f,
                w * 0.57f, h * 0.19f,
                w * 0.70f, h * 0.20f
            )
        }
        drawPath(
            path = stemPath,
            color = Color.White,
            style = Stroke(width = w * 0.13f, cap = StrokeCap.Butt, join = StrokeJoin.Round)
        )
        drawLine(
            color = Color.White,
            start = Offset(w * 0.36f, h * 0.50f),
            end = Offset(w * 0.68f, h * 0.50f),
            strokeWidth = w * 0.12f,
            cap = StrokeCap.Butt
        )
    }
}

@Composable
private fun TikTokBrandLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRoundRect(
            color = Color(0xFF0B1120),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(w * 0.28f, w * 0.28f)
        )
        drawRoundRect(
            color = Color(0xFF00F5D4).copy(alpha = 0.45f),
            topLeft = Offset(w * 0.02f, h * 0.02f),
            size = Size(w * 0.96f, h * 0.96f),
            cornerRadius = CornerRadius(w * 0.27f, w * 0.27f),
            style = Stroke(width = w * 0.038f)
        )

        fun drawNote(dx: Float, dy: Float, tint: Color) {
            drawCircle(
                color = tint,
                radius = w * 0.13f,
                center = Offset(w * 0.42f + dx, h * 0.66f + dy),
                style = Stroke(width = w * 0.085f)
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.55f + dx, h * 0.66f + dy),
                end = Offset(w * 0.55f + dx, h * 0.26f + dy),
                strokeWidth = w * 0.09f,
                cap = StrokeCap.Round
            )
            val flag = Path().apply {
                moveTo(w * 0.55f + dx, h * 0.27f + dy)
                quadraticTo(
                    w * 0.60f + dx, h * 0.40f + dy,
                    w * 0.74f + dx, h * 0.41f + dy
                )
            }
            drawPath(
                path = flag,
                color = tint,
                style = Stroke(width = w * 0.085f, cap = StrokeCap.Round)
            )
        }

        drawNote(-w * 0.03f, -h * 0.02f, Color(0xFF00F2EA))
        drawNote(w * 0.03f, h * 0.02f, Color(0xFFFF0050))
        drawNote(0f, 0f, Color.White)
    }
}

@Composable
fun GitHubOctocatMark(
    size: Dp = 24.dp,
    tint: Color = Color.White,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Octocat silhouette (head, pointed ears, shoulder torso, and curling left tail)
        val catPath = Path().apply {
            // Left ear peak -> top head -> right ear peak
            moveTo(w * 0.27f, h * 0.16f)
            quadraticTo(w * 0.36f, h * 0.19f, w * 0.42f, h * 0.26f)
            quadraticTo(w * 0.50f, h * 0.23f, w * 0.58f, h * 0.26f)
            quadraticTo(w * 0.64f, h * 0.19f, w * 0.73f, h * 0.16f)
            // Right ear -> cheek -> jaw
            quadraticTo(w * 0.79f, h * 0.27f, w * 0.76f, h * 0.37f)
            cubicTo(
                w * 0.85f, h * 0.48f,
                w * 0.82f, h * 0.65f,
                w * 0.63f, h * 0.70f
            )
            // Right torso to bottom
            cubicTo(
                w * 0.67f, h * 0.76f,
                w * 0.66f, h * 0.85f,
                w * 0.66f, h * 0.94f
            )
            lineTo(w * 0.36f, h * 0.94f)
            // Left torso + curling tail on left side
            lineTo(w * 0.36f, h * 0.83f)
            cubicTo(
                w * 0.25f, h * 0.86f,
                w * 0.18f, h * 0.76f,
                w * 0.13f, h * 0.71f
            )
            cubicTo(
                w * 0.18f, h * 0.70f,
                w * 0.23f, h * 0.76f,
                w * 0.29f, h * 0.77f
            )
            cubicTo(
                w * 0.33f, h * 0.78f,
                w * 0.36f, h * 0.74f,
                w * 0.37f, h * 0.70f
            )
            // Left jaw -> cheek -> back to left ear
            cubicTo(
                w * 0.18f, h * 0.65f,
                w * 0.15f, h * 0.48f,
                w * 0.24f, h * 0.37f
            )
            quadraticTo(w * 0.21f, h * 0.27f, w * 0.27f, h * 0.16f)
            close()
        }
        drawPath(path = catPath, color = tint)
    }
}
