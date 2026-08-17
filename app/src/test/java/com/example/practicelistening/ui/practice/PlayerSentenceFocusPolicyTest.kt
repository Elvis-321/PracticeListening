package com.example.practicelistening.ui.practice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSentenceFocusPolicyTest {
    @Test
    fun pausedPlayer_doesNotReplaceSentenceAtExplicitCursor() {
        assertFalse(
            shouldFollowPlayerSentenceFocus(
                isPlaying = false,
                isUserSeeking = false,
                cursorBoundaryTimeMs = 35_596L,
                waveformRegionSelectionId = null,
                selectedMarker = WaveformMarkerSelection.PlaybackCursor
            )
        )
    }

    @Test
    fun playingPlayer_canAdvanceSentenceFocus() {
        assertTrue(
            shouldFollowPlayerSentenceFocus(
                isPlaying = true,
                isUserSeeking = false,
                cursorBoundaryTimeMs = 35_596L,
                waveformRegionSelectionId = null,
                selectedMarker = WaveformMarkerSelection.PlaybackCursor
            )
        )
    }

    @Test
    fun pausedPlayer_withoutExplicitUiFocus_canRestoreSentenceFocus() {
        assertTrue(
            shouldFollowPlayerSentenceFocus(
                isPlaying = false,
                isUserSeeking = false,
                cursorBoundaryTimeMs = null,
                waveformRegionSelectionId = null,
                selectedMarker = WaveformMarkerSelection.PlaybackCursor
            )
        )
    }
}
