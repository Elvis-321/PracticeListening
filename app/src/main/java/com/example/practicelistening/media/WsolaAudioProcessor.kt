package com.example.practicelistening.media

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer

@UnstableApi
internal class WsolaAudioProcessor(
    private val stretchFactor: Double = DEFAULT_STRETCH_FACTOR
) : BaseAudioProcessor() {
    @Volatile
    private var slowModeRequested = false

    private var slowModeApplied = false
    private var timeStretcher: WsolaTimeStretcher? = null
    private var inputBytes = 0L
    private var outputBytes = 0L

    fun setSlowModeEnabled(enabled: Boolean) {
        slowModeRequested = enabled
    }

    fun getMediaDuration(playoutDuration: Long): Long {
        if (!slowModeApplied) return playoutDuration
        val mediaToPlayoutRatio = if (
            inputBytes >= MINIMUM_BYTES_FOR_MEASURED_RATIO &&
            outputBytes >= MINIMUM_BYTES_FOR_MEASURED_RATIO
        ) {
            inputBytes.toDouble() / outputBytes
        } else {
            1.0 / stretchFactor
        }
        return (playoutDuration * mediaToPlayoutRatio).toLong()
    }

    override fun getDurationAfterProcessorApplied(durationUs: Long): Long {
        return if (slowModeApplied) {
            (durationUs * stretchFactor).toLong()
        } else {
            durationUs
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        if (slowModeRequested != slowModeApplied) {
            applyRequestedMode()
        }

        val inputSize = inputBuffer.remaining()
        inputBytes += inputSize
        if (!slowModeApplied) {
            val output = replaceOutputBuffer(inputSize)
            output.put(inputBuffer)
            output.flip()
            outputBytes += inputSize
            return
        }

        val inputSamples = ShortArray(inputSize / Short.SIZE_BYTES)
        inputBuffer.asShortBuffer().get(inputSamples)
        inputBuffer.position(inputBuffer.limit())
        writeOutput(requireNotNull(timeStretcher).queue(inputSamples))
    }

    override fun onQueueEndOfStream() {
        if (slowModeApplied) {
            writeOutput(requireNotNull(timeStretcher).finish())
        }
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        applyRequestedMode()
    }

    override fun onReset() {
        slowModeApplied = false
        slowModeRequested = false
        timeStretcher = null
        inputBytes = 0L
        outputBytes = 0L
    }

    private fun applyRequestedMode() {
        slowModeApplied = slowModeRequested
        inputBytes = 0L
        outputBytes = 0L
        timeStretcher = if (slowModeApplied) {
            WsolaTimeStretcher(
                sampleRateHz = inputAudioFormat.sampleRate,
                channelCount = inputAudioFormat.channelCount,
                stretchFactor = stretchFactor
            )
        } else {
            null
        }
    }

    private fun writeOutput(samples: ShortArray) {
        if (samples.isEmpty()) return
        val output = replaceOutputBuffer(samples.size * Short.SIZE_BYTES)
        output.asShortBuffer().put(samples)
        output.limit(samples.size * Short.SIZE_BYTES)
        output.position(0)
        outputBytes += samples.size * Short.SIZE_BYTES
    }

    internal companion object {
        const val DEFAULT_STRETCH_FACTOR = 2.0
        private const val MINIMUM_BYTES_FOR_MEASURED_RATIO = 32_768L
    }
}

@UnstableApi
internal class WsolaAudioProcessorChain(
    private val wsolaAudioProcessor: WsolaAudioProcessor
) : DefaultAudioSink.DefaultAudioProcessorChain(wsolaAudioProcessor) {
    override fun getMediaDuration(playoutDuration: Long): Long {
        return wsolaAudioProcessor.getMediaDuration(
            super.getMediaDuration(playoutDuration)
        )
    }
}

@UnstableApi
internal class SentencePreviewRenderersFactory(
    context: Context,
    private val audioProcessor: WsolaAudioProcessor
) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParams: Boolean
    ): AudioSink {
        val processingSink = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(false)
            .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
            .setAudioProcessorChain(WsolaAudioProcessorChain(audioProcessor))
            .build()
        return PcmOnlyAudioSink(processingSink)
    }
}

/**
 * Prevents encoded passthrough so every preview is decoded to PCM and reaches the WSOLA processor.
 */
@UnstableApi
private class PcmOnlyAudioSink(
    audioSink: AudioSink
) : ForwardingAudioSink(audioSink) {
    override fun supportsFormat(format: Format): Boolean {
        return format.sampleMimeType == MimeTypes.AUDIO_RAW &&
            super.supportsFormat(format)
    }

    override fun getFormatSupport(format: Format): Int {
        return if (format.sampleMimeType == MimeTypes.AUDIO_RAW) {
            super.getFormatSupport(format)
        } else {
            AudioSink.SINK_FORMAT_UNSUPPORTED
        }
    }
}
