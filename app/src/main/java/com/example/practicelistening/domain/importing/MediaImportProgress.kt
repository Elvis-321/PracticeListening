package com.example.practicelistening.domain.importing

enum class MediaImportStage {
    ReadingPackage,
    ValidatingPackage,
    Copying,
    ProcessingWaveform,
    SavingDatabase
}

data class MediaImportProgress(
    val stage: MediaImportStage,
    val progress: Float? = null
)
