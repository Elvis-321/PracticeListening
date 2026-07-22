package com.example.practicelistening.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.practicelistening.data.local.SentenceEntity
import com.example.practicelistening.ui.theme.AppSpacing

@Composable
fun SentenceEditorDialog(
    sentence: SentenceEntity,
    onPlay: (repeat: Boolean) -> Unit,
    onSave: (
        originalText: String,
        translatedText: String,
        isHighlighted: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var originalText by rememberSaveable(sentence.id) {
        mutableStateOf(sentence.originalText)
    }
    var translatedText by rememberSaveable(sentence.id) {
        mutableStateOf(sentence.translatedText)
    }
    var isHighlighted by rememberSaveable(sentence.id) {
        mutableStateOf(sentence.isHighlighted)
    }
    var detailsExpanded by rememberSaveable(sentence.id) { mutableStateOf(false) }
    var showUnsavedChangesDialog by rememberSaveable(sentence.id) {
        mutableStateOf(false)
    }
    var repeatPlayback by rememberSaveable(sentence.id) { mutableStateOf(false) }
    val hasChanges = originalText != sentence.originalText ||
        translatedText != sentence.translatedText ||
        isHighlighted != sentence.isHighlighted

    fun saveAndClose() {
        onSave(originalText, translatedText, isHighlighted)
        onDismiss()
    }

    fun requestDismiss() {
        if (hasChanges) {
            showUnsavedChangesDialog = true
        } else {
            onDismiss()
        }
    }

    Dialog(onDismissRequest = ::requestDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = AppSpacing.compact
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(AppSpacing.sectionGap),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Editar oración",
                        style = MaterialTheme.typography.titleLarge
                    )
                    IconButton(onClick = ::requestDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar"
                        )
                    }
                }

                Surface(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    shape = RoundedCornerShape(PLAYBACK_SWITCH_RADIUS),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(modifier = Modifier.padding(PLAYBACK_SWITCH_PADDING)) {
                        PlaybackModeButton(
                            selected = !repeatPlayback,
                            onClick = {
                                repeatPlayback = false
                                onPlay(false)
                            },
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Reproducir una vez",
                                    modifier = Modifier.size(ACTION_ICON_SIZE)
                                )
                            }
                        )
                        PlaybackModeButton(
                            selected = repeatPlayback,
                            onClick = {
                                repeatPlayback = true
                                onPlay(true)
                            },
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.RepeatOne,
                                    contentDescription = "Reproducir en bucle",
                                    modifier = Modifier.size(ACTION_ICON_SIZE)
                                )
                            }
                        )
                    }
                }

                IconButton(
                    onClick = { isHighlighted = !isHighlighted },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(ACTION_BUTTON_SIZE)
                ) {
                    Icon(
                        imageVector = if (isHighlighted) {
                            Icons.Default.Star
                        } else {
                            Icons.Outlined.StarBorder
                        },
                        contentDescription = if (isHighlighted) {
                            "Quitar de destacadas"
                        } else {
                            "Destacar oración"
                        },
                        tint = if (isHighlighted) STAR_COLOR else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(ACTION_ICON_SIZE)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { detailsExpanded = !detailsExpanded }
                        .padding(vertical = AppSpacing.itemGap),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Transcripción y traducción",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Icon(
                        imageVector = if (detailsExpanded) {
                            Icons.Default.ExpandLess
                        } else {
                            Icons.Default.ExpandMore
                        },
                        contentDescription = if (detailsExpanded) {
                            "Contraer campos"
                        } else {
                            "Mostrar campos"
                        }
                    )
                }

                if (detailsExpanded) {
                    OutlinedTextField(
                        value = originalText,
                        onValueChange = { originalText = it },
                        label = { Text("Transcripción") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                    OutlinedTextField(
                        value = translatedText,
                        onValueChange = { translatedText = it },
                        label = { Text("Traducción") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                }

                Button(
                    onClick = ::saveAndClose,
                    enabled = hasChanges,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Guardar")
                }
            }
        }
    }

    if (showUnsavedChangesDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedChangesDialog = false },
            title = { Text("Cambios sin guardar") },
            text = { Text("¿Deseas guardar los cambios antes de salir?") },
            confirmButton = {
                TextButton(onClick = ::saveAndClose) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Descartar")
                }
            }
        )
    }
}

@Composable
private fun PlaybackModeButton(
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(ACTION_BUTTON_SIZE)
            .clip(RoundedCornerShape(PLAYBACK_SWITCH_RADIUS))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    Color.Transparent
                }
            )
    ) {
        icon()
    }
}

private val STAR_COLOR = Color(0xFFFFB300)
private val ACTION_BUTTON_SIZE = 64.dp
private val ACTION_ICON_SIZE = 48.dp
private val PLAYBACK_SWITCH_RADIUS = 32.dp
private val PLAYBACK_SWITCH_PADDING = 4.dp
