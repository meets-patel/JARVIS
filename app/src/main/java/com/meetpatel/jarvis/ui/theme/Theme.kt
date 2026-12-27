package com.meetpatel.jarvis.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.meetpatel.jarvis.data.prefs.FontScaleOption
import com.meetpatel.jarvis.data.prefs.ThemeMode

@Immutable
data class JarvisColors(
    val isDark: Boolean,
    val background: Color,
    val backgroundBottom: Color,
    val surface: Color,
    val glass: Color,
    val glassBorder: Color,
    val accent: Color,
    val accentAlt: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val thinking: Color
)

private val DarkJarvisColors = JarvisColors(
    isDark = true,
    background = NavyVoid,
    backgroundBottom = NavyDeep,
    surface = NavySurface,
    glass = NavyGlass,
    glassBorder = BorderGlassDark,
    accent = CyanCore,
    accentAlt = BlueElectric,
    textPrimary = TextPrimaryDark,
    textSecondary = TextSecondaryDark,
    success = EmeraldSpeak,
    warning = AmberWarn,
    error = CrimsonError,
    thinking = VioletThink
)

private val LightJarvisColors = JarvisColors(
    isDark = false,
    background = LightBg,
    backgroundBottom = Color(0xFFE3ECF8),
    surface = LightSurface,
    glass = LightGlass,
    glassBorder = BorderGlassLight,
    accent = CyanLightAccent,
    accentAlt = BlueLightAccent,
    textPrimary = TextPrimaryLight,
    textSecondary = TextSecondaryLight,
    success = Color(0xFF008A48),
    warning = Color(0xFFB26A00),
    error = Color(0xFFC62828),
    thinking = Color(0xFF5E35B1)
)

val LocalJarvisColors = staticCompositionLocalOf { DarkJarvisColors }

private val DarkMaterialScheme = darkColorScheme(
    primary = CyanCore,
    onPrimary = NavyVoid,
    secondary = BlueElectric,
    onSecondary = Color.White,
    background = NavyVoid,
    onBackground = TextPrimaryDark,
    surface = NavySurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = NavyGlassLight,
    onSurfaceVariant = TextSecondaryDark,
    error = CrimsonError,
    outline = BorderGlassDark
)

private val LightMaterialScheme = lightColorScheme(
    primary = CyanLightAccent,
    onPrimary = Color.White,
    secondary = BlueLightAccent,
    onSecondary = Color.White,
    background = LightBg,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = Color(0xFFE5EEF9),
    onSurfaceVariant = TextSecondaryLight,
    error = Color(0xFFC62828),
    outline = BorderGlassLight
)

@Composable
fun JarvisTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    fontScale: FontScaleOption = FontScaleOption.NORMAL,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val jarvisColors = if (isDark) DarkJarvisColors else LightJarvisColors
    val materialScheme = if (isDark) DarkMaterialScheme else LightMaterialScheme
    val baseDensity = LocalDensity.current

    CompositionLocalProvider(
        LocalJarvisColors provides jarvisColors,
        LocalDensity provides Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale * fontScale.scale
        )
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = JarvisTypography,
            content = content
        )
    }
}

object JarvisThemeAccess {
    val colors: JarvisColors
        @Composable get() = LocalJarvisColors.current
}
