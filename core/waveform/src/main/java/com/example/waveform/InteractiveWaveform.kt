package com.example.waveform

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.pow
import kotlinx.coroutines.withTimeoutOrNull

data class WaveformMarker(
    val id: String,
    val progress: Float,
    val type: WaveformMarkerType,
    val isSelected: Boolean,
    val boundaryRole: WaveformBoundaryRole = WaveformBoundaryRole.Shared
)

enum class WaveformMarkerType {
    Cursor,
    Boundary
}

enum class WaveformBoundaryRole {
    Start,
    End,
    Shared
}

data class WaveformRegion(
    val startProgress: Float,
    val endProgress: Float,
    val type: WaveformRegionType
)

data class WaveformSelectionRegion(
    val id: String,
    val startProgress: Float,
    val endProgress: Float,
    val isLongPressEnabled: Boolean = false
)

enum class WaveformRegionType {
    Primary,
    Highlighted
}

data class WaveformZoomChange(
    val windowDurationMs: Long,
    val anchorProgress: Float,
    val centerOnCursor: Boolean
)

@Composable
fun InteractiveWaveform(
    modifier: Modifier = Modifier,
    color: Color,
    amplitudes: List<Float> = emptyList(),
    cursorProgress: Float? = null,
    zoomAnchorProgress: Float? = cursorProgress,
    windowStartMs: Long = 0L,
    windowDurationMs: Long = 10_000L,
    timelineDurationMs: Long = windowDurationMs,
    amplitudeStartProgress: Float = 0f,
    amplitudeEndProgress: Float = 1f,
    onZoomChange: (WaveformZoomChange) -> Unit = {},
    onPan: (Float) -> Unit = {},
    intervalMarkers: List<Float> = emptyList(),
    intervalColor: Color = color,
    regions: List<WaveformRegion> = emptyList(),
    selectionRegions: List<WaveformSelectionRegion> = emptyList(),
    minimumSelectionWidth: Dp = 56.dp,
    primaryRegionColor: Color = color.copy(alpha = 0.16f),
    highlightedRegionColor: Color = intervalColor.copy(alpha = 0.16f),
    interactiveMarkers: List<WaveformMarker> = emptyList(),
    onMarkerSelected: (String) -> Unit = {},
    onMarkerLongPressed: (String) -> Unit = {},
    onMarkerDragged: (String, Float) -> Unit = { _, _ -> },
    onMarkerDragFinished: (String) -> Unit = {},
    onRegionSelected: (String) -> Unit = {},
    onRegionLongPressed: (String, Float) -> Unit = { _, _ -> }
) {
    val visibleAmplitudes = amplitudes
    val textMeasurer = rememberTextMeasurer()
    val currentWindowDuration = rememberUpdatedState(windowDurationMs)
    val currentZoomAnchorProgress = rememberUpdatedState(zoomAnchorProgress)
    val currentOnZoomChange = rememberUpdatedState(onZoomChange)
    val currentOnPan = rememberUpdatedState(onPan)
    val currentMarkers = rememberUpdatedState(interactiveMarkers)
    val currentSelectionRegions = rememberUpdatedState(selectionRegions)
    val currentMinimumSelectionWidth = rememberUpdatedState(minimumSelectionWidth)
    val currentOnMarkerSelected = rememberUpdatedState(onMarkerSelected)
    val currentOnMarkerLongPressed = rememberUpdatedState(onMarkerLongPressed)
    val currentOnMarkerDragged = rememberUpdatedState(onMarkerDragged)
    val currentOnMarkerDragFinished = rememberUpdatedState(onMarkerDragFinished)
    val currentOnRegionSelected = rememberUpdatedState(onRegionSelected)
    val currentOnRegionLongPressed = rememberUpdatedState(onRegionLongPressed)

    Column(
        modifier = modifier
            .fillMaxWidth()
    ) {
        TimeRuler(
            color = color,
            windowStartMs = windowStartMs,
            windowDurationMs = windowDurationMs,
            timelineDurationMs = timelineDurationMs,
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
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val hitRadiusPx = MARKER_HIT_RADIUS_DP.dp.toPx()
                        val markersAtGestureStart = currentMarkers.value
                        val markerCandidates = WaveformGesturePolicy.markerCandidates(
                            markers = markersAtGestureStart,
                            pointerX = down.position.x,
                            pointerY = down.position.y,
                            canvasWidth = size.width.toFloat(),
                            horizontalHitRadius = hitRadiusPx,
                            activationHeight = size.height.toFloat()
                        )
                        val selectedCandidateIndex = markerCandidates.indexOfFirst {
                            it.isSelected
                        }
                        val selectedMarkerAtGestureStart = markersAtGestureStart
                            .firstOrNull { it.isSelected && it.progress in 0f..1f }
                        val isInsideSelectedTriangleTouchArea =
                            selectedMarkerAtGestureStart?.let { marker ->
                                val markerX = size.width * marker.progress
                                val isInsideHorizontalTouchArea =
                                    abs(down.position.x - markerX) <=
                                        TRIANGLE_TOUCH_WIDTH_DP.dp.toPx() / 2f
                                isInsideHorizontalTouchArea && when (marker.type) {
                                    WaveformMarkerType.Cursor -> {
                                        down.position.y <=
                                            TRIANGLE_TOUCH_HEIGHT_DP.dp.toPx()
                                    }
                                    WaveformMarkerType.Boundary -> true
                                }
                            } == true
                        var draggedMarker = selectedMarkerAtGestureStart
                            .takeIf { isInsideSelectedTriangleTouchArea }
                        var markerWasDragged = false
                        var dragStarted = false
                        var panStarted = false
                        var zoomStarted = false
                        var regionTapCancelled = false
                        var zoomAnchorPointerId:
                            androidx.compose.ui.input.pointer.PointerId? = null
                        var gestureWindowDuration = currentWindowDuration.value.toDouble()
                        var lastDispatchedX = down.position.x
                        var latestPointerX = down.position.x
                        val horizontalTouchSlop = viewConfiguration.touchSlop
                        val dragDeadZonePx = DRAG_DEAD_ZONE_DP.dp.toPx()

                        val markerToSelect = markerCandidates
                            .getOrNull(selectedCandidateIndex)
                            ?: markerCandidates.firstOrNull()
                        val activateMarkerFromTap: () -> Unit = {
                            WaveformGesturePolicy.markerToActivateOnTap(
                                candidates = markerCandidates,
                                selectedCandidateIndex = selectedCandidateIndex,
                                isInsideSelectedTriangle =
                                    isInsideSelectedTriangleTouchArea
                            )?.let { marker ->
                                currentOnMarkerSelected.value(marker.id)
                            }
                        }
                        val touchedRegion = if (markerToSelect == null) {
                            WaveformRegionHitTest.regionAt(
                                regions = currentSelectionRegions.value,
                                pointerProgress = down.position.x / size.width,
                                canvasWidthPx = size.width.toFloat(),
                                minimumWidthPx = currentMinimumSelectionWidth.value.toPx()
                            )
                        } else {
                            null
                        }

                        var pendingEvent: androidx.compose.ui.input.pointer.PointerEvent? = null
                        val longPressMarker = draggedMarker
                            ?.takeIf { marker ->
                                marker.type == WaveformMarkerType.Boundary
                            }
                            ?: markerCandidates.firstOrNull { marker ->
                                marker.type == WaveformMarkerType.Boundary
                            }
                        if (longPressMarker != null) {
                            val interruption = withTimeoutOrNull(
                                viewConfiguration.longPressTimeoutMillis
                            ) {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressedPointers = event.changes.filter { it.pressed }
                                    if (pressedPointers.isEmpty()) {
                                        return@withTimeoutOrNull LongPressInterruption.Released
                                    }
                                    val primaryPointer = pressedPointers.first()
                                    val movedBeyondTouchSlop = (
                                        primaryPointer.position - down.position
                                    ).getDistance() >= horizontalTouchSlop
                                    if (pressedPointers.size >= 2 || movedBeyondTouchSlop) {
                                        pendingEvent = event
                                        return@withTimeoutOrNull LongPressInterruption.GestureChanged
                                    }
                                }
                            }
                            if (interruption == null) {
                                currentOnMarkerLongPressed.value(longPressMarker.id)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    event.changes.forEach { it.consume() }
                                    if (event.changes.none { it.pressed }) break
                                }
                                return@awaitEachGesture
                            }
                            if (interruption == LongPressInterruption.Released) {
                                activateMarkerFromTap()
                                return@awaitEachGesture
                            }
                        }
                        val longPressRegion = touchedRegion?.takeIf {
                            it.isLongPressEnabled
                        }
                        if (longPressRegion != null) {
                            val interruption = withTimeoutOrNull(
                                viewConfiguration.longPressTimeoutMillis
                            ) {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressedPointers = event.changes.filter { it.pressed }
                                    if (pressedPointers.isEmpty()) {
                                        return@withTimeoutOrNull LongPressInterruption.Released
                                    }
                                    val primaryPointer = pressedPointers.first()
                                    val movedBeyondTouchSlop = (
                                        primaryPointer.position - down.position
                                    ).getDistance() >= horizontalTouchSlop
                                    if (pressedPointers.size >= 2 || movedBeyondTouchSlop) {
                                        pendingEvent = event
                                        return@withTimeoutOrNull LongPressInterruption.GestureChanged
                                    }
                                }
                            }
                            if (interruption == null) {
                                currentOnRegionLongPressed.value(
                                    longPressRegion.id,
                                    down.position.x / size.width
                                )
                                while (true) {
                                    val event = awaitPointerEvent()
                                    event.changes.forEach { it.consume() }
                                    if (event.changes.none { it.pressed }) break
                                }
                                return@awaitEachGesture
                            }
                            if (interruption == LongPressInterruption.Released) {
                                currentOnRegionSelected.value(longPressRegion.id)
                                return@awaitEachGesture
                            }
                        }

                        while (true) {
                            val event = pendingEvent ?: awaitPointerEvent()
                            pendingEvent = null
                            val pressedPointers = event.changes.filter { it.pressed }
                            if (pressedPointers.isEmpty()) {
                                draggedMarker?.takeIf { markerWasDragged }?.let { marker ->
                                    val finalPointerX = event.changes
                                        .firstOrNull()
                                        ?.position
                                        ?.x
                                        ?: latestPointerX
                                    if (abs(finalPointerX - lastDispatchedX) > 0.1f) {
                                        currentOnMarkerDragged.value(
                                            marker.id,
                                            finalPointerX / size.width
                                        )
                                    }
                                    currentOnMarkerDragFinished.value(marker.id)
                                }
                                if (
                                    !regionTapCancelled &&
                                    !markerWasDragged &&
                                    !zoomStarted
                                ) {
                                    if (
                                        markerToSelect != null &&
                                        !isInsideSelectedTriangleTouchArea
                                    ) {
                                        activateMarkerFromTap()
                                    } else if (markerToSelect == null) {
                                        touchedRegion?.let { region ->
                                            currentOnRegionSelected.value(region.id)
                                        }
                                    }
                                }
                                break
                            }

                            if (pressedPointers.size >= 2) {
                                zoomStarted = true
                                regionTapCancelled = true
                                if (markerWasDragged) {
                                    draggedMarker?.let { marker ->
                                        currentOnMarkerDragFinished.value(marker.id)
                                    }
                                }
                                markerWasDragged = true
                                draggedMarker = null
                                val zoom = event.calculateZoom()
                                if (zoom.isFinite() && zoom > 0f && zoom != 1f) {
                                    val zoomPointers = pressedPointers.take(2)
                                    val stationaryPointer = zoomAnchorPointerId
                                        ?.let { anchorId ->
                                            zoomPointers.firstOrNull {
                                                it.id == anchorId
                                            }
                                        }
                                        ?: zoomPointers.minBy { change ->
                                            (
                                                change.position - change.previousPosition
                                            ).getDistance()
                                        }.also { change ->
                                            zoomAnchorPointerId = change.id
                                        }
                                    val minimumPointerX = zoomPointers.minOf {
                                        it.position.x
                                    }
                                    val maximumPointerX = zoomPointers.maxOf {
                                        it.position.x
                                    }
                                    val cursorX = currentZoomAnchorProgress.value?.let {
                                        size.width * it
                                    }
                                    val cursorIsBetweenPointers = cursorX != null &&
                                        cursorX in minimumPointerX..maximumPointerX
                                    val anchorProgress = if (cursorIsBetweenPointers) {
                                        stationaryPointer.position.x / size.width
                                    } else {
                                        currentZoomAnchorProgress.value
                                            ?: stationaryPointer.position.x / size.width
                                    }
                                    val amplifiedZoom = zoom.toDouble()
                                        .pow(ZOOM_SENSITIVITY)
                                    gestureWindowDuration = (
                                        gestureWindowDuration / amplifiedZoom
                                    ).coerceIn(
                                        MIN_WINDOW_MS.toDouble(),
                                        MAX_WINDOW_MS.toDouble()
                                    )
                                    val newWindowDuration =
                                        gestureWindowDuration.toLong()
                                    currentOnZoomChange.value(
                                        WaveformZoomChange(
                                            windowDurationMs = newWindowDuration,
                                            anchorProgress = anchorProgress,
                                            centerOnCursor = !cursorIsBetweenPointers &&
                                                currentZoomAnchorProgress.value != null
                                        )
                                    )
                                }
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            } else {
                                val change = pressedPointers.first()
                                val pointerOffset = change.position - down.position
                                val pointerDistance = pointerOffset.getDistance()
                                if (pointerDistance >= horizontalTouchSlop) {
                                    regionTapCancelled = true
                                }
                                draggedMarker?.let { marker ->
                                    latestPointerX = change.position.x
                                    val distanceFromDown = abs(
                                        change.position.x - down.position.x
                                    )
                                    if (!dragStarted && distanceFromDown >= horizontalTouchSlop) {
                                        dragStarted = true
                                        markerWasDragged = true
                                    }
                                    val shouldDispatch = dragStarted && (
                                        lastDispatchedX == down.position.x ||
                                            abs(change.position.x - lastDispatchedX) >= dragDeadZonePx
                                        )
                                    if (shouldDispatch) {
                                        lastDispatchedX = change.position.x
                                        currentOnMarkerDragged.value(
                                            marker.id,
                                            change.position.x / size.width
                                        )
                                    }
                                    if (dragStarted && change.positionChanged()) {
                                        change.consume()
                                    }
                                }
                                if (
                                    !zoomStarted &&
                                    draggedMarker == null &&
                                    markerToSelect == null
                                ) {
                                    if (
                                        !panStarted &&
                                        abs(pointerOffset.x) >= horizontalTouchSlop &&
                                        abs(pointerOffset.x) >= abs(pointerOffset.y)
                                    ) {
                                        panStarted = true
                                    }
                                    if (panStarted && change.positionChanged()) {
                                        currentOnPan.value(
                                            (change.position.x - change.previousPosition.x) /
                                                size.width
                                        )
                                        change.consume()
                                    }
                                }
                                if (zoomStarted && change.positionChanged()) {
                                    change.consume()
                                }
                            }
                        }
                    }
                }
        ) {
            val centerY = size.height / 2
            val markerFrameInset = MARKER_FRAME_INSET_DP.dp.toPx()
            val markerTop = markerFrameInset
            val markerBottom = (size.height - markerFrameInset).coerceAtLeast(markerTop)
            val amplitudeStartX = size.width * amplitudeStartProgress.coerceIn(0f, 1f)
            val amplitudeEndX = size.width * amplitudeEndProgress.coerceIn(0f, 1f)
            val amplitudeWidth = (amplitudeEndX - amplitudeStartX).coerceAtLeast(0f)
            val spacing = if (visibleAmplitudes.isEmpty()) {
                0f
            } else {
                amplitudeWidth / visibleAmplitudes.size
            }

            regions
                .sortedBy { region ->
                    when (region.type) {
                        WaveformRegionType.Highlighted -> 0
                        WaveformRegionType.Primary -> 1
                    }
                }
                .forEach { region ->
                    val startX = size.width * region.startProgress.coerceIn(0f, 1f)
                    val endX = size.width * region.endProgress.coerceIn(0f, 1f)
                    if (endX > startX) {
                        drawRect(
                            color = when (region.type) {
                                WaveformRegionType.Primary -> {
                                    primaryRegionColor
                                }
                                WaveformRegionType.Highlighted -> {
                                    highlightedRegionColor
                                }
                            },
                            topLeft = Offset(startX, 0f),
                            size = Size(endX - startX, size.height)
                        )
                    }
                }

            visibleAmplitudes.forEachIndexed { index, amplitude ->
                val x = amplitudeStartX + spacing * index + spacing / 2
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
                val markerX = (size.width * marker.coerceIn(0f, 1f)).coerceIn(
                    markerFrameInset,
                    (size.width - markerFrameInset).coerceAtLeast(markerFrameInset)
                )
                drawLine(
                    color = intervalColor,
                    start = androidx.compose.ui.geometry.Offset(markerX, markerTop),
                    end = androidx.compose.ui.geometry.Offset(markerX, markerBottom),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round
                )
            }

            cursorProgress?.takeIf { it in 0f..1f }?.let { progress ->
                val rawCursorX = size.width * progress
                val cursorX = rawCursorX.coerceIn(
                    markerFrameInset,
                    (size.width - markerFrameInset).coerceAtLeast(markerFrameInset)
                )
                val overlapsInterval = intervalMarkers.any { intervalProgress ->
                    abs(size.width * intervalProgress.coerceIn(0f, 1f) - rawCursorX) <=
                        CURSOR_INTERVAL_OVERLAP_TOLERANCE_DP.dp.toPx()
                }
                if (!overlapsInterval) {
                    drawLine(
                        color = color,
                        start = androidx.compose.ui.geometry.Offset(cursorX, markerTop),
                        end = androidx.compose.ui.geometry.Offset(cursorX, markerBottom),
                        strokeWidth = 4f,
                        cap = StrokeCap.Round
                    )
                }
            }

            interactiveMarkers
                .filter { it.type == WaveformMarkerType.Boundary }
                .forEach { marker ->
                    val markerX = (
                        size.width * marker.progress.coerceIn(0f, 1f)
                    ).coerceIn(
                        markerFrameInset,
                        (size.width - markerFrameInset).coerceAtLeast(markerFrameInset)
                    )
                    val markerColor = intervalColor.copy(
                        alpha = if (marker.isSelected) 1f else 0.9f
                    )
                    drawLine(
                        color = markerColor,
                        start = Offset(markerX, markerTop),
                        end = Offset(markerX, markerBottom),
                        strokeWidth = if (marker.isSelected) 3.dp.toPx() else 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    val triangleWidth = if (marker.isSelected) 9.dp.toPx() else 7.dp.toPx()
                    val triangleHalfHeight = if (marker.isSelected) {
                        6.dp.toPx()
                    } else {
                        5.dp.toPx()
                    }
                    if (
                        marker.boundaryRole == WaveformBoundaryRole.End ||
                        marker.boundaryRole == WaveformBoundaryRole.Shared
                    ) {
                        drawPath(
                            path = Path().apply {
                                moveTo(markerX - triangleWidth, centerY)
                                lineTo(markerX, centerY - triangleHalfHeight)
                                lineTo(markerX, centerY + triangleHalfHeight)
                                close()
                            },
                            color = markerColor
                        )
                    }
                    if (
                        marker.boundaryRole == WaveformBoundaryRole.Start ||
                        marker.boundaryRole == WaveformBoundaryRole.Shared
                    ) {
                        drawPath(
                            path = Path().apply {
                                moveTo(markerX + triangleWidth, centerY)
                                lineTo(markerX, centerY - triangleHalfHeight)
                                lineTo(markerX, centerY + triangleHalfHeight)
                                close()
                            },
                            color = markerColor
                        )
                    }
                }

            interactiveMarkers.firstOrNull {
                it.isSelected && it.type == WaveformMarkerType.Cursor
            }?.let { marker ->
                val markerX = (
                    size.width * marker.progress.coerceIn(0f, 1f)
                ).coerceIn(
                    markerFrameInset,
                    (size.width - markerFrameInset).coerceAtLeast(markerFrameInset)
                )
                val markerBaseColor = color
                val halfTriangleWidth = 9.dp.toPx()
                val triangleHeight = 15.dp.toPx()
                val triangleLeft = (markerX - halfTriangleWidth).coerceIn(
                    markerFrameInset,
                    (
                        size.width - markerFrameInset - halfTriangleWidth * 2
                    ).coerceAtLeast(markerFrameInset)
                )
                val triangleRight = (
                    triangleLeft + halfTriangleWidth * 2
                ).coerceAtMost(size.width - markerFrameInset)
                val trianglePath = Path().apply {
                    moveTo(triangleLeft, markerTop)
                    lineTo(triangleRight, markerTop)
                    lineTo(markerX, markerTop + triangleHeight)
                    close()
                }
                drawPath(
                    path = trianglePath,
                    color = markerBaseColor,
                    style = Stroke(width = 2.dp.toPx())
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
    timelineDurationMs: Long,
    textMeasurer: androidx.compose.ui.text.TextMeasurer
) {
    val majorStepMs = rulerMajorStep(windowDurationMs)
    val minorStepMs = (majorStepMs / RULER_MINOR_DIVISIONS).coerceAtLeast(1L)
    val visibleTimelineStartMs = windowStartMs.coerceAtLeast(0L)
    val firstTickMs = (
        (visibleTimelineStartMs + minorStepMs - 1) / minorStepMs
    ) * minorStepMs
    val endMs = (windowStartMs + windowDurationMs).coerceAtMost(
        timelineDurationMs.coerceAtLeast(0L)
    )
    val textStyle = TextStyle(color = color.copy(alpha = 0.85f), fontSize = 9.sp)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(20.dp)
    ) {
        if (endMs < firstTickMs) return@Canvas
        val tickCount = ((endMs - firstTickMs) / minorStepMs)
            .toInt()
            .coerceAtMost(MAX_RULER_TICKS)
        val majorTickHeight = 7.dp.toPx()
        val minorTickHeight = 4.dp.toPx()
        val minimumLabelGap = 4.dp.toPx()
        var previousLabelRight = Float.NEGATIVE_INFINITY

        repeat(tickCount + 1) { index ->
            val timeMs = firstTickMs + index * minorStepMs
            if (timeMs <= endMs) {
                val position = (timeMs - windowStartMs).toFloat() / windowDurationMs
                val x = size.width * position
                val isMajorTick = timeMs % majorStepMs == 0L
                val tickHeight = if (isMajorTick) majorTickHeight else minorTickHeight
                drawLine(
                    color = color.copy(alpha = if (isMajorTick) 0.65f else 0.35f),
                    start = androidx.compose.ui.geometry.Offset(x, size.height - tickHeight),
                    end = androidx.compose.ui.geometry.Offset(x, size.height),
                    strokeWidth = 1.dp.toPx()
                )

                if (isMajorTick) {
                    val label = formatRulerTime(timeMs, majorStepMs)
                    val measured = textMeasurer.measure(AnnotatedString(label), textStyle)
                    val labelLeft = (x - measured.size.width / 2).coerceIn(
                        0f,
                        (size.width - measured.size.width).coerceAtLeast(0f)
                    )
                    if (labelLeft >= previousLabelRight + minimumLabelGap) {
                        drawText(
                            textLayoutResult = measured,
                            topLeft = androidx.compose.ui.geometry.Offset(
                                labelLeft,
                                (size.height - majorTickHeight - measured.size.height)
                                    .coerceAtLeast(0f)
                            )
                        )
                        previousLabelRight = labelLeft + measured.size.width
                    }
                }
            }
        }
    }
}

private fun rulerMajorStep(windowDurationMs: Long): Long = when {
    windowDurationMs <= 1_000L -> 100L
    windowDurationMs <= 2_500L -> 250L
    windowDurationMs <= 5_000L -> 500L
    windowDurationMs <= 15_000L -> 1_000L
    windowDurationMs <= 45_000L -> 5_000L
    windowDurationMs <= 120_000L -> 10_000L
    windowDurationMs <= 300_000L -> 30_000L
    else -> 60_000L
}

private fun formatRulerTime(timeMs: Long, stepMs: Long): String {
    val totalSeconds = (timeMs / 1_000L).coerceAtLeast(0L)
    val baseTime = "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
    if (stepMs >= 1_000L) return baseTime

    val milliseconds = (timeMs % 1_000L).coerceAtLeast(0L)
    val fraction = if (stepMs % 100L == 0L) {
        ".%01d".format(milliseconds / 100L)
    } else {
        ".%02d".format(milliseconds / 10L)
    }
    return baseTime + fraction
}

private const val MIN_WINDOW_MS = 500L
private const val MAX_WINDOW_MS = 600_000L
private const val AMPLITUDE_VISUAL_GAIN = 2.2f
private const val ZOOM_SENSITIVITY = 4.5
private const val MARKER_FRAME_INSET_DP = 3f
private const val MARKER_HIT_RADIUS_DP = 16.5f
private const val TRIANGLE_TOUCH_WIDTH_DP = 33
private const val TRIANGLE_TOUCH_HEIGHT_DP = 30
private const val DRAG_DEAD_ZONE_DP = 1.5f
private const val CURSOR_INTERVAL_OVERLAP_TOLERANCE_DP = 1.5f
private const val RULER_MINOR_DIVISIONS = 5L
private const val MAX_RULER_TICKS = 200

private enum class LongPressInterruption {
    Released,
    GestureChanged
}
