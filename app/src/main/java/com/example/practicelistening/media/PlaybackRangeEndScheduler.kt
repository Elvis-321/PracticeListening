package com.example.practicelistening.media

import android.os.Looper
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage

/**
 * Delivers a single callback when continuous playback reaches an absolute media position.
 */
@UnstableApi
internal class PlaybackRangeEndScheduler(
    private val player: ExoPlayer,
    private val onRangeEnd: () -> Unit
) {
    private val target = PlayerMessage.Target { _, _ -> onRangeEnd() }
    private var pendingMessage: PlayerMessage? = null
    private var scheduledPositionMs: Long? = null

    fun schedule(endPositionMs: Long): Boolean {
        if (
            endPositionMs < 0L ||
            player.mediaItemCount == 0 ||
            player.currentTimeline.isEmpty
        ) {
            return false
        }
        if (scheduledPositionMs == endPositionMs && pendingMessage != null) {
            return true
        }

        cancel()
        pendingMessage = player.createMessage(target)
            .setLooper(Looper.getMainLooper())
            .setPosition(player.currentMediaItemIndex.coerceAtLeast(0), endPositionMs)
            .send()
        scheduledPositionMs = endPositionMs
        return true
    }

    fun cancel() {
        pendingMessage?.cancel()
        pendingMessage = null
        scheduledPositionMs = null
    }

    fun markDelivered() {
        pendingMessage = null
        scheduledPositionMs = null
    }
}
