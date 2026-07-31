package com.example.practicelistening.data.repository

import android.content.Context
import android.net.Uri
import com.example.practicelistening.data.local.NormalizedPhraseDraft
import com.example.practicelistening.data.local.NormalizedSentenceDraft
import com.example.practicelistening.data.local.NormalizedWordDraft
import com.example.practicelistening.data.local.ListeningContentDao
import com.example.practicelistening.data.local.ListeningContentEntity
import com.example.practicelistening.data.media.MediaFileImporter
import com.example.practicelistening.data.plisten.PlistenPackageImporter
import com.example.practicelistening.domain.importing.MediaImportProgress
import com.example.practicelistening.domain.importing.MediaImportStage
import com.example.practicelistening.domain.model.ListeningContent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class ImportedPlisten(
    val contentId: Long,
    val title: String
)

class ContentRepository(
    private val context: Context,
    private val dao: ListeningContentDao
) {
    fun observeContents(): Flow<List<ListeningContent>> = dao.observeAll().map { entities ->
        entities.map { it.toDomain() }
    }

    suspend fun importContent(
        uri: Uri,
        onProgress: suspend (MediaImportProgress) -> Unit
    ): Long {
        val preparedMedia = MediaFileImporter.prepare(
            context = context,
            uri = uri,
            onProgress = onProgress
        )
        return try {
            dao.insertContentWithInitialSentence(
                ListeningContentEntity(
                    title = preparedMedia.title,
                    mediaUri = preparedMedia.mediaUri,
                    mediaType = preparedMedia.mediaType,
                    mediaMimeType = preparedMedia.mediaMimeType,
                    durationMs = preparedMedia.durationMs,
                    level = null,
                    waveformUri = preparedMedia.waveformUri
                )
            )
        } catch (error: Exception) {
            MediaFileImporter.deleteCopiedFiles(
                context = context,
                mediaUri = preparedMedia.mediaUri,
                waveformUri = preparedMedia.waveformUri
            )
            throw error
        }
    }

    suspend fun importPlisten(
        uri: Uri,
        onProgress: suspend (MediaImportProgress) -> Unit
    ): ImportedPlisten {
        val prepared = PlistenPackageImporter.prepare(
            context = context,
            uri = uri,
            onProgress = onProgress
        )
        val packageContent = prepared.document.content
        return try {
            onProgress(MediaImportProgress(MediaImportStage.SavingDatabase))
            val title = availableTitle(packageContent.title)
            val contentId = dao.insertNormalizedContent(
                content = ListeningContentEntity(
                    title = title,
                    mediaUri = prepared.storedMedia.mediaUri,
                    mediaType = packageContent.mediaType,
                    mediaMimeType = prepared.manifest.media.mimeType,
                    durationMs = packageContent.durationMs,
                    languageCode = packageContent.languageCode,
                    level = packageContent.level,
                    waveformUri = prepared.storedMedia.waveformUri,
                    transcriptionText = packageContent.transcriptionText,
                    translationText = packageContent.translationText
                ),
                sentences = packageContent.sentences.map { sentence ->
                    NormalizedSentenceDraft(
                        originalText = sentence.originalText,
                        translatedText = sentence.translatedText,
                        isHighlighted = sentence.isHighlighted,
                        startTimeMs = sentence.startTimeMs,
                        endTimeMs = sentence.endTimeMs,
                        position = sentence.position,
                        phrases = sentence.phrases.map { phrase ->
                            NormalizedPhraseDraft(
                                transcriptionText = phrase.transcriptionText,
                                translationText = phrase.translationText,
                                startTimeMs = phrase.startTimeMs,
                                endTimeMs = phrase.endTimeMs,
                                position = phrase.position,
                                words = phrase.words.map { word ->
                                    NormalizedWordDraft(
                                        transcriptionText = word.transcriptionText,
                                        startTimeMs = word.startTimeMs,
                                        endTimeMs = word.endTimeMs,
                                        position = word.position,
                                        confidence = word.confidence
                                    )
                                }
                            )
                        }
                    )
                }
            )
            ImportedPlisten(contentId = contentId, title = title)
        } catch (error: Exception) {
            MediaFileImporter.deleteCopiedFiles(
                context = context,
                mediaUri = prepared.storedMedia.mediaUri,
                waveformUri = prepared.storedMedia.waveformUri
            )
            throw error
        }
    }

    suspend fun updateContent(content: ListeningContent) {
        dao.updateContent(content.toEntity())
    }

    suspend fun deleteContent(content: ListeningContent) {
        dao.deleteContent(content.toEntity())
        MediaFileImporter.deleteCopiedFiles(
            context = context,
            mediaUri = content.mediaUri,
            waveformUri = content.waveformUri
        )
    }

    private suspend fun availableTitle(requestedTitle: String): String {
        val existingTitles = dao.getAll()
            .map { it.title.trim().lowercase() }
            .toSet()
        if (requestedTitle.trim().lowercase() !in existingTitles) {
            return requestedTitle
        }
        var suffix = 2
        while ("${requestedTitle.trim()} ($suffix)".lowercase() in existingTitles) {
            suffix += 1
        }
        return "${requestedTitle.trim()} ($suffix)"
    }
}
