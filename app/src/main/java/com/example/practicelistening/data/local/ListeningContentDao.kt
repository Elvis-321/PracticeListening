package com.example.practicelistening.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ListeningContentDao {
    @Query("SELECT * FROM listening_contents ORDER BY id DESC")
    fun observeAll(): Flow<List<ListeningContentEntity>>

    @Query("SELECT * FROM listening_contents")
    suspend fun getAll(): List<ListeningContentEntity>

    @Query("SELECT * FROM listening_contents WHERE id = :contentId LIMIT 1")
    fun observeContent(contentId: Long): Flow<ListeningContentEntity?>

    @Query("SELECT * FROM listening_contents WHERE id = :contentId LIMIT 1")
    suspend fun getContent(contentId: Long): ListeningContentEntity?

    @Query("SELECT * FROM sentences WHERE contentId = :contentId ORDER BY position")
    fun observeSentences(contentId: Long): Flow<List<SentenceEntity>>

    @Query(
        """
        SELECT phrases.*
        FROM phrases
        INNER JOIN sentences ON sentences.id = phrases.sentenceId
        WHERE sentences.contentId = :contentId
        ORDER BY sentences.position, phrases.position
        """
    )
    fun observePhrases(contentId: Long): Flow<List<PhraseEntity>>

    @Query(
        """
        SELECT audio_words.*
        FROM audio_words
        INNER JOIN phrases ON phrases.id = audio_words.phraseId
        INNER JOIN sentences ON sentences.id = phrases.sentenceId
        WHERE sentences.contentId = :contentId
        ORDER BY sentences.position, phrases.position, audio_words.position
        """
    )
    fun observeWords(contentId: Long): Flow<List<AudioWordEntity>>

    @Query("SELECT * FROM sentences WHERE contentId = :contentId ORDER BY position")
    suspend fun getSentences(contentId: Long): List<SentenceEntity>

    @Query("SELECT * FROM sentences WHERE id = :sentenceId LIMIT 1")
    suspend fun getSentence(sentenceId: Long): SentenceEntity?

    @Query("SELECT * FROM phrases WHERE sentenceId = :sentenceId ORDER BY position")
    suspend fun getPhrases(sentenceId: Long): List<PhraseEntity>

    @Query("SELECT * FROM phrases WHERE id = :phraseId LIMIT 1")
    suspend fun getPhrase(phraseId: Long): PhraseEntity?

    @Query("SELECT * FROM audio_words WHERE phraseId = :phraseId ORDER BY position")
    suspend fun getWords(phraseId: Long): List<AudioWordEntity>

    @Query("SELECT * FROM audio_words WHERE id = :wordId LIMIT 1")
    suspend fun getWord(wordId: Long): AudioWordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContent(content: ListeningContentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSentence(sentence: SentenceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhrase(phrase: PhraseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWords(words: List<AudioWordEntity>): List<Long>

    @Transaction
    suspend fun insertContentWithInitialSentence(
        content: ListeningContentEntity
    ): Long {
        val contentId = insertContent(content)
        val sentenceId = insertSentence(
            SentenceEntity(
                contentId = contentId,
                originalText = "",
                translatedText = "",
                startTimeMs = 0L,
                endTimeMs = content.durationMs,
                position = 0
            )
        )
        insertPhrase(
            PhraseEntity(
                sentenceId = sentenceId,
                transcriptionText = "",
                startTimeMs = 0L,
                endTimeMs = content.durationMs,
                position = 0
            )
        )
        return contentId
    }

    @Transaction
    suspend fun insertNormalizedContent(
        content: ListeningContentEntity,
        sentences: List<NormalizedSentenceDraft>
    ): Long {
        require(sentences.isNotEmpty()) {
            "El contenido normalizado debe tener al menos una oración"
        }
        val contentId = insertContent(content)
        sentences.forEach { sentence ->
            val sentenceId = insertSentence(
                SentenceEntity(
                    contentId = contentId,
                    originalText = sentence.originalText,
                    translatedText = sentence.translatedText,
                    isHighlighted = sentence.isHighlighted,
                    startTimeMs = sentence.startTimeMs,
                    endTimeMs = sentence.endTimeMs,
                    position = sentence.position
                )
            )
            sentence.phrases.forEach { phrase ->
                val phraseId = insertPhrase(
                    PhraseEntity(
                        sentenceId = sentenceId,
                        transcriptionText = phrase.transcriptionText,
                        translationText = phrase.translationText,
                        startTimeMs = phrase.startTimeMs,
                        endTimeMs = phrase.endTimeMs,
                        position = phrase.position
                    )
                )
                if (phrase.words.isNotEmpty()) {
                    insertWords(
                        phrase.words.map { word ->
                            AudioWordEntity(
                                phraseId = phraseId,
                                transcriptionText = word.transcriptionText,
                                startTimeMs = word.startTimeMs,
                                endTimeMs = word.endTimeMs,
                                position = word.position,
                                confidence = word.confidence
                            )
                        }
                    )
                }
            }
        }
        return contentId
    }

    @Update
    suspend fun updateContent(content: ListeningContentEntity)

    @Update
    suspend fun updateSentence(sentence: SentenceEntity)

    @Update
    suspend fun updatePhrase(phrase: PhraseEntity)

    @Update
    suspend fun updateWord(word: AudioWordEntity)

    @Delete
    suspend fun deleteContent(content: ListeningContentEntity)

    @Delete
    suspend fun deleteSentence(sentence: SentenceEntity)

    @Query("UPDATE sentences SET endTimeMs = :endTimeMs WHERE id = :sentenceId")
    suspend fun updateSentenceEndValue(sentenceId: Long, endTimeMs: Long)

    @Query("UPDATE sentences SET startTimeMs = :startTimeMs WHERE id = :sentenceId")
    suspend fun updateSentenceStartValue(sentenceId: Long, startTimeMs: Long)

    @Query("UPDATE audio_words SET endTimeMs = :endTimeMs WHERE id = :wordId")
    suspend fun updateWordEndValue(wordId: Long, endTimeMs: Long)

    @Query("UPDATE audio_words SET startTimeMs = :startTimeMs WHERE id = :wordId")
    suspend fun updateWordStartValue(wordId: Long, startTimeMs: Long)

    @Query(
        """
        UPDATE sentences
        SET originalText = :originalText,
            translatedText = :translatedText,
            isHighlighted = :isHighlighted
        WHERE id = :sentenceId
        """
    )
    suspend fun updateSentenceDetailsValue(
        sentenceId: Long,
        originalText: String,
        translatedText: String,
        isHighlighted: Boolean
    )

    @Transaction
    suspend fun updateSentenceDetails(
        sentenceId: Long,
        originalText: String,
        translatedText: String,
        isHighlighted: Boolean
    ) {
        updateSentenceDetailsValue(
            sentenceId = sentenceId,
            originalText = originalText,
            translatedText = translatedText,
            isHighlighted = isHighlighted
        )
        getPhrases(sentenceId).singleOrNull()?.let { phrase ->
            updatePhrase(
                phrase.copy(
                    transcriptionText = originalText,
                    translationText = translatedText.ifEmpty { null }
                )
            )
        }
    }

    @Transaction
    suspend fun moveSentenceBoundary(
        leftSentenceId: Long,
        rightSentenceId: Long,
        requestedTimeMs: Long,
        minimumSentenceDurationMs: Long
    ): Boolean {
        val leftSentence = getSentence(leftSentenceId) ?: return false
        val rightSentence = getSentence(rightSentenceId) ?: return false
        val areAdjacent = leftSentence.contentId == rightSentence.contentId &&
            rightSentence.position == leftSentence.position + 1
        if (!areAdjacent) return false

        val minimumTime = leftSentence.startTimeMs + minimumSentenceDurationMs
        val maximumTime = rightSentence.endTimeMs - minimumSentenceDurationMs
        if (minimumTime > maximumTime) return false

        val boundaryTimeMs = requestedTimeMs.coerceIn(minimumTime, maximumTime)
        val leftPhrases = getPhrases(leftSentence.id)
        val rightPhrases = getPhrases(rightSentence.id)
        val leftEdgePhrase = leftPhrases.lastOrNull()
        val rightEdgePhrase = rightPhrases.firstOrNull()

        val wouldCrossLeftPhrase = leftEdgePhrase != null && (
            boundaryTimeMs <= leftEdgePhrase.startTimeMs ||
                leftPhrases.dropLast(1).any { it.endTimeMs > boundaryTimeMs }
            )
        val wouldCrossRightPhrase = rightEdgePhrase != null && (
            boundaryTimeMs >= rightEdgePhrase.endTimeMs ||
                rightPhrases.drop(1).any { it.startTimeMs < boundaryTimeMs }
            )
        if (wouldCrossLeftPhrase || wouldCrossRightPhrase) return false

        if (
            leftEdgePhrase != null &&
            getWords(leftEdgePhrase.id).any { it.endTimeMs > boundaryTimeMs }
        ) {
            return false
        }
        if (
            rightEdgePhrase != null &&
            getWords(rightEdgePhrase.id).any { it.startTimeMs < boundaryTimeMs }
        ) {
            return false
        }

        updateSentenceEndValue(leftSentence.id, boundaryTimeMs)
        updateSentenceStartValue(rightSentence.id, boundaryTimeMs)
        leftEdgePhrase?.let {
            updatePhrase(it.copy(endTimeMs = boundaryTimeMs))
        }
        rightEdgePhrase?.let {
            updatePhrase(it.copy(startTimeMs = boundaryTimeMs))
        }
        return true
    }

    @Transaction
    suspend fun moveSentenceEnd(
        sentenceId: Long,
        requestedTimeMs: Long,
        minimumSentenceDurationMs: Long
    ): Boolean {
        val sentence = getSentence(sentenceId) ?: return false
        val content = getContent(sentence.contentId) ?: return false
        val sentences = getSentences(sentence.contentId)
        val sentenceIndex = sentences.indexOfFirst { it.id == sentence.id }
        if (sentenceIndex < 0) return false

        val minimumTime = sentence.startTimeMs + minimumSentenceDurationMs
        val maximumTime = sentences.getOrNull(sentenceIndex + 1)?.startTimeMs
            ?: content.durationMs
        if (minimumTime > maximumTime) return false
        val boundaryTimeMs = requestedTimeMs.coerceIn(minimumTime, maximumTime)

        val phrases = getPhrases(sentence.id)
        val edgePhrase = phrases.lastOrNull()
        val wouldCrossPhrase = edgePhrase != null && (
            boundaryTimeMs <= edgePhrase.startTimeMs ||
                phrases.dropLast(1).any { it.endTimeMs > boundaryTimeMs }
            )
        if (wouldCrossPhrase) return false
        if (
            edgePhrase != null &&
            getWords(edgePhrase.id).any { it.endTimeMs > boundaryTimeMs }
        ) {
            return false
        }

        updateSentenceEndValue(sentence.id, boundaryTimeMs)
        edgePhrase?.let { updatePhrase(it.copy(endTimeMs = boundaryTimeMs)) }
        return true
    }

    @Transaction
    suspend fun moveSentenceStart(
        sentenceId: Long,
        requestedTimeMs: Long,
        minimumSentenceDurationMs: Long
    ): Boolean {
        val sentence = getSentence(sentenceId) ?: return false
        val sentences = getSentences(sentence.contentId)
        val sentenceIndex = sentences.indexOfFirst { it.id == sentence.id }
        if (sentenceIndex < 0) return false

        val minimumTime = sentences.getOrNull(sentenceIndex - 1)?.endTimeMs ?: 0L
        val maximumTime = sentence.endTimeMs - minimumSentenceDurationMs
        if (minimumTime > maximumTime) return false
        val boundaryTimeMs = requestedTimeMs.coerceIn(minimumTime, maximumTime)

        val phrases = getPhrases(sentence.id)
        val edgePhrase = phrases.firstOrNull()
        val wouldCrossPhrase = edgePhrase != null && (
            boundaryTimeMs >= edgePhrase.endTimeMs ||
                phrases.drop(1).any { it.startTimeMs < boundaryTimeMs }
            )
        if (wouldCrossPhrase) return false
        if (
            edgePhrase != null &&
            getWords(edgePhrase.id).any { it.startTimeMs < boundaryTimeMs }
        ) {
            return false
        }

        updateSentenceStartValue(sentence.id, boundaryTimeMs)
        edgePhrase?.let { updatePhrase(it.copy(startTimeMs = boundaryTimeMs)) }
        return true
    }

    @Transaction
    suspend fun moveWordBoundary(
        endingWordId: Long,
        startingWordId: Long,
        requestedTimeMs: Long,
        minimumWordDurationMs: Long
    ): Boolean {
        val endingWord = getWord(endingWordId) ?: return false
        val startingWord = getWord(startingWordId) ?: return false
        val areAdjacent = endingWord.phraseId == startingWord.phraseId &&
            startingWord.position == endingWord.position + 1
        if (!areAdjacent) return false

        val minimumTime = endingWord.startTimeMs + minimumWordDurationMs
        val maximumTime = startingWord.endTimeMs - minimumWordDurationMs
        if (minimumTime > maximumTime) return false
        val boundaryTimeMs = requestedTimeMs.coerceIn(minimumTime, maximumTime)
        updateWordEndValue(endingWord.id, boundaryTimeMs)
        updateWordStartValue(startingWord.id, boundaryTimeMs)
        return true
    }

    @Transaction
    suspend fun moveWordEnd(
        wordId: Long,
        requestedTimeMs: Long,
        minimumWordDurationMs: Long
    ): Boolean {
        val word = getWord(wordId) ?: return false
        val phrase = getPhrase(word.phraseId) ?: return false
        val words = getWords(word.phraseId)
        val index = words.indexOfFirst { it.id == word.id }
        if (index < 0) return false
        val minimumTime = word.startTimeMs + minimumWordDurationMs
        val maximumTime = words.getOrNull(index + 1)?.startTimeMs
            ?: phrase.endTimeMs
        if (minimumTime > maximumTime) return false
        updateWordEndValue(
            word.id,
            requestedTimeMs.coerceIn(minimumTime, maximumTime)
        )
        return true
    }

    @Transaction
    suspend fun moveWordStart(
        wordId: Long,
        requestedTimeMs: Long,
        minimumWordDurationMs: Long
    ): Boolean {
        val word = getWord(wordId) ?: return false
        val phrase = getPhrase(word.phraseId) ?: return false
        val words = getWords(word.phraseId)
        val index = words.indexOfFirst { it.id == word.id }
        if (index < 0) return false
        val minimumTime = words.getOrNull(index - 1)?.endTimeMs
            ?: phrase.startTimeMs
        val maximumTime = word.endTimeMs - minimumWordDurationMs
        if (minimumTime > maximumTime) return false
        updateWordStartValue(
            word.id,
            requestedTimeMs.coerceIn(minimumTime, maximumTime)
        )
        return true
    }

    @Query(
        "UPDATE sentences SET position = -position - 1 " +
            "WHERE contentId = :contentId AND position > :removedPosition"
    )
    suspend fun markSentencePositionsForCompaction(
        contentId: Long,
        removedPosition: Int
    )

    @Query(
        "UPDATE sentences SET position = -position - 2 " +
            "WHERE contentId = :contentId AND position < 0"
    )
    suspend fun restoreCompactedSentencePositions(contentId: Long)

    suspend fun compactSentencePositions(contentId: Long, removedPosition: Int) {
        markSentencePositionsForCompaction(contentId, removedPosition)
        restoreCompactedSentencePositions(contentId)
    }

    @Query(
        """
        UPDATE phrases
        SET sentenceId = :targetSentenceId,
            position = position + :positionOffset
        WHERE sentenceId = :sourceSentenceId
        """
    )
    suspend fun movePhrasesToSentence(
        sourceSentenceId: Long,
        targetSentenceId: Long,
        positionOffset: Int
    )

    @Transaction
    suspend fun mergeSentenceBoundary(
        leftSentenceId: Long,
        rightSentenceId: Long
    ): Boolean {
        val leftSentence = getSentence(leftSentenceId) ?: return false
        val rightSentence = getSentence(rightSentenceId) ?: return false
        val areAdjacent = leftSentence.contentId == rightSentence.contentId &&
            rightSentence.position == leftSentence.position + 1 &&
            leftSentence.endTimeMs == rightSentence.startTimeMs
        if (!areAdjacent) return false

        val mergedSentence = leftSentence.copy(
            endTimeMs = rightSentence.endTimeMs,
            originalText = mergeSentenceText(
                leftSentence.originalText,
                rightSentence.originalText
            ),
            translatedText = mergeSentenceText(
                leftSentence.translatedText,
                rightSentence.translatedText
            ),
            isHighlighted = leftSentence.isHighlighted ||
                rightSentence.isHighlighted
        )
        val leftPhrases = getPhrases(leftSentence.id)
        val rightPhrases = getPhrases(rightSentence.id)

        updateSentence(mergedSentence)
        if (rightPhrases.isNotEmpty()) {
            val nextPosition = (leftPhrases.maxOfOrNull { it.position } ?: -1) + 1
            movePhrasesToSentence(
                sourceSentenceId = rightSentence.id,
                targetSentenceId = leftSentence.id,
                positionOffset = nextPosition
            )
        } else if (leftPhrases.isEmpty()) {
            insertPhrase(
                PhraseEntity(
                    sentenceId = leftSentence.id,
                    transcriptionText = mergedSentence.originalText,
                    translationText = mergedSentence.translatedText.ifEmpty { null },
                    startTimeMs = mergedSentence.startTimeMs,
                    endTimeMs = mergedSentence.endTimeMs,
                    position = 0
                )
            )
        }
        deleteSentence(rightSentence)
        compactSentencePositions(
            contentId = leftSentence.contentId,
            removedPosition = rightSentence.position
        )
        return true
    }

    @Query(
        "UPDATE sentences SET position = -position - 1 " +
            "WHERE contentId = :contentId AND position > :position"
    )
    suspend fun markSentencePositionsForShift(contentId: Long, position: Int)

    @Query(
        "UPDATE sentences SET position = -position " +
            "WHERE contentId = :contentId AND position < 0"
    )
    suspend fun restoreShiftedSentencePositions(contentId: Long)

    suspend fun shiftSentencePositions(contentId: Long, position: Int) {
        markSentencePositionsForShift(contentId, position)
        restoreShiftedSentencePositions(contentId)
    }

    @Transaction
    suspend fun splitSentence(
        contentId: Long,
        splitTimeMs: Long,
        minimumSentenceDurationMs: Long
    ): Boolean {
        val sentence = getSentences(contentId).firstOrNull {
            splitTimeMs > it.startTimeMs && splitTimeMs < it.endTimeMs
        } ?: return false
        val leftDurationMs = splitTimeMs - sentence.startTimeMs
        val rightDurationMs = sentence.endTimeMs - splitTimeMs
        if (
            leftDurationMs < minimumSentenceDurationMs ||
            rightDurationMs < minimumSentenceDurationMs
        ) {
            return false
        }

        val phrases = getPhrases(sentence.id)
        val wordsByPhrase = mutableMapOf<Long, List<AudioWordEntity>>()
        for (phrase in phrases) {
            val words = getWords(phrase.id)
            if (
                words.any {
                    it.startTimeMs < splitTimeMs && it.endTimeMs > splitTimeMs
                }
            ) {
                return false
            }
            wordsByPhrase[phrase.id] = words
        }

        updateSentenceEndValue(sentence.id, splitTimeMs)
        shiftSentencePositions(contentId, sentence.position)
        val rightSentenceId = insertSentence(
            sentence.copy(
                id = 0,
                contentId = contentId,
                startTimeMs = splitTimeMs,
                endTimeMs = sentence.endTimeMs,
                position = sentence.position + 1
            )
        )

        var leftHasPhrase = false
        var rightPhrasePosition = 0
        for (phrase in phrases) {
            when {
                phrase.endTimeMs <= splitTimeMs -> {
                    leftHasPhrase = true
                }
                phrase.startTimeMs >= splitTimeMs -> {
                    updatePhrase(
                        phrase.copy(
                            sentenceId = rightSentenceId,
                            position = rightPhrasePosition++
                        )
                    )
                }
                else -> {
                    leftHasPhrase = true
                    updatePhrase(phrase.copy(endTimeMs = splitTimeMs))
                    val rightPhraseId = insertPhrase(
                        phrase.copy(
                            id = 0,
                            sentenceId = rightSentenceId,
                            startTimeMs = splitTimeMs,
                            position = rightPhrasePosition++
                        )
                    )
                    val words = wordsByPhrase.getValue(phrase.id)
                    val leftWords = words.filter { it.endTimeMs <= splitTimeMs }
                    val rightWords = words.filter { it.startTimeMs >= splitTimeMs }
                    leftWords.forEachIndexed { index, word ->
                        if (word.position != index) {
                            updateWord(word.copy(position = index))
                        }
                    }
                    rightWords.forEachIndexed { index, word ->
                        updateWord(
                            word.copy(
                                phraseId = rightPhraseId,
                                position = index
                            )
                        )
                    }
                }
            }
        }

        if (!leftHasPhrase) {
            insertPhrase(
                PhraseEntity(
                    sentenceId = sentence.id,
                    transcriptionText = sentence.originalText,
                    translationText = sentence.translatedText.ifEmpty { null },
                    startTimeMs = sentence.startTimeMs,
                    endTimeMs = splitTimeMs,
                    position = 0
                )
            )
        }
        if (rightPhrasePosition == 0) {
            insertPhrase(
                PhraseEntity(
                    sentenceId = rightSentenceId,
                    transcriptionText = sentence.originalText,
                    translationText = sentence.translatedText.ifEmpty { null },
                    startTimeMs = splitTimeMs,
                    endTimeMs = sentence.endTimeMs,
                    position = 0
                )
            )
        }
        return true
    }

    private fun mergeSentenceText(leftText: String, rightText: String): String {
        return listOf(leftText.trim(), rightText.trim())
            .filter { it.isNotEmpty() }
            .joinToString(separator = "\n")
    }
}
