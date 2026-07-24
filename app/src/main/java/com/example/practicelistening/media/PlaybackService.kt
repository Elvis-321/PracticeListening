package com.example.practicelistening.media

import android.os.Bundle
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
            repeatMode = Player.REPEAT_MODE_ONE
            setPauseAtEndOfMediaItems(true)
        }
        val callback = PlaybackSessionCallback(
            player = player,
            scope = playbackScope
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
        private val scope: CoroutineScope
    ) : MediaSession.Callback {
        private var repeatEnabled = false
        private var repeatDelayMs = SentenceRepeatPolicy.DEFAULT_REPLAY_DELAY_MS
        private var repeatJob: Job? = null
        private var completionHandled = false
        private val previousCommand = SessionCommand(PlaybackCommands.PLAY_PREVIOUS, Bundle.EMPTY)
        private val nextCommand = SessionCommand(PlaybackCommands.PLAY_NEXT, Bundle.EMPTY)
        private val repeatCommand = SessionCommand(
            PlaybackCommands.SET_SENTENCE_REPEAT,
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
                        handlePlaybackCompletion()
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
                .add(repeatCommand)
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
                PlaybackCommands.SET_SENTENCE_REPEAT -> {
                    setSentenceRepeat(
                        enabled = args.getBoolean(PlaybackCommands.EXTRA_REPEAT_ENABLED),
                        delayMs = args.getLong(
                            PlaybackCommands.EXTRA_REPEAT_DELAY_MS,
                            SentenceRepeatPolicy.DEFAULT_REPLAY_DELAY_MS
                        )
                    )
                }
                else -> return Futures.immediateFuture(
                    SessionResult(SessionError.ERROR_NOT_SUPPORTED)
                )
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        private fun setSentenceRepeat(enabled: Boolean, delayMs: Long) {
            repeatEnabled = enabled
            repeatDelayMs = SentenceRepeatPolicy.normalizeDelay(delayMs)
            player.setPauseAtEndOfMediaItems(true)
            if (!enabled) {
                repeatJob?.cancel()
                repeatJob = null
            }
        }

        private fun handlePlaybackCompletion() {
            val reachedSentenceEnd = PlaybackCompletionPolicy.shouldReturnToSentenceStart(
                isPlaying = player.isPlaying,
                playWhenReady = player.playWhenReady,
                currentPositionMs = player.currentPosition,
                durationMs = player.duration
            )
            if (!reachedSentenceEnd) {
                if (player.duration > 0L && player.currentPosition < player.duration) {
                    completionHandled = false
                }
                return
            }
            if (completionHandled) return

            completionHandled = true
            val completedMediaItemIndex = player.currentMediaItemIndex
            player.seekTo(completedMediaItemIndex, 0L)
            if (!repeatEnabled) return

            repeatJob?.cancel()
            repeatJob = scope.launch {
                delay(repeatDelayMs)
                val shouldReplay = SentenceRepeatPolicy.shouldReplay(
                    repeatEnabled = repeatEnabled,
                    currentMediaItemIndex = player.currentMediaItemIndex,
                    completedMediaItemIndex = completedMediaItemIndex,
                    playWhenReady = player.playWhenReady
                )
                if (shouldReplay) {
                    player.play()
                }
                repeatJob = null
            }
        }

        private fun playPrevious() {
            val targetIndex = if (player.currentPosition > 0L) {
                player.currentMediaItemIndex
            } else {
                player.currentMediaItemIndex - 1
            }
            if (targetIndex < 0) return
            player.seekTo(targetIndex, 0L)
            player.play()
        }

        private fun playNext() {
            val targetIndex = player.currentMediaItemIndex + 1
            if (targetIndex >= player.mediaItemCount) return
            player.seekTo(targetIndex, 0L)
            player.play()
        }

    }
}
