package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.Phrase
import com.example.practicelistening.domain.model.Sentence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhraseBoundaryResetTargetTest {
    @Test
    fun outerTarget_waitsForTheParentSentenceUpdate() {
        val target = PhraseBoundaryResetTarget(
            endingPhraseId = null,
            startingPhraseId = 1L,
            boundaryTimeMs = 80L,
            expectedSentenceStartId = 10L
        )
        val phrases = listOf(phrase(start = 80L, end = 900L))

        assertNull(target.resolve(phrases, listOf(sentence(start = 100L, end = 900L))))
        assertEquals(
            1L,
            target.resolve(phrases, listOf(sentence(start = 80L, end = 900L)))?.id
        )
    }

    private fun phrase(start: Long, end: Long) = Phrase(
        id = 1L,
        sentenceId = 10L,
        transcriptionText = "Phrase",
        translationText = null,
        startTimeMs = start,
        endTimeMs = end,
        position = 0
    )

    private fun sentence(start: Long, end: Long) = Sentence(
        id = 10L,
        contentId = 20L,
        originalText = "",
        translatedText = "",
        isHighlighted = false,
        startTimeMs = start,
        endTimeMs = end,
        position = 0
    )
}
