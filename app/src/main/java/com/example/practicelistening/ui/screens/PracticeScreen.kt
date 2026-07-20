package com.example.practicelistening.ui.screens

import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.practicelistening.data.local.ListeningContentEntity
import com.example.practicelistening.data.local.SentenceEntity
import com.example.practicelistening.model.TimedSentence
import com.example.practicelistening.ui.components.AudioWaveform
import com.example.practicelistening.ui.components.TimedSentenceItem
import com.example.practicelistening.media.WaveformExtractor
import kotlinx.coroutines.flow.collect

@Composable
fun PracticeScreen(
    content: ListeningContentEntity?,
    sentences: List<SentenceEntity>,
    onSplitSentence: (Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showTranslations by remember { mutableStateOf(true) }
    var previousButtonShowsStop by remember { mutableStateOf(false) }
    var nextButtonShowsStop by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isPrepared by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var waveformAmplitudes by remember { mutableStateOf<List<Float>>(emptyList()) }
    var waveformProcessedUntilMs by remember { mutableLongStateOf(0L) }
    var waveformWindowMs by remember { mutableLongStateOf(DEFAULT_WAVEFORM_WINDOW_MS) }
    var waveformWindowStartMs by remember { mutableLongStateOf(0L) }
    val context = LocalContext.current
    val displaySentences = sentences.map { sentence ->
        TimedSentence(
            timestamp = formatTimestamp(sentence.startTimeMs),
            original = sentence.originalText,
            translation = sentence.translatedText,
            startTimeMs = sentence.startTimeMs,
            endTimeMs = sentence.endTimeMs
        )
    }
    val activeSentenceIndex = displaySentences.indexOfFirst { sentence ->
        currentPositionMs >= sentence.startTimeMs &&
            currentPositionMs < sentence.endTimeMs
    }
    val sentenceListState = rememberLazyListState()

    DisposableEffect(content?.mediaUri) {
        isPlaying = false
        isPrepared = false
        currentPositionMs = 0L
        durationMs = 0L
        player?.release()
        player = null

        val newPlayer = content?.mediaUri?.let { mediaUri ->
            MediaPlayer().apply {
                setOnPreparedListener { mediaPlayer ->
                    durationMs = mediaPlayer.duration.toLong()
                    isPrepared = true
                }
                setOnCompletionListener {
                    currentPositionMs = durationMs
                    isPlaying = false
                }
                setOnErrorListener { _, _, _ ->
                    isPrepared = false
                    isPlaying = false
                    true
                }
                try {
                    setDataSource(context, Uri.parse(mediaUri))
                    prepareAsync()
                } catch (_: Exception) {
                    isPrepared = false
                }
            }
        }
        player = newPlayer

        onDispose {
            newPlayer?.release()
            if (player === newPlayer) player = null
            isPlaying = false
            isPrepared = false
        }
    }

    LaunchedEffect(isPlaying, isPrepared) {
        while (isPlaying && isPrepared) {
            withFrameNanos {
                player?.let { mediaPlayer ->
                    currentPositionMs = mediaPlayer.currentPosition.toLong()
                }
            }
        }
    }

    LaunchedEffect(activeSentenceIndex) {
        if (activeSentenceIndex >= 0) {
            sentenceListState.animateScrollToItem(activeSentenceIndex)
        }
    }

    LaunchedEffect(currentPositionMs, waveformWindowMs) {
        val windowEndMs = waveformWindowStartMs + waveformWindowMs
        if (currentPositionMs < waveformWindowStartMs || currentPositionMs > windowEndMs) {
            waveformWindowStartMs = (currentPositionMs - waveformWindowMs / 2)
                .coerceIn(0L, (durationMs - waveformWindowMs).coerceAtLeast(0L))
        }
    }

    LaunchedEffect(content?.mediaUri) {
        waveformAmplitudes = emptyList()
        waveformProcessedUntilMs = 0L
        waveformWindowMs = DEFAULT_WAVEFORM_WINDOW_MS
        waveformWindowStartMs = 0L
        content?.mediaUri?.let { mediaUri ->
            WaveformExtractor(context)
                .extract(Uri.parse(mediaUri))
                .collect { chunk ->
                    waveformAmplitudes += chunk.amplitudes
                    waveformProcessedUntilMs = chunk.processedUntilMs
                }
        }
    }

    val maximumWindowStartMs = (durationMs - waveformWindowMs).coerceAtLeast(0L)
    val windowStartMs = waveformWindowStartMs.coerceIn(0L, maximumWindowStartMs)
    val effectiveWaveformDurationMs = maxOf(durationMs, waveformProcessedUntilMs, 1L)
    val visibleStartIndex = (
        windowStartMs.toDouble() / effectiveWaveformDurationMs * waveformAmplitudes.size
    ).toInt().coerceIn(0, waveformAmplitudes.size)
    val visibleEndIndex = (
        (windowStartMs + waveformWindowMs).toDouble() /
            effectiveWaveformDurationMs * waveformAmplitudes.size
    ).toInt().coerceIn(visibleStartIndex, waveformAmplitudes.size)
    val visibleWaveform = waveformAmplitudes.subList(visibleStartIndex, visibleEndIndex)
    val visibleWindowDurationMs = if (durationMs in 1 until waveformWindowMs) {
        durationMs
    } else {
        waveformWindowMs
    }
    val cursorProgress = (
        (currentPositionMs - windowStartMs).toFloat() / visibleWindowDurationMs
    ).coerceIn(0f, 1f)
    val intervalMarkers = sentences
        .flatMap { sentence -> listOf(sentence.startTimeMs, sentence.endTimeMs) }
        .map { timeMs ->
            (timeMs - windowStartMs).toFloat() / visibleWindowDurationMs
        }
        .filter { it in 0f..1f }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onBack,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Volver a inicio"
                )
            }
            Text(
                text = content?.title ?: "Selecciona una práctica",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                textAlign = TextAlign.Center
            )
            Box(
                modifier = Modifier
            ) {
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
                        onClick = { menuExpanded = false }
                    )
                    DropdownMenuItem(
                        text = { Text("Borrar") },
                        onClick = { menuExpanded = false }
                    )
                }
            }
        }
        AudioWaveform(
            modifier = Modifier.padding(vertical = 16.dp),
            color = MaterialTheme.colorScheme.primary,
            amplitudes = visibleWaveform,
            cursorProgress = if (isPrepared) cursorProgress else null,
            windowStartMs = windowStartMs,
            windowDurationMs = waveformWindowMs,
            intervalMarkers = intervalMarkers,
            intervalColor = MaterialTheme.colorScheme.tertiary,
            onZoomChange = { newWindowDuration ->
                val boundedWindow = newWindowDuration.coerceAtMost(
                    durationMs.coerceAtLeast(DEFAULT_WAVEFORM_WINDOW_MS)
                )
                waveformWindowMs = boundedWindow
                waveformWindowStartMs = (currentPositionMs - boundedWindow / 2)
                    .coerceIn(0L, (durationMs - boundedWindow).coerceAtLeast(0L))
            }
        )
        AudioProgress(
            currentPositionMs = currentPositionMs,
            durationMs = durationMs,
            enabled = isPrepared,
            onPositionChange = { currentPositionMs = it },
            onPositionChangeFinished = {
                player?.seekTo(currentPositionMs.toInt())
            }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Oraciones",
                style = MaterialTheme.typography.titleMedium
            )
            Row {
                IconButton(onClick = { showTranslations = !showTranslations }) {
                    Icon(
                        imageVector = if (showTranslations) {
                            Icons.Default.Visibility
                        } else {
                            Icons.Default.VisibilityOff
                        },
                        contentDescription = if (showTranslations) {
                            "Ocultar traducciones"
                        } else {
                            "Mostrar traducciones"
                        }
                    )
                }
                IconButton(onClick = { onSplitSentence(currentPositionMs) }) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Añadir oración"
                    )
                }
                IconButton(onClick = {}) {
                    Icon(
                        imageVector = Icons.Default.TextFields,
                        contentDescription = "Transcribir audio"
                    )
                }
                IconButton(onClick = {}) {
                    Icon(
                        imageVector = Icons.Default.Translate,
                        contentDescription = "Traducir oraciones"
                    )
                }
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            state = sentenceListState,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(displaySentences) { sentence ->
                TimedSentenceItem(
                    sentence = sentence,
                    showTranslation = showTranslations,
                    isActive = sentence == displaySentences.getOrNull(activeSentenceIndex)
                )
            }
        }
        PlaybackControls(
            isPlaying = isPlaying,
            enabled = isPrepared,
            previousButtonShowsStop = previousButtonShowsStop,
            nextButtonShowsStop = nextButtonShowsStop,
            onPlayPause = {
                player?.let { mediaPlayer ->
                    if (mediaPlayer.isPlaying) {
                        mediaPlayer.pause()
                        isPlaying = false
                    } else if (isPrepared) {
                        mediaPlayer.start()
                        isPlaying = true
                    }
                }
            },
            onPreviousClick = {
                previousButtonShowsStop = !previousButtonShowsStop
            },
            onNextClick = {
                nextButtonShowsStop = !nextButtonShowsStop
            },
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
        )
    }
}

@Composable
private fun AudioProgress(
    currentPositionMs: Long,
    durationMs: Long,
    enabled: Boolean,
    onPositionChange: (Long) -> Unit,
    onPositionChangeFinished: () -> Unit
) {
    val maximum = durationMs.coerceAtLeast(1L)
    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = currentPositionMs.coerceIn(0L, maximum).toFloat(),
            onValueChange = { onPositionChange(it.toLong()) },
            onValueChangeFinished = onPositionChangeFinished,
            valueRange = 0f..maximum.toFloat(),
            enabled = enabled
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatAudioTime(currentPositionMs),
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                text = formatAudioTime(durationMs),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

private fun formatTimestamp(timeMs: Long): String {
    val totalSeconds = timeMs / 1_000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

private fun formatAudioTime(timeMs: Long): String {
    val totalSeconds = (timeMs / 1_000).coerceAtLeast(0L)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

private const val DEFAULT_WAVEFORM_WINDOW_MS = 10_000L

@Composable
private fun PlaybackControls(
    isPlaying: Boolean,
    enabled: Boolean,
    previousButtonShowsStop: Boolean,
    nextButtonShowsStop: Boolean,
    onPlayPause: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.wrapContentWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onPreviousClick,
            modifier = Modifier.size(56.dp)
        ) {
            Icon(
                imageVector = if (previousButtonShowsStop) {
                    Icons.Default.Stop
                } else {
                    Icons.Default.SkipPrevious
                },
                contentDescription = if (previousButtonShowsStop) {
                    "Detener pista anterior"
                } else {
                    "Oración anterior"
                },
                modifier = Modifier.size(32.dp)
            )
        }
        IconButton(
            onClick = onPlayPause,
            enabled = enabled,
            modifier = Modifier.size(67.dp)
        ) {
            Icon(
                imageVector = if (isPlaying) {
                    Icons.Default.Pause
                } else {
                    Icons.Default.PlayArrow
                },
                contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                modifier = Modifier.size(42.dp)
            )
        }
        IconButton(
            onClick = onNextClick,
            modifier = Modifier.size(56.dp)
        ) {
            Icon(
                imageVector = if (nextButtonShowsStop) {
                    Icons.Default.Stop
                } else {
                    Icons.Default.SkipNext
                },
                contentDescription = if (nextButtonShowsStop) {
                    "Detener pista siguiente"
                } else {
                    "Oración siguiente"
                },
                modifier = Modifier.size(32.dp)
            )
        }
    }
}
