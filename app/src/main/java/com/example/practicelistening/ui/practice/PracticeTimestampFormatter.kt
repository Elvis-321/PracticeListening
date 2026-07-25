package com.example.practicelistening.ui.practice

internal fun formatPracticeTimestamp(timeMs: Long): String {
    val boundedTimeMs = timeMs.coerceAtLeast(0L)
    val totalSeconds = boundedTimeMs / 1_000L
    val milliseconds = boundedTimeMs % 1_000L
    return "%d:%02d.%03d".format(
        totalSeconds / 60L,
        totalSeconds % 60L,
        milliseconds
    )
}
