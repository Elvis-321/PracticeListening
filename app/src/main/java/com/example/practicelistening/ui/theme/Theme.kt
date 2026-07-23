package com.example.practicelistening.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.practicelistening.domain.model.ThemeMode
import com.example.practicelistening.domain.model.ThemePalette
import com.example.practicelistening.domain.model.ThemePreference

data class AppThemeColors(
    val cardColors: List<Color>,
    val cardContentColor: Color
)

private val LocalAppThemeColors = staticCompositionLocalOf {
    AppThemeColors(
        cardColors = listOf(Color.White),
        cardContentColor = Color.Black
    )
}

object AppTheme {
    val colors: AppThemeColors
        @Composable
        get() = LocalAppThemeColors.current
}

fun ThemePalette.previewColors(dark: Boolean): List<Color> {
    val scheme = colorSchemeFor(this, dark)
    return listOf(
        scheme.primary,
        scheme.surfaceContainer,
        scheme.background
    )
}

private val LightGreenColorScheme = lightColorScheme(
    primary = Color(0xFF0B6B57),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC5EDE1),
    onPrimaryContainer = Color(0xFF073B31),
    secondary = Color(0xFF4C635B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2E8E0),
    onSecondaryContainer = Color(0xFF203730),
    tertiary = Color(0xFF5C642F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE1E9AA),
    onTertiaryContainer = Color(0xFF303709),
    background = Color(0xFFF5FAF8),
    onBackground = Color(0xFF17201D),
    surface = Color(0xFFFBFDFC),
    onSurface = Color(0xFF17201D),
    surfaceVariant = Color(0xFFDEE9E4),
    onSurfaceVariant = Color(0xFF3F4945),
    surfaceContainer = Color(0xFFEAF3EF),
    outline = Color(0xFF707A75)
)

private val DarkGreenColorScheme = darkColorScheme(
    primary = Color(0xFF176B59),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB5E5D8),
    onPrimaryContainer = Color(0xFF073B31),
    secondary = Color(0xFFAFCFC4),
    onSecondary = Color(0xFF18362E),
    secondaryContainer = Color(0xFF294B41),
    onSecondaryContainer = Color(0xFFD2E8E0),
    tertiary = Color(0xFFC4CC8F),
    onTertiary = Color(0xFF2D3408),
    tertiaryContainer = Color(0xFF454D1B),
    onTertiaryContainer = Color(0xFFE1E9AA),
    background = Color(0xFF0C1714),
    onBackground = Color(0xFFE0E9E5),
    surface = Color(0xFF111D19),
    onSurface = Color(0xFFE0E9E5),
    surfaceVariant = Color(0xFF273A34),
    onSurfaceVariant = Color(0xFFBECAC5),
    surfaceContainer = Color(0xFF182722),
    outline = Color(0xFF89948F)
)

private val LightBlueColorScheme = lightColorScheme(
    primary = Color(0xFF285F9E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E7FF),
    onPrimaryContainer = Color(0xFF0D355F),
    secondary = Color(0xFF52647A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9E6F8),
    onSecondaryContainer = Color(0xFF25364A),
    tertiary = Color(0xFF52629A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDEE1FF),
    onTertiaryContainer = Color(0xFF283467),
    background = Color(0xFFF5F9FE),
    onBackground = Color(0xFF17202A),
    surface = Color(0xFFFBFCFF),
    onSurface = Color(0xFF17202A),
    surfaceVariant = Color(0xFFE0E8F2),
    onSurfaceVariant = Color(0xFF414952),
    surfaceContainer = Color(0xFFEAF1FA),
    outline = Color(0xFF727A84)
)

private val DarkBlueColorScheme = darkColorScheme(
    primary = Color(0xFF285D94),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8DFFF),
    onPrimaryContainer = Color(0xFF0D355F),
    secondary = Color(0xFFB8C8DE),
    onSecondary = Color(0xFF23364B),
    secondaryContainer = Color(0xFF354A62),
    onSecondaryContainer = Color(0xFFD9E6F8),
    tertiary = Color(0xFFBEC4F2),
    onTertiary = Color(0xFF283467),
    tertiaryContainer = Color(0xFF414A7C),
    onTertiaryContainer = Color(0xFFDEE1FF),
    background = Color(0xFF0C1520),
    onBackground = Color(0xFFDFE7F1),
    surface = Color(0xFF111B27),
    onSurface = Color(0xFFDFE7F1),
    surfaceVariant = Color(0xFF293746),
    onSurfaceVariant = Color(0xFFC0C8D2),
    surfaceContainer = Color(0xFF192533),
    outline = Color(0xFF8A939E)
)

private val LightPlumColorScheme = lightColorScheme(
    primary = Color(0xFF76517C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF6D8FA),
    onPrimaryContainer = Color(0xFF45234B),
    secondary = Color(0xFF6A596B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF2DDF1),
    onSecondaryContainer = Color(0xFF3C2D3D),
    tertiary = Color(0xFF805158),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDADD),
    onTertiaryContainer = Color(0xFF4B252B),
    background = Color(0xFFFCF7FC),
    onBackground = Color(0xFF211A21),
    surface = Color(0xFFFFFBFF),
    onSurface = Color(0xFF211A21),
    surfaceVariant = Color(0xFFEEE5ED),
    onSurfaceVariant = Color(0xFF4E454E),
    surfaceContainer = Color(0xFFF6EDF5),
    outline = Color(0xFF807580)
)

private val DarkPlumColorScheme = darkColorScheme(
    primary = Color(0xFF704777),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFECCCEF),
    onPrimaryContainer = Color(0xFF45234B),
    secondary = Color(0xFFD5C1D3),
    onSecondary = Color(0xFF3A2C3B),
    secondaryContainer = Color(0xFF514353),
    onSecondaryContainer = Color(0xFFF2DDF1),
    tertiary = Color(0xFFE4BBC0),
    onTertiary = Color(0xFF48272C),
    tertiaryContainer = Color(0xFF613D43),
    onTertiaryContainer = Color(0xFFFFDADD),
    background = Color(0xFF1B141C),
    onBackground = Color(0xFFECE3EB),
    surface = Color(0xFF221A23),
    onSurface = Color(0xFFECE3EB),
    surfaceVariant = Color(0xFF3D323E),
    onSurfaceVariant = Color(0xFFD0C4CF),
    surfaceContainer = Color(0xFF2A202B),
    outline = Color(0xFF998D98)
)

private val LightGreenCardColors = listOf(
    Color(0xFFDDF1EA),
    Color(0xFFE4F2DF),
    Color(0xFFDCEFED),
    Color(0xFFEDF1D8),
    Color(0xFFE4ECE4)
)

private val DarkGreenCardColors = listOf(
    Color(0xFF18352E),
    Color(0xFF253925),
    Color(0xFF18363A),
    Color(0xFF34391F),
    Color(0xFF27342C)
)

private val LightBlueCardColors = listOf(
    Color(0xFFE0EBF8),
    Color(0xFFE2F0F6),
    Color(0xFFE8E7F6),
    Color(0xFFDDEEF0),
    Color(0xFFEBEFF8)
)

private val DarkBlueCardColors = listOf(
    Color(0xFF1B3047),
    Color(0xFF1D3540),
    Color(0xFF292D4B),
    Color(0xFF19383D),
    Color(0xFF283344)
)

private val LightPlumCardColors = listOf(
    Color(0xFFF0E2F0),
    Color(0xFFF6E3EB),
    Color(0xFFEAE3F3),
    Color(0xFFF3E7DF),
    Color(0xFFECE5ED)
)

private val DarkPlumCardColors = listOf(
    Color(0xFF38283A),
    Color(0xFF402832),
    Color(0xFF302B46),
    Color(0xFF402E29),
    Color(0xFF352D39)
)

private fun colorSchemeFor(
    palette: ThemePalette,
    dark: Boolean
): ColorScheme = when (palette) {
    ThemePalette.Green -> if (dark) DarkGreenColorScheme else LightGreenColorScheme
    ThemePalette.Blue -> if (dark) DarkBlueColorScheme else LightBlueColorScheme
    ThemePalette.Plum -> if (dark) DarkPlumColorScheme else LightPlumColorScheme
}

private fun appThemeColorsFor(
    palette: ThemePalette,
    dark: Boolean,
    colorScheme: ColorScheme
): AppThemeColors {
    val cardColors = when (palette) {
        ThemePalette.Green -> if (dark) DarkGreenCardColors else LightGreenCardColors
        ThemePalette.Blue -> if (dark) DarkBlueCardColors else LightBlueCardColors
        ThemePalette.Plum -> if (dark) DarkPlumCardColors else LightPlumCardColors
    }
    return AppThemeColors(
        cardColors = cardColors,
        cardContentColor = colorScheme.onSurface
    )
}

@Composable
fun PracticeListeningTheme(
    preference: ThemePreference = ThemePreference(),
    content: @Composable () -> Unit
) {
    val dark = when (preference.mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val colorScheme = colorSchemeFor(preference.palette, dark)
    val appThemeColors = appThemeColorsFor(preference.palette, dark, colorScheme)
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                show(WindowInsetsCompat.Type.statusBars())
                isAppearanceLightStatusBars = colorScheme.background.luminance() > 0.5f
            }
        }
    }

    CompositionLocalProvider(LocalAppThemeColors provides appThemeColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
