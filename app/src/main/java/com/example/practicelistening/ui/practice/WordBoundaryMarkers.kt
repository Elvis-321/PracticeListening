package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.AudioWord

object WordBoundaryMarkers {
    fun selections(words: List<AudioWord>): List<WaveformMarkerSelection.WordBoundary> {
        if (words.isEmpty()) return emptyList()
        return buildList {
            words.forEachIndexed { index, word ->
                val previous = words.getOrNull(index - 1)
                val next = words.getOrNull(index + 1)
                if (previous == null || previous.endTimeMs != word.startTimeMs) {
                    add(WaveformMarkerSelection.WordBoundary(startingWordId = word.id))
                }
                if (next != null && word.endTimeMs == next.startTimeMs) {
                    add(
                        WaveformMarkerSelection.WordBoundary(
                            endingWordId = word.id,
                            startingWordId = next.id
                        )
                    )
                } else {
                    add(WaveformMarkerSelection.WordBoundary(endingWordId = word.id))
                }
            }
        }
    }

    fun timeMs(
        selection: WaveformMarkerSelection.WordBoundary,
        words: List<AudioWord>
    ): Long? {
        val endTimeMs = selection.endingWordId?.let { wordId ->
            words.firstOrNull { it.id == wordId }?.endTimeMs ?: return null
        }
        val startTimeMs = selection.startingWordId?.let { wordId ->
            words.firstOrNull { it.id == wordId }?.startTimeMs ?: return null
        }
        if (endTimeMs != null && startTimeMs != null && endTimeMs != startTimeMs) {
            return null
        }
        return endTimeMs ?: startTimeMs
    }

    fun normalize(
        selection: WaveformMarkerSelection.WordBoundary,
        words: List<AudioWord>
    ): WaveformMarkerSelection.WordBoundary? {
        val markers = selections(words)
        if (selection.isShared) {
            return markers.firstOrNull {
                it.endingWordId == selection.endingWordId &&
                    it.startingWordId == selection.startingWordId
            }
        }
        val wordId = selection.endingWordId ?: selection.startingWordId
        return markers.firstOrNull { marker ->
            (selection.endingWordId == null || marker.endingWordId == wordId) &&
                (selection.startingWordId == null || marker.startingWordId == wordId)
        }
    }

    fun markerId(selection: WaveformMarkerSelection.WordBoundary): String {
        return "word-boundary:${selection.endingWordId ?: "_"}:" +
            (selection.startingWordId ?: "_")
    }
}
