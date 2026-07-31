package com.example.practicelistening.ui.practice

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.practicelistening.domain.model.ListeningContent
import com.example.practicelistening.domain.model.Phrase
import com.example.practicelistening.domain.model.Sentence
import com.example.practicelistening.domain.timeline.PhraseTimeline
import com.example.practicelistening.domain.timeline.SentenceTimeline
import com.example.practicelistening.domain.timeline.SentenceTimingPolicy
import com.example.practicelistening.data.repository.PracticeRepository
import com.example.practicelistening.media.AudioPlayerController
import com.example.practicelistening.media.AudioPractice
import com.example.practicelistening.media.AudioSentence
import com.example.practicelistening.media.MediaControllerAudioController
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
import kotlin.math.abs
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
    private var focusedPhraseId: Long? = null
    private var cursorBoundaryTimeMs: Long? = null
    private var pendingPlaybackReset: PlaybackResetTarget? = null
    private var isUserSeeking = false
    private var resumeAfterUserSeek = false
    private var persistedSentences: List<Sentence> = emptyList()
    private var markerAutoScrollJob: Job? = null
    private var markerAutoScrollDirection = 0
    private var markerPointerFraction = 0f
    private var markerDragWasClamped = false
    private var waveformRegionSelectionId: Long? = null
    private var isWaveformViewportManuallyPositioned = false
    private var playAfterTimelineMutation = false

    init {
        observePlayer()
    }

    fun selectContent(content: ListeningContent) {
        val contentChanged = selectedContentId != content.id
        val mediaChanged = _uiState.value.content?.mediaUri != content.mediaUri
        selectedContentId = content.id

        if (contentChanged) {
            audioPlayer.setTimelineMutationPending(false)
            focusedSentenceId = null
            focusedPhraseId = null
            waveformRegionSelectionId = null
            cursorBoundaryTimeMs = null
            pendingPlaybackReset = null
            playAfterTimelineMutation = false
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
            is PracticeAction.PlayPhrase -> playPhrase(action.phraseId)
            is PracticeAction.SelectSentenceFromWaveform -> {
                selectSentenceFromWaveform(action.sentenceId)
            }
            is PracticeAction.SelectPhraseFromWaveform -> {
                selectPhraseFromWaveform(action.phraseId)
            }
            is PracticeAction.ChangePracticeLevel -> {
                changePracticeLevel(action.level)
            }
            PracticeAction.PreviousParentSentence -> navigateParentSentence(-1)
            PracticeAction.NextParentSentence -> navigateParentSentence(1)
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
            is PracticeAction.SeparateSentenceBoundary -> {
                armSentenceBoundarySeparation(action.boundary)
            }
            PracticeAction.ConsumeUserMessage -> {
                _uiState.update { it.copy(userMessage = null) }
            }
            is PracticeAction.ChangeSentenceFilter -> {
                changeSentenceFilter(action.filter)
            }
            is PracticeAction.ChangePracticeMode -> {
                _uiState.update {
                    it.copy(
                        practiceMode = action.mode,
                        isSentenceBoundarySeparationArmed = false
                    )
                }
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
                val stateBeforeUpdate = _uiState.value
                val activeSentenceBeforeUpdate = practice.sentences.firstOrNull {
                    it.id == stateBeforeUpdate.activeSentenceId
                }
                val filteredFallbackSentence = activeSentenceBeforeUpdate
                    ?.takeIf {
                        stateBeforeUpdate.practiceLevel == PracticeLevel.Sentence &&
                            stateBeforeUpdate.selectedWaveformMarker !is
                            WaveformMarkerSelection.SentenceBoundary &&
                            !stateBeforeUpdate.sentenceFilter.includes(it)
                    }
                    ?.let { currentSentence ->
                        stateBeforeUpdate.sentenceFilter.firstMatchAfter(
                            practice.sentences,
                            currentSentence
                        ) ?: stateBeforeUpdate.sentenceFilter
                            .apply(practice.sentences)
                            .firstOrNull()
                    }
                val playbackResetTarget = pendingPlaybackReset
                val playbackResetSentence = playbackResetTarget
                    ?.resolve(practice.sentences)
                audioPlayer.setNavigationSentenceIds(
                    _uiState.value.sentenceFilter
                        .apply(practice.sentences)
                        .map { it.id }
                )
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
                                endTimeMs = sentence.endTimeMs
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
                            phrases = practice.phrases,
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
                } else if (
                    playbackResetTarget == null &&
                    !_uiState.value.isTimelineMutationPending
                ) {
                    filteredFallbackSentence?.let {
                        moveToSentenceById(it.id, shouldPlay = false)
                    }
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
                    val selectedBoundaryTime = (
                        currentState.selectedWaveformMarker as?
                            WaveformMarkerSelection.SentenceBoundary
                        )?.let { boundary ->
                        SentenceBoundaryMarkers.timeMs(
                            boundary,
                            currentState.sentences
                        )
                    }
                    val position = when {
                        isUserSeeking -> currentState.currentPositionMs
                        selectedBoundaryTime != null -> selectedBoundaryTime
                        else -> playerState.currentPositionMs
                    }
                    val waveformPosition = when {
                        isUserSeeking -> currentState.waveformCursorPositionMs
                        selectedBoundaryTime != null -> selectedBoundaryTime
                        else -> playerState.waveformPositionMs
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
        if (state.practiceLevel == PracticeLevel.Phrase) {
            togglePhrasePlayback(state)
            return
        }
        if (state.practiceLevel != PracticeLevel.Sentence) return
        if (state.isTimelineMutationPending) {
            playAfterTimelineMutation = !playAfterTimelineMutation
            return
        }
        if (!state.canPlayCurrentSentence) return

        val selectedBoundary = state.selectedWaveformMarker as?
            WaveformMarkerSelection.SentenceBoundary
        if (selectedBoundary != null) {
            val sentenceIndex = state.sentences.indexOfFirst {
                it.id == selectedBoundary.focusSentenceId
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

    private fun changePracticeLevel(level: PracticeLevel) {
        val state = _uiState.value
        if (state.practiceLevel == level) return
        if (!level.isImplemented) {
            _uiState.update {
                it.copy(userMessage = "Este nivel todavía no está disponible")
            }
            return
        }

        pausePlayback()
        focusedPhraseId = null
        cursorBoundaryTimeMs = null
        waveformRegionSelectionId = null
        val parent = state.sentences.firstOrNull { it.id == state.activeSentenceId }
            ?: SentenceTimeline.sentenceAt(state.sentences, state.currentPositionMs)
            ?: state.sentences.firstOrNull()

        _uiState.update {
            deriveState(
                it.copy(
                    practiceLevel = level,
                    activeSentenceId = parent?.id,
                    activePhraseId = null,
                    selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                    isDraggingWaveformMarker = false
                )
            )
        }

        when (level) {
            PracticeLevel.Sentence -> {
                val sentence = parent ?: return
                focusedSentenceId = sentence.id
                moveToSentenceById(sentence.id, shouldPlay = false)
            }
            PracticeLevel.Phrase -> {
                val sentence = parent ?: return
                focusedSentenceId = sentence.id
                val phrase = PhraseTimeline.phrasesForSentence(
                    phrases = _uiState.value.phrases,
                    sentenceId = sentence.id
                ).let { phrases ->
                    PhraseTimeline.phraseAt(phrases, state.currentPositionMs)
                        ?: phrases.firstOrNull()
                }
                if (phrase != null) {
                    moveToPhrase(
                        phrase = phrase,
                        shouldPlay = false,
                        focusParentWindow = true
                    )
                }
            }
            else -> Unit
        }
    }

    private fun navigateParentSentence(direction: Int) {
        val state = _uiState.value
        if (
            state.practiceLevel != PracticeLevel.Phrase ||
            state.isTimelineMutationPending
        ) {
            return
        }
        val currentIndex = state.sentences.indexOfFirst {
            it.id == state.activeSentenceId
        }
        val parent = state.sentences.getOrNull(currentIndex + direction) ?: return
        val phrases = PhraseTimeline.phrasesForSentence(state.phrases, parent.id)
        val phrase = phrases.firstOrNull()

        pausePlayback()
        focusedSentenceId = parent.id
        focusedPhraseId = phrase?.id
        cursorBoundaryTimeMs = phrase?.startTimeMs ?: parent.startTimeMs
        if (phrase != null) {
            moveToPhrase(
                phrase = phrase,
                shouldPlay = false,
                focusParentWindow = true
            )
        } else {
            _uiState.update {
                deriveState(
                    it.copy(
                        activeSentenceId = parent.id,
                        activePhraseId = null,
                        currentPositionMs = parent.startTimeMs,
                        waveformCursorPositionMs = parent.startTimeMs,
                        waveformWindowMs = (parent.endTimeMs - parent.startTimeMs)
                            .coerceAtLeast(MIN_WAVEFORM_WINDOW_MS),
                        waveformWindowStartMs = parent.startTimeMs
                    )
                )
            }
            audioPlayer.seekTo(parent.startTimeMs, playWhenReady = false)
        }
    }

    private fun changeSentenceFilter(filter: SentenceFilter) {
        val state = _uiState.value
        if (state.sentenceFilter == filter || state.isTimelineMutationPending) return

        val filteredSentences = filter.apply(state.sentences)
        val currentSentence = state.sentences.firstOrNull {
            it.id == state.activeSentenceId
        } ?: SentenceTimeline.sentenceAt(
            state.sentences,
            state.currentPositionMs
        )
        val nextVisibleSentence = currentSentence
            ?.takeUnless(filter::includes)
            ?.let {
                filter.firstMatchAfter(state.sentences, it)
                    ?: filteredSentences.firstOrNull()
            }

        if (filteredSentences.isEmpty()) {
            pausePlayback()
            focusedSentenceId = null
            waveformRegionSelectionId = null
            cursorBoundaryTimeMs = null
        }
        audioPlayer.setNavigationSentenceIds(
            filteredSentences.map { it.id }
        )
        _uiState.update {
            deriveState(
                it.copy(
                    sentenceFilter = filter,
                    activeSentenceId = if (filteredSentences.isEmpty()) {
                        null
                    } else {
                        it.activeSentenceId
                    },
                    selectedWaveformMarker = if (filteredSentences.isEmpty()) {
                        WaveformMarkerSelection.PlaybackCursor
                    } else {
                        it.selectedWaveformMarker
                    }
                )
            )
        }
        nextVisibleSentence?.let {
            moveToSentenceById(it.id, shouldPlay = false)
        }
    }

    private fun playPreviousSentence() {
        val state = _uiState.value
        if (state.practiceLevel == PracticeLevel.Phrase) {
            playPreviousPhrase(state)
            return
        }
        if (!state.isPrepared || state.isTimelineMutationPending) return
        val target = SentenceTimeline.previousPlaybackTarget(
            visibleSentences = state.visibleSentences,
            activeSentenceId = state.activeSentenceId,
            effectivePositionMs = effectiveCursorPosition(state)
        ) ?: return
        moveToSentenceById(target.id, shouldPlay = true)
    }

    private fun playNextSentence() {
        val state = _uiState.value
        if (state.practiceLevel == PracticeLevel.Phrase) {
            playNextPhrase(state)
            return
        }
        if (!state.isPrepared || state.isTimelineMutationPending) return
        val target = SentenceTimeline.nextPlaybackTarget(
            visibleSentences = state.visibleSentences,
            activeSentenceId = state.activeSentenceId,
            effectivePositionMs = effectiveCursorPosition(state)
        ) ?: return
        moveToSentenceById(target.id, shouldPlay = true)
    }

    private fun navigateToPreviousBoundary() {
        if (_uiState.value.practiceLevel == PracticeLevel.Phrase) {
            navigatePhraseBoundary(previous = true)
            return
        }
        navigateToBoundary { sentences, positionMs ->
            SentenceTimeline.previousBoundaryTime(sentences, positionMs)
        }
    }

    private fun navigateToNextBoundary() {
        if (_uiState.value.practiceLevel == PracticeLevel.Phrase) {
            navigatePhraseBoundary(previous = false)
            return
        }
        navigateToBoundary { sentences, positionMs ->
            SentenceTimeline.nextBoundaryTime(sentences, positionMs)
        }
    }

    private fun navigateToBoundary(
        targetTime: (List<Sentence>, Long) -> Long?
    ) {
        val state = _uiState.value
        if (!state.isPrepared || state.isTimelineMutationPending) return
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

    private fun playSentence(sentenceId: Long) {
        if (_uiState.value.isTimelineMutationPending) return
        val index = _uiState.value.sentences.indexOfFirst { it.id == sentenceId }
        playSentenceAt(index)
    }

    private fun playPhrase(phraseId: Long) {
        val phrase = _uiState.value.activeSentencePhrases.firstOrNull {
            it.id == phraseId
        } ?: return
        moveToPhrase(phrase, shouldPlay = true)
    }

    private fun togglePhrasePlayback(state: PracticeUiState) {
        if (state.isTimelineMutationPending || !state.canPlayCurrentSentence) return
        if (state.isPlaybackRequested) {
            audioPlayer.pause()
            return
        }
        val phrase = state.activeSentencePhrases.firstOrNull {
            it.id == state.activePhraseId
        } ?: return
        val pausedRange = audioPlayer.state.value.playbackRange
        val canResume = pausedRange?.last == phrase.endTimeMs &&
            state.currentPositionMs >= phrase.startTimeMs &&
            state.currentPositionMs < phrase.endTimeMs
        moveToPhrase(
            phrase = phrase,
            shouldPlay = true,
            playbackStartMs = if (canResume) {
                state.currentPositionMs
            } else {
                phrase.startTimeMs
            }
        )
    }

    private fun playPreviousPhrase(state: PracticeUiState) {
        if (!state.isPrepared || state.isTimelineMutationPending) return
        val target = PhraseTimeline.previousPlaybackTarget(
            phrases = state.activeSentencePhrases,
            activePhraseId = state.activePhraseId,
            positionMs = effectiveCursorPosition(state)
        ) ?: return
        moveToPhrase(target, shouldPlay = true)
    }

    private fun playNextPhrase(state: PracticeUiState) {
        if (!state.isPrepared || state.isTimelineMutationPending) return
        val target = PhraseTimeline.nextPlaybackTarget(
            phrases = state.activeSentencePhrases,
            activePhraseId = state.activePhraseId,
            positionMs = effectiveCursorPosition(state)
        ) ?: return
        moveToPhrase(target, shouldPlay = true)
    }

    private fun navigatePhraseBoundary(previous: Boolean) {
        val state = _uiState.value
        if (!state.isPrepared || state.isTimelineMutationPending) return
        val phrases = state.activeSentencePhrases
        val positionMs = effectiveCursorPosition(state)
        val target = if (previous) {
            PhraseTimeline.previousBoundaryTime(phrases, positionMs)
        } else {
            PhraseTimeline.nextBoundaryTime(phrases, positionMs)
        } ?: return
        val phrase = PhraseTimeline.phraseAt(phrases, target)
            ?: phrases.lastOrNull { it.endTimeMs == target }

        stopMarkerAutoScroll()
        pausePlayback()
        focusedPhraseId = phrase?.id
        cursorBoundaryTimeMs = target
        isUserSeeking = false
        resumeAfterUserSeek = false
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = target,
                    waveformCursorPositionMs = target,
                    activePhraseId = phrase?.id,
                    selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                    isDraggingWaveformMarker = false
                )
            )
        }
        audioPlayer.seekTo(target, playWhenReady = false)
    }

    private fun moveToPhrase(
        phrase: Phrase,
        shouldPlay: Boolean,
        playbackStartMs: Long = phrase.startTimeMs,
        focusParentWindow: Boolean = false
    ) {
        val state = _uiState.value
        val parent = state.sentences.firstOrNull { it.id == phrase.sentenceId } ?: return
        val parentWindowDuration = (parent.endTimeMs - parent.startTimeMs)
            .coerceAtLeast(MIN_WAVEFORM_WINDOW_MS)
        stopMarkerAutoScroll()
        isWaveformViewportManuallyPositioned = false
        waveformRegionSelectionId = null
        focusedSentenceId = parent.id
        focusedPhraseId = phrase.id
        cursorBoundaryTimeMs = phrase.startTimeMs.takeUnless { shouldPlay }
        isUserSeeking = false
        resumeAfterUserSeek = false
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = playbackStartMs,
                    waveformCursorPositionMs = playbackStartMs,
                    activeSentenceId = parent.id,
                    activePhraseId = phrase.id,
                    selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                    isDraggingWaveformMarker = false,
                    waveformWindowMs = if (focusParentWindow) {
                        parentWindowDuration
                    } else {
                        currentState.waveformWindowMs
                    },
                    waveformWindowStartMs = if (focusParentWindow) {
                        parent.startTimeMs
                    } else {
                        WaveformViewport.keepPositionVisible(
                            positionMs = playbackStartMs,
                            currentStartMs = currentState.waveformWindowStartMs,
                            windowDurationMs = currentState.waveformWindowMs,
                            mediaDurationMs = currentState.durationMs
                        )
                    }
                )
            )
        }
        if (shouldPlay) {
            cursorBoundaryTimeMs = null
            audioPlayer.playRange(
                startMs = playbackStartMs,
                endMs = phrase.endTimeMs
            )
        } else {
            audioPlayer.seekTo(phrase.startTimeMs, playWhenReady = false)
        }
    }

    private fun selectPhraseFromWaveform(phraseId: Long) {
        val phrase = _uiState.value.activeSentencePhrases.firstOrNull {
            it.id == phraseId
        } ?: return
        moveToPhrase(phrase, shouldPlay = false)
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
        focusedPhraseId = null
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

    private fun showMinimumIntervalDistanceMessage() {
        _uiState.update {
            it.copy(
                userMessage = "Los intervalos deben estar separados al menos " +
                    "${SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS} ms"
            )
        }
    }

    private fun deleteSentenceBoundary(
        action: PracticeAction.DeleteSentenceBoundary
    ) {
        val state = _uiState.value
        if (state.isTimelineMutationPending) return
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
        audioPlayer.setTimelineMutationPending(true)
        _uiState.update {
            it.copy(
                selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                isDraggingWaveformMarker = false,
                isSentenceBoundarySeparationArmed = false,
                isTimelineMutationPending = true
            )
        }
        viewModelScope.launch {
            val merged = repository.mergeSentenceBoundary(
                leftSentenceId = action.leftSentenceId,
                rightSentenceId = action.rightSentenceId
            )
            if (!merged) {
                pendingPlaybackReset = null
                playAfterTimelineMutation = false
                audioPlayer.setTimelineMutationPending(false)
                _uiState.update {
                    it.copy(
                        isTimelineMutationPending = false,
                        userMessage = "No se pudo eliminar el intervalo"
                    )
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
        selectedMarker: WaveformMarkerSelection =
            WaveformMarkerSelection.PlaybackCursor
    ) {
        val state = _uiState.value
        val sentence = state.sentences.getOrNull(index) ?: return
        stopMarkerAutoScroll()
        isWaveformViewportManuallyPositioned = false
        waveformRegionSelectionId = null
        focusedSentenceId = sentence.id
        focusedPhraseId = null
        cursorBoundaryTimeMs = sentence.startTimeMs.takeUnless { shouldPlay }
        isUserSeeking = false
        resumeAfterUserSeek = false
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = sentence.startTimeMs,
                    waveformCursorPositionMs = sentence.startTimeMs,
                    activeSentenceId = sentence.id,
                    activePhraseId = null,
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
                endMs = sentence.endTimeMs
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
        val shouldPlay = playAfterTimelineMutation
        playAfterTimelineMutation = false
        val selectedMarker = when {
            shouldPlay -> WaveformMarkerSelection.PlaybackCursor
            target is PlaybackResetTarget.MovedSentenceBoundary -> {
                SentenceBoundaryMarkers.normalize(
                    selection = WaveformMarkerSelection.SentenceBoundary(
                        endingSentenceId = target.endingSentenceId,
                        startingSentenceId = target.startingSentenceId
                    ),
                    sentences = _uiState.value.sentences
                ) ?: WaveformMarkerSelection.PlaybackCursor
            }
            else -> WaveformMarkerSelection.PlaybackCursor
        }
        audioPlayer.setTimelineMutationPending(false)
        _uiState.update { it.copy(isTimelineMutationPending = false) }
        moveToSentence(
            index = index,
            shouldPlay = shouldPlay,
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
            focusedPhraseId = null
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
        if (state.isTimelineMutationPending) return
        val splitTimeMs = state.currentPositionMs
        val sentence = state.sentences.firstOrNull {
            splitTimeMs > it.startTimeMs && splitTimeMs < it.endTimeMs
        }
        if (
            sentence == null ||
            !SentenceTimingPolicy.canSplit(
                sentenceStartMs = sentence.startTimeMs,
                sentenceEndMs = sentence.endTimeMs,
                splitTimeMs = splitTimeMs
            )
        ) {
            showMinimumIntervalDistanceMessage()
            return
        }

        stopMarkerAutoScroll()
        pausePlayback()
        pendingPlaybackReset = PlaybackResetTarget.SplitRightSentence(
            leftSentenceId = sentence.id,
            splitTimeMs = splitTimeMs,
            originalEndTimeMs = sentence.endTimeMs
        )
        audioPlayer.setTimelineMutationPending(true)
        waveformRegionSelectionId = null
        focusedSentenceId = sentence.id
        cursorBoundaryTimeMs = null
        _uiState.update {
            deriveState(
                it.copy(
                    selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                    isDraggingWaveformMarker = false,
                    isTimelineMutationPending = true
                )
            )
        }
        viewModelScope.launch {
            val split = repository.splitSentence(contentId, splitTimeMs)
            if (!split) {
                pendingPlaybackReset = null
                playAfterTimelineMutation = false
                audioPlayer.setTimelineMutationPending(false)
                _uiState.update { it.copy(isTimelineMutationPending = false) }
                showMinimumIntervalDistanceMessage()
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
        val state = _uiState.value
        if (state.isTimelineMutationPending) return
        val validMarker = validateMarkerSelection(marker, state.sentences) ?: return
        stopMarkerAutoScroll()
        markerDragWasClamped = false
        waveformRegionSelectionId = null
        if (validMarker is WaveformMarkerSelection.SentenceBoundary) {
            val boundaryTimeMs = SentenceBoundaryMarkers.timeMs(
                validMarker,
                state.sentences
            ) ?: return
            isUserSeeking = false
            resumeAfterUserSeek = false
            focusedSentenceId = validMarker.focusSentenceId
            cursorBoundaryTimeMs = boundaryTimeMs
            pausePlayback()
            _uiState.update { currentState ->
                deriveState(
                    currentState.copy(
                        currentPositionMs = boundaryTimeMs,
                        waveformCursorPositionMs = boundaryTimeMs,
                        activeSentenceId = validMarker.focusSentenceId,
                        isPlaying = false,
                        isPlaybackRequested = false,
                        selectedWaveformMarker = validMarker,
                        isDraggingWaveformMarker = false,
                        isSentenceBoundarySeparationArmed = false,
                        waveformWindowStartMs = WaveformViewport.keepPositionVisible(
                            positionMs = boundaryTimeMs,
                            currentStartMs = currentState.waveformWindowStartMs,
                            windowDurationMs = currentState.waveformWindowMs,
                            mediaDurationMs = currentState.durationMs
                        )
                    )
                )
            }
            audioPlayer.seekTo(boundaryTimeMs, playWhenReady = false)
            return
        }
        _uiState.update {
            deriveState(
                it.copy(
                    selectedWaveformMarker = validMarker,
                    isDraggingWaveformMarker = false,
                    isSentenceBoundarySeparationArmed = false
                )
            )
        }
    }

    private fun armSentenceBoundarySeparation(
        boundary: WaveformMarkerSelection.SentenceBoundary
    ) {
        val state = _uiState.value
        if (state.isTimelineMutationPending) return
        val validBoundary = SentenceBoundaryMarkers.normalize(
            boundary,
            state.sentences
        )?.takeIf { it.isShared } ?: return

        pausePlayback()
        _uiState.update {
            it.copy(
                selectedWaveformMarker = validBoundary,
                isSentenceBoundarySeparationArmed = true,
                userMessage = "Desliza el intervalo a la izquierda o a la derecha para separarlo"
            )
        }
    }

    private fun dragWaveformMarker(pointerFraction: Float) {
        if (_uiState.value.isTimelineMutationPending) return
        val marker = _uiState.value.selectedWaveformMarker ?: return
        markerPointerFraction = pointerFraction
        if (!_uiState.value.isDraggingWaveformMarker) {
            markerDragWasClamped = false
            if (marker is WaveformMarkerSelection.SentenceBoundary) {
                pausePlayback()
            }
            _uiState.update { it.copy(isDraggingWaveformMarker = true) }
        }
        moveSelectedMarkerToPointer()
        updateMarkerAutoScroll()
    }

    private fun moveSelectedMarkerToPointer() {
        var state = _uiState.value
        var marker = state.selectedWaveformMarker ?: return
        val visibleWindowDuration = state.waveformWindowMs.coerceAtLeast(1L)
        val requestedTimeMs = (
            state.waveformWindowStartMs +
                markerPointerFraction.coerceIn(0f, 1f) * visibleWindowDuration
        ).roundToLong()
        if (
            marker is WaveformMarkerSelection.SentenceBoundary &&
            marker.isShared &&
            state.isSentenceBoundarySeparationArmed
        ) {
            val originalTimeMs = SentenceBoundaryMarkers.timeMs(
                marker,
                persistedSentences
            ) ?: return
            if (requestedTimeMs != originalTimeMs) {
                marker = if (requestedTimeMs < originalTimeMs) {
                    WaveformMarkerSelection.SentenceBoundary(
                        endingSentenceId = marker.endingSentenceId
                    )
                } else {
                    WaveformMarkerSelection.SentenceBoundary(
                        startingSentenceId = marker.startingSentenceId
                    )
                }
                _uiState.update {
                    it.copy(
                        selectedWaveformMarker = marker,
                        isSentenceBoundarySeparationArmed = false
                    )
                }
                state = _uiState.value
            }
        }
        val bounds = markerBounds(marker) ?: return
        val boundedTimeMs = requestedTimeMs.coerceIn(bounds.first, bounds.last)
        val timeMs = if (marker is WaveformMarkerSelection.SentenceBoundary) {
            snapBoundaryTime(
                marker = marker,
                requestedTimeMs = boundedTimeMs,
                visibleWindowDurationMs = visibleWindowDuration
            )
        } else {
            boundedTimeMs
        }
        markerDragWasClamped =
            marker is WaveformMarkerSelection.SentenceBoundary &&
                requestedTimeMs != boundedTimeMs

        when (marker) {
            WaveformMarkerSelection.PlaybackCursor -> previewSeek(timeMs)
            is WaveformMarkerSelection.SentenceBoundary -> {
                cursorBoundaryTimeMs = timeMs
                _uiState.update { currentState ->
                    val previewSentences = currentState.sentences.map { sentence ->
                        when (sentence.id) {
                            marker.endingSentenceId -> sentence.copy(endTimeMs = timeMs)
                            marker.startingSentenceId -> sentence.copy(startTimeMs = timeMs)
                            else -> sentence
                        }
                    }
                    deriveState(
                        currentState.copy(
                            sentences = previewSentences,
                            currentPositionMs = timeMs,
                            waveformCursorPositionMs = timeMs,
                            activeSentenceId = marker.focusSentenceId,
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
        val shouldShowMinimumDistanceMessage = markerDragWasClamped
        markerDragWasClamped = false

        when (val marker = state.selectedWaveformMarker) {
            WaveformMarkerSelection.PlaybackCursor -> {
                _uiState.update { it.copy(isDraggingWaveformMarker = false) }
                commitSeek()
            }
            is WaveformMarkerSelection.SentenceBoundary -> {
                val boundaryTimeMs = SentenceBoundaryMarkers.timeMs(
                    marker,
                    state.sentences
                )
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
                pendingPlaybackReset = PlaybackResetTarget.MovedSentenceBoundary(
                    endingSentenceId = marker.endingSentenceId,
                    startingSentenceId = marker.startingSentenceId,
                    boundaryTimeMs = boundaryTimeMs
                )
                audioPlayer.setTimelineMutationPending(true)
                _uiState.update {
                    it.copy(
                        isDraggingWaveformMarker = false,
                        isTimelineMutationPending = true
                    )
                }
                viewModelScope.launch {
                    val updated = runCatching {
                        when {
                            marker.isShared -> repository.moveSentenceBoundary(
                                leftSentenceId = requireNotNull(
                                    marker.endingSentenceId
                                ),
                                rightSentenceId = requireNotNull(
                                    marker.startingSentenceId
                                ),
                                timeMs = boundaryTimeMs
                            )
                            marker.endingSentenceId != null -> {
                                repository.moveSentenceEnd(
                                    sentenceId = marker.endingSentenceId,
                                    timeMs = boundaryTimeMs
                                )
                            }
                            else -> repository.moveSentenceStart(
                                sentenceId = requireNotNull(
                                    marker.startingSentenceId
                                ),
                                timeMs = boundaryTimeMs
                            )
                        }
                    }.getOrDefault(false)
                    if (!updated) {
                        pendingPlaybackReset = null
                        playAfterTimelineMutation = false
                        audioPlayer.setTimelineMutationPending(false)
                        _uiState.update {
                            deriveState(
                                it.copy(
                                    sentences = persistedSentences,
                                    selectedWaveformMarker =
                                        validateMarkerSelection(
                                            marker,
                                            persistedSentences
                                        ),
                                    isTimelineMutationPending = false
                                )
                            )
                        }
                    }
                }
                if (shouldShowMinimumDistanceMessage) {
                    showMinimumIntervalDistanceMessage()
                }
            }
            null -> _uiState.update { it.copy(isDraggingWaveformMarker = false) }
        }
    }

    private fun snapBoundaryTime(
        marker: WaveformMarkerSelection.SentenceBoundary,
        requestedTimeMs: Long,
        visibleWindowDurationMs: Long
    ): Long {
        if (marker.isShared) return requestedTimeMs
        val toleranceMs = SentenceTimingPolicy.boundarySnapToleranceMs(
            visibleWindowDurationMs
        )
        val targetTimeMs = when {
            marker.endingSentenceId != null -> {
                val index = persistedSentences.indexOfFirst {
                    it.id == marker.endingSentenceId
                }
                persistedSentences.getOrNull(index + 1)?.startTimeMs
            }
            marker.startingSentenceId != null -> {
                val index = persistedSentences.indexOfFirst {
                    it.id == marker.startingSentenceId
                }
                persistedSentences.getOrNull(index - 1)?.endTimeMs
            }
            else -> null
        }
        return targetTimeMs?.takeIf {
            abs(requestedTimeMs - it) <= toleranceMs
        } ?: requestedTimeMs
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
                when {
                    marker.isShared -> SentenceTimeline.boundaryBounds(
                        sentences = persistedSentences,
                        leftSentenceId = requireNotNull(marker.endingSentenceId),
                        rightSentenceId = requireNotNull(marker.startingSentenceId),
                        minimumSentenceDurationMs =
                            SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS
                    )
                    marker.endingSentenceId != null -> {
                        SentenceTimeline.endBoundaryBounds(
                            sentences = persistedSentences,
                            sentenceId = marker.endingSentenceId,
                            timelineDurationMs = maxOf(
                                _uiState.value.durationMs,
                                persistedSentences.maxOfOrNull {
                                    it.endTimeMs
                                } ?: 0L
                            ),
                            minimumSentenceDurationMs =
                                SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS
                        )
                    }
                    else -> SentenceTimeline.startBoundaryBounds(
                        sentences = persistedSentences,
                        sentenceId = requireNotNull(marker.startingSentenceId),
                        minimumSentenceDurationMs =
                            SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS
                    )
                }
            }
        }
    }

    private fun markerTime(
        marker: WaveformMarkerSelection,
        sentences: List<Sentence>
    ): Long? = when (marker) {
        WaveformMarkerSelection.PlaybackCursor -> _uiState.value.currentPositionMs
        is WaveformMarkerSelection.SentenceBoundary -> {
            SentenceBoundaryMarkers.timeMs(marker, sentences)
        }
    }

    private fun validateMarkerSelection(
        marker: WaveformMarkerSelection?,
        sentences: List<Sentence>
    ): WaveformMarkerSelection? {
        if (marker !is WaveformMarkerSelection.SentenceBoundary) return marker
        return SentenceBoundaryMarkers.normalize(marker, sentences)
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
        if (state.practiceLevel == PracticeLevel.Phrase) {
            return derivePhraseState(state)
        }
        val visibleSentences = state.visibleSentences
        val candidateActiveId = focusedSentenceId?.takeIf { focusedId ->
            state.sentences.any { it.id == focusedId }
        } ?: SentenceTimeline.sentenceAt(state.sentences, state.currentPositionMs)?.id
        val activeId = candidateActiveId?.takeIf { candidateId ->
            visibleSentences.any { it.id == candidateId }
        }
        val effectivePosition = effectiveCursorPosition(state)
        val previousPlaybackTarget = SentenceTimeline.previousPlaybackTarget(
            visibleSentences = visibleSentences,
            activeSentenceId = activeId,
            effectivePositionMs = effectivePosition
        )
        val nextPlaybackTarget = SentenceTimeline.nextPlaybackTarget(
            visibleSentences = visibleSentences,
            activeSentenceId = activeId,
            effectivePositionMs = effectivePosition
        )
        return state.copy(
            activeSentenceId = activeId,
            canNavigatePrevious = state.isPrepared &&
                !state.isTimelineMutationPending &&
                SentenceTimeline.previousBoundaryTime(
                    visibleSentences,
                    effectivePosition
                ) != null,
            canNavigateNext = state.isPrepared &&
                !state.isTimelineMutationPending &&
                SentenceTimeline.nextBoundaryTime(
                    visibleSentences,
                    effectivePosition
                ) != null,
            canPlayPrevious = state.isPrepared &&
                !state.isTimelineMutationPending &&
                previousPlaybackTarget != null,
            canPlayNext = state.isPrepared &&
                !state.isTimelineMutationPending &&
                nextPlaybackTarget != null,
            isSentenceBoundarySeparationArmed =
                state.isSentenceBoundarySeparationArmed &&
                    (state.selectedWaveformMarker as?
                        WaveformMarkerSelection.SentenceBoundary)?.isShared == true,
            activePhraseId = null,
            canNavigatePreviousParent = false,
            canNavigateNextParent = false
        )
    }

    private fun derivePhraseState(state: PracticeUiState): PracticeUiState {
        val parentId = focusedSentenceId?.takeIf { focusedId ->
            state.sentences.any { it.id == focusedId }
        } ?: state.activeSentenceId?.takeIf { activeId ->
            state.sentences.any { it.id == activeId }
        } ?: SentenceTimeline.sentenceAt(state.sentences, state.currentPositionMs)?.id
        val parentIndex = state.sentences.indexOfFirst { it.id == parentId }
        val phrases = parentId?.let { PhraseTimeline.phrasesForSentence(state.phrases, it) }
            .orEmpty()
        val activePhrase = focusedPhraseId?.let { focusedId ->
            phrases.firstOrNull { it.id == focusedId }
        } ?: state.activePhraseId?.let { activeId ->
            phrases.firstOrNull { it.id == activeId }
        } ?: PhraseTimeline.phraseAt(phrases, state.currentPositionMs)
            ?: phrases.firstOrNull()
        val effectivePosition = effectiveCursorPosition(state)
        val previousPlaybackTarget = PhraseTimeline.previousPlaybackTarget(
            phrases = phrases,
            activePhraseId = activePhrase?.id,
            positionMs = effectivePosition
        )
        val nextPlaybackTarget = PhraseTimeline.nextPlaybackTarget(
            phrases = phrases,
            activePhraseId = activePhrase?.id,
            positionMs = effectivePosition
        )
        return state.copy(
            activeSentenceId = parentId,
            activePhraseId = activePhrase?.id,
            canNavigatePrevious = state.isPrepared &&
                !state.isTimelineMutationPending &&
                PhraseTimeline.previousBoundaryTime(phrases, effectivePosition) != null,
            canNavigateNext = state.isPrepared &&
                !state.isTimelineMutationPending &&
                PhraseTimeline.nextBoundaryTime(phrases, effectivePosition) != null,
            canPlayPrevious = state.isPrepared &&
                !state.isTimelineMutationPending &&
                previousPlaybackTarget != null,
            canPlayNext = state.isPrepared &&
                !state.isTimelineMutationPending &&
                nextPlaybackTarget != null,
            isSentenceBoundarySeparationArmed = false,
            canNavigatePreviousParent = parentIndex > 0,
            canNavigateNextParent = parentIndex >= 0 && parentIndex < state.sentences.lastIndex
        )
    }

    private fun effectiveCursorPosition(state: PracticeUiState): Long {
        val selectedBoundary = state.selectedWaveformMarker as?
            WaveformMarkerSelection.SentenceBoundary
        if (selectedBoundary != null) {
            return SentenceBoundaryMarkers.timeMs(
                selectedBoundary,
                state.sentences
            )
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
        focusedPhraseId = null
        waveformRegionSelectionId = null
        cursorBoundaryTimeMs = null
        pendingPlaybackReset = null
        playAfterTimelineMutation = false
        audioPlayer.setTimelineMutationPending(false)
        markerDragWasClamped = false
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
