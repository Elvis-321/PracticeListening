package com.example.practicelistening.data.repository

import com.example.practicelistening.data.local.ListeningContentDao
import com.example.practicelistening.domain.model.ListeningContent
import com.example.practicelistening.domain.model.Phrase
import com.example.practicelistening.domain.model.Sentence
import com.example.practicelistening.domain.timeline.SentenceTimingPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class PracticeContent(
    val content: ListeningContent?,
    val sentences: List<Sentence>,
    val phrases: List<Phrase>
)

class PracticeRepository(
    private val dao: ListeningContentDao
) {
    fun observePractice(contentId: Long): Flow<PracticeContent> = combine(
        dao.observeContent(contentId),
        dao.observeSentences(contentId),
        dao.observePhrases(contentId)
    ) { content, sentences, phrases ->
        PracticeContent(
            content = content?.toDomain(),
            sentences = sentences.map { it.toDomain() }.sortedWith(SENTENCE_ORDER),
            phrases = phrases.map { it.toDomain() }.sortedWith(PHRASE_ORDER)
        )
    }

    suspend fun splitSentence(contentId: Long, splitTimeMs: Long): Boolean {
        return dao.splitSentence(
            contentId = contentId,
            splitTimeMs = splitTimeMs,
            minimumSentenceDurationMs =
                SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS
        )
    }

    suspend fun moveSentenceBoundary(
        leftSentenceId: Long,
        rightSentenceId: Long,
        timeMs: Long
    ): Boolean {
        return dao.moveSentenceBoundary(
            leftSentenceId = leftSentenceId,
            rightSentenceId = rightSentenceId,
            requestedTimeMs = timeMs,
            minimumSentenceDurationMs =
                SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS
        )
    }

    suspend fun moveSentenceEnd(sentenceId: Long, timeMs: Long): Boolean {
        return dao.moveSentenceEnd(
            sentenceId = sentenceId,
            requestedTimeMs = timeMs,
            minimumSentenceDurationMs =
                SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS
        )
    }

    suspend fun moveSentenceStart(sentenceId: Long, timeMs: Long): Boolean {
        return dao.moveSentenceStart(
            sentenceId = sentenceId,
            requestedTimeMs = timeMs,
            minimumSentenceDurationMs =
                SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS
        )
    }

    suspend fun mergeSentenceBoundary(
        leftSentenceId: Long,
        rightSentenceId: Long
    ): Boolean {
        return dao.mergeSentenceBoundary(
            leftSentenceId = leftSentenceId,
            rightSentenceId = rightSentenceId
        )
    }

    suspend fun updateSentenceDetails(
        sentenceId: Long,
        originalText: String,
        translatedText: String,
        isHighlighted: Boolean
    ) {
        dao.updateSentenceDetails(
            sentenceId = sentenceId,
            originalText = originalText,
            translatedText = translatedText,
            isHighlighted = isHighlighted
        )
    }

    private companion object {
        val SENTENCE_ORDER = compareBy<Sentence> { it.startTimeMs }
            .thenBy { it.endTimeMs }
            .thenBy { it.position }
            .thenBy { it.id }
        val PHRASE_ORDER = compareBy<Phrase> { it.startTimeMs }
            .thenBy { it.endTimeMs }
            .thenBy { it.position }
            .thenBy { it.id }
    }
}
