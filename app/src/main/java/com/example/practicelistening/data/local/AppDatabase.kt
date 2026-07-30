package com.example.practicelistening.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        ListeningContentEntity::class,
        SentenceEntity::class,
        PhraseEntity::class,
        AudioWordEntity::class
    ],
    version = 6,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun listeningContentDao(): ListeningContentDao
}
