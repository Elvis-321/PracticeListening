package com.example.practicelistening.domain.timeline

import com.example.practicelistening.domain.model.Phrase

object PhraseTimeline {
    fun phrasesForSentence(
        phrases: List<Phrase>,
        sentenceId: Long
    ): List<Phrase> = phrases
        .filter { it.sentenceId == sentenceId }
        .sortedWith(PHRASE_ORDER)

    fun phraseAt(phrases: List<Phrase>, positionMs: Long): Phrase? {
        return phrases.firstOrNull { phrase ->
            positionMs >= phrase.startTimeMs && positionMs < phrase.endTimeMs
        } ?: phrases.lastOrNull()?.takeIf { positionMs == it.endTimeMs }
    }

    fun previousPlaybackTarget(
        phrases: List<Phrase>,
        activePhraseId: Long?,
        positionMs: Long
    ): Phrase? {
        val pivotIndex = pivotIndex(phrases, activePhraseId, positionMs)
        if (pivotIndex < 0) {
            return phrases.lastOrNull { it.startTimeMs < positionMs }
        }
        val phrase = phrases[pivotIndex]
        val elapsedMs = (positionMs - phrase.startTimeMs).coerceAtLeast(0L)
        val restartThresholdMs = SentenceTimingPolicy.previousRestartThresholdMs(
            phrase.endTimeMs - phrase.startTimeMs
        )
        return phrases.getOrNull(
            if (elapsedMs < restartThresholdMs) pivotIndex - 1 else pivotIndex
        )
    }

    fun nextPlaybackTarget(
        phrases: List<Phrase>,
        activePhraseId: Long?,
        positionMs: Long
    ): Phrase? {
        val pivotIndex = pivotIndex(phrases, activePhraseId, positionMs)
        return if (pivotIndex >= 0) {
            phrases.getOrNull(pivotIndex + 1)
        } else {
            phrases.firstOrNull { it.startTimeMs > positionMs }
        }
    }

    fun previousBoundaryTime(phrases: List<Phrase>, positionMs: Long): Long? {
        return boundaryTimes(phrases).lastOrNull { it < positionMs }
    }

    fun nextBoundaryTime(phrases: List<Phrase>, positionMs: Long): Long? {
        return boundaryTimes(phrases).firstOrNull { it > positionMs }
    }

    private fun pivotIndex(
        phrases: List<Phrase>,
        activePhraseId: Long?,
        positionMs: Long
    ): Int {
        val activeIndex = phrases.indexOfFirst { it.id == activePhraseId }
        if (activeIndex >= 0) return activeIndex
        val phraseAtPosition = phraseAt(phrases, positionMs)
        return phrases.indexOfFirst { it.id == phraseAtPosition?.id }
    }

    private fun boundaryTimes(phrases: List<Phrase>): List<Long> = phrases
        .flatMap { listOf(it.startTimeMs, it.endTimeMs) }
        .distinct()
        .sorted()

    private val PHRASE_ORDER = compareBy<Phrase> { it.position }
        .thenBy { it.startTimeMs }
        .thenBy { it.endTimeMs }
        .thenBy { it.id }
}
