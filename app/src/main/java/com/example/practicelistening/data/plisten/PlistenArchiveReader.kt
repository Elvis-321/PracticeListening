package com.example.practicelistening.data.plisten

import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

internal object PlistenArchiveReader {
    fun read(input: InputStream, workingDirectory: File): ExtractedPlistenPackage {
        requireWorkingDirectory(workingDirectory)
        val extractedPaths = extractArchive(input, workingDirectory)
        val manifestFile = File(workingDirectory, MANIFEST_PATH)
        requirePackage(manifestFile.isFile) {
            "El paquete no contiene manifest.json"
        }

        val manifest = PlistenJsonParser.parseManifest(manifestFile.readUtf8())
        validateRelativePath(manifest.contentPath)
        validateRelativePath(manifest.media.path)
        val expectedPaths = setOf(
            MANIFEST_PATH,
            manifest.contentPath,
            manifest.media.path
        )
        requirePackage(extractedPaths == expectedPaths) {
            "El paquete contiene archivos inesperados o le faltan archivos"
        }

        val contentFile = safeFile(workingDirectory, manifest.contentPath)
        requirePackage(contentFile.isFile) {
            "No existe ${manifest.contentPath}"
        }
        val mediaFile = safeFile(workingDirectory, manifest.media.path)
        requirePackage(mediaFile.isFile) {
            "No existe ${manifest.media.path}"
        }
        requirePackage(mediaFile.length() > 0L) {
            "El archivo multimedia está vacío"
        }

        val actualChecksum = sha256(mediaFile)
        requirePackage(actualChecksum.equals(manifest.media.sha256, ignoreCase = true)) {
            "El checksum SHA-256 del archivo multimedia no coincide"
        }

        val document = PlistenJsonParser.parseDocument(contentFile.readUtf8())
        validateMediaMetadata(manifest, document)
        return ExtractedPlistenPackage(
            manifest = manifest,
            document = document,
            mediaFile = mediaFile
        )
    }

    private fun extractArchive(input: InputStream, workingDirectory: File): Set<String> {
        val paths = linkedSetOf<String>()
        var entryCount = 0
        var totalBytes = 0L
        try {
            ZipInputStream(BufferedInputStream(input)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount += 1
                    requirePackage(entryCount <= MAX_ENTRY_COUNT) {
                        "El paquete contiene demasiados archivos"
                    }
                    val path = entry.name
                    validateRelativePath(path, allowDirectory = entry.isDirectory)
                    if (entry.isDirectory) {
                        safeFile(workingDirectory, path).mkdirs()
                        zip.closeEntry()
                        continue
                    }
                    requirePackage(paths.add(path)) {
                        "El paquete repite el archivo $path"
                    }

                    val destination = safeFile(workingDirectory, path)
                    val parent = destination.parentFile
                    requirePackage(
                        parent != null && (parent.isDirectory || parent.mkdirs())
                    ) {
                        "No se pudo preparar el paquete"
                    }
                    destination.outputStream().buffered().use { output ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        var fileBytes = 0L
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            if (count == 0) continue
                            fileBytes += count
                            totalBytes += count
                            requirePackage(fileBytes <= limitFor(path)) {
                                "$path supera el tamaño permitido"
                            }
                            requirePackage(totalBytes <= MAX_TOTAL_BYTES) {
                                "El paquete supera el tamaño permitido"
                            }
                            output.write(buffer, 0, count)
                        }
                    }
                    zip.closeEntry()
                }
            }
        } catch (error: PlistenFormatException) {
            throw error
        } catch (error: ZipException) {
            throw PlistenFormatException("El archivo .plisten no es un ZIP válido")
        } catch (error: Exception) {
            throw PlistenFormatException(
                error.message ?: "No se pudo leer el archivo .plisten"
            )
        }
        requirePackage(paths.isNotEmpty()) {
            "El archivo .plisten está vacío"
        }
        return paths
    }

    private fun validateMediaMetadata(
        manifest: PlistenManifest,
        document: PlistenDocument
    ) {
        val mimeType = manifest.media.mimeType.lowercase()
        val expectedPrefix = when (document.content.mediaType) {
            "AUDIO" -> "audio/"
            "VIDEO" -> "video/"
            else -> error("Tipo multimedia validado previamente")
        }
        requirePackage(mimeType.startsWith(expectedPrefix)) {
            "El MIME ${manifest.media.mimeType} no corresponde a " +
                document.content.mediaType
        }
    }

    private fun validateRelativePath(path: String, allowDirectory: Boolean = false) {
        val candidate = if (allowDirectory) path.removeSuffix("/") else path
        requirePackage(candidate.isNotBlank()) { "El paquete contiene una ruta vacía" }
        requirePackage(!candidate.startsWith('/') && '\\' !in candidate) {
            "El paquete contiene una ruta no segura"
        }
        val segments = candidate.split('/')
        requirePackage(segments.none { it.isBlank() || it == "." || it == ".." }) {
            "El paquete contiene una ruta no segura"
        }
        requirePackage(':' !in segments.first()) {
            "El paquete contiene una ruta no segura"
        }
    }

    private fun safeFile(root: File, relativePath: String): File {
        val rootPath = root.canonicalFile
        val target = File(rootPath, relativePath).canonicalFile
        requirePackage(
            target.path.startsWith("${rootPath.path}${File.separator}")
        ) {
            "El paquete intenta escribir fuera de su carpeta temporal"
        }
        return target
    }

    private fun requireWorkingDirectory(directory: File) {
        requirePackage(directory.mkdirs() || directory.isDirectory) {
            "No se pudo crear la carpeta temporal de importación"
        }
        requirePackage(directory.list()?.isEmpty() == true) {
            "La carpeta temporal de importación debe estar vacía"
        }
    }

    private fun File.readUtf8(): String {
        requirePackage(length() <= MAX_JSON_BYTES) {
            "$name supera el tamaño permitido"
        }
        return readText(Charsets.UTF_8)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString(separator = "") { byte ->
            "%02x".format(byte.toInt() and 0xff)
        }
    }

    private fun limitFor(path: String): Long {
        return if (path.endsWith(".json", ignoreCase = true)) {
            MAX_JSON_BYTES
        } else {
            MAX_MEDIA_BYTES
        }
    }

    private inline fun requirePackage(condition: Boolean, message: () -> String) {
        if (!condition) throw PlistenFormatException(message())
    }

    private const val MANIFEST_PATH = "manifest.json"
    private const val BUFFER_SIZE = 32 * 1024
    private const val MAX_ENTRY_COUNT = 8
    private const val MAX_JSON_BYTES = 4L * 1024L * 1024L
    private const val MAX_MEDIA_BYTES = 512L * 1024L * 1024L
    private const val MAX_TOTAL_BYTES = MAX_MEDIA_BYTES + (2L * MAX_JSON_BYTES)
}
