package com.example.waveform

object WaveformCoordinates {
    fun progressForTime(
        timeMs: Long,
        windowStartMs: Long,
        windowDurationMs: Long
    ): Float {
        if (windowDurationMs <= 0L) return 0f
        return (timeMs - windowStartMs).toFloat() / windowDurationMs
    }

    fun timeForProgress(
        progress: Float,
        windowStartMs: Long,
        windowDurationMs: Long
    ): Long {
        return windowStartMs + (
            progress.coerceIn(0f, 1f) * windowDurationMs
        ).toLong()
    }
}
