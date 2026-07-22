package com.example.practicelistening.domain.model

data class Sentence(
    val id: Long,
    val contentId: Long,
    val originalText: String,
    val translatedText: String,
    val isHighlighted: Boolean,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val position: Int
)
