package com.example.practicelistening.media

import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Produces a stable visual playback position without changing the authoritative
 * Media3 position used by playback and timeline operations.
 */
internal class WaveformPlaybackClock(
    private val elapsedRealtimeMs: () -> Long = SystemClock::elapsedRealtime
) {
    private var initialized = false
    private var sentenceId: Long? = null
    private var sentenceEndMs = 0L
    private var visualPositionMs = 0L
    private var lastActualPositionMs = 0L
    private var lastUpdateRealtimeMs = 0L
    private var holdRequestedPosition = false

    fun reset(
        positionMs: Long,
        sentenceId: Long?,
        sentenceEndMs: Long,
        holdUntilPlaying: Boolean
    ): Long {
        val nowMs = elapsedRealtimeMs()
        val boundedPosition = positionMs.coerceAtMost(sentenceEndMs)
        initialized = true
        this.sentenceId = sentenceId
        this.sentenceEndMs = sentenceEndMs
        visualPositionMs = boundedPosition
        lastActualPositionMs = boundedPosition
        lastUpdateRealtimeMs = nowMs
        holdRequestedPosition = holdUntilPlaying
        return visualPositionMs
    }

    fun update(
        actualPositionMs: Long,
        sentenceId: Long?,
        sentenceEndMs: Long,
        isPlaying: Boolean,
        isPlaybackRequested: Boolean
    ): Long {
        val nowMs = elapsedRealtimeMs()
        val boundedActual = actualPositionMs.coerceAtMost(sentenceEndMs)
        if (!initialized) {
            return reset(
                positionMs = boundedActual,
                sentenceId = sentenceId,
                sentenceEndMs = sentenceEndMs,
                holdUntilPlaying = false
            )
        }

        if (sentenceId != this.sentenceId) {
            if (holdRequestedPosition && isPlaybackRequested) {
                lastUpdateRealtimeMs = nowMs
                return visualPositionMs
            }
            return reset(
                positionMs = boundedActual,
                sentenceId = sentenceId,
                sentenceEndMs = sentenceEndMs,
                holdUntilPlaying = false
            )
        }
        this.sentenceEndMs = sentenceEndMs

        if (holdRequestedPosition) {
            lastActualPositionMs = boundedActual
            lastUpdateRealtimeMs = nowMs
            if (!isPlaying || boundedActual <= visualPositionMs) {
                return visualPositionMs
            }

            holdRequestedPosition = false
            visualPositionMs = boundedActual.coerceAtMost(sentenceEndMs)
            return visualPositionMs
        }

        val backwardDeltaMs = lastActualPositionMs - boundedActual
        val intentionalBackwardJump = backwardDeltaMs > 0L && (
            (!isPlaying && !isPlaybackRequested) ||
                backwardDeltaMs > DISCONTINUITY_THRESHOLD_MS
            )
        if (intentionalBackwardJump) {
            return reset(
                positionMs = boundedActual,
                sentenceId = sentenceId,
                sentenceEndMs = sentenceEndMs,
                holdUntilPlaying = false
            )
        }

        if (!isPlaying) {
            if (
                !isPlaybackRequested &&
                abs(boundedActual - visualPositionMs) > DISCONTINUITY_THRESHOLD_MS
            ) {
                visualPositionMs = boundedActual
            }
            lastActualPositionMs = boundedActual
            lastUpdateRealtimeMs = nowMs
            return visualPositionMs
        }

        val elapsedMs = (nowMs - lastUpdateRealtimeMs)
            .coerceIn(0L, MAX_FRAME_ELAPSED_MS)
        val predictedPosition = visualPositionMs + elapsedMs
        val driftMs = boundedActual - predictedPosition
        val correctionMs = (driftMs * DRIFT_CORRECTION_FACTOR)
            .roundToLong()
            .coerceIn(-elapsedMs, elapsedMs)
        visualPositionMs = maxOf(
            visualPositionMs,
            predictedPosition + correctionMs
        ).coerceAtMost(sentenceEndMs)
        lastActualPositionMs = boundedActual
        lastUpdateRealtimeMs = nowMs
        return visualPositionMs
    }

    private companion object {
        const val DISCONTINUITY_THRESHOLD_MS = 250L
        const val MAX_FRAME_ELAPSED_MS = 100L
        const val DRIFT_CORRECTION_FACTOR = 0.25
    }
}
