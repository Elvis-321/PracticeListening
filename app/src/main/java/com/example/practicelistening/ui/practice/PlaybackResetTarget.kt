package com.example.practicelistening.ui.practice

import com.example.practicelistening.domain.model.Sentence

/**
 * Playback is repositioned only after Room exposes the completed mutation.
 */
internal sealed interface PlaybackResetTarget {
    fun resolve(sentences: List<Sentence>): Sentence?

    data class SplitRightSentence(
        val leftSentenceId: Long,
        val splitTimeMs: Long,
        val originalEndTimeMs: Long
    ) : PlaybackResetTarget {
        override fun resolve(sentences: List<Sentence>): Sentence? {
            val leftIndex = sentences.indexOfFirst { it.id == leftSentenceId }
            if (leftIndex !in 0 until sentences.lastIndex) return null

            val left = sentences[leftIndex]
            val right = sentences[leftIndex + 1]
            return right.takeIf {
                left.endTimeMs == splitTimeMs &&
                    it.startTimeMs == splitTimeMs &&
                    it.endTimeMs == originalEndTimeMs
            }
        }
    }

    data class MergedSentence(
        val leftSentenceId: Long,
        val removedRightSentenceId: Long,
        val mergedEndTimeMs: Long
    ) : PlaybackResetTarget {
        override fun resolve(sentences: List<Sentence>): Sentence? {
            if (sentences.any { it.id == removedRightSentenceId }) return null
            return sentences.firstOrNull {
                it.id == leftSentenceId && it.endTimeMs == mergedEndTimeMs
            }
        }
    }

    data class MovedSentenceBoundary(
        val endingSentenceId: Long?,
        val startingSentenceId: Long?,
        val boundaryTimeMs: Long
    ) : PlaybackResetTarget {
        override fun resolve(sentences: List<Sentence>): Sentence? {
            if (endingSentenceId == null && startingSentenceId == null) return null
            val endingSentence = endingSentenceId?.let { sentenceId ->
                sentences.firstOrNull { it.id == sentenceId }
                    ?.takeIf { it.endTimeMs == boundaryTimeMs }
                    ?: return null
            }
            val startingSentence = startingSentenceId?.let { sentenceId ->
                sentences.firstOrNull { it.id == sentenceId }
                    ?.takeIf { it.startTimeMs == boundaryTimeMs }
                    ?: return null
            }
            return startingSentence ?: endingSentence
        }
    }
}
