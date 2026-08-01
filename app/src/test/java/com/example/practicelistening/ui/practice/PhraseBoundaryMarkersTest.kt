package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.Phrase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhraseBoundaryMarkersTest {
    @Test
    fun selections_combinesOnlyEqualAdjacentEdges() {
        val markers = PhraseBoundaryMarkers.selections(
            listOf(
                phrase(1L, 0L, 500L, 0),
                phrase(2L, 500L, 1_000L, 1),
                phrase(3L, 1_200L, 1_600L, 2)
            )
        )

        assertEquals(5, markers.size)
        assertEquals(1L, markers[0].startingPhraseId)
        assertTrue(markers[1].isShared)
        assertEquals(1L, markers[1].endingPhraseId)
        assertEquals(2L, markers[1].startingPhraseId)
        assertEquals(2L, markers[2].endingPhraseId)
        assertFalse(markers[2].isShared)
        assertEquals(3L, markers[3].startingPhraseId)
        assertEquals(3L, markers[4].endingPhraseId)
    }

    @Test
    fun normalize_coalescesAnEndMarkerWhenItReachesTheNextStart() {
        val phrases = listOf(
            phrase(1L, 0L, 600L, 0),
            phrase(2L, 600L, 1_000L, 1)
        )

        val normalized = PhraseBoundaryMarkers.normalize(
            WaveformMarkerSelection.PhraseBoundary(endingPhraseId = 1L),
            phrases
        )

        assertEquals(1L, normalized?.endingPhraseId)
        assertEquals(2L, normalized?.startingPhraseId)
        assertTrue(normalized?.isShared == true)
    }

    private fun phrase(
        id: Long,
        startTimeMs: Long,
        endTimeMs: Long,
        position: Int
    ) = Phrase(
        id = id,
        sentenceId = 10L,
        transcriptionText = "Phrase $id",
        translationText = null,
        startTimeMs = startTimeMs,
        endTimeMs = endTimeMs,
        position = position
    )
}
