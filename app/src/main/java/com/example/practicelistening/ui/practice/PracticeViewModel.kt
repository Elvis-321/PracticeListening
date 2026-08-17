package com.example.practicelistening.ui.practice

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.practicelistening.domain.model.ListeningContent
import com.example.practicelistening.domain.model.AudioWord
import com.example.practicelistening.domain.model.Phrase
import com.example.practicelistening.domain.model.Sentence
import com.example.practicelistening.domain.timeline.PhraseTimeline
import com.example.practicelistening.domain.timeline.SentenceTimeline
import com.example.practicelistening.domain.timeline.SentenceTimingPolicy
import com.example.practicelistening.domain.timeline.WordTimeline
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
    private var focusedWordId: Long? = null
    private var cursorBoundaryTimeMs: Long? = null
    private var pendingPlaybackReset: PlaybackResetTarget? = null
    private var pendingPhraseBoundaryReset: PhraseBoundaryResetTarget? = null
    private var pendingPhraseSplitReset: PhraseSplitResetTarget? = null
    private var pendingWordBoundaryReset: WordBoundaryResetTarget? = null
    private var isUserSeeking = false
    private var resumeAfterUserSeek = false
    private var persistedSentences: List<Sentence> = emptyList()
    private var persistedPhrases: List<Phrase> = emptyList()
    private var persistedWords: List<AudioWord> = emptyList()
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
            focusedWordId = null
            waveformRegionSelectionId = null
            cursorBoundaryTimeMs = null
            pendingPlaybackReset = null
            pendingPhraseBoundaryReset = null
            pendingPhraseSplitReset = null
            pendingWordBoundaryReset = null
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
            is PracticeAction.PlayWord -> playWord(action.wordId)
            is PracticeAction.SelectSentenceFromWaveform -> {
                selectSentenceFromWaveform(action.sentenceId)
            }
            is PracticeAction.SelectPhraseFromWaveform -> {
                selectPhraseFromWaveform(action.phraseId)
            }
            is PracticeAction.SelectWordFromWaveform -> {
                selectWordFromWaveform(action.wordId)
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
            is PracticeAction.SeparatePhraseBoundary -> {
                armPhraseBoundarySeparation(action.boundary)
            }
            is PracticeAction.SeparateWordBoundary -> {
                armWordBoundarySeparation(action.boundary)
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
                        isWaveformBoundarySeparationArmed = false
                    )
                }
            }
            is PracticeAction.SaveSentenceDetails -> saveSentenceDetails(action)
            PracticeAction.SplitCurrentSentence -> splitCurrentSentence()
            PracticeAction.SplitCurrentPhrase -> splitCurrentPhrase()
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
                persistedPhrases = practice.phrases
                persistedWords = practice.words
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
                val wordBoundaryResetTarget = pendingWordBoundaryReset
                val wordBoundaryResetWord = wordBoundaryResetTarget
                    ?.resolve(practice.words, practice.phrases, practice.sentences)
                val phraseBoundaryResetTarget = pendingPhraseBoundaryReset
                val phraseBoundaryResetPhrase = phraseBoundaryResetTarget
                    ?.resolve(practice.phrases, practice.sentences)
                val phraseSplitResetTarget = pendingPhraseSplitReset
                val phraseSplitResetPhrase = phraseSplitResetTarget
                    ?.resolve(practice.phrases)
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
                    val sentences = if (
                        state.isDraggingWaveformMarker &&
                        state.selectedWaveformMarker is
                            WaveformMarkerSelection.SentenceBoundary
                    ) {
                        state.sentences
                    } else {
                        practice.sentences
                    }
                    val words = if (
                        state.isDraggingWaveformMarker &&
                        state.selectedWaveformMarker is
                            WaveformMarkerSelection.WordBoundary
                    ) {
                        state.words
                    } else {
                        practice.words
                    }
                    val phrases = if (
                        state.isDraggingWaveformMarker &&
                        state.selectedWaveformMarker is
                            WaveformMarkerSelection.PhraseBoundary
                    ) {
                        state.phrases
                    } else {
                        practice.phrases
                    }
                    deriveState(
                        state.copy(
                            content = practice.content,
                            sentences = sentences,
                            phrases = phrases,
                            words = words,
                            selectedWaveformMarker = validateMarkerSelection(
                                state.selectedWaveformMarker,
                                sentences,
                                phrases,
                                words
                            )
                        )
                    )
                }
                if (
                    wordBoundaryResetTarget != null &&
                    wordBoundaryResetWord != null
                ) {
                    pendingWordBoundaryReset = null
                    resetPlaybackAfterWordBoundaryMutation(
                        word = wordBoundaryResetWord,
                        target = wordBoundaryResetTarget
                    )
                } else if (
                    phraseSplitResetTarget != null &&
                    phraseSplitResetPhrase != null
                ) {
                    pendingPhraseSplitReset = null
                    resetPlaybackAfterPhraseSplit(
                        phrase = phraseSplitResetPhrase,
                        target = phraseSplitResetTarget
                    )
                } else if (
                    phraseBoundaryResetTarget != null &&
                    phraseBoundaryResetPhrase != null
                ) {
                    pendingPhraseBoundaryReset = null
                    resetPlaybackAfterPhraseBoundaryMutation(
                        phrase = phraseBoundaryResetPhrase,
                        target = phraseBoundaryResetTarget
                    )
                } else if (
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
                    shouldFollowPlayerSentenceFocus(
                        isPlaying = playerState.isPlaying,
                        isUserSeeking = isUserSeeking,
                        cursorBoundaryTimeMs = cursorBoundaryTimeMs,
                        waveformRegionSelectionId = waveformRegionSelectionId,
                        selectedMarker = _uiState.value.selectedWaveformMarker
                    )
                ) {
                    playerState.activeSentenceId?.let { focusedSentenceId = it }
                }
                _uiState.update { currentState ->
                    val selectedBoundaryTime = selectedMarkerTime(
                        currentState.selectedWaveformMarker,
                        currentState.sentences,
                        currentState.phrases,
                        currentState.words
                    )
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
                                currentState.selectedWaveformMarker !is
                                WaveformMarkerSelection.PlaybackCursor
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
        when (state.practiceLevel) {
            PracticeLevel.Phrase -> {
                togglePhrasePlayback(state)
                return
            }
            PracticeLevel.Word -> {
                toggleWordPlayback(state)
                return
            }
            PracticeLevel.Sentence -> Unit
        }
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
        cursorBoundaryTimeMs = null
        waveformRegionSelectionId = null
        val parentSentence = state.sentences.firstOrNull {
            it.id == state.activeSentenceId
        }
            ?: SentenceTimeline.sentenceAt(state.sentences, state.currentPositionMs)
            ?: state.sentences.firstOrNull()
        val parentPhrases = parentSentence?.let { sentence ->
            PhraseTimeline.phrasesForSentence(state.phrases, sentence.id)
        }.orEmpty()
        val parentPhrase = parentPhrases.firstOrNull {
            it.id == state.activePhraseId
        } ?: PhraseTimeline.phraseAt(parentPhrases, state.currentPositionMs)
            ?: parentPhrases.firstOrNull()
        val parentWords = parentPhrase?.let { phrase ->
            WordTimeline.wordsForPhrase(state.words, phrase.id)
        }.orEmpty()
        val parentWord = parentWords.firstOrNull {
            it.id == state.activeWordId
        } ?: WordTimeline.wordAt(parentWords, state.currentPositionMs)
            ?: parentWords.firstOrNull()

        focusedSentenceId = parentSentence?.id
        focusedPhraseId = parentPhrase?.id
        focusedWordId = parentWord?.id

        _uiState.update {
            deriveState(
                it.copy(
                    practiceLevel = level,
                    activeSentenceId = parentSentence?.id,
                    activePhraseId = parentPhrase?.id,
                    activeWordId = parentWord?.id,
                    selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                    isDraggingWaveformMarker = false
                )
            )
        }

        when (level) {
            PracticeLevel.Sentence -> {
                focusedPhraseId = null
                focusedWordId = null
                val sentence = parentSentence ?: return
                focusedSentenceId = sentence.id
                moveToSentenceById(sentence.id, shouldPlay = false)
            }
            PracticeLevel.Phrase -> {
                focusedWordId = null
                val phrase = parentPhrase
                if (phrase != null) {
                    moveToPhrase(
                        phrase = phrase,
                        shouldPlay = false,
                        focusParentWindow = true
                    )
                } else {
                    parentSentence?.let { focusEmptyWordParent(it, null) }
                }
            }
            PracticeLevel.Word -> {
                val sentence = parentSentence ?: return
                val word = parentWord
                if (word != null) {
                    moveToWord(
                        word = word,
                        shouldPlay = false,
                        focusParentWindow = true
                    )
                } else {
                    focusEmptyWordParent(sentence, parentPhrase)
                }
            }
        }
    }

    private fun navigateParentSentence(direction: Int) {
        val state = _uiState.value
        if (state.isTimelineMutationPending) return
        if (state.practiceLevel == PracticeLevel.Word) {
            navigateParentPhrase(direction)
            return
        }
        if (state.practiceLevel != PracticeLevel.Phrase) return
        val currentIndex = state.sentences.indexOfFirst {
            it.id == state.activeSentenceId
        }
        val parent = state.sentences.getOrNull(currentIndex + direction) ?: return
        val phrases = PhraseTimeline.phrasesForSentence(state.phrases, parent.id)
        val phrase = phrases.firstOrNull()

        pausePlayback()
        focusedSentenceId = parent.id
        focusedPhraseId = phrase?.id
        focusedWordId = null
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

    private fun navigateParentPhrase(direction: Int) {
        val state = _uiState.value
        val phrases = state.activeSentencePhrases
        val currentIndex = phrases.indexOfFirst { it.id == state.activePhraseId }
        val phrase = phrases.getOrNull(currentIndex + direction) ?: return
        val sentence = state.sentences.firstOrNull { it.id == phrase.sentenceId }
            ?: return
        val word = WordTimeline.wordsForPhrase(state.words, phrase.id).firstOrNull()

        pausePlayback()
        focusedSentenceId = sentence.id
        focusedPhraseId = phrase.id
        focusedWordId = word?.id
        if (word != null) {
            moveToWord(word, shouldPlay = false, focusParentWindow = true)
        } else {
            focusEmptyWordParent(sentence, phrase)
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
        when (state.practiceLevel) {
            PracticeLevel.Phrase -> {
                playPreviousPhrase(state)
                return
            }
            PracticeLevel.Word -> {
                playPreviousWord(state)
                return
            }
            PracticeLevel.Sentence -> Unit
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
        when (state.practiceLevel) {
            PracticeLevel.Phrase -> {
                playNextPhrase(state)
                return
            }
            PracticeLevel.Word -> {
                playNextWord(state)
                return
            }
            PracticeLevel.Sentence -> Unit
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
        when (_uiState.value.practiceLevel) {
            PracticeLevel.Phrase -> {
                navigatePhraseBoundary(previous = true)
                return
            }
            PracticeLevel.Word -> {
                navigateWordBoundary(previous = true)
                return
            }
            PracticeLevel.Sentence -> Unit
        }
        navigateToBoundary { sentences, positionMs ->
            SentenceTimeline.previousBoundaryTime(sentences, positionMs)
        }
    }

    private fun navigateToNextBoundary() {
        when (_uiState.value.practiceLevel) {
            PracticeLevel.Phrase -> {
                navigatePhraseBoundary(previous = false)
                return
            }
            PracticeLevel.Word -> {
                navigateWordBoundary(previous = false)
                return
            }
            PracticeLevel.Sentence -> Unit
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

    private fun playWord(wordId: Long) {
        val word = _uiState.value.activePhraseWords.firstOrNull {
            it.id == wordId
        } ?: return
        moveToWord(word, shouldPlay = true)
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

    private fun toggleWordPlayback(state: PracticeUiState) {
        if (state.isTimelineMutationPending || !state.canPlayCurrentSentence) return
        if (state.isPlaybackRequested) {
            audioPlayer.pause()
            return
        }
        val word = state.activePhraseWords.firstOrNull {
            it.id == state.activeWordId
        } ?: return
        val pausedRange = audioPlayer.state.value.playbackRange
        val canResume = pausedRange?.last == word.endTimeMs &&
            state.currentPositionMs >= word.startTimeMs &&
            state.currentPositionMs < word.endTimeMs
        moveToWord(
            word = word,
            shouldPlay = true,
            playbackStartMs = if (canResume) {
                state.currentPositionMs
            } else {
                word.startTimeMs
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

    private fun playPreviousWord(state: PracticeUiState) {
        if (!state.isPrepared || state.isTimelineMutationPending) return
        val target = WordTimeline.previousPlaybackTarget(
            words = state.activePhraseWords,
            activeWordId = state.activeWordId,
            positionMs = effectiveCursorPosition(state)
        ) ?: return
        moveToWord(target, shouldPlay = true)
    }

    private fun playNextWord(state: PracticeUiState) {
        if (!state.isPrepared || state.isTimelineMutationPending) return
        val target = WordTimeline.nextPlaybackTarget(
            words = state.activePhraseWords,
            activeWordId = state.activeWordId,
            positionMs = effectiveCursorPosition(state)
        ) ?: return
        moveToWord(target, shouldPlay = true)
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

    private fun navigateWordBoundary(previous: Boolean) {
        val state = _uiState.value
        if (!state.isPrepared || state.isTimelineMutationPending) return
        val words = state.activePhraseWords
        val positionMs = effectiveCursorPosition(state)
        val target = if (previous) {
            WordTimeline.previousBoundaryTime(words, positionMs)
        } else {
            WordTimeline.nextBoundaryTime(words, positionMs)
        } ?: return
        val word = WordTimeline.wordAt(words, target)
            ?: words.lastOrNull { it.endTimeMs == target }

        stopMarkerAutoScroll()
        pausePlayback()
        focusedWordId = word?.id
        cursorBoundaryTimeMs = target
        isUserSeeking = false
        resumeAfterUserSeek = false
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = target,
                    waveformCursorPositionMs = target,
                    activeWordId = word?.id,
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
        focusParentWindow: Boolean = false,
        selectedMarker: WaveformMarkerSelection =
            WaveformMarkerSelection.PlaybackCursor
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
        focusedWordId = null
        cursorBoundaryTimeMs = playbackStartMs.takeUnless { shouldPlay }
        isUserSeeking = false
        resumeAfterUserSeek = false
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = playbackStartMs,
                    waveformCursorPositionMs = playbackStartMs,
                    activeSentenceId = parent.id,
                    activePhraseId = phrase.id,
                    activeWordId = null,
                    selectedWaveformMarker = selectedMarker,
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
            audioPlayer.seekTo(playbackStartMs, playWhenReady = false)
        }
    }

    private fun moveToWord(
        word: AudioWord,
        shouldPlay: Boolean,
        playbackStartMs: Long = word.startTimeMs,
        focusParentWindow: Boolean = false,
        selectedMarker: WaveformMarkerSelection =
            WaveformMarkerSelection.PlaybackCursor
    ) {
        val state = _uiState.value
        val phrase = state.phrases.firstOrNull { it.id == word.phraseId } ?: return
        val sentence = state.sentences.firstOrNull { it.id == phrase.sentenceId } ?: return
        val parentWindowDuration = (phrase.endTimeMs - phrase.startTimeMs)
            .coerceAtLeast(MIN_WAVEFORM_WINDOW_MS)
        stopMarkerAutoScroll()
        isWaveformViewportManuallyPositioned = false
        waveformRegionSelectionId = null
        focusedSentenceId = sentence.id
        focusedPhraseId = phrase.id
        focusedWordId = word.id
        cursorBoundaryTimeMs = playbackStartMs.takeUnless { shouldPlay }
        isUserSeeking = false
        resumeAfterUserSeek = false
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = playbackStartMs,
                    waveformCursorPositionMs = playbackStartMs,
                    activeSentenceId = sentence.id,
                    activePhraseId = phrase.id,
                    activeWordId = word.id,
                    selectedWaveformMarker = selectedMarker,
                    isDraggingWaveformMarker = false,
                    waveformWindowMs = if (focusParentWindow) {
                        parentWindowDuration
                    } else {
                        currentState.waveformWindowMs
                    },
                    waveformWindowStartMs = if (focusParentWindow) {
                        WaveformViewport.clampStart(
                            requestedStartMs = phrase.startTimeMs,
                            windowDurationMs = parentWindowDuration,
                            mediaDurationMs = currentState.durationMs
                        )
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
            audioPlayer.playRange(playbackStartMs, word.endTimeMs)
        } else {
            audioPlayer.seekTo(playbackStartMs, playWhenReady = false)
        }
    }

    private fun focusEmptyWordParent(sentence: Sentence, phrase: Phrase?) {
        val startTimeMs = phrase?.startTimeMs ?: sentence.startTimeMs
        val endTimeMs = phrase?.endTimeMs ?: sentence.endTimeMs
        val windowDurationMs = (endTimeMs - startTimeMs)
            .coerceAtLeast(MIN_WAVEFORM_WINDOW_MS)
        focusedSentenceId = sentence.id
        focusedPhraseId = phrase?.id
        focusedWordId = null
        cursorBoundaryTimeMs = startTimeMs
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = startTimeMs,
                    waveformCursorPositionMs = startTimeMs,
                    activeSentenceId = sentence.id,
                    activePhraseId = phrase?.id,
                    activeWordId = null,
                    selectedWaveformMarker = WaveformMarkerSelection.PlaybackCursor,
                    isDraggingWaveformMarker = false,
                    waveformWindowMs = windowDurationMs,
                    waveformWindowStartMs = WaveformViewport.clampStart(
                        requestedStartMs = startTimeMs,
                        windowDurationMs = windowDurationMs,
                        mediaDurationMs = currentState.durationMs
                    )
                )
            )
        }
        audioPlayer.seekTo(startTimeMs, playWhenReady = false)
    }

    private fun selectPhraseFromWaveform(phraseId: Long) {
        val phrase = _uiState.value.activeSentencePhrases.firstOrNull {
            it.id == phraseId
        } ?: return
        moveToPhrase(phrase, shouldPlay = false)
    }

    private fun selectWordFromWaveform(wordId: Long) {
        val word = _uiState.value.activePhraseWords.firstOrNull {
            it.id == wordId
        } ?: return
        moveToWord(word, shouldPlay = false)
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
        focusedWordId = null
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

    private fun showMinimumIntervalDistanceMessage(
        minimumDurationMs: Long = SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS
    ) {
        _uiState.update {
            it.copy(
                userMessage = "Los intervalos deben estar separados al menos " +
                    "$minimumDurationMs ms"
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
                isWaveformBoundarySeparationArmed = false,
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
        focusedWordId = null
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
                    activeWordId = null,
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

    private fun resetPlaybackAfterWordBoundaryMutation(
        word: AudioWord,
        target: WordBoundaryResetTarget
    ) {
        val shouldPlay = playAfterTimelineMutation
        playAfterTimelineMutation = false
        val phraseWords = WordTimeline.wordsForPhrase(
            _uiState.value.words,
            word.phraseId
        )
        val selectedMarker = if (shouldPlay) {
            WaveformMarkerSelection.PlaybackCursor
        } else {
            WordBoundaryMarkers.normalize(target.selection(), phraseWords)
                ?: WaveformMarkerSelection.PlaybackCursor
        }
        audioPlayer.setTimelineMutationPending(false)
        _uiState.update { it.copy(isTimelineMutationPending = false) }
        moveToWord(
            word = word,
            shouldPlay = shouldPlay,
            playbackStartMs = target.boundaryTimeMs,
            selectedMarker = selectedMarker
        )
    }

    private fun resetPlaybackAfterPhraseBoundaryMutation(
        phrase: Phrase,
        target: PhraseBoundaryResetTarget
    ) {
        val shouldPlay = playAfterTimelineMutation
        playAfterTimelineMutation = false
        val sentencePhrases = PhraseTimeline.phrasesForSentence(
            _uiState.value.phrases,
            phrase.sentenceId
        )
        val selectedMarker = if (shouldPlay) {
            WaveformMarkerSelection.PlaybackCursor
        } else {
            PhraseBoundaryMarkers.normalize(target.selection(), sentencePhrases)
                ?: WaveformMarkerSelection.PlaybackCursor
        }
        audioPlayer.setTimelineMutationPending(false)
        _uiState.update { it.copy(isTimelineMutationPending = false) }
        moveToPhrase(
            phrase = phrase,
            shouldPlay = shouldPlay,
            playbackStartMs = target.boundaryTimeMs,
            selectedMarker = selectedMarker
        )
    }

    private fun resetPlaybackAfterPhraseSplit(
        phrase: Phrase,
        target: PhraseSplitResetTarget
    ) {
        playAfterTimelineMutation = false
        audioPlayer.setTimelineMutationPending(false)
        _uiState.update { it.copy(isTimelineMutationPending = false) }
        moveToPhrase(
            phrase = phrase,
            shouldPlay = false,
            playbackStartMs = target.splitTimeMs,
            selectedMarker = WaveformMarkerSelection.PlaybackCursor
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
            focusedWordId = null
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

    private fun splitCurrentPhrase() {
        val state = _uiState.value
        if (
            state.practiceLevel != PracticeLevel.Phrase ||
            state.isTimelineMutationPending
        ) {
            return
        }
        val splitTimeMs = state.currentPositionMs
        val phrase = state.activeSentencePhrases.firstOrNull {
            splitTimeMs > it.startTimeMs && splitTimeMs < it.endTimeMs
        }
        if (
            phrase == null ||
            splitTimeMs - phrase.startTimeMs <
            SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS ||
            phrase.endTimeMs - splitTimeMs <
            SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS
        ) {
            showMinimumIntervalDistanceMessage(
                minimumDurationMs = SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS
            )
            return
        }

        stopMarkerAutoScroll()
        pausePlayback()
        pendingPhraseSplitReset = PhraseSplitResetTarget(
            leftPhraseId = phrase.id,
            splitTimeMs = splitTimeMs,
            originalEndTimeMs = phrase.endTimeMs
        )
        audioPlayer.setTimelineMutationPending(true)
        waveformRegionSelectionId = null
        focusedSentenceId = phrase.sentenceId
        focusedPhraseId = phrase.id
        focusedWordId = null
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
            val split = repository.splitPhrase(phrase.id, splitTimeMs)
            if (!split) {
                pendingPhraseSplitReset = null
                playAfterTimelineMutation = false
                audioPlayer.setTimelineMutationPending(false)
                _uiState.update { it.copy(isTimelineMutationPending = false) }
                showMinimumIntervalDistanceMessage(
                    minimumDurationMs = SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS
                )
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
        val validMarker = validateMarkerSelection(
            marker,
            state.sentences,
            state.phrases,
            state.words
        ) ?: return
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
                        isWaveformBoundarySeparationArmed = false,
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
        if (validMarker is WaveformMarkerSelection.PhraseBoundary) {
            val boundaryTimeMs = PhraseBoundaryMarkers.timeMs(
                validMarker,
                state.phrases
            ) ?: return
            val phrase = state.phrases.firstOrNull {
                it.id == validMarker.focusPhraseId
            } ?: return
            val sentence = state.sentences.firstOrNull {
                it.id == phrase.sentenceId
            } ?: return
            isUserSeeking = false
            resumeAfterUserSeek = false
            focusedSentenceId = sentence.id
            focusedPhraseId = phrase.id
            focusedWordId = null
            cursorBoundaryTimeMs = boundaryTimeMs
            pausePlayback()
            _uiState.update { currentState ->
                deriveState(
                    currentState.copy(
                        currentPositionMs = boundaryTimeMs,
                        waveformCursorPositionMs = boundaryTimeMs,
                        activeSentenceId = sentence.id,
                        activePhraseId = phrase.id,
                        activeWordId = null,
                        isPlaying = false,
                        isPlaybackRequested = false,
                        selectedWaveformMarker = validMarker,
                        isDraggingWaveformMarker = false,
                        isWaveformBoundarySeparationArmed = false,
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
        if (validMarker is WaveformMarkerSelection.WordBoundary) {
            val boundaryTimeMs = WordBoundaryMarkers.timeMs(
                validMarker,
                state.words
            ) ?: return
            val word = state.words.firstOrNull {
                it.id == validMarker.focusWordId
            } ?: return
            val phrase = state.phrases.firstOrNull { it.id == word.phraseId } ?: return
            val sentence = state.sentences.firstOrNull {
                it.id == phrase.sentenceId
            } ?: return
            isUserSeeking = false
            resumeAfterUserSeek = false
            focusedSentenceId = sentence.id
            focusedPhraseId = phrase.id
            focusedWordId = word.id
            cursorBoundaryTimeMs = boundaryTimeMs
            pausePlayback()
            _uiState.update { currentState ->
                deriveState(
                    currentState.copy(
                        currentPositionMs = boundaryTimeMs,
                        waveformCursorPositionMs = boundaryTimeMs,
                        activeSentenceId = sentence.id,
                        activePhraseId = phrase.id,
                        activeWordId = word.id,
                        isPlaying = false,
                        isPlaybackRequested = false,
                        selectedWaveformMarker = validMarker,
                        isDraggingWaveformMarker = false,
                        isWaveformBoundarySeparationArmed = false,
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
                    isWaveformBoundarySeparationArmed = false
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
                isWaveformBoundarySeparationArmed = true,
                userMessage = "Desliza el intervalo a la izquierda o a la derecha para separarlo"
            )
        }
    }

    private fun armWordBoundarySeparation(
        boundary: WaveformMarkerSelection.WordBoundary
    ) {
        val state = _uiState.value
        if (state.isTimelineMutationPending) return
        val validBoundary = WordBoundaryMarkers.normalize(
            boundary,
            state.activePhraseWords
        )?.takeIf { it.isShared } ?: return
        pausePlayback()
        _uiState.update {
            it.copy(
                selectedWaveformMarker = validBoundary,
                isWaveformBoundarySeparationArmed = true,
                userMessage = "Desliza el intervalo a la izquierda o a la derecha para separarlo"
            )
        }
    }

    private fun armPhraseBoundarySeparation(
        boundary: WaveformMarkerSelection.PhraseBoundary
    ) {
        val state = _uiState.value
        if (state.isTimelineMutationPending) return
        val validBoundary = PhraseBoundaryMarkers.normalize(
            boundary,
            state.activeSentencePhrases
        )?.takeIf { it.isShared } ?: return
        pausePlayback()
        _uiState.update {
            it.copy(
                selectedWaveformMarker = validBoundary,
                isWaveformBoundarySeparationArmed = true,
                userMessage =
                    "Desliza el intervalo a la izquierda o a la derecha para separarlo"
            )
        }
    }

    private fun dragWaveformMarker(pointerFraction: Float) {
        if (_uiState.value.isTimelineMutationPending) return
        val marker = _uiState.value.selectedWaveformMarker ?: return
        markerPointerFraction = pointerFraction
        if (!_uiState.value.isDraggingWaveformMarker) {
            markerDragWasClamped = false
            if (marker !is WaveformMarkerSelection.PlaybackCursor) {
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
            state.isWaveformBoundarySeparationArmed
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
                        isWaveformBoundarySeparationArmed = false
                    )
                }
                state = _uiState.value
            }
        }
        if (
            marker is WaveformMarkerSelection.PhraseBoundary &&
            marker.isShared &&
            state.isWaveformBoundarySeparationArmed
        ) {
            val originalTimeMs = PhraseBoundaryMarkers.timeMs(
                marker,
                persistedPhrases
            ) ?: return
            if (requestedTimeMs != originalTimeMs) {
                marker = if (requestedTimeMs < originalTimeMs) {
                    WaveformMarkerSelection.PhraseBoundary(
                        endingPhraseId = marker.endingPhraseId
                    )
                } else {
                    WaveformMarkerSelection.PhraseBoundary(
                        startingPhraseId = marker.startingPhraseId
                    )
                }
                _uiState.update {
                    it.copy(
                        selectedWaveformMarker = marker,
                        isWaveformBoundarySeparationArmed = false
                    )
                }
                state = _uiState.value
            }
        }
        if (
            marker is WaveformMarkerSelection.WordBoundary &&
            marker.isShared &&
            state.isWaveformBoundarySeparationArmed
        ) {
            val originalTimeMs = WordBoundaryMarkers.timeMs(
                marker,
                persistedWords
            ) ?: return
            if (requestedTimeMs != originalTimeMs) {
                marker = if (requestedTimeMs < originalTimeMs) {
                    WaveformMarkerSelection.WordBoundary(
                        endingWordId = marker.endingWordId
                    )
                } else {
                    WaveformMarkerSelection.WordBoundary(
                        startingWordId = marker.startingWordId
                    )
                }
                _uiState.update {
                    it.copy(
                        selectedWaveformMarker = marker,
                        isWaveformBoundarySeparationArmed = false
                    )
                }
                state = _uiState.value
            }
        }
        val bounds = markerBounds(marker) ?: return
        val boundedTimeMs = requestedTimeMs.coerceIn(bounds.first, bounds.last)
        val timeMs = when (marker) {
            is WaveformMarkerSelection.SentenceBoundary -> snapBoundaryTime(
                marker,
                boundedTimeMs,
                visibleWindowDuration
            )
            is WaveformMarkerSelection.WordBoundary -> snapWordBoundaryTime(
                marker,
                boundedTimeMs,
                visibleWindowDuration
            )
            is WaveformMarkerSelection.PhraseBoundary -> snapPhraseBoundaryTime(
                marker,
                boundedTimeMs,
                visibleWindowDuration
            )
            WaveformMarkerSelection.PlaybackCursor -> boundedTimeMs
        }
        markerDragWasClamped =
            marker !is WaveformMarkerSelection.PlaybackCursor &&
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
            is WaveformMarkerSelection.WordBoundary -> {
                cursorBoundaryTimeMs = timeMs
                _uiState.update { currentState ->
                    val previewWords = currentState.words.map { word ->
                        when (word.id) {
                            marker.endingWordId -> word.copy(endTimeMs = timeMs)
                            marker.startingWordId -> word.copy(startTimeMs = timeMs)
                            else -> word
                        }
                    }
                    deriveState(
                        currentState.copy(
                            words = previewWords,
                            currentPositionMs = timeMs,
                            waveformCursorPositionMs = timeMs,
                            activeWordId = marker.focusWordId,
                            isDraggingWaveformMarker = true
                        )
                    )
                }
            }
            is WaveformMarkerSelection.PhraseBoundary -> {
                cursorBoundaryTimeMs = timeMs
                _uiState.update { currentState ->
                    val previewPhrases = currentState.phrases.map { phrase ->
                        when (phrase.id) {
                            marker.endingPhraseId -> phrase.copy(endTimeMs = timeMs)
                            marker.startingPhraseId -> phrase.copy(startTimeMs = timeMs)
                            else -> phrase
                        }
                    }
                    deriveState(
                        currentState.copy(
                            phrases = previewPhrases,
                            currentPositionMs = timeMs,
                            waveformCursorPositionMs = timeMs,
                            activePhraseId = marker.focusPhraseId,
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
                                            persistedSentences,
                                            persistedPhrases,
                                            persistedWords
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
            is WaveformMarkerSelection.WordBoundary -> {
                commitWordBoundaryDrag(
                    marker,
                    state,
                    shouldShowMinimumDistanceMessage
                )
            }
            is WaveformMarkerSelection.PhraseBoundary -> {
                commitPhraseBoundaryDrag(
                    marker,
                    state,
                    shouldShowMinimumDistanceMessage
                )
            }
            null -> _uiState.update { it.copy(isDraggingWaveformMarker = false) }
        }
    }

    private fun commitPhraseBoundaryDrag(
        marker: WaveformMarkerSelection.PhraseBoundary,
        state: PracticeUiState,
        shouldShowMinimumDistanceMessage: Boolean
    ) {
        val boundaryTimeMs = PhraseBoundaryMarkers.timeMs(marker, state.phrases)
        if (boundaryTimeMs == null) {
            _uiState.update {
                deriveState(
                    it.copy(
                        phrases = persistedPhrases,
                        isDraggingWaveformMarker = false
                    )
                )
            }
            return
        }
        val focusPhrase = persistedPhrases.firstOrNull {
            it.id == marker.focusPhraseId
        } ?: return
        val sentencePhrases = PhraseTimeline.phrasesForSentence(
            persistedPhrases,
            focusPhrase.sentenceId
        )
        val expectedSentenceStartId = marker.startingPhraseId?.takeIf {
            sentencePhrases.firstOrNull()?.id == it
        }?.let { focusPhrase.sentenceId }
        val expectedSentenceEndId = marker.endingPhraseId?.takeIf {
            sentencePhrases.lastOrNull()?.id == it
        }?.let { focusPhrase.sentenceId }
        pausePlayback()
        pendingPhraseBoundaryReset = PhraseBoundaryResetTarget(
            endingPhraseId = marker.endingPhraseId,
            startingPhraseId = marker.startingPhraseId,
            boundaryTimeMs = boundaryTimeMs,
            expectedSentenceStartId = expectedSentenceStartId,
            expectedSentenceEndId = expectedSentenceEndId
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
                    marker.isShared -> repository.movePhraseBoundary(
                        endingPhraseId = requireNotNull(marker.endingPhraseId),
                        startingPhraseId = requireNotNull(marker.startingPhraseId),
                        timeMs = boundaryTimeMs
                    )
                    marker.endingPhraseId != null -> repository.movePhraseEnd(
                        phraseId = marker.endingPhraseId,
                        timeMs = boundaryTimeMs
                    )
                    else -> repository.movePhraseStart(
                        phraseId = requireNotNull(marker.startingPhraseId),
                        timeMs = boundaryTimeMs
                    )
                }
            }.getOrDefault(false)
            if (!updated) {
                pendingPhraseBoundaryReset = null
                playAfterTimelineMutation = false
                audioPlayer.setTimelineMutationPending(false)
                _uiState.update {
                    deriveState(
                        it.copy(
                            phrases = persistedPhrases,
                            selectedWaveformMarker = validateMarkerSelection(
                                marker,
                                persistedSentences,
                                persistedPhrases,
                                persistedWords
                            ),
                            isTimelineMutationPending = false
                        )
                    )
                }
            }
        }
        if (shouldShowMinimumDistanceMessage) {
            showMinimumIntervalDistanceMessage(
                minimumDurationMs = SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS
            )
        }
    }

    private fun commitWordBoundaryDrag(
        marker: WaveformMarkerSelection.WordBoundary,
        state: PracticeUiState,
        shouldShowMinimumDistanceMessage: Boolean
    ) {
        val boundaryTimeMs = WordBoundaryMarkers.timeMs(marker, state.words)
        if (boundaryTimeMs == null) {
            _uiState.update {
                deriveState(
                    it.copy(
                        words = persistedWords,
                        isDraggingWaveformMarker = false
                    )
                )
            }
            return
        }
        pausePlayback()
        val focusWord = persistedWords.firstOrNull { it.id == marker.focusWordId }
            ?: return
        val phrase = persistedPhrases.firstOrNull { it.id == focusWord.phraseId }
            ?: return
        val phraseWords = WordTimeline.wordsForPhrase(persistedWords, phrase.id)
        val sentencePhrases = PhraseTimeline.phrasesForSentence(
            persistedPhrases,
            phrase.sentenceId
        )
        val propagatesStart = marker.startingWordId?.let {
            phraseWords.firstOrNull()?.id == it
        } == true
        val propagatesEnd = marker.endingWordId?.let {
            phraseWords.lastOrNull()?.id == it
        } == true
        pendingWordBoundaryReset = WordBoundaryResetTarget(
            endingWordId = marker.endingWordId,
            startingWordId = marker.startingWordId,
            boundaryTimeMs = boundaryTimeMs,
            expectedPhraseStartId = phrase.id.takeIf { propagatesStart },
            expectedPhraseEndId = phrase.id.takeIf { propagatesEnd },
            expectedSentenceStartId = phrase.sentenceId.takeIf {
                propagatesStart && sentencePhrases.firstOrNull()?.id == phrase.id
            },
            expectedSentenceEndId = phrase.sentenceId.takeIf {
                propagatesEnd && sentencePhrases.lastOrNull()?.id == phrase.id
            }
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
                    marker.isShared -> repository.moveWordBoundary(
                        endingWordId = requireNotNull(marker.endingWordId),
                        startingWordId = requireNotNull(marker.startingWordId),
                        timeMs = boundaryTimeMs
                    )
                    marker.endingWordId != null -> repository.moveWordEnd(
                        wordId = marker.endingWordId,
                        timeMs = boundaryTimeMs
                    )
                    else -> repository.moveWordStart(
                        wordId = requireNotNull(marker.startingWordId),
                        timeMs = boundaryTimeMs
                    )
                }
            }.getOrDefault(false)
            if (!updated) {
                pendingWordBoundaryReset = null
                playAfterTimelineMutation = false
                audioPlayer.setTimelineMutationPending(false)
                _uiState.update {
                    deriveState(
                        it.copy(
                            words = persistedWords,
                            selectedWaveformMarker = validateMarkerSelection(
                                marker,
                                persistedSentences,
                                persistedPhrases,
                                persistedWords
                            ),
                            isTimelineMutationPending = false
                        )
                    )
                }
            }
        }
        if (shouldShowMinimumDistanceMessage) {
            showMinimumIntervalDistanceMessage(
                minimumDurationMs = SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS
            )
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

    private fun snapWordBoundaryTime(
        marker: WaveformMarkerSelection.WordBoundary,
        requestedTimeMs: Long,
        visibleWindowDurationMs: Long
    ): Long {
        if (marker.isShared) return requestedTimeMs
        val words = marker.focusWordId.let { wordId ->
            val phraseId = persistedWords.firstOrNull { it.id == wordId }?.phraseId
                ?: return requestedTimeMs
            WordTimeline.wordsForPhrase(persistedWords, phraseId)
        }
        val toleranceMs = SentenceTimingPolicy.boundarySnapToleranceMs(
            visibleWindowDurationMs
        )
        val targetTimeMs = when {
            marker.endingWordId != null -> {
                val index = words.indexOfFirst { it.id == marker.endingWordId }
                words.getOrNull(index + 1)?.startTimeMs
            }
            marker.startingWordId != null -> {
                val index = words.indexOfFirst { it.id == marker.startingWordId }
                words.getOrNull(index - 1)?.endTimeMs
            }
            else -> null
        }
        return targetTimeMs?.takeIf {
            abs(requestedTimeMs - it) <= toleranceMs
        } ?: requestedTimeMs
    }

    private fun snapPhraseBoundaryTime(
        marker: WaveformMarkerSelection.PhraseBoundary,
        requestedTimeMs: Long,
        visibleWindowDurationMs: Long
    ): Long {
        if (marker.isShared) return requestedTimeMs
        val phrases = marker.focusPhraseId.let { phraseId ->
            val sentenceId = persistedPhrases.firstOrNull {
                it.id == phraseId
            }?.sentenceId ?: return requestedTimeMs
            PhraseTimeline.phrasesForSentence(persistedPhrases, sentenceId)
        }
        val toleranceMs = SentenceTimingPolicy.boundarySnapToleranceMs(
            visibleWindowDurationMs
        )
        val targetTimeMs = when {
            marker.endingPhraseId != null -> {
                val index = phrases.indexOfFirst { it.id == marker.endingPhraseId }
                phrases.getOrNull(index + 1)?.startTimeMs
            }
            marker.startingPhraseId != null -> {
                val index = phrases.indexOfFirst { it.id == marker.startingPhraseId }
                phrases.getOrNull(index - 1)?.endTimeMs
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
        val markerTimeMs = markerTime(
            marker,
            state.sentences,
            state.phrases,
            state.words
        ) ?: return false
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
                val baseBounds = when {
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
                val minimum = marker.endingSentenceId?.let {
                    minimumSentenceEndTime(it)
                }
                val maximum = marker.startingSentenceId?.let {
                    maximumSentenceStartTime(it)
                }
                constrainBounds(baseBounds, minimum, maximum)
            }
            is WaveformMarkerSelection.PhraseBoundary -> {
                val phrase = persistedPhrases.firstOrNull {
                    it.id == marker.focusPhraseId
                } ?: return null
                val sentence = persistedSentences.firstOrNull {
                    it.id == phrase.sentenceId
                } ?: return null
                val phrases = PhraseTimeline.phrasesForSentence(
                    persistedPhrases,
                    sentence.id
                )
                val sentenceIndex = persistedSentences.indexOfFirst {
                    it.id == sentence.id
                }
                val outerMinimum = persistedSentences.getOrNull(sentenceIndex - 1)
                    ?.endTimeMs ?: 0L
                val outerMaximum = persistedSentences.getOrNull(sentenceIndex + 1)
                    ?.startTimeMs ?: _uiState.value.durationMs
                val baseBounds = when {
                    marker.isShared -> PhraseTimeline.sharedBoundaryBounds(
                        phrases = phrases,
                        endingPhraseId = requireNotNull(marker.endingPhraseId),
                        startingPhraseId = requireNotNull(marker.startingPhraseId),
                        minimumPhraseDurationMs =
                            SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS
                    )
                    marker.endingPhraseId != null -> PhraseTimeline.endBoundaryBounds(
                        phrases = phrases,
                        phraseId = marker.endingPhraseId,
                        outerMaximumTimeMs = outerMaximum,
                        minimumPhraseDurationMs =
                            SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS
                    )
                    else -> PhraseTimeline.startBoundaryBounds(
                        phrases = phrases,
                        phraseId = requireNotNull(marker.startingPhraseId),
                        outerMinimumTimeMs = outerMinimum,
                        minimumPhraseDurationMs =
                            SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS
                    )
                }
                val minimum = marker.endingPhraseId?.let { phraseId ->
                    minimumPhraseEndTime(phraseId)?.let { phraseMinimum ->
                        maxOf(
                            phraseMinimum,
                            if (phrases.lastOrNull()?.id == phraseId) {
                                sentence.startTimeMs +
                                    SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS
                            } else {
                                Long.MIN_VALUE
                            }
                        )
                    }
                }
                val maximum = marker.startingPhraseId?.let { phraseId ->
                    maximumPhraseStartTime(phraseId)?.let { phraseMaximum ->
                        minOf(
                            phraseMaximum,
                            if (phrases.firstOrNull()?.id == phraseId) {
                                sentence.endTimeMs -
                                    SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS
                            } else {
                                Long.MAX_VALUE
                            }
                        )
                    }
                }
                constrainBounds(baseBounds, minimum, maximum)
            }
            is WaveformMarkerSelection.WordBoundary -> {
                val wordId = marker.focusWordId
                val word = persistedWords.firstOrNull { it.id == wordId }
                    ?: return null
                val phrase = _uiState.value.phrases.firstOrNull {
                    it.id == word.phraseId
                } ?: return null
                val words = WordTimeline.wordsForPhrase(
                    persistedWords,
                    phrase.id
                )
                val sentence = persistedSentences.firstOrNull {
                    it.id == phrase.sentenceId
                } ?: return null
                val phrases = PhraseTimeline.phrasesForSentence(
                    persistedPhrases,
                    sentence.id
                )
                val phraseIndex = phrases.indexOfFirst { it.id == phrase.id }
                val sentenceIndex = persistedSentences.indexOfFirst {
                    it.id == sentence.id
                }
                val outerMinimum = phrases.getOrNull(phraseIndex - 1)?.endTimeMs
                    ?: persistedSentences.getOrNull(sentenceIndex - 1)?.endTimeMs
                    ?: 0L
                val outerMaximum = phrases.getOrNull(phraseIndex + 1)?.startTimeMs
                    ?: persistedSentences.getOrNull(sentenceIndex + 1)?.startTimeMs
                    ?: _uiState.value.durationMs
                val isFirstPhrase = phraseIndex == 0
                val isLastPhrase = phraseIndex == phrases.lastIndex
                when {
                    marker.isShared -> WordTimeline.sharedBoundaryBounds(
                        words = words,
                        endingWordId = requireNotNull(marker.endingWordId),
                        startingWordId = requireNotNull(marker.startingWordId),
                        minimumWordDurationMs =
                            SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS
                    )
                    marker.endingWordId != null -> WordTimeline.endBoundaryBounds(
                        words = words,
                        wordId = marker.endingWordId,
                        outerMaximumTimeMs = outerMaximum,
                        minimumWordDurationMs =
                            SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS,
                        parentMinimumEndTimeMs = maxOf(
                            phrase.startTimeMs +
                                SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS,
                            if (isLastPhrase) {
                                sentence.startTimeMs +
                                    SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS
                            } else {
                                Long.MIN_VALUE
                            }
                        )
                    )
                    else -> WordTimeline.startBoundaryBounds(
                        words = words,
                        wordId = requireNotNull(marker.startingWordId),
                        outerMinimumTimeMs = outerMinimum,
                        minimumWordDurationMs =
                            SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS,
                        parentMaximumStartTimeMs = minOf(
                            phrase.endTimeMs -
                                SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS,
                            if (isFirstPhrase) {
                                sentence.endTimeMs -
                                    SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS
                            } else {
                                Long.MAX_VALUE
                            }
                        )
                    )
                }
            }
        }
    }

    private fun minimumSentenceEndTime(sentenceId: Long): Long? {
        val sentence = persistedSentences.firstOrNull { it.id == sentenceId }
            ?: return null
        val phrases = PhraseTimeline.phrasesForSentence(persistedPhrases, sentence.id)
        val edgePhrase = phrases.lastOrNull()
        return listOfNotNull(
            sentence.startTimeMs + SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS,
            phrases.dropLast(1).maxOfOrNull { it.endTimeMs },
            edgePhrase?.let { minimumPhraseEndTime(it.id) }
        ).max()
    }

    private fun maximumSentenceStartTime(sentenceId: Long): Long? {
        val sentence = persistedSentences.firstOrNull { it.id == sentenceId }
            ?: return null
        val phrases = PhraseTimeline.phrasesForSentence(persistedPhrases, sentence.id)
        val edgePhrase = phrases.firstOrNull()
        return listOfNotNull(
            sentence.endTimeMs - SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS,
            phrases.drop(1).minOfOrNull { it.startTimeMs },
            edgePhrase?.let { maximumPhraseStartTime(it.id) }
        ).min()
    }

    private fun minimumPhraseEndTime(phraseId: Long): Long? {
        val phrase = persistedPhrases.firstOrNull { it.id == phraseId } ?: return null
        val words = WordTimeline.wordsForPhrase(persistedWords, phrase.id)
        val edgeWord = words.lastOrNull()
        return listOfNotNull(
            phrase.startTimeMs + SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS,
            words.dropLast(1).maxOfOrNull { it.endTimeMs },
            edgeWord?.let {
                it.startTimeMs + SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS
            }
        ).max()
    }

    private fun maximumPhraseStartTime(phraseId: Long): Long? {
        val phrase = persistedPhrases.firstOrNull { it.id == phraseId } ?: return null
        val words = WordTimeline.wordsForPhrase(persistedWords, phrase.id)
        val edgeWord = words.firstOrNull()
        return listOfNotNull(
            phrase.endTimeMs - SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS,
            words.drop(1).minOfOrNull { it.startTimeMs },
            edgeWord?.let {
                it.endTimeMs - SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS
            }
        ).min()
    }

    private fun constrainBounds(
        bounds: LongRange?,
        minimum: Long?,
        maximum: Long?
    ): LongRange? {
        bounds ?: return null
        val constrainedMinimum = maxOf(bounds.first, minimum ?: Long.MIN_VALUE)
        val constrainedMaximum = minOf(bounds.last, maximum ?: Long.MAX_VALUE)
        return if (constrainedMinimum > constrainedMaximum) {
            null
        } else {
            constrainedMinimum..constrainedMaximum
        }
    }

    private fun markerTime(
        marker: WaveformMarkerSelection,
        sentences: List<Sentence>,
        phrases: List<Phrase>,
        words: List<AudioWord>
    ): Long? = when (marker) {
        WaveformMarkerSelection.PlaybackCursor -> _uiState.value.currentPositionMs
        is WaveformMarkerSelection.SentenceBoundary -> {
            SentenceBoundaryMarkers.timeMs(marker, sentences)
        }
        is WaveformMarkerSelection.WordBoundary -> {
            WordBoundaryMarkers.timeMs(marker, words)
        }
        is WaveformMarkerSelection.PhraseBoundary -> {
            PhraseBoundaryMarkers.timeMs(marker, phrases)
        }
    }

    private fun validateMarkerSelection(
        marker: WaveformMarkerSelection?,
        sentences: List<Sentence>,
        phrases: List<Phrase>,
        words: List<AudioWord>
    ): WaveformMarkerSelection? = when (marker) {
        is WaveformMarkerSelection.SentenceBoundary -> {
            SentenceBoundaryMarkers.normalize(marker, sentences)
        }
        is WaveformMarkerSelection.WordBoundary -> {
            val word = words.firstOrNull { it.id == marker.focusWordId }
                ?: return null
            WordBoundaryMarkers.normalize(
                marker,
                WordTimeline.wordsForPhrase(words, word.phraseId)
            )
        }
        is WaveformMarkerSelection.PhraseBoundary -> {
            val phrase = phrases.firstOrNull { it.id == marker.focusPhraseId }
                ?: return null
            PhraseBoundaryMarkers.normalize(
                marker,
                PhraseTimeline.phrasesForSentence(phrases, phrase.sentenceId)
            )
        }
        else -> marker
    }

    private fun selectedMarkerTime(
        marker: WaveformMarkerSelection?,
        sentences: List<Sentence>,
        phrases: List<Phrase>,
        words: List<AudioWord>
    ): Long? = when (marker) {
        is WaveformMarkerSelection.SentenceBoundary -> {
            SentenceBoundaryMarkers.timeMs(marker, sentences)
        }
        is WaveformMarkerSelection.WordBoundary -> {
            WordBoundaryMarkers.timeMs(marker, words)
        }
        is WaveformMarkerSelection.PhraseBoundary -> {
            PhraseBoundaryMarkers.timeMs(marker, phrases)
        }
        else -> null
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
        if (state.practiceLevel == PracticeLevel.Word) {
            return deriveWordState(state)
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
            isWaveformBoundarySeparationArmed =
                state.isWaveformBoundarySeparationArmed &&
                    (state.selectedWaveformMarker as?
                        WaveformMarkerSelection.SentenceBoundary)?.isShared == true,
            activePhraseId = null,
            activeWordId = null,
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
            activeWordId = null,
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
            isWaveformBoundarySeparationArmed =
                state.isWaveformBoundarySeparationArmed &&
                    (state.selectedWaveformMarker as?
                        WaveformMarkerSelection.PhraseBoundary)?.isShared == true,
            canNavigatePreviousParent = parentIndex > 0,
            canNavigateNextParent = parentIndex >= 0 && parentIndex < state.sentences.lastIndex
        )
    }

    private fun deriveWordState(state: PracticeUiState): PracticeUiState {
        val parentSentenceId = focusedSentenceId?.takeIf { focusedId ->
            state.sentences.any { it.id == focusedId }
        } ?: state.activeSentenceId?.takeIf { activeId ->
            state.sentences.any { it.id == activeId }
        } ?: SentenceTimeline.sentenceAt(state.sentences, state.currentPositionMs)?.id
        val phrases = parentSentenceId?.let { sentenceId ->
            PhraseTimeline.phrasesForSentence(state.phrases, sentenceId)
        }.orEmpty()
        val activePhrase = focusedPhraseId?.let { focusedId ->
            phrases.firstOrNull { it.id == focusedId }
        } ?: state.activePhraseId?.let { activeId ->
            phrases.firstOrNull { it.id == activeId }
        } ?: PhraseTimeline.phraseAt(phrases, state.currentPositionMs)
            ?: phrases.firstOrNull()
        val phraseIndex = phrases.indexOfFirst { it.id == activePhrase?.id }
        val words = activePhrase?.let { phrase ->
            WordTimeline.wordsForPhrase(state.words, phrase.id)
        }.orEmpty()
        val activeWord = focusedWordId?.let { focusedId ->
            words.firstOrNull { it.id == focusedId }
        } ?: state.activeWordId?.let { activeId ->
            words.firstOrNull { it.id == activeId }
        } ?: WordTimeline.wordAt(words, state.currentPositionMs)
            ?: words.firstOrNull()
        val effectivePosition = effectiveCursorPosition(state)
        val previousPlaybackTarget = WordTimeline.previousPlaybackTarget(
            words = words,
            activeWordId = activeWord?.id,
            positionMs = effectivePosition
        )
        val nextPlaybackTarget = WordTimeline.nextPlaybackTarget(
            words = words,
            activeWordId = activeWord?.id,
            positionMs = effectivePosition
        )
        return state.copy(
            activeSentenceId = parentSentenceId,
            activePhraseId = activePhrase?.id,
            activeWordId = activeWord?.id,
            canNavigatePrevious = state.isPrepared &&
                !state.isTimelineMutationPending &&
                WordTimeline.previousBoundaryTime(words, effectivePosition) != null,
            canNavigateNext = state.isPrepared &&
                !state.isTimelineMutationPending &&
                WordTimeline.nextBoundaryTime(words, effectivePosition) != null,
            canPlayPrevious = state.isPrepared &&
                !state.isTimelineMutationPending &&
                previousPlaybackTarget != null,
            canPlayNext = state.isPrepared &&
                !state.isTimelineMutationPending &&
                nextPlaybackTarget != null,
            isWaveformBoundarySeparationArmed =
                state.isWaveformBoundarySeparationArmed &&
                    (state.selectedWaveformMarker as?
                        WaveformMarkerSelection.WordBoundary)?.isShared == true,
            canNavigatePreviousParent = phraseIndex > 0,
            canNavigateNextParent = phraseIndex >= 0 && phraseIndex < phrases.lastIndex
        )
    }

    private fun effectiveCursorPosition(state: PracticeUiState): Long {
        selectedMarkerTime(
            state.selectedWaveformMarker,
            state.sentences,
            state.phrases,
            state.words
        )?.let { return it }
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
        focusedWordId = null
        waveformRegionSelectionId = null
        cursorBoundaryTimeMs = null
        pendingPlaybackReset = null
        pendingPhraseBoundaryReset = null
        pendingPhraseSplitReset = null
        pendingWordBoundaryReset = null
        playAfterTimelineMutation = false
        audioPlayer.setTimelineMutationPending(false)
        markerDragWasClamped = false
        persistedSentences = emptyList()
        persistedPhrases = emptyList()
        persistedWords = emptyList()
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

internal fun shouldFollowPlayerSentenceFocus(
    isPlaying: Boolean,
    isUserSeeking: Boolean,
    cursorBoundaryTimeMs: Long?,
    waveformRegionSelectionId: Long?,
    selectedMarker: WaveformMarkerSelection?
): Boolean {
    if (isPlaying) return true
    if (
        isUserSeeking ||
        cursorBoundaryTimeMs != null ||
        waveformRegionSelectionId != null
    ) {
        return false
    }
    return selectedMarker !is WaveformMarkerSelection.SentenceBoundary &&
        selectedMarker !is WaveformMarkerSelection.PhraseBoundary &&
        selectedMarker !is WaveformMarkerSelection.WordBoundary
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
