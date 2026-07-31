package com.example.practicelistening.data.repository

import com.example.practicelistening.data.local.ListeningContentEntity
import com.example.practicelistening.data.local.AudioWordEntity
import com.example.practicelistening.data.local.PhraseEntity
import com.example.practicelistening.data.local.SentenceEntity
import com.example.practicelistening.domain.model.ListeningContent
import com.example.practicelistening.domain.model.AudioWord
import com.example.practicelistening.domain.model.Phrase
import com.example.practicelistening.domain.model.Sentence
import com.example.practicelistening.domain.model.contentLevelFromValue

internal fun ListeningContentEntity.toDomain(): ListeningContent = ListeningContent(
    id = id,
    title = title,
    mediaUri = mediaUri,
    mediaType = mediaType,
    durationMs = durationMs,
    mediaMimeType = mediaMimeType,
    languageCode = languageCode,
    level = contentLevelFromValue(level),
    waveformUri = waveformUri,
    transcriptionText = transcriptionText,
    translationText = translationText
)

internal fun ListeningContent.toEntity(): ListeningContentEntity = ListeningContentEntity(
    id = id,
    title = title,
    mediaUri = mediaUri,
    mediaType = mediaType,
    durationMs = durationMs,
    mediaMimeType = mediaMimeType,
    languageCode = languageCode,
    level = level?.name,
    waveformUri = waveformUri,
    transcriptionText = transcriptionText,
    translationText = translationText
)

internal fun SentenceEntity.toDomain(): Sentence = Sentence(
    id = id,
    contentId = contentId,
    originalText = originalText,
    translatedText = translatedText,
    isHighlighted = isHighlighted,
    startTimeMs = startTimeMs,
    endTimeMs = endTimeMs,
    position = position
)

internal fun PhraseEntity.toDomain(): Phrase = Phrase(
    id = id,
    sentenceId = sentenceId,
    transcriptionText = transcriptionText,
    translationText = translationText,
    startTimeMs = startTimeMs,
    endTimeMs = endTimeMs,
    position = position
)

internal fun AudioWordEntity.toDomain(): AudioWord = AudioWord(
    id = id,
    phraseId = phraseId,
    transcriptionText = transcriptionText,
    startTimeMs = startTimeMs,
    endTimeMs = endTimeMs,
    position = position,
    confidence = confidence
)
