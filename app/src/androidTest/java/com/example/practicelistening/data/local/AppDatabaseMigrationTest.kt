package com.example.practicelistening.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {
    @get:Rule
    val migrationHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @After
    fun cleanUp() {
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .deleteDatabase(TEST_DATABASE)
    }

    @Test
    fun migrate5To6_preservesDataAndCreatesOnePhrasePerSentence() {
        migrationHelper.createDatabase(TEST_DATABASE, 5).apply {
            execSQL(
                """
                INSERT INTO listening_contents (
                    id,
                    title,
                    mediaUri,
                    mediaType,
                    durationMs,
                    level,
                    waveformUri
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    1L,
                    "Contenido existente",
                    "file:///media/existing.mp3",
                    "AUDIO",
                    2_000L,
                    "EASY",
                    "file:///media/existing.wf"
                )
            )
            execSQL(
                """
                INSERT INTO sentences (
                    id,
                    contentId,
                    originalText,
                    translatedText,
                    isHighlighted,
                    startTimeMs,
                    endTimeMs,
                    position
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    10L,
                    1L,
                    "First sentence.",
                    "Primera oración.",
                    1,
                    100L,
                    900L,
                    0
                )
            )
            execSQL(
                """
                INSERT INTO sentences (
                    id,
                    contentId,
                    originalText,
                    translatedText,
                    isHighlighted,
                    startTimeMs,
                    endTimeMs,
                    position
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    11L,
                    1L,
                    "Second sentence.",
                    "",
                    0,
                    1_000L,
                    1_900L,
                    1
                )
            )
            close()
        }

        val migratedDatabase = migrationHelper.runMigrationsAndValidate(
            TEST_DATABASE,
            6,
            true,
            AppDatabaseProvider.MIGRATION_5_6
        )

        assertEquals(6, migratedDatabase.version)
        assertEquals(1L, migratedDatabase.countRows("listening_contents"))
        assertEquals(2L, migratedDatabase.countRows("sentences"))
        assertEquals(2L, migratedDatabase.countRows("phrases"))
        assertEquals(0L, migratedDatabase.countRows("audio_words"))

        migratedDatabase.query(
            """
            SELECT
                mediaMimeType,
                languageCode,
                transcriptionText,
                translationText
            FROM listening_contents
            WHERE id = 1
            """.trimIndent()
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            repeat(4) { column -> assertTrue(cursor.isNull(column)) }
        }

        migratedDatabase.query(
            """
            SELECT
                sentenceId,
                transcriptionText,
                translationText,
                startTimeMs,
                endTimeMs,
                position
            FROM phrases
            ORDER BY sentenceId
            """.trimIndent()
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(10L, cursor.getLong(0))
            assertEquals("First sentence.", cursor.getString(1))
            assertEquals("Primera oración.", cursor.getString(2))
            assertEquals(100L, cursor.getLong(3))
            assertEquals(900L, cursor.getLong(4))
            assertEquals(0, cursor.getInt(5))

            assertTrue(cursor.moveToNext())
            assertEquals(11L, cursor.getLong(0))
            assertEquals("Second sentence.", cursor.getString(1))
            assertEquals("", cursor.getString(2))
            assertEquals(1_000L, cursor.getLong(3))
            assertEquals(1_900L, cursor.getLong(4))
            assertEquals(0, cursor.getInt(5))
        }

        migratedDatabase.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
        }
        migratedDatabase.close()
    }

    private fun SupportSQLiteDatabase.countRows(table: String): Long {
        return query("SELECT COUNT(*) FROM $table").use { cursor ->
            check(cursor.moveToFirst())
            cursor.getLong(0)
        }
    }

    private companion object {
        const val TEST_DATABASE = "migration-5-6-test.db"
    }
}
