    package com.example.practicelistening.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.practicelistening.domain.model.Sentence
import com.example.practicelistening.ui.theme.AppSpacing
import com.example.practicelistening.ui.theme.AppSemanticColors
import kotlinx.coroutines.delay

@Composable
fun SentenceEditorDialog(
    sentence: Sentence,
    onPlay: (repeat: Boolean, repeatDelayMs: Long) -> Unit,
    onRepeatDelayChanged: (repeatDelayMs: Long) -> Unit,
    onTranscribe: () -> Unit,
    onTranslate: () -> Unit,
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
    var repeatDelayMs by rememberSaveable(sentence.id) {
        mutableStateOf(DEFAULT_REPEAT_DELAY_MS)
    }
    var repeatDelayMenuExpanded by remember { mutableStateOf(false) }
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

    Dialog(
        onDismissRequest = ::requestDismiss,
        properties = DialogProperties(decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .imePadding(),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = AppSpacing.compact
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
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

                Box(modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    IconModeSwitch(
                        selectedValue = repeatPlayback,
                        options = PLAYBACK_MODE_OPTIONS,
                        onSelected = { repeat ->
                            repeatPlayback = repeat
                            onPlay(repeat, repeatDelayMs)
                        },
                        onOptionLongClick = { repeat ->
                            if (repeat) {
                                repeatDelayMenuExpanded = true
                            }
                        },
                        iconSize = ACTION_ICON_SIZE,
                        buttonSize = ACTION_BUTTON_SIZE
                    )
                    DropdownMenu(
                        expanded = repeatDelayMenuExpanded,
                        onDismissRequest = { repeatDelayMenuExpanded = false }
                    ) {
                        REPEAT_DELAY_OPTIONS.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                trailingIcon = {
                                    if (repeatDelayMs == option.durationMs) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Seleccionado"
                                        )
                                    }
                                },
                                onClick = {
                                    repeatDelayMs = option.durationMs
                                    repeatDelayMenuExpanded = false
                                    if (repeatPlayback) {
                                        onRepeatDelayChanged(option.durationMs)
                                    }
                                }
                            )
                        }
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
                        tint = if (isHighlighted) AppSemanticColors.Highlight else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(ACTION_ICON_SIZE)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap)
                ) {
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
                        AssistedTextField(
                            value = originalText,
                            onValueChange = { originalText = it },
                            label = "Transcripción",
                            actionIcon = Icons.Default.TextFields,
                            actionDescription = "Transcribir esta oración",
                            onAction = onTranscribe
                        )
                        AssistedTextField(
                            value = translatedText,
                            onValueChange = { translatedText = it },
                            label = "Traducción",
                            actionIcon = Icons.Default.Translate,
                            actionDescription = "Traducir esta oración",
                            onAction = onTranslate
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
private fun AssistedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    actionIcon: ImageVector,
    actionDescription: String,
    onAction: () -> Unit
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(isFocused) {
        if (isFocused) {
            delay(KEYBOARD_VISIBILITY_DELAY_MS)
            bringIntoViewRequester.bringIntoView()
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        IconButton(
            onClick = onAction,
            modifier = Modifier.align(Alignment.End)
        ) {
            Icon(
                imageVector = actionIcon,
                contentDescription = actionDescription
            )
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringIntoViewRequester)
                .onFocusChanged { focusState ->
                    isFocused = focusState.isFocused
                },
            minLines = 3
        )
    }
}

private val ACTION_BUTTON_SIZE = 64.dp
private val ACTION_ICON_SIZE = 48.dp
private const val KEYBOARD_VISIBILITY_DELAY_MS = 250L
private const val DEFAULT_REPEAT_DELAY_MS = 1_000L
private data class RepeatDelayOption(
    val durationMs: Long,
    val label: String
)

private val REPEAT_DELAY_OPTIONS = listOf(
    RepeatDelayOption(durationMs = 1_000L, label = "1 segundo"),
    RepeatDelayOption(durationMs = 1_500L, label = "1.5 segundos"),
    RepeatDelayOption(durationMs = 2_000L, label = "2 segundos")
)

private val PLAYBACK_MODE_OPTIONS = listOf(
    IconModeOption(
        value = false,
        icon = Icons.Default.PlayArrow,
        contentDescription = "Reproducir una vez"
    ),
    IconModeOption(
        value = true,
        icon = Icons.Default.RepeatOne,
        contentDescription = "Reproducir en bucle"
    )
)
