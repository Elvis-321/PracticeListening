package com.example.practicelistening.media

internal object SentenceRepeatPolicy {
    const val DEFAULT_REPLAY_DELAY_MS = 1_000L
    private const val MIN_REPLAY_DELAY_MS = 1_000L
    private const val MAX_REPLAY_DELAY_MS = 2_000L

    fun normalizeDelay(delayMs: Long): Long =
        delayMs.coerceIn(MIN_REPLAY_DELAY_MS, MAX_REPLAY_DELAY_MS)

    fun shouldReplay(
        repeatEnabled: Boolean,
        currentMediaItemIndex: Int,
        completedMediaItemIndex: Int,
        playWhenReady: Boolean
    ): Boolean {
        return repeatEnabled &&
            currentMediaItemIndex == completedMediaItemIndex &&
            !playWhenReady
    }
}
