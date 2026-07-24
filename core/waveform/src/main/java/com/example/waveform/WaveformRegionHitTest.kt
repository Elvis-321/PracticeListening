package com.example.waveform

internal object WaveformRegionHitTest {
    fun regionAt(
        regions: List<WaveformSelectionRegion>,
        pointerProgress: Float,
        canvasWidthPx: Float,
        minimumWidthPx: Float
    ): WaveformSelectionRegion? {
        if (canvasWidthPx <= 0f || minimumWidthPx < 0f) return null
        return regions.firstOrNull { region ->
            val start = region.startProgress.coerceIn(0f, 1f)
            val end = region.endProgress.coerceIn(0f, 1f)
            val visibleWidthPx = (end - start) * canvasWidthPx
            visibleWidthPx >= minimumWidthPx &&
                pointerProgress > start &&
                pointerProgress < end
        }
    }
}
