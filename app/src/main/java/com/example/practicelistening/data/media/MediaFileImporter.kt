package com.example.practicelistening.data.media

import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.net.toUri
import com.example.practicelistening.domain.importing.MediaImportProgress
import com.example.practicelistening.domain.importing.MediaImportStage
import com.example.practicelistening.media.WaveformFileStore
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

internal data class PreparedMedia(
    val title: String,
    val mediaUri: String,
    val mediaType: String,
    val mediaMimeType: String?,
    val durationMs: Long,
    val waveformUri: String
)

internal data class StoredMedia(
    val mediaUri: String,
    val waveformUri: String
)

internal object MediaFileImporter {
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

    suspend fun prepare(
        context: Context,
        uri: Uri,
        onProgress: suspend (MediaImportProgress) -> Unit = {}
    ): PreparedMedia = withContext(Dispatchers.IO) {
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

            PreparedMedia(
                title = title,
                mediaUri = copiedFile.toUri().toString(),
                mediaType = mediaType,
                mediaMimeType = mimeType.ifBlank { null },
                durationMs = durationMs,
                waveformUri = generatedWaveformFile.toUri().toString()
            )
        } catch (exception: Exception) {
            copiedFile.delete()
            waveformFile?.delete()
            throw exception
        }
    }

    suspend fun installPackageMedia(
        context: Context,
        sourceFile: File,
        sourcePath: String,
        mimeType: String,
        declaredDurationMs: Long,
        onProgress: suspend (MediaImportProgress) -> Unit = {}
    ): StoredMedia = withContext(Dispatchers.IO) {
        val actualDurationMs = getDurationMs(context, sourceFile.toUri())
        require(actualDurationMs > 0L) {
            "No se pudo obtener la duración del archivo multimedia"
        }
        val durationToleranceMs = max(
            MIN_DURATION_TOLERANCE_MS,
            declaredDurationMs / DURATION_TOLERANCE_DIVISOR
        )
        require(abs(actualDurationMs - declaredDurationMs) <= durationToleranceMs) {
            "La duración del medio no coincide con content.durationMs"
        }

        val mediaDirectory = File(context.filesDir, "media").apply { mkdirs() }
        val extension = safeExtension(sourcePath, mimeType)
        val storedFile = File(mediaDirectory, "${UUID.randomUUID()}.$extension")
        var waveformFile: File? = null
        try {
            reportProgress(
                MediaImportProgress(MediaImportStage.Copying, 0f),
                onProgress
            )
            sourceFile.inputStream().buffered().use { input ->
                storedFile.outputStream().buffered().use { output ->
                    val buffer = ByteArray(COPY_BUFFER_SIZE)
                    var copiedBytes = 0L
                    var lastReportedPercent = -1
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        output.write(buffer, 0, count)
                        copiedBytes += count
                        val fraction = if (sourceFile.length() > 0L) {
                            copiedBytes.toFloat() / sourceFile.length().toFloat()
                        } else {
                            1f
                        }
                        val percent = (fraction * 100f).toInt().coerceIn(0, 100)
                        if (percent != lastReportedPercent) {
                            lastReportedPercent = percent
                            reportProgress(
                                MediaImportProgress(
                                    MediaImportStage.Copying,
                                    fraction.coerceIn(0f, 1f)
                                ),
                                onProgress
                            )
                        }
                    }
                }
            }

            reportProgress(
                MediaImportProgress(MediaImportStage.ProcessingWaveform, 0f),
                onProgress
            )
            val generatedWaveformFile = WaveformFileStore.create(
                context = context,
                mediaFile = storedFile,
                durationMs = declaredDurationMs,
                onProgress = { progress ->
                    reportProgress(
                        MediaImportProgress(
                            MediaImportStage.ProcessingWaveform,
                            progress
                        ),
                        onProgress
                    )
                }
            )
            waveformFile = generatedWaveformFile
            StoredMedia(
                mediaUri = storedFile.toUri().toString(),
                waveformUri = generatedWaveformFile.toUri().toString()
            )
        } catch (error: Exception) {
            storedFile.delete()
            waveformFile?.delete()
            throw error
        }
    }

    private fun ContentResolver.getDisplayName(uri: Uri): String? {
        query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) return cursor.getString(0)
            }
        return uri.lastPathSegment
    }

    private fun getDurationMs(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } finally {
            retriever.release()
        }
    }

    private fun safeExtension(sourcePath: String, mimeType: String): String {
        val extension = sourcePath.substringAfterLast('.', "").lowercase()
        if (extension in SUPPORTED_EXTENSIONS) return extension
        return when (mimeType.lowercase()) {
            "audio/mpeg" -> "mp3"
            "audio/mp4", "audio/x-m4a" -> "m4a"
            "audio/aac" -> "aac"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/ogg" -> "ogg"
            "audio/opus" -> "opus"
            "audio/flac" -> "flac"
            "video/webm" -> "webm"
            "video/quicktime" -> "mov"
            "video/x-matroska" -> "mkv"
            else -> "mp4"
        }
    }

    private suspend fun reportProgress(
        progress: MediaImportProgress,
        onProgress: suspend (MediaImportProgress) -> Unit
    ) {
        withContext(Dispatchers.Main.immediate) {
            onProgress(progress)
        }
    }

    private const val COPY_BUFFER_SIZE = 32 * 1024
    private const val MIN_DURATION_TOLERANCE_MS = 1_500L
    private const val DURATION_TOLERANCE_DIVISOR = 50L
    private val SUPPORTED_EXTENSIONS = setOf(
        "aac",
        "flac",
        "m4a",
        "m4v",
        "mkv",
        "mov",
        "mp3",
        "mp4",
        "ogg",
        "opus",
        "wav",
        "webm"
    )
}
