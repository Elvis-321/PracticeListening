package com.example.practicelistening.ui.practice

sealed interface PracticeAction {
    data object PlayPause : PracticeAction
    data object Pause : PracticeAction
    data object PreviousSentence : PracticeAction
    data object NextSentence : PracticeAction
    data class PlaySentence(val sentenceId: Long) : PracticeAction
    data class SeekPreview(val positionMs: Long) : PracticeAction
    data object CommitSeek : PracticeAction
    data object SplitCurrentSentence : PracticeAction
    data class ChangeWaveformZoom(val windowDurationMs: Long) : PracticeAction
}
