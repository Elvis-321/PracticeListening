package com.example.practicelistening.ui.practice

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformViewportTest {
    @Test
    fun centeredStart_keepsCursorAtCenterWhenPossible() {
        assertEquals(
            15_000L,
            WaveformViewport.centeredStart(
                positionMs = 20_000L,
                windowDurationMs = 10_000L,
                mediaDurationMs = 60_000L
            )
        )
    }

    @Test
    fun centeredStart_clampsAtBeginningAndEnd() {
        assertEquals(0L, WaveformViewport.centeredStart(1_000L, 10_000L, 60_000L))
        assertEquals(50_000L, WaveformViewport.centeredStart(59_000L, 10_000L, 60_000L))
    }

    @Test
    fun keepPositionVisible_preservesWindowContainingCursor() {
        assertEquals(
            10_000L,
            WaveformViewport.keepPositionVisible(
                positionMs = 15_000L,
                currentStartMs = 10_000L,
                windowDurationMs = 10_000L,
                mediaDurationMs = 60_000L
            )
        )
    }

    @Test
    fun windowDuration_respectsZoomLimits() {
        assertEquals(500L, WaveformViewport.windowDuration(100L, 60_000L, 500L, 10_000L))
        assertEquals(60_000L, WaveformViewport.windowDuration(90_000L, 60_000L, 500L, 10_000L))
    }
}
