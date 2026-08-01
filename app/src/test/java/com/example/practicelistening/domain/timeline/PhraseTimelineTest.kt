package com.example.practicelistening.domain.timeline

import com.example.practicelistening.domain.model.Phrase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhraseTimelineTest {
    private val phrases = listOf(
        phrase(id = 2L, sentenceId = 10L, start = 1_000L, end = 1_700L, position = 1),
        phrase(id = 1L, sentenceId = 10L, start = 0L, end = 1_000L, position = 0),
        phrase(id = 3L, sentenceId = 20L, start = 1_700L, end = 2_400L, position = 0)
    )

    @Test
    fun phrasesForSentence_filtersAndOrdersTheSelectedParent() {
        assertEquals(
            listOf(1L, 2L),
            PhraseTimeline.phrasesForSentence(phrases, sentenceId = 10L).map { it.id }
        )
    }

    @Test
    fun phraseAt_usesPhraseOnTheRightAtSharedBoundary() {
        val selected = PhraseTimeline.phraseAt(
            phrases = PhraseTimeline.phrasesForSentence(phrases, 10L),
            positionMs = 1_000L
        )

        assertEquals(2L, selected?.id)
    }

    @Test
    fun phraseAt_includesTheEndOfTheLastPhrase() {
        val selected = PhraseTimeline.phraseAt(
            phrases = PhraseTimeline.phrasesForSentence(phrases, 10L),
            positionMs = 1_700L
        )

        assertEquals(2L, selected?.id)
    }

    @Test
    fun previousPlayback_movesBackNearStartAndRestartsAfterThreshold() {
        val sentencePhrases = PhraseTimeline.phrasesForSentence(phrases, 10L)

        assertEquals(
            1L,
            PhraseTimeline.previousPlaybackTarget(
                phrases = sentencePhrases,
                activePhraseId = 2L,
                positionMs = 1_299L
            )?.id
        )
        assertEquals(
            2L,
            PhraseTimeline.previousPlaybackTarget(
                phrases = sentencePhrases,
                activePhraseId = 2L,
                positionMs = 1_300L
            )?.id
        )
    }

    @Test
    fun nextPlayback_staysInsideTheSelectedParentSentence() {
        val sentencePhrases = PhraseTimeline.phrasesForSentence(phrases, 10L)

        assertEquals(
            2L,
            PhraseTimeline.nextPlaybackTarget(
                phrases = sentencePhrases,
                activePhraseId = 1L,
                positionMs = 500L
            )?.id
        )
        assertNull(
            PhraseTimeline.nextPlaybackTarget(
                phrases = sentencePhrases,
                activePhraseId = 2L,
                positionMs = 1_200L
            )
        )
    }

    @Test
    fun boundaryNavigation_usesOnlyPhraseLimits() {
        val sentencePhrases = PhraseTimeline.phrasesForSentence(phrases, 10L)

        assertEquals(
            1_000L,
            PhraseTimeline.previousBoundaryTime(sentencePhrases, positionMs = 1_200L)
        )
        assertEquals(
            1_700L,
            PhraseTimeline.nextBoundaryTime(sentencePhrases, positionMs = 1_200L)
        )
        assertNull(PhraseTimeline.previousBoundaryTime(sentencePhrases, 0L))
        assertNull(PhraseTimeline.nextBoundaryTime(sentencePhrases, 1_700L))
    }

    @Test
    fun boundaryBounds_allowOuterEdgesBeyondTheCurrentSentenceLimits() {
        val sentencePhrases = PhraseTimeline.phrasesForSentence(phrases, 10L)

        assertEquals(
            20L..1_000L,
            PhraseTimeline.endBoundaryBounds(sentencePhrases, 1L, 2_000L, 20L)
        )
        assertEquals(
            1_000L..1_680L,
            PhraseTimeline.startBoundaryBounds(sentencePhrases, 2L, -200L, 20L)
        )
    }

    @Test
    fun sharedBoundaryBounds_preserveBothPhraseDurations() {
        val sentencePhrases = PhraseTimeline.phrasesForSentence(phrases, 10L)

        assertEquals(
            20L..1_680L,
            PhraseTimeline.sharedBoundaryBounds(sentencePhrases, 1L, 2L, 20L)
        )
    }

    private fun phrase(
        id: Long,
        sentenceId: Long,
        start: Long,
        end: Long,
        position: Int
    ) = Phrase(
        id = id,
        sentenceId = sentenceId,
        transcriptionText = "Frase $id",
        translationText = null,
        startTimeMs = start,
        endTimeMs = end,
        position = position
    )
}
