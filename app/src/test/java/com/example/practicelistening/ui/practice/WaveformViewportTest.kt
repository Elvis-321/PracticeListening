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
    fun centeredStart_allowsBeginningAndEndAtViewportCenter() {
        assertEquals(-5_000L, WaveformViewport.centeredStart(0L, 10_000L, 60_000L))
        assertEquals(55_000L, WaveformViewport.centeredStart(60_000L, 10_000L, 60_000L))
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

    @Test
    fun anchoredStart_keepsTimelinePointAtSameViewportProgress() {
        assertEquals(
            16_000L,
            WaveformViewport.anchoredStart(
                anchorTimeMs = 20_000L,
                anchorProgress = 0.4f,
                windowDurationMs = 10_000L,
                mediaDurationMs = 60_000L
            )
        )
    }

    @Test
    fun panStart_movesWithFingerAndHonorsVirtualMargins() {
        assertEquals(
            5_000L,
            WaveformViewport.panStart(
                currentStartMs = 10_000L,
                pointerDeltaFraction = 0.5f,
                windowDurationMs = 10_000L,
                mediaDurationMs = 60_000L
            )
        )
        assertEquals(
            -5_000L,
            WaveformViewport.panStart(
                currentStartMs = -4_000L,
                pointerDeltaFraction = 0.5f,
                windowDurationMs = 10_000L,
                mediaDurationMs = 60_000L
            )
        )
    }
}
