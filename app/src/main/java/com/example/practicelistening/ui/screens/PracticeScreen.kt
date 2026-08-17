package com.example.practicelistening.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.practicelistening.model.TimedSentence
import com.example.practicelistening.ui.components.AppScreenHeader
import com.example.practicelistening.ui.components.TimedSentenceItem
import com.example.practicelistening.ui.components.SentenceEditorDialog
import com.example.waveform.InteractiveWaveform
import com.example.waveform.WaveformMarker
import com.example.waveform.WaveformBoundaryRole
import com.example.waveform.WaveformCoordinates
import com.example.waveform.WaveformMarkerType
import com.example.waveform.WaveformRegion
import com.example.waveform.WaveformRegionType
import com.example.waveform.WaveformSelectionRegion
import com.example.practicelistening.ui.practice.PracticeAction
import com.example.practicelistening.ui.practice.PracticeMode
import com.example.practicelistening.ui.practice.PracticeLevel
import com.example.practicelistening.ui.practice.PracticeUiState
import com.example.practicelistening.ui.practice.PhraseBoundaryMarkers
import com.example.practicelistening.ui.practice.SentenceFilter
import com.example.practicelistening.ui.practice.SentenceBoundaryMarkers
import com.example.practicelistening.ui.practice.WaveformMarkerSelection
import com.example.practicelistening.ui.practice.WordBoundaryMarkers
import com.example.practicelistening.ui.practice.formatPracticeTimestamp
import com.example.practicelistening.ui.practice.WaveformViewport
import com.example.practicelistening.ui.theme.AppSpacing
import com.example.practicelistening.ui.theme.AppSemanticColors
import kotlin.math.ceil

@Composable
fun PracticeScreen(
    state: PracticeUiState,
    onAction: (PracticeAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    var sentenceDisplayMode by rememberSaveable {
        mutableStateOf(SentenceDisplayMode.TimestampOnly)
    }
    var sentenceEditorId by remember { mutableStateOf<Long?>(null) }
    var resumeMainPlaybackAfterEditor by remember { mutableStateOf(false) }
    var boundaryContextMenu by remember {
        mutableStateOf<WaveformMarkerSelection.SentenceBoundary?>(null)
    }
    var wordBoundaryContextMenu by remember {
        mutableStateOf<WaveformMarkerSelection.WordBoundary?>(null)
    }
    var phraseBoundaryContextMenu by remember {
        mutableStateOf<WaveformMarkerSelection.PhraseBoundary?>(null)
    }
    var boundaryPendingDeletion by remember {
        mutableStateOf<WaveformMarkerSelection.SentenceBoundary?>(null)
    }
    var sentenceRegionContextMenu by remember {
        mutableStateOf<SentenceRegionContextMenu?>(null)
    }
    val sentenceListState = rememberLazyListState()
    val visibleTimelineItems = when (state.practiceLevel) {
        PracticeLevel.Sentence -> state.visibleSentences.map { sentence ->
            PracticeTimelineItemUi(
                id = sentence.id,
                startTimeMs = sentence.startTimeMs,
                endTimeMs = sentence.endTimeMs,
                transcription = sentence.originalText,
                translation = sentence.translatedText,
                isHighlighted = sentence.isHighlighted
            )
        }
        PracticeLevel.Phrase -> state.activeSentencePhrases.map { phrase ->
            PracticeTimelineItemUi(
                id = phrase.id,
                startTimeMs = phrase.startTimeMs,
                endTimeMs = phrase.endTimeMs,
                transcription = phrase.transcriptionText,
                translation = phrase.translationText.orEmpty(),
                isHighlighted = false
            )
        }
        PracticeLevel.Word -> state.activePhraseWords.map { word ->
            PracticeTimelineItemUi(
                id = word.id,
                startTimeMs = word.startTimeMs,
                endTimeMs = word.endTimeMs,
                transcription = word.transcriptionText,
                translation = "",
                isHighlighted = false
            )
        }
    }
    val activeTimelineItemId = when (state.practiceLevel) {
        PracticeLevel.Sentence -> state.activeSentenceId
        PracticeLevel.Phrase -> state.activePhraseId
        PracticeLevel.Word -> state.activeWordId
    }
    val activeTimelineItemIndex = visibleTimelineItems.indexOfFirst {
        it.id == activeTimelineItemId
    }
    val openSentenceEditor: (Long) -> Unit = { sentenceId ->
        resumeMainPlaybackAfterEditor = state.isPlaybackRequested
        if (state.isPlaybackRequested) {
            onAction(PracticeAction.Pause)
        }
        sentenceEditorId = sentenceId
    }

    LaunchedEffect(activeTimelineItemIndex, state.sentenceFilter, state.practiceLevel) {
        if (activeTimelineItemIndex >= 0) {
            sentenceListState.animateScrollToItem(activeTimelineItemIndex)
        }
    }

    LaunchedEffect(state.activeSentenceId) {
        sentenceRegionContextMenu = sentenceRegionContextMenu?.takeIf {
            it.sentenceId == state.activeSentenceId
        }
    }

    LaunchedEffect(state.practiceMode) {
        if (state.practiceMode == PracticeMode.Practice) {
            boundaryContextMenu = null
            phraseBoundaryContextMenu = null
            wordBoundaryContextMenu = null
            sentenceRegionContextMenu = null
        }
    }

    LaunchedEffect(state.practiceLevel) {
        boundaryContextMenu = null
        phraseBoundaryContextMenu = null
        wordBoundaryContextMenu = null
        sentenceRegionContextMenu = null
    }

    LaunchedEffect(state.userMessage) {
        val message = state.userMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        onAction(PracticeAction.ConsumeUserMessage)
    }

    val visibleWindowDurationMs = state.waveformWindowMs.coerceAtLeast(1L)
    val windowStartMs = WaveformViewport.clampStart(
        requestedStartMs = state.waveformWindowStartMs,
        windowDurationMs = visibleWindowDurationMs,
        mediaDurationMs = state.durationMs
    )
    val windowEndMs = windowStartMs + visibleWindowDurationMs
    val effectiveWaveformDurationMs = maxOf(
        state.durationMs,
        state.waveformProcessedUntilMs,
        1L
    )
    val waveformContentStartMs = maxOf(windowStartMs, 0L)
        .coerceAtMost(effectiveWaveformDurationMs)
    val waveformContentEndMs = minOf(windowEndMs, effectiveWaveformDurationMs)
        .coerceAtLeast(0L)
    val hasVisibleWaveformContent =
        waveformContentEndMs > waveformContentStartMs &&
            state.waveformAmplitudes.isNotEmpty()
    val visibleStartIndex = if (hasVisibleWaveformContent) {
        (
            waveformContentStartMs.toDouble() /
                effectiveWaveformDurationMs * state.waveformAmplitudes.size
            ).toInt().coerceIn(0, state.waveformAmplitudes.size)
    } else {
        0
    }
    val visibleEndIndex = if (hasVisibleWaveformContent) {
        ceil(
            waveformContentEndMs.toDouble() /
                effectiveWaveformDurationMs * state.waveformAmplitudes.size
        ).toInt().coerceIn(visibleStartIndex, state.waveformAmplitudes.size)
    } else {
        visibleStartIndex
    }
    val visibleWaveform = state.waveformAmplitudes.subList(
        visibleStartIndex,
        visibleEndIndex
    )
    val amplitudeStartProgress = if (hasVisibleWaveformContent) {
        WaveformCoordinates.progressForTime(
            timeMs = waveformContentStartMs,
            windowStartMs = windowStartMs,
            windowDurationMs = visibleWindowDurationMs
        )
    } else {
        0f
    }
    val amplitudeEndProgress = if (hasVisibleWaveformContent) {
        WaveformCoordinates.progressForTime(
            timeMs = waveformContentEndMs,
            windowStartMs = windowStartMs,
            windowDurationMs = visibleWindowDurationMs
        )
    } else {
        0f
    }
    val cursorProgress = WaveformCoordinates.progressForTime(
        timeMs = state.waveformCursorPositionMs,
        windowStartMs = windowStartMs,
        windowDurationMs = visibleWindowDurationMs
    )
    val waveformTimelineItems = when (state.practiceLevel) {
        PracticeLevel.Sentence -> state.sentences.map { sentence ->
            PracticeTimelineItemUi(
                id = sentence.id,
                startTimeMs = sentence.startTimeMs,
                endTimeMs = sentence.endTimeMs,
                transcription = sentence.originalText,
                translation = sentence.translatedText,
                isHighlighted = sentence.isHighlighted
            )
        }
        PracticeLevel.Phrase -> visibleTimelineItems
        PracticeLevel.Word -> visibleTimelineItems
    }
    val selectedBoundary = (state.selectedWaveformMarker as?
        WaveformMarkerSelection.SentenceBoundary).takeIf {
        state.practiceLevel == PracticeLevel.Sentence
    }
    val normalizedSelectedBoundary = selectedBoundary?.let {
        SentenceBoundaryMarkers.normalize(it, state.sentences)
    }
    val selectedPhraseBoundary = (state.selectedWaveformMarker as?
        WaveformMarkerSelection.PhraseBoundary).takeIf {
        state.practiceLevel == PracticeLevel.Phrase
    }
    val normalizedSelectedPhraseBoundary = selectedPhraseBoundary?.let {
        PhraseBoundaryMarkers.normalize(it, state.activeSentencePhrases)
    }
    val selectedWordBoundary = (state.selectedWaveformMarker as?
        WaveformMarkerSelection.WordBoundary).takeIf {
        state.practiceLevel == PracticeLevel.Word
    }
    val normalizedSelectedWordBoundary = selectedWordBoundary?.let {
        WordBoundaryMarkers.normalize(it, state.activePhraseWords)
    }
    val shouldShowPlaybackCursor = state.isPrepared &&
        selectedBoundary == null && selectedPhraseBoundary == null &&
        selectedWordBoundary == null
    val intervalMarkers = waveformTimelineItems
        .flatMap { item -> listOf(item.startTimeMs, item.endTimeMs) }
        .distinct()
        .map { timeMs ->
            WaveformCoordinates.progressForTime(
                timeMs = timeMs,
                windowStartMs = windowStartMs,
                windowDurationMs = visibleWindowDurationMs
            )
        }
        .filter { it in 0f..1f }
    val timelineRegions = waveformTimelineItems.mapNotNull { item ->
        val regionType = when {
            item.id == activeTimelineItemId -> WaveformRegionType.Primary
            item.isHighlighted -> WaveformRegionType.Highlighted
            else -> null
        } ?: return@mapNotNull null
        val visibleStartMs = maxOf(item.startTimeMs, windowStartMs)
        val visibleEndMs = minOf(
            item.endTimeMs,
            windowStartMs + visibleWindowDurationMs
        )
        if (visibleEndMs <= visibleStartMs) return@mapNotNull null

        WaveformRegion(
            startProgress = WaveformCoordinates.progressForTime(
                visibleStartMs,
                windowStartMs,
                visibleWindowDurationMs
            ),
            endProgress = WaveformCoordinates.progressForTime(
                visibleEndMs,
                windowStartMs,
                visibleWindowDurationMs
            ),
            type = regionType
        )
    }
    val selectableTimelineIds = visibleTimelineItems.associateBy {
        timelineRegionId(state.practiceLevel, it.id)
    }
    val selectableTimelineRegions = visibleTimelineItems.mapNotNull { item ->
        val visibleStartMs = maxOf(item.startTimeMs, windowStartMs)
        val visibleEndMs = minOf(
            item.endTimeMs,
            windowStartMs + visibleWindowDurationMs
        )
        if (visibleEndMs <= visibleStartMs) return@mapNotNull null

        WaveformSelectionRegion(
            id = timelineRegionId(state.practiceLevel, item.id),
            startProgress = WaveformCoordinates.progressForTime(
                visibleStartMs,
                windowStartMs,
                visibleWindowDurationMs
            ),
            endProgress = WaveformCoordinates.progressForTime(
                visibleEndMs,
                windowStartMs,
                visibleWindowDurationMs
            ),
            isLongPressEnabled = state.practiceLevel == PracticeLevel.Sentence &&
                item.id == state.activeSentenceId
        )
    }
    val sentenceBoundarySelections = if (
        state.practiceLevel == PracticeLevel.Sentence
    ) {
        SentenceBoundaryMarkers.selections(state.sentences)
    } else {
        emptyList()
    }
    val wordBoundarySelections = if (state.practiceLevel == PracticeLevel.Word) {
        WordBoundaryMarkers.selections(state.activePhraseWords)
    } else {
        emptyList()
    }
    val phraseBoundarySelections = if (
        state.practiceLevel == PracticeLevel.Phrase
    ) {
        PhraseBoundaryMarkers.selections(state.activeSentencePhrases)
    } else {
        emptyList()
    }
    val markerSelections = buildMap<String, WaveformMarkerSelection> {
        if (state.practiceLevel == PracticeLevel.Sentence) {
            sentenceBoundarySelections.forEach { marker ->
                put(SentenceBoundaryMarkers.markerId(marker), marker)
            }
        }
        if (state.practiceLevel == PracticeLevel.Word) {
            wordBoundarySelections.forEach { marker ->
                put(WordBoundaryMarkers.markerId(marker), marker)
            }
        }
        if (state.practiceLevel == PracticeLevel.Phrase) {
            phraseBoundarySelections.forEach { marker ->
                put(PhraseBoundaryMarkers.markerId(marker), marker)
            }
        }
        put(PLAYBACK_CURSOR_MARKER_ID, WaveformMarkerSelection.PlaybackCursor)
    }
    val interactiveMarkers = buildList {
        if (state.practiceLevel == PracticeLevel.Sentence) {
            sentenceBoundarySelections.forEach { selection ->
                val boundaryTimeMs = SentenceBoundaryMarkers.timeMs(
                    selection,
                    state.sentences
                ) ?: return@forEach
                val progress = WaveformCoordinates.progressForTime(
                    timeMs = boundaryTimeMs,
                    windowStartMs = windowStartMs,
                    windowDurationMs = visibleWindowDurationMs
                )
                if (progress in 0f..1f) {
                    add(
                        WaveformMarker(
                            id = SentenceBoundaryMarkers.markerId(selection),
                            progress = progress,
                            type = WaveformMarkerType.Boundary,
                            isSelected = normalizedSelectedBoundary == selection,
                            boundaryRole = when {
                                selection.isShared -> WaveformBoundaryRole.Shared
                                selection.endingSentenceId != null -> {
                                    WaveformBoundaryRole.End
                                }
                                else -> WaveformBoundaryRole.Start
                            }
                        )
                    )
                }
            }
        }
        if (state.practiceLevel == PracticeLevel.Word) {
            wordBoundarySelections.forEach { selection ->
                val boundaryTimeMs = WordBoundaryMarkers.timeMs(
                    selection,
                    state.activePhraseWords
                ) ?: return@forEach
                val progress = WaveformCoordinates.progressForTime(
                    timeMs = boundaryTimeMs,
                    windowStartMs = windowStartMs,
                    windowDurationMs = visibleWindowDurationMs
                )
                if (progress in 0f..1f) {
                    add(
                        WaveformMarker(
                            id = WordBoundaryMarkers.markerId(selection),
                            progress = progress,
                            type = WaveformMarkerType.Boundary,
                            isSelected = normalizedSelectedWordBoundary == selection,
                            boundaryRole = when {
                                selection.isShared -> WaveformBoundaryRole.Shared
                                selection.endingWordId != null -> WaveformBoundaryRole.End
                                else -> WaveformBoundaryRole.Start
                            }
                        )
                    )
                }
            }
        }
        if (state.practiceLevel == PracticeLevel.Phrase) {
            phraseBoundarySelections.forEach { selection ->
                val boundaryTimeMs = PhraseBoundaryMarkers.timeMs(
                    selection,
                    state.activeSentencePhrases
                ) ?: return@forEach
                val progress = WaveformCoordinates.progressForTime(
                    timeMs = boundaryTimeMs,
                    windowStartMs = windowStartMs,
                    windowDurationMs = visibleWindowDurationMs
                )
                if (progress in 0f..1f) {
                    add(
                        WaveformMarker(
                            id = PhraseBoundaryMarkers.markerId(selection),
                            progress = progress,
                            type = WaveformMarkerType.Boundary,
                            isSelected = normalizedSelectedPhraseBoundary == selection,
                            boundaryRole = when {
                                selection.isShared -> WaveformBoundaryRole.Shared
                                selection.endingPhraseId != null -> {
                                    WaveformBoundaryRole.End
                                }
                                else -> WaveformBoundaryRole.Start
                            }
                        )
                    )
                }
            }
        }
        if (shouldShowPlaybackCursor && cursorProgress in 0f..1f) {
            add(
                WaveformMarker(
                    id = PLAYBACK_CURSOR_MARKER_ID,
                    progress = cursorProgress,
                    type = WaveformMarkerType.Cursor,
                    isSelected = true
                )
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PracticeHeader(
            title = state.content?.title ?: "Selecciona una práctica",
            mode = state.practiceMode,
            menuExpanded = menuExpanded,
            onBack = onBack,
            onOpenMenu = { menuExpanded = true },
            onDismissMenu = { menuExpanded = false },
            onModeSelected = { mode ->
                onAction(PracticeAction.ChangePracticeMode(mode))
                menuExpanded = false
            }
        )
        if (state.practiceMode != PracticeMode.Practice) {
            Column(
                modifier = Modifier.padding(
                    horizontal = AppSpacing.surfaceEdge,
                    vertical = AppSpacing.itemGap
                )
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row {
                    ParentNavigationButton(
                        direction = ParentNavigationDirection.Previous,
                        enabled = state.practiceLevel != PracticeLevel.Sentence &&
                            state.canNavigatePreviousParent,
                        onClick = {
                            onAction(PracticeAction.PreviousParentSentence)
                        }
                    )
                    ParentNavigationButton(
                        direction = ParentNavigationDirection.Next,
                        enabled = state.practiceLevel != PracticeLevel.Sentence &&
                            state.canNavigateNextParent,
                        onClick = {
                            onAction(PracticeAction.NextParentSentence)
                        }
                    )
                }
                Row {
                    IntervalTypeSelector(
                        selectedType = state.practiceLevel,
                        enabled = !state.isTimelineMutationPending,
                        onTypeSelected = {
                            onAction(PracticeAction.ChangePracticeLevel(it))
                        }
                    )
                    IconButton(
                        enabled = state.practiceLevel != PracticeLevel.Word &&
                            !state.isTimelineMutationPending,
                        onClick = {
                            when (state.practiceLevel) {
                                PracticeLevel.Sentence -> {
                                    onAction(PracticeAction.SplitCurrentSentence)
                                }
                                PracticeLevel.Phrase -> {
                                    onAction(PracticeAction.SplitCurrentPhrase)
                                }
                                PracticeLevel.Word -> Unit
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = when (state.practiceLevel) {
                                PracticeLevel.Sentence -> "Añadir oración"
                                PracticeLevel.Phrase -> "Añadir frase"
                                PracticeLevel.Word -> "Añadir intervalo"
                            }
                        )
                    }
                }
            }
                BoxWithConstraints {
                    InteractiveWaveform(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    amplitudes = visibleWaveform,
                    cursorProgress = cursorProgress.takeIf { shouldShowPlaybackCursor },
                    zoomAnchorProgress = cursorProgress,
                    windowStartMs = windowStartMs,
                    windowDurationMs = visibleWindowDurationMs,
                    timelineDurationMs = effectiveWaveformDurationMs,
                    amplitudeStartProgress = amplitudeStartProgress,
                    amplitudeEndProgress = amplitudeEndProgress,
                    intervalMarkers = intervalMarkers,
                    intervalColor = MaterialTheme.colorScheme.tertiary,
                    regions = timelineRegions,
                    selectionRegions = selectableTimelineRegions,
                    minimumSelectionWidth = MIN_SELECTABLE_SENTENCE_WIDTH,
                    primaryRegionColor = MaterialTheme.colorScheme.primary.copy(
                        alpha = 0.18f
                    ),
                    highlightedRegionColor = AppSemanticColors.HighlightRegion,
                    interactiveMarkers = interactiveMarkers,
                    onZoomChange = { zoomChange ->
                        boundaryContextMenu = null
                        phraseBoundaryContextMenu = null
                        wordBoundaryContextMenu = null
                        sentenceRegionContextMenu = null
                        onAction(
                            PracticeAction.ChangeWaveformZoom(
                                windowDurationMs = zoomChange.windowDurationMs,
                                anchorProgress = zoomChange.anchorProgress,
                                centerOnCursor = zoomChange.centerOnCursor
                            )
                        )
                    },
                    onPan = { pointerDeltaFraction ->
                        boundaryContextMenu = null
                        phraseBoundaryContextMenu = null
                        wordBoundaryContextMenu = null
                        sentenceRegionContextMenu = null
                        onAction(
                            PracticeAction.PanWaveform(pointerDeltaFraction)
                        )
                    },
                    onMarkerSelected = { markerId ->
                        boundaryContextMenu = null
                        phraseBoundaryContextMenu = null
                        wordBoundaryContextMenu = null
                        sentenceRegionContextMenu = null
                        markerSelections[markerId]?.let { marker ->
                            onAction(PracticeAction.SelectWaveformMarker(marker))
                        }
                    },
                    onMarkerLongPressed = { markerId ->
                        sentenceRegionContextMenu = null
                        when (val marker = markerSelections[markerId]) {
                            is WaveformMarkerSelection.SentenceBoundary -> {
                                phraseBoundaryContextMenu = null
                                wordBoundaryContextMenu = null
                                if (marker.isShared) {
                                    boundaryContextMenu = marker
                                    if (state.selectedWaveformMarker != marker) {
                                        onAction(
                                            PracticeAction.SelectWaveformMarker(marker)
                                        )
                                    }
                                }
                            }
                            is WaveformMarkerSelection.WordBoundary -> {
                                boundaryContextMenu = null
                                phraseBoundaryContextMenu = null
                                if (marker.isShared) {
                                    wordBoundaryContextMenu = marker
                                    if (state.selectedWaveformMarker != marker) {
                                        onAction(
                                            PracticeAction.SelectWaveformMarker(marker)
                                        )
                                    }
                                }
                            }
                            is WaveformMarkerSelection.PhraseBoundary -> {
                                boundaryContextMenu = null
                                wordBoundaryContextMenu = null
                                if (marker.isShared) {
                                    phraseBoundaryContextMenu = marker
                                    if (state.selectedWaveformMarker != marker) {
                                        onAction(
                                            PracticeAction.SelectWaveformMarker(marker)
                                        )
                                    }
                                }
                            }
                            else -> Unit
                        }
                    },
                    onMarkerDragged = { _, pointerFraction ->
                        boundaryContextMenu = null
                        phraseBoundaryContextMenu = null
                        wordBoundaryContextMenu = null
                        sentenceRegionContextMenu = null
                        onAction(PracticeAction.DragWaveformMarker(pointerFraction))
                    },
                    onMarkerDragFinished = {
                        onAction(PracticeAction.CommitWaveformMarkerDrag)
                    },
                    onRegionSelected = { regionId ->
                        boundaryContextMenu = null
                        phraseBoundaryContextMenu = null
                        wordBoundaryContextMenu = null
                        sentenceRegionContextMenu = null
                        selectableTimelineIds[regionId]?.let { item ->
                            val action = when (state.practiceLevel) {
                                PracticeLevel.Sentence -> {
                                    PracticeAction.SelectSentenceFromWaveform(item.id)
                                }
                                PracticeLevel.Phrase -> {
                                    PracticeAction.SelectPhraseFromWaveform(item.id)
                                }
                                PracticeLevel.Word -> {
                                    PracticeAction.SelectWordFromWaveform(item.id)
                                }
                            }
                            action?.let(onAction)
                        }
                    },
                    onRegionLongPressed = { regionId, anchorProgress ->
                        boundaryContextMenu = null
                        phraseBoundaryContextMenu = null
                        wordBoundaryContextMenu = null
                        selectableTimelineIds[regionId]
                            ?.takeIf { state.practiceLevel == PracticeLevel.Sentence }
                            ?.takeIf { it.id == state.activeSentenceId }
                            ?.let { item ->
                                sentenceRegionContextMenu = SentenceRegionContextMenu(
                                    sentenceId = item.id,
                                    anchorProgress = anchorProgress
                                )
                            }
                    }
                )

                boundaryContextMenu?.let { boundary ->
                    val boundaryTimeMs = SentenceBoundaryMarkers.timeMs(
                        boundary,
                        state.sentences
                    ) ?: return@let
                    val progress = WaveformCoordinates.progressForTime(
                        timeMs = boundaryTimeMs,
                        windowStartMs = windowStartMs,
                        windowDurationMs = visibleWindowDurationMs
                    )
                    if (progress in 0f..1f) {
                        val anchorSize = 48.dp
                        val maximumOffset = (maxWidth - anchorSize).coerceAtLeast(0.dp)
                        val anchorOffset = (
                            maxWidth * progress - anchorSize / 2
                        ).coerceIn(0.dp, maximumOffset)
                        Box(
                            modifier = Modifier
                                .offset(x = anchorOffset, y = 20.dp)
                                .size(anchorSize)
                        ) {
                            DropdownMenu(
                                expanded = true,
                                onDismissRequest = { boundaryContextMenu = null }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Separar") },
                                    onClick = {
                                        onAction(
                                            PracticeAction.SeparateSentenceBoundary(
                                                boundary
                                            )
                                        )
                                        boundaryContextMenu = null
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Eliminar") },
                                    onClick = {
                                        boundaryPendingDeletion = boundary
                                        boundaryContextMenu = null
                                    }
                                )
                            }
                        }
                    }
                }

                phraseBoundaryContextMenu?.let { boundary ->
                    val boundaryTimeMs = PhraseBoundaryMarkers.timeMs(
                        boundary,
                        state.activeSentencePhrases
                    ) ?: return@let
                    val progress = WaveformCoordinates.progressForTime(
                        timeMs = boundaryTimeMs,
                        windowStartMs = windowStartMs,
                        windowDurationMs = visibleWindowDurationMs
                    )
                    if (progress in 0f..1f) {
                        val anchorSize = 48.dp
                        val maximumOffset = (maxWidth - anchorSize).coerceAtLeast(0.dp)
                        val anchorOffset = (
                            maxWidth * progress - anchorSize / 2
                        ).coerceIn(0.dp, maximumOffset)
                        Box(
                            modifier = Modifier
                                .offset(x = anchorOffset, y = 20.dp)
                                .size(anchorSize)
                        ) {
                            DropdownMenu(
                                expanded = true,
                                onDismissRequest = { phraseBoundaryContextMenu = null }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Separar") },
                                    onClick = {
                                        onAction(
                                            PracticeAction.SeparatePhraseBoundary(boundary)
                                        )
                                        phraseBoundaryContextMenu = null
                                    }
                                )
                            }
                        }
                    }
                }

                wordBoundaryContextMenu?.let { boundary ->
                    val boundaryTimeMs = WordBoundaryMarkers.timeMs(
                        boundary,
                        state.activePhraseWords
                    ) ?: return@let
                    val progress = WaveformCoordinates.progressForTime(
                        timeMs = boundaryTimeMs,
                        windowStartMs = windowStartMs,
                        windowDurationMs = visibleWindowDurationMs
                    )
                    if (progress in 0f..1f) {
                        val anchorSize = 48.dp
                        val maximumOffset = (maxWidth - anchorSize).coerceAtLeast(0.dp)
                        val anchorOffset = (
                            maxWidth * progress - anchorSize / 2
                        ).coerceIn(0.dp, maximumOffset)
                        Box(
                            modifier = Modifier
                                .offset(x = anchorOffset, y = 20.dp)
                                .size(anchorSize)
                        ) {
                            DropdownMenu(
                                expanded = true,
                                onDismissRequest = { wordBoundaryContextMenu = null }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Separar") },
                                    onClick = {
                                        onAction(
                                            PracticeAction.SeparateWordBoundary(boundary)
                                        )
                                        wordBoundaryContextMenu = null
                                    }
                                )
                            }
                        }
                    }
                }

                    sentenceRegionContextMenu?.let { contextMenu ->
                    val sentence = state.sentences.firstOrNull {
                        it.id == contextMenu.sentenceId &&
                            it.id == state.activeSentenceId
                    } ?: return@let
                    val anchorSize = 48.dp
                    val maximumOffset = (maxWidth - anchorSize).coerceAtLeast(0.dp)
                    val anchorOffset = (
                        maxWidth * contextMenu.anchorProgress - anchorSize / 2
                    ).coerceIn(0.dp, maximumOffset)
                    Box(
                        modifier = Modifier
                            .offset(x = anchorOffset, y = 48.dp)
                            .size(anchorSize)
                    ) {
                        DropdownMenu(
                            expanded = true,
                            onDismissRequest = { sentenceRegionContextMenu = null }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (sentence.isHighlighted) {
                                            "Desdestacar"
                                        } else {
                                            "Destacar"
                                        }
                                    )
                                },
                                onClick = {
                                    onAction(
                                        PracticeAction.ToggleSentenceHighlight(sentence.id)
                                    )
                                    sentenceRegionContextMenu = null
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Editar") },
                                onClick = {
                                    openSentenceEditor(sentence.id)
                                    sentenceRegionContextMenu = null
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Eliminar") },
                                enabled = false,
                                onClick = {}
                            )
                        }
                    }
                    }
                }
            }
        }
        if (state.practiceMode != PracticeMode.Edit) {
            SentenceToolbar(
                displayMode = sentenceDisplayMode,
                filter = state.sentenceFilter,
                enabled = !state.isTimelineMutationPending,
                practiceLevel = state.practiceLevel,
                previousParentEnabled = state.canNavigatePreviousParent,
                nextParentEnabled = state.canNavigateNextParent,
                onChangeDisplayMode = {
                    sentenceDisplayMode = sentenceDisplayMode.next()
                },
                onChangeFilter = {
                    onAction(PracticeAction.ChangeSentenceFilter(it))
                },
                onPracticeLevelSelected = {
                    onAction(PracticeAction.ChangePracticeLevel(it))
                },
                onPreviousParent = {
                    onAction(PracticeAction.PreviousParentSentence)
                },
                onNextParent = {
                    onAction(PracticeAction.NextParentSentence)
                },
                modifier = Modifier.padding(horizontal = AppSpacing.screenContent)
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                state = sentenceListState,
                contentPadding = PaddingValues(horizontal = AppSpacing.surfaceEdge),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.compact)
            ) {
                items(
                    items = visibleTimelineItems,
                    key = { timelineRegionId(state.practiceLevel, it.id) }
                ) { item ->
                    TimedSentenceItem(
                        sentence = TimedSentence(
                            timestamp = formatPracticeTimestamp(item.startTimeMs),
                            original = item.transcription,
                            translation = item.translation,
                            startTimeMs = item.startTimeMs,
                            endTimeMs = item.endTimeMs
                        ),
                        showOriginal =
                            state.practiceLevel == PracticeLevel.Word ||
                                sentenceDisplayMode != SentenceDisplayMode.TimestampOnly,
                        showTranslation =
                            sentenceDisplayMode == SentenceDisplayMode.All,
                        isActive = item.id == activeTimelineItemId,
                        isHighlighted = item.isHighlighted,
                        modifier = Modifier.combinedClickable(
                            enabled = !state.isTimelineMutationPending,
                            onClick = {
                                when (state.practiceLevel) {
                                    PracticeLevel.Sentence -> {
                                        onAction(PracticeAction.PlaySentence(item.id))
                                    }
                                    PracticeLevel.Phrase -> {
                                        onAction(PracticeAction.PlayPhrase(item.id))
                                    }
                                    PracticeLevel.Word -> {
                                        onAction(PracticeAction.PlayWord(item.id))
                                    }
                                }
                            },
                            onLongClick = if (
                                state.practiceLevel == PracticeLevel.Sentence
                            ) {
                                { openSentenceEditor(item.id) }
                            } else {
                                null
                            }
                        )
                    )
                }
            }
        }
        PlaybackControls(
            isPlaybackRequested = state.isPlaybackRequested,
            enabled = state.canPlayCurrentSentence,
            previousAndPlayEnabled = state.canPlayPrevious,
            previousEnabled = state.canNavigatePrevious,
            nextEnabled = state.canNavigateNext,
            nextAndPlayEnabled = state.canPlayNext,
            onPreviousAndPlayClick = {
                onAction(PracticeAction.PreviousSentenceAndPlay)
            },
            onPlayPause = { onAction(PracticeAction.PlayPause) },
            onPreviousClick = { onAction(PracticeAction.PreviousSentence) },
            onNextClick = { onAction(PracticeAction.NextSentence) },
            onNextAndPlayClick = {
                onAction(PracticeAction.NextSentenceAndPlay)
            },
            modifier = Modifier.padding(
                top = AppSpacing.compact,
                bottom = AppSpacing.itemGap
            )
        )
    }

    state.sentences.firstOrNull { it.id == sentenceEditorId }?.let { sentence ->
        SentenceEditorDialog(
            sentence = sentence,
            mediaUri = state.content?.mediaUri.orEmpty(),
            onTranscribe = {
                onAction(PracticeAction.TranscribeSentence(sentence.id))
            },
            onTranslate = {
                onAction(PracticeAction.TranslateSentence(sentence.id))
            },
            onSave = { originalText, translatedText, isHighlighted ->
                onAction(
                    PracticeAction.SaveSentenceDetails(
                        sentenceId = sentence.id,
                        originalText = originalText,
                        translatedText = translatedText,
                        isHighlighted = isHighlighted
                    )
                )
            },
            onDismiss = {
                sentenceEditorId = null
                val shouldResumeMainPlayback =
                    resumeMainPlaybackAfterEditor && !state.isPlaybackRequested
                resumeMainPlaybackAfterEditor = false
                if (shouldResumeMainPlayback) {
                    onAction(PracticeAction.PlayPause)
                }
            }
        )
    }

    boundaryPendingDeletion?.let { boundary ->
        AlertDialog(
            onDismissRequest = { boundaryPendingDeletion = null },
            title = { Text("Eliminar intervalo") },
            text = {
                Text(
                    "Las dos oraciones separadas por este intervalo se unirán. " +
                        "¿Deseas continuar?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAction(
                            PracticeAction.DeleteSentenceBoundary(
                                leftSentenceId = requireNotNull(
                                    boundary.endingSentenceId
                                ),
                                rightSentenceId = requireNotNull(
                                    boundary.startingSentenceId
                                )
                            )
                        )
                        boundaryPendingDeletion = null
                    }
                ) {
                    Text(
                        text = "Eliminar",
                        color = AppSemanticColors.Destructive
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { boundaryPendingDeletion = null }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun IntervalTypeSelector(
    selectedType: PracticeLevel,
    enabled: Boolean,
    onTypeSelected: (PracticeLevel) -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .combinedClickable(
                    enabled = enabled,
                    onClick = {},
                    onLongClickLabel = "Mostrar tipos de intervalo",
                    onLongClick = { menuExpanded = true }
                )
                .semantics {
                    contentDescription =
                        "Intervalo cuadrado ${selectedType.number}"
                },
            contentAlignment = Alignment.Center
        ) {
            IntervalTypeGlyph(
                type = selectedType,
                isSelected = true,
                tint = if (enabled) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                }
            )
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            PracticeLevel.entries.forEach { option ->
                DropdownMenuItem(
                    enabled = option.isImplemented,
                    text = {
                        IntervalTypeGlyph(
                            type = option,
                            isSelected = option == selectedType,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        onTypeSelected(option)
                        menuExpanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun IntervalTypeGlyph(
    type: PracticeLevel,
    isSelected: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(18.dp)
        ) {
            val strokeWidth = 2.dp.toPx()
            val strokeInset = strokeWidth / 2f
            val topLeft = Offset(strokeInset, strokeInset)
            val squareSize = Size(
                width = size.width - strokeWidth,
                height = size.height - strokeWidth
            )
            if (isSelected) {
                drawRect(
                    color = tint,
                    topLeft = topLeft,
                    size = squareSize
                )
            }
            drawRect(
                color = tint,
                topLeft = topLeft,
                size = squareSize,
                style = Stroke(width = strokeWidth)
            )
        }
        Text(
            text = type.subscript,
            color = tint,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.align(Alignment.BottomEnd)
        )
    }
}

@Composable
private fun ParentNavigationButton(
    direction: ParentNavigationDirection,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(48.dp)
    ) {
        Icon(
            imageVector = when (direction) {
                ParentNavigationDirection.Previous -> {
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft
                }
                ParentNavigationDirection.Next -> {
                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                }
            },
            contentDescription = when (direction) {
                ParentNavigationDirection.Previous -> "Oración anterior"
                ParentNavigationDirection.Next -> "Oración siguiente"
            }
        )
    }
}

@Composable
private fun PracticeHeader(
    title: String,
    mode: PracticeMode,
    menuExpanded: Boolean,
    onBack: () -> Unit,
    onOpenMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onModeSelected: (PracticeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    AppScreenHeader(
        modifier = modifier,
        contentPadding = PaddingValues(
            horizontal = AppSpacing.surfaceEdge,
            vertical = 0.dp
        )
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Volver a inicio"
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.weight(1f),
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Box {
            IconButton(onClick = onOpenMenu) {
                ModeBadge(
                    mode = mode,
                    contentDescription = "Modo ${mode.label}"
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = onDismissMenu
            ) {
                PracticeMode.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        leadingIcon = {
                            ModeBadge(
                                mode = option,
                                size = 28.dp,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            if (option == mode) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null
                                )
                            }
                        },
                        onClick = { onModeSelected(option) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeBadge(
    mode: PracticeMode,
    size: androidx.compose.ui.unit.Dp = 32.dp,
    contentDescription: String?
) {
    val accessibilityModifier = if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
        }
    } else {
        Modifier
    }
    Surface(
        modifier = accessibilityModifier.size(size),
        shape = CircleShape,
        color = mode.color
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = mode.initial,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun SentenceToolbar(
    displayMode: SentenceDisplayMode,
    filter: SentenceFilter,
    enabled: Boolean,
    practiceLevel: PracticeLevel,
    previousParentEnabled: Boolean,
    nextParentEnabled: Boolean,
    onChangeDisplayMode: () -> Unit,
    onChangeFilter: (SentenceFilter) -> Unit,
    onPracticeLevelSelected: (PracticeLevel) -> Unit,
    onPreviousParent: () -> Unit,
    onNextParent: () -> Unit,
    modifier: Modifier = Modifier
) {
    var filterMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.compact),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = when (practiceLevel) {
                PracticeLevel.Sentence -> "Oraciones"
                PracticeLevel.Phrase -> "Frases"
                PracticeLevel.Word -> "Palabras"
            },
            style = MaterialTheme.typography.titleMedium
        )
        Row {
            ParentNavigationButton(
                direction = ParentNavigationDirection.Previous,
                enabled = enabled &&
                    practiceLevel != PracticeLevel.Sentence &&
                    previousParentEnabled,
                onClick = onPreviousParent
            )
            ParentNavigationButton(
                direction = ParentNavigationDirection.Next,
                enabled = enabled &&
                    practiceLevel != PracticeLevel.Sentence &&
                    nextParentEnabled,
                onClick = onNextParent
            )
            IntervalTypeSelector(
                selectedType = practiceLevel,
                enabled = enabled,
                onTypeSelected = onPracticeLevelSelected
            )
            IconButton(
                enabled = enabled,
                onClick = onChangeDisplayMode
            ) {
                Icon(
                    imageVector = when (displayMode) {
                        SentenceDisplayMode.All -> Icons.Default.Visibility
                        SentenceDisplayMode.Transcription -> Icons.Default.RemoveRedEye
                        SentenceDisplayMode.TimestampOnly -> Icons.Default.VisibilityOff
                    },
                    contentDescription = when (displayMode) {
                        SentenceDisplayMode.All -> "Vista completa"
                        SentenceDisplayMode.Transcription -> {
                            "Tiempo y transcripción"
                        }
                        SentenceDisplayMode.TimestampOnly -> "Solo tiempo"
                    }
                )
            }
            Box {
                IconButton(
                    enabled = enabled && practiceLevel == PracticeLevel.Sentence,
                    onClick = { filterMenuExpanded = true }
                ) {
                    Icon(
                        imageVector = Icons.Default.FilterList,
                        contentDescription = "Filtrar oraciones: ${filter.label}",
                        tint = if (filter == SentenceFilter.All) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
                DropdownMenu(
                    expanded = filterMenuExpanded,
                    onDismissRequest = { filterMenuExpanded = false }
                ) {
                    SentenceFilter.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            trailingIcon = {
                                if (filter == option) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null
                                    )
                                }
                            },
                            onClick = {
                                onChangeFilter(option)
                                filterMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

private enum class SentenceDisplayMode {
    All,
    Transcription,
    TimestampOnly;

    fun next(): SentenceDisplayMode = when (this) {
        All -> Transcription
        Transcription -> TimestampOnly
        TimestampOnly -> All
    }
}

private enum class ParentNavigationDirection {
    Previous,
    Next
}

private val SentenceFilter.label: String
    get() = when (this) {
        SentenceFilter.All -> "Todas"
        SentenceFilter.Highlighted -> "Destacadas"
        SentenceFilter.NotHighlighted -> "No destacadas"
    }

private val PracticeMode.initial: String
    get() = when (this) {
        PracticeMode.Mixed -> "M"
        PracticeMode.Edit -> "E"
        PracticeMode.Practice -> "P"
    }

private val PracticeMode.label: String
    get() = when (this) {
        PracticeMode.Mixed -> "Modo mixto"
        PracticeMode.Edit -> "Modo editar"
        PracticeMode.Practice -> "Modo practicar"
    }

private val PracticeMode.color: Color
    get() = when (this) {
        PracticeMode.Mixed -> AppSemanticColors.MixedMode
        PracticeMode.Edit -> AppSemanticColors.EditMode
        PracticeMode.Practice -> AppSemanticColors.PracticeMode
    }

private fun timelineRegionId(level: PracticeLevel, itemId: Long): String {
    return "${level.name}:$itemId"
}

private data class PracticeTimelineItemUi(
    val id: Long,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val transcription: String,
    val translation: String,
    val isHighlighted: Boolean
)

private data class SentenceRegionContextMenu(
    val sentenceId: Long,
    val anchorProgress: Float
)

private const val PLAYBACK_CURSOR_MARKER_ID = "playback_cursor"
private val MIN_SELECTABLE_SENTENCE_WIDTH = 56.dp

@Composable
private fun PlaybackControls(
    isPlaybackRequested: Boolean,
    enabled: Boolean,
    previousAndPlayEnabled: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    nextAndPlayEnabled: Boolean,
    onPreviousAndPlayClick: () -> Unit,
    onPlayPause: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onNextAndPlayClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.wrapContentWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onPreviousAndPlayClick,
            enabled = previousAndPlayEnabled,
            modifier = Modifier.size(52.dp)
        ) {
            Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = "Ir atrás y reproducir",
                modifier = Modifier.size(32.dp)
            )
        }
        IconButton(
            onClick = onPreviousClick,
            enabled = previousEnabled,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "Ir atrás",
                modifier = Modifier.size(30.dp)
            )
        }
        IconButton(
            onClick = onPlayPause,
            enabled = enabled,
            modifier = Modifier.size(64.dp)
        ) {
            Icon(
                imageVector = if (isPlaybackRequested) {
                    Icons.Default.Pause
                } else {
                    Icons.Default.PlayArrow
                },
                contentDescription = if (isPlaybackRequested) {
                    "Pausar"
                } else {
                    "Reproducir"
                },
                modifier = Modifier.size(42.dp)
            )
        }
        IconButton(
            onClick = onNextClick,
            enabled = nextEnabled,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Ir a la siguiente oración",
                modifier = Modifier.size(30.dp)
            )
        }
        IconButton(
            onClick = onNextAndPlayClick,
            enabled = nextAndPlayEnabled,
            modifier = Modifier.size(52.dp)
        ) {
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = "Ir a la siguiente oración y reproducir",
                modifier = Modifier.size(32.dp)
            )
        }
    }
}
