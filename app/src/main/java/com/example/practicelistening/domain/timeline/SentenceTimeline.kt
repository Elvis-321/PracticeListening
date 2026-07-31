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
        effectivePositionMs: Long
    ): Int {
        val elapsedMs = (effectivePositionMs - currentSentence.startTimeMs)
            .coerceAtLeast(0L)
        val restartThresholdMs = SentenceTimingPolicy.previousRestartThresholdMs(
            currentSentence.endTimeMs - currentSentence.startTimeMs
        )
        return if (elapsedMs < restartThresholdMs) pivotIndex - 1 else pivotIndex
    }

    fun previousPlaybackTarget(
        visibleSentences: List<Sentence>,
        activeSentenceId: Long?,
        effectivePositionMs: Long
    ): Sentence? {
        val pivotIndex = visiblePivotIndex(
            visibleSentences = visibleSentences,
            activeSentenceId = activeSentenceId,
            positionMs = effectivePositionMs
        )
        if (pivotIndex >= 0) {
            val currentSentence = visibleSentences[pivotIndex]
            val targetIndex = previousPlaybackTargetIndex(
                pivotIndex = pivotIndex,
                currentSentence = currentSentence,
                effectivePositionMs = effectivePositionMs
            )
            return visibleSentences.getOrNull(targetIndex)
        }
        return visibleSentences.lastOrNull {
            it.startTimeMs < effectivePositionMs
        }
    }

    fun nextPlaybackTarget(
        visibleSentences: List<Sentence>,
        activeSentenceId: Long?,
        effectivePositionMs: Long
    ): Sentence? {
        val pivotIndex = visiblePivotIndex(
            visibleSentences = visibleSentences,
            activeSentenceId = activeSentenceId,
            positionMs = effectivePositionMs
        )
        if (pivotIndex >= 0) {
            return visibleSentences.getOrNull(pivotIndex + 1)
        }
        return visibleSentences.firstOrNull {
            it.startTimeMs > effectivePositionMs
        }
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

    private fun visiblePivotIndex(
        visibleSentences: List<Sentence>,
        activeSentenceId: Long?,
        positionMs: Long
    ): Int {
        val activeIndex = visibleSentences.indexOfFirst {
            it.id == activeSentenceId
        }
        if (activeIndex >= 0) return activeIndex
        val sentenceAtPosition = sentenceAt(visibleSentences, positionMs)
        return visibleSentences.indexOfFirst {
            it.id == sentenceAtPosition?.id
        }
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

    fun startBoundaryBounds(
        sentences: List<Sentence>,
        sentenceId: Long,
        minimumSentenceDurationMs: Long
    ): LongRange? {
        val index = sentences.indexOfFirst { it.id == sentenceId }
        if (index < 0) return null
        val sentence = sentences[index]
        val minimum = sentences.getOrNull(index - 1)?.endTimeMs ?: 0L
        val maximum = sentence.endTimeMs - minimumSentenceDurationMs
        return if (minimum > maximum) null else minimum..maximum
    }

    fun endBoundaryBounds(
        sentences: List<Sentence>,
        sentenceId: Long,
        timelineDurationMs: Long,
        minimumSentenceDurationMs: Long
    ): LongRange? {
        val index = sentences.indexOfFirst { it.id == sentenceId }
        if (index < 0) return null
        val sentence = sentences[index]
        val minimum = sentence.startTimeMs + minimumSentenceDurationMs
        val maximum = sentences.getOrNull(index + 1)?.startTimeMs
            ?: timelineDurationMs
        return if (minimum > maximum) null else minimum..maximum
    }
}
