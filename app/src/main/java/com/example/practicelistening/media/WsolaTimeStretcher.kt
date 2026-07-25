package com.example.practicelistening.media

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * Streaming waveform-similarity overlap-add (WSOLA) time stretcher for interleaved PCM 16-bit
 * samples.
 *
 * The sample rate is left unchanged. Output frames are added by aligning overlapping waveform
 * windows, so playback becomes longer without lowering the voice pitch.
 */
internal class WsolaTimeStretcher(
    sampleRateHz: Int,
    private val channelCount: Int,
    private val stretchFactor: Double
) {
    private val frameLengthFrames = (
        sampleRateHz * FRAME_LENGTH_SECONDS
    ).roundToInt().coerceAtLeast(MINIMUM_FRAME_LENGTH).toEven()
    private val synthesisHopFrames = frameLengthFrames / 2
    private val overlapFrames = frameLengthFrames - synthesisHopFrames
    private val analysisHopFrames = synthesisHopFrames / stretchFactor
    private val searchRadiusFrames = (
        sampleRateHz * SEARCH_RADIUS_SECONDS
    ).roundToInt().coerceAtLeast(1)
    private val searchStepFrames = (sampleRateHz / SEARCH_STEPS_PER_SECOND).coerceAtLeast(1)
    private val minimumAdvanceFrames = (analysisHopFrames / 2.0).roundToInt().coerceAtLeast(1)

    private var inputSamples = ShortArray(INITIAL_SAMPLE_CAPACITY)
    private var bufferedFrames = 0
    private var bufferStartFrame = 0L
    private var previousFrame: ShortArray? = null
    private var lastSelectedStartFrame = 0L
    private var nextExpectedStartFrame = 0.0
    private var isFinished = false

    init {
        require(sampleRateHz > 0) { "sampleRateHz must be positive" }
        require(channelCount > 0) { "channelCount must be positive" }
        require(stretchFactor > 1.0) { "stretchFactor must be greater than 1" }
    }

    fun queue(samples: ShortArray): ShortArray {
        check(!isFinished) { "Cannot queue samples after end of stream" }
        require(samples.size % channelCount == 0) {
            "Samples must contain complete interleaved audio frames"
        }
        append(samples)
        return process(endOfStream = false)
    }

    fun finish(): ShortArray {
        if (isFinished) return EMPTY_SAMPLES
        val output = process(endOfStream = true)
        isFinished = true
        clearInput()
        previousFrame = null
        return output
    }

    fun reset() {
        clearInput()
        previousFrame = null
        lastSelectedStartFrame = 0L
        nextExpectedStartFrame = 0.0
        isFinished = false
    }

    private fun process(endOfStream: Boolean): ShortArray {
        val output = ShortAccumulator()

        if (previousFrame == null) {
            if (bufferedFrames < frameLengthFrames) {
                if (endOfStream) {
                    output.append(inputSamples, 0, bufferedFrames * channelCount)
                }
                return output.toArray()
            }

            val firstStartFrame = bufferStartFrame
            val firstFrame = copyFrame(firstStartFrame)
            output.append(
                firstFrame,
                sourceOffset = 0,
                sampleCount = synthesisHopFrames * channelCount
            )
            previousFrame = firstFrame
            lastSelectedStartFrame = firstStartFrame
            nextExpectedStartFrame = firstStartFrame + analysisHopFrames
            discardFramesBefore(
                (nextExpectedStartFrame.toLong() - searchRadiusFrames)
                    .coerceAtLeast(bufferStartFrame)
            )
        }

        while (true) {
            val availableEndFrame = bufferStartFrame + bufferedFrames
            val latestFullFrameStart = availableEndFrame - frameLengthFrames
            val targetStart = nextExpectedStartFrame.roundToLong()
            val desiredSearchEnd = targetStart + searchRadiusFrames
            if (!endOfStream && latestFullFrameStart < desiredSearchEnd) break

            val minimumStart = max(
                max(bufferStartFrame, targetStart - searchRadiusFrames),
                lastSelectedStartFrame + minimumAdvanceFrames
            )
            val maximumStart = min(latestFullFrameStart, desiredSearchEnd)
            if (minimumStart > maximumStart) break

            val selectedStart = findBestMatch(
                previous = requireNotNull(previousFrame),
                minimumStartFrame = minimumStart,
                maximumStartFrame = maximumStart,
                targetStartFrame = targetStart
            )
            val selectedFrame = copyFrame(selectedStart)
            appendOverlap(
                output = output,
                previous = requireNotNull(previousFrame),
                current = selectedFrame
            )
            previousFrame = selectedFrame
            lastSelectedStartFrame = selectedStart
            nextExpectedStartFrame += analysisHopFrames
            discardFramesBefore(
                (nextExpectedStartFrame.toLong() - searchRadiusFrames)
                    .coerceAtLeast(bufferStartFrame)
            )
        }

        if (endOfStream) {
            val finalFrame = previousFrame
            if (finalFrame != null) {
                output.append(
                    finalFrame,
                    sourceOffset = synthesisHopFrames * channelCount,
                    sampleCount = overlapFrames * channelCount
                )
                val unprocessedTailStart = lastSelectedStartFrame + frameLengthFrames
                val availableEndFrame = bufferStartFrame + bufferedFrames
                if (unprocessedTailStart < availableEndFrame) {
                    appendBufferedFrames(
                        output = output,
                        startFrame = unprocessedTailStart,
                        frameCount = (availableEndFrame - unprocessedTailStart).toInt()
                    )
                }
            }
        }

        return output.toArray()
    }

    private fun findBestMatch(
        previous: ShortArray,
        minimumStartFrame: Long,
        maximumStartFrame: Long,
        targetStartFrame: Long
    ): Long {
        val referenceEnergy = calculateReferenceEnergy(previous)
        if (referenceEnergy <= SILENCE_ENERGY_EPSILON) {
            return targetStartFrame.coerceIn(minimumStartFrame, maximumStartFrame)
        }

        var bestStart = targetStartFrame.coerceIn(minimumStartFrame, maximumStartFrame)
        var bestScore = Double.NEGATIVE_INFINITY
        var candidateStart = minimumStartFrame
        while (candidateStart <= maximumStartFrame) {
            val score = similarityScore(
                previous = previous,
                candidateStartFrame = candidateStart,
                targetStartFrame = targetStartFrame,
                referenceEnergy = referenceEnergy
            )
            if (score > bestScore) {
                bestScore = score
                bestStart = candidateStart
            }
            candidateStart += searchStepFrames
        }

        if ((maximumStartFrame - minimumStartFrame) % searchStepFrames != 0L) {
            val finalScore = similarityScore(
                previous = previous,
                candidateStartFrame = maximumStartFrame,
                targetStartFrame = targetStartFrame,
                referenceEnergy = referenceEnergy
            )
            if (finalScore > bestScore) {
                bestStart = maximumStartFrame
            }
        }
        return bestStart
    }

    private fun calculateReferenceEnergy(previous: ShortArray): Double {
        var energy = 0.0
        var frame = 0
        while (frame < overlapFrames) {
            val sample = mixedSample(
                samples = previous,
                sampleOffset = (synthesisHopFrames + frame) * channelCount
            )
            energy += sample * sample
            frame += CORRELATION_SAMPLE_STEP
        }
        return energy
    }

    private fun similarityScore(
        previous: ShortArray,
        candidateStartFrame: Long,
        targetStartFrame: Long,
        referenceEnergy: Double
    ): Double {
        val candidateOffsetFrames = (candidateStartFrame - bufferStartFrame).toInt()
        var dotProduct = 0.0
        var candidateEnergy = 0.0
        var frame = 0
        while (frame < overlapFrames) {
            val reference = mixedSample(
                samples = previous,
                sampleOffset = (synthesisHopFrames + frame) * channelCount
            )
            val candidate = mixedSample(
                samples = inputSamples,
                sampleOffset = (candidateOffsetFrames + frame) * channelCount
            )
            dotProduct += reference * candidate
            candidateEnergy += candidate * candidate
            frame += CORRELATION_SAMPLE_STEP
        }
        if (candidateEnergy <= SILENCE_ENERGY_EPSILON) {
            return Double.NEGATIVE_INFINITY
        }

        val normalizedCorrelation = dotProduct / sqrt(referenceEnergy * candidateEnergy)
        val distancePenalty = if (searchRadiusFrames == 0) {
            0.0
        } else {
            abs(candidateStartFrame - targetStartFrame).toDouble() /
                searchRadiusFrames * MAXIMUM_DISTANCE_PENALTY
        }
        return normalizedCorrelation - distancePenalty
    }

    private fun appendOverlap(
        output: ShortAccumulator,
        previous: ShortArray,
        current: ShortArray
    ) {
        for (frame in 0 until overlapFrames) {
            val progress = (frame + 1).toDouble() / (overlapFrames + 1)
            val currentWeight = 0.5 - 0.5 * cos(PI * progress)
            val previousWeight = 1.0 - currentWeight
            for (channel in 0 until channelCount) {
                val previousSample = previous[
                    (synthesisHopFrames + frame) * channelCount + channel
                ]
                val currentSample = current[frame * channelCount + channel]
                output.append(
                    (
                        previousSample * previousWeight +
                            currentSample * currentWeight
                        ).roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                )
            }
        }
    }

    private fun mixedSample(samples: ShortArray, sampleOffset: Int): Double {
        var sum = 0.0
        for (channel in 0 until channelCount) {
            sum += samples[sampleOffset + channel]
        }
        return sum / channelCount
    }

    private fun copyFrame(startFrame: Long): ShortArray {
        val sourceOffset = ((startFrame - bufferStartFrame) * channelCount).toInt()
        return inputSamples.copyOfRange(
            sourceOffset,
            sourceOffset + frameLengthFrames * channelCount
        )
    }

    private fun appendBufferedFrames(
        output: ShortAccumulator,
        startFrame: Long,
        frameCount: Int
    ) {
        val sourceOffset = ((startFrame - bufferStartFrame) * channelCount).toInt()
        output.append(
            inputSamples,
            sourceOffset,
            frameCount * channelCount
        )
    }

    private fun append(samples: ShortArray) {
        if (samples.isEmpty()) return
        val currentSampleCount = bufferedFrames * channelCount
        val requiredSampleCount = currentSampleCount + samples.size
        ensureInputCapacity(requiredSampleCount)
        samples.copyInto(inputSamples, destinationOffset = currentSampleCount)
        bufferedFrames += samples.size / channelCount
    }

    private fun ensureInputCapacity(requiredSampleCount: Int) {
        if (requiredSampleCount <= inputSamples.size) return
        var newCapacity = inputSamples.size
        while (newCapacity < requiredSampleCount) {
            newCapacity = (newCapacity * 2).coerceAtLeast(requiredSampleCount)
        }
        inputSamples = inputSamples.copyOf(newCapacity)
    }

    private fun discardFramesBefore(frame: Long) {
        val framesToDiscard = (
            frame - bufferStartFrame
        ).coerceIn(0L, bufferedFrames.toLong()).toInt()
        if (framesToDiscard == 0) return

        val samplesToDiscard = framesToDiscard * channelCount
        val remainingSamples = (bufferedFrames - framesToDiscard) * channelCount
        inputSamples.copyInto(
            destination = inputSamples,
            destinationOffset = 0,
            startIndex = samplesToDiscard,
            endIndex = samplesToDiscard + remainingSamples
        )
        bufferedFrames -= framesToDiscard
        bufferStartFrame += framesToDiscard
    }

    private fun clearInput() {
        bufferedFrames = 0
        bufferStartFrame = 0L
    }

    private fun Int.toEven(): Int = if (this % 2 == 0) this else this + 1

    private class ShortAccumulator {
        private var samples = ShortArray(INITIAL_OUTPUT_CAPACITY)
        private var size = 0

        fun append(sample: Short) {
            ensureCapacity(size + 1)
            samples[size] = sample
            size += 1
        }

        fun append(source: ShortArray, sourceOffset: Int, sampleCount: Int) {
            if (sampleCount <= 0) return
            ensureCapacity(size + sampleCount)
            source.copyInto(
                destination = samples,
                destinationOffset = size,
                startIndex = sourceOffset,
                endIndex = sourceOffset + sampleCount
            )
            size += sampleCount
        }

        fun toArray(): ShortArray = samples.copyOf(size)

        private fun ensureCapacity(requiredSize: Int) {
            if (requiredSize <= samples.size) return
            var newCapacity = samples.size
            while (newCapacity < requiredSize) {
                newCapacity = (newCapacity * 2).coerceAtLeast(requiredSize)
            }
            samples = samples.copyOf(newCapacity)
        }
    }

    private companion object {
        val EMPTY_SAMPLES = ShortArray(0)
        const val FRAME_LENGTH_SECONDS = 0.040
        const val SEARCH_RADIUS_SECONDS = 0.008
        const val SEARCH_STEPS_PER_SECOND = 24_000
        const val MINIMUM_FRAME_LENGTH = 32
        const val CORRELATION_SAMPLE_STEP = 4
        const val MAXIMUM_DISTANCE_PENALTY = 0.03
        const val SILENCE_ENERGY_EPSILON = 1.0
        const val INITIAL_SAMPLE_CAPACITY = 4_096
        const val INITIAL_OUTPUT_CAPACITY = 4_096
    }
}
