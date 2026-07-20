package com.example.practicelistening.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.nio.ByteOrder

data class WaveformChunk(
    val amplitudes: List<Float>,
    val processedUntilMs: Long,
    val isComplete: Boolean
)

class WaveformExtractor(private val context: Context) {
    fun extract(uri: Uri): Flow<WaveformChunk> = flow {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                extractor.setDataSource(descriptor.fileDescriptor)
            } ?: error("No se pudo abrir el archivo de audio")

            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index)
                    .getString(MediaFormat.KEY_MIME)
                    ?.startsWith("audio/") == true
            } ?: error("El archivo no contiene una pista de audio")

            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mimeType = format.getString(MediaFormat.KEY_MIME)
                ?: error("Formato de audio no válido")

            codec = MediaCodec.createDecoderByType(mimeType)
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val chunkAmplitudes = mutableListOf<Float>()
            var nextChunkEndMs = BLOCK_DURATION_MS
            var inputFinished = false
            var outputFinished = false

            while (!outputFinished) {
                if (!inputFinished) {
                    val inputIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                            ?: error("No se pudo obtener el buffer de entrada")
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputFinished = true
                        } else {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                sampleSize,
                                extractor.sampleTime,
                                0
                            )
                            extractor.advance()
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                if (outputIndex >= 0) {
                    if (bufferInfo.size > 0) {
                        codec.getOutputBuffer(outputIndex)?.let { outputBuffer ->
                            outputBuffer.position(bufferInfo.offset)
                            outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            chunkAmplitudes += calculateAmplitude(outputBuffer)
                        }

                        val outputTimeMs = bufferInfo.presentationTimeUs / 1_000
                        if (outputTimeMs >= nextChunkEndMs) {
                            emit(
                                WaveformChunk(
                                    amplitudes = chunkAmplitudes.toList(),
                                    processedUntilMs = outputTimeMs,
                                    isComplete = false
                                )
                            )
                            chunkAmplitudes.clear()
                            nextChunkEndMs = outputTimeMs + BLOCK_DURATION_MS
                        }
                    }

                    codec.releaseOutputBuffer(outputIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputFinished = true
                    }
                }
            }

            if (chunkAmplitudes.isNotEmpty()) {
                emit(
                    WaveformChunk(
                        amplitudes = chunkAmplitudes.toList(),
                        processedUntilMs = nextChunkEndMs,
                        isComplete = true
                    )
                )
            } else {
                emit(WaveformChunk(emptyList(), nextChunkEndMs, true))
            }
        } finally {
            codec?.stopSafely()
            codec?.release()
            extractor.release()
        }
    }.flowOn(Dispatchers.Default)

    private fun calculateAmplitude(buffer: java.nio.ByteBuffer): Float {
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        if (buffer.remaining() < 2) return 0f

        var total = 0.0
        var count = 0
        while (buffer.remaining() >= 2) {
            total += kotlin.math.abs(buffer.short.toInt()) / Short.MAX_VALUE.toDouble()
            count++
        }
        return if (count == 0) 0f else (total / count).toFloat().coerceIn(0f, 1f)
    }

    private fun MediaCodec.stopSafely() {
        try {
            stop()
        } catch (_: IllegalStateException) {
            // El códec puede no haber llegado a iniciarse.
        }
    }

    private companion object {
        const val BLOCK_DURATION_MS = 5_000L
        const val TIMEOUT_US = 10_000L
    }
}
