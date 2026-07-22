package com.example.practicelistening.media

import android.content.Context
import android.net.Uri
import com.example.practicelistening.domain.model.ListeningContent
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

data class WaveformLoadState(
    val amplitudes: List<Float>,
    val processedUntilMs: Long
)

class WaveformLoader(context: Context) {
    private val applicationContext = context.applicationContext

    fun load(content: ListeningContent): Flow<WaveformLoadState> = flow {
        val storedWaveform = content.waveformUri?.let { waveformUri ->
            runCatching {
                WaveformFileStore.read(File(Uri.parse(waveformUri).path.orEmpty()))
            }.getOrNull()
        }
        if (storedWaveform != null) {
            emit(
                WaveformLoadState(
                    amplitudes = storedWaveform.amplitudes,
                    processedUntilMs = storedWaveform.durationMs
                )
            )
        } else {
            var amplitudes = emptyList<Float>()
            emitAll(
                WaveformExtractor(applicationContext)
                    .extract(Uri.parse(content.mediaUri))
                    .map { chunk ->
                        amplitudes = amplitudes + chunk.amplitudes
                        WaveformLoadState(
                            amplitudes = amplitudes,
                            processedUntilMs = chunk.processedUntilMs
                        )
                    }
            )
        }
    }
}
