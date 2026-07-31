package com.example.practicelistening.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SentencePlaybackRangeTest {
    private val ranges = listOf(
        SentencePlaybackRange(sentenceId = 1L, startTimeMs = 0L, endTimeMs = 100L),
        SentencePlaybackRange(sentenceId = 2L, startTimeMs = 100L, endTimeMs = 300L),
        SentencePlaybackRange(sentenceId = 3L, startTimeMs = 300L, endTimeMs = 700L)
    )

    @Test
    fun boundaryPosition_belongsToSentenceOnTheRight() {
        assertEquals(
            2L,
            SentencePlaybackTimeline.rangeAt(ranges, positionMs = 100L)?.sentenceId
        )
    }

    @Test
    fun mediaEnd_belongsToLastSentence() {
        assertEquals(
            3L,
            SentencePlaybackTimeline.rangeAt(ranges, positionMs = 700L)?.sentenceId
        )
    }

    @Test
    fun previousPlayback_onShortSentenceMovesBackImmediatelyAtItsStart() {
        assertEquals(
            1L,
            SentencePlaybackTimeline.previousPlaybackTarget(
                ranges = ranges,
                activeSentenceId = 2L,
                positionMs = 100L
            )?.sentenceId
        )
    }

    @Test
    fun previousPlayback_restartsCurrentSentenceAfterItsThreshold() {
        assertEquals(
            2L,
            SentencePlaybackTimeline.previousPlaybackTarget(
                ranges = ranges,
                activeSentenceId = 2L,
                positionMs = 250L
            )?.sentenceId
        )
    }

    @Test
    fun nextPlayback_usesTheRangeAfterTheActiveSentence() {
        assertEquals(
            3L,
            SentencePlaybackTimeline.nextPlaybackTarget(
                ranges = ranges,
                activeSentenceId = 2L,
                positionMs = 150L
            )?.sentenceId
        )
        assertNull(
            SentencePlaybackTimeline.nextPlaybackTarget(
                ranges = ranges,
                activeSentenceId = 3L,
                positionMs = 400L
            )
        )
    }

    @Test
    fun normalize_removesInvalidRangesAndOrdersTheTimeline() {
        val normalized = SentencePlaybackTimeline.normalize(
            listOf(
                SentencePlaybackRange(2L, 200L, 300L),
                SentencePlaybackRange(1L, 0L, 100L),
                SentencePlaybackRange(3L, 400L, 400L)
            )
        )

        assertEquals(listOf(1L, 2L), normalized.map { it.sentenceId })
    }

    @Test
    fun subrange_keepsParentSentenceAndUsesExactPhraseTimes() {
        val phraseRange = SentencePlaybackTimeline.subrange(
            ranges = ranges,
            requestedStartMs = 125L,
            requestedEndMs = 225L
        )

        assertEquals(
            SentencePlaybackRange(
                sentenceId = 2L,
                startTimeMs = 125L,
                endTimeMs = 225L
            ),
            phraseRange
        )
    }

    @Test
    fun subrange_clipsPhraseEndToItsParentSentence() {
        val phraseRange = SentencePlaybackTimeline.subrange(
            ranges = ranges,
            requestedStartMs = 250L,
            requestedEndMs = 500L
        )

        assertEquals(
            SentencePlaybackRange(
                sentenceId = 2L,
                startTimeMs = 250L,
                endTimeMs = 300L
            ),
            phraseRange
        )
    }

    @Test
    fun subrange_rejectsEmptyOrOutOfTimelineRanges() {
        assertNull(
            SentencePlaybackTimeline.subrange(
                ranges = ranges,
                requestedStartMs = 200L,
                requestedEndMs = 200L
            )
        )
        assertNull(
            SentencePlaybackTimeline.subrange(
                ranges = ranges,
                requestedStartMs = 800L,
                requestedEndMs = 900L
            )
        )
    }
}
