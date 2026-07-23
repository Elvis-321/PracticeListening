package com.example.practicelistening.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.practicelistening.domain.model.ThemeVariant
import com.example.practicelistening.ui.theme.AppSpacing
import com.example.practicelistening.ui.theme.previewColors

private val lightThemes = listOf(
    ThemeVariant.LightBlue,
    ThemeVariant.LightGreen,
    ThemeVariant.LightOrange
)

private val darkThemes = listOf(
    ThemeVariant.DarkPurple,
    ThemeVariant.DarkTeal
)

@Suppress("UNUSED_PARAMETER")
@Composable
fun SettingsScreen(
    selectedTheme: ThemeVariant,
    onThemeSelected: (ThemeVariant) -> Unit,
    modifier: Modifier = Modifier
) {
    var expandedSections by remember {
        mutableStateOf(emptySet<SettingsSection>())
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = AppSpacing.screenContent,
            vertical = AppSpacing.itemGap
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap)
    ) {
        item {
            Text(
                text = "Ajustes",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(bottom = AppSpacing.itemGap)
            )
        }
        items(SettingsSection.entries, key = { it.name }) { section ->
            ExpandableSettingsSection(
                section = section,
                expanded = section in expandedSections,
                onToggle = {
                    expandedSections = if (section in expandedSections) {
                        expandedSections - section
                    } else {
                        expandedSections + section
                    }
                }
            ) {
                when (section) {
                    SettingsSection.Themes -> ThemesContent(selectedTheme)
                    SettingsSection.Sync -> SynchronizationContent()
                    SettingsSection.Playback -> PlaybackContent()
                    SettingsSection.Audio -> AudioContent()
                    SettingsSection.Languages -> LanguagesContent()
                    SettingsSection.Storage -> StorageContent()
                    SettingsSection.About -> AboutContent()
                }
            }
        }
    }
}

@Composable
private fun ExpandableSettingsSection(
    section: SettingsSection,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(AppSpacing.cardContent),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = section.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = section.title,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = AppSpacing.cardContent),
                style = MaterialTheme.typography.titleMedium
            )
            Icon(
                imageVector = if (expanded) {
                    Icons.Default.ExpandLess
                } else {
                    Icons.Default.ExpandMore
                },
                contentDescription = if (expanded) {
                    "Colapsar ${section.title}"
                } else {
                    "Desplegar ${section.title}"
                }
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column {
                HorizontalDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.cardContent),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun ThemesContent(selectedTheme: ThemeVariant) {
    ThemeGroup("Claro", lightThemes, selectedTheme)
    ThemeGroup("Oscuro", darkThemes, selectedTheme)
}

@Composable
private fun ThemeGroup(
    title: String,
    themes: List<ThemeVariant>,
    selectedTheme: ThemeVariant
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        themes.forEach { theme ->
            ThemeOption(
                theme = theme,
                selected = theme == selectedTheme
            )
        }
    }
}

@Composable
private fun ThemeOption(
    theme: ThemeVariant,
    selected: Boolean
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface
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
            RadioButton(selected = selected, onClick = null)
        }
    }
}

@Composable
private fun ThemePreview(theme: ThemeVariant) {
    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.compact)) {
        theme.previewColors.forEach { color ->
            Spacer(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun SynchronizationContent() {
    OutlinedButton(
        onClick = {},
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = Icons.Default.Sync,
            contentDescription = null
        )
        Text(
            text = "Sincronizar ahora",
            modifier = Modifier.padding(start = AppSpacing.itemGap)
        )
    }
    OutlinedTextField(
        value = "usuario@ejemplo.com",
        onValueChange = {},
        modifier = Modifier.fillMaxWidth(),
        readOnly = true,
        label = { Text("Correo") },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Email,
                contentDescription = null
            )
        },
        supportingText = {
            Text("Cuenta utilizada para respaldar tus prácticas")
        }
    )
}

@Composable
private fun PlaybackContent() {
    DemoToggleRow(
        title = "Reproducción en segundo plano",
        description = "Continuar cuando la pantalla esté apagada",
        checked = true
    )
    DemoToggleRow(
        title = "Regresar al inicio",
        description = "Preparar nuevamente la oración al finalizar",
        checked = true
    )
    DemoToggleRow(
        title = "Repetición automática",
        description = "Reproducir la oración activa en bucle",
        checked = false
    )
}

@Composable
private fun AudioContent() {
    DemoValueRow(
        title = "Ventana inicial del waveform",
        description = "Tiempo visible al abrir una práctica",
        value = "10 s"
    )
    DemoValueRow(
        title = "Procesamiento de onda",
        description = "Crear el archivo visual al importar",
        value = "Automático"
    )
    DemoToggleRow(
        title = "Cursor suavizado",
        description = "Evitar correcciones visuales hacia atrás",
        checked = true
    )
}

@Composable
private fun LanguagesContent() {
    DemoValueRow(
        title = "Idioma del contenido",
        description = "Utilizado para futuras transcripciones",
        value = "Inglés"
    )
    DemoValueRow(
        title = "Idioma de traducción",
        description = "Idioma de destino predeterminado",
        value = "Español"
    )
}

@Composable
private fun StorageContent() {
    Text(
        text = "Espacio utilizado",
        style = MaterialTheme.typography.titleSmall
    )
    LinearProgressIndicator(
        progress = { 0.42f },
        modifier = Modifier.fillMaxWidth()
    )
    Text(
        text = "420 MB de 1 GB",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    DemoValueRow(
        title = "Archivos importados",
        description = "Audios, videos y datos del waveform",
        value = "12"
    )
}

@Composable
private fun AboutContent() {
    DemoValueRow(
        title = "Versión",
        description = "Practice Listening",
        value = "1.0.0"
    )
    DemoValueRow(
        title = "Datos y privacidad",
        description = "Información almacenada dentro del dispositivo",
        value = "Local"
    )
}

@Composable
private fun DemoToggleRow(
    title: String,
    description: String,
    checked: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.compact),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingDescription(
            title = title,
            description = description,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = null
        )
    }
}

@Composable
private fun DemoValueRow(
    title: String,
    description: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.compact),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingDescription(
            title = title,
            description = description,
            modifier = Modifier.weight(1f)
        )
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Text(
                text = value,
                modifier = Modifier.padding(
                    horizontal = AppSpacing.cardContent,
                    vertical = AppSpacing.compact
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun SettingDescription(
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private enum class SettingsSection(
    val title: String,
    val icon: ImageVector
) {
    Themes("Temas", Icons.Default.Palette),
    Sync("Sincronización", Icons.Default.Sync),
    Playback("Reproducción", Icons.Default.PlayCircle),
    Audio("Audio y waveform", Icons.Default.GraphicEq),
    Languages("Idiomas", Icons.Default.Language),
    Storage("Almacenamiento", Icons.Default.Storage),
    About("Acerca de", Icons.Default.Info)
}
