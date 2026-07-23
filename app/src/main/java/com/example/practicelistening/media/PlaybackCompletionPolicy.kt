package com.example.practicelistening.media

internal object PlaybackCompletionPolicy {
    fun shouldReturnToSentenceStart(
        isPlaying: Boolean,
        playWhenReady: Boolean,
        currentPositionMs: Long,
        durationMs: Long
    ): Boolean {
        return !isPlaying &&
            !playWhenReady &&
            durationMs > 0L &&
            currentPositionMs >= durationMs
    }
}
