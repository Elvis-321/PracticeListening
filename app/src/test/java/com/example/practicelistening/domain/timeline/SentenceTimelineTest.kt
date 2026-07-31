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
    fun previousPlayback_restartsCurrentSentenceAfterThreshold() {
        val target = SentenceTimeline.previousPlaybackTargetIndex(
            pivotIndex = 1,
            currentSentence = sentences[1],
            effectivePositionMs = 1_301L
        )

        assertEquals(1, target)
    }

    @Test
    fun previousPlayback_movesBackBeforeThreeHundredMilliseconds() {
        val target = SentenceTimeline.previousPlaybackTargetIndex(
            pivotIndex = 1,
            currentSentence = sentences[1],
            effectivePositionMs = 1_299L
        )

        assertEquals(0, target)
    }

    @Test
    fun previousPlayback_restartsCurrentAtExactThreshold() {
        val target = SentenceTimeline.previousPlaybackTargetIndex(
            pivotIndex = 1,
            currentSentence = sentences[1],
            effectivePositionMs = 1_300L
        )

        assertEquals(1, target)
    }

    @Test
    fun filteredPlayback_skipsHiddenActiveSentence() {
        val visibleSentences = listOf(sentences[0], sentences[2])

        assertEquals(
            1L,
            SentenceTimeline.previousPlaybackTarget(
                visibleSentences = visibleSentences,
                activeSentenceId = 2L,
                effectivePositionMs = 1_500L
            )?.id
        )
        assertEquals(
            3L,
            SentenceTimeline.nextPlaybackTarget(
                visibleSentences = visibleSentences,
                activeSentenceId = 2L,
                effectivePositionMs = 1_500L
            )?.id
        )
    }

    @Test
    fun filteredPreviousPlayback_preservesRestartThreshold() {
        val visibleSentences = listOf(sentences[0], sentences[2])

        assertEquals(
            3L,
            SentenceTimeline.previousPlaybackTarget(
                visibleSentences = visibleSentences,
                activeSentenceId = 3L,
                effectivePositionMs = 2_801L
            )?.id
        )
        assertEquals(
            1L,
            SentenceTimeline.previousPlaybackTarget(
                visibleSentences = visibleSentences,
                activeSentenceId = 3L,
                effectivePositionMs = 2_799L
            )?.id
        )
    }

    @Test
    fun filteredPlayback_hasNoTargetsWhenNothingIsVisible() {
        assertNull(
            SentenceTimeline.previousPlaybackTarget(
                visibleSentences = emptyList(),
                activeSentenceId = 2L,
                effectivePositionMs = 1_500L
            )
        )
        assertNull(
            SentenceTimeline.nextPlaybackTarget(
                visibleSentences = emptyList(),
                activeSentenceId = 2L,
                effectivePositionMs = 1_500L
            )
        )
    }

    @Test
    fun previousBoundary_movesToCurrentStartWhenCursorIsInsideSentence() {
        assertEquals(
            1_000L,
            SentenceTimeline.previousBoundaryTime(sentences, 1_500L)
        )
    }

    @Test
    fun previousBoundary_skipsCurrentBoundaryWhenCursorIsOnIt() {
        assertEquals(
            0L,
            SentenceTimeline.previousBoundaryTime(sentences, 1_000L)
        )
    }

    @Test
    fun nextBoundary_movesToCurrentEndWhenCursorIsInsideSentence() {
        assertEquals(
            2_500L,
            SentenceTimeline.nextBoundaryTime(sentences, 1_500L)
        )
    }

    @Test
    fun nextBoundary_skipsCurrentBoundaryWhenCursorIsOnIt() {
        assertEquals(
            2_500L,
            SentenceTimeline.nextBoundaryTime(sentences, 1_000L)
        )
    }

    @Test
    fun boundaryNavigation_stopsAtAudioEdges() {
        assertNull(SentenceTimeline.previousBoundaryTime(sentences, 0L))
        assertNull(SentenceTimeline.nextBoundaryTime(sentences, 4_000L))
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

    @Test
    fun previousPlayback_usesHalfOfShortSentenceAsRestartThreshold() {
        val shortSentence = sentence(
            id = 2L,
            start = 100L,
            end = 300L,
            position = 1
        )

        assertEquals(
            0,
            SentenceTimeline.previousPlaybackTargetIndex(
                pivotIndex = 1,
                currentSentence = shortSentence,
                effectivePositionMs = 199L
            )
        )
        assertEquals(
            1,
            SentenceTimeline.previousPlaybackTargetIndex(
                pivotIndex = 1,
                currentSentence = shortSentence,
                effectivePositionMs = 200L
            )
        )
    }

    @Test
    fun boundaryBounds_allowsOneHundredMillisecondSentences() {
        val shortSentences = listOf(
            sentence(1L, 0L, 200L, 0),
            sentence(2L, 200L, 400L, 1)
        )

        assertEquals(
            100L..300L,
            SentenceTimeline.boundaryBounds(
                sentences = shortSentences,
                leftSentenceId = 1L,
                rightSentenceId = 2L,
                minimumSentenceDurationMs =
                    SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS
            )
        )
    }

    @Test
    fun independentBoundaryBounds_preserveTheGapBetweenSentences() {
        val separated = listOf(
            sentence(1L, 0L, 900L, 0),
            sentence(2L, 1_200L, 2_500L, 1)
        )

        assertEquals(
            100L..1_200L,
            SentenceTimeline.endBoundaryBounds(
                sentences = separated,
                sentenceId = 1L,
                timelineDurationMs = 3_000L,
                minimumSentenceDurationMs = 100L
            )
        )
        assertEquals(
            900L..2_400L,
            SentenceTimeline.startBoundaryBounds(
                sentences = separated,
                sentenceId = 2L,
                minimumSentenceDurationMs = 100L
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
