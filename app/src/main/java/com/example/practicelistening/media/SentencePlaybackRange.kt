package com.example.practicelistening.media

import com.example.practicelistening.domain.timeline.SentenceTimingPolicy

internal data class SentencePlaybackRange(
    val sentenceId: Long,
    val startTimeMs: Long,
    val endTimeMs: Long
) {
    val durationMs: Long
        get() = endTimeMs - startTimeMs

    fun contains(positionMs: Long): Boolean {
        return positionMs >= startTimeMs && positionMs < endTimeMs
    }
}

internal data class ActivePlaybackConfiguration(
    val range: SentencePlaybackRange,
    val repeatEnabled: Boolean,
    val repeatDelayMs: Long
)

internal object SentencePlaybackTimeline {
    fun normalize(ranges: List<SentencePlaybackRange>): List<SentencePlaybackRange> {
        return ranges
            .filter { it.endTimeMs > it.startTimeMs }
            .sortedBy { it.startTimeMs }
    }

    fun rangeAt(
        ranges: List<SentencePlaybackRange>,
        positionMs: Long
    ): SentencePlaybackRange? {
        return ranges.firstOrNull { it.contains(positionMs) }
            ?: ranges.lastOrNull()?.takeIf { positionMs == it.endTimeMs }
    }

    fun subrange(
        ranges: List<SentencePlaybackRange>,
        requestedStartMs: Long,
        requestedEndMs: Long
    ): SentencePlaybackRange? {
        if (requestedEndMs <= requestedStartMs) return null
        val parent = rangeAt(ranges, requestedStartMs) ?: return null
        val startMs = requestedStartMs.coerceIn(parent.startTimeMs, parent.endTimeMs)
        val endMs = requestedEndMs.coerceIn(startMs, parent.endTimeMs)
        return parent.copy(
            startTimeMs = startMs,
            endTimeMs = endMs
        ).takeIf { it.durationMs > 0L }
    }

    fun previousPlaybackTarget(
        ranges: List<SentencePlaybackRange>,
        activeSentenceId: Long?,
        positionMs: Long
    ): SentencePlaybackRange? {
        val pivotIndex = pivotIndex(ranges, activeSentenceId, positionMs)
        if (pivotIndex < 0) {
            return ranges.lastOrNull { it.startTimeMs < positionMs }
        }

        val currentRange = ranges[pivotIndex]
        val elapsedMs = (positionMs - currentRange.startTimeMs).coerceAtLeast(0L)
        val restartThresholdMs = SentenceTimingPolicy.previousRestartThresholdMs(
            currentRange.durationMs
        )
        val targetIndex = if (elapsedMs < restartThresholdMs) {
            pivotIndex - 1
        } else {
            pivotIndex
        }
        return ranges.getOrNull(targetIndex)
    }

    fun nextPlaybackTarget(
        ranges: List<SentencePlaybackRange>,
        activeSentenceId: Long?,
        positionMs: Long
    ): SentencePlaybackRange? {
        val pivotIndex = pivotIndex(ranges, activeSentenceId, positionMs)
        if (pivotIndex >= 0) {
            return ranges.getOrNull(pivotIndex + 1)
        }
        return ranges.firstOrNull { it.startTimeMs > positionMs }
    }

    private fun pivotIndex(
        ranges: List<SentencePlaybackRange>,
        activeSentenceId: Long?,
        positionMs: Long
    ): Int {
        val activeIndex = ranges.indexOfFirst { it.sentenceId == activeSentenceId }
        if (activeIndex >= 0) return activeIndex

        val rangeAtPosition = rangeAt(ranges, positionMs)
        return ranges.indexOfFirst { it.sentenceId == rangeAtPosition?.sentenceId }
    }
}
