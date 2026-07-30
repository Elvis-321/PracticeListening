package com.example.practicelistening.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "audio_words",
    foreignKeys = [
        ForeignKey(
            entity = PhraseEntity::class,
            parentColumns = ["id"],
            childColumns = ["phraseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["phraseId", "position"], unique = true)
    ]
)
data class AudioWordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val phraseId: Long,
    val transcriptionText: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val position: Int,
    val confidence: Float? = null
)
