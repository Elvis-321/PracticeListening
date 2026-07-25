package com.example.waveform

import kotlin.math.abs

internal object WaveformGesturePolicy {
    fun markerCandidates(
        markers: List<WaveformMarker>,
        pointerX: Float,
        pointerY: Float,
        canvasWidth: Float,
        horizontalHitRadius: Float,
        activationHeight: Float
    ): List<WaveformMarker> {
        if (pointerY > activationHeight || canvasWidth <= 0f) return emptyList()
        return markers
            .filter { marker ->
                marker.progress in 0f..1f &&
                    abs(pointerX - canvasWidth * marker.progress) <= horizontalHitRadius
            }
            .sortedBy { marker ->
                abs(pointerX - canvasWidth * marker.progress)
            }
    }

    fun markerToActivateOnTap(
        candidates: List<WaveformMarker>,
        selectedCandidateIndex: Int,
        isInsideSelectedTriangle: Boolean
    ): WaveformMarker? {
        if (isInsideSelectedTriangle || candidates.isEmpty()) return null
        if (selectedCandidateIndex !in candidates.indices) return candidates.first()
        if (candidates.size == 1) return candidates[selectedCandidateIndex]
        return candidates[(selectedCandidateIndex + 1) % candidates.size]
    }
}
