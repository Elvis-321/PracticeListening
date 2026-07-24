package com.example.waveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaveformRegionHitTestTest {
    private val region = WaveformSelectionRegion(
        id = "sentence-1",
        startProgress = 0.2f,
        endProgress = 0.5f
    )

    @Test
    fun selectsRegionWhenPointerIsInsideAndWidthIsSufficient() {
        val selected = WaveformRegionHitTest.regionAt(
            regions = listOf(region),
            pointerProgress = 0.35f,
            canvasWidthPx = 300f,
            minimumWidthPx = 56f
        )

        assertEquals(region, selected)
    }

    @Test
    fun rejectsRegionWhenIntervalsAreVisuallyTooClose() {
        val selected = WaveformRegionHitTest.regionAt(
            regions = listOf(region),
            pointerProgress = 0.35f,
            canvasWidthPx = 150f,
            minimumWidthPx = 56f
        )

        assertNull(selected)
    }

    @Test
    fun rejectsPointerOnOrOutsideIntervalBoundaries() {
        assertNull(
            WaveformRegionHitTest.regionAt(
                regions = listOf(region),
                pointerProgress = 0.2f,
                canvasWidthPx = 300f,
                minimumWidthPx = 56f
            )
        )
        assertNull(
            WaveformRegionHitTest.regionAt(
                regions = listOf(region),
                pointerProgress = 0.6f,
                canvasWidthPx = 300f,
                minimumWidthPx = 56f
            )
        )
    }
}
