package com.example.practicelistening.data.plisten

import android.content.Context
import android.net.Uri
import com.example.practicelistening.data.media.MediaFileImporter
import com.example.practicelistening.data.media.StoredMedia
import com.example.practicelistening.domain.importing.MediaImportProgress
import com.example.practicelistening.domain.importing.MediaImportStage
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class PreparedPlistenImport(
    val manifest: PlistenManifest,
    val document: PlistenDocument,
    val storedMedia: StoredMedia
)

internal object PlistenPackageImporter {
    suspend fun prepare(
        context: Context,
        uri: Uri,
        onProgress: suspend (MediaImportProgress) -> Unit
    ): PreparedPlistenImport = withContext(Dispatchers.IO) {
        val workingDirectory = File(
            context.cacheDir,
            "plisten-import/${UUID.randomUUID()}"
        )
        var storedMedia: StoredMedia? = null
        try {
            report(
                MediaImportProgress(MediaImportStage.ReadingPackage),
                onProgress
            )
            val extractedPackage = context.contentResolver.openInputStream(uri)?.use { input ->
                PlistenArchiveReader.read(input, workingDirectory)
            } ?: throw PlistenFormatException("No se pudo abrir el archivo .plisten")

            report(
                MediaImportProgress(MediaImportStage.ValidatingPackage),
                onProgress
            )
            val installedMedia = MediaFileImporter.installPackageMedia(
                context = context,
                sourceFile = extractedPackage.mediaFile,
                sourcePath = extractedPackage.manifest.media.path,
                mimeType = extractedPackage.manifest.media.mimeType,
                declaredDurationMs = extractedPackage.document.content.durationMs,
                onProgress = onProgress
            )
            storedMedia = installedMedia
            PreparedPlistenImport(
                manifest = extractedPackage.manifest,
                document = extractedPackage.document,
                storedMedia = installedMedia
            )
        } catch (error: Exception) {
            storedMedia?.let { media ->
                MediaFileImporter.deleteCopiedFiles(
                    context = context,
                    mediaUri = media.mediaUri,
                    waveformUri = media.waveformUri
                )
            }
            throw error
        } finally {
            workingDirectory.deleteRecursively()
            workingDirectory.parentFile
                ?.takeIf { it.list()?.isEmpty() == true }
                ?.delete()
        }
    }

    private suspend fun report(
        progress: MediaImportProgress,
        onProgress: suspend (MediaImportProgress) -> Unit
    ) {
        withContext(Dispatchers.Main.immediate) {
            onProgress(progress)
        }
    }
}
