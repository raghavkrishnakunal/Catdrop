package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemePreference

@Immutable
data class CatdropExtendedColors(
    val border: Color,
    val borderStrong: Color,
    val surfaceMuted: Color,
    val surfaceSubtle: Color,
    val textMuted: Color,
    val success: Color,
    val successBg: Color,
    val error: Color,
    val errorBg: Color,
    val neutralBg: Color,
    val accentTint: Color,
    val isDark: Boolean
)

val LocalCatdropColors = staticCompositionLocalOf {
    CatdropExtendedColors(
        border = LightBorder,
        borderStrong = LightBorderStrong,
        surfaceMuted = LightSurfaceMuted,
        surfaceSubtle = LightSurfaceSubtle,
        textMuted = LightTextMuted,
        success = StatusSuccessLight,
        successBg = StatusSuccessBgLight,
        error = StatusErrorLight,
        errorBg = StatusErrorBgLight,
        neutralBg = StatusNeutralBgLight,
        accentTint = IndigoTintLight,
        isDark = false
    )
}

private val LightColorScheme = lightColorScheme(
    primary = IndigoAccent,
    onPrimary = Color.White,
    primaryContainer = IndigoTintLight,
    onPrimaryContainer = IndigoAccent,
    secondary = LightTextSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceSubtle,
    onSecondaryContainer = LightTextPrimary,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceMuted,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = StatusErrorLight,
    onError = Color.White,
    errorContainer = StatusErrorBgLight,
    onErrorContainer = StatusErrorLight
)

private val DarkColorScheme = darkColorScheme(
    primary = IndigoAccentDark,
    onPrimary = Color.White,
    primaryContainer = IndigoTintDark,
    onPrimaryContainer = Color(0xFFC7D2FE),
    secondary = DarkTextSecondary,
    onSecondary = Color.Black,
    secondaryContainer = DarkSurfaceSubtle,
    onSecondaryContainer = DarkTextPrimary,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceMuted,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = StatusErrorDark,
    onError = Color.Black,
    errorContainer = StatusErrorBgDark,
    onErrorContainer = StatusErrorDark
)

val CatdropShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(12.dp)
)

val CatdropRadius = RoundedCornerShape(10.dp)

@Composable
fun CatdropTheme(
    themePreference: ThemePreference = ThemePreference.LIGHT,
    content: @Composable () -> Unit
) {
    val useDark = when (themePreference) {
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val extendedColors = if (useDark) {
        CatdropExtendedColors(
            border = DarkBorder,
            borderStrong = DarkBorderStrong,
            surfaceMuted = DarkSurfaceMuted,
            surfaceSubtle = DarkSurfaceSubtle,
            textMuted = DarkTextMuted,
            success = StatusSuccessDark,
            successBg = StatusSuccessBgDark,
            error = StatusErrorDark,
            errorBg = StatusErrorBgDark,
            neutralBg = StatusNeutralBgDark,
            accentTint = IndigoTintDark,
            isDark = true
        )
    } else {
        CatdropExtendedColors(
            border = LightBorder,
            borderStrong = LightBorderStrong,
            surfaceMuted = LightSurfaceMuted,
            surfaceSubtle = LightSurfaceSubtle,
            textMuted = LightTextMuted,
            success = StatusSuccessLight,
            successBg = StatusSuccessBgLight,
            error = StatusErrorLight,
            errorBg = StatusErrorBgLight,
            neutralBg = StatusNeutralBgLight,
            accentTint = IndigoTintLight,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalCatdropColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CatdropTypography,
            shapes = CatdropShapes,
            content = content
        )
    }
}
