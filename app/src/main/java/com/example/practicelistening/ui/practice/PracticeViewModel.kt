package com.example.practicelistening.ui.practice

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.practicelistening.domain.model.ListeningContent
import com.example.practicelistening.domain.model.Sentence
import com.example.practicelistening.domain.timeline.SentenceTimeline
import com.example.practicelistening.data.repository.PracticeRepository
import com.example.practicelistening.media.AudioPlayerController
import com.example.practicelistening.media.AudioPractice
import com.example.practicelistening.media.AudioSentence
import com.example.practicelistening.media.MediaControllerAudioController
import com.example.practicelistening.media.SentenceRepeatPolicy
import com.example.practicelistening.media.WaveformLoader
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
    private val audioPlayer: AudioPlayerController = MediaControllerAudioController(application),
    private val waveformLoader: WaveformLoader = WaveformLoader(application)
) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(PracticeUiState())
    val uiState: StateFlow<PracticeUiState> = _uiState.asStateFlow()

    private var practiceJob: Job? = null
    private var waveformJob: Job? = null
    private var selectedContentId: Long? = null
    private var focusedSentenceId: Long? = null
    private var cursorBoundaryTimeMs: Long? = null
    private var pendingPlaybackReset: PlaybackResetTarget? = null
    private var isUserSeeking = false
    private var resumeAfterUserSeek = false
    private var persistedSentences: List<Sentence> = emptyList()
    private var markerAutoScrollJob: Job? = null
    private var markerAutoScrollDirection = 0
    private var markerPointerFraction = 0f
    private var waveformRegionSelectionId: Long? = null
    private var isWaveformViewportManuallyPositioned = false

    init {
        observePlayer()
    }

    fun selectContent(content: ListeningContent) {
        val contentChanged = selectedContentId != content.id
        val mediaChanged = _uiState.value.content?.mediaUri != content.mediaUri
        selectedContentId = content.id

        if (contentChanged) {
            focusedSentenceId = null
            waveformRegionSelectionId = null
            cursorBoundaryTimeMs = null
            pendingPlaybackReset = null
            isUserSeeking = false
            resumeAfterUserSeek = false
            isWaveformViewportManuallyPositioned = false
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
            PracticeAction.PreviousSentence -> navigateToPreviousBoundary()
            PracticeAction.PreviousSentenceAndPlay -> playPreviousSentence()
            PracticeAction.NextSentence -> navigateToNextBoundary()
            PracticeAction.NextSentenceAndPlay -> playNextSentence()
            is PracticeAction.PlaySentence -> playSentence(action.sentenceId)
            is PracticeAction.PlaySentenceRepeated -> playSentence(
                sentenceId = action.sentenceId,
                repeat = true,
                repeatDelayMs = action.repeatDelayMs
            )
            is PracticeAction.UpdateSentencePlaybackMode -> {
                audioPlayer.updateRepeatMode(
                    repeat = action.repeat,
                    repeatDelayMs = action.repeatDelayMs
                )
            }
            is PracticeAction.UpdateSentenceRepeatDelay -> {
                audioPlayer.updateRepeatDelay(action.repeatDelayMs)
            }
            is PracticeAction.CloseSentenceEditor -> {
                closeSentenceEditor(action.sentenceId)
            }
            is PracticeAction.SelectSentenceFromWaveform -> {
                selectSentenceFromWaveform(action.sentenceId)
            }
            is PracticeAction.ToggleSentenceHighlight -> {
                toggleSentenceHighlight(action.sentenceId)
            }
            is PracticeAction.TranscribeSentence -> {
                requestSentenceTranscription(action.sentenceId)
            }
            is PracticeAction.TranslateSentence -> {
                requestSentenceTranslation(action.sentenceId)
            }
            is PracticeAction.DeleteSentenceBoundary -> {
                deleteSentenceBoundary(action)
            }
            PracticeAction.ConsumeUserMessage -> {
                _uiState.update { it.copy(userMessage = null) }
            }
            is PracticeAction.ChangeSentenceFilter -> {
                changeSentenceFilter(action.filter)
            }
            is PracticeAction.ChangePracticeMode -> {
                _uiState.update { it.copy(practiceMode = action.mode) }
            }
            is PracticeAction.SaveSentenceDetails -> saveSentenceDetails(action)
            PracticeAction.SplitCurrentSentence -> splitCurrentSentence()
            is PracticeAction.ChangeWaveformZoom -> changeWaveformZoom(action)
            is PracticeAction.PanWaveform -> {
                panWaveform(action.pointerDeltaFraction)
            }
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
                val playbackResetTarget = pendingPlaybackReset
                val playbackResetSentence = playbackResetTarget
                    ?.resolve(practice.sentences)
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
                if (
                    playbackResetTarget != null &&
                    playbackResetSentence != null
                ) {
                    pendingPlaybackReset = null
                    resetPlaybackAfterMutation(
                        sentence = playbackResetSentence,
                        target = playbackResetTarget
                    )
                }
            }
        }
    }

    private fun observePlayer() {
        viewModelScope.launch {
            audioPlayer.state.collectLatest { playerState ->
                if (playerState.isPlaying && !_uiState.value.isPlaying) {
                    isWaveformViewportManuallyPositioned = false
                }
                if (playerState.isPlaying) {
                    cursorBoundaryTimeMs = null
                    waveformRegionSelectionId = null
                }
                if (
                    playerState.isPlaying ||
                    (
                        waveformRegionSelectionId == null &&
                            _uiState.value.selectedWaveformMarker !is
                            WaveformMarkerSelection.SentenceBoundary
                        )
                ) {
                    playerState.activeSentenceId?.let { focusedSentenceId = it }
                }
                _uiState.update { currentState ->
                    val position = if (isUserSeeking) {
                        currentState.currentPositionMs
                    } else {
                        playerState.currentPositionMs
                    }
                    val waveformPosition = if (isUserSeeking) {
                        currentState.waveformCursorPositionMs
                    } else {
                        playerState.waveformPositionMs
                    }
                    val windowStart = if (isWaveformViewportManuallyPositioned) {
                        WaveformViewport.clampStart(
                            requestedStartMs = currentState.waveformWindowStartMs,
                            windowDurationMs = currentState.waveformWindowMs,
                            mediaDurationMs = playerState.durationMs
                        )
                    } else {
                        WaveformViewport.keepPositionVisible(
                            positionMs = waveformPosition,
                            currentStartMs = currentState.waveformWindowStartMs,
                            windowDurationMs = currentState.waveformWindowMs,
                            mediaDurationMs = playerState.durationMs
                        )
                    }
                    deriveState(
                        currentState.copy(
                            currentPositionMs = position,
                            waveformCursorPositionMs = waveformPosition,
                            durationMs = playerState.durationMs,
                            isPlaying = playerState.isPlaying,
                            isPlaybackRequested = playerState.isPlaybackRequested,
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

        if (state.isPlaybackRequested) {
            audioPlayer.pause()
            return
        }

        isWaveformViewportManuallyPositioned = false
        val sentenceIndex = sentencePivotIndex(state)
        val sentence = state.sentences.getOrNull(sentenceIndex) ?: return
        val pausedRange = audioPlayer.state.value.playbackRange
        val canResume = pausedRange?.last == sentence.endTimeMs &&
            state.currentPositionMs >= sentence.startTimeMs &&
            state.currentPositionMs < sentence.endTimeMs
        if (canResume) {
            waveformRegionSelectionId = null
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
        if (
            _uiState.value.isPlaybackRequested ||
            _uiState.value.isPlaying ||
            _uiState.value.isSeeking
        ) {
            audioPlayer.pause()
        }
    }

    private fun changeSentenceFilter(filter: SentenceFilter) {
        val state = _uiState.value
        if (state.sentenceFilter == filter) return

        val currentSentence = state.sentences.firstOrNull {
            it.id == state.activeSentenceId
        } ?: SentenceTimeline.sentenceAt(
            state.sentences,
            state.currentPositionMs
        )
        val nextVisibleSentence = currentSentence
            ?.takeUnless(filter::includes)
            ?.let { filter.firstMatchAfter(state.sentences, it) }

        _uiState.update {
            deriveState(it.copy(sentenceFilter = filter))
        }
        nextVisibleSentence?.let {
            moveToSentenceById(it.id, shouldPlay = false)
        }
    }

    private fun playPreviousSentence() {
        val state = _uiState.value
        if (!state.isPrepared) return
        val target = SentenceTimeline.previousPlaybackTarget(
            visibleSentences = state.visibleSentences,
            activeSentenceId = state.activeSentenceId,
            effectivePositionMs = effectiveCursorPosition(state),
            restartThresholdMs = PREVIOUS_RESTART_THRESHOLD_MS
        ) ?: return
        moveToSentenceById(target.id, shouldPlay = true)
    }

    private fun playNextSentence() {
        val state = _uiState.value
        if (!state.isPrepared) return
        val target = SentenceTimeline.nextPlaybackTarget(
            visibleSentences = state.visibleSentences,
            activeSentenceId = state.activeSentenceId,
            effectivePositionMs = effectiveCursorPosition(state)
        ) ?: return
        moveToSentenceById(target.id, shouldPlay = true)
    }

    private fun navigateToPreviousBoundary() {
        navigateToBoundary { sentences, positionMs ->
            SentenceTimeline.previousBoundaryTime(sentences, positionMs)
        }
    }

    private fun navigateToNextBoundary() {
        navigateToBoundary { sentences, positionMs ->
            SentenceTimeline.nextBoundaryTime(sentences, positionMs)
        }
    }

    private fun navigateToBoundary(
        targetTime: (List<Sentence>, Long) -> Long?
    ) {
        val state = _uiState.value
        if (!state.isPrepared) return
        val target = targetTime(
            state.visibleSentences,
            effectiveCursorPosition(state)
        ) ?: return

        stopMarkerAutoScroll()
        pausePlayback()
        isWaveformViewportManuallyPositioned = false
        focusedSentenceId = SentenceTimeline.sentenceAt(state.sentences, target)?.id
        cursorBoundaryTimeMs = target
        isUserSeeking = false
        resumeAfterUserSeek = false
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = target,
                    waveformCursorPositionMs = target,
                    selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                    isDraggingWaveformMarker = false,
                    waveformWindowStartMs = WaveformViewport.centeredStart(
                        positionMs = target,
                        windowDurationMs = currentState.waveformWindowMs,
                        mediaDurationMs = currentState.durationMs
                    )
                )
            )
        }
        audioPlayer.seekTo(target, playWhenReady = false)
    }

    private fun playSentence(
        sentenceId: Long,
        repeat: Boolean = false,
        repeatDelayMs: Long = SentenceRepeatPolicy.DEFAULT_REPLAY_DELAY_MS
    ) {
        val index = _uiState.value.sentences.indexOfFirst { it.id == sentenceId }
        if (repeat) {
            moveToSentence(
                index = index,
                shouldPlay = true,
                repeat = true,
                repeatDelayMs = repeatDelayMs
            )
        } else {
            playSentenceAt(index)
        }
    }

    private fun closeSentenceEditor(sentenceId: Long) {
        val index = _uiState.value.sentences.indexOfFirst { it.id == sentenceId }
        moveToSentence(index = index, shouldPlay = false)
    }

    private fun selectSentenceFromWaveform(sentenceId: Long) {
        val state = _uiState.value
        val sentence = state.visibleSentences.firstOrNull {
            it.id == sentenceId
        } ?: return

        stopMarkerAutoScroll()
        isUserSeeking = false
        resumeAfterUserSeek = false
        isWaveformViewportManuallyPositioned = false
        waveformRegionSelectionId = sentence.id
        focusedSentenceId = sentence.id
        cursorBoundaryTimeMs = sentence.startTimeMs
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = sentence.startTimeMs,
                    waveformCursorPositionMs = sentence.startTimeMs,
                    activeSentenceId = sentence.id,
                    isPlaying = false,
                    isPlaybackRequested = false,
                    selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                    isDraggingWaveformMarker = false,
                    waveformWindowStartMs = WaveformViewport.keepPositionVisible(
                        positionMs = sentence.startTimeMs,
                        currentStartMs = currentState.waveformWindowStartMs,
                        windowDurationMs = currentState.waveformWindowMs,
                        mediaDurationMs = currentState.durationMs
                    )
                )
            )
        }
        audioPlayer.seekTo(
            positionMs = sentence.startTimeMs,
            playWhenReady = false
        )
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

    private fun toggleSentenceHighlight(sentenceId: Long) {
        val sentence = _uiState.value.sentences.firstOrNull {
            it.id == sentenceId
        } ?: return
        viewModelScope.launch {
            repository.updateSentenceDetails(
                sentenceId = sentence.id,
                originalText = sentence.originalText,
                translatedText = sentence.translatedText,
                isHighlighted = !sentence.isHighlighted
            )
        }
    }

    private fun requestSentenceTranscription(sentenceId: Long) {
        if (_uiState.value.sentences.none { it.id == sentenceId }) return
        _uiState.update {
            it.copy(
                userMessage = "La transcripción automática aún no está disponible"
            )
        }
    }

    private fun requestSentenceTranslation(sentenceId: Long) {
        if (_uiState.value.sentences.none { it.id == sentenceId }) return
        _uiState.update {
            it.copy(
                userMessage = "La traducción automática aún no está disponible"
            )
        }
    }

    private fun deleteSentenceBoundary(
        action: PracticeAction.DeleteSentenceBoundary
    ) {
        val state = _uiState.value
        val leftSentence = state.sentences.firstOrNull {
            it.id == action.leftSentenceId
        } ?: return
        val rightSentence = state.sentences.firstOrNull {
            it.id == action.rightSentenceId
        } ?: return

        stopMarkerAutoScroll()
        pausePlayback()
        pendingPlaybackReset = PlaybackResetTarget.MergedSentence(
            leftSentenceId = leftSentence.id,
            removedRightSentenceId = rightSentence.id,
            mergedEndTimeMs = rightSentence.endTimeMs
        )
        _uiState.update {
            it.copy(
                selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                isDraggingWaveformMarker = false
            )
        }
        viewModelScope.launch {
            val merged = repository.mergeSentenceBoundary(
                leftSentenceId = action.leftSentenceId,
                rightSentenceId = action.rightSentenceId
            )
            if (!merged) {
                pendingPlaybackReset = null
                _uiState.update {
                    it.copy(userMessage = "No se pudo eliminar el intervalo")
                }
            }
        }
    }

    private fun playSentenceAt(index: Int) {
        moveToSentence(index, shouldPlay = true)
    }

    private fun moveToSentenceById(
        sentenceId: Long,
        shouldPlay: Boolean
    ) {
        val index = _uiState.value.sentences.indexOfFirst { it.id == sentenceId }
        moveToSentence(index = index, shouldPlay = shouldPlay)
    }

    private fun moveToSentence(
        index: Int,
        shouldPlay: Boolean,
        repeat: Boolean = false,
        repeatDelayMs: Long = SentenceRepeatPolicy.DEFAULT_REPLAY_DELAY_MS,
        selectedMarker: WaveformMarkerSelection =
            WaveformMarkerSelection.PlaybackCursor
    ) {
        val state = _uiState.value
        val sentence = state.sentences.getOrNull(index) ?: return
        stopMarkerAutoScroll()
        isWaveformViewportManuallyPositioned = false
        waveformRegionSelectionId = null
        focusedSentenceId = sentence.id
        cursorBoundaryTimeMs = sentence.startTimeMs.takeUnless { shouldPlay }
        isUserSeeking = false
        resumeAfterUserSeek = false
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = sentence.startTimeMs,
                    waveformCursorPositionMs = sentence.startTimeMs,
                    activeSentenceId = sentence.id,
                    selectedWaveformMarker = selectedMarker,
                    isDraggingWaveformMarker = false,
                    waveformWindowStartMs = WaveformViewport.centeredStart(
                        positionMs = sentence.startTimeMs,
                        windowDurationMs = currentState.waveformWindowMs,
                        mediaDurationMs = currentState.durationMs
                    )
                )
            )
        }
        if (shouldPlay) {
            audioPlayer.playRange(
                startMs = sentence.startTimeMs,
                endMs = sentence.endTimeMs,
                repeat = repeat,
                repeatDelayMs = repeatDelayMs
            )
        } else {
            audioPlayer.seekTo(sentence.startTimeMs, playWhenReady = false)
        }
    }

    private fun resetPlaybackAfterMutation(
        sentence: Sentence,
        target: PlaybackResetTarget
    ) {
        val index = _uiState.value.sentences.indexOfFirst { it.id == sentence.id }
        val selectedMarker = when (target) {
            is PlaybackResetTarget.MovedRightSentence -> {
                WaveformMarkerSelection.SentenceBoundary(
                    leftSentenceId = target.leftSentenceId,
                    rightSentenceId = target.rightSentenceId
                )
            }
            else -> WaveformMarkerSelection.PlaybackCursor
        }
        moveToSentence(
            index = index,
            shouldPlay = false,
            selectedMarker = selectedMarker
        )
    }

    private fun previewSeek(positionMs: Long) {
        val state = _uiState.value
        if (!state.isPrepared) return
        isWaveformViewportManuallyPositioned = false
        if (!isUserSeeking) {
            resumeAfterUserSeek = state.isPlaybackRequested
            audioPlayer.pause()
            isUserSeeking = true
            focusedSentenceId = null
            cursorBoundaryTimeMs = null
        }
        val target = positionMs.coerceIn(0L, state.durationMs)
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = target,
                    waveformCursorPositionMs = target,
                    isSeeking = true,
                    selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                    waveformWindowStartMs = WaveformViewport.keepPositionVisible(
                        positionMs = target,
                        currentStartMs = currentState.waveformWindowStartMs,
                        windowDurationMs = currentState.waveformWindowMs,
                        mediaDurationMs = currentState.durationMs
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
        val state = _uiState.value
        val splitTimeMs = state.currentPositionMs
        val sentence = state.sentences.firstOrNull {
            splitTimeMs > it.startTimeMs && splitTimeMs < it.endTimeMs
        } ?: return

        stopMarkerAutoScroll()
        pausePlayback()
        pendingPlaybackReset = PlaybackResetTarget.SplitRightSentence(
            leftSentenceId = sentence.id,
            splitTimeMs = splitTimeMs,
            originalEndTimeMs = sentence.endTimeMs
        )
        waveformRegionSelectionId = null
        focusedSentenceId = sentence.id
        cursorBoundaryTimeMs = null
        _uiState.update {
            deriveState(
                it.copy(
                    selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                    isDraggingWaveformMarker = false
                )
            )
        }
        viewModelScope.launch {
            val split = repository.splitSentence(contentId, splitTimeMs)
            if (!split) {
                pendingPlaybackReset = null
                _uiState.update {
                    it.copy(userMessage = "No se pudo crear el intervalo")
                }
            }
        }
    }

    private fun changeWaveformZoom(
        action: PracticeAction.ChangeWaveformZoom
    ) {
        val state = _uiState.value
        beginManualViewportInteraction()
        val windowDuration = WaveformViewport.windowDuration(
            requestedDurationMs = action.windowDurationMs,
            mediaDurationMs = state.durationMs,
            minimumDurationMs = MIN_WAVEFORM_WINDOW_MS,
            defaultDurationMs = DEFAULT_WAVEFORM_WINDOW_MS
        )
        val windowStart = if (action.centerOnCursor) {
            WaveformViewport.centeredStart(
                positionMs = state.waveformCursorPositionMs,
                windowDurationMs = windowDuration,
                mediaDurationMs = state.durationMs
            )
        } else {
            val anchorProgress = action.anchorProgress.coerceIn(0f, 1f)
            val anchorTimeMs = (
                state.waveformWindowStartMs +
                    anchorProgress * state.waveformWindowMs
            ).roundToLong()
            WaveformViewport.anchoredStart(
                anchorTimeMs = anchorTimeMs,
                anchorProgress = anchorProgress,
                windowDurationMs = windowDuration,
                mediaDurationMs = state.durationMs
            )
        }
        _uiState.update {
            it.copy(
                waveformWindowMs = windowDuration,
                waveformWindowStartMs = windowStart
            )
        }
    }

    private fun panWaveform(pointerDeltaFraction: Float) {
        if (!pointerDeltaFraction.isFinite() || pointerDeltaFraction == 0f) return
        beginManualViewportInteraction()
        _uiState.update { state ->
            state.copy(
                waveformWindowStartMs = WaveformViewport.panStart(
                    currentStartMs = state.waveformWindowStartMs,
                    pointerDeltaFraction = pointerDeltaFraction,
                    windowDurationMs = state.waveformWindowMs,
                    mediaDurationMs = state.durationMs
                )
            )
        }
    }

    private fun beginManualViewportInteraction() {
        if (isWaveformViewportManuallyPositioned) return
        isWaveformViewportManuallyPositioned = true
        stopMarkerAutoScroll()
    }

    private fun selectWaveformMarker(marker: WaveformMarkerSelection) {
        val validMarker = validateMarkerSelection(marker, _uiState.value.sentences) ?: return
        stopMarkerAutoScroll()
        waveformRegionSelectionId = null
        if (validMarker is WaveformMarkerSelection.SentenceBoundary) {
            isUserSeeking = false
            resumeAfterUserSeek = false
            focusedSentenceId = validMarker.rightSentenceId
            cursorBoundaryTimeMs = null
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
        val visibleWindowDuration = state.waveformWindowMs.coerceAtLeast(1L)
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
                pausePlayback()
                pendingPlaybackReset = PlaybackResetTarget.MovedRightSentence(
                    leftSentenceId = marker.leftSentenceId,
                    rightSentenceId = marker.rightSentenceId,
                    boundaryTimeMs = boundaryTimeMs
                )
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
                        pendingPlaybackReset = null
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
                val visibleWindowDuration = state.waveformWindowMs.coerceAtLeast(1L)
                val shiftMs = (
                    visibleWindowDuration * AUTO_SCROLL_WINDOWS_PER_SECOND *
                        AUTO_SCROLL_FRAME_MS / 1_000f
                ).roundToLong().coerceAtLeast(1L)
                val newStart = (
                    state.waveformWindowStartMs + direction * shiftMs
                ).coerceIn(
                    WaveformViewport.minimumStart(visibleWindowDuration),
                    WaveformViewport.maximumStart(
                        windowDurationMs = visibleWindowDuration,
                        mediaDurationMs = state.durationMs
                    )
                )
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
        val visibleWindowDuration = state.waveformWindowMs.coerceAtLeast(1L)
        val minimumStart = WaveformViewport.minimumStart(visibleWindowDuration)
        val maximumStart = WaveformViewport.maximumStart(
            windowDurationMs = visibleWindowDuration,
            mediaDurationMs = state.durationMs
        )
        return when {
            direction < 0 -> state.waveformWindowStartMs > minimumStart &&
                markerTimeMs > bounds.first
            direction > 0 -> state.waveformWindowStartMs < maximumStart &&
                markerTimeMs < bounds.last
            else -> false
        }
    }

    private fun markerBounds(marker: WaveformMarkerSelection): LongRange? {
        return when (marker) {
            WaveformMarkerSelection.PlaybackCursor -> 0L.._uiState.value.durationMs
            is WaveformMarkerSelection.SentenceBoundary -> {
                SentenceTimeline.boundaryBounds(
                    sentences = persistedSentences,
                    leftSentenceId = marker.leftSentenceId,
                    rightSentenceId = marker.rightSentenceId,
                    minimumSentenceDurationMs = MINIMUM_SENTENCE_DURATION_MS
                )
            }
        }
    }

    private fun markerTime(
        marker: WaveformMarkerSelection,
        sentences: List<Sentence>
    ): Long? = when (marker) {
        WaveformMarkerSelection.PlaybackCursor -> _uiState.value.currentPositionMs
        is WaveformMarkerSelection.SentenceBoundary -> sentences
            .firstOrNull { it.id == marker.leftSentenceId }
            ?.endTimeMs
    }

    private fun validateMarkerSelection(
        marker: WaveformMarkerSelection?,
        sentences: List<Sentence>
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

    private fun loadWaveform(content: ListeningContent) {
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
            waveformLoader.load(content).collectLatest { waveform ->
                _uiState.update {
                    it.copy(
                        waveformAmplitudes = waveform.amplitudes,
                        waveformProcessedUntilMs = waveform.processedUntilMs
                    )
                }
            }
        }
    }

    private fun deriveState(state: PracticeUiState): PracticeUiState {
        val activeId = focusedSentenceId?.takeIf { focusedId ->
            state.sentences.any { it.id == focusedId }
        } ?: SentenceTimeline.sentenceAt(state.sentences, state.currentPositionMs)?.id
        val effectivePosition = effectiveCursorPosition(state)
        val visibleSentences = state.visibleSentences
        val previousPlaybackTarget = SentenceTimeline.previousPlaybackTarget(
            visibleSentences = visibleSentences,
            activeSentenceId = activeId,
            effectivePositionMs = effectivePosition,
            restartThresholdMs = PREVIOUS_RESTART_THRESHOLD_MS
        )
        val nextPlaybackTarget = SentenceTimeline.nextPlaybackTarget(
            visibleSentences = visibleSentences,
            activeSentenceId = activeId,
            effectivePositionMs = effectivePosition
        )
        return state.copy(
            activeSentenceId = activeId,
            canNavigatePrevious = state.isPrepared &&
                SentenceTimeline.previousBoundaryTime(
                    visibleSentences,
                    effectivePosition
                ) != null,
            canNavigateNext = state.isPrepared &&
                SentenceTimeline.nextBoundaryTime(
                    visibleSentences,
                    effectivePosition
                ) != null,
            canPlayPrevious = state.isPrepared &&
                previousPlaybackTarget != null,
            canPlayNext = state.isPrepared && nextPlaybackTarget != null
        )
    }

    private fun effectiveCursorPosition(state: PracticeUiState): Long {
        val selectedBoundary = state.selectedWaveformMarker as?
            WaveformMarkerSelection.SentenceBoundary
        if (selectedBoundary != null) {
            return state.sentences
                .firstOrNull { it.id == selectedBoundary.leftSentenceId }
                ?.endTimeMs
                ?: state.currentPositionMs
        }
        return cursorBoundaryTimeMs ?: state.currentPositionMs
    }

    private fun sentencePivotIndex(state: PracticeUiState): Int {
        return SentenceTimeline.pivotIndex(
            sentences = state.sentences,
            activeSentenceId = state.activeSentenceId,
            positionMs = state.currentPositionMs,
            durationMs = state.durationMs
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
        waveformRegionSelectionId = null
        cursorBoundaryTimeMs = null
        pendingPlaybackReset = null
        persistedSentences = emptyList()
        isWaveformViewportManuallyPositioned = false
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
        private const val PREVIOUS_RESTART_THRESHOLD_MS = 300L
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
