package com.example.practicelistening.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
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
        dao.insertPhrase(
            phrase(
                sentenceId = leftId,
                transcriptionText = "Primera",
                startTimeMs = 0L,
                endTimeMs = 1_000L,
                position = 0
            )
        )
        dao.insertPhrase(
            phrase(
                sentenceId = rightId,
                transcriptionText = "Segunda",
                startTimeMs = 1_000L,
                endTimeMs = 2_000L,
                position = 0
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

        val mergedPhrases = dao.getPhrases(leftId)
        assertEquals(2, mergedPhrases.size)
        assertEquals(listOf("Primera", "Segunda"), mergedPhrases.map {
            it.transcriptionText
        })
        assertEquals(listOf(0, 1), mergedPhrases.map { it.position })
        assertEquals(0L, mergedPhrases.first().startTimeMs)
        assertEquals(2_000L, mergedPhrases.last().endTimeMs)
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

        val leftPhrase = dao.getPhrases(sentences[0].id).single()
        val rightPhrase = dao.getPhrases(sentences[1].id).single()
        assertEquals(0L, leftPhrase.startTimeMs)
        assertEquals(750L, leftPhrase.endTimeMs)
        assertEquals(750L, rightPhrase.startTimeMs)
        assertEquals(2_000L, rightPhrase.endTimeMs)
    }

    @Test
    fun insertContentWithInitialSentence_createsInitialPhrase() = runBlocking {
        val contentId = dao.insertContentWithInitialSentence(
            ListeningContentEntity(
                title = "Práctica nueva",
                mediaUri = "file:///test.mp3",
                mediaType = "AUDIO",
                mediaMimeType = "audio/mpeg",
                durationMs = 2_500L,
                languageCode = "en"
            )
        )

        val sentence = dao.getSentences(contentId).single()
        val phrase = dao.getPhrases(sentence.id).single()
        assertEquals(0L, phrase.startTimeMs)
        assertEquals(2_500L, phrase.endTimeMs)
        assertEquals(0, phrase.position)
        assertEquals("", phrase.transcriptionText)
    }

    @Test
    fun observePhrases_returnsOnlySelectedContentInTimelineOrder() = runBlocking {
        val selectedContentId = dao.insertContent(
            ListeningContentEntity(
                title = "Seleccionado",
                mediaUri = "file:///selected.mp3",
                mediaType = "AUDIO",
                durationMs = 3_000L
            )
        )
        val otherContentId = dao.insertContent(
            ListeningContentEntity(
                title = "Otro",
                mediaUri = "file:///other.mp3",
                mediaType = "AUDIO",
                durationMs = 1_000L
            )
        )
        val secondSentenceId = dao.insertSentence(
            sentence(
                contentId = selectedContentId,
                originalText = "Segunda oración",
                translatedText = "",
                startTimeMs = 2_000L,
                endTimeMs = 3_000L,
                position = 1
            )
        )
        val firstSentenceId = dao.insertSentence(
            sentence(
                contentId = selectedContentId,
                originalText = "Primera oración",
                translatedText = "",
                startTimeMs = 0L,
                endTimeMs = 2_000L,
                position = 0
            )
        )
        val otherSentenceId = dao.insertSentence(
            sentence(
                contentId = otherContentId,
                originalText = "No debe aparecer",
                translatedText = "",
                startTimeMs = 0L,
                endTimeMs = 1_000L,
                position = 0
            )
        )

        dao.insertPhrase(
            phrase(firstSentenceId, "Primera B", 1_000L, 2_000L, position = 1)
        )
        dao.insertPhrase(
            phrase(secondSentenceId, "Segunda A", 2_000L, 3_000L, position = 0)
        )
        dao.insertPhrase(
            phrase(firstSentenceId, "Primera A", 0L, 1_000L, position = 0)
        )
        dao.insertPhrase(
            phrase(otherSentenceId, "Externa", 0L, 1_000L, position = 0)
        )

        val observed = dao.observePhrases(selectedContentId).first()

        assertEquals(
            listOf("Primera A", "Primera B", "Segunda A"),
            observed.map { it.transcriptionText }
        )
        assertTrue(observed.none { it.sentenceId == otherSentenceId })
    }

    @Test
    fun observeWords_returnsOnlySelectedContentInHierarchyOrder() = runBlocking {
        val selectedContentId = dao.insertContent(
            ListeningContentEntity(
                title = "Seleccionado",
                mediaUri = "file:///selected.mp3",
                mediaType = "AUDIO",
                durationMs = 2_000L
            )
        )
        val otherContentId = dao.insertContent(
            ListeningContentEntity(
                title = "Otro",
                mediaUri = "file:///other.mp3",
                mediaType = "AUDIO",
                durationMs = 1_000L
            )
        )
        val sentenceId = dao.insertSentence(
            sentence(selectedContentId, "One two", "", false, 0L, 2_000L, 0)
        )
        val otherSentenceId = dao.insertSentence(
            sentence(otherContentId, "Other", "", false, 0L, 1_000L, 0)
        )
        val phraseId = dao.insertPhrase(phrase(sentenceId, "One two", 0L, 2_000L, 0))
        val otherPhraseId = dao.insertPhrase(
            phrase(otherSentenceId, "Other", 0L, 1_000L, 0)
        )
        dao.insertWords(
            listOf(
                word(phraseId, "two", 1_000L, 1_800L, 1),
                word(phraseId, "one", 100L, 800L, 0),
                word(otherPhraseId, "other", 0L, 900L, 0)
            )
        )

        val observed = dao.observeWords(selectedContentId).first()

        assertEquals(listOf("one", "two"), observed.map { it.transcriptionText })
        assertTrue(observed.none { it.phraseId == otherPhraseId })
    }

    @Test
    fun splitSentence_distributesWordsBetweenResultingPhrases() = runBlocking {
        val contentId = dao.insertContent(
            ListeningContentEntity(
                title = "Prueba",
                mediaUri = "file:///test.mp3",
                mediaType = "AUDIO",
                durationMs = 2_000L
            )
        )
        val sentenceId = dao.insertSentence(
            sentence(
                contentId = contentId,
                originalText = "Left right",
                translatedText = "Izquierda derecha",
                startTimeMs = 0L,
                endTimeMs = 2_000L,
                position = 0
            )
        )
        val phraseId = dao.insertPhrase(
            phrase(
                sentenceId = sentenceId,
                transcriptionText = "Left right",
                startTimeMs = 0L,
                endTimeMs = 2_000L,
                position = 0
            )
        )
        dao.insertWords(
            listOf(
                word(
                    phraseId = phraseId,
                    transcriptionText = "Left",
                    startTimeMs = 100L,
                    endTimeMs = 800L,
                    position = 0
                ),
                word(
                    phraseId = phraseId,
                    transcriptionText = "right",
                    startTimeMs = 1_200L,
                    endTimeMs = 1_800L,
                    position = 1
                )
            )
        )

        assertTrue(
            dao.splitSentence(
                contentId = contentId,
                splitTimeMs = 1_000L,
                minimumSentenceDurationMs = 100L
            )
        )

        val sentences = dao.getSentences(contentId)
        val leftPhrase = dao.getPhrases(sentences[0].id).single()
        val rightPhrase = dao.getPhrases(sentences[1].id).single()
        assertEquals(1_000L, leftPhrase.endTimeMs)
        assertEquals(1_000L, rightPhrase.startTimeMs)
        assertEquals(
            listOf("Left"),
            dao.getWords(leftPhrase.id).map { it.transcriptionText }
        )
        assertEquals(
            listOf("right"),
            dao.getWords(rightPhrase.id).map { it.transcriptionText }
        )
    }

    @Test
    fun splitPhrase_createsRightPhraseAndDistributesWords() = runBlocking {
        val contentId = dao.insertContent(
            ListeningContentEntity(
                title = "Prueba",
                mediaUri = "file:///test.mp3",
                mediaType = "AUDIO",
                durationMs = 1_000L
            )
        )
        val sentenceId = dao.insertSentence(
            sentence(contentId, "Left right", "", false, 0L, 1_000L, 0)
        )
        val phraseId = dao.insertPhrase(
            phrase(sentenceId, "Left right", 0L, 1_000L, 0)
        )
        dao.insertWords(
            listOf(
                word(phraseId, "Left", 100L, 400L, 0),
                word(phraseId, "right", 600L, 900L, 1)
            )
        )

        assertTrue(dao.splitPhrase(phraseId, 500L, 20L))

        val sentence = dao.getSentence(sentenceId)
        val phrases = dao.getPhrases(sentenceId)
        assertEquals(0L, sentence?.startTimeMs)
        assertEquals(1_000L, sentence?.endTimeMs)
        assertEquals(2, phrases.size)
        assertEquals(listOf(0, 1), phrases.map { it.position })
        assertEquals(listOf(0L, 500L), phrases.map { it.startTimeMs })
        assertEquals(listOf(500L, 1_000L), phrases.map { it.endTimeMs })
        assertEquals(listOf("Left right", "Left right"), phrases.map {
            it.transcriptionText
        })
        assertEquals(
            listOf("Left"),
            dao.getWords(phrases[0].id).map { it.transcriptionText }
        )
        assertEquals(
            listOf("right"),
            dao.getWords(phrases[1].id).map { it.transcriptionText }
        )
    }

    @Test
    fun splitPhrase_rejectsCursorInsideAWord() = runBlocking {
        val contentId = dao.insertContent(
            ListeningContentEntity(
                title = "Prueba",
                mediaUri = "file:///test.mp3",
                mediaType = "AUDIO",
                durationMs = 1_000L
            )
        )
        val sentenceId = dao.insertSentence(
            sentence(contentId, "Whole", "", false, 0L, 1_000L, 0)
        )
        val phraseId = dao.insertPhrase(
            phrase(sentenceId, "Whole", 0L, 1_000L, 0)
        )
        dao.insertWords(listOf(word(phraseId, "Whole", 100L, 900L, 0)))

        val split = dao.splitPhrase(phraseId, 500L, 20L)

        assertEquals(false, split)
        assertEquals(1, dao.getPhrases(sentenceId).size)
        assertEquals(1, dao.getWords(phraseId).size)
    }

    @Test
    fun moveSentenceEnd_separatesItFromTheNextSentenceStart() = runBlocking {
        val contentId = dao.insertContent(
            ListeningContentEntity(
                title = "Prueba",
                mediaUri = "file:///test.mp3",
                mediaType = "AUDIO",
                durationMs = 2_000L
            )
        )
        val leftId = dao.insertSentence(
            sentence(contentId, "Left", "", false, 0L, 1_000L, 0)
        )
        val rightId = dao.insertSentence(
            sentence(contentId, "Right", "", false, 1_000L, 2_000L, 1)
        )
        dao.insertPhrase(phrase(leftId, "Left", 0L, 1_000L, 0))
        dao.insertPhrase(phrase(rightId, "Right", 1_000L, 2_000L, 0))

        assertTrue(dao.moveSentenceEnd(leftId, 800L, 100L, 20L, 20L))

        assertEquals(800L, dao.getSentence(leftId)?.endTimeMs)
        assertEquals(1_000L, dao.getSentence(rightId)?.startTimeMs)
        assertEquals(800L, dao.getPhrases(leftId).single().endTimeMs)
    }

    @Test
    fun moveSentenceStart_separatesItFromThePreviousSentenceEnd() = runBlocking {
        val contentId = dao.insertContent(
            ListeningContentEntity(
                title = "Prueba",
                mediaUri = "file:///test.mp3",
                mediaType = "AUDIO",
                durationMs = 2_000L
            )
        )
        val leftId = dao.insertSentence(
            sentence(contentId, "Left", "", false, 0L, 1_000L, 0)
        )
        val rightId = dao.insertSentence(
            sentence(contentId, "Right", "", false, 1_000L, 2_000L, 1)
        )
        dao.insertPhrase(phrase(leftId, "Left", 0L, 1_000L, 0))
        dao.insertPhrase(phrase(rightId, "Right", 1_000L, 2_000L, 0))

        assertTrue(dao.moveSentenceStart(rightId, 1_200L, 100L, 20L, 20L))

        assertEquals(1_000L, dao.getSentence(leftId)?.endTimeMs)
        assertEquals(1_200L, dao.getSentence(rightId)?.startTimeMs)
        assertEquals(1_200L, dao.getPhrases(rightId).single().startTimeMs)
    }

    @Test
    fun wordBoundaries_canSeparateMoveAndJoinAgain() = runBlocking {
        val contentId = dao.insertContent(
            ListeningContentEntity(
                title = "Prueba",
                mediaUri = "file:///test.mp3",
                mediaType = "AUDIO",
                durationMs = 1_000L
            )
        )
        val sentenceId = dao.insertSentence(
            sentence(contentId, "One two", "", false, 0L, 1_000L, 0)
        )
        val phraseId = dao.insertPhrase(
            phrase(sentenceId, "One two", 0L, 1_000L, 0)
        )
        dao.insertWords(
            listOf(
                word(phraseId, "one", 0L, 500L, 0),
                word(phraseId, "two", 500L, 1_000L, 1)
            )
        )
        val initialWords = dao.getWords(phraseId)
        val leftId = initialWords[0].id
        val rightId = initialWords[1].id

        assertTrue(dao.moveWordEnd(leftId, 400L, 100L, 20L, 20L))
        assertEquals(400L, dao.getWord(leftId)?.endTimeMs)
        assertEquals(500L, dao.getWord(rightId)?.startTimeMs)

        assertTrue(dao.moveWordStart(rightId, 600L, 100L, 20L, 20L))
        assertEquals(400L, dao.getWord(leftId)?.endTimeMs)
        assertEquals(600L, dao.getWord(rightId)?.startTimeMs)

        assertTrue(dao.moveWordBoundary(leftId, rightId, 550L, 20L))
        assertEquals(550L, dao.getWord(leftId)?.endTimeMs)
        assertEquals(550L, dao.getWord(rightId)?.startTimeMs)
    }

    @Test
    fun outerBoundaries_propagateAcrossWordPhraseAndSentence() = runBlocking {
        val contentId = dao.insertContent(
            ListeningContentEntity(
                title = "Jerarquía",
                mediaUri = "file:///test.mp3",
                mediaType = "AUDIO",
                durationMs = 1_000L
            )
        )
        val sentenceId = dao.insertSentence(
            sentence(contentId, "One two", "", false, 100L, 900L, 0)
        )
        val phraseId = dao.insertPhrase(
            phrase(sentenceId, "One two", 100L, 900L, 0)
        )
        dao.insertWords(
            listOf(
                word(phraseId, "one", 100L, 400L, 0),
                word(phraseId, "two", 500L, 900L, 1)
            )
        )
        val words = dao.getWords(phraseId)
        val firstWordId = words.first().id
        val lastWordId = words.last().id

        assertTrue(dao.moveWordStart(firstWordId, 80L, 100L, 20L, 20L))
        assertHierarchyStart(sentenceId, phraseId, firstWordId, 80L)
        assertTrue(dao.movePhraseStart(phraseId, 60L, 100L, 20L, 20L))
        assertHierarchyStart(sentenceId, phraseId, firstWordId, 60L)
        assertTrue(dao.moveSentenceStart(sentenceId, 40L, 100L, 20L, 20L))
        assertHierarchyStart(sentenceId, phraseId, firstWordId, 40L)

        assertTrue(dao.moveWordEnd(lastWordId, 920L, 100L, 20L, 20L))
        assertHierarchyEnd(sentenceId, phraseId, lastWordId, 920L)
        assertTrue(dao.movePhraseEnd(phraseId, 940L, 100L, 20L, 20L))
        assertHierarchyEnd(sentenceId, phraseId, lastWordId, 940L)
        assertTrue(dao.moveSentenceEnd(sentenceId, 960L, 100L, 20L, 20L))
        assertHierarchyEnd(sentenceId, phraseId, lastWordId, 960L)
    }

    @Test
    fun insertNormalizedContent_insertsSentencesPhrasesAndWordsAtomically() = runBlocking {
        val contentId = dao.insertNormalizedContent(
            content = ListeningContentEntity(
                title = "Paquete importado",
                mediaUri = "file:///test.mp3",
                mediaType = "AUDIO",
                mediaMimeType = "audio/mpeg",
                durationMs = 1_000L,
                languageCode = "en",
                transcriptionText = "hello world",
                translationText = "hola mundo"
            ),
            sentences = listOf(
                NormalizedSentenceDraft(
                    originalText = "hello world",
                    translatedText = "hola mundo",
                    isHighlighted = true,
                    startTimeMs = 0L,
                    endTimeMs = 1_000L,
                    position = 0,
                    phrases = listOf(
                        NormalizedPhraseDraft(
                            transcriptionText = "hello world",
                            translationText = "hola mundo",
                            startTimeMs = 0L,
                            endTimeMs = 1_000L,
                            position = 0,
                            words = listOf(
                                NormalizedWordDraft(
                                    transcriptionText = "hello",
                                    startTimeMs = 0L,
                                    endTimeMs = 400L,
                                    position = 0,
                                    confidence = 0.99f
                                ),
                                NormalizedWordDraft(
                                    transcriptionText = "world",
                                    startTimeMs = 500L,
                                    endTimeMs = 900L,
                                    position = 1,
                                    confidence = null
                                )
                            )
                        )
                    )
                )
            )
        )

        val sentence = dao.getSentences(contentId).single()
        val phrase = dao.getPhrases(sentence.id).single()
        val words = dao.getWords(phrase.id)
        assertTrue(sentence.isHighlighted)
        assertEquals("hello world", phrase.transcriptionText)
        assertEquals(listOf("hello", "world"), words.map { it.transcriptionText })
        assertEquals(listOf(0, 1), words.map { it.position })
        assertEquals(0.99f, words.first().confidence)
        assertNull(words.last().confidence)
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

    private fun phrase(
        sentenceId: Long,
        transcriptionText: String,
        startTimeMs: Long,
        endTimeMs: Long,
        position: Int
    ) = PhraseEntity(
        sentenceId = sentenceId,
        transcriptionText = transcriptionText,
        startTimeMs = startTimeMs,
        endTimeMs = endTimeMs,
        position = position
    )

    private fun word(
        phraseId: Long,
        transcriptionText: String,
        startTimeMs: Long,
        endTimeMs: Long,
        position: Int
    ) = AudioWordEntity(
        phraseId = phraseId,
        transcriptionText = transcriptionText,
        startTimeMs = startTimeMs,
        endTimeMs = endTimeMs,
        position = position
    )

    private suspend fun assertHierarchyStart(
        sentenceId: Long,
        phraseId: Long,
        wordId: Long,
        expectedTimeMs: Long
    ) {
        assertEquals(expectedTimeMs, dao.getSentence(sentenceId)?.startTimeMs)
        assertEquals(expectedTimeMs, dao.getPhrase(phraseId)?.startTimeMs)
        assertEquals(expectedTimeMs, dao.getWord(wordId)?.startTimeMs)
    }

    private suspend fun assertHierarchyEnd(
        sentenceId: Long,
        phraseId: Long,
        wordId: Long,
        expectedTimeMs: Long
    ) {
        assertEquals(expectedTimeMs, dao.getSentence(sentenceId)?.endTimeMs)
        assertEquals(expectedTimeMs, dao.getPhrase(phraseId)?.endTimeMs)
        assertEquals(expectedTimeMs, dao.getWord(wordId)?.endTimeMs)
    }
}
