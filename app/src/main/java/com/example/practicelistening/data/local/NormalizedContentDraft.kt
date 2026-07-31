package com.example.practicelistening.data.local

data class NormalizedSentenceDraft(
    val originalText: String,
    val translatedText: String,
    val isHighlighted: Boolean,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val position: Int,
    val phrases: List<NormalizedPhraseDraft>
)

data class NormalizedPhraseDraft(
    val transcriptionText: String,
    val translationText: String?,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val position: Int,
    val words: List<NormalizedWordDraft>
)

data class NormalizedWordDraft(
    val transcriptionText: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val position: Int,
    val confidence: Float?
)
