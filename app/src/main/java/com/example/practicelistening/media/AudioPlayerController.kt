package com.example.practicelistening.media

import kotlinx.coroutines.flow.StateFlow

data class AudioPlayerState(
    val mediaUri: String? = null,
    val durationMs: Long = 0L,
    val currentPositionMs: Long = 0L,
    val isPrepared: Boolean = false,
    val isPlaying: Boolean = false,
    val isSeeking: Boolean = false,
    val playbackRange: LongRange? = null,
    val errorMessage: String? = null
)

interface AudioPlayerController {
    val state: StateFlow<AudioPlayerState>

    fun load(mediaUri: String)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long, playWhenReady: Boolean = false)
    fun playRange(startMs: Long, endMs: Long)
    fun release()
}
