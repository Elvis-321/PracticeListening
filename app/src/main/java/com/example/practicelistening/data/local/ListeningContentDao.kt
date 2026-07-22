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

    @Query("SELECT * FROM sentences WHERE contentId = :contentId ORDER BY position")
    fun observeSentences(contentId: Long): Flow<List<SentenceEntity>>

    @Query("SELECT * FROM sentences WHERE contentId = :contentId ORDER BY position")
    suspend fun getSentences(contentId: Long): List<SentenceEntity>

    @Query("SELECT * FROM sentences WHERE id = :sentenceId LIMIT 1")
    suspend fun getSentence(sentenceId: Long): SentenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContent(content: ListeningContentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSentence(sentence: SentenceEntity): Long

    @Transaction
    suspend fun insertContentWithInitialSentence(
        content: ListeningContentEntity
    ): Long {
        val contentId = insertContent(content)
        insertSentence(
            SentenceEntity(
                contentId = contentId,
                originalText = "",
                translatedText = "",
                startTimeMs = 0L,
                endTimeMs = content.durationMs,
                position = 0
            )
        )
        return contentId
    }

    @Update
    suspend fun updateContent(content: ListeningContentEntity)

    @Delete
    suspend fun deleteContent(content: ListeningContentEntity)

    @Query("UPDATE sentences SET endTimeMs = :endTimeMs WHERE id = :sentenceId")
    suspend fun updateSentenceEnd(sentenceId: Long, endTimeMs: Long)

    @Query("UPDATE sentences SET startTimeMs = :startTimeMs WHERE id = :sentenceId")
    suspend fun updateSentenceStart(sentenceId: Long, startTimeMs: Long)

    @Query(
        """
        UPDATE sentences
        SET originalText = :originalText,
            translatedText = :translatedText,
            isHighlighted = :isHighlighted
        WHERE id = :sentenceId
        """
    )
    suspend fun updateSentenceDetails(
        sentenceId: Long,
        originalText: String,
        translatedText: String,
        isHighlighted: Boolean
    )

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
        updateSentenceEnd(leftSentence.id, boundaryTimeMs)
        updateSentenceStart(rightSentence.id, boundaryTimeMs)
        return true
    }

    @Query(
        "UPDATE sentences SET position = position + 1 " +
            "WHERE contentId = :contentId AND position > :position"
    )
    suspend fun shiftSentencePositions(contentId: Long, position: Int)

    @Transaction
    suspend fun splitSentence(contentId: Long, splitTimeMs: Long): Boolean {
        val sentence = getSentences(contentId).firstOrNull {
            splitTimeMs > it.startTimeMs && splitTimeMs < it.endTimeMs
        } ?: return false

        updateSentenceEnd(sentence.id, splitTimeMs)
        shiftSentencePositions(contentId, sentence.position)
        insertSentence(
            sentence.copy(
                id = 0,
                startTimeMs = splitTimeMs,
                endTimeMs = sentence.endTimeMs,
                position = sentence.position + 1,
                originalText = "",
                translatedText = "",
                isHighlighted = false
            )
        )
        return true
    }
}
