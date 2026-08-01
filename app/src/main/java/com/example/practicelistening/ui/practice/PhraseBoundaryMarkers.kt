package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.Phrase

object PhraseBoundaryMarkers {
    fun selections(phrases: List<Phrase>): List<WaveformMarkerSelection.PhraseBoundary> {
        if (phrases.isEmpty()) return emptyList()
        return buildList {
            phrases.forEachIndexed { index, phrase ->
                val previous = phrases.getOrNull(index - 1)
                val next = phrases.getOrNull(index + 1)
                if (previous == null || previous.endTimeMs != phrase.startTimeMs) {
                    add(WaveformMarkerSelection.PhraseBoundary(startingPhraseId = phrase.id))
                }
                if (next != null && phrase.endTimeMs == next.startTimeMs) {
                    add(
                        WaveformMarkerSelection.PhraseBoundary(
                            endingPhraseId = phrase.id,
                            startingPhraseId = next.id
                        )
                    )
                } else {
                    add(WaveformMarkerSelection.PhraseBoundary(endingPhraseId = phrase.id))
                }
            }
        }
    }

    fun timeMs(
        selection: WaveformMarkerSelection.PhraseBoundary,
        phrases: List<Phrase>
    ): Long? {
        val endTimeMs = selection.endingPhraseId?.let { phraseId ->
            phrases.firstOrNull { it.id == phraseId }?.endTimeMs ?: return null
        }
        val startTimeMs = selection.startingPhraseId?.let { phraseId ->
            phrases.firstOrNull { it.id == phraseId }?.startTimeMs ?: return null
        }
        if (endTimeMs != null && startTimeMs != null && endTimeMs != startTimeMs) {
            return null
        }
        return endTimeMs ?: startTimeMs
    }

    fun normalize(
        selection: WaveformMarkerSelection.PhraseBoundary,
        phrases: List<Phrase>
    ): WaveformMarkerSelection.PhraseBoundary? {
        val markers = selections(phrases)
        if (selection.isShared) {
            return markers.firstOrNull {
                it.endingPhraseId == selection.endingPhraseId &&
                    it.startingPhraseId == selection.startingPhraseId
            }
        }
        val phraseId = selection.endingPhraseId ?: selection.startingPhraseId
        return markers.firstOrNull { marker ->
            (selection.endingPhraseId == null || marker.endingPhraseId == phraseId) &&
                (selection.startingPhraseId == null || marker.startingPhraseId == phraseId)
        }
    }

    fun markerId(selection: WaveformMarkerSelection.PhraseBoundary): String {
        return "phrase-boundary:${selection.endingPhraseId ?: "_"}:" +
            (selection.startingPhraseId ?: "_")
    }
}
