package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.Phrase
import com.example.practicelistening.domain.timeline.PhraseTimeline

internal data class PhraseSplitResetTarget(
    val leftPhraseId: Long,
    val splitTimeMs: Long,
    val originalEndTimeMs: Long
) {
    fun resolve(phrases: List<Phrase>): Phrase? {
        val left = phrases.firstOrNull { it.id == leftPhraseId } ?: return null
        val sentencePhrases = PhraseTimeline.phrasesForSentence(
            phrases,
            left.sentenceId
        )
        val leftIndex = sentencePhrases.indexOfFirst { it.id == left.id }
        if (leftIndex !in 0 until sentencePhrases.lastIndex) return null
        val right = sentencePhrases[leftIndex + 1]
        return right.takeIf {
            left.endTimeMs == splitTimeMs &&
                it.startTimeMs == splitTimeMs &&
                it.endTimeMs == originalEndTimeMs
        }
    }
}
