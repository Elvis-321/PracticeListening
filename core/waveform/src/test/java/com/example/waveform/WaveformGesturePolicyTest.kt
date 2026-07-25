package com.example.waveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaveformGesturePolicyTest {
    private val boundary = WaveformMarker(
        id = "boundary",
        progress = 0.5f,
        type = WaveformMarkerType.Boundary,
        isSelected = false
    )
    private val cursor = WaveformMarker(
        id = "cursor",
        progress = 0.5f,
        type = WaveformMarkerType.Cursor,
        isSelected = true
    )

    @Test
    fun markerCandidates_onlyCaptureTheTopActivationArea() {
        val candidates = WaveformGesturePolicy.markerCandidates(
            markers = listOf(boundary, cursor),
            pointerX = 500f,
            pointerY = 80f,
            canvasWidth = 1_000f,
            horizontalHitRadius = 20f,
            activationHeight = 40f
        )

        assertEquals(emptyList<WaveformMarker>(), candidates)
    }

    @Test
    fun tapOnOverlappingSelectedCursor_doesNotActivateBoundary() {
        val candidates = listOf(boundary, cursor)

        assertNull(
            WaveformGesturePolicy.markerToActivateOnTap(
                candidates = candidates,
                selectedCandidateIndex = 1,
                isInsideSelectedTriangle = true
            )
        )
    }

    @Test
    fun tapOnInactiveBoundary_activatesBoundaryAfterGestureEnds() {
        assertEquals(
            boundary,
            WaveformGesturePolicy.markerToActivateOnTap(
                candidates = listOf(boundary),
                selectedCandidateIndex = -1,
                isInsideSelectedTriangle = false
            )
        )
    }
}
