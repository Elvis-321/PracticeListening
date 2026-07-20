package com.example.practicelistening.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ListeningContentEntity::class, SentenceEntity::class],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun listeningContentDao(): ListeningContentDao
}
