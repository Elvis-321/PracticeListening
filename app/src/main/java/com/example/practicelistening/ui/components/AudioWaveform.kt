package com.example.practicelistening.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlin.math.pow

@Composable
fun AudioWaveform(
    modifier: Modifier = Modifier,
    color: Color,
    amplitudes: List<Float> = emptyList(),
    cursorProgress: Float? = null,
    windowStartMs: Long = 0L,
    windowDurationMs: Long = 10_000L,
    onZoomChange: (Long) -> Unit = {},
    intervalMarkers: List<Float> = emptyList(),
    intervalColor: Color = color
) {
    val visibleAmplitudes = amplitudes.ifEmpty { listOf(0.08f) }
    val textMeasurer = rememberTextMeasurer()
    val currentWindowDuration = rememberUpdatedState(windowDurationMs)
    val currentOnZoomChange = rememberUpdatedState(onZoomChange)

    Column(
        modifier = modifier
            .fillMaxWidth()
    ) {
        TimeRuler(
            color = color,
            windowStartMs = windowStartMs,
            windowDurationMs = windowDurationMs,
            textMeasurer = textMeasurer
        )

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .border(
                    width = 1.dp,
                    color = color.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(8.dp)
                )
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ ->
                        if (zoom != 1f) {
                            val amplifiedZoom = zoom.toDouble().pow(ZOOM_SENSITIVITY).toFloat()
                            val newWindowDuration = (currentWindowDuration.value / amplifiedZoom)
                                .toLong()
                                .coerceIn(MIN_WINDOW_MS, MAX_WINDOW_MS)
                            currentOnZoomChange.value(newWindowDuration)
                        }
                    }
                }
        ) {
            val centerY = size.height / 2
            val spacing = size.width / visibleAmplitudes.size

            visibleAmplitudes.forEachIndexed { index, amplitude ->
                val x = spacing * index + spacing / 2
                val visualAmplitude = (amplitude * AMPLITUDE_VISUAL_GAIN).coerceIn(0f, 1f)
                val halfHeight = size.height * visualAmplitude * 0.48f
                drawLine(
                    color = color,
                    start = androidx.compose.ui.geometry.Offset(x, centerY - halfHeight),
                    end = androidx.compose.ui.geometry.Offset(x, centerY + halfHeight),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )
            }

            intervalMarkers.forEach { marker ->
                val markerX = size.width * marker.coerceIn(0f, 1f)
                drawLine(
                    color = intervalColor,
                    start = androidx.compose.ui.geometry.Offset(markerX, 0f),
                    end = androidx.compose.ui.geometry.Offset(markerX, size.height),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round
                )
            }

            cursorProgress?.coerceIn(0f, 1f)?.let { progress ->
                val cursorX = size.width * progress
                drawLine(
                    color = color,
                    start = androidx.compose.ui.geometry.Offset(cursorX, 0f),
                    end = androidx.compose.ui.geometry.Offset(cursorX, size.height),
                    strokeWidth = 4f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun TimeRuler(
    color: Color,
    windowStartMs: Long,
    windowDurationMs: Long,
    textMeasurer: androidx.compose.ui.text.TextMeasurer
) {
    val stepMs = rulerStep(windowDurationMs)
    val firstTickMs = ((windowStartMs + stepMs - 1) / stepMs) * stepMs
    val endMs = windowStartMs + windowDurationMs
    val textStyle = TextStyle(color = color.copy(alpha = 0.85f), fontSize = 10.sp)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
    ) {
        val tickCount = ((endMs - firstTickMs) / stepMs).toInt().coerceAtMost(100)
        repeat(tickCount + 1) { index ->
            val timeMs = firstTickMs + index * stepMs
            if (timeMs <= endMs) {
                val position = (timeMs - windowStartMs).toFloat() / windowDurationMs
                val x = size.width * position
                val label = formatRulerTime(timeMs)
                val measured = textMeasurer.measure(AnnotatedString(label), textStyle)
                drawLine(
                    color = color.copy(alpha = 0.6f),
                    start = androidx.compose.ui.geometry.Offset(x, 16.dp.toPx()),
                    end = androidx.compose.ui.geometry.Offset(x, size.height),
                    strokeWidth = 1.dp.toPx()
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = androidx.compose.ui.geometry.Offset(
                        (x - measured.size.width / 2).coerceIn(0f, size.width - measured.size.width),
                        0f
                    )
                )
            }
        }
    }
}

private fun rulerStep(windowDurationMs: Long): Long = when {
    windowDurationMs <= 10_000L -> 1_000L
    windowDurationMs <= 30_000L -> 5_000L
    windowDurationMs <= 120_000L -> 10_000L
    windowDurationMs <= 300_000L -> 30_000L
    else -> 60_000L
}

private fun formatRulerTime(timeMs: Long): String {
    val totalSeconds = (timeMs / 1_000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}

private const val MIN_WINDOW_MS = 500L
private const val MAX_WINDOW_MS = 600_000L
private const val AMPLITUDE_VISUAL_GAIN = 2.2f
private const val ZOOM_SENSITIVITY = 4.5
