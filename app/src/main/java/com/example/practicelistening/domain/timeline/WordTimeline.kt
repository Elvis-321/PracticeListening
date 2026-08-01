package com.example.practicelistening.domain.timeline

import com.example.practicelistening.domain.model.AudioWord

object WordTimeline {
    fun wordsForPhrase(words: List<AudioWord>, phraseId: Long): List<AudioWord> {
        return words.filter { it.phraseId == phraseId }.sortedWith(WORD_ORDER)
    }

    fun wordAt(words: List<AudioWord>, positionMs: Long): AudioWord? {
        return words.firstOrNull { word ->
            positionMs >= word.startTimeMs && positionMs < word.endTimeMs
        } ?: words.lastOrNull()?.takeIf { positionMs == it.endTimeMs }
    }

    fun previousPlaybackTarget(
        words: List<AudioWord>,
        activeWordId: Long?,
        positionMs: Long
    ): AudioWord? {
        val pivotIndex = pivotIndex(words, activeWordId, positionMs)
        if (pivotIndex < 0) return words.lastOrNull { it.startTimeMs < positionMs }
        val word = words[pivotIndex]
        val elapsedMs = (positionMs - word.startTimeMs).coerceAtLeast(0L)
        val restartThresholdMs = SentenceTimingPolicy.previousRestartThresholdMs(
            word.endTimeMs - word.startTimeMs
        )
        return words.getOrNull(
            if (elapsedMs < restartThresholdMs) pivotIndex - 1 else pivotIndex
        )
    }

    fun nextPlaybackTarget(
        words: List<AudioWord>,
        activeWordId: Long?,
        positionMs: Long
    ): AudioWord? {
        val pivotIndex = pivotIndex(words, activeWordId, positionMs)
        return if (pivotIndex >= 0) {
            words.getOrNull(pivotIndex + 1)
        } else {
            words.firstOrNull { it.startTimeMs > positionMs }
        }
    }

    fun previousBoundaryTime(words: List<AudioWord>, positionMs: Long): Long? {
        return boundaryTimes(words).lastOrNull { it < positionMs }
    }

    fun nextBoundaryTime(words: List<AudioWord>, positionMs: Long): Long? {
        return boundaryTimes(words).firstOrNull { it > positionMs }
    }

    fun sharedBoundaryBounds(
        words: List<AudioWord>,
        endingWordId: Long,
        startingWordId: Long,
        minimumWordDurationMs: Long
    ): LongRange? {
        val leftIndex = words.indexOfFirst { it.id == endingWordId }
        if (leftIndex < 0) return null
        val left = words[leftIndex]
        val right = words.getOrNull(leftIndex + 1)
            ?.takeIf { it.id == startingWordId }
            ?: return null
        val minimum = left.startTimeMs + minimumWordDurationMs
        val maximum = right.endTimeMs - minimumWordDurationMs
        return if (minimum > maximum) null else minimum..maximum
    }

    fun startBoundaryBounds(
        words: List<AudioWord>,
        wordId: Long,
        outerMinimumTimeMs: Long,
        minimumWordDurationMs: Long,
        parentMaximumStartTimeMs: Long = Long.MAX_VALUE
    ): LongRange? {
        val index = words.indexOfFirst { it.id == wordId }
        if (index < 0) return null
        val word = words[index]
        val minimum = words.getOrNull(index - 1)?.endTimeMs ?: outerMinimumTimeMs
        val maximum = minOf(
            word.endTimeMs - minimumWordDurationMs,
            parentMaximumStartTimeMs
        )
        return if (minimum > maximum) null else minimum..maximum
    }

    fun endBoundaryBounds(
        words: List<AudioWord>,
        wordId: Long,
        outerMaximumTimeMs: Long,
        minimumWordDurationMs: Long,
        parentMinimumEndTimeMs: Long = Long.MIN_VALUE
    ): LongRange? {
        val index = words.indexOfFirst { it.id == wordId }
        if (index < 0) return null
        val word = words[index]
        val minimum = maxOf(
            word.startTimeMs + minimumWordDurationMs,
            parentMinimumEndTimeMs
        )
        val maximum = words.getOrNull(index + 1)?.startTimeMs
            ?: outerMaximumTimeMs
        return if (minimum > maximum) null else minimum..maximum
    }

    private fun pivotIndex(
        words: List<AudioWord>,
        activeWordId: Long?,
        positionMs: Long
    ): Int {
        val activeIndex = words.indexOfFirst { it.id == activeWordId }
        if (activeIndex >= 0) return activeIndex
        val wordAtPosition = wordAt(words, positionMs)
        return words.indexOfFirst { it.id == wordAtPosition?.id }
    }

    private fun boundaryTimes(words: List<AudioWord>): List<Long> = words
        .flatMap { listOf(it.startTimeMs, it.endTimeMs) }
        .distinct()
        .sorted()

    private val WORD_ORDER = compareBy<AudioWord> { it.position }
        .thenBy { it.startTimeMs }
        .thenBy { it.endTimeMs }
        .thenBy { it.id }
}
