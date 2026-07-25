package com.example.practicelistening.media

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SentencePreviewSpeed {
    Normal,
    Slow;

    fun next(): SentencePreviewSpeed = when (this) {
        Normal -> Slow
        Slow -> Normal
    }
}

data class SentencePreviewState(
    val isPrepared: Boolean = false,
    val isPlaybackRequested: Boolean = false,
    val isPlaying: Boolean = false,
    val speed: SentencePreviewSpeed = SentencePreviewSpeed.Normal,
    val errorMessage: String? = null
)

@OptIn(UnstableApi::class)
class SentencePreviewPlayer(
    context: Context,
    mediaUri: String,
    sentenceStartMs: Long,
    sentenceEndMs: Long
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val wsolaAudioProcessor = WsolaAudioProcessor()
    private val player = ExoPlayer.Builder(
        context.applicationContext,
        SentencePreviewRenderersFactory(
            context = context.applicationContext,
            audioProcessor = wsolaAudioProcessor
        )
    ).build().apply {
        setAudioAttributes(AudioAttributes.DEFAULT, true)
    }
    private val _state = MutableStateFlow(SentencePreviewState())
    val state: StateFlow<SentencePreviewState> = _state.asStateFlow()

    private val sentenceDurationMs = (sentenceEndMs - sentenceStartMs).coerceAtLeast(1L)
    private var repeatEnabled = false
    private var repeatDelayMs = SentenceRepeatPolicy.DEFAULT_REPLAY_DELAY_MS
    private var playbackRequested = false
    private var completionHandled = false
    private var repeatWaitJob: Job? = null

    init {
        player.addListener(
            object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_READY -> {
                            if (player.currentPosition < sentenceDurationMs) {
                                completionHandled = false
                            }
                        }
                        Player.STATE_ENDED -> handleCompletion()
                    }
                    publishState()
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    publishState()
                }

                override fun onPlayerError(error: PlaybackException) {
                    playbackRequested = false
                    _state.update {
                        it.copy(
                            isPlaybackRequested = false,
                            isPlaying = false,
                            errorMessage = error.message
                        )
                    }
                }
            }
        )
        player.setMediaItem(
            MediaItem.Builder()
                .setUri(mediaUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(sentenceStartMs)
                        .setEndPositionMs(sentenceEndMs)
                        .build()
                )
                .build()
        )
        player.prepare()
    }

    fun togglePlayback() {
        if (playbackRequested) pause() else play()
    }

    fun setRepeatMode(enabled: Boolean, delayMs: Long) {
        repeatEnabled = enabled
        repeatDelayMs = SentenceRepeatPolicy.normalizeDelay(delayMs)
        if (!enabled && repeatWaitJob?.isActive == true) {
            repeatWaitJob?.cancel()
            repeatWaitJob = null
            playbackRequested = false
            publishState()
        }
    }

    fun setRepeatDelay(delayMs: Long) {
        repeatDelayMs = SentenceRepeatPolicy.normalizeDelay(delayMs)
    }

    fun setSpeed(speed: SentencePreviewSpeed) {
        if (_state.value.speed == speed) return
        val positionMs = player.currentPosition
        val shouldContinuePlaying = playbackRequested
        player.pause()
        wsolaAudioProcessor.setSlowModeEnabled(speed == SentencePreviewSpeed.Slow)
        _state.update { it.copy(speed = speed) }
        player.seekTo(positionMs.coerceIn(0L, sentenceDurationMs))
        if (shouldContinuePlaying && player.playbackState != Player.STATE_ENDED) {
            player.play()
        }
        publishState()
    }

    fun release() {
        playbackRequested = false
        repeatWaitJob?.cancel()
        player.release()
        scope.cancel()
    }

    private fun play() {
        repeatWaitJob?.cancel()
        repeatWaitJob = null
        if (
            player.playbackState == Player.STATE_ENDED ||
            player.currentPosition >= sentenceDurationMs
        ) {
            player.seekTo(0L)
            completionHandled = false
        }
        playbackRequested = true
        player.play()
        publishState()
    }

    private fun pause() {
        playbackRequested = false
        repeatWaitJob?.cancel()
        repeatWaitJob = null
        player.pause()
        publishState()
    }

    private fun handleCompletion() {
        if (completionHandled) return
        completionHandled = true
        player.seekTo(0L)
        if (!repeatEnabled || !playbackRequested) {
            playbackRequested = false
            player.pause()
            publishState()
            return
        }

        player.pause()
        repeatWaitJob?.cancel()
        repeatWaitJob = scope.launch {
            delay(repeatDelayMs)
            if (playbackRequested && repeatEnabled) {
                completionHandled = false
                player.play()
            }
            repeatWaitJob = null
            publishState()
        }
        publishState()
    }

    private fun publishState() {
        _state.update {
            it.copy(
                isPrepared = player.playbackState != Player.STATE_IDLE,
                isPlaybackRequested = playbackRequested,
                isPlaying = player.isPlaying
            )
        }
    }

}
