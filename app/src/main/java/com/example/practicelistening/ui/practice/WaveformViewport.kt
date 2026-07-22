package com.example.practicelistening.ui.practice

object WaveformViewport {
    fun windowDuration(
        requestedDurationMs: Long,
        mediaDurationMs: Long,
        minimumDurationMs: Long,
        defaultDurationMs: Long
    ): Long {
        val maximum = mediaDurationMs.coerceAtLeast(defaultDurationMs)
        return requestedDurationMs.coerceIn(minimumDurationMs, maximum)
    }

    fun keepPositionVisible(
        positionMs: Long,
        currentStartMs: Long,
        windowDurationMs: Long,
        mediaDurationMs: Long
    ): Long {
        val currentEndMs = currentStartMs + windowDurationMs
        return if (positionMs < currentStartMs || positionMs > currentEndMs) {
            centeredStart(positionMs, windowDurationMs, mediaDurationMs)
        } else {
            currentStartMs.coerceIn(
                0L,
                (mediaDurationMs - windowDurationMs).coerceAtLeast(0L)
            )
        }
    }

    fun centeredStart(
        positionMs: Long,
        windowDurationMs: Long,
        mediaDurationMs: Long
    ): Long {
        return (positionMs - windowDurationMs / 2).coerceIn(
            0L,
            (mediaDurationMs - windowDurationMs).coerceAtLeast(0L)
        )
    }
}
