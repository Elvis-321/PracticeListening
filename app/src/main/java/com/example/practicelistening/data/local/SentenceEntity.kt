package com.example.practicelistening.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sentences",
    foreignKeys = [
        ForeignKey(
            entity = ListeningContentEntity::class,
            parentColumns = ["id"],
            childColumns = ["contentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["contentId"]),
        Index(value = ["contentId", "position"], unique = true)
    ]
)
data class SentenceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val contentId: Long,
    val originalText: String,
    val translatedText: String,
    val isHighlighted: Boolean = false,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val position: Int
)
