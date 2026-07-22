package com.example.practicelistening.domain.timeline

import com.example.practicelistening.domain.model.Sentence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SentenceTimelineTest {
    private val sentences = listOf(
        sentence(id = 1L, start = 0L, end = 1_000L, position = 0),
        sentence(id = 2L, start = 1_000L, end = 2_500L, position = 1),
        sentence(id = 3L, start = 2_500L, end = 4_000L, position = 2)
    )

    @Test
    fun sentenceAt_usesRightSentenceAtSharedBoundary() {
        assertEquals(2L, SentenceTimeline.sentenceAt(sentences, 1_000L)?.id)
    }

    @Test
    fun sentenceAt_includesEndOfLastSentence() {
        assertEquals(3L, SentenceTimeline.sentenceAt(sentences, 4_000L)?.id)
    }

    @Test
    fun previousTarget_restartsCurrentSentenceWhenCursorProgressed() {
        val target = SentenceTimeline.previousTargetIndex(
            pivotIndex = 1,
            currentSentence = sentences[1],
            effectivePositionMs = 1_500L,
            anchoredAtStart = false
        )

        assertEquals(1, target)
    }

    @Test
    fun previousTarget_movesBackWhenCursorIsAtStart() {
        val target = SentenceTimeline.previousTargetIndex(
            pivotIndex = 1,
            currentSentence = sentences[1],
            effectivePositionMs = 1_000L,
            anchoredAtStart = true
        )

        assertEquals(0, target)
    }

    @Test
    fun boundaryBounds_onlyAcceptsAdjacentSentences() {
        assertNull(
            SentenceTimeline.boundaryBounds(
                sentences = sentences,
                leftSentenceId = 1L,
                rightSentenceId = 3L,
                minimumSentenceDurationMs = 500L
            )
        )
    }

    @Test
    fun boundaryBounds_preservesMinimumDurationOnBothSides() {
        assertEquals(
            500L..2_000L,
            SentenceTimeline.boundaryBounds(
                sentences = sentences,
                leftSentenceId = 1L,
                rightSentenceId = 2L,
                minimumSentenceDurationMs = 500L
            )
        )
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
