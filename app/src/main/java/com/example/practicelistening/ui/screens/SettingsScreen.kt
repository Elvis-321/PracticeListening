package com.example.practicelistening.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.practicelistening.ui.theme.ThemeVariant
import com.example.practicelistening.ui.theme.AppSpacing

private val lightThemes = listOf(
    ThemeVariant.LightBlue,
    ThemeVariant.LightGreen,
    ThemeVariant.LightOrange
)

private val darkThemes = listOf(
    ThemeVariant.DarkPurple,
    ThemeVariant.DarkTeal
)

@Composable
fun SettingsScreen(
    selectedTheme: ThemeVariant,
    onThemeSelected: (ThemeVariant) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = AppSpacing.screenContent,
            vertical = AppSpacing.itemGap
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sectionGap)
    ) {
        item {
            Text("Ajustes", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(AppSpacing.sectionGap))
            Text("Temas", style = MaterialTheme.typography.titleLarge)
        }
        item {
            ThemeGroup("Claro", lightThemes, selectedTheme, onThemeSelected)
        }
        item {
            ThemeGroup("Oscuro", darkThemes, selectedTheme, onThemeSelected)
        }
    }
}

@Composable
private fun ThemeGroup(
    title: String,
    themes: List<ThemeVariant>,
    selectedTheme: ThemeVariant,
    onThemeSelected: (ThemeVariant) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        themes.forEach { theme ->
            ThemeOption(
                theme = theme,
                selected = theme == selectedTheme,
                onClick = { onThemeSelected(theme) }
            )
        }
    }
}

@Composable
private fun ThemeOption(theme: ThemeVariant, selected: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.cardContent),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ThemePreview(theme)
            Text(
                text = theme.label,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = AppSpacing.cardContent),
                style = MaterialTheme.typography.bodyLarge
            )
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}

@Composable
private fun ThemePreview(theme: ThemeVariant) {
    val colors = when (theme) {
        ThemeVariant.LightBlue -> listOf(Color(0xFF1565C0), Color(0xFF42A5F5), Color(0xFFF5F9FF))
        ThemeVariant.LightGreen -> listOf(Color(0xFF2E7D32), Color(0xFF66BB6A), Color(0xFFF4FBF4))
        ThemeVariant.LightOrange -> listOf(Color(0xFFE65100), Color(0xFFFF9800), Color(0xFFFFF8F2))
        ThemeVariant.DarkPurple -> listOf(Color(0xFFD0BCFF), Color(0xFFCCC2DC), Color(0xFF211F26))
        ThemeVariant.DarkTeal -> listOf(Color(0xFF80CBC4), Color(0xFF80DEEA), Color(0xFF1A2524))
    }

    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.compact)) {
        colors.forEach { color ->
            Spacer(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}
