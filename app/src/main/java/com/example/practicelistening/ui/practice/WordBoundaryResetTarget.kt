package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.AudioWord
import com.example.practicelistening.domain.model.Phrase
import com.example.practicelistening.domain.model.Sentence

internal data class WordBoundaryResetTarget(
    val endingWordId: Long?,
    val startingWordId: Long?,
    val boundaryTimeMs: Long,
    val expectedPhraseStartId: Long? = null,
    val expectedPhraseEndId: Long? = null,
    val expectedSentenceStartId: Long? = null,
    val expectedSentenceEndId: Long? = null
) {
    fun resolve(
        words: List<AudioWord>,
        phrases: List<Phrase> = emptyList(),
        sentences: List<Sentence> = emptyList()
    ): AudioWord? {
        if (endingWordId == null && startingWordId == null) return null
        val endingWord = endingWordId?.let { wordId ->
            words.firstOrNull { it.id == wordId }
                ?.takeIf { it.endTimeMs == boundaryTimeMs }
                ?: return null
        }
        val startingWord = startingWordId?.let { wordId ->
            words.firstOrNull { it.id == wordId }
                ?.takeIf { it.startTimeMs == boundaryTimeMs }
                ?: return null
        }
        expectedPhraseStartId?.let { phraseId ->
            phrases.firstOrNull { it.id == phraseId }
                ?.takeIf { it.startTimeMs == boundaryTimeMs }
                ?: return null
        }
        expectedPhraseEndId?.let { phraseId ->
            phrases.firstOrNull { it.id == phraseId }
                ?.takeIf { it.endTimeMs == boundaryTimeMs }
                ?: return null
        }
        expectedSentenceStartId?.let { sentenceId ->
            sentences.firstOrNull { it.id == sentenceId }
                ?.takeIf { it.startTimeMs == boundaryTimeMs }
                ?: return null
        }
        expectedSentenceEndId?.let { sentenceId ->
            sentences.firstOrNull { it.id == sentenceId }
                ?.takeIf { it.endTimeMs == boundaryTimeMs }
                ?: return null
        }
        return startingWord ?: endingWord
    }

    fun selection(): WaveformMarkerSelection.WordBoundary {
        return WaveformMarkerSelection.WordBoundary(
            endingWordId = endingWordId,
            startingWordId = startingWordId
        )
    }
}
