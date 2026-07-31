package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.AudioWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WordBoundaryResetTargetTest {
    @Test
    fun sharedTarget_resolvesOnlyAfterBothEdgesHaveMoved() {
        val target = WordBoundaryResetTarget(
            endingWordId = 1L,
            startingWordId = 2L,
            boundaryTimeMs = 550L
        )

        assertNull(
            target.resolve(
                listOf(word(1L, 0L, 550L, 0), word(2L, 600L, 1_000L, 1))
            )
        )
        assertEquals(
            2L,
            target.resolve(
                listOf(word(1L, 0L, 550L, 0), word(2L, 550L, 1_000L, 1))
            )?.id
        )
    }

    @Test
    fun independentTargets_resolveTheirOwnEdge() {
        val endTarget = WordBoundaryResetTarget(1L, null, 450L)
        val startTarget = WordBoundaryResetTarget(null, 2L, 650L)
        val words = listOf(word(1L, 0L, 450L, 0), word(2L, 650L, 1_000L, 1))

        assertEquals(1L, endTarget.resolve(words)?.id)
        assertEquals(2L, startTarget.resolve(words)?.id)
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
