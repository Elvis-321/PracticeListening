package com.example.practicelistening.media

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MediaPlayerAudioController(
    private val context: Context
) : AudioPlayerController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(AudioPlayerState())
    override val state: StateFlow<AudioPlayerState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var progressJob: Job? = null
    private var playAfterSeek = false

    override fun load(mediaUri: String) {
        if (_state.value.mediaUri == mediaUri && player != null) return

        releasePlayer()
        _state.value = AudioPlayerState(mediaUri = mediaUri)

        player = MediaPlayer().apply {
            setOnPreparedListener { preparedPlayer ->
                _state.update {
                    it.copy(
                        durationMs = preparedPlayer.duration.toLong().coerceAtLeast(0L),
                        currentPositionMs = 0L,
                        isPrepared = true,
                        errorMessage = null
                    )
                }
            }
            setOnSeekCompleteListener { preparedPlayer ->
                val shouldPlay = playAfterSeek
                playAfterSeek = false
                _state.update {
                    it.copy(
                        currentPositionMs = preparedPlayer.currentPosition.toLong(),
                        isSeeking = false
                    )
                }
                if (shouldPlay) startPlayer(preparedPlayer)
            }
            setOnCompletionListener {
                stopProgressUpdates()
                _state.update {
                    it.copy(
                        currentPositionMs = it.durationMs,
                        isPlaying = false,
                        isSeeking = false,
                        playbackRange = null
                    )
                }
            }
            setOnErrorListener { _, what, extra ->
                stopProgressUpdates()
                _state.update {
                    it.copy(
                        isPrepared = false,
                        isPlaying = false,
                        isSeeking = false,
                        playbackRange = null,
                        errorMessage = "Error de reproducción ($what/$extra)"
                    )
                }
                true
            }
            runCatching {
                setDataSource(context, Uri.parse(mediaUri))
                prepareAsync()
            }.onFailure { error ->
                _state.update {
                    it.copy(errorMessage = error.message ?: "No se pudo abrir el audio")
                }
            }
        }
    }

    override fun play() {
        val preparedPlayer = player ?: return
        if (!_state.value.isPrepared) return
        _state.update { it.copy(playbackRange = null) }
        startPlayer(preparedPlayer)
    }

    override fun pause() {
        val preparedPlayer = player ?: return
        if (preparedPlayer.isPlaying) preparedPlayer.pause()
        playAfterSeek = false
        stopProgressUpdates()
        _state.update {
            it.copy(
                currentPositionMs = preparedPlayer.currentPosition.toLong(),
                isPlaying = false,
                isSeeking = false
            )
        }
    }

    override fun seekTo(positionMs: Long, playWhenReady: Boolean) {
        val preparedPlayer = player ?: return
        val currentState = _state.value
        if (!currentState.isPrepared) return

        if (preparedPlayer.isPlaying) preparedPlayer.pause()
        stopProgressUpdates()
        playAfterSeek = playWhenReady
        val target = positionMs.coerceIn(0L, currentState.durationMs)
        _state.update {
            it.copy(
                currentPositionMs = target,
                isPlaying = false,
                isSeeking = true,
                playbackRange = null
            )
        }
        preparedPlayer.seekPrecisely(target)
    }

    override fun playRange(startMs: Long, endMs: Long) {
        val preparedPlayer = player ?: return
        val currentState = _state.value
        if (!currentState.isPrepared || endMs <= startMs) return

        if (preparedPlayer.isPlaying) preparedPlayer.pause()
        stopProgressUpdates()
        val boundedStart = startMs.coerceIn(0L, currentState.durationMs)
        val boundedEnd = endMs.coerceIn(boundedStart, currentState.durationMs)
        playAfterSeek = true
        _state.update {
            it.copy(
                currentPositionMs = boundedStart,
                isPlaying = false,
                isSeeking = true,
                playbackRange = boundedStart..boundedEnd
            )
        }
        preparedPlayer.seekPrecisely(boundedStart)
    }

    override fun release() {
        releasePlayer()
        _state.value = AudioPlayerState()
    }

    private fun startPlayer(preparedPlayer: MediaPlayer) {
        runCatching { preparedPlayer.start() }
            .onSuccess {
                _state.update { it.copy(isPlaying = true, isSeeking = false) }
                startProgressUpdates()
            }
            .onFailure { error ->
                _state.update {
                    it.copy(
                        isPlaying = false,
                        errorMessage = error.message ?: "No se pudo reproducir el audio"
                    )
                }
            }
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive && _state.value.isPlaying) {
                val preparedPlayer = player ?: break
                val currentState = _state.value
                val reportedPosition = preparedPlayer.currentPosition.toLong()
                val position = maxOf(
                    reportedPosition,
                    currentState.currentPositionMs
                ).coerceAtMost(currentState.durationMs)
                val rangeEnd = currentState.playbackRange?.last
                if (rangeEnd != null && position >= rangeEnd) {
                    if (preparedPlayer.isPlaying) preparedPlayer.pause()
                    playAfterSeek = false
                    preparedPlayer.seekPrecisely(rangeEnd)
                    _state.update {
                        it.copy(
                            currentPositionMs = rangeEnd,
                            isPlaying = false,
                            isSeeking = false,
                            playbackRange = null
                        )
                    }
                    break
                }
                _state.update { it.copy(currentPositionMs = position) }
                delay(PROGRESS_UPDATE_MS)
            }
        }
    }

    private fun stopProgressUpdates() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun releasePlayer() {
        stopProgressUpdates()
        playAfterSeek = false
        player?.release()
        player = null
    }

    private fun MediaPlayer.seekPrecisely(positionMs: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            seekTo(positionMs, MediaPlayer.SEEK_CLOSEST)
        } else {
            @Suppress("DEPRECATION")
            seekTo(positionMs.toInt())
        }
    }

    private companion object {
        const val PROGRESS_UPDATE_MS = 16L
    }
}
