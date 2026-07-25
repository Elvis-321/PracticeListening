package com.example.practicelistening.ui.practice

import org.junit.Assert.assertEquals
import org.junit.Test

class PracticeTimestampFormatterTest {
    @Test
    fun format_includesMillisecondPrecision() {
        assertEquals("0:00.000", formatPracticeTimestamp(0L))
        assertEquals("0:00.100", formatPracticeTimestamp(100L))
        assertEquals("0:01.250", formatPracticeTimestamp(1_250L))
        assertEquals("1:01.005", formatPracticeTimestamp(61_005L))
    }
}
