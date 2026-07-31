package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.AudioWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordBoundaryMarkersTest {
    @Test
    fun selections_combinesOnlyEqualAdjacentEdges() {
        val markers = WordBoundaryMarkers.selections(
            listOf(
                word(1L, 0L, 500L, 0),
                word(2L, 500L, 1_000L, 1),
                word(3L, 1_200L, 1_600L, 2)
            )
        )

        assertEquals(5, markers.size)
        assertEquals(1L, markers[0].startingWordId)
        assertTrue(markers[1].isShared)
        assertEquals(1L, markers[1].endingWordId)
        assertEquals(2L, markers[1].startingWordId)
        assertEquals(2L, markers[2].endingWordId)
        assertFalse(markers[2].isShared)
        assertEquals(3L, markers[3].startingWordId)
        assertEquals(3L, markers[4].endingWordId)
    }

    @Test
    fun normalize_coalescesAnEndMarkerWhenItReachesTheNextStart() {
        val words = listOf(
            word(1L, 0L, 600L, 0),
            word(2L, 600L, 1_000L, 1)
        )

        val normalized = WordBoundaryMarkers.normalize(
            WaveformMarkerSelection.WordBoundary(endingWordId = 1L),
            words
        )

        assertEquals(1L, normalized?.endingWordId)
        assertEquals(2L, normalized?.startingWordId)
        assertTrue(normalized?.isShared == true)
    }

    private fun word(
        id: Long,
        startTimeMs: Long,
        endTimeMs: Long,
        position: Int
    ) = AudioWord(
        id = id,
        phraseId = 10L,
        transcriptionText = "Word $id",
        startTimeMs = startTimeMs,
        endTimeMs = endTimeMs,
        position = position,
        confidence = null
    )
}
