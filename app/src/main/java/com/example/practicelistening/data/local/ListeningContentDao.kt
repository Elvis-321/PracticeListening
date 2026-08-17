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

    @Query("UPDATE phrases SET endTimeMs = :endTimeMs WHERE id = :phraseId")
    suspend fun updatePhraseEndValue(phraseId: Long, endTimeMs: Long)

    @Query("UPDATE phrases SET startTimeMs = :startTimeMs WHERE id = :phraseId")
    suspend fun updatePhraseStartValue(phraseId: Long, startTimeMs: Long)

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
        minimumSentenceDurationMs: Long,
        minimumPhraseDurationMs: Long,
        minimumWordDurationMs: Long
    ): Boolean {
        val leftSentence = getSentence(leftSentenceId) ?: return false
        val rightSentence = getSentence(rightSentenceId) ?: return false
        val areAdjacent = leftSentence.contentId == rightSentence.contentId &&
            rightSentence.position == leftSentence.position + 1
        if (!areAdjacent) return false

        val leftPhrases = getPhrases(leftSentence.id)
        val rightPhrases = getPhrases(rightSentence.id)
        val leftEdgePhrase = leftPhrases.lastOrNull()
        val rightEdgePhrase = rightPhrases.firstOrNull()
        val leftWords = leftEdgePhrase?.let { getWords(it.id) }.orEmpty()
        val rightWords = rightEdgePhrase?.let { getWords(it.id) }.orEmpty()
        val leftEdgeWord = leftWords.lastOrNull()
        val rightEdgeWord = rightWords.firstOrNull()
        val minimumTime = listOfNotNull(
            leftSentence.startTimeMs + minimumSentenceDurationMs,
            leftPhrases.dropLast(1).maxOfOrNull { it.endTimeMs },
            leftEdgePhrase?.let { it.startTimeMs + minimumPhraseDurationMs },
            leftWords.dropLast(1).maxOfOrNull { it.endTimeMs },
            leftEdgeWord?.let { it.startTimeMs + minimumWordDurationMs }
        ).max()
        val maximumTime = listOfNotNull(
            rightSentence.endTimeMs - minimumSentenceDurationMs,
            rightPhrases.drop(1).minOfOrNull { it.startTimeMs },
            rightEdgePhrase?.let { it.endTimeMs - minimumPhraseDurationMs },
            rightWords.drop(1).minOfOrNull { it.startTimeMs },
            rightEdgeWord?.let { it.endTimeMs - minimumWordDurationMs }
        ).min()
        if (minimumTime > maximumTime) return false
        val boundaryTimeMs = requestedTimeMs.coerceIn(minimumTime, maximumTime)

        updateSentenceEndValue(leftSentence.id, boundaryTimeMs)
        updateSentenceStartValue(rightSentence.id, boundaryTimeMs)
        leftEdgePhrase?.let { updatePhraseEndValue(it.id, boundaryTimeMs) }
        rightEdgePhrase?.let { updatePhraseStartValue(it.id, boundaryTimeMs) }
        leftEdgeWord?.let { updateWordEndValue(it.id, boundaryTimeMs) }
        rightEdgeWord?.let { updateWordStartValue(it.id, boundaryTimeMs) }
        return true
    }

    @Transaction
    suspend fun moveSentenceEnd(
        sentenceId: Long,
        requestedTimeMs: Long,
        minimumSentenceDurationMs: Long,
        minimumPhraseDurationMs: Long,
        minimumWordDurationMs: Long
    ): Boolean {
        val sentence = getSentence(sentenceId) ?: return false
        val content = getContent(sentence.contentId) ?: return false
        val sentences = getSentences(sentence.contentId)
        val sentenceIndex = sentences.indexOfFirst { it.id == sentence.id }
        if (sentenceIndex < 0) return false

        val maximumTime = sentences.getOrNull(sentenceIndex + 1)?.startTimeMs
            ?: content.durationMs
        val phrases = getPhrases(sentence.id)
        val edgePhrase = phrases.lastOrNull()
        val words = edgePhrase?.let { getWords(it.id) }.orEmpty()
        val edgeWord = words.lastOrNull()
        val minimumTime = listOfNotNull(
            sentence.startTimeMs + minimumSentenceDurationMs,
            phrases.dropLast(1).maxOfOrNull { it.endTimeMs },
            edgePhrase?.let { it.startTimeMs + minimumPhraseDurationMs },
            words.dropLast(1).maxOfOrNull { it.endTimeMs },
            edgeWord?.let { it.startTimeMs + minimumWordDurationMs }
        ).max()
        if (minimumTime > maximumTime) return false
        val boundaryTimeMs = requestedTimeMs.coerceIn(minimumTime, maximumTime)

        updateSentenceEndValue(sentence.id, boundaryTimeMs)
        edgePhrase?.let { updatePhraseEndValue(it.id, boundaryTimeMs) }
        edgeWord?.let { updateWordEndValue(it.id, boundaryTimeMs) }
        return true
    }

    @Transaction
    suspend fun moveSentenceStart(
        sentenceId: Long,
        requestedTimeMs: Long,
        minimumSentenceDurationMs: Long,
        minimumPhraseDurationMs: Long,
        minimumWordDurationMs: Long
    ): Boolean {
        val sentence = getSentence(sentenceId) ?: return false
        val sentences = getSentences(sentence.contentId)
        val sentenceIndex = sentences.indexOfFirst { it.id == sentence.id }
        if (sentenceIndex < 0) return false

        val minimumTime = sentences.getOrNull(sentenceIndex - 1)?.endTimeMs ?: 0L
        val phrases = getPhrases(sentence.id)
        val edgePhrase = phrases.firstOrNull()
        val words = edgePhrase?.let { getWords(it.id) }.orEmpty()
        val edgeWord = words.firstOrNull()
        val maximumTime = listOfNotNull(
            sentence.endTimeMs - minimumSentenceDurationMs,
            phrases.drop(1).minOfOrNull { it.startTimeMs },
            edgePhrase?.let { it.endTimeMs - minimumPhraseDurationMs },
            words.drop(1).minOfOrNull { it.startTimeMs },
            edgeWord?.let { it.endTimeMs - minimumWordDurationMs }
        ).min()
        if (minimumTime > maximumTime) return false
        val boundaryTimeMs = requestedTimeMs.coerceIn(minimumTime, maximumTime)

        updateSentenceStartValue(sentence.id, boundaryTimeMs)
        edgePhrase?.let { updatePhraseStartValue(it.id, boundaryTimeMs) }
        edgeWord?.let { updateWordStartValue(it.id, boundaryTimeMs) }
        return true
    }

    @Transaction
    suspend fun movePhraseBoundary(
        endingPhraseId: Long,
        startingPhraseId: Long,
        requestedTimeMs: Long,
        minimumPhraseDurationMs: Long,
        minimumWordDurationMs: Long
    ): Boolean {
        val endingPhrase = getPhrase(endingPhraseId) ?: return false
        val startingPhrase = getPhrase(startingPhraseId) ?: return false
        val areAdjacent = endingPhrase.sentenceId == startingPhrase.sentenceId &&
            startingPhrase.position == endingPhrase.position + 1
        if (!areAdjacent) return false
        val endingWords = getWords(endingPhrase.id)
        val startingWords = getWords(startingPhrase.id)
        val endingWord = endingWords.lastOrNull()
        val startingWord = startingWords.firstOrNull()
        val minimumTime = listOfNotNull(
            endingPhrase.startTimeMs + minimumPhraseDurationMs,
            endingWords.dropLast(1).maxOfOrNull { it.endTimeMs },
            endingWord?.let { it.startTimeMs + minimumWordDurationMs }
        ).max()
        val maximumTime = listOfNotNull(
            startingPhrase.endTimeMs - minimumPhraseDurationMs,
            startingWords.drop(1).minOfOrNull { it.startTimeMs },
            startingWord?.let { it.endTimeMs - minimumWordDurationMs }
        ).min()
        if (minimumTime > maximumTime) return false
        val boundaryTimeMs = requestedTimeMs.coerceIn(minimumTime, maximumTime)
        updatePhraseEndValue(endingPhrase.id, boundaryTimeMs)
        updatePhraseStartValue(startingPhrase.id, boundaryTimeMs)
        endingWord?.let { updateWordEndValue(it.id, boundaryTimeMs) }
        startingWord?.let { updateWordStartValue(it.id, boundaryTimeMs) }
        return true
    }

    @Transaction
    suspend fun movePhraseEnd(
        phraseId: Long,
        requestedTimeMs: Long,
        minimumSentenceDurationMs: Long,
        minimumPhraseDurationMs: Long,
        minimumWordDurationMs: Long
    ): Boolean {
        val phrase = getPhrase(phraseId) ?: return false
        val sentence = getSentence(phrase.sentenceId) ?: return false
        val content = getContent(sentence.contentId) ?: return false
        val phrases = getPhrases(sentence.id)
        val phraseIndex = phrases.indexOfFirst { it.id == phrase.id }
        if (phraseIndex < 0) return false
        val isLastPhrase = phraseIndex == phrases.lastIndex
        val sentences = getSentences(sentence.contentId)
        val sentenceIndex = sentences.indexOfFirst { it.id == sentence.id }
        if (sentenceIndex < 0) return false
        val words = getWords(phrase.id)
        val edgeWord = words.lastOrNull()
        val minimumTime = listOfNotNull(
            phrase.startTimeMs + minimumPhraseDurationMs,
            words.dropLast(1).maxOfOrNull { it.endTimeMs },
            edgeWord?.let { it.startTimeMs + minimumWordDurationMs },
            (sentence.startTimeMs + minimumSentenceDurationMs).takeIf {
                isLastPhrase
            }
        ).max()
        val maximumTime = phrases.getOrNull(phraseIndex + 1)?.startTimeMs
            ?: sentences.getOrNull(sentenceIndex + 1)?.startTimeMs
            ?: content.durationMs
        if (minimumTime > maximumTime) return false
        val boundaryTimeMs = requestedTimeMs.coerceIn(minimumTime, maximumTime)
        updatePhraseEndValue(phrase.id, boundaryTimeMs)
        edgeWord?.let { updateWordEndValue(it.id, boundaryTimeMs) }
        if (isLastPhrase) {
            updateSentenceEndValue(sentence.id, boundaryTimeMs)
        }
        return true
    }

    @Transaction
    suspend fun movePhraseStart(
        phraseId: Long,
        requestedTimeMs: Long,
        minimumSentenceDurationMs: Long,
        minimumPhraseDurationMs: Long,
        minimumWordDurationMs: Long
    ): Boolean {
        val phrase = getPhrase(phraseId) ?: return false
        val sentence = getSentence(phrase.sentenceId) ?: return false
        val phrases = getPhrases(sentence.id)
        val phraseIndex = phrases.indexOfFirst { it.id == phrase.id }
        if (phraseIndex < 0) return false
        val isFirstPhrase = phraseIndex == 0
        val sentences = getSentences(sentence.contentId)
        val sentenceIndex = sentences.indexOfFirst { it.id == sentence.id }
        if (sentenceIndex < 0) return false
        val words = getWords(phrase.id)
        val edgeWord = words.firstOrNull()
        val minimumTime = phrases.getOrNull(phraseIndex - 1)?.endTimeMs
            ?: sentences.getOrNull(sentenceIndex - 1)?.endTimeMs
            ?: 0L
        val maximumTime = listOfNotNull(
            phrase.endTimeMs - minimumPhraseDurationMs,
            words.drop(1).minOfOrNull { it.startTimeMs },
            edgeWord?.let { it.endTimeMs - minimumWordDurationMs },
            (sentence.endTimeMs - minimumSentenceDurationMs).takeIf {
                isFirstPhrase
            }
        ).min()
        if (minimumTime > maximumTime) return false
        val boundaryTimeMs = requestedTimeMs.coerceIn(minimumTime, maximumTime)
        updatePhraseStartValue(phrase.id, boundaryTimeMs)
        edgeWord?.let { updateWordStartValue(it.id, boundaryTimeMs) }
        if (isFirstPhrase) {
            updateSentenceStartValue(sentence.id, boundaryTimeMs)
        }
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
        minimumSentenceDurationMs: Long,
        minimumPhraseDurationMs: Long,
        minimumWordDurationMs: Long
    ): Boolean {
        val word = getWord(wordId) ?: return false
        val phrase = getPhrase(word.phraseId) ?: return false
        val words = getWords(word.phraseId)
        val index = words.indexOfFirst { it.id == word.id }
        if (index < 0) return false
        val sentence = getSentence(phrase.sentenceId) ?: return false
        val content = getContent(sentence.contentId) ?: return false
        val phrases = getPhrases(sentence.id)
        val phraseIndex = phrases.indexOfFirst { it.id == phrase.id }
        if (phraseIndex < 0) return false
        val sentences = getSentences(sentence.contentId)
        val sentenceIndex = sentences.indexOfFirst { it.id == sentence.id }
        if (sentenceIndex < 0) return false
        val isLastWord = index == words.lastIndex
        val isLastPhrase = phraseIndex == phrases.lastIndex
        val minimumTime = listOfNotNull(
            word.startTimeMs + minimumWordDurationMs,
            (phrase.startTimeMs + minimumPhraseDurationMs).takeIf { isLastWord },
            (sentence.startTimeMs + minimumSentenceDurationMs).takeIf {
                isLastWord && isLastPhrase
            }
        ).max()
        val maximumTime = words.getOrNull(index + 1)?.startTimeMs
            ?: phrases.getOrNull(phraseIndex + 1)?.startTimeMs
            ?: sentences.getOrNull(sentenceIndex + 1)?.startTimeMs
            ?: content.durationMs
        if (minimumTime > maximumTime) return false
        val boundaryTimeMs = requestedTimeMs.coerceIn(minimumTime, maximumTime)
        updateWordEndValue(word.id, boundaryTimeMs)
        if (isLastWord) {
            updatePhraseEndValue(phrase.id, boundaryTimeMs)
            if (isLastPhrase) {
                updateSentenceEndValue(sentence.id, boundaryTimeMs)
            }
        }
        return true
    }

    @Transaction
    suspend fun moveWordStart(
        wordId: Long,
        requestedTimeMs: Long,
        minimumSentenceDurationMs: Long,
        minimumPhraseDurationMs: Long,
        minimumWordDurationMs: Long
    ): Boolean {
        val word = getWord(wordId) ?: return false
        val phrase = getPhrase(word.phraseId) ?: return false
        val words = getWords(word.phraseId)
        val index = words.indexOfFirst { it.id == word.id }
        if (index < 0) return false
        val sentence = getSentence(phrase.sentenceId) ?: return false
        val phrases = getPhrases(sentence.id)
        val phraseIndex = phrases.indexOfFirst { it.id == phrase.id }
        if (phraseIndex < 0) return false
        val sentences = getSentences(sentence.contentId)
        val sentenceIndex = sentences.indexOfFirst { it.id == sentence.id }
        if (sentenceIndex < 0) return false
        val isFirstWord = index == 0
        val isFirstPhrase = phraseIndex == 0
        val minimumTime = words.getOrNull(index - 1)?.endTimeMs
            ?: phrases.getOrNull(phraseIndex - 1)?.endTimeMs
            ?: sentences.getOrNull(sentenceIndex - 1)?.endTimeMs
            ?: 0L
        val maximumTime = listOfNotNull(
            word.endTimeMs - minimumWordDurationMs,
            (phrase.endTimeMs - minimumPhraseDurationMs).takeIf { isFirstWord },
            (sentence.endTimeMs - minimumSentenceDurationMs).takeIf {
                isFirstWord && isFirstPhrase
            }
        ).min()
        if (minimumTime > maximumTime) return false
        val boundaryTimeMs = requestedTimeMs.coerceIn(minimumTime, maximumTime)
        updateWordStartValue(word.id, boundaryTimeMs)
        if (isFirstWord) {
            updatePhraseStartValue(phrase.id, boundaryTimeMs)
            if (isFirstPhrase) {
                updateSentenceStartValue(sentence.id, boundaryTimeMs)
            }
        }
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

    @Query(
        "UPDATE phrases SET position = -position - 1 " +
            "WHERE sentenceId = :sentenceId AND position > :position"
    )
    suspend fun markPhrasePositionsForShift(sentenceId: Long, position: Int)

    @Query(
        "UPDATE phrases SET position = -position " +
            "WHERE sentenceId = :sentenceId AND position < 0"
    )
    suspend fun restoreShiftedPhrasePositions(sentenceId: Long)

    suspend fun shiftPhrasePositions(sentenceId: Long, position: Int) {
        markPhrasePositionsForShift(sentenceId, position)
        restoreShiftedPhrasePositions(sentenceId)
    }

    @Transaction
    suspend fun splitPhrase(
        phraseId: Long,
        splitTimeMs: Long,
        minimumPhraseDurationMs: Long
    ): Boolean {
        val phrase = getPhrase(phraseId) ?: return false
        val leftDurationMs = splitTimeMs - phrase.startTimeMs
        val rightDurationMs = phrase.endTimeMs - splitTimeMs
        if (
            leftDurationMs < minimumPhraseDurationMs ||
            rightDurationMs < minimumPhraseDurationMs
        ) {
            return false
        }

        val words = getWords(phrase.id)
        if (
            words.any {
                it.startTimeMs < splitTimeMs && it.endTimeMs > splitTimeMs
            }
        ) {
            return false
        }

        val originalEndTimeMs = phrase.endTimeMs
        updatePhraseEndValue(phrase.id, splitTimeMs)
        shiftPhrasePositions(phrase.sentenceId, phrase.position)
        val rightPhraseId = insertPhrase(
            phrase.copy(
                id = 0,
                startTimeMs = splitTimeMs,
                endTimeMs = originalEndTimeMs,
                position = phrase.position + 1
            )
        )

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
        return true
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
