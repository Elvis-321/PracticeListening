package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.Sentence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SentenceBoundaryMarkersTest {
    @Test
    fun selections_combinesOnlyEqualAdjacentEdges() {
        val markers = SentenceBoundaryMarkers.selections(
            listOf(
                sentence(1L, 0L, 1_000L, 0),
                sentence(2L, 1_000L, 2_000L, 1),
                sentence(3L, 2_300L, 3_000L, 2)
            )
        )

        assertEquals(5, markers.size)
        assertEquals(1L, markers[0].startingSentenceId)
        assertTrue(markers[1].isShared)
        assertEquals(1L, markers[1].endingSentenceId)
        assertEquals(2L, markers[1].startingSentenceId)
        assertEquals(2L, markers[2].endingSentenceId)
        assertFalse(markers[2].isShared)
        assertEquals(3L, markers[3].startingSentenceId)
        assertEquals(3L, markers[4].endingSentenceId)
    }

    @Test
    fun normalize_coalescesAnEndMarkerWhenItReachesTheNextStart() {
        val sentences = listOf(
            sentence(1L, 0L, 1_500L, 0),
            sentence(2L, 1_500L, 2_500L, 1)
        )

        val normalized = SentenceBoundaryMarkers.normalize(
            WaveformMarkerSelection.SentenceBoundary(endingSentenceId = 1L),
            sentences
        )

        assertEquals(1L, normalized?.endingSentenceId)
        assertEquals(2L, normalized?.startingSentenceId)
        assertTrue(normalized?.isShared == true)
    }

    private fun sentence(
        id: Long,
        start: Long,
        end: Long,
        position: Int
    ) = Sentence(
        id = id,
        contentId = 1L,
        originalText = "",
        translatedText = "",
        isHighlighted = false,
        startTimeMs = start,
        endTimeMs = end,
        position = position
    )
}
