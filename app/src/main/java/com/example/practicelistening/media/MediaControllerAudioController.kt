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
        controller?.pause()
        publishState()
    }

    override fun seekTo(positionMs: Long, playWhenReady: Boolean) {
        val player = controller ?: return
        val currentPractice = practice ?: return
        val target = findSentenceAt(currentPractice, positionMs) ?: return
        val index = currentPractice.sentences.indexOf(target)
        val relativePosition = (positionMs - target.startTimeMs)
            .coerceIn(0L, target.endTimeMs - target.startTimeMs)
        player.seekTo(index, relativePosition)
        if (playWhenReady) player.play() else player.pause()
        _state.update {
            it.copy(
                currentPositionMs = target.startTimeMs + relativePosition,
                activeSentenceId = target.id,
                isSeeking = true,
                playbackRange = null
            )
        }
    }

    override fun playRange(startMs: Long, endMs: Long, repeat: Boolean) {
        val player = controller ?: return
        val currentPractice = practice ?: return
        val sentenceIndex = currentPractice.sentences.indexOfFirst {
            it.startTimeMs == startMs && it.endTimeMs == endMs
        }.takeIf { it >= 0 } ?: currentPractice.sentences.indexOfFirst {
            startMs >= it.startTimeMs && startMs < it.endTimeMs
        }
        val sentence = currentPractice.sentences.getOrNull(sentenceIndex) ?: return
        val relativePosition = (startMs - sentence.startTimeMs)
            .coerceIn(0L, sentence.endTimeMs - sentence.startTimeMs)
        val repeatCommand = SessionCommand(
            PlaybackCommands.SET_SENTENCE_REPEAT,
            Bundle.EMPTY
        )
        val commandArguments = Bundle().apply {
            putBoolean(PlaybackCommands.EXTRA_REPEAT_ENABLED, repeat)
        }
        player.sendCustomCommand(repeatCommand, commandArguments).addListener(
            {
                player.seekTo(sentenceIndex, relativePosition)
                player.prepare()
                player.play()
            },
            ContextCompat.getMainExecutor(applicationContext)
        )
        _state.update {
            it.copy(
                currentPositionMs = sentence.startTimeMs + relativePosition,
                activeSentenceId = sentence.id,
                isSeeking = true,
                playbackRange = sentence.startTimeMs..sentence.endTimeMs
            )
        }
    }

    override fun release() {
        progressJob?.cancel()
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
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
        val wasPlaying = player.playWhenReady && belongsToSamePractice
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
        player.setMediaItems(items, restoredIndex, restoredPosition)
        player.prepare()
        player.playWhenReady = wasPlaying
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
        _state.update { previous ->
            previous.copy(
                mediaUri = currentPractice.mediaUri,
                durationMs = currentPractice.durationMs,
                currentPositionMs = absolutePosition,
                activeSentenceId = sentence?.id,
                isPrepared = player.playbackState != Player.STATE_IDLE && player.mediaItemCount > 0,
                isPlaying = player.isPlaying,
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

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publishState()
        }
    }

    private companion object {
        const val PROGRESS_UPDATE_MS = 16L
    }
}
