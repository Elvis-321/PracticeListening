package com.example.practicelistening.ui.practice

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.practicelistening.data.local.ListeningContentEntity
import com.example.practicelistening.data.local.SentenceEntity
import com.example.practicelistening.data.repository.PracticeRepository
import com.example.practicelistening.media.AudioPlayerController
import com.example.practicelistening.media.AudioPractice
import com.example.practicelistening.media.AudioSentence
import com.example.practicelistening.media.MediaControllerAudioController
import com.example.practicelistening.media.WaveformExtractor
import com.example.practicelistening.media.WaveformFileStore
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

class PracticeViewModel(
    application: Application,
    private val repository: PracticeRepository,
    private val audioPlayer: AudioPlayerController = MediaControllerAudioController(application)
) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(PracticeUiState())
    val uiState: StateFlow<PracticeUiState> = _uiState.asStateFlow()

    private var practiceJob: Job? = null
    private var waveformJob: Job? = null
    private var selectedContentId: Long? = null
    private var focusedSentenceId: Long? = null
    private var cursorAtSentenceStartId: Long? = null
    private var isUserSeeking = false
    private var resumeAfterUserSeek = false
    private var persistedSentences: List<SentenceEntity> = emptyList()
    private var markerAutoScrollJob: Job? = null
    private var markerAutoScrollDirection = 0
    private var markerPointerFraction = 0f

    init {
        observePlayer()
    }

    fun selectContent(content: ListeningContentEntity) {
        val contentChanged = selectedContentId != content.id
        val mediaChanged = _uiState.value.content?.mediaUri != content.mediaUri
        selectedContentId = content.id

        if (contentChanged) {
            focusedSentenceId = null
            cursorAtSentenceStartId = null
            isUserSeeking = false
            resumeAfterUserSeek = false
            _uiState.value = PracticeUiState(content = content)
            observePractice(content.id)
        } else {
            _uiState.update { state -> state.copy(content = content) }
        }

        if (contentChanged || mediaChanged) {
            loadWaveform(content)
        }
    }

    fun onAction(action: PracticeAction) {
        when (action) {
            PracticeAction.PlayPause -> togglePlayback()
            PracticeAction.Pause -> pausePlayback()
            PracticeAction.PreviousSentence -> navigatePrevious(shouldPlay = false)
            PracticeAction.PreviousSentenceAndPlay -> navigatePrevious(shouldPlay = true)
            PracticeAction.NextSentence -> navigateNext(shouldPlay = false)
            PracticeAction.NextSentenceAndPlay -> navigateNext(shouldPlay = true)
            is PracticeAction.PlaySentence -> playSentence(action.sentenceId)
            is PracticeAction.PlaySentenceRepeated -> playSentence(
                sentenceId = action.sentenceId,
                repeat = true
            )
            is PracticeAction.SaveSentenceDetails -> saveSentenceDetails(action)
            PracticeAction.SplitCurrentSentence -> splitCurrentSentence()
            is PracticeAction.ChangeWaveformZoom -> changeWaveformZoom(
                action.windowDurationMs
            )
            is PracticeAction.SelectWaveformMarker -> selectWaveformMarker(action.marker)
            is PracticeAction.DragWaveformMarker -> dragWaveformMarker(
                action.pointerFraction
            )
            PracticeAction.CommitWaveformMarkerDrag -> commitWaveformMarkerDrag()
        }
    }

    private fun observePractice(contentId: Long) {
        practiceJob?.cancel()
        practiceJob = viewModelScope.launch {
            repository.observePractice(contentId).collectLatest { practice ->
                if (selectedContentId != contentId) return@collectLatest
                if (practice.content == null) {
                    clearSelection()
                    return@collectLatest
                }
                persistedSentences = practice.sentences
                audioPlayer.setPractice(
                    AudioPractice(
                        contentId = practice.content.id,
                        title = practice.content.title,
                        mediaUri = practice.content.mediaUri,
                        durationMs = practice.content.durationMs,
                        sentences = practice.sentences.map { sentence ->
                            AudioSentence(
                                id = sentence.id,
                                startTimeMs = sentence.startTimeMs,
                                endTimeMs = sentence.endTimeMs,
                                text = sentence.originalText
                            )
                        }
                    )
                )
                _uiState.update { state ->
                    val sentences = if (state.isDraggingWaveformMarker) {
                        state.sentences
                    } else {
                        practice.sentences
                    }
                    deriveState(
                        state.copy(
                            content = practice.content,
                            sentences = sentences,
                            selectedWaveformMarker = validateMarkerSelection(
                                state.selectedWaveformMarker,
                                sentences
                            )
                        )
                    )
                }
            }
        }
    }

    private fun observePlayer() {
        viewModelScope.launch {
            audioPlayer.state.collectLatest { playerState ->
                if (playerState.isPlaying) cursorAtSentenceStartId = null
                if (
                    playerState.isPlaying ||
                    _uiState.value.selectedWaveformMarker !is
                    WaveformMarkerSelection.SentenceBoundary
                ) {
                    playerState.activeSentenceId?.let { focusedSentenceId = it }
                }
                _uiState.update { currentState ->
                    val position = if (isUserSeeking) {
                        currentState.currentPositionMs
                    } else {
                        playerState.currentPositionMs
                    }
                    val windowStart = keepPositionVisible(
                        positionMs = position,
                        currentStartMs = currentState.waveformWindowStartMs,
                        windowDurationMs = currentState.waveformWindowMs,
                        durationMs = playerState.durationMs
                    )
                    deriveState(
                        currentState.copy(
                            currentPositionMs = position,
                            durationMs = playerState.durationMs,
                            isPlaying = playerState.isPlaying,
                            isPrepared = playerState.isPrepared,
                            isSeeking = playerState.isSeeking || isUserSeeking,
                            waveformWindowStartMs = windowStart,
                            errorMessage = playerState.errorMessage,
                            selectedWaveformMarker = if (
                                playerState.isPlaying &&
                                currentState.selectedWaveformMarker is
                                WaveformMarkerSelection.SentenceBoundary
                            ) {
                                WaveformMarkerSelection.PlaybackCursor
                            } else {
                                currentState.selectedWaveformMarker
                            }
                        )
                    )
                }
            }
        }
    }

    private fun togglePlayback() {
        val state = _uiState.value
        if (!state.isPrepared) return

        val selectedBoundary = state.selectedWaveformMarker as?
            WaveformMarkerSelection.SentenceBoundary
        if (selectedBoundary != null) {
            val sentenceIndex = state.sentences.indexOfFirst {
                it.id == selectedBoundary.rightSentenceId
            }
            playSentenceAt(sentenceIndex)
            return
        }

        if (state.isPlaying || state.isSeeking) {
            audioPlayer.pause()
            return
        }

        val sentenceIndex = sentencePivotIndex(state)
        val sentence = state.sentences.getOrNull(sentenceIndex) ?: return
        val pausedRange = audioPlayer.state.value.playbackRange
        val canResume = pausedRange?.last == sentence.endTimeMs &&
            state.currentPositionMs >= sentence.startTimeMs &&
            state.currentPositionMs < sentence.endTimeMs
        if (canResume) {
            focusedSentenceId = sentence.id
            _uiState.update {
                deriveState(
                    it.copy(
                        selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                        isDraggingWaveformMarker = false
                    )
                )
            }
            audioPlayer.playRange(state.currentPositionMs, sentence.endTimeMs)
        } else {
            playSentenceAt(sentenceIndex)
        }
    }

    private fun pausePlayback() {
        if (_uiState.value.isPlaying || _uiState.value.isSeeking) {
            audioPlayer.pause()
        }
    }

    private fun navigatePrevious(shouldPlay: Boolean) {
        val state = _uiState.value
        if (!state.isPrepared) return
        val pivotIndex = sentencePivotIndex(state)
        val currentSentence = state.sentences.getOrNull(pivotIndex) ?: return
        val selectedBoundary = state.selectedWaveformMarker as?
            WaveformMarkerSelection.SentenceBoundary
        val effectivePositionMs = if (selectedBoundary != null) {
            currentSentence.startTimeMs
        } else {
            state.currentPositionMs
        }
        val isAtCurrentStart = cursorAtSentenceStartId == currentSentence.id ||
            effectivePositionMs <= currentSentence.startTimeMs
        val targetIndex = if (!isAtCurrentStart) {
            pivotIndex
        } else {
            pivotIndex - 1
        }
        moveToSentence(targetIndex, shouldPlay)
    }

    private fun navigateNext(shouldPlay: Boolean) {
        val state = _uiState.value
        if (!state.isPrepared) return
        moveToSentence(sentencePivotIndex(state) + 1, shouldPlay)
    }

    private fun playSentence(sentenceId: Long, repeat: Boolean = false) {
        val index = _uiState.value.sentences.indexOfFirst { it.id == sentenceId }
        if (repeat) {
            moveToSentence(index, shouldPlay = true, repeat = true)
        } else {
            playSentenceAt(index)
        }
    }

    private fun saveSentenceDetails(action: PracticeAction.SaveSentenceDetails) {
        viewModelScope.launch {
            repository.updateSentenceDetails(
                sentenceId = action.sentenceId,
                originalText = action.originalText.trim(),
                translatedText = action.translatedText.trim(),
                isHighlighted = action.isHighlighted
            )
        }
    }

    private fun playSentenceAt(index: Int) {
        moveToSentence(index, shouldPlay = true)
    }

    private fun moveToSentence(
        index: Int,
        shouldPlay: Boolean,
        repeat: Boolean = false
    ) {
        val state = _uiState.value
        val sentence = state.sentences.getOrNull(index) ?: return
        stopMarkerAutoScroll()
        focusedSentenceId = sentence.id
        cursorAtSentenceStartId = sentence.id.takeUnless { shouldPlay }
        isUserSeeking = false
        resumeAfterUserSeek = false
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = sentence.startTimeMs,
                    activeSentenceId = sentence.id,
                    selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                    isDraggingWaveformMarker = false,
                    waveformWindowStartMs = centeredWindowStart(
                        positionMs = sentence.startTimeMs,
                        windowDurationMs = currentState.waveformWindowMs,
                        durationMs = currentState.durationMs
                    )
                )
            )
        }
        if (shouldPlay) {
            audioPlayer.playRange(
                startMs = sentence.startTimeMs,
                endMs = sentence.endTimeMs,
                repeat = repeat
            )
        } else {
            audioPlayer.seekTo(sentence.startTimeMs, playWhenReady = false)
        }
    }

    private fun previewSeek(positionMs: Long) {
        val state = _uiState.value
        if (!state.isPrepared) return
        if (!isUserSeeking) {
            resumeAfterUserSeek = state.isPlaying
            audioPlayer.pause()
            isUserSeeking = true
            focusedSentenceId = null
            cursorAtSentenceStartId = null
        }
        val target = positionMs.coerceIn(0L, state.durationMs)
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = target,
                    isSeeking = true,
                    selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                    waveformWindowStartMs = keepPositionVisible(
                        positionMs = target,
                        currentStartMs = currentState.waveformWindowStartMs,
                        windowDurationMs = currentState.waveformWindowMs,
                        durationMs = currentState.durationMs
                    )
                )
            )
        }
    }

    private fun commitSeek() {
        if (!isUserSeeking) return
        val target = _uiState.value.currentPositionMs
        val shouldResume = resumeAfterUserSeek
        isUserSeeking = false
        resumeAfterUserSeek = false
        audioPlayer.seekTo(target, playWhenReady = shouldResume)
    }

    private fun splitCurrentSentence() {
        val contentId = selectedContentId ?: return
        val splitTimeMs = _uiState.value.currentPositionMs
        focusedSentenceId = null
        viewModelScope.launch {
            repository.splitSentence(contentId, splitTimeMs)
        }
    }

    private fun changeWaveformZoom(requestedWindowMs: Long) {
        val state = _uiState.value
        val maximumWindow = state.durationMs.coerceAtLeast(DEFAULT_WAVEFORM_WINDOW_MS)
        val windowDuration = requestedWindowMs.coerceIn(
            MIN_WAVEFORM_WINDOW_MS,
            maximumWindow
        )
        _uiState.update {
            it.copy(
                waveformWindowMs = windowDuration,
                waveformWindowStartMs = centeredWindowStart(
                    positionMs = it.currentPositionMs,
                    windowDurationMs = windowDuration,
                    durationMs = it.durationMs
                )
            )
        }
    }

    private fun selectWaveformMarker(marker: WaveformMarkerSelection) {
        val validMarker = validateMarkerSelection(marker, _uiState.value.sentences) ?: return
        stopMarkerAutoScroll()
        if (validMarker is WaveformMarkerSelection.SentenceBoundary) {
            isUserSeeking = false
            resumeAfterUserSeek = false
            focusedSentenceId = validMarker.rightSentenceId
            cursorAtSentenceStartId = null
            pausePlayback()
        }
        _uiState.update {
            deriveState(
                it.copy(
                    selectedWaveformMarker = validMarker,
                    isDraggingWaveformMarker = false
                )
            )
        }
    }

    private fun dragWaveformMarker(pointerFraction: Float) {
        val marker = _uiState.value.selectedWaveformMarker ?: return
        markerPointerFraction = pointerFraction
        if (!_uiState.value.isDraggingWaveformMarker) {
            if (marker is WaveformMarkerSelection.SentenceBoundary) {
                pausePlayback()
            }
            _uiState.update { it.copy(isDraggingWaveformMarker = true) }
        }
        moveSelectedMarkerToPointer()
        updateMarkerAutoScroll()
    }

    private fun moveSelectedMarkerToPointer() {
        val state = _uiState.value
        val marker = state.selectedWaveformMarker ?: return
        val visibleWindowDuration = minOf(
            state.waveformWindowMs,
            state.durationMs.takeIf { it > 0L } ?: state.waveformWindowMs
        ).coerceAtLeast(1L)
        val requestedTimeMs = (
            state.waveformWindowStartMs +
                markerPointerFraction.coerceIn(0f, 1f) * visibleWindowDuration
        ).roundToLong()
        val bounds = markerBounds(marker) ?: return
        val timeMs = requestedTimeMs.coerceIn(bounds.first, bounds.last)

        when (marker) {
            WaveformMarkerSelection.PlaybackCursor -> previewSeek(timeMs)
            is WaveformMarkerSelection.SentenceBoundary -> {
                _uiState.update { currentState ->
                    val previewSentences = currentState.sentences.map { sentence ->
                        when (sentence.id) {
                            marker.leftSentenceId -> sentence.copy(endTimeMs = timeMs)
                            marker.rightSentenceId -> sentence.copy(startTimeMs = timeMs)
                            else -> sentence
                        }
                    }
                    deriveState(
                        currentState.copy(
                            sentences = previewSentences,
                            isDraggingWaveformMarker = true
                        )
                    )
                }
            }
        }
    }

    private fun commitWaveformMarkerDrag() {
        stopMarkerAutoScroll()
        val state = _uiState.value
        if (!state.isDraggingWaveformMarker) return

        when (val marker = state.selectedWaveformMarker) {
            WaveformMarkerSelection.PlaybackCursor -> {
                _uiState.update { it.copy(isDraggingWaveformMarker = false) }
                commitSeek()
            }
            is WaveformMarkerSelection.SentenceBoundary -> {
                val boundaryTimeMs = state.sentences
                    .firstOrNull { it.id == marker.leftSentenceId }
                    ?.endTimeMs
                if (boundaryTimeMs == null) {
                    _uiState.update {
                        deriveState(
                            it.copy(
                                sentences = persistedSentences,
                                isDraggingWaveformMarker = false
                            )
                        )
                    }
                    return
                }
                _uiState.update { it.copy(isDraggingWaveformMarker = false) }
                viewModelScope.launch {
                    val updated = runCatching {
                        repository.moveSentenceBoundary(
                            leftSentenceId = marker.leftSentenceId,
                            rightSentenceId = marker.rightSentenceId,
                            timeMs = boundaryTimeMs,
                            minimumSentenceDurationMs = MINIMUM_SENTENCE_DURATION_MS
                        )
                    }.getOrDefault(false)
                    if (!updated) {
                        _uiState.update {
                            deriveState(it.copy(sentences = persistedSentences))
                        }
                    }
                }
            }
            null -> _uiState.update { it.copy(isDraggingWaveformMarker = false) }
        }
    }

    private fun updateMarkerAutoScroll() {
        val direction = when {
            markerAutoScrollDirection < 0 &&
                markerPointerFraction <= AUTO_SCROLL_EXIT_EDGE_FRACTION -> -1
            markerAutoScrollDirection > 0 &&
                markerPointerFraction >= 1f - AUTO_SCROLL_EXIT_EDGE_FRACTION -> 1
            markerPointerFraction <= AUTO_SCROLL_ENTER_EDGE_FRACTION -> -1
            markerPointerFraction >= 1f - AUTO_SCROLL_ENTER_EDGE_FRACTION -> 1
            else -> 0
        }
        if (direction == 0 || !canAutoScroll(direction)) {
            stopMarkerAutoScroll()
            return
        }
        if (markerAutoScrollDirection == direction && markerAutoScrollJob?.isActive == true) {
            return
        }

        stopMarkerAutoScroll()
        markerAutoScrollDirection = direction
        markerAutoScrollJob = viewModelScope.launch {
            while (isActive && canAutoScroll(direction)) {
                val state = _uiState.value
                val visibleWindowDuration = minOf(
                    state.waveformWindowMs,
                    state.durationMs.takeIf { it > 0L } ?: state.waveformWindowMs
                ).coerceAtLeast(1L)
                val shiftMs = (
                    visibleWindowDuration * AUTO_SCROLL_WINDOWS_PER_SECOND *
                        AUTO_SCROLL_FRAME_MS / 1_000f
                ).roundToLong().coerceAtLeast(1L)
                val maximumStart = (
                    state.durationMs - visibleWindowDuration
                ).coerceAtLeast(0L)
                val newStart = (
                    state.waveformWindowStartMs + direction * shiftMs
                ).coerceIn(0L, maximumStart)
                if (newStart == state.waveformWindowStartMs) break

                _uiState.update { it.copy(waveformWindowStartMs = newStart) }
                moveSelectedMarkerToPointer()
                delay(AUTO_SCROLL_FRAME_MS)
            }
            markerAutoScrollDirection = 0
        }
    }

    private fun canAutoScroll(direction: Int): Boolean {
        val state = _uiState.value
        val marker = state.selectedWaveformMarker ?: return false
        val bounds = markerBounds(marker) ?: return false
        val markerTimeMs = markerTime(marker, state.sentences) ?: return false
        val visibleWindowDuration = minOf(
            state.waveformWindowMs,
            state.durationMs.takeIf { it > 0L } ?: state.waveformWindowMs
        ).coerceAtLeast(1L)
        val maximumStart = (state.durationMs - visibleWindowDuration).coerceAtLeast(0L)
        return when {
            direction < 0 -> state.waveformWindowStartMs > 0L && markerTimeMs > bounds.first
            direction > 0 -> state.waveformWindowStartMs < maximumStart &&
                markerTimeMs < bounds.last
            else -> false
        }
    }

    private fun markerBounds(marker: WaveformMarkerSelection): LongRange? {
        return when (marker) {
            WaveformMarkerSelection.PlaybackCursor -> 0L.._uiState.value.durationMs
            is WaveformMarkerSelection.SentenceBoundary -> {
                val left = persistedSentences.firstOrNull {
                    it.id == marker.leftSentenceId
                } ?: return null
                val right = persistedSentences.firstOrNull {
                    it.id == marker.rightSentenceId
                } ?: return null
                val minimum = left.startTimeMs + MINIMUM_SENTENCE_DURATION_MS
                val maximum = right.endTimeMs - MINIMUM_SENTENCE_DURATION_MS
                if (minimum > maximum) null else minimum..maximum
            }
        }
    }

    private fun markerTime(
        marker: WaveformMarkerSelection,
        sentences: List<SentenceEntity>
    ): Long? = when (marker) {
        WaveformMarkerSelection.PlaybackCursor -> _uiState.value.currentPositionMs
        is WaveformMarkerSelection.SentenceBoundary -> sentences
            .firstOrNull { it.id == marker.leftSentenceId }
            ?.endTimeMs
    }

    private fun validateMarkerSelection(
        marker: WaveformMarkerSelection?,
        sentences: List<SentenceEntity>
    ): WaveformMarkerSelection? {
        if (marker !is WaveformMarkerSelection.SentenceBoundary) return marker
        return marker.takeIf {
            sentences.zipWithNext().any { (left, right) ->
                left.id == marker.leftSentenceId && right.id == marker.rightSentenceId
            }
        }
    }

    private fun stopMarkerAutoScroll() {
        markerAutoScrollJob?.cancel()
        markerAutoScrollJob = null
        markerAutoScrollDirection = 0
    }

    private fun loadWaveform(content: ListeningContentEntity) {
        waveformJob?.cancel()
        _uiState.update {
            it.copy(
                waveformAmplitudes = emptyList(),
                waveformProcessedUntilMs = 0L,
                waveformWindowMs = DEFAULT_WAVEFORM_WINDOW_MS,
                waveformWindowStartMs = 0L
            )
        }
        waveformJob = viewModelScope.launch {
            val storedWaveform = content.waveformUri?.let { waveformUri ->
                runCatching {
                    val waveformFile = File(Uri.parse(waveformUri).path.orEmpty())
                    WaveformFileStore.read(waveformFile)
                }.getOrNull()
            }
            if (storedWaveform != null) {
                _uiState.update {
                    it.copy(
                        waveformAmplitudes = storedWaveform.amplitudes,
                        waveformProcessedUntilMs = storedWaveform.durationMs
                    )
                }
            } else {
                extractLegacyWaveform(content.mediaUri)
            }
        }
    }

    private suspend fun extractLegacyWaveform(mediaUri: String) {
        WaveformExtractor(getApplication())
            .extract(Uri.parse(mediaUri))
            .collectLatest { chunk ->
                _uiState.update {
                    it.copy(
                        waveformAmplitudes = it.waveformAmplitudes + chunk.amplitudes,
                        waveformProcessedUntilMs = chunk.processedUntilMs
                    )
                }
            }
    }

    private fun deriveState(state: PracticeUiState): PracticeUiState {
        val activeId = focusedSentenceId?.takeIf { focusedId ->
            state.sentences.any { it.id == focusedId }
        } ?: sentenceAt(state.sentences, state.currentPositionMs)?.id
        val pivotIndex = state.sentences.indexOfFirst { it.id == activeId }
        val activeSentence = state.sentences.getOrNull(pivotIndex)
        val boundaryIsSelected = state.selectedWaveformMarker is
            WaveformMarkerSelection.SentenceBoundary
        val canRestartCurrent = activeSentence != null &&
            !boundaryIsSelected &&
            cursorAtSentenceStartId != activeSentence.id &&
            state.currentPositionMs > activeSentence.startTimeMs
        return state.copy(
            activeSentenceId = activeId,
            canGoPrevious = state.isPrepared && pivotIndex >= 0 &&
                (canRestartCurrent || pivotIndex > 0),
            canGoNext = state.isPrepared && pivotIndex >= 0 &&
                pivotIndex < state.sentences.lastIndex
        )
    }

    private fun sentencePivotIndex(state: PracticeUiState): Int {
        val activeIndex = state.sentences.indexOfFirst { it.id == state.activeSentenceId }
        if (activeIndex >= 0) return activeIndex
        return if (state.currentPositionMs >= state.durationMs && state.sentences.isNotEmpty()) {
            state.sentences.lastIndex
        } else {
            -1
        }
    }

    private fun sentenceAt(
        sentences: List<SentenceEntity>,
        positionMs: Long
    ): SentenceEntity? {
        return sentences.firstOrNull { sentence ->
            positionMs >= sentence.startTimeMs && positionMs < sentence.endTimeMs
        } ?: sentences.lastOrNull()?.takeIf { positionMs == it.endTimeMs }
    }

    private fun keepPositionVisible(
        positionMs: Long,
        currentStartMs: Long,
        windowDurationMs: Long,
        durationMs: Long
    ): Long {
        val currentEndMs = currentStartMs + windowDurationMs
        return if (positionMs < currentStartMs || positionMs > currentEndMs) {
            centeredWindowStart(positionMs, windowDurationMs, durationMs)
        } else {
            currentStartMs.coerceIn(
                0L,
                (durationMs - windowDurationMs).coerceAtLeast(0L)
            )
        }
    }

    private fun centeredWindowStart(
        positionMs: Long,
        windowDurationMs: Long,
        durationMs: Long
    ): Long {
        return (positionMs - windowDurationMs / 2).coerceIn(
            0L,
            (durationMs - windowDurationMs).coerceAtLeast(0L)
        )
    }

    private fun clearSelection() {
        stopMarkerAutoScroll()
        practiceJob?.cancel()
        practiceJob = null
        waveformJob?.cancel()
        waveformJob = null
        selectedContentId = null
        focusedSentenceId = null
        cursorAtSentenceStartId = null
        persistedSentences = emptyList()
        audioPlayer.release()
        _uiState.value = PracticeUiState()
    }

    override fun onCleared() {
        stopMarkerAutoScroll()
        audioPlayer.release()
    }

    companion object {
        private const val MIN_WAVEFORM_WINDOW_MS = 500L
        private const val MINIMUM_SENTENCE_DURATION_MS = 500L
        private const val AUTO_SCROLL_ENTER_EDGE_FRACTION = 0.08f
        private const val AUTO_SCROLL_EXIT_EDGE_FRACTION = 0.12f
        private const val AUTO_SCROLL_WINDOWS_PER_SECOND = 0.35f
        private const val AUTO_SCROLL_FRAME_MS = 16L
    }
}

class PracticeViewModelFactory(
    private val application: Application,
    private val repository: PracticeRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(PracticeViewModel::class.java))
        return PracticeViewModel(application, repository) as T
    }
}
