package com.example.practicelistening.media

import android.os.Bundle

internal object PlaybackCommandPayloads {
    fun timeline(ranges: List<SentencePlaybackRange>): Bundle {
        return Bundle().apply {
            putLongArray(
                PlaybackCommands.EXTRA_SENTENCE_IDS,
                ranges.map { it.sentenceId }.toLongArray()
            )
            putLongArray(
                PlaybackCommands.EXTRA_SENTENCE_STARTS_MS,
                ranges.map { it.startTimeMs }.toLongArray()
            )
            putLongArray(
                PlaybackCommands.EXTRA_SENTENCE_ENDS_MS,
                ranges.map { it.endTimeMs }.toLongArray()
            )
        }
    }

    fun readTimeline(bundle: Bundle): List<SentencePlaybackRange> {
        val ids = bundle.getLongArray(PlaybackCommands.EXTRA_SENTENCE_IDS)
            ?: return emptyList()
        val starts = bundle.getLongArray(PlaybackCommands.EXTRA_SENTENCE_STARTS_MS)
            ?: return emptyList()
        val ends = bundle.getLongArray(PlaybackCommands.EXTRA_SENTENCE_ENDS_MS)
            ?: return emptyList()
        if (ids.size != starts.size || ids.size != ends.size) return emptyList()

        return SentencePlaybackTimeline.normalize(
            ids.indices.map { index ->
                SentencePlaybackRange(
                    sentenceId = ids[index],
                    startTimeMs = starts[index],
                    endTimeMs = ends[index]
                )
            }
        )
    }

    fun activeConfiguration(configuration: ActivePlaybackConfiguration): Bundle {
        return Bundle().apply {
            putLong(
                PlaybackCommands.EXTRA_ACTIVE_SENTENCE_ID,
                configuration.range.sentenceId
            )
            putLong(
                PlaybackCommands.EXTRA_RANGE_START_MS,
                configuration.range.startTimeMs
            )
            putLong(
                PlaybackCommands.EXTRA_RANGE_END_MS,
                configuration.range.endTimeMs
            )
            putBoolean(
                PlaybackCommands.EXTRA_REPEAT_ENABLED,
                configuration.repeatEnabled
            )
            putLong(
                PlaybackCommands.EXTRA_REPEAT_DELAY_MS,
                configuration.repeatDelayMs
            )
        }
    }

    fun readActiveConfiguration(bundle: Bundle): ActivePlaybackConfiguration? {
        if (!bundle.containsKey(PlaybackCommands.EXTRA_ACTIVE_SENTENCE_ID)) return null
        val range = SentencePlaybackRange(
            sentenceId = bundle.getLong(PlaybackCommands.EXTRA_ACTIVE_SENTENCE_ID),
            startTimeMs = bundle.getLong(PlaybackCommands.EXTRA_RANGE_START_MS),
            endTimeMs = bundle.getLong(PlaybackCommands.EXTRA_RANGE_END_MS)
        )
        if (range.durationMs <= 0L) return null

        return ActivePlaybackConfiguration(
            range = range,
            repeatEnabled = bundle.getBoolean(PlaybackCommands.EXTRA_REPEAT_ENABLED),
            repeatDelayMs = SentenceRepeatPolicy.normalizeDelay(
                bundle.getLong(
                    PlaybackCommands.EXTRA_REPEAT_DELAY_MS,
                    SentenceRepeatPolicy.DEFAULT_REPLAY_DELAY_MS
                )
            )
        )
    }

    fun sessionExtras(configuration: ActivePlaybackConfiguration?): Bundle {
        return configuration?.let(::activeConfiguration) ?: Bundle.EMPTY
    }
}
