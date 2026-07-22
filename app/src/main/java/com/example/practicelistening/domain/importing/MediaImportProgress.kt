package com.example.practicelistening.domain.importing

enum class MediaImportStage {
    Copying,
    ProcessingWaveform
}

data class MediaImportProgress(
    val stage: MediaImportStage,
    val progress: Float? = null
)
