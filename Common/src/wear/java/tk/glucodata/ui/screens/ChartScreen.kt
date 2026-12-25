package tk.glucodata.ui.screens

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.horizontalScrollAxisRange
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.touchTargetAwareSize
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import java.util.Date
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.launch
import tk.glucodata.Applic
import tk.glucodata.CalibrationAccess
import tk.glucodata.CurrentDisplaySource
import tk.glucodata.GlucosePoint
import tk.glucodata.GlucoseChartGap
import tk.glucodata.chart.PredictionBand
import tk.glucodata.chart.UncertaintyBands
import tk.glucodata.data.prediction.GlucosePredictionPoint
import tk.glucodata.data.prediction.WearForecastAnchor
import tk.glucodata.GlucoseRangeColors
import tk.glucodata.ui.WearTracePalette
import tk.glucodata.ui.wearTracePalette
import tk.glucodata.ui.wellenTracePalette
import tk.glucodata.glucosecomplication.WellenDesign
import tk.glucodata.ui.chartCursorTraceColor
import tk.glucodata.ui.chartCursorFace
import tk.glucodata.ui.drawChartCursorGlyph
import tk.glucodata.GlucoseValuePlausibility
import tk.glucodata.Natives
import tk.glucodata.R
import tk.glucodata.SensorOwnershipRuntime
import tk.glucodata.UiRefreshBus
import tk.glucodata.WearJournalSync
import tk.glucodata.ui.WearGlucoseStore
import tk.glucodata.ui.WearPhoneForecast
import tk.glucodata.ui.WearPrediction
import tk.glucodata.ui.symbols.Symbols

internal val CHART_RANGES = intArrayOf(1, 3, 6, 12, 24, 72)
internal const val DEFAULT_DASHBOARD_RANGE_INDEX = 1

private const val HOUR_MS = 3_600_000L
// Matches the WearSync2 backfill horizon so panning can reach the
// oldest synced reading instead of stopping a day back.
private const val MAX_HISTORY_HOURS = 14 * 24
private const val RIGHT_GAP_FRACTION = 0.09f

/**
 * The most of the visible window the forecast may occupy. The horizon is set on
 * the phone and can be hours; without a cap a 3h view spent nearly half its
 * width on the future.
 */
private const val PREDICTION_MAX_FRACTION = 0.22f
private const val MIN_VIEWPORT_MS = 45 * 60_000L

internal fun plausibleRawValue(point: GlucosePoint, isMmol: Boolean): Float? =
    point.rawValue.takeIf {
        GlucoseValuePlausibility.isPlausibleDisplayValue(it, isMmol)
    }

internal data class ChartThresholds(val low: Float, val high: Float, val veryLow: Float, val veryHigh: Float)
internal data class CalibrationMark(val timestamp: Long, val value: Float)

/**
 * A second sensor's trace, drawn under the primary in its own colour as the
 * phone draws its peers. Only the lane the peer's view mode shows first is
 * drawn; the watch has no room for two lanes per sensor.
 */
internal data class WearPeerSeries(
    val sensorId: String,
    val points: List<GlucosePoint>,
    val useRaw: Boolean,
    val color: Color,
    val prediction: List<GlucosePredictionPoint> = emptyList(),
)

internal data class WearChartData(
    val points: List<GlucosePoint>,
    val calibrations: List<CalibrationMark>,
    val thresholds: ChartThresholds,
    val start: Long,
    val end: Long,
    val historyStart: Long,
    val isMmol: Boolean,
    /** Forward simulation of the auto lane; empty when switched off. */
    val prediction: List<GlucosePredictionPoint> = emptyList(),
    /** Forward simulation of the raw lane, for the modes that show it. */
    val predictionRaw: List<GlucosePredictionPoint> = emptyList(),
    /** The other selected sensors, in the phone's order. */
    val peers: List<WearPeerSeries> = emptyList(),
)

private fun thresholds(isMmol: Boolean): ChartThresholds {
    fun nativeOrDefault(value: () -> Float, fallback: Float) =
        runCatching(value).getOrNull()?.takeIf { it.isFinite() && it > 0f } ?: fallback
    return ChartThresholds(
        nativeOrDefault(Natives::targetlow, GlucoseRangeColors.defaultLow(isMmol)),
        nativeOrDefault(Natives::targethigh, GlucoseRangeColors.defaultHigh(isMmol)),
        nativeOrDefault(Natives::alarmverylow, GlucoseRangeColors.defaultVeryLow(isMmol)),
        nativeOrDefault(Natives::alarmveryhigh, GlucoseRangeColors.defaultVeryHigh(isMmol)),
    )
}

/**
 * Projects the shared snapshot onto a viewport. Pure: the reading of native and
 * Room happens once in [WearGlucoseStore], off the main thread, instead of here
 * on every range change, refresh and minute tick.
 */
internal fun chartDataFrom(
    snapshot: WearGlucoseStore.Snapshot,
    hours: Int,
    phoneForecasts: Map<String, WearPhoneForecast.Delivery>,
    journal: WearJournalSync.Journal,
): WearChartData {
    val now = System.currentTimeMillis()
    val duration = hours * HOUR_MS
    val start = now - duration
    val isMmol = snapshot.isMmol
    val historyStart = if (snapshot.isLoaded) snapshot.horizonStartMs else start
    val conversion = if (isMmol) 18.0182f else 1f
    val anchors = snapshot.anchors
    val marks = anchors.indices.step(3).mapNotNull { offset ->
        if (offset + 2 >= anchors.size) return@mapNotNull null
        CalibrationMark(anchors[offset + 2].toLong(), anchors[offset + 1].toFloat() / conversion)
            .takeIf { it.timestamp in historyStart..now && it.value.isFinite() && it.value > 0f }
    }
    val enabled = WearPrediction.isEnabled()
    fun projectLane(sensor: String?, points: List<GlucosePoint>, anchor: WearForecastAnchor?, raw: Boolean): List<GlucosePredictionPoint> {
        val latestTimestamp = points.lastOrNull()?.timestamp ?: 0L
        val delivery = sensor?.let(phoneForecasts::get)
        val readsLocally = runCatching { SensorOwnershipRuntime.readsLocally(sensor) }.getOrDefault(false)
        return WearPhoneForecast.projectLane(enabled, latestTimestamp, anchor, journal, delivery, now, readsLocally, raw) {
            runCatching {
                WearPrediction.forecast(points, isMmol, useRaw = raw)
                    .takeIf { it.firstOrNull()?.timestamp == latestTimestamp }.orEmpty()
            }.getOrDefault(emptyList())
        }
    }
    fun project(raw: Boolean) = projectLane(snapshot.sensorId, snapshot.points, snapshot.forecastAnchor, raw)
    val prediction = if (snapshot.viewMode == 1) emptyList() else project(false)
    val predictionRaw = if (snapshot.viewMode == 0) emptyList() else project(true)
    val peers = snapshot.peers.map { peer ->
        val projected = if (peer.points.size >= 2 && now - (peer.points.lastOrNull()?.timestamp ?: 0L)
            in 0..GlucoseChartGap.THRESHOLD_MS) {
            projectLane(peer.sensorId, peer.points, peer.forecastAnchor, peer.isRawMode)
        } else emptyList()
        WearPeerSeries(peer.sensorId, peer.points, peer.isRawMode, Color(peer.colorArgb), projected)
    }
    // The window reaches far enough forward to show the forecast, but no more
    // than PREDICTION_MAX_FRACTION of it: a two-hour horizon on a three-hour
    // view was giving the future 40% of the screen and squeezing the readings
    // that actually happened into the left half.
    val forecastEnd = maxOf(
        prediction.lastOrNull()?.timestamp ?: 0L,
        predictionRaw.lastOrNull()?.timestamp ?: 0L,
        peers.maxOfOrNull { it.prediction.lastOrNull()?.timestamp ?: 0L } ?: 0L,
    )
    val forecastRoom = (duration * PREDICTION_MAX_FRACTION).toLong()
    val end = maxOf(
        now + (duration * RIGHT_GAP_FRACTION).toLong(),
        minOf(forecastEnd, now + forecastRoom),
    )
    return WearChartData(
        snapshot.points, marks, thresholds(isMmol), start, end, historyStart, isMmol,
        prediction, predictionRaw, peers,
    )
}

/** Display geometry only: clip a forecast's line segments to the viewport.
 * Do not discard the final partially visible segment or extend past the model's
 * last calculated point. Both chart bounds and dashed paths use these points. */
internal data class ForecastPlotPoint(val timestamp: Long, val value: Float, val confidence: Float = Float.NaN)

internal fun visibleForecastPoints(
    series: List<GlucosePredictionPoint>, start: Long, end: Long,
): List<ForecastPlotPoint> {
    if (series.size < 2 || end <= start ||
        series.any { !it.value.isFinite() || it.value <= 0f } ||
        series.zipWithNext().any { (first, last) -> last.timestamp <= first.timestamp }
    ) return emptyList()
    return buildList {
        series.zipWithNext().forEach { (first, last) ->
            if (first.timestamp >= end || last.timestamp <= start) return@forEach
            val left = maxOf(start, first.timestamp)
            val right = minOf(end, last.timestamp)
            fun at(timestamp: Long): ForecastPlotPoint {
                val fraction = (timestamp - first.timestamp).toFloat() / (last.timestamp - first.timestamp)
                val confidence = when {
                    timestamp == first.timestamp -> first.confidence
                    timestamp == last.timestamp -> last.confidence
                    first.confidence in 0f..1f && last.confidence in 0f..1f ->
                        first.confidence + (last.confidence - first.confidence) * fraction
                    else -> Float.NaN
                }
                return ForecastPlotPoint(timestamp, first.value + (last.value - first.value) * fraction, confidence)
            }
            if (lastOrNull()?.timestamp != left) add(at(left))
            add(at(right))
        }
    }
}

/** Display the existing model confidence only when every plotted point has it.
 * The mirrored v1 reply intentionally carries NaN; never invent an envelope. */
internal fun forecastEnvelope(points: List<ForecastPlotPoint>, isMmol: Boolean): List<tk.glucodata.GlucoseUncertainty> {
    if (points.size < 2 || points.any { it.confidence !in 0f..1f }) return emptyList()
    val first = points.first()
    val band = PredictionBand(first.value, first.confidence, null, first.timestamp)
    return points.map { band.bounds(it.value, it.confidence, isMmol) }
}

/** Match the phone's one-hour distance from the live center. For a short
 * viewport, half its span is enough to mean the user has left the live view.
 * This gates the button only: a slight pan must not snap back to live. */
internal fun showWearBackToNow(followNow: Boolean, liveEnd: Long, start: Long, end: Long): Boolean {
    val span = (end - start).coerceAtLeast(MIN_VIEWPORT_MS)
    val threshold = minOf(HOUR_MS, span / 2)
    return !followNow && liveEnd - end >= threshold
}

/** Returning to live translates the viewport; it does not discard a manual zoom. */
internal fun liveViewportBounds(historyStart: Long, liveEnd: Long, duration: Long): Pair<Long, Long> {
    val available = (liveEnd - historyStart).coerceAtLeast(0L)
    val span = duration.coerceAtLeast(MIN_VIEWPORT_MS).coerceAtMost(available)
    return (liveEnd - span) to liveEnd
}

private fun clampedViewport(data: WearChartData, start: Long, end: Long): Pair<Long, Long> {
    val availableDuration = (data.end - data.historyStart).coerceAtLeast(MIN_VIEWPORT_MS)
    val duration = (end - start).coerceIn(MIN_VIEWPORT_MS, availableDuration)
    val clampedStart = start.coerceIn(data.historyStart, data.end - duration)
    return clampedStart to (clampedStart + duration)
}

@Composable
internal fun InteractiveWearChartPanel(
    modifier: Modifier = Modifier,
    initialRangeIndex: Int = 2,
    requestInitialFocus: Boolean = true,
    rangeIndexOverride: Int? = null,
    showRangeOverlay: Boolean = true,
    onRangeIndexChange: ((Int) -> Unit)? = null,
    onGestureOwnership: ((Boolean) -> Unit)? = null,
    /** Tapping the scrub chip acts on the reading it is showing. */
    onSelectedReadingClick: ((GlucosePoint) -> Unit)? = null,
    /** Draw trace, target band and grid in the Wellen ring palette. */
    wellen: Boolean = false,
    headlineTopPadding: androidx.compose.ui.unit.Dp = 3.dp,
) {
    var rangeIndex by remember { mutableIntStateOf(initialRangeIndex.coerceIn(CHART_RANGES.indices)) }
    LaunchedEffect(Unit) { WearGlucoseStore.start() }
    val storeSnapshot by WearGlucoseStore.snapshot.collectAsState()
    val context = LocalContext.current
    val journalSettings = remember(context) { WearJournalChartSettings(context) }
    val showJournal by journalSettings.visible.collectAsStateWithLifecycle(journalSettings.current())
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val journal by WearJournalSync.journal.collectAsStateWithLifecycle()
    val phoneForecasts by produceState<Map<String, WearPhoneForecast.Delivery>>(emptyMap(), context, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                WearPhoneForecast.collect(context) { value = it }
            } finally {
                value = emptyMap()
            }
        }
    }
    val isMmol = storeSnapshot.isMmol
    // The full mode, not a raw/auto boolean: collapsing it here meant the
    // second trace of auto+raw / raw+auto could never be drawn.
    val viewMode = storeSnapshot.viewMode
    val data = remember(storeSnapshot, rangeIndex, phoneForecasts, journal) {
        chartDataFrom(storeSnapshot, CHART_RANGES[rangeIndex], phoneForecasts, journal)
    }
    var viewportStart by remember { mutableLongStateOf(data.start) }
    var viewportEnd by remember { mutableLongStateOf(data.end) }
    // Whether the viewport is parked at "now" and should follow new readings, or
    // the user has panned back and should be left where they put it.
    var followNow by remember { mutableStateOf(true) }
    var customZoom by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<GlucosePoint?>(null) }
    val requester = remember { FocusRequester() }
    val timeFormat = remember(context) { DateFormat.getTimeFormat(context) }

    fun resetViewport(nextData: WearChartData = data) {
        viewportStart = nextData.start
        viewportEnd = nextData.end
        followNow = true
        customZoom = false
        selected = null
    }

    fun returnToNow(nextData: WearChartData = data) {
        if (customZoom) {
            liveViewportBounds(nextData.historyStart, nextData.end, viewportEnd - viewportStart).let {
                viewportStart = it.first
                viewportEnd = it.second
            }
        } else {
            viewportStart = nextData.start
            viewportEnd = nextData.end
        }
        followNow = true
        selected = null
    }

    fun zoomViewport(zoomFactor: Float, focusFraction: Float = 0.5f) {
        val oldDuration = (viewportEnd - viewportStart).coerceAtLeast(1L)
        val maxDuration = data.end - data.historyStart
        val duration = (oldDuration / zoomFactor).toLong().coerceIn(MIN_VIEWPORT_MS, maxDuration)
        val focus = viewportStart + (oldDuration * focusFraction).toLong()
        val start = focus - (duration * focusFraction).toLong()
        clampedViewport(data, start, start + duration).let {
            viewportStart = it.first
            viewportEnd = it.second
        }
        if (viewportEnd - viewportStart != oldDuration) customZoom = true
        followNow = abs(viewportEnd - data.end) < 2 * 60_000L
        selected = null
    }

    // Picking a wider range needs history that deep; anything shorter draws from
    // what is already loaded.
    LaunchedEffect(rangeIndex) {
        WearGlucoseStore.ensureHorizon(CHART_RANGES[rangeIndex] * HOUR_MS * 2)
        resetViewport(data)
    }
    LaunchedEffect(rangeIndexOverride) {
        rangeIndexOverride?.let { rangeIndex = it.coerceIn(CHART_RANGES.indices) }
    }
    // New data shifts "now": follow it while parked at the right edge, otherwise
    // just keep the panned viewport inside the available range.
    LaunchedEffect(data.start, data.end) {
        if (followNow) {
            if (customZoom) {
                liveViewportBounds(data.historyStart, data.end, viewportEnd - viewportStart).let {
                    viewportStart = it.first
                    viewportEnd = it.second
                }
            } else {
                viewportStart = data.start
                viewportEnd = data.end
            }
        } else {
            clampedViewport(data, viewportStart, viewportEnd).let {
                viewportStart = it.first
                viewportEnd = it.second
            }
        }
    }
    LaunchedEffect(Unit) {
        if (requestInitialFocus) requester.requestFocus()
    }

    val primaryRaw = viewMode == 1 || viewMode == 3
    val showSecondary = viewMode == 2 || viewMode == 3
    val selectedSensors = tk.glucodata.ui.WearSensorSelection.selected()
    val pickedPrimary = tk.glucodata.SensorVisuals.colorOverrideArgb(storeSnapshot.sensorId)
    val identityPrimary = pickedPrimary ?: tk.glucodata.ui.WearSensorSelection
        .colorOf(storeSnapshot.sensorId).takeIf { selectedSensors.size > 1 }
    val tracePalette = if (wellen) wellenTracePalette() else wearTracePalette(
        MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.onSurfaceVariant,
        identityPrimary?.let { Color(it) }, pickedPrimary != null,
    )
    val neutralLineColor = tracePalette.inRange
    val lineColor = data.points.lastOrNull()?.let {
        rangeColor(
            if (primaryRaw) plausibleRawValue(it, isMmol) ?: it.value else it.value,
            isMmol,
            neutralLineColor,
        )
    } ?: neutralLineColor
    val gridColor = if (wellen) Color(WellenDesign.CHROME).copy(alpha = 0.12f)
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.13f)
    val labelColor = if (wellen) Color(WellenDesign.LABEL) else MaterialTheme.colorScheme.onSurfaceVariant
    val targetColor = if (wellen) Color(WellenDesign.IN_RANGE) else Color(GlucoseRangeColors.inRange(true))
    val selectionColor = if (wellen) Color(WellenDesign.CHROME) else MaterialTheme.colorScheme.primary

    Box(
        modifier
            .onRotaryScrollEvent { event ->
                zoomViewport(if (event.verticalScrollPixels < 0f) 1.16f else 1f / 1.16f)
                true
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    requester.requestFocus()
                    var hasPressedPointers: Boolean
                    do {
                        hasPressedPointers = awaitPointerEvent().changes.any { it.pressed }
                    } while (hasPressedPointers)
                }
            }
            .focusRequester(requester)
            .focusable(),
    ) {
            WearChart(
                data = data,
                journalEntries = remember(journal, showJournal, viewportStart, viewportEnd) {
                    visibleJournalEntries(journal, showJournal, viewportStart, viewportEnd)
                },
                viewportStart = viewportStart,
                viewportEnd = viewportEnd,
                lineColor = lineColor,
                neutralColor = neutralLineColor,
                tracePalette = tracePalette,
                rawColor = labelColor.copy(alpha = 0.52f),
                primaryRaw = primaryRaw,
                showSecondary = showSecondary,
                peerNeutralColor = labelColor,
                targetColor = targetColor,
                gridColor = gridColor,
                labelColor = labelColor,
                selected = selected,
                selectionColor = selectionColor,
                formatTime = { timeFormat.format(Date(it)) },
                onSelect = { selected = it },
                // Tapping the selected reading again clears it, which is the way
                // out of scrubbing and what brings the range chip back.
                onToggleSelect = { picked ->
                    selected = picked?.takeIf { it.timestamp != selected?.timestamp }
                },
                onViewportChange = { start, end ->
                    val oldDuration = viewportEnd - viewportStart
                    clampedViewport(data, start, end).let {
                        viewportStart = it.first
                        viewportEnd = it.second
                    }
                    if (viewportEnd - viewportStart != oldDuration) customZoom = true
                    // Panning to the loaded edge pulls in more history, so the
                    // deep horizon is read only when someone goes looking for it.
                    followNow = abs(viewportEnd - data.end) < 2 * 60_000L
                    if (viewportStart <= data.historyStart + HOUR_MS) {
                        WearGlucoseStore.ensureHorizon(
                            (System.currentTimeMillis() - viewportStart) * 2,
                        )
                    }
                    selected = null
                },
                onReset = { resetViewport() },
                onGestureOwnership = onGestureOwnership,
                modifier = Modifier.fillMaxSize().padding(top = 24.dp, bottom = 8.dp),
            )
            // Only historical viewports need this action. Same icon and
            // localized label as the phone dashboard; the small tonal control
            // overlays the right edge, so neither the plot nor range chip moves.
            if (showWearBackToNow(followNow, data.end, viewportStart, viewportEnd)) {
                FilledTonalIconButton(
                    onClick = {
                        returnToNow()
                    },
                    modifier = Modifier.align(Alignment.CenterEnd)
                        .offset(x = 3.dp)
                        .touchTargetAwareSize(24.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(
                        imageVector = Symbols.LastPageFilled,
                        contentDescription = stringResource(R.string.chart_back_to_now),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            // The selected reading's time takes the range chip's place: same
            // pill, same spot, so the swap costs no layout and the bottom is
            // never left holding two chips in the one gap between axis labels.
            val scrubbed = selected
            if (scrubbed != null) {
                WearChartChip(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp),
                ) {
                    Text(
                        timeFormat.format(Date(scrubbed.timestamp)),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            } else if (showRangeOverlay) {
                WearChartRangeChip(
                    rangeIndex = rangeIndex,
                    onChoose = { index ->
                        if (rangeIndex == index) resetViewport()
                        else {
                            rangeIndex = index
                            onRangeIndexChange?.invoke(index)
                        }
                    },
                    onGestureOwnership = onGestureOwnership ?: {},
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp),
                )
            }
            // The value butts straight against the bottom of the host's header,
            // so it sits in the band the hero already occupies rather than out
            // over the trace. It tracks the cursor horizontally; the selection
            // line is what actually ties it to a reading.
            scrubbed?.let { point ->
                val dvs = tk.glucodata.ui.DisplayValueResolver.resolve(
                    autoValue = point.value,
                    rawValue = point.rawValue,
                    viewMode = viewMode,
                    isMmol = isMmol,
                )
                val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
                val onSurface = MaterialTheme.colorScheme.onSurface
                WearChartChip(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = headlineTopPadding)
                        .then(
                            onSelectedReadingClick?.let { act ->
                                Modifier.pointerInput(point.timestamp) {
                                    detectTapGestures { act(point) }
                                }
                            } ?: Modifier,
                        )
                        .cursorAnchored(
                            fraction = (point.timestamp - viewportStart).toFloat() /
                                (viewportEnd - viewportStart).toFloat().coerceAtLeast(1f),
                            edgeInset = 16.dp,
                        ),
                ) {
                    Text(
                        tk.glucodata.ui.buildGlucoseString(
                            dvs = dvs,
                            primaryColor = onSurface,
                            secondaryColor = onSurfaceVariant.copy(alpha = 0.75f),
                            unitColor = onSurfaceVariant.copy(alpha = 0.6f),
                            tertiaryColor = onSurfaceVariant.copy(alpha = 0.5f),
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                    )
                }
            }
            if (data.points.isEmpty()) {
                Text(
                    stringResource(R.string.nodata),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
    }
}

/**
 * The chart's chip shell: the tonal pill the range control already used, reused
 * so the scrub readouts read as the same family rather than as loose text.
 */
@Composable
private fun WearChartChip(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * Centres this element on [fraction] of the parent's width — the cursor's
 * position — and keeps it wholly on screen.
 *
 * The phone can let its scrub card hang off the plot and rely on the margins.
 * A round watch has no margins: a chip centred on a cursor near either end
 * disappears under the bezel, so it is clamped to [edgeInset] instead, which
 * leaves the selection line to say precisely which reading is meant.
 */
private fun Modifier.cursorAnchored(fraction: Float, edgeInset: Dp): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minWidth = 0))
        if (!constraints.hasBoundedWidth) {
            return@layout layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
        }
        val parentWidth = constraints.maxWidth
        val inset = edgeInset.roundToPx()
        val centred = (parentWidth * fraction.coerceIn(0f, 1f)).toInt() - placeable.width / 2
        val minX = inset.coerceAtMost((parentWidth - placeable.width).coerceAtLeast(0))
        val maxX = (parentWidth - placeable.width - inset).coerceAtLeast(minX)
        // Span the full width so the chip's own bounds stay inside this node
        // rather than being drawn outside a narrow one.
        layout(parentWidth, placeable.height) {
            placeable.placeRelative(centred.coerceIn(minX, maxX), 0)
        }
    }

/** A deliberate short hold reveals/arms the shortcut. Honor a longer
 * system long-press timeout when the user has configured one. */
internal fun chartRangeHoldTimeout(systemTimeoutMillis: Long): Long =
    if (systemTimeoutMillis > 500L) systemTimeoutMillis else minOf(280L, systemTimeoutMillis)

/** Relative drag is deliberately bounded, never wraps at the shortest/longest range. */
internal fun draggedChartRange(start: Int, deltaPx: Float, stepPx: Float): Int =
    if (!deltaPx.isFinite() || stepPx <= 0f) start.coerceIn(CHART_RANGES.indices)
    else (start + (deltaPx / stepPx).toInt()).coerceIn(CHART_RANGES.indices)

@Composable
private fun chartRangeLabel(index: Int): String {
    val hours = CHART_RANGES[index.coerceIn(CHART_RANGES.indices)]
    return if (hours >= 48) stringResource(R.string.dashboard_range_days, hours / 24)
    else stringResource(R.string.dashboard_range_hours, hours)
}

/** The six direct choices appear over the chart, without resizing it. */
private object ChartRangePopupPosition : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset(
        ((windowSize.width - popupContentSize.width) / 2).coerceAtLeast(0),
        (anchorBounds.bottom - popupContentSize.height).coerceIn(
            0, (windowSize.height - popupContentSize.height).coerceAtLeast(0),
        ),
    )
}

@Composable
internal fun WearChartRangeChip(
    rangeIndex: Int,
    onChoose: (Int) -> Unit,
    onGestureOwnership: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    var adjusting by remember { mutableStateOf(false) }
    val currentRange by rememberUpdatedState(rangeIndex)
    val choose by rememberUpdatedState(onChoose)
    val ownership by rememberUpdatedState(onGestureOwnership)
    val haptic = LocalHapticFeedback.current
    val currentHaptic by rememberUpdatedState(haptic)
    val label = chartRangeLabel(rangeIndex)
    val description = stringResource(R.string.chart_limits_title)
    // Keep the familiar pill visually small, with an accessible target around it.
    // The delay allows vertical list scrolling to win before the hold; only
    // after a deliberate hold does this control own the drag.
    Box(
        modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "$description, $label"
                onClick { expanded = true; true }
                onLongClick { expanded = true; true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val startIndex = currentRange
                    val origin = down.position
                    down.consume()
                    val tap = withTimeoutOrNull(chartRangeHoldTimeout(viewConfiguration.longPressTimeoutMillis)) {
                        waitForUpOrCancellation()?.let { it.consume(); true } ?: false
                    }
                    if (tap == true) {
                        expanded = true
                    } else if (tap == null) {
                        var changed = false
                        var lastIndex = startIndex
                        adjusting = true
                        ownership(true)
                        currentHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    if (!changed) expanded = true
                                    break
                                }
                                val next = draggedChartRange(startIndex, change.position.x - origin.x, 23.dp.toPx())
                                if (next != lastIndex) {
                                    choose(next)
                                    lastIndex = next
                                    changed = true
                                    currentHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                change.consume()
                            }
                        } finally {
                            adjusting = false
                            ownership(false)
                        }
                    }
                }
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        // The hints are drawn beside the pill, outside its *measured* bounds.
        // They do not shift the chart or extend the pointer target. A finger
        // covers the current pill but not the neighboring range labels.
        val hasPrevious = adjusting && rangeIndex > CHART_RANGES.indices.first
        val hasNext = adjusting && rangeIndex < CHART_RANGES.indices.last
        Layout(
            content = {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (adjusting) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .background(
                            if (adjusting) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                            CircleShape,
                        )
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
                if (hasPrevious) ChartRangeDragHint("‹  " + chartRangeLabel(rangeIndex - 1))
                if (hasNext) ChartRangeDragHint(chartRangeLabel(rangeIndex + 1) + "  ›")
            },
        ) { measurables, constraints ->
            val pill = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
            val hintConstraints = Constraints()
            val previous = if (hasPrevious) measurables[1].measure(hintConstraints) else null
            val next = if (hasNext) measurables[if (hasPrevious) 2 else 1].measure(hintConstraints) else null
            val gap = 4.dp.roundToPx()
            layout(pill.width, pill.height) {
                previous?.place(-previous.width - gap, (pill.height - previous.height) / 2)
                next?.place(pill.width + gap, (pill.height - next.height) / 2)
                pill.place(0, 0)
            }
        }
        if (expanded) {
            Popup(
                popupPositionProvider = ChartRangePopupPosition,
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true),
            ) {
                Column(
                    Modifier
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(24.dp))
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CHART_RANGES.indices.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            row.forEach { index ->
                                val active = index == rangeIndex
                                Button(
                                    onClick = { expanded = false; choose(index) },
                                    modifier = Modifier.size(48.dp).semantics { selected = active },
                                    colors = if (active) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                                    contentPadding = PaddingValues(0.dp),
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(chartRangeLabel(index), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartRangeDragHint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        modifier = Modifier
            .clearAndSetSemantics { }
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f), CircleShape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

private fun currentWearViewMode(): Int {
    val sensor = tk.glucodata.ui.WearSensorSelection.resolve()
    return CurrentDisplaySource.resolveViewModeForSensor(sensor).coerceIn(0, 3)
}

