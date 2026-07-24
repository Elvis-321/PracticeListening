package com.example.practicelistening.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SentenceRepeatPolicyTest {

    @Test
    fun `waits one second before replaying`() {
        assertEquals(1_000L, SentenceRepeatPolicy.DEFAULT_REPLAY_DELAY_MS)
    }

    @Test
    fun `keeps supported replay delays`() {
        assertEquals(1_500L, SentenceRepeatPolicy.normalizeDelay(1_500L))
        assertEquals(2_000L, SentenceRepeatPolicy.normalizeDelay(2_000L))
    }

    @Test
    fun `limits replay delays to supported range`() {
        assertEquals(1_000L, SentenceRepeatPolicy.normalizeDelay(500L))
        assertEquals(2_000L, SentenceRepeatPolicy.normalizeDelay(3_000L))
    }

    @Test
    fun `replays the completed sentence when loop remains active`() {
        assertTrue(
            SentenceRepeatPolicy.shouldReplay(
                repeatEnabled = true,
                currentMediaItemIndex = 2,
                completedMediaItemIndex = 2,
                playWhenReady = false
            )
        )
    }

    @Test
    fun `does not replay after loop is disabled`() {
        assertFalse(
            SentenceRepeatPolicy.shouldReplay(
                repeatEnabled = false,
                currentMediaItemIndex = 2,
                completedMediaItemIndex = 2,
                playWhenReady = false
            )
        )
    }

    @Test
    fun `does not replay after navigating to another sentence`() {
        assertFalse(
            SentenceRepeatPolicy.shouldReplay(
                repeatEnabled = true,
                currentMediaItemIndex = 3,
                completedMediaItemIndex = 2,
                playWhenReady = false
            )
        )
    }

    @Test
    fun `does not duplicate playback already started by the user`() {
        assertFalse(
            SentenceRepeatPolicy.shouldReplay(
                repeatEnabled = true,
                currentMediaItemIndex = 2,
                completedMediaItemIndex = 2,
                playWhenReady = true
            )
        )
    }
}
