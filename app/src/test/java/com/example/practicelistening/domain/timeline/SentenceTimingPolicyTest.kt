package com.example.practicelistening.domain.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SentenceTimingPolicyTest {
    @Test
    fun split_acceptsExactlyOneHundredMillisecondsOnEachSide() {
        assertTrue(
            SentenceTimingPolicy.canSplit(
                sentenceStartMs = 0L,
                sentenceEndMs = 200L,
                splitTimeMs = 100L
            )
        )
    }

    @Test
    fun split_rejectsPositionCloserThanOneHundredMilliseconds() {
        assertFalse(
            SentenceTimingPolicy.canSplit(
                sentenceStartMs = 0L,
                sentenceEndMs = 200L,
                splitTimeMs = 99L
            )
        )
        assertFalse(
            SentenceTimingPolicy.canSplit(
                sentenceStartMs = 0L,
                sentenceEndMs = 200L,
                splitTimeMs = 101L
            )
        )
    }

    @Test
    fun previousRestartThreshold_isDurationAware() {
        assertEquals(50L, SentenceTimingPolicy.previousRestartThresholdMs(100L))
        assertEquals(100L, SentenceTimingPolicy.previousRestartThresholdMs(200L))
        assertEquals(300L, SentenceTimingPolicy.previousRestartThresholdMs(2_000L))
    }

    @Test
    fun boundarySnapTolerance_scalesWithZoomAndRemainsBounded() {
        assertEquals(40L, SentenceTimingPolicy.boundarySnapToleranceMs(500L))
        assertEquals(150L, SentenceTimingPolicy.boundarySnapToleranceMs(10_000L))
        assertEquals(250L, SentenceTimingPolicy.boundarySnapToleranceMs(60_000L))
    }
}
