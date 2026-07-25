package com.example.practicelistening.media

import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WsolaTimeStretcherTest {
    @Test
    fun output_isLongerAndKeepsOriginalPitch() {
        val input = sineWave(
            frequencyHz = 440.0,
            durationSeconds = 1.0,
            sampleRateHz = SAMPLE_RATE_HZ
        )
        val output = stretchInChunks(input)
        val outputDurationSeconds = output.size.toDouble() / SAMPLE_RATE_HZ
        val estimatedFrequency = positiveZeroCrossings(output) / outputDurationSeconds
        val stretchRatio = output.size.toDouble() / input.size

        assertTrue("stretchRatio=$stretchRatio", stretchRatio in 1.95..2.05)
        assertTrue(estimatedFrequency in 420.0..460.0)
    }

    @Test
    fun stereoChannels_remainAligned() {
        val mono = sineWave(
            frequencyHz = 220.0,
            durationSeconds = 0.5,
            sampleRateHz = SAMPLE_RATE_HZ
        )
        val stereo = ShortArray(mono.size * 2) { sampleIndex ->
            val sample = mono[sampleIndex / 2]
            if (sampleIndex % 2 == 0) sample else (-sample.toInt()).toShort()
        }
        val stretcher = WsolaTimeStretcher(
            sampleRateHz = SAMPLE_RATE_HZ,
            channelCount = 2,
            stretchFactor = WsolaAudioProcessor.DEFAULT_STRETCH_FACTOR
        )
        val output = stretcher.queue(stereo) + stretcher.finish()

        assertEquals(0, output.size % 2)
        output.indices.step(2).forEach { index ->
            assertTrue(
                kotlin.math.abs(
                    output[index].toInt() + output[index + 1].toInt()
                ) <= 1
            )
        }
    }

    @Test
    fun shortClip_isReturnedWithoutDroppingSamples() {
        val input = sineWave(
            frequencyHz = 440.0,
            durationSeconds = 0.01,
            sampleRateHz = SAMPLE_RATE_HZ
        )
        val stretcher = WsolaTimeStretcher(
            sampleRateHz = SAMPLE_RATE_HZ,
            channelCount = 1,
            stretchFactor = WsolaAudioProcessor.DEFAULT_STRETCH_FACTOR
        )

        val output = stretcher.queue(input) + stretcher.finish()

        assertTrue(input.contentEquals(output))
    }

    private fun stretchInChunks(input: ShortArray): ShortArray {
        val stretcher = WsolaTimeStretcher(
            sampleRateHz = SAMPLE_RATE_HZ,
            channelCount = 1,
            stretchFactor = WsolaAudioProcessor.DEFAULT_STRETCH_FACTOR
        )
        val outputParts = mutableListOf<ShortArray>()
        var offset = 0
        while (offset < input.size) {
            val end = (offset + INPUT_CHUNK_SIZE).coerceAtMost(input.size)
            outputParts += stretcher.queue(input.copyOfRange(offset, end))
            offset = end
        }
        outputParts += stretcher.finish()
        return outputParts.fold(ShortArray(0)) { output, part -> output + part }
    }

    private fun sineWave(
        frequencyHz: Double,
        durationSeconds: Double,
        sampleRateHz: Int
    ): ShortArray {
        val sampleCount = (durationSeconds * sampleRateHz).toInt()
        return ShortArray(sampleCount) { index ->
            (
                sin(2.0 * PI * frequencyHz * index / sampleRateHz) *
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
        const val INPUT_CHUNK_SIZE = 317
    }
}
