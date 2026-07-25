package com.example.practicelistening.media

import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private val playbackScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @UnstableApi
    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(AudioAttributes.DEFAULT, true)
            repeatMode = Player.REPEAT_MODE_OFF
            trackSelectionParameters = trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                .build()
        }
        val callback = PlaybackSessionCallback(
            player = player,
            scope = playbackScope,
            publishActiveConfiguration = { configuration ->
                mediaSession?.setSessionExtras(
                    PlaybackCommandPayloads.sessionExtras(configuration)
                )
            }
        )
        mediaSession = MediaSession.Builder(this, player)
            .setCallback(callback)
            .setMediaButtonPreferences(callback.mediaButtons)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        playbackScope.cancel()
        super.onDestroy()
    }

    @UnstableApi
    private class PlaybackSessionCallback(
        private val player: ExoPlayer,
        private val scope: CoroutineScope,
        private val publishActiveConfiguration: (ActivePlaybackConfiguration?) -> Unit
    ) : MediaSession.Callback {
        private var timeline: List<SentencePlaybackRange> = emptyList()
        private var activeConfiguration: ActivePlaybackConfiguration? = null
        private var repeatJob: Job? = null
        private var completionHandled = false
        private var timelineMutationPending = false
        private val rangeEndScheduler = PlaybackRangeEndScheduler(player) {
            handleRangeEnd()
        }
        private val previousCommand = SessionCommand(PlaybackCommands.PLAY_PREVIOUS, Bundle.EMPTY)
        private val nextCommand = SessionCommand(PlaybackCommands.PLAY_NEXT, Bundle.EMPTY)
        private val timelineCommand = SessionCommand(
            PlaybackCommands.SET_PRACTICE_TIMELINE,
            Bundle.EMPTY
        )
        private val activeRangeCommand = SessionCommand(
            PlaybackCommands.SET_ACTIVE_PLAYBACK_RANGE,
            Bundle.EMPTY
        )
        private val repeatCommand = SessionCommand(
            PlaybackCommands.SET_SENTENCE_REPEAT,
            Bundle.EMPTY
        )
        private val timelineMutationCommand = SessionCommand(
            PlaybackCommands.SET_TIMELINE_MUTATION_PENDING,
            Bundle.EMPTY
        )

        val mediaButtons = listOf(
            CommandButton.Builder(CommandButton.ICON_PREVIOUS)
                .setDisplayName("Anterior y reproducir")
                .setSessionCommand(previousCommand)
                .setSlots(CommandButton.SLOT_BACK)
                .build(),
            CommandButton.Builder(CommandButton.ICON_NEXT)
                .setDisplayName("Siguiente y reproducir")
                .setSessionCommand(nextCommand)
                .setSlots(CommandButton.SLOT_FORWARD)
                .build()
        )

        init {
            player.addListener(
                object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) {
                        if (
                            activeConfiguration?.range?.let {
                                player.currentPosition < it.endTimeMs
                            } == true
                        ) {
                            completionHandled = false
                        }
                        ensureRangeEndScheduled()
                    }
                }
            )
        }

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val availableSessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(previousCommand)
                .add(nextCommand)
                .add(timelineCommand)
                .add(activeRangeCommand)
                .add(repeatCommand)
                .add(timelineMutationCommand)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(availableSessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                PlaybackCommands.PLAY_PREVIOUS -> playPrevious()
                PlaybackCommands.PLAY_NEXT -> playNext()
                PlaybackCommands.SET_PRACTICE_TIMELINE -> {
                    setPracticeTimeline(
                        PlaybackCommandPayloads.readTimeline(args)
                    )
                }
                PlaybackCommands.SET_ACTIVE_PLAYBACK_RANGE -> {
                    val configuration =
                        PlaybackCommandPayloads.readActiveConfiguration(args)
                            ?: return Futures.immediateFuture(
                                SessionResult(SessionError.ERROR_BAD_VALUE)
                            )
                    setActiveConfiguration(configuration)
                }
                PlaybackCommands.SET_SENTENCE_REPEAT -> {
                    setSentenceRepeat(
                        enabled = args.getBoolean(PlaybackCommands.EXTRA_REPEAT_ENABLED),
                        delayMs = args.getLong(
                            PlaybackCommands.EXTRA_REPEAT_DELAY_MS,
                            SentenceRepeatPolicy.DEFAULT_REPLAY_DELAY_MS
                        )
                    )
                }
                PlaybackCommands.SET_TIMELINE_MUTATION_PENDING -> {
                    setTimelineMutationPending(
                        args.getBoolean(
                            PlaybackCommands.EXTRA_TIMELINE_MUTATION_PENDING
                        )
                    )
                }
                else -> return Futures.immediateFuture(
                    SessionResult(SessionError.ERROR_NOT_SUPPORTED)
                )
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onPlayerCommandRequest(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            playerCommand: Int
        ): Int {
            return if (
                timelineMutationPending &&
                playerCommand == Player.COMMAND_PLAY_PAUSE
            ) {
                SessionResult.RESULT_ERROR_INVALID_STATE
            } else {
                SessionResult.RESULT_SUCCESS
            }
        }

        private fun setTimelineMutationPending(pending: Boolean) {
            timelineMutationPending = pending
            if (pending) {
                repeatJob?.cancel()
                repeatJob = null
                player.pause()
            }
        }

        private fun setSentenceRepeat(enabled: Boolean, delayMs: Long) {
            val currentConfiguration = activeConfiguration ?: return
            activeConfiguration = currentConfiguration.copy(
                repeatEnabled = enabled,
                repeatDelayMs = SentenceRepeatPolicy.normalizeDelay(delayMs)
            )
            publishActiveConfiguration(activeConfiguration)
            if (!enabled) {
                repeatJob?.cancel()
                repeatJob = null
            }
        }

        private fun setPracticeTimeline(ranges: List<SentencePlaybackRange>) {
            timeline = SentencePlaybackTimeline.normalize(ranges)
        }

        private fun setActiveConfiguration(configuration: ActivePlaybackConfiguration) {
            repeatJob?.cancel()
            repeatJob = null
            rangeEndScheduler.cancel()
            completionHandled = false
            activeConfiguration = configuration.copy(
                repeatDelayMs = SentenceRepeatPolicy.normalizeDelay(
                    configuration.repeatDelayMs
                )
            )
            publishActiveConfiguration(activeConfiguration)
            ensureRangeEndScheduled()
        }

        private fun ensureRangeEndScheduled() {
            if (!player.isPlaying || completionHandled) return
            val configuration = activeConfiguration ?: return
            if (player.currentPosition >= configuration.range.endTimeMs) {
                handleRangeEnd()
                return
            }
            rangeEndScheduler.schedule(configuration.range.endTimeMs)
        }

        private fun handleRangeEnd() {
            rangeEndScheduler.markDelivered()
            val completedConfiguration = activeConfiguration ?: return
            if (completionHandled) return
            completionHandled = true
            player.pause()
            player.seekTo(completedConfiguration.range.startTimeMs)
            if (!completedConfiguration.repeatEnabled) return

            repeatJob?.cancel()
            repeatJob = scope.launch {
                delay(completedConfiguration.repeatDelayMs)
                if (SentenceRepeatPolicy.shouldReplay(
                        repeatEnabled = completedConfiguration.repeatEnabled,
                        activeSentenceId = activeConfiguration?.range?.sentenceId,
                        completedSentenceId = completedConfiguration.range.sentenceId,
                        playWhenReady = player.playWhenReady
                    )
                ) {
                    completionHandled = false
                    player.play()
                    ensureRangeEndScheduled()
                }
                repeatJob = null
            }
        }

        private fun playPrevious() {
            if (timelineMutationPending) return
            val target = SentencePlaybackTimeline.previousPlaybackTarget(
                ranges = timeline,
                activeSentenceId = activeConfiguration?.range?.sentenceId,
                positionMs = player.currentPosition
            ) ?: return
            playRange(target)
        }

        private fun playNext() {
            if (timelineMutationPending) return
            val target = SentencePlaybackTimeline.nextPlaybackTarget(
                ranges = timeline,
                activeSentenceId = activeConfiguration?.range?.sentenceId,
                positionMs = player.currentPosition
            ) ?: return
            playRange(target)
        }

        private fun playRange(range: SentencePlaybackRange) {
            setActiveConfiguration(
                ActivePlaybackConfiguration(
                    range = range,
                    repeatEnabled = false,
                    repeatDelayMs = SentenceRepeatPolicy.DEFAULT_REPLAY_DELAY_MS
                )
            )
            player.seekTo(range.startTimeMs)
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.play()
        }

    }
}
