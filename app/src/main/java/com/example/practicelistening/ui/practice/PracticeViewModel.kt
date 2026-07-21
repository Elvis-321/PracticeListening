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
import com.example.practicelistening.media.MediaPlayerAudioController
import com.example.practicelistening.media.WaveformExtractor
import com.example.practicelistening.media.WaveformFileStore
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PracticeViewModel(
    application: Application,
    private val repository: PracticeRepository,
    private val audioPlayer: AudioPlayerController = MediaPlayerAudioController(application)
) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(PracticeUiState())
    val uiState: StateFlow<PracticeUiState> = _uiState.asStateFlow()

    private var practiceJob: Job? = null
    private var waveformJob: Job? = null
    private var selectedContentId: Long? = null
    private var focusedSentenceId: Long? = null
    private var navigationButton: NavigationButton? = null
    private var isUserSeeking = false
    private var resumeAfterUserSeek = false

    init {
        observePlayer()
    }

    fun selectContent(content: ListeningContentEntity) {
        val contentChanged = selectedContentId != content.id
        val mediaChanged = _uiState.value.content?.mediaUri != content.mediaUri
        selectedContentId = content.id

        if (contentChanged) {
            focusedSentenceId = null
            navigationButton = null
            isUserSeeking = false
            resumeAfterUserSeek = false
            _uiState.value = PracticeUiState(content = content)
            observePractice(content.id)
        } else {
            _uiState.update { state -> state.copy(content = content) }
        }

        if (contentChanged || mediaChanged) {
            audioPlayer.load(content.mediaUri)
            loadWaveform(content)
        }
    }

    fun onAction(action: PracticeAction) {
        when (action) {
            PracticeAction.PlayPause -> togglePlayback()
            PracticeAction.Pause -> pausePlayback()
            PracticeAction.PreviousSentence -> navigateSentence(
                offset = -1,
                source = NavigationButton.Previous
            )
            PracticeAction.NextSentence -> navigateSentence(
                offset = 1,
                source = NavigationButton.Next
            )
            is PracticeAction.PlaySentence -> playSentence(action.sentenceId, source = null)
            is PracticeAction.SeekPreview -> previewSeek(action.positionMs)
            PracticeAction.CommitSeek -> commitSeek()
            PracticeAction.SplitCurrentSentence -> splitCurrentSentence()
            is PracticeAction.ChangeWaveformZoom -> changeWaveformZoom(
                action.windowDurationMs
            )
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
                _uiState.update { state ->
                    deriveState(
                        state.copy(
                            content = practice.content,
                            sentences = practice.sentences
                        )
                    )
                }
            }
        }
    }

    private fun observePlayer() {
        viewModelScope.launch {
            audioPlayer.state.collectLatest { playerState ->
                _uiState.update { currentState ->
                    val position = if (isUserSeeking) {
                        currentState.currentPositionMs
                    } else {
                        playerState.currentPositionMs
                    }
                    val navigationIsActive = playerState.isPlaying || playerState.isSeeking
                    if (!navigationIsActive) navigationButton = null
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
                            activeNavigationButton = navigationButton,
                            waveformWindowStartMs = windowStart,
                            errorMessage = playerState.errorMessage
                        )
                    )
                }
            }
        }
    }

    private fun togglePlayback() {
        val state = _uiState.value
        if (!state.isPrepared) return

        if (state.isPlaying || state.isSeeking) {
            audioPlayer.pause()
            navigationButton = null
        } else {
            focusedSentenceId = null
            navigationButton = null
            audioPlayer.play()
        }
    }

    private fun pausePlayback() {
        if (_uiState.value.isPlaying || _uiState.value.isSeeking) {
            audioPlayer.pause()
        }
        navigationButton = null
    }

    private fun navigateSentence(offset: Int, source: NavigationButton) {
        val state = _uiState.value
        if (!state.isPrepared) return

        if (state.activeNavigationButton == source && (state.isPlaying || state.isSeeking)) {
            audioPlayer.pause()
            navigationButton = null
            return
        }

        val pivotIndex = sentencePivotIndex(state)
        playSentenceAt(pivotIndex + offset, source)
    }

    private fun playSentence(sentenceId: Long, source: NavigationButton?) {
        val index = _uiState.value.sentences.indexOfFirst { it.id == sentenceId }
        playSentenceAt(index, source)
    }

    private fun playSentenceAt(index: Int, source: NavigationButton?) {
        val state = _uiState.value
        val sentence = state.sentences.getOrNull(index) ?: return
        focusedSentenceId = sentence.id
        navigationButton = source
        isUserSeeking = false
        resumeAfterUserSeek = false
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = sentence.startTimeMs,
                    activeSentenceId = sentence.id,
                    activeNavigationButton = source,
                    waveformWindowStartMs = centeredWindowStart(
                        positionMs = sentence.startTimeMs,
                        windowDurationMs = currentState.waveformWindowMs,
                        durationMs = currentState.durationMs
                    )
                )
            )
        }
        audioPlayer.playRange(sentence.startTimeMs, sentence.endTimeMs)
    }

    private fun previewSeek(positionMs: Long) {
        val state = _uiState.value
        if (!state.isPrepared) return
        if (!isUserSeeking) {
            resumeAfterUserSeek = state.isPlaying
            audioPlayer.pause()
            isUserSeeking = true
            focusedSentenceId = null
            navigationButton = null
        }
        val target = positionMs.coerceIn(0L, state.durationMs)
        _uiState.update { currentState ->
            deriveState(
                currentState.copy(
                    currentPositionMs = target,
                    isSeeking = true,
                    activeNavigationButton = null,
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
        return state.copy(
            activeSentenceId = activeId,
            canGoPrevious = state.isPrepared && pivotIndex > 0,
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
        practiceJob?.cancel()
        practiceJob = null
        waveformJob?.cancel()
        waveformJob = null
        selectedContentId = null
        focusedSentenceId = null
        navigationButton = null
        audioPlayer.release()
        _uiState.value = PracticeUiState()
    }

    override fun onCleared() {
        audioPlayer.release()
        super.onCleared()
    }

    companion object {
        private const val MIN_WAVEFORM_WINDOW_MS = 500L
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
