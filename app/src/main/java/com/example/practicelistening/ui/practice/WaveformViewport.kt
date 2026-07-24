package com.example.practicelistening.ui.practice

import kotlin.math.roundToLong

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
            clampStart(currentStartMs, windowDurationMs, mediaDurationMs)
        }
    }

    fun centeredStart(
        positionMs: Long,
        windowDurationMs: Long,
        mediaDurationMs: Long
    ): Long {
        return clampStart(
            requestedStartMs = positionMs - windowDurationMs / 2,
            windowDurationMs = windowDurationMs,
            mediaDurationMs = mediaDurationMs
        )
    }

    fun anchoredStart(
        anchorTimeMs: Long,
        anchorProgress: Float,
        windowDurationMs: Long,
        mediaDurationMs: Long
    ): Long {
        val requestedStart = anchorTimeMs - (
            anchorProgress.coerceIn(0f, 1f) * windowDurationMs
        ).roundToLong()
        return clampStart(requestedStart, windowDurationMs, mediaDurationMs)
    }

    fun panStart(
        currentStartMs: Long,
        pointerDeltaFraction: Float,
        windowDurationMs: Long,
        mediaDurationMs: Long
    ): Long {
        val requestedStart = currentStartMs - (
            pointerDeltaFraction * windowDurationMs
        ).roundToLong()
        return clampStart(requestedStart, windowDurationMs, mediaDurationMs)
    }

    fun clampStart(
        requestedStartMs: Long,
        windowDurationMs: Long,
        mediaDurationMs: Long
    ): Long {
        return requestedStartMs.coerceIn(
            minimumStart(windowDurationMs),
            maximumStart(windowDurationMs, mediaDurationMs)
        )
    }

    fun minimumStart(windowDurationMs: Long): Long =
        -windowDurationMs.coerceAtLeast(1L) / 2

    fun maximumStart(windowDurationMs: Long, mediaDurationMs: Long): Long =
        mediaDurationMs.coerceAtLeast(0L) - windowDurationMs.coerceAtLeast(1L) / 2
}
