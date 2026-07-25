package com.example.practicelistening.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformPlaybackClockTest {
    @Test
    fun requestedPosition_isHeldWhilePlaybackStartsBehindIt() {
        var nowMs = 0L
        val clock = WaveformPlaybackClock { nowMs }
        clock.reset(
            positionMs = 1_000L,
            sentenceId = 1L,
            sentenceEndMs = 5_000L,
            holdUntilPlaying = true
        )

        nowMs = 16L
        assertEquals(
            1_000L,
            clock.update(
                actualPositionMs = 980L,
                sentenceId = 1L,
                sentenceEndMs = 5_000L,
                isPlaying = false,
                isPlaybackRequested = true
            )
        )
        nowMs = 32L
        assertEquals(
            1_000L,
            clock.update(
                actualPositionMs = 995L,
                sentenceId = 1L,
                sentenceEndMs = 5_000L,
                isPlaying = true,
                isPlaybackRequested = true
            )
        )

        nowMs = 48L
        assertEquals(
            1_001L,
            clock.update(
                actualPositionMs = 1_001L,
                sentenceId = 1L,
                sentenceEndMs = 5_000L,
                isPlaying = true,
                isPlaybackRequested = true
            )
        )
    }

    @Test
    fun cursorAtMediaStart_waitsForRealPlayerProgress() {
        var nowMs = 0L
        val clock = WaveformPlaybackClock { nowMs }
        clock.reset(
            positionMs = 0L,
            sentenceId = 1L,
            sentenceEndMs = 100L,
            holdUntilPlaying = true
        )

        nowMs = 16L
        assertEquals(
            0L,
            clock.update(
                actualPositionMs = 0L,
                sentenceId = 1L,
                sentenceEndMs = 100L,
                isPlaying = true,
                isPlaybackRequested = true
            )
        )
        nowMs = 32L
        assertEquals(
            1L,
            clock.update(
                actualPositionMs = 1L,
                sentenceId = 1L,
                sentenceEndMs = 100L,
                isPlaying = true,
                isPlaybackRequested = true
            )
        )
    }

    @Test
    fun smallMediaCorrection_neverMovesVisualPositionBackward() {
        var nowMs = 0L
        val clock = WaveformPlaybackClock { nowMs }
        clock.reset(1_000L, 1L, 5_000L, holdUntilPlaying = false)

        nowMs = 16L
        val beforeCorrection = clock.update(
            actualPositionMs = 1_016L,
            sentenceId = 1L,
            sentenceEndMs = 5_000L,
            isPlaying = true,
            isPlaybackRequested = true
        )
        nowMs = 32L
        val afterCorrection = clock.update(
            actualPositionMs = 1_008L,
            sentenceId = 1L,
            sentenceEndMs = 5_000L,
            isPlaying = true,
            isPlaybackRequested = true
        )

        assertTrue(afterCorrection >= beforeCorrection)
    }

    @Test
    fun intentionalLargeBackwardJump_isAppliedImmediately() {
        var nowMs = 0L
        val clock = WaveformPlaybackClock { nowMs }
        clock.reset(2_000L, 1L, 5_000L, holdUntilPlaying = false)

        nowMs = 16L
        clock.update(
            actualPositionMs = 2_016L,
            sentenceId = 1L,
            sentenceEndMs = 5_000L,
            isPlaying = true,
            isPlaybackRequested = true
        )
        nowMs = 32L
        val position = clock.update(
            actualPositionMs = 500L,
            sentenceId = 1L,
            sentenceEndMs = 5_000L,
            isPlaying = true,
            isPlaybackRequested = true
        )

        assertEquals(500L, position)
    }

    @Test
    fun sentenceChange_resetsVisualPosition() {
        var nowMs = 0L
        val clock = WaveformPlaybackClock { nowMs }
        clock.reset(2_000L, 1L, 3_000L, holdUntilPlaying = false)

        nowMs = 16L
        val position = clock.update(
            actualPositionMs = 3_000L,
            sentenceId = 2L,
            sentenceEndMs = 6_000L,
            isPlaying = true,
            isPlaybackRequested = true
        )

        assertEquals(3_000L, position)
    }

    @Test
    fun completedShortSentence_resetsVisualPositionToStart() {
        listOf(100L, 200L).forEach { durationMs ->
            var nowMs = 0L
            val clock = WaveformPlaybackClock { nowMs }
            clock.reset(0L, 1L, durationMs, holdUntilPlaying = false)

            nowMs = durationMs
            clock.update(
                actualPositionMs = durationMs,
                sentenceId = 1L,
                sentenceEndMs = durationMs,
                isPlaying = true,
                isPlaybackRequested = true
            )
            nowMs += 16L
            val resetPosition = clock.update(
                actualPositionMs = 0L,
                sentenceId = 1L,
                sentenceEndMs = durationMs,
                isPlaying = false,
                isPlaybackRequested = false
            )

            assertEquals(0L, resetPosition)
        }
    }
}
