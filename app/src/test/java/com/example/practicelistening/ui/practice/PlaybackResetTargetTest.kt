package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.Sentence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackResetTargetTest {
    @Test
    fun splitTarget_resolvesOnlyAfterRightSentenceExists() {
        val target = PlaybackResetTarget.SplitRightSentence(
            leftSentenceId = 1L,
            splitTimeMs = 4_000L,
            originalEndTimeMs = 10_000L
        )

        assertNull(target.resolve(listOf(sentence(1L, 0L, 10_000L, 0))))
        assertEquals(
            2L,
            target.resolve(
                listOf(
                    sentence(1L, 0L, 4_000L, 0),
                    sentence(2L, 4_000L, 10_000L, 1)
                )
            )?.id
        )
    }

    @Test
    fun mergeTarget_resolvesOnlyAfterRightSentenceIsRemoved() {
        val target = PlaybackResetTarget.MergedSentence(
            leftSentenceId = 1L,
            removedRightSentenceId = 2L,
            mergedEndTimeMs = 10_000L
        )

        assertNull(
            target.resolve(
                listOf(
                    sentence(1L, 0L, 4_000L, 0),
                    sentence(2L, 4_000L, 10_000L, 1)
                )
            )
        )
        assertEquals(
            1L,
            target.resolve(listOf(sentence(1L, 0L, 10_000L, 0)))?.id
        )
    }

    @Test
    fun movedTarget_resolvesOnlyWithConfirmedNewBoundary() {
        val target = PlaybackResetTarget.MovedRightSentence(
            leftSentenceId = 1L,
            rightSentenceId = 2L,
            boundaryTimeMs = 4_500L
        )

        assertNull(
            target.resolve(
                listOf(
                    sentence(1L, 0L, 4_000L, 0),
                    sentence(2L, 4_000L, 10_000L, 1)
                )
            )
        )
        assertEquals(
            2L,
            target.resolve(
                listOf(
                    sentence(1L, 0L, 4_500L, 0),
                    sentence(2L, 4_500L, 10_000L, 1)
                )
            )?.id
        )
    }

    private fun sentence(
        id: Long,
        startTimeMs: Long,
        endTimeMs: Long,
        position: Int
    ) = Sentence(
        id = id,
        contentId = 1L,
        originalText = "",
        translatedText = "",
        isHighlighted = false,
        startTimeMs = startTimeMs,
        endTimeMs = endTimeMs,
        position = position
    )
}
