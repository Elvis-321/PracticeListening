package com.example.practicelistening.domain.timeline

import com.example.practicelistening.domain.model.Sentence

object SentenceTimeline {
    fun sentenceAt(sentences: List<Sentence>, positionMs: Long): Sentence? {
        return sentences.firstOrNull { sentence ->
            positionMs >= sentence.startTimeMs && positionMs < sentence.endTimeMs
        } ?: sentences.lastOrNull()?.takeIf { positionMs == it.endTimeMs }
    }

    fun pivotIndex(
        sentences: List<Sentence>,
        activeSentenceId: Long?,
        positionMs: Long,
        durationMs: Long
    ): Int {
        val activeIndex = sentences.indexOfFirst { it.id == activeSentenceId }
        if (activeIndex >= 0) return activeIndex
        return if (positionMs >= durationMs && sentences.isNotEmpty()) {
            sentences.lastIndex
        } else {
            -1
        }
    }

    fun previousTargetIndex(
        pivotIndex: Int,
        currentSentence: Sentence,
        effectivePositionMs: Long,
        anchoredAtStart: Boolean
    ): Int {
        val isAtCurrentStart = anchoredAtStart ||
            effectivePositionMs <= currentSentence.startTimeMs
        return if (isAtCurrentStart) pivotIndex - 1 else pivotIndex
    }

    fun boundaryBounds(
        sentences: List<Sentence>,
        leftSentenceId: Long,
        rightSentenceId: Long,
        minimumSentenceDurationMs: Long
    ): LongRange? {
        val leftIndex = sentences.indexOfFirst { it.id == leftSentenceId }
        if (leftIndex < 0) return null
        val left = sentences[leftIndex]
        val right = sentences.getOrNull(leftIndex + 1)
            ?.takeIf { it.id == rightSentenceId }
            ?: return null
        val minimum = left.startTimeMs + minimumSentenceDurationMs
        val maximum = right.endTimeMs - minimumSentenceDurationMs
        return if (minimum > maximum) null else minimum..maximum
    }
}
