package com.example.practicelistening.ui.practice

import com.example.practicelistening.data.local.ListeningContentEntity
import com.example.practicelistening.data.local.SentenceEntity

data class PracticeUiState(
    val content: ListeningContentEntity? = null,
    val sentences: List<SentenceEntity> = emptyList(),
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val activeSentenceId: Long? = null,
    val isPlaying: Boolean = false,
    val isPrepared: Boolean = false,
    val isSeeking: Boolean = false,
    val canGoPrevious: Boolean = false,
    val canGoNext: Boolean = false,
    val activeNavigationButton: NavigationButton? = null,
    val waveformAmplitudes: List<Float> = emptyList(),
    val waveformProcessedUntilMs: Long = 0L,
    val waveformWindowMs: Long = DEFAULT_WAVEFORM_WINDOW_MS,
    val waveformWindowStartMs: Long = 0L,
    val errorMessage: String? = null
)

enum class NavigationButton {
    Previous,
    Next
}

const val DEFAULT_WAVEFORM_WINDOW_MS = 10_000L
