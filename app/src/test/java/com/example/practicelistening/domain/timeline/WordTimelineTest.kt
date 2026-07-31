package com.example.practicelistening.domain.timeline

import com.example.practicelistening.domain.model.AudioWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WordTimelineTest {
    private val words = listOf(
        word(2L, 10L, 600L, 1_000L, 1),
        word(1L, 10L, 100L, 500L, 0),
        word(3L, 20L, 1_100L, 1_500L, 0)
    )

    @Test
    fun wordsForPhrase_filtersAndOrdersWordsFromSelectedPhrase() {
        assertEquals(
            listOf(1L, 2L),
            WordTimeline.wordsForPhrase(words, phraseId = 10L).map { it.id }
        )
    }

    @Test
    fun wordAt_selectsOnlyInsideWordIntervals() {
        val phraseWords = WordTimeline.wordsForPhrase(words, 10L)

        assertEquals(1L, WordTimeline.wordAt(phraseWords, 300L)?.id)
        assertNull(WordTimeline.wordAt(phraseWords, 550L))
        assertEquals(2L, WordTimeline.wordAt(phraseWords, 1_000L)?.id)
    }

    @Test
    fun playbackNavigation_staysInsideTheActivePhrase() {
        val phraseWords = WordTimeline.wordsForPhrase(words, 10L)

        assertEquals(
            2L,
            WordTimeline.nextPlaybackTarget(phraseWords, 1L, 300L)?.id
        )
        assertNull(WordTimeline.nextPlaybackTarget(phraseWords, 2L, 700L))
        assertEquals(
            1L,
            WordTimeline.previousPlaybackTarget(phraseWords, 2L, 650L)?.id
        )
    }

    @Test
    fun boundaryNavigation_usesWordStartsAndEnds() {
        val phraseWords = WordTimeline.wordsForPhrase(words, 10L)

        assertEquals(500L, WordTimeline.previousBoundaryTime(phraseWords, 550L))
        assertEquals(600L, WordTimeline.nextBoundaryTime(phraseWords, 550L))
    }

    @Test
    fun independentBoundaryBounds_stopAtPhraseAndNeighborEdges() {
        val phraseWords = WordTimeline.wordsForPhrase(words, 10L)

        assertEquals(
            120L..600L,
            WordTimeline.endBoundaryBounds(phraseWords, 1L, 1_100L, 20L)
        )
        assertEquals(
            500L..980L,
            WordTimeline.startBoundaryBounds(phraseWords, 2L, 0L, 20L)
        )
    }

    @Test
    fun sharedBoundaryBounds_preserveMinimumDurationOfBothWords() {
        val adjacentWords = listOf(
            word(1L, 10L, 100L, 500L, 0),
            word(2L, 10L, 500L, 900L, 1)
        )

        assertEquals(
            120L..880L,
            WordTimeline.sharedBoundaryBounds(adjacentWords, 1L, 2L, 20L)
        )
    }

    private fun word(
        id: Long,
        phraseId: Long,
        start: Long,
        end: Long,
        position: Int
    ) = AudioWord(
        id = id,
        phraseId = phraseId,
        transcriptionText = "Word $id",
        startTimeMs = start,
        endTimeMs = end,
        position = position,
        confidence = null
    )
}
