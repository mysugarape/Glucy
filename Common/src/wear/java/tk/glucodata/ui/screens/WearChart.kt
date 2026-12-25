package tk.glucodata.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.horizontalScrollAxisRange
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import kotlin.math.abs
import kotlin.math.ceil
import tk.glucodata.GlucosePoint
import tk.glucodata.chart.UncertaintyBands
import tk.glucodata.data.prediction.GlucosePredictionPoint
import tk.glucodata.ui.WearTracePalette
import tk.glucodata.ui.wearTracePalette
import tk.glucodata.ui.chartCursorTraceColor
import tk.glucodata.ui.chartCursorFace
import tk.glucodata.ui.drawChartCursorGlyph
import tk.glucodata.R
import tk.glucodata.WearJournalSync

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectChartTransforms(
    onOwnership: (Boolean) -> Unit = {},
    onTransform: (centroid: Offset, pan: Offset, zoom: Float) -> Unit,
) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var accumulatedPan = Offset.Zero
        var chartOwnsGesture = false
        // Ownership pauses the parent list's scrolling, so it must be released
        // on every exit from this loop: a missed release left the whole screen
        // unscrollable until the app was restarted.
        try {
            while (true) {
                val event = awaitPointerEvent()
                val pressedCount = event.changes.count { it.pressed }
                if (pressedCount == 0) break
                if (!chartOwnsGesture && event.changes.any { it.isConsumed }) break

                val pan = event.calculatePan()
                val zoom = event.calculateZoom()
                accumulatedPan += pan
                if (!chartOwnsGesture) {
                    // A thumb drag on a round screen is never purely horizontal,
                    // so the chart takes a mostly sideways drag; a clearly
                    // vertical one is left to the list.
                    val dx = abs(accumulatedPan.x)
                    val dy = abs(accumulatedPan.y)
                    val pastSlop = accumulatedPan.getDistance() > viewConfiguration.touchSlop * 0.5f
                    if (pastSlop && dy > dx * 1.2f) break
                    chartOwnsGesture = pressedCount >= 2 || (pastSlop && dx >= dy)
                    if (chartOwnsGesture) onOwnership(true)
                }
                if (chartOwnsGesture) {
                    onTransform(event.calculateCentroid(), pan, zoom)
                    event.changes.forEach { change ->
                        if (change.positionChanged()) change.consume()
                    }
                }
            }
        } finally {
            if (chartOwnsGesture) onOwnership(false)
        }
    }
}

private fun pointAtLive(
    x: Float,
    width: Int,
    start: Long,
    end: Long,
    points: List<GlucosePoint>,
): GlucosePoint? {
    if (width <= 0) return null
    val timestamp = start + ((x / width) * (end - start)).toLong()
    return points.minByOrNull { abs(it.timestamp - timestamp) }
}

@Composable
internal fun WearChart(
    data: WearChartData,
    journalEntries: List<WearJournalSync.Entry> = emptyList(),
    onGestureOwnership: ((Boolean) -> Unit)? = null,
    viewportStart: Long = data.start,
    viewportEnd: Long = data.end,
    lineColor: Color,
    /** The in-range trace tone. Must not be range-derived, or the banding
     *  paints every in-range stretch with whatever the newest reading is. */
    neutralColor: Color = lineColor,
    tracePalette: WearTracePalette = wearTracePalette(neutralColor, neutralColor, null, false),
    rawColor: Color = Color.Transparent,
    primaryRaw: Boolean = false,
    showSecondary: Boolean = false,
    /** What peer colours are toned down toward, as the phone tones its peers. */
    peerNeutralColor: Color = Color.Gray,
    targetColor: Color,
    gridColor: Color,
    labelColor: Color,
    selected: GlucosePoint?,
    selectionColor: Color,
    formatTime: (Long) -> String,
    /** Drag scrubbing: follows the finger, always selects what is under it. */
    onSelect: (GlucosePoint?) -> Unit,
    /** Tap: selects, or clears when the tapped reading is already selected. */
    onToggleSelect: (GlucosePoint?) -> Unit,
    onViewportChange: ((Long, Long) -> Unit)? = null,
    onReset: (() -> Unit)? = null,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val journalChipSurface = MaterialTheme.colorScheme.surfaceContainerHigh
    val journalChipInk = MaterialTheme.colorScheme.onSurface
    val cursorSurface = MaterialTheme.colorScheme.background
    val cursorRim = lerp(cursorSurface, MaterialTheme.colorScheme.onSurface, 0.85f)
    val cursorGuide = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    val markerLabels = remember(journalEntries, context, locale) {
        val number = java.text.NumberFormat.getNumberInstance(locale).apply {
            maximumFractionDigits = 3
            isGroupingUsed = false
        }
        journalEntries.map { entry ->
            val amount = entry.amount.takeIf { it.isFinite() && it > 0f }?.let { number.format(it.toDouble()) }
            when (entry.type) {
                WearJournalSync.TYPE_INSULIN -> amount?.let { context.getString(R.string.unit_insulin_value, it) }
                    ?: context.getString(R.string.journal_type_insulin)
                WearJournalSync.TYPE_CARBS -> amount?.let { context.getString(R.string.unit_carbs_value, it) }
                    ?: context.getString(R.string.journal_type_food)
                WearJournalSync.TYPE_FINGERSTICK -> context.getString(R.string.journal_type_fingerstick)
                WearJournalSync.TYPE_ACTIVITY -> context.getString(R.string.journal_type_activity)
                else -> context.getString(R.string.journal_type_note)
            }
        }
    }
    val selectedState = rememberUpdatedState(selected)
    val viewportPoints = remember(data.points, viewportStart, viewportEnd) {
        data.points.filter { it.timestamp in viewportStart..viewportEnd }
    }
    val viewportPeers = remember(data.peers, viewportStart, viewportEnd) {
        data.peers.map { peer ->
            peer.copy(points = peer.points.filter { it.timestamp in viewportStart..viewportEnd })
        }
    }
    fun pointAt(x: Float, width: Int): GlucosePoint? {
        if (width <= 0) return null
        val timestamp = viewportStart + ((x / width) * (viewportEnd - viewportStart)).toLong()
        return viewportPoints.minByOrNull { abs(it.timestamp - timestamp) }
    }
    // The pointerInput keys must not contain the viewport: it changes on every
    // frame of a pan, which tore down and restarted the gesture detector
    // mid-drag. Each touch then moved the chart once and waited for a fresh
    // touch slop, which is why panning crawled. The handlers read the live
    // viewport through state instead, so the detector survives the gesture.
    val liveStart = rememberUpdatedState(viewportStart)
    val liveEnd = rememberUpdatedState(viewportEnd)
    val livePoints = rememberUpdatedState(viewportPoints)
    val gestures = if (onViewportChange == null) {
        Modifier
    } else {
        Modifier
            // Reports horizontal scroll so the window's swipe-to-dismiss leaves sideways pans to the chart.
            .semantics {
                horizontalScrollAxisRange = ScrollAxisRange(value = { 0.5f }, maxValue = { 1f })
            }
            .pointerInput(Unit) {
                detectChartTransforms(onOwnership = onGestureOwnership ?: {}) { centroid, pan, zoom ->
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val start = liveStart.value
                    val oldDuration = (liveEnd.value - start).coerceAtLeast(1L)
                    val duration = (oldDuration / zoom).toLong().coerceAtLeast(1L)
                    val focusFraction = (centroid.x / width).coerceIn(0f, 1f)
                    val focus = start + (oldDuration * focusFraction).toLong()
                    val zoomedStart = focus - (duration * focusFraction).toLong()
                    val panMillis = (-(pan.x / width) * duration).toLong()
                    onViewportChange(zoomedStart + panMillis, zoomedStart + panMillis + duration)
                }
            }
            .pointerInput(Unit) {
                // Scrubbing holds gesture ownership for its whole duration, the
                // same lever panning uses. Without it the parent list kept its
                // scrolling live, so dragging the finger down off the curve
                // pushed the whole screen away mid-scrub.
                val ownership = onGestureOwnership ?: {}
                var owned = false
                fun release() {
                    if (owned) {
                        owned = false
                        ownership(false)
                    }
                }
                // Ownership must survive every exit, cancellation included: the
                // pan path carries the same guard because a leaked claim leaves
                // the screen unscrollable until the app is restarted.
                try {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            owned = true
                            ownership(true)
                            onSelect(pointAtLive(it.x, size.width, liveStart.value, liveEnd.value, livePoints.value))
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            onSelect(pointAtLive(change.position.x, size.width, liveStart.value, liveEnd.value, livePoints.value))
                        },
                        onDragEnd = { release() },
                        onDragCancel = { release() },
                    )
                } finally {
                    release()
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { onReset?.invoke() },
                    // Only a tap toggles. Routing the drag through the same
                    // callback made scrubbing flicker: the nearest reading stays
                    // the same across many pixels of travel, and every repeat
                    // read as "tapped the selected one again" and cleared it.
                    onTap = { onToggleSelect(pointAt(it.x, size.width)) },
                )
            }
    }
    Box(
        modifier.then(gestures).drawWithCache {
            val floor = if (data.isMmol) 2.2f else 40f
            // Fit the value range to the visible data, not the alarm limits —
            // forcing veryLow..veryHigh into view squashed a flat curve into a
            // sliver. Threshold/target lines simply clip when out of range.
            fun primaryValue(point: GlucosePoint) =
                if (primaryRaw) plausibleRawValue(point, data.isMmol) ?: point.value else point.value
            var minValue = viewportPoints.minOfOrNull(::primaryValue) ?: data.thresholds.low
            var maxValue = viewportPoints.maxOfOrNull(::primaryValue) ?: data.thresholds.high
            val minSpan = if (data.isMmol) 3f else 54f
            if (maxValue - minValue < minSpan) {
                val mid = (maxValue + minValue) / 2f
                minValue = mid - minSpan / 2f
                maxValue = mid + minSpan / 2f
            }
            if (showSecondary) {
                viewportPoints.forEach { point ->
                    val value = if (primaryRaw) point.value else plausibleRawValue(point, data.isMmol)
                    if (value != null && value.isFinite() && value > 0f) {
                        minValue = minOf(minValue, value)
                        maxValue = maxOf(maxValue, value)
                    }
                }
            }
            // A peer that sits outside the primary's range is still on the
            // chart, so the range fits both — the phone fits every series.
            viewportPeers.forEach { peer ->
                peer.points.forEach { point ->
                    val value = if (peer.useRaw) plausibleRawValue(point, data.isMmol) else point.value
                    if (value != null && value.isFinite() && value > 0f) {
                        minValue = minOf(minValue, value)
                        maxValue = maxOf(maxValue, value)
                    }
                }
            }
            fun forecastFor(raw: Boolean) = if (raw) data.predictionRaw else data.prediction
            // Only the lanes actually drawn may stretch the range.
            val drawnForecasts = buildList {
                add(forecastFor(primaryRaw))
                if (showSecondary) add(forecastFor(!primaryRaw))
                data.peers.forEach { add(it.prediction) }
            }
            drawnForecasts.forEach { series ->
                visibleForecastPoints(series, viewportStart, viewportEnd).forEach { point ->
                    minValue = minOf(minValue, point.value)
                    maxValue = maxOf(maxValue, point.value)
                }
            }
            // The phone includes the actual model confidence envelope in the
            // primary lane's range; mirrored v1 replies have no such data.
            val primaryForecastPoints = visibleForecastPoints(forecastFor(primaryRaw), viewportStart, viewportEnd)
            val primaryEnvelope = forecastEnvelope(primaryForecastPoints, data.isMmol)
            primaryEnvelope.forEach {
                minValue = minOf(minValue, it.lower)
                maxValue = maxOf(maxValue, it.upper)
            }
            val padding = ((maxValue - minValue) * 0.12f).coerceAtLeast(if (data.isMmol) 0.4f else 8f)
            minValue = (minValue - padding).coerceAtLeast(floor)
            maxValue += padding
            val valueRange = (maxValue - minValue).coerceAtLeast(0.1f)
            val timeRange = (viewportEnd - viewportStart).toFloat().coerceAtLeast(1f)
            val plotTop = 8.dp.toPx()
            val markerPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 9.sp.toPx()
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            }
            // Journal labels overlay the plot: they never affect its geometry or the data range.
            val plotBottom = (size.height - 10.dp.toPx()).coerceAtLeast(plotTop + 1f)
            val plotHeight = plotBottom - plotTop
            fun x(time: Long) = ((time - viewportStart).toFloat() / timeRange) * size.width
            fun y(value: Float) = plotBottom - ((value - minValue) / valueRange) * plotHeight

            val markerHeight = (markerPaint.fontMetrics.descent - markerPaint.fontMetrics.ascent) + 3.dp.toPx()
            val markerEdge = 12.dp.toPx()
            val markerAnchors = journalEntries.map { entry ->
                Offset(x(entry.timestampMs), journalEventY(entry, plotTop, plotBottom, 4.dp.toPx()))
            }
            // Capture exactly the segments this chart draws, separately for
            // each measured lane and forecast. Missing raw points must break
            // the same segments as the path, not join independent traces.
            val traceObstacles = if (markerAnchors.isNotEmpty()) ArrayList<JournalTraceSegment>() else null

            fun buildCurve(raw: Boolean, series: List<GlucosePoint> = viewportPoints): Path {
                val curve = Path()
                var previous: Offset? = null
                series.forEach { point ->
                    val value = if (raw) plausibleRawValue(point, data.isMmol) else point.value
                    if (value == null || !value.isFinite() || value <= 0f) {
                        previous = null
                    } else {
                        val current = Offset(x(point.timestamp), y(value))
                        val last = previous
                        if (last == null) {
                            curve.moveTo(current.x, current.y)
                        } else {
                            val controlX = (last.x + current.x) / 2f
                            curve.cubicTo(controlX, last.y, controlX, current.y, current.x, current.y)
                        }
                        traceObstacles?.add(JournalTraceSegment(last ?: current, current, curved = true))
                        previous = current
                    }
                }
                return curve
            }

            val curve = buildCurve(primaryRaw)
            val secondaryCurve = if (showSecondary) buildCurve(!primaryRaw) else null
            // Peers are toned toward neutral and drawn thinner, under the
            // primary, the way the phone's chart keeps its peers legible
            // without competing with the main trace.
            fun peerPalette(peer: WearPeerSeries) = wearTracePalette(
                neutralColor, peerNeutralColor, peer.color, picked = false, peer = true,
            )
            fun peerTone(peer: WearPeerSeries): Color = peerPalette(peer).inRange
            fun bandStops(palette: WearTracePalette) = tk.glucodata.ui.GlucoseChartBands.verticalStops(
                veryHigh = palette.veryHigh,
                high = palette.high,
                inRange = palette.inRange,
                low = palette.low,
                veryLow = palette.veryLow,
                yVeryHigh = y(data.thresholds.veryHigh),
                yHigh = y(data.thresholds.high),
                yLow = y(data.thresholds.low),
                yVeryLow = y(data.thresholds.veryLow),
                chartHeightPx = size.height,
                fadePx = 6.dp.toPx(),
            )
            fun bandBrush(stops: List<Pair<Float, Color>>) = stops.takeIf { it.isNotEmpty() }?.let {
                Brush.verticalGradient(*it.toTypedArray(), startY = 0f, endY = size.height)
            }
            val peerCurves = viewportPeers.mapNotNull { peer ->
                if (peer.points.size < 2) return@mapNotNull null
                val palette = peerPalette(peer)
                Triple(buildCurve(peer.useRaw, peer.points), palette.inRange, bandBrush(bandStops(palette)))
            }
            val mainCursorStops = bandStops(tracePalette)
            val curveBrush = bandBrush(mainCursorStops)
            // Drawn dashed and dimmed, so it never reads as measured data. One
            // path per lane on show: the phone forecasts every series it draws,
            // and a raw trace with no forecast beside a projected auto one reads
            // as the raw lane having stopped.
            fun addForecastCurve(path: Path, points: List<Offset>, moveToFirst: Boolean, recordTrace: Boolean = false) {
                val first = points.firstOrNull() ?: return
                if (moveToFirst) path.moveTo(first.x, first.y) else path.lineTo(first.x, first.y)
                var last = first
                // Match the phone's display smoothing without changing any forecast sample.
                for (index in 1 until points.lastIndex) {
                    val current = points[index]
                    val next = points[index + 1]
                    val end = Offset((current.x + next.x) / 2f, (current.y + next.y) / 2f)
                    path.quadraticTo(current.x, current.y, end.x, end.y)
                    if (recordTrace) traceObstacles?.add(JournalTraceSegment(last, end, curved = false, quadraticControl = current))
                    last = end
                }
                if (points.size > 1) {
                    val end = points.last()
                    path.lineTo(end.x, end.y)
                    if (recordTrace) traceObstacles?.add(JournalTraceSegment(last, end, curved = false))
                }
            }
            data class ForecastDrawing(val path: Path, val startX: Float, val endX: Float)
            fun forecastPath(series: List<GlucosePredictionPoint>): ForecastDrawing? {
                val points = visibleForecastPoints(series, viewportStart, viewportEnd)
                if (points.size < 2) return null
                val offsets = points.map { Offset(x(it.timestamp), y(it.value)) }
                val path = Path().apply { addForecastCurve(this, offsets, true, recordTrace = true) }
                return ForecastDrawing(path, offsets.first().x, offsets.last().x)
            }
            val predictionPath = forecastPath(forecastFor(primaryRaw))
            val predictionSecondaryPath =
                if (showSecondary) forecastPath(forecastFor(!primaryRaw)) else null
            val peerPredictionPaths = data.peers.mapNotNull { peer ->
                forecastPath(peer.prediction)?.let { it to peerTone(peer) }
            }
            val envelopePath = if (primaryEnvelope.size >= 2) Path().apply {
                addForecastCurve(this, primaryForecastPoints.zip(primaryEnvelope).map { (point, band) ->
                    Offset(x(point.timestamp), y(band.upper))
                }, true)
                addForecastCurve(this, primaryForecastPoints.zip(primaryEnvelope).asReversed().map { (point, band) ->
                    Offset(x(point.timestamp), y(band.lower))
                }, false)
                close()
            } else null
            fun forecastBrush(drawing: ForecastDrawing, color: Color, primary: Boolean) = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to color.copy(alpha = if (primary) 0.58f else 0.38f),
                    0.55f to color.copy(alpha = if (primary) 0.38f else 0.24f),
                    1f to color.copy(alpha = 0.10f),
                ),
                startX = drawing.startX, endX = maxOf(drawing.startX + 1f, drawing.endX),
            )
            val markerPlacements = layoutJournalMarkers(
                markerAnchors,
                markerLabels.map { markerPaint.measureText(it) + 9.dp.toPx() },
                markerHeight,
                Rect(markerEdge, plotTop, (size.width - markerEdge).coerceAtLeast(markerEdge), plotBottom),
                4.dp.toPx(),
                traceObstacles.orEmpty(),
            )
            val predictionDash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
            fun forecastStroke(width: Dp) = Stroke(
                width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = predictionDash,
            )
            val calibrationDrops = data.calibrations.mapNotNull { mark ->
                if (mark.timestamp !in viewportStart..viewportEnd) return@mapNotNull null
                val center = Offset(x(mark.timestamp), y(mark.value))
                Path().apply {
                    moveTo(center.x, center.y - 6.dp.toPx())
                    cubicTo(center.x - 5.dp.toPx(), center.y, center.x - 4.dp.toPx(), center.y + 5.dp.toPx(), center.x, center.y + 5.dp.toPx())
                    cubicTo(center.x + 4.dp.toPx(), center.y + 5.dp.toPx(), center.x + 5.dp.toPx(), center.y, center.x, center.y - 6.dp.toPx())
                    close()
                }
            }
            val textPaint = android.graphics.Paint().apply {
                color = android.graphics.Color.argb((labelColor.alpha * 255).toInt(), (labelColor.red * 255).toInt(), (labelColor.green * 255).toInt(), (labelColor.blue * 255).toInt())
                textSize = 9.dp.toPx()
                textAlign = android.graphics.Paint.Align.CENTER
                isAntiAlias = true
            }
            val yStep = if (data.isMmol) 2f else 50f
            val yLabels = buildList {
                var value = ceil(minValue / yStep) * yStep
                while (value < maxValue) { add(value); value += yStep }
            }
            val yLabelTexts = yLabels.map { value -> value to formatWearGlucose(value, data.isMmol) }
            val bandColor = targetColor.copy(alpha = 0.06f)
            val quarterTimes = longArrayOf(
                viewportStart + (viewportEnd - viewportStart) / 4,
                viewportStart + (viewportEnd - viewportStart) * 3 / 4,
            )
            val quarterLabels = quarterTimes.map { timestamp -> timestamp to formatTime(timestamp) }
            onDrawBehind {
                val bandTop = y(data.thresholds.high)
                val bandBottom = y(data.thresholds.low)
                drawRect(bandColor, Offset(0f, bandTop), Size(size.width, bandBottom - bandTop))
                yLabelTexts.forEach { (value, text) ->
                    val lineY = y(value)
                    drawLine(gridColor, Offset(0f, lineY), Offset(size.width, lineY), 1f)
                    textPaint.textAlign = android.graphics.Paint.Align.LEFT
                    drawContext.canvas.nativeCanvas.drawText(text, 14.dp.toPx(), lineY - 2.dp.toPx(), textPaint)
                }
                quarterLabels.forEach { (timestamp, text) ->
                    val lineX = x(timestamp)
                    drawLine(gridColor, Offset(lineX, 0f), Offset(lineX, size.height), 1f)
                    textPaint.textAlign = android.graphics.Paint.Align.CENTER
                    drawContext.canvas.nativeCanvas.drawText(text, lineX, size.height - 2.dp.toPx(), textPaint)
                }
                envelopePath?.let {
                    drawPath(it, neutralColor.copy(alpha = UncertaintyBands.FORECAST_ALPHA))
                }
                peerPredictionPaths.forEach { (drawing, tone) ->
                    drawPath(drawing.path, forecastBrush(drawing, tone, false), style = forecastStroke(1.4.dp))
                }
                predictionSecondaryPath?.let {
                    drawPath(it.path, forecastBrush(it, rawColor, false), style = forecastStroke(1.2.dp))
                }
                predictionPath?.let {
                    drawPath(it.path, forecastBrush(it, peerNeutralColor, true), style = forecastStroke(1.8.dp))
                }
                secondaryCurve?.let { drawPath(it, rawColor, style = Stroke(1.35.dp.toPx())) }
                peerCurves.forEach { (path, tone, brush) ->
                    val stroke = Stroke(1.8.dp.toPx())
                    if (brush != null) drawPath(path, brush, style = stroke)
                    else drawPath(path, tone, style = stroke)
                }
                if (viewportPoints.size >= 2) {
                    val stroke = Stroke(2.6.dp.toPx())
                    if (curveBrush != null) drawPath(curve, curveBrush, style = stroke)
                    else drawPath(curve, lineColor, style = stroke)
                }
                // Phone-style event dots retain their exact recorded time;
                // a short stem connects a neutral label to the actual anchor.
                markerPlacements.forEachIndexed { index, placement ->
                    val tone = journalMarkerColor(journalEntries[index].type)
                    val anchor = placement.anchor
                    placement.chip?.let { chip ->
                        val end = journalStemEnd(anchor, chip, inset = 0.5.dp.toPx())
                        drawLine(tone.copy(alpha = 0.55f), anchor, end, strokeWidth = 0.8.dp.toPx())
                        val topLeft = Offset(chip.left, chip.top)
                        val chipSize = Size(chip.width, chip.height)
                        val corner = CornerRadius(chip.height / 2f)
                        drawRoundRect(journalChipSurface.copy(alpha = 0.9f), topLeft, chipSize, corner)
                        drawRoundRect(tone.copy(alpha = 0.35f), topLeft, chipSize, corner, style = Stroke(0.7.dp.toPx()))
                        markerPaint.color = journalChipInk.toArgb()
                        val metrics = markerPaint.fontMetrics
                        val baseline = chip.center.y - (metrics.ascent + metrics.descent) / 2f
                        drawContext.canvas.nativeCanvas.drawText(markerLabels[index], chip.center.x, baseline, markerPaint)
                    }
                    drawCircle(tone, 2.2.dp.toPx(), anchor)
                }
                calibrationDrops.forEach { drawPath(it, selectionColor) }
                selectedState.value?.takeIf { it.timestamp in viewportStart..viewportEnd }?.let {
                    val sx = x(it.timestamp)
                    val value = primaryValue(it)
                    val sy = y(value)
                    drawLine(cursorGuide, Offset(sx, 0f), Offset(sx, size.height), 1.dp.toPx())
                    if (value.isFinite() && value > 0f && sy.isFinite()) {
                        val paint = chartCursorTraceColor(mainCursorStops, sy / size.height, neutralColor)
                        val band = if (value in data.thresholds.low..data.thresholds.high) bandColor else Color.Transparent
                        drawChartCursorGlyph(Offset(sx, sy), 4.5.dp.toPx(),
                            chartCursorFace(paint, cursorSurface, band), cursorRim, cursorSurface)
                    }
                }
            }
        },
    )
}
