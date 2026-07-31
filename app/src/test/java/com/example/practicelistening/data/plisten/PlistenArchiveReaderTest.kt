package com.example.practicelistening.data.plisten

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlistenArchiveReaderTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun read_repositoryPackage_preservesNormalizedHierarchy() {
        val packageFile = repositoryPackage()
        val extractionDirectory = temporaryFolder.newFolder("real-package")

        val extracted = packageFile.inputStream().use { input ->
            PlistenArchiveReader.read(input, extractionDirectory)
        }

        assertEquals("plisten", extracted.manifest.format)
        assertEquals("audio/mpeg", extracted.manifest.media.mimeType)
        assertEquals("Work for your dreams", extracted.document.content.title)
        assertEquals(7, extracted.document.content.sentences.size)
        assertEquals(
            7,
            extracted.document.content.sentences.sumOf { it.phrases.size }
        )
        assertEquals(
            50,
            extracted.document.content.sentences.sumOf { sentence ->
                sentence.phrases.sumOf { it.words.size }
            }
        )
        assertEquals(172_871L, extracted.mediaFile.length())
    }

    @Test
    fun read_modifiedMedia_rejectsChecksumMismatch() {
        val archive = temporaryFolder.newFile("modified.plisten")
        writeArchive(
            archive,
            linkedMapOf(
                "manifest.json" to manifestJson("0".repeat(64)),
                "content.json" to validContentJson(),
                "media/source.mp3" to "modified media"
            )
        )

        val error = runCatching {
            archive.inputStream().use { input ->
                PlistenArchiveReader.read(
                    input,
                    temporaryFolder.newFolder("modified-package")
                )
            }
        }.exceptionOrNull()

        assertTrue(error is PlistenFormatException)
        assertTrue(error?.message.orEmpty().contains("checksum"))
    }

    @Test
    fun read_pathTraversal_rejectsEntryOutsideTemporaryDirectory() {
        val archive = temporaryFolder.newFile("unsafe.plisten")
        writeArchive(
            archive,
            linkedMapOf("../escaped.txt" to "unsafe")
        )
        val escapedFile = File(temporaryFolder.root, "escaped.txt")

        val error = runCatching {
            archive.inputStream().use { input ->
                PlistenArchiveReader.read(
                    input,
                    temporaryFolder.newFolder("unsafe-package")
                )
            }
        }.exceptionOrNull()

        assertTrue(error is PlistenFormatException)
        assertFalse(escapedFile.exists())
    }

    @Test
    fun parseDocument_overlappingWordsAreRejected() {
        val invalidContent = validContentJson().replace(
            "\"startTimeMs\": 500,\n" +
                "                \"endTimeMs\": 900,",
            "\"startTimeMs\": 300,\n" +
                "                \"endTimeMs\": 900,"
        )

        val error = runCatching {
            PlistenJsonParser.parseDocument(invalidContent)
        }.exceptionOrNull()

        assertTrue(error is PlistenFormatException)
        assertTrue(error?.message.orEmpty().contains("superpone"))
    }

    private fun repositoryPackage(): File {
        return listOf(
            File("Work for your dreams.plisten"),
            File("../Work for your dreams.plisten")
        ).firstOrNull(File::isFile)
            ?: error("No se encontró Work for your dreams.plisten")
    }

    private fun manifestJson(checksum: String): String =
        """
        {
          "format": "plisten",
          "formatVersion": 1,
          "createdAt": "2026-07-31T00:00:00-05:00",
          "contentPath": "content.json",
          "media": {
            "path": "media/source.mp3",
            "mimeType": "audio/mpeg",
            "sha256": "$checksum"
          }
        }
        """.trimIndent()

    private fun validContentJson(): String =
        """
        {
          "schemaVersion": 1,
          "content": {
            "title": "Test package",
            "mediaType": "AUDIO",
            "durationMs": 1000,
            "languageCode": "en",
            "level": null,
            "transcriptionText": "hello world",
            "translationText": "hola mundo",
            "sentences": [
              {
                "position": 0,
                "originalText": "hello world",
                "translatedText": "hola mundo",
                "isHighlighted": false,
                "startTimeMs": 0,
                "endTimeMs": 1000,
                "phrases": [
                  {
                    "position": 0,
                    "transcriptionText": "hello world",
                    "translationText": "hola mundo",
                    "startTimeMs": 0,
                    "endTimeMs": 1000,
                    "words": [
                      {
                        "position": 0,
                        "transcriptionText": "hello",
                        "startTimeMs": 0,
                        "endTimeMs": 400,
                        "confidence": 0.99
                      },
                      {
                        "position": 1,
                        "transcriptionText": "world",
                        "startTimeMs": 500,
                        "endTimeMs": 900,
                        "confidence": null
                      }
                    ]
                  }
                ]
              }
            ]
          }
        }
        """.trimIndent()

    private fun writeArchive(file: File, entries: Map<String, String>) {
        ZipOutputStream(FileOutputStream(file)).use { output ->
            entries.forEach { (path, text) ->
                output.putNextEntry(ZipEntry(path))
                output.write(text.toByteArray())
                output.closeEntry()
            }
        }
    }
}
