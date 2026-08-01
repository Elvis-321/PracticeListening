package com.example.practicelistening.domain.timeline

/**
 * Shared timing rules for sentence boundaries and playback navigation.
 */
object SentenceTimingPolicy {
    const val MINIMUM_SENTENCE_DURATION_MS = 100L
    const val MINIMUM_PHRASE_DURATION_MS = 20L
    const val MINIMUM_WORD_DURATION_MS = 20L
    private const val MAXIMUM_PREVIOUS_RESTART_THRESHOLD_MS = 300L
    private const val MINIMUM_BOUNDARY_SNAP_TOLERANCE_MS = 40L
    private const val MAXIMUM_BOUNDARY_SNAP_TOLERANCE_MS = 250L

    fun canSplit(
        sentenceStartMs: Long,
        sentenceEndMs: Long,
        splitTimeMs: Long
    ): Boolean {
        return splitTimeMs - sentenceStartMs >= MINIMUM_SENTENCE_DURATION_MS &&
            sentenceEndMs - splitTimeMs >= MINIMUM_SENTENCE_DURATION_MS
    }

    fun previousRestartThresholdMs(sentenceDurationMs: Long): Long {
        if (sentenceDurationMs <= 0L) {
            return MAXIMUM_PREVIOUS_RESTART_THRESHOLD_MS
        }
        return minOf(
            MAXIMUM_PREVIOUS_RESTART_THRESHOLD_MS,
            (sentenceDurationMs / 2L).coerceAtLeast(1L)
        )
    }

    fun boundarySnapToleranceMs(visibleWindowDurationMs: Long): Long {
        return (visibleWindowDurationMs * 15L / 1_000L).coerceIn(
            MINIMUM_BOUNDARY_SNAP_TOLERANCE_MS,
            MAXIMUM_BOUNDARY_SNAP_TOLERANCE_MS
        )
    }
}
