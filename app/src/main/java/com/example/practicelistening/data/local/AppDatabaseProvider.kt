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
                MIGRATION_4_5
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
}
