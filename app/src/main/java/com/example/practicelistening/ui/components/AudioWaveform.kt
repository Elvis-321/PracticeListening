package com.example.practicelistening.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp

@Composable
fun AudioWaveform(
    modifier: Modifier = Modifier,
    color: Color
) {
    val amplitudes = listOf(
        0.25f, 0.45f, 0.32f, 0.7f, 0.5f, 0.85f, 0.4f, 0.62f,
        0.3f, 0.75f, 0.55f, 0.9f, 0.42f, 0.68f, 0.35f, 0.58f,
        0.28f, 0.78f, 0.48f, 0.64f, 0.38f, 0.82f, 0.5f, 0.3f
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(96.dp)
    ) {
        val centerY = size.height / 2
        val spacing = size.width / amplitudes.size

        amplitudes.forEachIndexed { index, amplitude ->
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
    }
}
