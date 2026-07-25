package com.example.practicelistening.media

object PlaybackCommands {
    const val PLAY_PREVIOUS = "com.example.practicelistening.PLAY_PREVIOUS"
    const val PLAY_NEXT = "com.example.practicelistening.PLAY_NEXT"
    const val SET_PRACTICE_TIMELINE =
        "com.example.practicelistening.SET_PRACTICE_TIMELINE"
    const val SET_ACTIVE_PLAYBACK_RANGE =
        "com.example.practicelistening.SET_ACTIVE_PLAYBACK_RANGE"
    const val SET_SENTENCE_REPEAT = "com.example.practicelistening.SET_SENTENCE_REPEAT"
    const val SET_TIMELINE_MUTATION_PENDING =
        "com.example.practicelistening.SET_TIMELINE_MUTATION_PENDING"

    const val EXTRA_SENTENCE_IDS = "sentence_ids"
    const val EXTRA_SENTENCE_STARTS_MS = "sentence_starts_ms"
    const val EXTRA_SENTENCE_ENDS_MS = "sentence_ends_ms"
    const val EXTRA_ACTIVE_SENTENCE_ID = "active_sentence_id"
    const val EXTRA_RANGE_START_MS = "range_start_ms"
    const val EXTRA_RANGE_END_MS = "range_end_ms"
    const val EXTRA_REPEAT_ENABLED = "repeat_enabled"
    const val EXTRA_REPEAT_DELAY_MS = "repeat_delay_ms"
    const val EXTRA_TIMELINE_MUTATION_PENDING = "timeline_mutation_pending"
}
