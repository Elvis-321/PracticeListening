package com.example.practicelistening.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ListeningContentDaoTest {
    private lateinit var database: AppDatabase
    private lateinit var dao: ListeningContentDao

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).build()
        dao = database.listeningContentDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun mergeSentenceBoundary_mergesDataAndCompactsFollowingPositions() = runBlocking {
        val contentId = dao.insertContent(
            ListeningContentEntity(
                title = "Prueba",
                mediaUri = "file:///test.mp3",
                mediaType = "AUDIO",
                durationMs = 3_000L
            )
        )
        val leftId = dao.insertSentence(
            sentence(
                contentId = contentId,
                originalText = "Primera",
                translatedText = "First",
                startTimeMs = 0L,
                endTimeMs = 1_000L,
                position = 0
            )
        )
        val rightId = dao.insertSentence(
            sentence(
                contentId = contentId,
                originalText = "Segunda",
                translatedText = "Second",
                isHighlighted = true,
                startTimeMs = 1_000L,
                endTimeMs = 2_000L,
                position = 1
            )
        )
        val followingId = dao.insertSentence(
            sentence(
                contentId = contentId,
                originalText = "Tercera",
                translatedText = "Third",
                startTimeMs = 2_000L,
                endTimeMs = 3_000L,
                position = 2
            )
        )

        assertTrue(dao.mergeSentenceBoundary(leftId, rightId))

        val sentences = dao.getSentences(contentId)
        assertEquals(2, sentences.size)
        assertEquals(leftId, sentences[0].id)
        assertEquals(0L, sentences[0].startTimeMs)
        assertEquals(2_000L, sentences[0].endTimeMs)
        assertEquals("Primera\nSegunda", sentences[0].originalText)
        assertEquals("First\nSecond", sentences[0].translatedText)
        assertTrue(sentences[0].isHighlighted)
        assertEquals(0, sentences[0].position)
        assertNull(dao.getSentence(rightId))
        assertEquals(followingId, sentences[1].id)
        assertEquals(1, sentences[1].position)
    }

    @Test
    fun splitSentence_copiesParentDataToBothResultingSentences() = runBlocking {
        val contentId = dao.insertContent(
            ListeningContentEntity(
                title = "Prueba",
                mediaUri = "file:///test.mp3",
                mediaType = "AUDIO",
                durationMs = 2_000L
            )
        )
        val originalId = dao.insertSentence(
            sentence(
                contentId = contentId,
                originalText = "Texto original",
                translatedText = "Translated text",
                isHighlighted = true,
                startTimeMs = 0L,
                endTimeMs = 2_000L,
                position = 0
            )
        )

        assertTrue(
            dao.splitSentence(
                contentId = contentId,
                splitTimeMs = 750L,
                minimumSentenceDurationMs = 100L
            )
        )

        val sentences = dao.getSentences(contentId)
        assertEquals(2, sentences.size)
        assertEquals(originalId, sentences[0].id)
        assertEquals(0L, sentences[0].startTimeMs)
        assertEquals(750L, sentences[0].endTimeMs)
        assertEquals(0, sentences[0].position)
        assertTrue(sentences[1].id != originalId)
        assertEquals(750L, sentences[1].startTimeMs)
        assertEquals(2_000L, sentences[1].endTimeMs)
        assertEquals(1, sentences[1].position)

        sentences.forEach { result ->
            assertEquals("Texto original", result.originalText)
            assertEquals("Translated text", result.translatedText)
            assertTrue(result.isHighlighted)
        }
    }

    private fun sentence(
        contentId: Long,
        originalText: String,
        translatedText: String,
        isHighlighted: Boolean = false,
        startTimeMs: Long,
        endTimeMs: Long,
        position: Int
    ) = SentenceEntity(
        contentId = contentId,
        originalText = originalText,
        translatedText = translatedText,
        isHighlighted = isHighlighted,
        startTimeMs = startTimeMs,
        endTimeMs = endTimeMs,
        position = position
    )
}
