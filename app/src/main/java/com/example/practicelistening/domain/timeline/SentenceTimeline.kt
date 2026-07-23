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

    fun previousPlaybackTargetIndex(
        pivotIndex: Int,
        currentSentence: Sentence,
        effectivePositionMs: Long,
        restartThresholdMs: Long
    ): Int {
        val elapsedMs = (effectivePositionMs - currentSentence.startTimeMs)
            .coerceAtLeast(0L)
        return if (elapsedMs < restartThresholdMs) pivotIndex - 1 else pivotIndex
    }

    fun previousBoundaryTime(
        sentences: List<Sentence>,
        positionMs: Long
    ): Long? = boundaryTimes(sentences).lastOrNull { it < positionMs }

    fun nextBoundaryTime(
        sentences: List<Sentence>,
        positionMs: Long
    ): Long? = boundaryTimes(sentences).firstOrNull { it > positionMs }

    private fun boundaryTimes(sentences: List<Sentence>): List<Long> {
        return sentences
            .flatMap { sentence ->
                listOf(sentence.startTimeMs, sentence.endTimeMs)
            }
            .distinct()
            .sorted()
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
