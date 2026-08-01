package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.ListeningContent
import com.example.practicelistening.domain.model.AudioWord
import com.example.practicelistening.domain.model.Phrase
import com.example.practicelistening.domain.model.Sentence
import com.example.practicelistening.domain.timeline.PhraseTimeline
import com.example.practicelistening.domain.timeline.WordTimeline

data class PracticeUiState(
    val content: ListeningContent? = null,
    val sentences: List<Sentence> = emptyList(),
    val phrases: List<Phrase> = emptyList(),
    val words: List<AudioWord> = emptyList(),
    val practiceLevel: PracticeLevel = PracticeLevel.Sentence,
    val sentenceFilter: SentenceFilter = SentenceFilter.All,
    val practiceMode: PracticeMode = PracticeMode.Mixed,
    val currentPositionMs: Long = 0L,
    val waveformCursorPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val activeSentenceId: Long? = null,
    val activePhraseId: Long? = null,
    val activeWordId: Long? = null,
    val isPlaying: Boolean = false,
    val isPlaybackRequested: Boolean = false,
    val isPrepared: Boolean = false,
    val isSeeking: Boolean = false,
    val canNavigatePrevious: Boolean = false,
    val canNavigateNext: Boolean = false,
    val canPlayPrevious: Boolean = false,
    val canPlayNext: Boolean = false,
    val canNavigatePreviousParent: Boolean = false,
    val canNavigateNextParent: Boolean = false,
    val waveformAmplitudes: List<Float> = emptyList(),
    val waveformProcessedUntilMs: Long = 0L,
    val waveformWindowMs: Long = DEFAULT_WAVEFORM_WINDOW_MS,
    val waveformWindowStartMs: Long = 0L,
    val selectedWaveformMarker: WaveformMarkerSelection? = null,
    val isDraggingWaveformMarker: Boolean = false,
    val isWaveformBoundarySeparationArmed: Boolean = false,
    val isTimelineMutationPending: Boolean = false,
    val errorMessage: String? = null,
    val userMessage: String? = null
) {
    val visibleSentences: List<Sentence>
        get() = sentenceFilter.apply(sentences)

    val activeSentencePhrases: List<Phrase>
        get() = activeSentenceId?.let { sentenceId ->
            PhraseTimeline.phrasesForSentence(phrases, sentenceId)
        }.orEmpty()

    val activePhraseWords: List<AudioWord>
        get() = activePhraseId?.let { phraseId ->
            WordTimeline.wordsForPhrase(words, phraseId)
        }.orEmpty()

    val canPlayCurrentSentence: Boolean
        get() = isPrepared &&
            !isTimelineMutationPending &&
            when (practiceLevel) {
                PracticeLevel.Sentence -> activeSentenceId != null &&
                    visibleSentences.any { it.id == activeSentenceId }
                PracticeLevel.Phrase -> activePhraseId != null &&
                    activeSentencePhrases.any { it.id == activePhraseId }
                PracticeLevel.Word -> activeWordId != null &&
                    activePhraseWords.any { it.id == activeWordId }
            }
}

enum class PracticeLevel(
    val number: Int,
    val subscript: String,
    val isImplemented: Boolean
) {
    Sentence(number = 1, subscript = "₁", isImplemented = true),
    Phrase(number = 2, subscript = "₂", isImplemented = true),
    Word(number = 3, subscript = "₃", isImplemented = true)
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
        val endingSentenceId: Long? = null,
        val startingSentenceId: Long? = null
    ) : WaveformMarkerSelection {
        init {
            require(endingSentenceId != null || startingSentenceId != null) {
                "A sentence boundary must contain at least one role"
            }
        }

        val isShared: Boolean
            get() = endingSentenceId != null && startingSentenceId != null

        val focusSentenceId: Long
            get() = startingSentenceId ?: requireNotNull(endingSentenceId)
    }

    data class WordBoundary(
        val endingWordId: Long? = null,
        val startingWordId: Long? = null
    ) : WaveformMarkerSelection {
        init {
            require(endingWordId != null || startingWordId != null) {
                "A word boundary must contain at least one role"
            }
        }

        val isShared: Boolean
            get() = endingWordId != null && startingWordId != null

        val focusWordId: Long
            get() = startingWordId ?: requireNotNull(endingWordId)
    }

    data class PhraseBoundary(
        val endingPhraseId: Long? = null,
        val startingPhraseId: Long? = null
    ) : WaveformMarkerSelection {
        init {
            require(endingPhraseId != null || startingPhraseId != null) {
                "A phrase boundary must contain at least one role"
            }
        }

        val isShared: Boolean
            get() = endingPhraseId != null && startingPhraseId != null

        val focusPhraseId: Long
            get() = startingPhraseId ?: requireNotNull(endingPhraseId)
    }
}

const val DEFAULT_WAVEFORM_WINDOW_MS = 10_000L
