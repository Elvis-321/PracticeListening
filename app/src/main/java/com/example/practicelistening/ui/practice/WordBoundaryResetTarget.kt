package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.AudioWord

internal data class WordBoundaryResetTarget(
    val endingWordId: Long?,
    val startingWordId: Long?,
    val boundaryTimeMs: Long
) {
    fun resolve(words: List<AudioWord>): AudioWord? {
        if (endingWordId == null && startingWordId == null) return null
        val endingWord = endingWordId?.let { wordId ->
            words.firstOrNull { it.id == wordId }
                ?.takeIf { it.endTimeMs == boundaryTimeMs }
                ?: return null
        }
        val startingWord = startingWordId?.let { wordId ->
            words.firstOrNull { it.id == wordId }
                ?.takeIf { it.startTimeMs == boundaryTimeMs }
                ?: return null
        }
        return startingWord ?: endingWord
    }

    fun selection(): WaveformMarkerSelection.WordBoundary {
        return WaveformMarkerSelection.WordBoundary(
            endingWordId = endingWordId,
            startingWordId = startingWordId
        )
    }
}
