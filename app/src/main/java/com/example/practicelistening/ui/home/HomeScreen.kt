package com.example.practicelistening.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.practicelistening.domain.importing.MediaImportProgress
import com.example.practicelistening.domain.importing.MediaImportStage
import com.example.practicelistening.domain.model.ContentLevel
import com.example.practicelistening.domain.model.ListeningContent
import com.example.practicelistening.ui.theme.AppSpacing
import com.example.practicelistening.ui.theme.AppSemanticColors

private val cardColors = listOf(
    Color(0xFFE3F2FD),
    Color(0xFFE8F5E9),
    Color(0xFFFFF3E0),
    Color(0xFFF3E5F5),
    Color(0xFFFFEBEE)
)

@Composable
fun HomeScreen(
    contents: List<ListeningContent>,
    loadedContentId: Long?,
    onAddPractice: () -> Unit,
    onUpdateContent: (ListeningContent) -> Unit,
    onDeleteContent: (ListeningContent) -> Unit,
    onContentSelected: (ListeningContent) -> Unit,
    modifier: Modifier = Modifier
) {
    var contentToEdit by remember { mutableStateOf<ListeningContent?>(null) }
    var contentToDelete by remember { mutableStateOf<ListeningContent?>(null) }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Mis prácticas",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = AppSpacing.screenContent,
                    vertical = AppSpacing.itemGap
                ),
            textAlign = TextAlign.Center
        )
        IconButton(onClick = onAddPractice) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Añadir práctica"
            )
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                horizontal = AppSpacing.surfaceEdge,
                vertical = AppSpacing.compact
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap)
        ) {
            itemsIndexed(contents, key = { _, content -> content.id }) { index, content ->
                PracticeCard(
                    content = content,
                    color = cardColors[index % cardColors.size],
                    isLoadedInPractice = content.id == loadedContentId,
                    onEdit = { contentToEdit = content },
                    onDelete = { contentToDelete = content },
                    onClick = { onContentSelected(content) }
                )
            }
        }
    }

    contentToEdit?.let { content ->
        EditContentDialog(
            content = content,
            onDismiss = { contentToEdit = null },
            onSave = { updatedContent ->
                onUpdateContent(updatedContent)
                contentToEdit = null
            }
        )
    }
    contentToDelete?.let { content ->
        DeleteContentDialog(
            content = content,
            onDismiss = { contentToDelete = null },
            onConfirm = {
                onDeleteContent(content)
                contentToDelete = null
            }
        )
    }
}

@Composable
fun MediaImportProgressDialog(progress: MediaImportProgress) {
    val processingProgress = progress.progress?.coerceIn(0f, 1f)
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        title = { Text("Preparando práctica") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sectionGap)
            ) {
                Text(
                    text = when (progress.stage) {
                        MediaImportStage.Copying -> "Copiando archivo…"
                        MediaImportStage.ProcessingWaveform -> "Procesando onda de sonido…"
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (processingProgress == null) {
                    CircularProgressIndicator()
                } else {
                    LinearProgressIndicator(
                        progress = { processingProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("${(processingProgress * 100).toInt()} %")
                }
                Text(
                    text = "No cierres la aplicación hasta que termine.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun PracticeCard(
    content: ListeningContent,
    color: Color,
    isLoadedInPractice: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = color,
            contentColor = Color(0xFF1C1B1F)
        ),
        border = if (isLoadedInPractice) {
            BorderStroke(
                width = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            null
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppSpacing.cardContent,
                    top = AppSpacing.itemGap,
                    bottom = AppSpacing.itemGap
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = content.title, style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.padding(top = AppSpacing.compact),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = content.mediaType,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.compact))
                    LevelBadge(level = content.level)
                }
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Más opciones"
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Editar") },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Borrar") },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LevelBadge(level: ContentLevel?) {
    if (level == null) return

    val badgeColor = when (level) {
        ContentLevel.EASY -> AppSemanticColors.Positive
        ContentLevel.INTERMEDIATE -> AppSemanticColors.Warning
        ContentLevel.HARD -> AppSemanticColors.Destructive
    }

    Surface(
        color = badgeColor,
        shape = MaterialTheme.shapes.extraLarge,
        contentColor = Color.White
    ) {
        Text(
            text = level.label,
            modifier = Modifier.padding(
                horizontal = AppSpacing.itemGap,
                vertical = AppSpacing.compact
            ),
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun DeleteContentDialog(
    content: ListeningContent,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Eliminar contenido") },
        text = {
            Text(
                "¿Quieres eliminar permanentemente \"${content.title}\"? " +
                    "También se borrarán sus oraciones y el archivo guardado."
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = AppSemanticColors.Destructive
                )
            ) {
                Text("Borrar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = AppSemanticColors.Positive
                )
            ) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun EditContentDialog(
    content: ListeningContent,
    onDismiss: () -> Unit,
    onSave: (ListeningContent) -> Unit
) {
    var editedTitle by remember(content.id) { mutableStateOf(content.title) }
    var selectedLevel by remember(content.id) { mutableStateOf(content.level) }
    var levelMenuExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar contenido") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap)) {
                OutlinedTextField(
                    value = editedTitle,
                    onValueChange = { editedTitle = it },
                    label = { Text("Título") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = content.mediaType,
                    onValueChange = {},
                    label = { Text("Tipo") },
                    readOnly = true,
                    singleLine = true
                )
                Box {
                    OutlinedButton(onClick = { levelMenuExpanded = true }) {
                        Text("Nivel: ${selectedLevel?.label ?: "Sin nivel"}")
                    }
                    DropdownMenu(
                        expanded = levelMenuExpanded,
                        onDismissRequest = { levelMenuExpanded = false }
                    ) {
                        ContentLevel.entries.forEach { level ->
                            DropdownMenuItem(
                                text = { Text(level.label) },
                                onClick = {
                                    selectedLevel = level
                                    levelMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = content.mediaUri,
                    onValueChange = {},
                    label = { Text("Ubicación") },
                    readOnly = true,
                    singleLine = true
                )
                OutlinedTextField(
                    value = formatDuration(content.durationMs),
                    onValueChange = {},
                    label = { Text("Duración") },
                    readOnly = true,
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val title = editedTitle.trim()
                    if (title.isNotEmpty()) {
                        onSave(content.copy(title = title, level = selectedLevel))
                    }
                },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = AppSemanticColors.Positive
                )
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = AppSemanticColors.Destructive
                )
            ) {
                Text("Descartar")
            }
        }
    )
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1_000).coerceAtLeast(0L)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
