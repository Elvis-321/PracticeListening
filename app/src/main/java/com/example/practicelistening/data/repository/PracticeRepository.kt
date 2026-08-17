package com.example.practicelistening.data.repository

import com.example.practicelistening.data.local.ListeningContentDao
import com.example.practicelistening.domain.model.ListeningContent
import com.example.practicelistening.domain.model.AudioWord
import com.example.practicelistening.domain.model.Phrase
import com.example.practicelistening.domain.model.Sentence
import com.example.practicelistening.domain.timeline.SentenceTimingPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class PracticeContent(
    val content: ListeningContent?,
    val sentences: List<Sentence>,
    val phrases: List<Phrase>,
    val words: List<AudioWord>
)

class PracticeRepository(
    private val dao: ListeningContentDao
) {
    fun observePractice(contentId: Long): Flow<PracticeContent> = combine(
        dao.observeContent(contentId),
        dao.observeSentences(contentId),
        dao.observePhrases(contentId),
        dao.observeWords(contentId)
    ) { content, sentences, phrases, words ->
        PracticeContent(
            content = content?.toDomain(),
            sentences = sentences.map { it.toDomain() }.sortedWith(SENTENCE_ORDER),
            phrases = phrases.map { it.toDomain() }.sortedWith(PHRASE_ORDER),
            words = words.map { it.toDomain() }.sortedWith(WORD_ORDER)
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

    suspend fun splitPhrase(phraseId: Long, splitTimeMs: Long): Boolean {
        return dao.splitPhrase(
            phraseId = phraseId,
            splitTimeMs = splitTimeMs,
            minimumPhraseDurationMs =
                SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS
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
                SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS,
            minimumPhraseDurationMs =
                SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS,
            minimumWordDurationMs = SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS
        )
    }

    suspend fun moveSentenceEnd(sentenceId: Long, timeMs: Long): Boolean {
        return dao.moveSentenceEnd(
            sentenceId = sentenceId,
            requestedTimeMs = timeMs,
            minimumSentenceDurationMs =
                SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS,
            minimumPhraseDurationMs =
                SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS,
            minimumWordDurationMs = SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS
        )
    }

    suspend fun moveSentenceStart(sentenceId: Long, timeMs: Long): Boolean {
        return dao.moveSentenceStart(
            sentenceId = sentenceId,
            requestedTimeMs = timeMs,
            minimumSentenceDurationMs =
                SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS,
            minimumPhraseDurationMs =
                SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS,
            minimumWordDurationMs = SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS
        )
    }

    suspend fun movePhraseBoundary(
        endingPhraseId: Long,
        startingPhraseId: Long,
        timeMs: Long
    ): Boolean {
        return dao.movePhraseBoundary(
            endingPhraseId = endingPhraseId,
            startingPhraseId = startingPhraseId,
            requestedTimeMs = timeMs,
            minimumPhraseDurationMs =
                SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS,
            minimumWordDurationMs = SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS
        )
    }

    suspend fun movePhraseEnd(phraseId: Long, timeMs: Long): Boolean {
        return dao.movePhraseEnd(
            phraseId = phraseId,
            requestedTimeMs = timeMs,
            minimumSentenceDurationMs =
                SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS,
            minimumPhraseDurationMs =
                SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS,
            minimumWordDurationMs = SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS
        )
    }

    suspend fun movePhraseStart(phraseId: Long, timeMs: Long): Boolean {
        return dao.movePhraseStart(
            phraseId = phraseId,
            requestedTimeMs = timeMs,
            minimumSentenceDurationMs =
                SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS,
            minimumPhraseDurationMs =
                SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS,
            minimumWordDurationMs = SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS
        )
    }

    suspend fun moveWordBoundary(
        endingWordId: Long,
        startingWordId: Long,
        timeMs: Long
    ): Boolean {
        return dao.moveWordBoundary(
            endingWordId = endingWordId,
            startingWordId = startingWordId,
            requestedTimeMs = timeMs,
            minimumWordDurationMs = SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS
        )
    }

    suspend fun moveWordEnd(wordId: Long, timeMs: Long): Boolean {
        return dao.moveWordEnd(
            wordId = wordId,
            requestedTimeMs = timeMs,
            minimumSentenceDurationMs =
                SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS,
            minimumPhraseDurationMs =
                SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS,
            minimumWordDurationMs = SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS
        )
    }

    suspend fun moveWordStart(wordId: Long, timeMs: Long): Boolean {
        return dao.moveWordStart(
            wordId = wordId,
            requestedTimeMs = timeMs,
            minimumSentenceDurationMs =
                SentenceTimingPolicy.MINIMUM_SENTENCE_DURATION_MS,
            minimumPhraseDurationMs =
                SentenceTimingPolicy.MINIMUM_PHRASE_DURATION_MS,
            minimumWordDurationMs = SentenceTimingPolicy.MINIMUM_WORD_DURATION_MS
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
        val WORD_ORDER = compareBy<AudioWord> { it.startTimeMs }
            .thenBy { it.endTimeMs }
            .thenBy { it.position }
            .thenBy { it.id }
    }
}
