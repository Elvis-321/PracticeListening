package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.Phrase
import com.example.practicelistening.domain.model.Sentence

internal data class PhraseBoundaryResetTarget(
    val endingPhraseId: Long?,
    val startingPhraseId: Long?,
    val boundaryTimeMs: Long,
    val expectedSentenceStartId: Long? = null,
    val expectedSentenceEndId: Long? = null
) {
    fun resolve(phrases: List<Phrase>, sentences: List<Sentence>): Phrase? {
        if (endingPhraseId == null && startingPhraseId == null) return null
        val endingPhrase = endingPhraseId?.let { phraseId ->
            phrases.firstOrNull { it.id == phraseId }
                ?.takeIf { it.endTimeMs == boundaryTimeMs }
                ?: return null
        }
        val startingPhrase = startingPhraseId?.let { phraseId ->
            phrases.firstOrNull { it.id == phraseId }
                ?.takeIf { it.startTimeMs == boundaryTimeMs }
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
        return startingPhrase ?: endingPhrase
    }

    fun selection(): WaveformMarkerSelection.PhraseBoundary {
        return WaveformMarkerSelection.PhraseBoundary(
            endingPhraseId = endingPhraseId,
            startingPhraseId = startingPhraseId
        )
    }
}
