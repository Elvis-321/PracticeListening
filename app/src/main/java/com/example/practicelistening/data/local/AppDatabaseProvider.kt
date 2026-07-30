package com.example.practicelistening.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object AppDatabaseProvider {
    @Volatile
    private var instance: AppDatabase? = null

    fun getInstance(context: Context): AppDatabase {
        return instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "practice_listening.db"
            ).addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6
            )
                .build().also { instance = it }
        }
    }

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE listening_contents ADD COLUMN level TEXT"
            )
        }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE listening_contents_new (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    title TEXT NOT NULL,
                    mediaUri TEXT NOT NULL,
                    mediaType TEXT NOT NULL,
                    durationMs INTEGER NOT NULL,
                    level TEXT
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO listening_contents_new
                    (id, title, mediaUri, mediaType, durationMs, level)
                SELECT id, title, mediaUri, mediaType, durationMs, level
                FROM listening_contents
                """.trimIndent()
            )
            db.execSQL("DROP TABLE listening_contents")
            db.execSQL("ALTER TABLE listening_contents_new RENAME TO listening_contents")
        }
    }

    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE listening_contents ADD COLUMN waveformUri TEXT"
            )
        }
    }

    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE sentences " +
                    "ADD COLUMN isHighlighted INTEGER NOT NULL DEFAULT 0"
            )
        }
    }

    internal val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE listening_contents ADD COLUMN mediaMimeType TEXT"
            )
            db.execSQL(
                "ALTER TABLE listening_contents ADD COLUMN languageCode TEXT"
            )
            db.execSQL(
                "ALTER TABLE listening_contents ADD COLUMN transcriptionText TEXT"
            )
            db.execSQL(
                "ALTER TABLE listening_contents ADD COLUMN translationText TEXT"
            )
            db.execSQL(
                """
                CREATE UNIQUE INDEX IF NOT EXISTS
                    index_sentences_contentId_position
                ON sentences (contentId, position)
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS phrases (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    sentenceId INTEGER NOT NULL,
                    transcriptionText TEXT NOT NULL,
                    translationText TEXT,
                    startTimeMs INTEGER NOT NULL,
                    endTimeMs INTEGER NOT NULL,
                    position INTEGER NOT NULL,
                    FOREIGN KEY(sentenceId) REFERENCES sentences(id)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE UNIQUE INDEX IF NOT EXISTS
                    index_phrases_sentenceId_position
                ON phrases (sentenceId, position)
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS audio_words (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    phraseId INTEGER NOT NULL,
                    transcriptionText TEXT NOT NULL,
                    startTimeMs INTEGER NOT NULL,
                    endTimeMs INTEGER NOT NULL,
                    position INTEGER NOT NULL,
                    confidence REAL,
                    FOREIGN KEY(phraseId) REFERENCES phrases(id)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE UNIQUE INDEX IF NOT EXISTS
                    index_audio_words_phraseId_position
                ON audio_words (phraseId, position)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO phrases (
                    sentenceId,
                    transcriptionText,
                    translationText,
                    startTimeMs,
                    endTimeMs,
                    position
                )
                SELECT
                    id,
                    originalText,
                    translatedText,
                    startTimeMs,
                    endTimeMs,
                    0
                FROM sentences
                """.trimIndent()
            )
        }
    }
}
