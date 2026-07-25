package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.ListeningContent
import com.example.practicelistening.domain.model.Sentence

data class PracticeUiState(
    val content: ListeningContent? = null,
    val sentences: List<Sentence> = emptyList(),
    val sentenceFilter: SentenceFilter = SentenceFilter.All,
    val practiceMode: PracticeMode = PracticeMode.Mixed,
    val currentPositionMs: Long = 0L,
    val waveformCursorPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val activeSentenceId: Long? = null,
    val isPlaying: Boolean = false,
    val isPlaybackRequested: Boolean = false,
    val isPrepared: Boolean = false,
    val isSeeking: Boolean = false,
    val canNavigatePrevious: Boolean = false,
    val canNavigateNext: Boolean = false,
    val canPlayPrevious: Boolean = false,
    val canPlayNext: Boolean = false,
    val waveformAmplitudes: List<Float> = emptyList(),
    val waveformProcessedUntilMs: Long = 0L,
    val waveformWindowMs: Long = DEFAULT_WAVEFORM_WINDOW_MS,
    val waveformWindowStartMs: Long = 0L,
    val selectedWaveformMarker: WaveformMarkerSelection? = null,
    val isDraggingWaveformMarker: Boolean = false,
    val isTimelineMutationPending: Boolean = false,
    val errorMessage: String? = null,
    val userMessage: String? = null
) {
    val visibleSentences: List<Sentence>
        get() = sentenceFilter.apply(sentences)

    val canPlayCurrentSentence: Boolean
        get() = isPrepared &&
            !isTimelineMutationPending &&
            activeSentenceId != null &&
            visibleSentences.any { it.id == activeSentenceId }
}

enum class PracticeMode {
    Mixed,
    Edit,
    Practice
}

enum class SentenceFilter {
    All,
    Highlighted,
    NotHighlighted;

    fun apply(sentences: List<Sentence>): List<Sentence> = when (this) {
        All -> sentences
        Highlighted -> sentences.filter { it.isHighlighted }
        NotHighlighted -> sentences.filterNot { it.isHighlighted }
    }

    fun includes(sentence: Sentence): Boolean = when (this) {
        All -> true
        Highlighted -> sentence.isHighlighted
        NotHighlighted -> !sentence.isHighlighted
    }

    fun firstMatchAfter(
        sentences: List<Sentence>,
        currentSentence: Sentence
    ): Sentence? {
        val currentIndex = sentences.indexOfFirst {
            it.id == currentSentence.id
        }
        if (currentIndex < 0) return null
        return sentences
            .subList(currentIndex + 1, sentences.size)
            .firstOrNull { includes(it) }
    }
}

sealed interface WaveformMarkerSelection {
    data object PlaybackCursor : WaveformMarkerSelection

    data class SentenceBoundary(
        val leftSentenceId: Long,
        val rightSentenceId: Long
    ) : WaveformMarkerSelection
}

const val DEFAULT_WAVEFORM_WINDOW_MS = 10_000L
