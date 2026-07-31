package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.Phrase
import com.example.practicelistening.domain.model.AudioWord
import com.example.practicelistening.domain.model.Sentence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticePhraseStateTest {
    @Test
    fun activeSentencePhrases_exposesOnlyPhrasesFromCurrentParentInOrder() {
        val state = phraseState()

        assertEquals(listOf(101L, 102L), state.activeSentencePhrases.map { it.id })
    }

    @Test
    fun phraseLevel_canPlayOnlyAnActivePhraseFromCurrentParent() {
        val state = phraseState()

        assertTrue(state.canPlayCurrentSentence)
        assertFalse(state.copy(activePhraseId = 201L).canPlayCurrentSentence)
        assertFalse(state.copy(isPrepared = false).canPlayCurrentSentence)
    }

    @Test
    fun wordLevel_canPlayOnlyAnActiveWordFromCurrentPhrase() {
        val state = phraseState().copy(
            practiceLevel = PracticeLevel.Word,
            activeWordId = 1_001L
        )

        assertTrue(state.canPlayCurrentSentence)
        assertFalse(state.copy(activeWordId = 2_001L).canPlayCurrentSentence)
        assertFalse(state.copy(isPrepared = false).canPlayCurrentSentence)
    }

    @Test
    fun activePhraseWords_exposesOnlyWordsFromCurrentPhraseInOrder() {
        val state = phraseState()

        assertEquals(listOf(1_001L, 1_002L), state.activePhraseWords.map { it.id })
    }

    private fun phraseState() = PracticeUiState(
        sentences = listOf(
            sentence(id = 1L, start = 0L, end = 3_000L, position = 0),
            sentence(id = 2L, start = 3_000L, end = 6_000L, position = 1)
        ),
        phrases = listOf(
            phrase(102L, 1L, start = 1_500L, end = 3_000L, position = 1),
            phrase(201L, 2L, start = 3_000L, end = 6_000L, position = 0),
            phrase(101L, 1L, start = 0L, end = 1_500L, position = 0)
        ),
        words = listOf(
            word(1_002L, 101L, 700L, 1_200L, 1),
            word(2_001L, 201L, 3_000L, 3_500L, 0),
            word(1_001L, 101L, 100L, 600L, 0)
        ),
        practiceLevel = PracticeLevel.Phrase,
        activeSentenceId = 1L,
        activePhraseId = 101L,
        isPrepared = true
    )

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

    private fun phrase(
        id: Long,
        sentenceId: Long,
        start: Long,
        end: Long,
        position: Int
    ) = Phrase(
        id = id,
        sentenceId = sentenceId,
        transcriptionText = "",
        translationText = null,
        startTimeMs = start,
        endTimeMs = end,
        position = position
    )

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
