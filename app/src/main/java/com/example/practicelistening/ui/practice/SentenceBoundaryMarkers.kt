package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.Sentence

/**
 * Builds sentence markers without assuming that one sentence's end is the next
 * sentence's start. Equal adjacent edges are represented by one shared marker.
 */
object SentenceBoundaryMarkers {
    fun selections(sentences: List<Sentence>): List<WaveformMarkerSelection.SentenceBoundary> {
        if (sentences.isEmpty()) return emptyList()

        return buildList {
            sentences.forEachIndexed { index, sentence ->
                val previous = sentences.getOrNull(index - 1)
                val next = sentences.getOrNull(index + 1)

                if (previous == null || previous.endTimeMs != sentence.startTimeMs) {
                    add(
                        WaveformMarkerSelection.SentenceBoundary(
                            startingSentenceId = sentence.id
                        )
                    )
                }

                if (next != null && sentence.endTimeMs == next.startTimeMs) {
                    add(
                        WaveformMarkerSelection.SentenceBoundary(
                            endingSentenceId = sentence.id,
                            startingSentenceId = next.id
                        )
                    )
                } else {
                    add(
                        WaveformMarkerSelection.SentenceBoundary(
                            endingSentenceId = sentence.id
                        )
                    )
                }
            }
        }
    }

    fun timeMs(
        selection: WaveformMarkerSelection.SentenceBoundary,
        sentences: List<Sentence>
    ): Long? {
        val endTimeMs = selection.endingSentenceId?.let { sentenceId ->
            sentences.firstOrNull { it.id == sentenceId }?.endTimeMs
                ?: return null
        }
        val startTimeMs = selection.startingSentenceId?.let { sentenceId ->
            sentences.firstOrNull { it.id == sentenceId }?.startTimeMs
                ?: return null
        }
        if (endTimeMs != null && startTimeMs != null && endTimeMs != startTimeMs) {
            return null
        }
        return endTimeMs ?: startTimeMs
    }

    fun normalize(
        selection: WaveformMarkerSelection.SentenceBoundary,
        sentences: List<Sentence>
    ): WaveformMarkerSelection.SentenceBoundary? {
        val markers = selections(sentences)
        if (selection.isShared) {
            return markers.firstOrNull {
                it.endingSentenceId == selection.endingSentenceId &&
                    it.startingSentenceId == selection.startingSentenceId
            }
        }

        val sentenceId = selection.endingSentenceId ?: selection.startingSentenceId
        return markers.firstOrNull { marker ->
            (selection.endingSentenceId == null ||
                marker.endingSentenceId == sentenceId) &&
                (selection.startingSentenceId == null ||
                    marker.startingSentenceId == sentenceId)
        }
    }

    fun markerId(selection: WaveformMarkerSelection.SentenceBoundary): String {
        return "boundary:${selection.endingSentenceId ?: "_"}:" +
            (selection.startingSentenceId ?: "_")
    }
}
