package com.example.practicelistening.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.practicelistening.domain.model.ThemeVariant

val ThemeVariant.previewColors: List<Color>
    get() = when (this) {
        ThemeVariant.LightBlue -> listOf(
            LightBlueColorScheme.primary,
            LightBlueColorScheme.secondary,
            LightBlueColorScheme.background
        )
        ThemeVariant.LightGreen -> listOf(
            LightGreenColorScheme.primary,
            LightGreenColorScheme.secondary,
            LightGreenColorScheme.background
        )
        ThemeVariant.LightOrange -> listOf(
            LightOrangeColorScheme.primary,
            LightOrangeColorScheme.secondary,
            LightOrangeColorScheme.background
        )
        ThemeVariant.DarkPurple -> listOf(
            DarkPurpleColorScheme.primary,
            DarkPurpleColorScheme.secondary,
            DarkPurpleColorScheme.background
        )
        ThemeVariant.DarkTeal -> listOf(
            DarkTealColorScheme.primary,
            DarkTealColorScheme.secondary,
            DarkTealColorScheme.background
        )
    }

private val LightBlueColorScheme = lightColorScheme(
    primary = Color(0xFF1565C0),
    secondary = Color(0xFF42A5F5),
    tertiary = Color(0xFF00897B),
    background = Color(0xFFF5F9FF),
    surface = Color(0xFFF5F9FF),
    surfaceVariant = Color(0xFFE3F2FD),
    surfaceContainer = Color(0xFFEAF4FC)
)

private val LightGreenColorScheme = lightColorScheme(
    primary = Color(0xFF2E7D32),
    secondary = Color(0xFF66BB6A),
    tertiary = Color(0xFF558B2F),
    background = Color(0xFFF4FBF4),
    surface = Color(0xFFF4FBF4),
    surfaceVariant = Color(0xFFE1F0E1),
    surfaceContainer = Color(0xFFE9F6E9)
)

private val LightOrangeColorScheme = lightColorScheme(
    primary = Color(0xFFE65100),
    secondary = Color(0xFFFF9800),
    tertiary = Color(0xFF8D6E63),
    background = Color(0xFFFFF8F2),
    surface = Color(0xFFFFF8F2),
    surfaceVariant = Color(0xFFFFE7D2),
    surfaceContainer = Color(0xFFFFF0E3)
)

private val DarkPurpleColorScheme = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    secondary = Color(0xFFCCC2DC),
    tertiary = Color(0xFFEFB8C8),
    background = Color(0xFF211F26),
    surface = Color(0xFF211F26),
    surfaceVariant = Color(0xFF35313D),
    surfaceContainer = Color(0xFF2B2930)
)

private val DarkTealColorScheme = darkColorScheme(
    primary = Color(0xFF80CBC4),
    secondary = Color(0xFF80DEEA),
    tertiary = Color(0xFFA5D6A7),
    background = Color(0xFF1A2524),
    surface = Color(0xFF1A2524),
    surfaceVariant = Color(0xFF293B39),
    surfaceContainer = Color(0xFF22312F)
)

@Composable
fun PracticeListeningTheme(
    themeVariant: ThemeVariant = ThemeVariant.LightBlue,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeVariant) {
        ThemeVariant.LightBlue -> LightBlueColorScheme
        ThemeVariant.LightGreen -> LightGreenColorScheme
        ThemeVariant.LightOrange -> LightOrangeColorScheme
        ThemeVariant.DarkPurple -> DarkPurpleColorScheme
        ThemeVariant.DarkTeal -> DarkTealColorScheme
    }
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

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
