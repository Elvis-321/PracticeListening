package com.example.practicelistening.ui.practice

sealed interface PracticeAction {
    data object PlayPause : PracticeAction
    data object Pause : PracticeAction
    data object PreviousSentence : PracticeAction
    data object PreviousSentenceAndPlay : PracticeAction
    data object NextSentence : PracticeAction
    data object NextSentenceAndPlay : PracticeAction
    data class PlaySentence(val sentenceId: Long) : PracticeAction
    data class PlayPhrase(val phraseId: Long) : PracticeAction
    data class PlayWord(val wordId: Long) : PracticeAction
    data class SelectSentenceFromWaveform(val sentenceId: Long) : PracticeAction
    data class SelectPhraseFromWaveform(val phraseId: Long) : PracticeAction
    data class SelectWordFromWaveform(val wordId: Long) : PracticeAction
    data class ChangePracticeLevel(val level: PracticeLevel) : PracticeAction
    data object PreviousParentSentence : PracticeAction
    data object NextParentSentence : PracticeAction
    data class ToggleSentenceHighlight(val sentenceId: Long) : PracticeAction
    data class TranscribeSentence(val sentenceId: Long) : PracticeAction
    data class TranslateSentence(val sentenceId: Long) : PracticeAction
    data class DeleteSentenceBoundary(
        val leftSentenceId: Long,
        val rightSentenceId: Long
    ) : PracticeAction
    data class SeparateSentenceBoundary(
        val boundary: WaveformMarkerSelection.SentenceBoundary
    ) : PracticeAction
    data class SeparatePhraseBoundary(
        val boundary: WaveformMarkerSelection.PhraseBoundary
    ) : PracticeAction
    data class SeparateWordBoundary(
        val boundary: WaveformMarkerSelection.WordBoundary
    ) : PracticeAction
    data object ConsumeUserMessage : PracticeAction
    data class ChangeSentenceFilter(
        val filter: SentenceFilter
    ) : PracticeAction
    data class ChangePracticeMode(
        val mode: PracticeMode
    ) : PracticeAction
    data class SaveSentenceDetails(
        val sentenceId: Long,
        val originalText: String,
        val translatedText: String,
        val isHighlighted: Boolean
    ) : PracticeAction
    data object SplitCurrentSentence : PracticeAction
    data object SplitCurrentPhrase : PracticeAction
    data class ChangeWaveformZoom(
        val windowDurationMs: Long,
        val anchorProgress: Float,
        val centerOnCursor: Boolean
    ) : PracticeAction
    data class PanWaveform(
        val pointerDeltaFraction: Float
    ) : PracticeAction
    data class SelectWaveformMarker(
        val marker: WaveformMarkerSelection
    ) : PracticeAction
    data class DragWaveformMarker(
        val pointerFraction: Float
    ) : PracticeAction
    data object CommitWaveformMarkerDrag : PracticeAction
}
