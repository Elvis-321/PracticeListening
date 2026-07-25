package com.example.practicelistening.media

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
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
        trackSelectionParameters = trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()
    }
    private val _state = MutableStateFlow(SentencePreviewState())
    val state: StateFlow<SentencePreviewState> = _state.asStateFlow()

    private val rangeStartMs = sentenceStartMs.coerceAtLeast(0L)
    private val rangeEndMs = sentenceEndMs.coerceAtLeast(rangeStartMs + 1L)
    private val rangeEndScheduler = PlaybackRangeEndScheduler(player) {
        handleCompletion()
    }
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
                            if (player.currentPosition < rangeEndMs) {
                                completionHandled = false
                            }
                            ensureRangeEndScheduled()
                        }
                        Player.STATE_ENDED -> handleCompletion()
                    }
                    publishState()
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    ensureRangeEndScheduled()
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
                .build(),
            rangeStartMs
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
        rangeEndScheduler.cancel()
        player.seekTo(positionMs.coerceIn(rangeStartMs, rangeEndMs))
        if (shouldContinuePlaying && player.playbackState != Player.STATE_ENDED) {
            player.play()
            ensureRangeEndScheduled()
        }
        publishState()
    }

    fun release() {
        playbackRequested = false
        repeatWaitJob?.cancel()
        rangeEndScheduler.cancel()
        player.release()
        scope.cancel()
    }

    private fun play() {
        repeatWaitJob?.cancel()
        repeatWaitJob = null
        if (
            player.playbackState == Player.STATE_ENDED ||
            player.currentPosition < rangeStartMs ||
            player.currentPosition >= rangeEndMs
        ) {
            player.seekTo(rangeStartMs)
            completionHandled = false
        }
        playbackRequested = true
        player.play()
        ensureRangeEndScheduled()
        publishState()
    }

    private fun pause() {
        playbackRequested = false
        repeatWaitJob?.cancel()
        repeatWaitJob = null
        player.pause()
        rangeEndScheduler.cancel()
        publishState()
    }

    private fun handleCompletion() {
        rangeEndScheduler.markDelivered()
        if (completionHandled) return
        completionHandled = true
        player.pause()
        player.seekTo(rangeStartMs)
        if (!repeatEnabled || !playbackRequested) {
            playbackRequested = false
            publishState()
            return
        }

        repeatWaitJob?.cancel()
        repeatWaitJob = scope.launch {
            delay(repeatDelayMs)
            if (playbackRequested && repeatEnabled) {
                completionHandled = false
                player.play()
                ensureRangeEndScheduled()
            }
            repeatWaitJob = null
            publishState()
        }
        publishState()
    }

    private fun ensureRangeEndScheduled() {
        if (!player.isPlaying || completionHandled) return
        if (player.currentPosition >= rangeEndMs) {
            handleCompletion()
            return
        }
        rangeEndScheduler.schedule(rangeEndMs)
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
