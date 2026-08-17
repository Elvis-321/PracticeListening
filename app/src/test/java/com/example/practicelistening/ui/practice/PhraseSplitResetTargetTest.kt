package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.Phrase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhraseSplitResetTargetTest {
    @Test
    fun resolve_waitsForAdjacentRightPhraseWithOriginalEnd() {
        val target = PhraseSplitResetTarget(
            leftPhraseId = 1L,
            splitTimeMs = 500L,
            originalEndTimeMs = 1_000L
        )

        assertNull(target.resolve(listOf(phrase(1L, 0L, 1_000L, 0))))
        assertEquals(
            2L,
            target.resolve(
                listOf(
                    phrase(1L, 0L, 500L, 0),
                    phrase(2L, 500L, 1_000L, 1)
                )
            )?.id
        )
    }

    private fun phrase(
        id: Long,
        startTimeMs: Long,
        endTimeMs: Long,
        position: Int
    ) = Phrase(
        id = id,
        sentenceId = 10L,
        transcriptionText = "Phrase",
        translationText = null,
        startTimeMs = startTimeMs,
        endTimeMs = endTimeMs,
        position = position
    )
}
