package com.cleanlauncher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class IconSize(val sizeDp: Int) {
    SMALL(48),
    MEDIUM(56),
    LARGE(64);

    companion object {
        fun fromName(name: String?): IconSize = entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

/** The shape the app icons are drawn with. */
enum class IconShape {
    /** The iOS shape: a rounded square. */
    SQUIRCLE,

    /** A circle. */
    CIRCLE,

    /** A soft rounded square. */
    ROUNDED;

    companion object {
        fun fromName(name: String?): IconShape =
            entries.firstOrNull { it.name == name } ?: SQUIRCLE
    }
}

/** The shape the icons use. The user can pick one in the settings. */
val LocalIconShape = staticCompositionLocalOf { IconShape.SQUIRCLE }

/** Colours for content drawn directly over the wallpaper. */
data class LauncherPalette(
    val scrimTop: Color,
    val scrimMid: Color,
    val scrimBottom: Color,
    val onWallpaper: Color,
    val onWallpaperMuted: Color,
    val pill: Color,
    /** The colour of the floating bars, for example the selection bar. */
    val glass: Color,
)

private val DarkPalette = LauncherPalette(
    scrimTop = Color(0x99000000),
    scrimMid = Color(0x33000000),
    scrimBottom = Color(0xB3000000),
    onWallpaper = Color.White,
    onWallpaperMuted = Color.White.copy(alpha = 0.72f),
    pill = Color.White.copy(alpha = 0.10f),
    glass = Color.White.copy(alpha = 0.14f),
)

private val LightPalette = LauncherPalette(
    scrimTop = Color(0xB3FFFFFF),
    scrimMid = Color(0x66FFFFFF),
    scrimBottom = Color(0xE6FFFFFF),
    onWallpaper = Color(0xFF10151C),
    onWallpaperMuted = Color(0xFF10151C).copy(alpha = 0.70f),
    pill = Color.Black.copy(alpha = 0.06f),
    glass = Color.Black.copy(alpha = 0.08f),
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }

private val LauncherDarkColors = darkColorScheme(
    primary = Color(0xFF6EE7B7),
    onPrimary = Color(0xFF00281C),
    background = Color(0xFF0B0E13),
    onBackground = Color(0xFFF2F4F7),
    surface = Color(0xFF12161D),
    onSurface = Color(0xFFF2F4F7),
    surfaceVariant = Color(0xFF1C222B),
    onSurfaceVariant = Color(0xFFB6C0CC),
    outline = Color(0xFF3A4350),
)

private val LauncherLightColors = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color.White,
    background = Color(0xFFF6F7F9),
    onBackground = Color(0xFF10151C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF10151C),
    surfaceVariant = Color(0xFFE8EBEF),
    onSurfaceVariant = Color(0xFF4A5562),
    outline = Color(0xFFC8CDD4),
)

private val LauncherTypography = Typography(
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun CleanLauncherTheme(
    lightTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val palette = if (lightTheme) LightPalette else DarkPalette
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(
            colorScheme = if (lightTheme) LauncherLightColors else LauncherDarkColors,
            typography = LauncherTypography,
            content = content,
        )
    }
}
