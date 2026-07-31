package com.example.practicelistening.data.plisten

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

internal object PlistenJsonParser {
    private val json = Json {
        isLenient = false
    }

    fun parseManifest(source: String): PlistenManifest {
        val root = parseObject(source, "manifest.json")
        val media = root.requiredObject("media", "manifest.media")
        return PlistenManifest(
            format = root.requiredString("format", "manifest.format"),
            formatVersion = root.requiredInt(
                "formatVersion",
                "manifest.formatVersion"
            ),
            createdAt = root.requiredString("createdAt", "manifest.createdAt"),
            contentPath = root.requiredString(
                "contentPath",
                "manifest.contentPath"
            ),
            media = PlistenMediaManifest(
                path = media.requiredString("path", "manifest.media.path"),
                mimeType = media.requiredString(
                    "mimeType",
                    "manifest.media.mimeType"
                ),
                sha256 = media.requiredString(
                    "sha256",
                    "manifest.media.sha256"
                )
            )
        ).also(::validateManifest)
    }

    fun parseDocument(source: String): PlistenDocument {
        val root = parseObject(source, "content.json")
        val contentObject = root.requiredObject("content", "content")
        val document = PlistenDocument(
            schemaVersion = root.requiredInt("schemaVersion", "schemaVersion"),
            content = parseContent(contentObject)
        )
        validateDocument(document)
        return document
    }

    private fun parseContent(value: JsonObject): PlistenContent {
        return PlistenContent(
            title = value.requiredString("title", "content.title"),
            mediaType = value.requiredString("mediaType", "content.mediaType"),
            durationMs = value.requiredLong("durationMs", "content.durationMs"),
            languageCode = value.optionalString(
                "languageCode",
                "content.languageCode"
            ),
            level = value.optionalString("level", "content.level"),
            transcriptionText = value.optionalString(
                "transcriptionText",
                "content.transcriptionText"
            ),
            translationText = value.optionalString(
                "translationText",
                "content.translationText"
            ),
            sentences = value.requiredArray(
                "sentences",
                "content.sentences"
            ).mapIndexed { index, element ->
                parseSentence(element.requireObject("content.sentences[$index]"), index)
            }
        )
    }

    private fun parseSentence(value: JsonObject, index: Int): PlistenSentence {
        val path = "content.sentences[$index]"
        return PlistenSentence(
            position = value.requiredInt("position", "$path.position"),
            originalText = value.requiredString("originalText", "$path.originalText"),
            translatedText = value.requiredString(
                "translatedText",
                "$path.translatedText"
            ),
            isHighlighted = value.requiredBoolean(
                "isHighlighted",
                "$path.isHighlighted"
            ),
            startTimeMs = value.requiredLong("startTimeMs", "$path.startTimeMs"),
            endTimeMs = value.requiredLong("endTimeMs", "$path.endTimeMs"),
            phrases = value.requiredArray("phrases", "$path.phrases")
                .mapIndexed { phraseIndex, element ->
                    parsePhrase(
                        element.requireObject("$path.phrases[$phraseIndex]"),
                        sentenceIndex = index,
                        phraseIndex = phraseIndex
                    )
                }
        )
    }

    private fun parsePhrase(
        value: JsonObject,
        sentenceIndex: Int,
        phraseIndex: Int
    ): PlistenPhrase {
        val path = "content.sentences[$sentenceIndex].phrases[$phraseIndex]"
        return PlistenPhrase(
            position = value.requiredInt("position", "$path.position"),
            transcriptionText = value.requiredString(
                "transcriptionText",
                "$path.transcriptionText"
            ),
            translationText = value.optionalString(
                "translationText",
                "$path.translationText"
            ),
            startTimeMs = value.requiredLong("startTimeMs", "$path.startTimeMs"),
            endTimeMs = value.requiredLong("endTimeMs", "$path.endTimeMs"),
            words = value.requiredArray("words", "$path.words")
                .mapIndexed { wordIndex, element ->
                    parseWord(
                        element.requireObject("$path.words[$wordIndex]"),
                        path = "$path.words[$wordIndex]"
                    )
                }
        )
    }

    private fun parseWord(value: JsonObject, path: String): PlistenWord {
        return PlistenWord(
            position = value.requiredInt("position", "$path.position"),
            transcriptionText = value.requiredString(
                "transcriptionText",
                "$path.transcriptionText"
            ),
            startTimeMs = value.requiredLong("startTimeMs", "$path.startTimeMs"),
            endTimeMs = value.requiredLong("endTimeMs", "$path.endTimeMs"),
            confidence = value.optionalFloat("confidence", "$path.confidence")
        )
    }

    private fun validateManifest(manifest: PlistenManifest) {
        requireFormat(manifest.format == FORMAT) {
            "El manifiesto no pertenece al formato .plisten"
        }
        requireFormat(manifest.formatVersion == FORMAT_VERSION) {
            "Versión .plisten no compatible: ${manifest.formatVersion}"
        }
        requireFormat(manifest.createdAt.isNotBlank()) {
            "manifest.createdAt está vacío"
        }
        requireFormat(manifest.media.mimeType.isNotBlank()) {
            "manifest.media.mimeType está vacío"
        }
        requireFormat(SHA_256.matches(manifest.media.sha256)) {
            "manifest.media.sha256 no es un SHA-256 válido"
        }
    }

    private fun validateDocument(document: PlistenDocument) {
        requireFormat(document.schemaVersion == SCHEMA_VERSION) {
            "Versión de contenido no compatible: ${document.schemaVersion}"
        }
        val content = document.content
        requireFormat(content.title.isNotBlank()) {
            "content.title está vacío"
        }
        requireFormat(content.title.length <= MAX_TITLE_LENGTH) {
            "content.title es demasiado largo"
        }
        requireFormat(content.mediaType in SUPPORTED_MEDIA_TYPES) {
            "content.mediaType debe ser AUDIO o VIDEO"
        }
        requireFormat(content.durationMs > 0L) {
            "content.durationMs debe ser mayor que cero"
        }
        requireFormat(content.level == null || content.level in SUPPORTED_LEVELS) {
            "content.level no es compatible"
        }
        requireFormat(content.sentences.isNotEmpty()) {
            "La práctica debe contener al menos una oración"
        }

        validatePositions(content.sentences.map { it.position }, "oración")
        var previousSentenceEnd = 0L
        content.sentences.forEachIndexed { sentenceIndex, sentence ->
            val path = "content.sentences[$sentenceIndex]"
            validateInterval(
                startTimeMs = sentence.startTimeMs,
                endTimeMs = sentence.endTimeMs,
                parentStartTimeMs = 0L,
                parentEndTimeMs = content.durationMs,
                path = path
            )
            requireFormat(sentence.startTimeMs >= previousSentenceEnd) {
                "$path se superpone con la oración anterior"
            }
            previousSentenceEnd = sentence.endTimeMs
            requireFormat(sentence.phrases.isNotEmpty()) {
                "$path debe contener al menos una frase"
            }
            validatePositions(sentence.phrases.map { it.position }, "frase", path)

            var previousPhraseEnd = sentence.startTimeMs
            sentence.phrases.forEachIndexed { phraseIndex, phrase ->
                val phrasePath = "$path.phrases[$phraseIndex]"
                validateInterval(
                    startTimeMs = phrase.startTimeMs,
                    endTimeMs = phrase.endTimeMs,
                    parentStartTimeMs = sentence.startTimeMs,
                    parentEndTimeMs = sentence.endTimeMs,
                    path = phrasePath
                )
                requireFormat(phrase.startTimeMs >= previousPhraseEnd) {
                    "$phrasePath se superpone con la frase anterior"
                }
                previousPhraseEnd = phrase.endTimeMs
                validatePositions(phrase.words.map { it.position }, "palabra", phrasePath)

                var previousWordEnd = phrase.startTimeMs
                phrase.words.forEachIndexed { wordIndex, word ->
                    val wordPath = "$phrasePath.words[$wordIndex]"
                    validateInterval(
                        startTimeMs = word.startTimeMs,
                        endTimeMs = word.endTimeMs,
                        parentStartTimeMs = phrase.startTimeMs,
                        parentEndTimeMs = phrase.endTimeMs,
                        path = wordPath
                    )
                    requireFormat(word.startTimeMs >= previousWordEnd) {
                        "$wordPath se superpone con la palabra anterior"
                    }
                    previousWordEnd = word.endTimeMs
                    requireFormat(
                        word.confidence == null || word.confidence in 0f..1f
                    ) {
                        "$wordPath.confidence debe estar entre 0 y 1"
                    }
                }
            }
        }
    }

    private fun validatePositions(
        positions: List<Int>,
        elementName: String,
        parentPath: String = "content"
    ) {
        positions.forEachIndexed { index, position ->
            requireFormat(position == index) {
                "Las posiciones de $elementName en $parentPath deben comenzar en 0 " +
                    "y ser consecutivas"
            }
        }
    }

    private fun validateInterval(
        startTimeMs: Long,
        endTimeMs: Long,
        parentStartTimeMs: Long,
        parentEndTimeMs: Long,
        path: String
    ) {
        requireFormat(startTimeMs >= parentStartTimeMs) {
            "$path.startTimeMs está fuera de su elemento padre"
        }
        requireFormat(endTimeMs <= parentEndTimeMs) {
            "$path.endTimeMs está fuera de su elemento padre"
        }
        requireFormat(startTimeMs < endTimeMs) {
            "$path debe tener una duración mayor que cero"
        }
    }

    private fun parseObject(source: String, fileName: String): JsonObject {
        return try {
            json.parseToJsonElement(source).jsonObject
        } catch (error: Exception) {
            throw PlistenFormatException("$fileName no contiene un JSON válido")
        }
    }

    private fun JsonObject.requiredObject(name: String, path: String): JsonObject {
        return this[name].requireObject(path)
    }

    private fun JsonObject.requiredArray(name: String, path: String): JsonArray {
        return this[name] as? JsonArray
            ?: throw PlistenFormatException("$path debe ser una lista")
    }

    private fun JsonObject.requiredString(name: String, path: String): String {
        val primitive = this[name] as? JsonPrimitive
            ?: throw PlistenFormatException("Falta $path")
        if (!primitive.isString) {
            throw PlistenFormatException("$path debe ser texto")
        }
        return primitive.content
    }

    private fun JsonObject.optionalString(name: String, path: String): String? {
        val value = this[name] ?: return null
        if (value is JsonNull) return null
        val primitive = value as? JsonPrimitive
            ?: throw PlistenFormatException("$path debe ser texto o null")
        if (!primitive.isString) {
            throw PlistenFormatException("$path debe ser texto o null")
        }
        return primitive.content
    }

    private fun JsonObject.requiredInt(name: String, path: String): Int {
        return (this[name] as? JsonPrimitive)?.intOrNull
            ?: throw PlistenFormatException("$path debe ser un número entero")
    }

    private fun JsonObject.requiredLong(name: String, path: String): Long {
        return (this[name] as? JsonPrimitive)?.longOrNull
            ?: throw PlistenFormatException("$path debe ser un número entero")
    }

    private fun JsonObject.requiredBoolean(name: String, path: String): Boolean {
        return (this[name] as? JsonPrimitive)?.booleanOrNull
            ?: throw PlistenFormatException("$path debe ser true o false")
    }

    private fun JsonObject.optionalFloat(name: String, path: String): Float? {
        val value = this[name] ?: return null
        if (value is JsonNull) return null
        return (value as? JsonPrimitive)?.floatOrNull
            ?: throw PlistenFormatException("$path debe ser un número o null")
    }

    private fun JsonElement?.requireObject(path: String): JsonObject {
        return this as? JsonObject
            ?: throw PlistenFormatException("$path debe ser un objeto")
    }

    private inline fun requireFormat(condition: Boolean, message: () -> String) {
        if (!condition) throw PlistenFormatException(message())
    }

    private const val FORMAT = "plisten"
    private const val FORMAT_VERSION = 1
    private const val SCHEMA_VERSION = 1
    private const val MAX_TITLE_LENGTH = 300
    private val SHA_256 = Regex("[0-9a-fA-F]{64}")
    private val SUPPORTED_MEDIA_TYPES = setOf("AUDIO", "VIDEO")
    private val SUPPORTED_LEVELS = setOf("EASY", "INTERMEDIATE", "HARD")
}
