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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.practicelistening.domain.model.Sentence
import com.example.practicelistening.media.SentencePreviewPlayer
import com.example.practicelistening.media.SentencePreviewSpeed
import com.example.practicelistening.ui.theme.AppSpacing
import com.example.practicelistening.ui.theme.AppSemanticColors
import kotlinx.coroutines.delay

@Composable
fun SentenceEditorDialog(
    sentence: Sentence,
    mediaUri: String,
    onTranscribe: () -> Unit,
    onTranslate: () -> Unit,
    onSave: (
        originalText: String,
        translatedText: String,
        isHighlighted: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val previewPlayer = remember(
        sentence.id,
        mediaUri,
        sentence.startTimeMs,
        sentence.endTimeMs
    ) {
        SentencePreviewPlayer(
            context = context,
            mediaUri = mediaUri,
            sentenceStartMs = sentence.startTimeMs,
            sentenceEndMs = sentence.endTimeMs
        )
    }
    val previewState by previewPlayer.state.collectAsState()
    DisposableEffect(previewPlayer) {
        onDispose(previewPlayer::release)
    }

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
    var playbackMode by rememberSaveable(sentence.id) {
        mutableStateOf(SentencePlaybackMode.Once)
    }
    var repeatDelayMs by rememberSaveable(sentence.id) {
        mutableStateOf(DEFAULT_REPEAT_DELAY_MS)
    }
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

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ACTION_BUTTON_SIZE)
                ) {
                    IconButton(
                        onClick = previewPlayer::togglePlayback,
                        enabled = previewState.isPrepared,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(ACTION_BUTTON_SIZE)
                    ) {
                        Icon(
                            imageVector = if (previewState.isPlaybackRequested) {
                                Icons.Default.Pause
                            } else {
                                Icons.Default.PlayArrow
                            },
                            contentDescription = if (previewState.isPlaybackRequested) {
                                "Pausar oración"
                            } else {
                                "Reproducir oración"
                            },
                            modifier = Modifier.size(ACTION_ICON_SIZE)
                        )
                    }
                    IconButton(
                        onClick = {
                            previewPlayer.setSpeed(previewState.speed.next())
                        },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(x = SPEED_BUTTON_OFFSET)
                            .size(MODE_BUTTON_SIZE)
                    ) {
                        Icon(
                            imageVector = if (
                                previewState.speed == SentencePreviewSpeed.Slow
                            ) {
                                Icons.Default.SlowMotionVideo
                            } else {
                                Icons.Default.Speed
                            },
                            contentDescription = if (
                                previewState.speed == SentencePreviewSpeed.Slow
                            ) {
                                "Velocidad despacio. Cambiar a normal"
                            } else {
                                "Velocidad normal. Cambiar a despacio"
                            },
                            tint = if (
                                previewState.speed == SentencePreviewSpeed.Slow
                            ) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(MODE_ICON_SIZE)
                        )
                    }
                    IconButton(
                        onClick = {
                            playbackMode = playbackMode.next()
                            previewPlayer.setRepeatMode(
                                enabled = playbackMode.repeat,
                                delayMs = repeatDelayMs
                            )
                        },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(x = MODE_BUTTON_OFFSET)
                            .size(MODE_BUTTON_SIZE)
                    ) {
                        Icon(
                            imageVector = if (
                                playbackMode == SentencePlaybackMode.Loop
                            ) {
                                Icons.Default.RepeatOne
                            } else {
                                Icons.Default.Repeat
                            },
                            contentDescription = if (
                                playbackMode == SentencePlaybackMode.Loop
                            ) {
                                "Modo bucle. Cambiar a una vez"
                            } else {
                                "Modo una vez. Cambiar a bucle"
                            },
                            tint = if (
                                playbackMode == SentencePlaybackMode.Loop
                            ) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(MODE_ICON_SIZE)
                        )
                    }
                    if (playbackMode == SentencePlaybackMode.Loop) {
                        RepeatDelaySelector(
                            selectedDelayMs = repeatDelayMs,
                            onDelaySelected = { selectedDelayMs ->
                                repeatDelayMs = selectedDelayMs
                                previewPlayer.setRepeatDelay(selectedDelayMs)
                            },
                            modifier = Modifier
                                .align(Alignment.Center)
                                .offset(x = REPEAT_DELAY_BUTTON_OFFSET)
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
private val MODE_BUTTON_SIZE = 48.dp
private val MODE_ICON_SIZE = 28.dp
private val REPEAT_DELAY_ICON_SIZE = 20.dp
private val SPEED_BUTTON_OFFSET = (-60).dp
private val MODE_BUTTON_OFFSET = 60.dp
private val REPEAT_DELAY_BUTTON_OFFSET = 112.dp
private const val KEYBOARD_VISIBILITY_DELAY_MS = 250L
private const val DEFAULT_REPEAT_DELAY_MS = 1_000L
private val REPEAT_DELAY_STATES = listOf(1_000L, 1_500L, 2_000L)

private enum class SentencePlaybackMode(
    val repeat: Boolean
) {
    Once(repeat = false),
    Loop(repeat = true);

    fun next(): SentencePlaybackMode = when (this) {
        Once -> Loop
        Loop -> Once
    }
}

@Composable
private fun RepeatDelaySelector(
    selectedDelayMs: Long,
    onDelaySelected: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        IconButton(
            onClick = {
                onDelaySelected(nextRepeatDelay(selectedDelayMs))
            },
            modifier = Modifier.size(MODE_BUTTON_SIZE)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = "Espera ${formatRepeatDelay(selectedDelayMs)}. " +
                        "Cambiar tiempo",
                    modifier = Modifier.size(REPEAT_DELAY_ICON_SIZE)
                )
                Text(
                    text = formatRepeatDelay(selectedDelayMs),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

private fun nextRepeatDelay(currentDelayMs: Long): Long {
    val currentIndex = REPEAT_DELAY_STATES.indexOf(currentDelayMs)
    return REPEAT_DELAY_STATES[
        (currentIndex + 1).mod(REPEAT_DELAY_STATES.size)
    ]
}

private fun formatRepeatDelay(delayMs: Long): String = when (delayMs) {
    1_000L -> "1 s"
    1_500L -> "1.5 s"
    2_000L -> "2 s"
    else -> "${delayMs / 1_000f} s"
}
