package com.example.practicelistening.media

import kotlinx.coroutines.flow.StateFlow

data class AudioPlayerState(
    val mediaUri: String? = null,
    val durationMs: Long = 0L,
    val currentPositionMs: Long = 0L,
    val waveformPositionMs: Long = 0L,
    val isPrepared: Boolean = false,
    val isPlaying: Boolean = false,
    val isPlaybackRequested: Boolean = false,
    val isSeeking: Boolean = false,
    val playbackRange: LongRange? = null,
    val activeSentenceId: Long? = null,
    val errorMessage: String? = null
)

data class AudioSentence(
    val id: Long,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val text: String
)

data class AudioPractice(
    val contentId: Long,
    val title: String,
    val mediaUri: String,
    val durationMs: Long,
    val sentences: List<AudioSentence>
)

interface AudioPlayerController {
    val state: StateFlow<AudioPlayerState>

    fun setPractice(practice: AudioPractice)
    fun pause()
    fun seekTo(positionMs: Long, playWhenReady: Boolean = false)
    fun playRange(
        startMs: Long,
        endMs: Long,
        repeat: Boolean = false,
        repeatDelayMs: Long = SentenceRepeatPolicy.DEFAULT_REPLAY_DELAY_MS
    )
    fun updateRepeatMode(repeat: Boolean, repeatDelayMs: Long)
    fun updateRepeatDelay(repeatDelayMs: Long)
    fun release()
}
