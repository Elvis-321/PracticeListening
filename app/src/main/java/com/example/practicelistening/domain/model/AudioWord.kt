package com.example.practicelistening.domain.model

data class AudioWord(
    val id: Long,
    val phraseId: Long,
    val transcriptionText: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val position: Int,
    val confidence: Float?
)
