package com.example.practicelistening.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

@Composable
fun AudioWaveform(
    modifier: Modifier = Modifier,
    color: Color,
    amplitudes: List<Float> = emptyList(),
    cursorProgress: Float? = null,
    windowDurationMs: Long = 10_000L,
    onZoomChange: (Long) -> Unit = {},
    intervalMarkers: List<Float> = emptyList(),
    intervalColor: Color = color
) {
    val visibleAmplitudes = amplitudes.ifEmpty { listOf(0.08f) }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(96.dp)
            .border(
                width = 1.dp,
                color = color.copy(alpha = 0.45f),
                shape = RoundedCornerShape(8.dp)
            )
            .pointerInput(windowDurationMs) {
                detectTransformGestures { _, _, zoom, _ ->
                    if (zoom != 1f) {
                        val newWindowDuration = (windowDurationMs / zoom)
                            .toLong()
                            .coerceIn(MIN_WINDOW_MS, MAX_WINDOW_MS)
                        onZoomChange(newWindowDuration)
                    }
                }
            }
    ) {
        val centerY = size.height / 2
        val spacing = size.width / visibleAmplitudes.size

        visibleAmplitudes.forEachIndexed { index, amplitude ->
            val x = spacing * index + spacing / 2
            val halfHeight = size.height * amplitude / 2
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

private const val MIN_WINDOW_MS = 2_000L
private const val MAX_WINDOW_MS = 120_000L
