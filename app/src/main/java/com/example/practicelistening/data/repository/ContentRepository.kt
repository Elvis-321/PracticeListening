package com.example.practicelistening.data.repository

import android.content.Context
import android.net.Uri
import com.example.practicelistening.data.local.ListeningContentDao
import com.example.practicelistening.data.local.ListeningContentEntity
import com.example.practicelistening.data.media.MediaFileImporter
import com.example.practicelistening.domain.importing.MediaImportProgress
import com.example.practicelistening.domain.model.ListeningContent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
}
