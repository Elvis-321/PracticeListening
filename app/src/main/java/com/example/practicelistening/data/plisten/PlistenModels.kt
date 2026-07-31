package com.example.practicelistening.data.plisten

import java.io.File

internal data class PlistenManifest(
    val format: String,
    val formatVersion: Int,
    val createdAt: String,
    val contentPath: String,
    val media: PlistenMediaManifest
)

internal data class PlistenMediaManifest(
    val path: String,
    val mimeType: String,
    val sha256: String
)

internal data class PlistenDocument(
    val schemaVersion: Int,
    val content: PlistenContent
)

internal data class PlistenContent(
    val title: String,
    val mediaType: String,
    val durationMs: Long,
    val languageCode: String?,
    val level: String?,
    val transcriptionText: String?,
    val translationText: String?,
    val sentences: List<PlistenSentence>
)

internal data class PlistenSentence(
    val position: Int,
    val originalText: String,
    val translatedText: String,
    val isHighlighted: Boolean,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val phrases: List<PlistenPhrase>
)

internal data class PlistenPhrase(
    val position: Int,
    val transcriptionText: String,
    val translationText: String?,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val words: List<PlistenWord>
)

internal data class PlistenWord(
    val position: Int,
    val transcriptionText: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val confidence: Float?
)

internal data class ExtractedPlistenPackage(
    val manifest: PlistenManifest,
    val document: PlistenDocument,
    val mediaFile: File
)

internal class PlistenFormatException(message: String) :
    IllegalArgumentException(message)
