package com.example.practicelistening.media

import android.content.Context
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.RandomAccessFile

data class StoredWaveform(
    val durationMs: Long,
    val amplitudes: List<Float>
)

object WaveformFileStore {
    suspend fun create(
        context: Context,
        mediaFile: File,
        durationMs: Long,
        onProgress: suspend (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val waveformFile = File(mediaFile.parentFile, "${mediaFile.nameWithoutExtension}.wf")
        val temporaryFile = File(mediaFile.parentFile, "${waveformFile.name}.tmp")
        var amplitudeCount = 0

        try {
            DataOutputStream(
                BufferedOutputStream(temporaryFile.outputStream())
            ).use { output ->
                output.writeInt(MAGIC_NUMBER)
                output.writeInt(FORMAT_VERSION)
                output.writeLong(durationMs)
                output.writeInt(0)

                WaveformExtractor(context)
                    .extract(mediaFile.toUri())
                    .collect { chunk ->
                        chunk.amplitudes.forEach { amplitude ->
                            output.writeFloat(amplitude.coerceIn(0f, 1f))
                        }
                        amplitudeCount += chunk.amplitudes.size
                        val progress = if (durationMs > 0L) {
                            chunk.processedUntilMs.toFloat() / durationMs
                        } else {
                            if (chunk.isComplete) 1f else 0f
                        }
                        onProgress(progress.coerceIn(0f, 1f))
                    }
            }

            require(amplitudeCount > 0) {
                "No se pudieron obtener datos de la onda de sonido"
            }
            RandomAccessFile(temporaryFile, "rw").use { file ->
                file.seek(AMPLITUDE_COUNT_OFFSET)
                file.writeInt(amplitudeCount)
                file.fd.sync()
            }
            check(temporaryFile.renameTo(waveformFile)) {
                "No se pudo guardar la onda de sonido"
            }
            onProgress(1f)
            waveformFile
        } catch (exception: Exception) {
            temporaryFile.delete()
            waveformFile.delete()
            throw exception
        }
    }

    suspend fun read(waveformFile: File): StoredWaveform = withContext(Dispatchers.IO) {
        DataInputStream(
            BufferedInputStream(waveformFile.inputStream())
        ).use { input ->
            require(input.readInt() == MAGIC_NUMBER) {
                "Archivo de onda no válido"
            }
            require(input.readInt() == FORMAT_VERSION) {
                "Versión de onda no compatible"
            }
            val durationMs = input.readLong()
            val amplitudeCount = input.readInt()
            val expectedLength = HEADER_SIZE_BYTES + amplitudeCount.toLong() * Float.SIZE_BYTES
            require(amplitudeCount in 1..MAX_AMPLITUDE_COUNT) {
                "Cantidad de amplitudes no válida"
            }
            require(waveformFile.length() == expectedLength) {
                "Archivo de onda incompleto"
            }
            StoredWaveform(
                durationMs = durationMs,
                amplitudes = List(amplitudeCount) { input.readFloat() }
            )
        }
    }

    private const val MAGIC_NUMBER = 0x50574631 // PWF1
    private const val FORMAT_VERSION = 1
    private const val HEADER_SIZE_BYTES = 20L
    private const val AMPLITUDE_COUNT_OFFSET = 16L
    private const val MAX_AMPLITUDE_COUNT = 20_000_000
}
