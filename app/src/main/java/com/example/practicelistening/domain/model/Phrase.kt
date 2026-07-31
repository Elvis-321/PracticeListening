package com.example.practicelistening.domain.model

data class Phrase(
    val id: Long,
    val sentenceId: Long,
    val transcriptionText: String,
    val translationText: String?,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val position: Int
)
