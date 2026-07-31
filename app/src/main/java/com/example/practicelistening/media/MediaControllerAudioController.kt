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
import kotlin.math.abs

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
    private var navigationSentenceIds: List<Long>? = null
    private var timelineMutationPending = false
    private var serviceConfiguration: ActivePlaybackConfiguration? = null
    private var pendingPlaybackIntent: Boolean? = null
    private var pendingSeek: PendingSeek? = null
    private var playbackCommandVersion = 0L
    private val waveformPlaybackClock = WaveformPlaybackClock()
    private var progressJob: Job? = null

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

    override fun setNavigationSentenceIds(sentenceIds: List<Long>) {
        val normalizedIds = sentenceIds.distinct()
        if (navigationSentenceIds == normalizedIds) return
        navigationSentenceIds = normalizedIds
        val currentPractice = practice ?: return
        if (controller != null) {
            sendPracticeTimeline(navigationRanges(currentPractice))
        }
    }

    override fun setTimelineMutationPending(pending: Boolean) {
        if (timelineMutationPending == pending) return
        timelineMutationPending = pending
        sendTimelineMutationState()
    }

    override fun pause() {
        playbackCommandVersion += 1L
        pendingPlaybackIntent = false
        _state.update { it.copy(isPlaybackRequested = false) }
        controller?.let { player ->
            player.pause()
            disableRepeat()
        }
        publishState()
    }

    override fun seekTo(positionMs: Long, playWhenReady: Boolean) {
        val player = controller ?: return
        val currentPractice = practice ?: return
        val target = findSentenceAt(currentPractice, positionMs) ?: return
        val commandVersion = ++playbackCommandVersion
        pendingPlaybackIntent = playWhenReady
        val absolutePosition = positionMs.coerceIn(
            target.startTimeMs,
            target.endTimeMs
        )
        val waveformPosition = waveformPlaybackClock.reset(
            positionMs = absolutePosition,
            sentenceId = target.id,
            sentenceEndMs = target.endTimeMs,
            holdUntilPlaying = playWhenReady
        )
        player.pause()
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
        configureActivePlayback(
            sentence = target,
            repeat = false,
            repeatDelayMs = SentenceRepeatPolicy.DEFAULT_REPLAY_DELAY_MS
        ) {
            if (
                controller !== player ||
                practice != currentPractice ||
                playbackCommandVersion != commandVersion
            ) {
                return@configureActivePlayback
            }
            pendingSeek = PendingSeek(
                positionMs = absolutePosition,
                sentenceId = target.id
            )
            player.seekTo(absolutePosition)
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
        val requestedRange = SentencePlaybackTimeline.subrange(
            ranges = currentPractice.sentences.map { sentence ->
                SentencePlaybackRange(
                    sentenceId = sentence.id,
                    startTimeMs = sentence.startTimeMs,
                    endTimeMs = sentence.endTimeMs
                )
            },
            requestedStartMs = startMs,
            requestedEndMs = endMs
        ) ?: return
        val sentence = AudioSentence(
            id = requestedRange.sentenceId,
            startTimeMs = requestedRange.startTimeMs,
            endTimeMs = requestedRange.endTimeMs
        )
        val commandVersion = ++playbackCommandVersion
        pendingPlaybackIntent = true
        val absolutePosition = requestedRange.startTimeMs.coerceIn(
            sentence.startTimeMs,
            sentence.endTimeMs
        )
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
        player.pause()
        configureActivePlayback(
            sentence = sentence,
            repeat = repeat,
            repeatDelayMs = repeatDelayMs
        ) {
            if (
                controller !== player ||
                practice != currentPractice ||
                playbackCommandVersion != commandVersion
            ) {
                return@configureActivePlayback
            }
            pendingSeek = PendingSeek(
                positionMs = absolutePosition,
                sentenceId = sentence.id
            )
            player.seekTo(absolutePosition)
            prepareIfNeeded(player)
            player.play()
        }
    }

    override fun release() {
        progressJob?.cancel()
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
        serviceConfiguration = null
        pendingPlaybackIntent = null
        pendingSeek = null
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
        val future = MediaController.Builder(applicationContext, token)
            .setListener(controllerListener)
            .buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { connectedController ->
                        controller = connectedController
                        connectedController.addListener(playerListener)
                        serviceConfiguration = PlaybackCommandPayloads
                            .readActiveConfiguration(connectedController.sessionExtras)
                        practice?.let(::applyPractice)
                        sendTimelineMutationState()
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
        if (appliedPractice == currentPractice && player.mediaItemCount == 1) return

        val belongsToSamePractice = player.currentMediaItem
            ?.let { mediaItem ->
                mediaItem.mediaId == currentPractice.contentId.toString() &&
                    mediaItem.localConfiguration?.uri?.toString() ==
                    currentPractice.mediaUri
            } == true
        val previousPosition = if (belongsToSamePractice) {
            player.currentPosition.coerceIn(0L, currentPractice.durationMs)
        } else {
            0L
        }
        val wasPlaybackRequested = _state.value.isPlaybackRequested &&
            belongsToSamePractice
        val ranges = currentPractice.sentences.map { it.toPlaybackRange() }
        val restoredRange = serviceConfiguration
            ?.range
            ?.sentenceId
            ?.let { activeId ->
                ranges.firstOrNull { it.sentenceId == activeId }
            }
            ?: SentencePlaybackTimeline.rangeAt(ranges, previousPosition)
            ?: ranges.firstOrNull()
            ?: return
        val restoredPosition = previousPosition.takeIf {
            it >= restoredRange.startTimeMs && it < restoredRange.endTimeMs
        } ?: restoredRange.startTimeMs
        val configuration = ActivePlaybackConfiguration(
            range = restoredRange,
            repeatEnabled = serviceConfiguration?.repeatEnabled
                ?.takeIf { belongsToSamePractice }
                ?: false,
            repeatDelayMs = serviceConfiguration?.repeatDelayMs
                ?.takeIf { belongsToSamePractice }
                ?: SentenceRepeatPolicy.DEFAULT_REPLAY_DELAY_MS
        )

        sendPracticeTimeline(navigationRanges(currentPractice))
        if (!belongsToSamePractice || player.mediaItemCount != 1) {
            playbackCommandVersion += 1L
            pendingPlaybackIntent = wasPlaybackRequested
            pendingSeek = PendingSeek(
                positionMs = restoredPosition,
                sentenceId = restoredRange.sentenceId
            )
            player.pause()
            player.setMediaItem(
                MediaItem.Builder()
                    .setMediaId(currentPractice.contentId.toString())
                    .setUri(currentPractice.mediaUri)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(currentPractice.title)
                            .build()
                    )
                    .build(),
                restoredPosition
            )
            player.prepare()
        }
        waveformPlaybackClock.reset(
            positionMs = restoredPosition,
            sentenceId = restoredRange.sentenceId,
            sentenceEndMs = restoredRange.endTimeMs,
            holdUntilPlaying = wasPlaybackRequested
        )
        configureActivePlayback(configuration) {
            if (
                controller === player &&
                practice == currentPractice &&
                wasPlaybackRequested &&
                !player.playWhenReady
            ) {
                player.play()
            }
        }
        appliedPractice = currentPractice
        publishState()
    }

    private fun publishState() {
        val player = controller ?: return
        val currentPractice = practice ?: return
        val absolutePosition = player.currentPosition.coerceIn(
            0L,
            currentPractice.durationMs
        )
        val serviceRange = serviceConfiguration
            ?.range
            ?.sentenceId
            ?.let { activeId ->
                currentPractice.sentences
                    .firstOrNull { it.id == activeId }
                    ?.toPlaybackRange()
            }
        val activeRange = serviceRange
            ?: SentencePlaybackTimeline.rangeAt(
                currentPractice.sentences.map { it.toPlaybackRange() },
                absolutePosition
            )
        val sentence = activeRange?.sentenceId?.let { activeId ->
            currentPractice.sentences.firstOrNull { it.id == activeId }
        }
        if (pendingPlaybackIntent == player.playWhenReady) {
            pendingPlaybackIntent = null
        }
        pendingSeek?.let { seek ->
            val reachedTarget =
                activeRange?.sentenceId == seek.sentenceId &&
                player.playbackState != Player.STATE_BUFFERING &&
                    abs(absolutePosition - seek.positionMs) <= SEEK_COMPLETION_TOLERANCE_MS
            if (reachedTarget) {
                pendingSeek = null
            }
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
                isSeeking = pendingSeek != null ||
                    player.playbackState == Player.STATE_BUFFERING,
                playbackRange = activeRange?.let { it.startTimeMs..it.endTimeMs },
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

    private fun sendPracticeTimeline(ranges: List<SentencePlaybackRange>) {
        val player = controller ?: return
        val command = SessionCommand(
            PlaybackCommands.SET_PRACTICE_TIMELINE,
            Bundle.EMPTY
        )
        val resultFuture = player.sendCustomCommand(
            command,
            PlaybackCommandPayloads.timeline(ranges)
        )
        resultFuture.addListener(
            {
                val result = runCatching { resultFuture.get() }.getOrNull()
                if (result?.resultCode != SessionResult.RESULT_SUCCESS) {
                    _state.update {
                        it.copy(errorMessage = "No se pudo actualizar la línea de tiempo")
                    }
                }
            },
            ContextCompat.getMainExecutor(applicationContext)
        )
    }

    private fun navigationRanges(
        currentPractice: AudioPractice
    ): List<SentencePlaybackRange> {
        val allowedIds = navigationSentenceIds?.toSet()
        return currentPractice.sentences
            .asSequence()
            .filter { sentence ->
                allowedIds == null || sentence.id in allowedIds
            }
            .map { it.toPlaybackRange() }
            .toList()
    }

    private fun sendTimelineMutationState() {
        val player = controller ?: return
        val command = SessionCommand(
            PlaybackCommands.SET_TIMELINE_MUTATION_PENDING,
            Bundle.EMPTY
        )
        val arguments = Bundle().apply {
            putBoolean(
                PlaybackCommands.EXTRA_TIMELINE_MUTATION_PENDING,
                timelineMutationPending
            )
        }
        player.sendCustomCommand(command, arguments)
    }

    private fun configureActivePlayback(
        sentence: AudioSentence,
        repeat: Boolean,
        repeatDelayMs: Long = SentenceRepeatPolicy.DEFAULT_REPLAY_DELAY_MS,
        onConfigured: () -> Unit
    ) {
        configureActivePlayback(
            configuration = ActivePlaybackConfiguration(
                range = sentence.toPlaybackRange(),
                repeatEnabled = repeat,
                repeatDelayMs = SentenceRepeatPolicy.normalizeDelay(repeatDelayMs)
            ),
            onConfigured = onConfigured
        )
    }

    private fun configureActivePlayback(
        configuration: ActivePlaybackConfiguration,
        onConfigured: () -> Unit
    ) {
        val player = controller ?: return
        val normalizedConfiguration = configuration.copy(
            repeatDelayMs = SentenceRepeatPolicy.normalizeDelay(
                configuration.repeatDelayMs
            )
        )
        val command = SessionCommand(
            PlaybackCommands.SET_ACTIVE_PLAYBACK_RANGE,
            Bundle.EMPTY
        )
        serviceConfiguration = normalizedConfiguration
        val resultFuture = player.sendCustomCommand(
            command,
            PlaybackCommandPayloads.activeConfiguration(normalizedConfiguration)
        )
        resultFuture.addListener(
            {
                val result = runCatching { resultFuture.get() }.getOrNull()
                if (result?.resultCode == SessionResult.RESULT_SUCCESS) {
                    onConfigured()
                } else {
                    pendingPlaybackIntent = false
                    pendingSeek = null
                    _state.update {
                        it.copy(
                            isPlaybackRequested = false,
                            isSeeking = false,
                            errorMessage = "No se pudo preparar la oración"
                        )
                    }
                }
            },
            ContextCompat.getMainExecutor(applicationContext)
        )
    }

    private fun disableRepeat() {
        val player = controller ?: return
        val currentConfiguration = serviceConfiguration ?: return
        if (!currentConfiguration.repeatEnabled) return

        serviceConfiguration = currentConfiguration.copy(repeatEnabled = false)
        val command = SessionCommand(
            PlaybackCommands.SET_SENTENCE_REPEAT,
            Bundle.EMPTY
        )
        val arguments = Bundle().apply {
            putBoolean(PlaybackCommands.EXTRA_REPEAT_ENABLED, false)
            putLong(
                PlaybackCommands.EXTRA_REPEAT_DELAY_MS,
                currentConfiguration.repeatDelayMs
            )
        }
        player.sendCustomCommand(command, arguments)
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publishState()
        }
    }

    private val controllerListener = object : MediaController.Listener {
        override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
            if (this@MediaControllerAudioController.controller !== controller) return
            serviceConfiguration = PlaybackCommandPayloads.readActiveConfiguration(extras)
            publishState()
        }
    }

    init {
        connect()
    }

    private fun AudioSentence.toPlaybackRange(): SentencePlaybackRange {
        return SentencePlaybackRange(
            sentenceId = id,
            startTimeMs = startTimeMs,
            endTimeMs = endTimeMs
        )
    }

    private companion object {
        const val PROGRESS_UPDATE_MS = 16L
        const val SEEK_COMPLETION_TOLERANCE_MS = 25L
    }

    private data class PendingSeek(
        val positionMs: Long,
        val sentenceId: Long
    )
}
