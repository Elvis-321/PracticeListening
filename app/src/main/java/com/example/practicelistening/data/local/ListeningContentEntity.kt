package com.example.practicelistening.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "listening_contents")
data class ListeningContentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val mediaUri: String,
    val mediaType: String,
    val durationMs: Long,
    val level: String? = null,
    val waveformUri: String? = null
)
