package com.example.practicelistening.model

data class TimedSentence(
    val timestamp: String,
    val original: String,
    val translation: String,
    val startTimeMs: Long = 0L,
    val endTimeMs: Long = 0L
)
