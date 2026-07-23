package com.example.practicelistening.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackCompletionPolicyTest {
    @Test
    fun completedPausedSentence_returnsToStart() {
        assertTrue(
            PlaybackCompletionPolicy.shouldReturnToSentenceStart(
                isPlaying = false,
                playWhenReady = false,
                currentPositionMs = 2_000L,
                durationMs = 2_000L
            )
        )
    }

    @Test
    fun manualPauseInsideSentence_keepsCurrentPosition() {
        assertFalse(
            PlaybackCompletionPolicy.shouldReturnToSentenceStart(
                isPlaying = false,
                playWhenReady = false,
                currentPositionMs = 1_500L,
                durationMs = 2_000L
            )
        )
    }

    @Test
    fun loopingSentence_doesNotReturnToStartWhilePlaybackIsRequested() {
        assertFalse(
            PlaybackCompletionPolicy.shouldReturnToSentenceStart(
                isPlaying = false,
                playWhenReady = true,
                currentPositionMs = 2_000L,
                durationMs = 2_000L
            )
        )
    }
}
