package com.example.practicelistening.media

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MediaControllerAudioController(
    context: Context
) : AudioPlayerController {
    private val applicationContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(AudioPlayerState())
    override val state: StateFlow<AudioPlayerState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var practice: AudioPractice? = null
    private var appliedPractice: AudioPractice? = null
    private var configuredRepeat: RepeatConfiguration? = null
    private var pendingPlaybackIntent: Boolean? = null
    private var playbackCommandVersion = 0L
    private val waveformPlaybackClock = WaveformPlaybackClock()
    private var progressJob: Job? = null

    init {
        connect()
    }

    override fun setPractice(practice: AudioPractice) {
        this.practice = practice.copy(
            sentences = practice.sentences
                .filter { it.endTimeMs > it.startTimeMs }
                .sortedBy { it.startTimeMs }
        )
        _state.update {
            it.copy(
                mediaUri = practice.mediaUri,
                durationMs = practice.durationMs,
                errorMessage = null
            )
        }
        controller?.let { applyPractice(this.practice ?: return) }
    }

    override fun pause() {
        playbackCommandVersion += 1L
        pendingPlaybackIntent = false
        _state.update { it.copy(isPlaybackRequested = false) }
        controller?.let { player ->
            player.pause()
            configureRepeat(repeat = false, onConfigured = {})
        }
        publishState()
    }

    override fun seekTo(positionMs: Long, playWhenReady: Boolean) {
        val player = controller ?: return
        val currentPractice = practice ?: return
        val target = findSentenceAt(currentPractice, positionMs) ?: return
        val commandVersion = ++playbackCommandVersion
        pendingPlaybackIntent = playWhenReady
        val index = currentPractice.sentences.indexOf(target)
        val relativePosition = (positionMs - target.startTimeMs)
            .coerceIn(0L, target.endTimeMs - target.startTimeMs)
        val absolutePosition = target.startTimeMs + relativePosition
        val waveformPosition = waveformPlaybackClock.reset(
            positionMs = absolutePosition,
            sentenceId = target.id,
            sentenceEndMs = target.endTimeMs,
            holdUntilPlaying = playWhenReady
        )
        if (!playWhenReady) {
            player.pause()
        }
        _state.update {
            it.copy(
                currentPositionMs = absolutePosition,
                waveformPositionMs = waveformPosition,
                activeSentenceId = target.id,
                isPlaybackRequested = playWhenReady,
                isSeeking = true,
                playbackRange = null
            )
        }
        configureRepeat(repeat = false) {
            if (
                controller !== player ||
                practice != currentPractice ||
                playbackCommandVersion != commandVersion
            ) {
                return@configureRepeat
            }
            player.seekTo(index, relativePosition)
            prepareIfNeeded(player)
            if (playWhenReady) player.play() else player.pause()
        }
    }

    override fun playRange(
        startMs: Long,
        endMs: Long,
        repeat: Boolean,
        repeatDelayMs: Long
    ) {
        val player = controller ?: return
        val currentPractice = practice ?: return
        val sentenceIndex = currentPractice.sentences.indexOfFirst {
            it.startTimeMs == startMs && it.endTimeMs == endMs
        }.takeIf { it >= 0 } ?: currentPractice.sentences.indexOfFirst {
            startMs >= it.startTimeMs && startMs < it.endTimeMs
        }
        val sentence = currentPractice.sentences.getOrNull(sentenceIndex) ?: return
        val commandVersion = ++playbackCommandVersion
        pendingPlaybackIntent = true
        val relativePosition = (startMs - sentence.startTimeMs)
            .coerceIn(0L, sentence.endTimeMs - sentence.startTimeMs)
        val absolutePosition = sentence.startTimeMs + relativePosition
        val waveformPosition = waveformPlaybackClock.reset(
            positionMs = absolutePosition,
            sentenceId = sentence.id,
            sentenceEndMs = sentence.endTimeMs,
            holdUntilPlaying = true
        )
        _state.update {
            it.copy(
                currentPositionMs = absolutePosition,
                waveformPositionMs = waveformPosition,
                activeSentenceId = sentence.id,
                isPlaybackRequested = true,
                isSeeking = true,
                playbackRange = sentence.startTimeMs..sentence.endTimeMs
            )
        }
        configureRepeat(
            repeat = repeat,
            repeatDelayMs = repeatDelayMs
        ) {
            if (
                controller !== player ||
                practice != currentPractice ||
                playbackCommandVersion != commandVersion
            ) {
                return@configureRepeat
            }
            player.seekTo(sentenceIndex, relativePosition)
            prepareIfNeeded(player)
            player.play()
        }
    }

    override fun updateRepeatMode(
        repeat: Boolean,
        repeatDelayMs: Long
    ) {
        configureRepeat(
            repeat = repeat,
            repeatDelayMs = repeatDelayMs,
            onConfigured = {}
        )
    }

    override fun updateRepeatDelay(repeatDelayMs: Long) {
        updateRepeatMode(
            repeat = true,
            repeatDelayMs = repeatDelayMs
        )
    }

    override fun release() {
        progressJob?.cancel()
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
        configuredRepeat = null
        pendingPlaybackIntent = null
        playbackCommandVersion += 1L
        controllerFuture?.let { future ->
            if (!future.isDone) future.cancel(true)
        }
        controllerFuture = null
        scope.cancel()
    }

    private fun connect() {
        val token = SessionToken(
            applicationContext,
            ComponentName(applicationContext, PlaybackService::class.java)
        )
        val future = MediaController.Builder(applicationContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { connectedController ->
                        controller = connectedController
                        connectedController.addListener(playerListener)
                        practice?.let(::applyPractice)
                        startProgressUpdates()
                        publishState()
                    }
                    .onFailure { error ->
                        _state.update {
                            it.copy(errorMessage = error.message ?: "No se pudo conectar al reproductor")
                        }
                    }
            },
            ContextCompat.getMainExecutor(applicationContext)
        )
    }

    private fun applyPractice(currentPractice: AudioPractice) {
        val player = controller ?: return
        if (appliedPractice == currentPractice && player.mediaItemCount > 0) return

        val belongsToSamePractice = player.currentMediaItem
            ?.localConfiguration
            ?.uri
            ?.toString() == currentPractice.mediaUri
        val previousMediaId = player.currentMediaItem?.mediaId.takeIf {
            belongsToSamePractice
        }
        val previousPosition = player.currentPosition.coerceAtLeast(0L).takeIf {
            belongsToSamePractice
        } ?: 0L
        val wasPlaybackRequested = _state.value.isPlaybackRequested &&
            belongsToSamePractice
        val items = currentPractice.sentences.mapIndexed { index, sentence ->
            MediaItem.Builder()
                .setMediaId(sentence.id.toString())
                .setUri(currentPractice.mediaUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(sentence.startTimeMs)
                        .setEndPositionMs(sentence.endTimeMs)
                        .build()
                )
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(currentPractice.title)
                        .setSubtitle(sentence.text.ifBlank { "Oración ${index + 1}" })
                        .build()
                )
                .build()
        }
        if (items.isEmpty()) return

        val restoredIndex = currentPractice.sentences.indexOfFirst {
            it.id.toString() == previousMediaId
        }.takeIf { it >= 0 } ?: 0
        val restoredPosition = previousPosition.coerceAtMost(
            currentPractice.sentences[restoredIndex].let { it.endTimeMs - it.startTimeMs }
        )
        val restoredSentence = currentPractice.sentences[restoredIndex]
        waveformPlaybackClock.reset(
            positionMs = restoredSentence.startTimeMs + restoredPosition,
            sentenceId = restoredSentence.id,
            sentenceEndMs = restoredSentence.endTimeMs,
            holdUntilPlaying = wasPlaybackRequested
        )
        pendingPlaybackIntent = wasPlaybackRequested
        player.setMediaItems(items, restoredIndex, restoredPosition)
        player.prepare()
        player.playWhenReady = wasPlaybackRequested
        appliedPractice = currentPractice
        publishState()
    }

    private fun publishState() {
        val player = controller ?: return
        val currentPractice = practice ?: return
        val index = player.currentMediaItemIndex
        val sentence = currentPractice.sentences.getOrNull(index)
        val relativePosition = player.currentPosition.coerceAtLeast(0L)
        val absolutePosition = sentence?.let {
            (it.startTimeMs + relativePosition).coerceAtMost(it.endTimeMs)
        } ?: 0L
        if (pendingPlaybackIntent == player.playWhenReady) {
            pendingPlaybackIntent = null
        }
        val isPlaybackRequested = pendingPlaybackIntent ?: player.playWhenReady
        val waveformPosition = waveformPlaybackClock.update(
            actualPositionMs = absolutePosition,
            sentenceId = sentence?.id,
            sentenceEndMs = sentence?.endTimeMs ?: currentPractice.durationMs,
            isPlaying = player.isPlaying,
            isPlaybackRequested = isPlaybackRequested
        )
        _state.update { previous ->
            previous.copy(
                mediaUri = currentPractice.mediaUri,
                durationMs = currentPractice.durationMs,
                currentPositionMs = absolutePosition,
                waveformPositionMs = waveformPosition,
                activeSentenceId = sentence?.id,
                isPrepared = player.playbackState != Player.STATE_IDLE && player.mediaItemCount > 0,
                isPlaying = player.isPlaying,
                isPlaybackRequested = isPlaybackRequested,
                isSeeking = player.playbackState == Player.STATE_BUFFERING,
                playbackRange = sentence?.let { it.startTimeMs..it.endTimeMs },
                errorMessage = player.playerError?.message
            )
        }
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                publishState()
                delay(PROGRESS_UPDATE_MS)
            }
        }
    }

    private fun findSentenceAt(practice: AudioPractice, positionMs: Long): AudioSentence? {
        return practice.sentences.firstOrNull {
            positionMs >= it.startTimeMs && positionMs < it.endTimeMs
        } ?: practice.sentences.lastOrNull()?.takeIf { positionMs == it.endTimeMs }
    }

    private fun prepareIfNeeded(player: Player) {
        if (player.playbackState == Player.STATE_IDLE) {
            player.prepare()
        }
    }

    private fun configureRepeat(
        repeat: Boolean,
        repeatDelayMs: Long = SentenceRepeatPolicy.DEFAULT_REPLAY_DELAY_MS,
        onConfigured: () -> Unit
    ) {
        val player = controller ?: return
        val configuration = RepeatConfiguration(
            enabled = repeat,
            delayMs = SentenceRepeatPolicy.normalizeDelay(repeatDelayMs)
        )
        if (configuredRepeat == configuration) {
            onConfigured()
            return
        }

        val command = SessionCommand(
            PlaybackCommands.SET_SENTENCE_REPEAT,
            Bundle.EMPTY
        )
        val arguments = Bundle().apply {
            putBoolean(PlaybackCommands.EXTRA_REPEAT_ENABLED, repeat)
            putLong(PlaybackCommands.EXTRA_REPEAT_DELAY_MS, configuration.delayMs)
        }
        val resultFuture = player.sendCustomCommand(command, arguments)
        resultFuture.addListener(
            {
                val result = runCatching { resultFuture.get() }.getOrNull()
                if (result?.resultCode == SessionResult.RESULT_SUCCESS) {
                    configuredRepeat = configuration
                }
                onConfigured()
            },
            ContextCompat.getMainExecutor(applicationContext)
        )
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publishState()
        }
    }

    private companion object {
        const val PROGRESS_UPDATE_MS = 16L
    }

    private data class RepeatConfiguration(
        val enabled: Boolean,
        val delayMs: Long
    )
}
