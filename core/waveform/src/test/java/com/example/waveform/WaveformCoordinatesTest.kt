package com.example.waveform

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformCoordinatesTest {
    @Test
    fun convertsTimeAndProgressWithinVisibleWindow() {
        val progress = WaveformCoordinates.progressForTime(
            timeMs = 15_000L,
            windowStartMs = 10_000L,
            windowDurationMs = 20_000L
        )

        assertEquals(0.25f, progress, 0.0001f)
        assertEquals(
            15_000L,
            WaveformCoordinates.timeForProgress(progress, 10_000L, 20_000L)
        )
    }

    @Test
    fun timeForProgress_clampsOutsideValues() {
        assertEquals(10_000L, WaveformCoordinates.timeForProgress(-1f, 10_000L, 20_000L))
        assertEquals(30_000L, WaveformCoordinates.timeForProgress(2f, 10_000L, 20_000L))
    }
}
