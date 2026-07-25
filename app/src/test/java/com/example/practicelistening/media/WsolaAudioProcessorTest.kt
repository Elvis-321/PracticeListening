package com.example.practicelistening.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(UnstableApi::class)
class WsolaAudioProcessorTest {
    @Test
    fun normalMode_outputsTheOriginalPcmSamples() {
        val input = sineWave(durationSeconds = 0.25)
        val processor = configuredProcessor(slowModeEnabled = false)

        val output = process(processor, input)

        assertTrue(input.contentEquals(output))
    }

    @Test
    fun slowMode_outputsAboutTwiceTheSamplesAndPreservesPitch() {
        val input = sineWave(durationSeconds = 1.0)
        val processor = configuredProcessor(slowModeEnabled = true)

        val output = process(processor, input)
        val outputDurationSeconds = output.size.toDouble() / SAMPLE_RATE_HZ
        val estimatedFrequency = positiveZeroCrossings(output) / outputDurationSeconds
        val stretchRatio = output.size.toDouble() / input.size

        assertTrue("stretchRatio=$stretchRatio", stretchRatio in 1.95..2.05)
        assertTrue(estimatedFrequency in 420.0..460.0)
    }

    @Test
    fun changingToSlowMode_withoutReconfigurationAppliesWsolaToNewAudio() {
        val input = sineWave(durationSeconds = 1.0)
        val processor = configuredProcessor(slowModeEnabled = false)
        processWithoutEndOfStream(processor, input.copyOfRange(0, INPUT_CHUNK_SIZE))

        processor.setSlowModeEnabled(true)
        val slowOutput = process(
            processor = processor,
            samples = input
        )
        val stretchRatio = slowOutput.size.toDouble() / input.size

        assertTrue("stretchRatio=$stretchRatio", stretchRatio in 1.95..2.05)
    }

    private fun configuredProcessor(slowModeEnabled: Boolean): WsolaAudioProcessor {
        return WsolaAudioProcessor().apply {
            configure(
                AudioProcessor.AudioFormat(
                    SAMPLE_RATE_HZ,
                    CHANNEL_COUNT,
                    C.ENCODING_PCM_16BIT
                )
            )
            setSlowModeEnabled(slowModeEnabled)
            flush(AudioProcessor.StreamMetadata.DEFAULT)
        }
    }

    private fun process(
        processor: WsolaAudioProcessor,
        samples: ShortArray
    ): ShortArray {
        val outputParts = mutableListOf<ShortArray>()
        var offset = 0
        while (offset < samples.size) {
            val end = (offset + INPUT_CHUNK_SIZE).coerceAtMost(samples.size)
            outputParts += processWithoutEndOfStream(
                processor = processor,
                samples = samples.copyOfRange(offset, end)
            )
            offset = end
        }
        processor.queueEndOfStream()
        outputParts += readOutput(processor)
        return outputParts.fold(ShortArray(0)) { output, part -> output + part }
    }

    private fun processWithoutEndOfStream(
        processor: WsolaAudioProcessor,
        samples: ShortArray
    ): ShortArray {
        val inputBuffer = ByteBuffer.allocateDirect(samples.size * Short.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
        inputBuffer.asShortBuffer().put(samples)
        processor.queueInput(inputBuffer)
        return readOutput(processor)
    }

    private fun readOutput(processor: WsolaAudioProcessor): ShortArray {
        val outputBuffer = processor.output
        val samples = ShortArray(outputBuffer.remaining() / Short.SIZE_BYTES)
        outputBuffer.asShortBuffer().get(samples)
        outputBuffer.position(outputBuffer.limit())
        return samples
    }

    private fun sineWave(durationSeconds: Double): ShortArray {
        val sampleCount = (durationSeconds * SAMPLE_RATE_HZ).toInt()
        return ShortArray(sampleCount) { index ->
            (
                sin(2.0 * PI * FREQUENCY_HZ * index / SAMPLE_RATE_HZ) *
                    Short.MAX_VALUE * 0.5
                ).toInt().toShort()
        }
    }

    private fun positiveZeroCrossings(samples: ShortArray): Int {
        var crossings = 0
        for (index in 1 until samples.size) {
            if (samples[index - 1] <= 0 && samples[index] > 0) {
                crossings += 1
            }
        }
        return crossings
    }

    private companion object {
        const val SAMPLE_RATE_HZ = 16_000
        const val CHANNEL_COUNT = 1
        const val FREQUENCY_HZ = 440.0
        const val INPUT_CHUNK_SIZE = 317
    }
}
