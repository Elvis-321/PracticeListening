package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.Sentence
import org.junit.Assert.assertEquals
import org.junit.Test

class SentenceFilterTest {
    private val sentences = listOf(
        sentence(id = 1L, highlighted = false),
        sentence(id = 2L, highlighted = true),
        sentence(id = 3L, highlighted = false)
    )

    @Test
    fun all_keepsEverySentence() {
        assertEquals(listOf(1L, 2L, 3L), SentenceFilter.All.apply(sentences).map { it.id })
    }

    @Test
    fun highlighted_keepsOnlyStarredSentences() {
        assertEquals(listOf(2L), SentenceFilter.Highlighted.apply(sentences).map { it.id })
    }

    @Test
    fun notHighlighted_excludesStarredSentences() {
        assertEquals(
            listOf(1L, 3L),
            SentenceFilter.NotHighlighted.apply(sentences).map { it.id }
        )
    }

    @Test
    fun highlighted_findsFirstMatchingSentenceAfterCurrent() {
        assertEquals(
            2L,
            SentenceFilter.Highlighted.firstMatchAfter(
                sentences = sentences,
                currentSentence = sentences[0]
            )?.id
        )
    }

    @Test
    fun notHighlighted_skipsCurrentAndFindsFollowingMatch() {
        assertEquals(
            3L,
            SentenceFilter.NotHighlighted.firstMatchAfter(
                sentences = sentences,
                currentSentence = sentences[1]
            )?.id
        )
    }

    @Test
    fun filterReportsWhetherCurrentSentenceRemainsVisible() {
        assertEquals(true, SentenceFilter.Highlighted.includes(sentences[1]))
        assertEquals(false, SentenceFilter.Highlighted.includes(sentences[0]))
        assertEquals(true, SentenceFilter.All.includes(sentences[0]))
    }

    @Test
    fun currentSentenceCanOnlyPlayWhenItRemainsVisible() {
        val visibleState = PracticeUiState(
            sentences = sentences,
            sentenceFilter = SentenceFilter.Highlighted,
            activeSentenceId = 2L,
            isPrepared = true
        )
        val hiddenState = visibleState.copy(activeSentenceId = 1L)
        val emptyState = visibleState.copy(
            sentences = sentences.map { it.copy(isHighlighted = false) }
        )

        assertEquals(true, visibleState.canPlayCurrentSentence)
        assertEquals(false, hiddenState.canPlayCurrentSentence)
        assertEquals(false, emptyState.canPlayCurrentSentence)
    }

    private fun sentence(id: Long, highlighted: Boolean) = Sentence(
        id = id,
        contentId = 1L,
        originalText = "",
        translatedText = "",
        isHighlighted = highlighted,
        startTimeMs = (id - 1L) * 1_000L,
        endTimeMs = id * 1_000L,
        position = id.toInt() - 1
    )
}
