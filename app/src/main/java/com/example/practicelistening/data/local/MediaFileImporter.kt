package com.example.practicelistening.data.local

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.media.MediaMetadataRetriever
import android.provider.OpenableColumns
import androidx.core.net.toUri
import com.example.practicelistening.media.WaveformFileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class MediaImportStage {
    Copying,
    ProcessingWaveform
}

data class MediaImportProgress(
    val stage: MediaImportStage,
    val progress: Float? = null
)

object MediaFileImporter {
    fun deleteCopiedFiles(
        context: Context,
        mediaUri: String,
        waveformUri: String?
    ) {
        val mediaDirectory = File(context.filesDir, "media").canonicalFile
        listOfNotNull(mediaUri, waveformUri).forEach { storedUri ->
            val file = File(Uri.parse(storedUri).path.orEmpty()).canonicalFile
            val isAppMediaFile = file.path.startsWith(
                "${mediaDirectory.path}${File.separator}"
            )
            if (isAppMediaFile) file.delete()
        }
    }

    suspend fun import(
        context: Context,
        uri: Uri,
        dao: ListeningContentDao,
        onProgress: suspend (MediaImportProgress) -> Unit = {}
    ): Long = withContext(Dispatchers.IO) {
        suspend fun report(progress: MediaImportProgress) {
            withContext(Dispatchers.Main.immediate) {
                onProgress(progress)
            }
        }

        val resolver = context.contentResolver
        val originalName = resolver.getDisplayName(uri)
            ?: "media_${System.currentTimeMillis()}"
        val title = originalName.substringBeforeLast('.', originalName)
        val mimeType = resolver.getType(uri).orEmpty()
        val mediaType = when {
            mimeType.startsWith("video/") -> "VIDEO"
            mimeType.startsWith("audio/") -> "AUDIO"
            else -> error("Formato de archivo no compatible")
        }
        val durationMs = getDurationMs(context, uri)

        val mediaDirectory = File(context.filesDir, "media").apply { mkdirs() }
        val extension = originalName.substringAfterLast('.', "")
        val internalName = if (extension.isBlank()) {
            UUID.randomUUID().toString()
        } else {
            "${UUID.randomUUID()}.$extension"
        }
        val copiedFile = File(mediaDirectory, internalName)
        var waveformFile: File? = null

        try {
            report(MediaImportProgress(MediaImportStage.Copying))
            resolver.openInputStream(uri)?.use { input ->
                copiedFile.outputStream().use { output -> input.copyTo(output) }
            } ?: error("No se pudo leer el archivo seleccionado")

            report(MediaImportProgress(MediaImportStage.ProcessingWaveform, 0f))
            val generatedWaveformFile = WaveformFileStore.create(
                context = context,
                mediaFile = copiedFile,
                durationMs = durationMs,
                onProgress = { progress ->
                    report(
                        MediaImportProgress(
                            stage = MediaImportStage.ProcessingWaveform,
                            progress = progress
                        )
                    )
                }
            )
            waveformFile = generatedWaveformFile

            dao.insertContentWithInitialSentence(
                ListeningContentEntity(
                    title = title,
                    mediaUri = copiedFile.toUri().toString(),
                    mediaType = mediaType,
                    durationMs = durationMs,
                    level = null,
                    waveformUri = generatedWaveformFile.toUri().toString()
                )
            )
        } catch (exception: Exception) {
            copiedFile.delete()
            waveformFile?.delete()
            throw exception
        }
    }

    private fun ContentResolver.getDisplayName(uri: Uri): String? {
        query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) return cursor.getString(0)
            }
        return uri.lastPathSegment
    }

    fun getDurationMs(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } finally {
            retriever.release()
        }
    }
}
