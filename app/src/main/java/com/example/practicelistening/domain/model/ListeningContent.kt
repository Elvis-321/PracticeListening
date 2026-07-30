package com.example.practicelistening.domain.model

data class ListeningContent(
    val id: Long,
    val title: String,
    val mediaUri: String,
    val mediaType: String,
    val durationMs: Long,
    val mediaMimeType: String? = null,
    val languageCode: String? = null,
    val level: ContentLevel? = null,
    val waveformUri: String? = null,
    val transcriptionText: String? = null,
    val translationText: String? = null
)
