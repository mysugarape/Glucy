package tk.glucodata.ui.screens

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tk.glucodata.CurrentDisplaySource
import tk.glucodata.DisplayDataState
import tk.glucodata.GlucosePoint
import tk.glucodata.Natives
import tk.glucodata.NotificationHistorySource
import tk.glucodata.NotificationMultiSensorSource
import tk.glucodata.R
import tk.glucodata.UiRefreshBus
import tk.glucodata.WearJournalSync
import tk.glucodata.data.journal.WearJournalIobDisplay
import tk.glucodata.glucosecomplication.WellenDesign
import tk.glucodata.glucosecomplication.bundledFaceTargets
import tk.glucodata.glucosecomplication.wellenPaletteFor
import tk.glucodata.sensorReadingAge
import tk.glucodata.ui.CockpitListItem
import tk.glucodata.ui.WearGlucoseStore
import tk.glucodata.ui.components.TrendArrowCanvas
import tk.glucodata.ui.symbols.Symbols
import tk.glucodata.ui.theme.Cockpit
import tk.glucodata.ui.theme.PlexDataCondensed

private const val TICK_MS = 30_000L

// Wellen glass surface for the empty and sensor cards (see docs/wear-wellen-tile-main.md).
private val HudHeroTop = Color(0xFF1A2638)

// Resolved for the selection's primary, not for whatever native calls current:
// with two sensors syncing the latter changed with every chunk.
private fun currentSnapshot(): CurrentDisplaySource.Snapshot? =
    runCatching {
        CurrentDisplaySource.resolveCurrent(
            preferredSensorId = tk.glucodata.ui.WearSensorSelection.resolve(),
        )
    }.getOrNull()

private fun sensorPresent(): Boolean = runCatching {
    Natives.activeSensors()?.isNotEmpty() == true
}.getOrDefault(false)

/**
 * The band colour for an alarm's value, or null while it is in range so the
 * caller keeps its own neutral tone. An alarm is worth colouring outright —
 * unlike the routine readouts, which follow the phone's value-colour setting.
 */
internal fun glucoseColor(snapshot: CurrentDisplaySource.Snapshot): Color? =
    tk.glucodata.ui.WearGlucoseColors.bandColorOrNull(snapshot.primaryValue, snapshot.isMmol)

/** The lane a view mode shows first, which is what a colour rule must judge. */
internal fun primaryLaneValue(point: GlucosePoint, viewMode: Int): Float =
    if (viewMode == 1 || viewMode == 3) {
        point.rawValue.takeIf { it.isFinite() && it > 0f } ?: point.value
    } else {
        point.value
    }

/**
 * Trend velocity for each of [rows], measured over the ~35 minutes of [history]
 * leading up to that reading — the same window the hero uses, so a row's arrow
 * and the hero's agree on the newest reading.
 *
 * The sweep itself is in tk.glucodata.TrendWindows, where it can be tested;
 * the wear source set is not on the unit-test classpath.
 */
internal fun rowVelocities(
    history: List<GlucosePoint>,
    rows: List<GlucosePoint>,
    useRaw: Boolean,
    isMmol: Boolean,
): Map<Long, Float> = tk.glucodata.TrendWindows.velocities(history, rows, useRaw, isMmol)

internal fun trendArrow(rate: Float): String = runCatching {
    when (Natives.getxDripTrendName(rate)) {
        "DoubleUp" -> "↑↑"
        "SingleUp" -> "↑"
        "FortyFiveUp" -> "↗"
        "Flat" -> "→"
        "FortyFiveDown" -> "↘"
        "SingleDown" -> "↓"
        "DoubleDown" -> "↓↓"
        else -> ""
    }
}.getOrDefault("")

/**
 * Cockpit HUD main screen.
 *
 * Ground gradient with a state-tinted glow, then floating glass layers:
 * hero card (state badge, huge value, trend arrow, delta, range rail),
 * chart card, metric pills, sensor capsule with a life ring. Below the
 * first viewport the readings, History and Menu keep their function.
 */
@Composable
fun MainScreen(
    onOpenMenu: () -> Unit,
    onOpenReadings: () -> Unit,
    onCalibrateReading: (GlucosePoint) -> Unit = {},
    onAddJournalAt: ((GlucosePoint) -> Unit)? = null,
) {
    var snapshot by remember { mutableStateOf(currentSnapshot()) }
    var revision by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var chartRangeIndex by remember { mutableIntStateOf(DEFAULT_DASHBOARD_RANGE_INDEX) }
    var chartOwnsDrag by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        WearGlucoseStore.start()
        launch {
            UiRefreshBus.revision.collect {
                revision = it
                snapshot = currentSnapshot()
                now = System.currentTimeMillis()
            }
        }
        while (true) { delay(TICK_MS); snapshot = currentSnapshot(); now = System.currentTimeMillis() }
    }

    // Readings come from the shared snapshot: the home list used to run its own
    // main-thread history read on every refresh, on top of the chart's.
    val storeSnapshot by WearGlucoseStore.snapshot.collectAsState()
    val isMmol = storeSnapshot.isMmol
    val viewMode = storeSnapshot.viewMode
    val recent = remember(storeSnapshot) { WearGlucoseStore.recent(count = 4) }
    val newestReading = recent.firstOrNull()
    val deltaContext = LocalContext.current
    val deltaSettings = remember(deltaContext) { tk.glucodata.settings.DisplayDeltaSettings(deltaContext) }
    val deltaState by deltaSettings.state.collectAsState(tk.glucodata.settings.DisplayDeltaSettings.State())
    val showDelta = deltaState.wearEnabled
    val deltaText by androidx.compose.runtime.key(storeSnapshot, deltaState, isMmol) {
        androidx.compose.runtime.produceState("") {
            value = ""
            if (showDelta && newestReading != null && !storeSnapshot.sensorId.isNullOrBlank()) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val history = NotificationHistorySource.getDisplayHistory(
                        newestReading.timestamp - 20 * 60_000L, isMmol, storeSnapshot.sensorId
                    )
                    tk.glucodata.DisplayDeltaSource.format(
                        true, history, storeSnapshot.sensorId, newestReading.timestamp, viewMode, isMmol,
                        deltaState.intervalMinutes,
                        System.currentTimeMillis(), tk.glucodata.Notify.glucosetimeout
                    )
                }
            }
        }
    }
    // One pass over the shared history gives every row its own arrow, instead of
    // each row walking the snapshot again on the main thread.
    val velocities = remember(storeSnapshot, recent, isMmol) {
        rowVelocities(storeSnapshot.readings, recent, storeSnapshot.isRawMode, isMmol)
    }
    val rowPeers = remember(storeSnapshot, recent, isMmol) {
        readingPeers(recent, storeSnapshot.peers, isMmol)
    }
    val primaryIdentity = remember(storeSnapshot.sensorId, storeSnapshot.peers) {
        if (storeSnapshot.peers.isEmpty()) null
        else tk.glucodata.ui.WearSensorSelection.colorOf(storeSnapshot.sensorId)
    }
    // The other shown sensors' newest readings, for the metric pills.
    val peerReadings = remember(storeSnapshot, isMmol, now / TICK_MS) {
        peerReadings(storeSnapshot.peers, isMmol, now)
    }

    val journal by WearJournalSync.journal.collectAsState()
    val journalSettings = remember(deltaContext) { WearJournalChartSettings(deltaContext) }
    val showJournal by journalSettings.visible.collectAsState(journalSettings.current())
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val journalActivity = remember(journal, showJournal, now / 60_000L, locale) {
        if (!showJournal || !journal.enabled || journal.entries.none {
                !it.pending && it.type in WearJournalSync.TYPE_INSULIN..WearJournalSync.TYPE_CARBS
            }) null
        else WearJournalIobDisplay.activeOnly(journal, System.currentTimeMillis(), locale)
            .takeUnless { it.isEmpty }
    }

    val listFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { listFocusRequester.requestFocus() }
    }
    ScreenScaffold(timeText = { TimeText() }) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind { hudBackdrop() },
        ) {
            ScalingLazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(listFocusRequester),
                contentPadding = PaddingValues(top = 36.dp, bottom = 26.dp),
                userScrollEnabled = !chartOwnsDrag,
            ) {
                item {
                    val snap = snapshot
                    val status = DisplayDataState.resolve(
                        sensorPresent = sensorPresent() || snap != null || newestReading != null,
                        currentTimestampMillis = newestReading?.timestamp ?: 0L,
                        latestHistoryTimestampMillis = 0L,
                        nowMillis = now,
                    )
                    Column(Modifier.padding(horizontal = 2.dp)) {
                        if (newestReading != null && status.isFresh) {
                            WellenHeroDial(
                                point = newestReading,
                                isMmol = isMmol,
                                viewMode = viewMode,
                                stale = status.isStale,
                                velocity = velocities[newestReading.timestamp] ?: 0f,
                                deltaText = if (showDelta) deltaText else "",
                                ageText = sensorReadingAge(now, newestReading.timestamp).format(deltaContext),
                                onClick = { onCalibrateReading(newestReading) },
                            )
                            Spacer(Modifier.height(2.dp))
                            HudChartCard(
                                chartRangeIndex = chartRangeIndex,
                                onRangeIndexChange = { chartRangeIndex = it },
                                onGestureOwnership = { chartOwnsDrag = it },
                                onCalibrateReading = onCalibrateReading,
                            )
                            Spacer(Modifier.height(6.dp))
                            HudMetrics(
                                activity = journalActivity,
                                peers = peerReadings,
                                onPeerClick = { tk.glucodata.ui.WearSensorSelection.makePrimary(it) },
                            )
                            Spacer(Modifier.height(6.dp))
                            HudSensorCard(
                                sensorId = snap?.sensorId,
                                revision = revision,
                                now = now,
                            )
                        } else {
                            HudEmptyCard(
                                text = when {
                                    status.isStale && peerReadings.isNotEmpty() ->
                                        NotificationMultiSensorSource.UNAVAILABLE_VALUE + " " +
                                            sensorReadingAge(now, status.latestTimestampMillis).format(deltaContext)
                                    status.isStale -> tk.glucodata.Notify.staleReadingStatus(status.latestTimestampMillis)
                                    status.kind == DisplayDataState.Kind.NO_SENSOR -> stringResource(R.string.no_sensor_title)
                                    else -> stringResource(R.string.nodata)
                                },
                            )
                            Spacer(Modifier.height(9.dp))
                            HudMetrics(
                                activity = journalActivity,
                                peers = peerReadings,
                                onPeerClick = { tk.glucodata.ui.WearSensorSelection.makePrimary(it) },
                            )
                            Spacer(Modifier.height(9.dp))
                            HudSensorCard(
                                sensorId = snap?.sensorId,
                                revision = revision,
                                now = now,
                            )
                        }
                    }
                }
                if (recent.isNotEmpty()) {
                    item {
                        HudSectionLabel(
                            text = stringResource(R.string.readings),
                            modifier = Modifier.padding(horizontal = 18.dp),
                        )
                    }
                    items(recent, key = { it.timestamp }) { point ->
                        ReadingRow(
                            point = point,
                            isMmol = isMmol,
                            viewMode = viewMode,
                            velocity = velocities[point.timestamp] ?: 0f,
                            peers = rowPeers[point.timestamp].orEmpty(),
                            primaryColorArgb = primaryIdentity,
                            // Tapping a reading acts on that reading, as on the
                            // phone: it calibrates against it, or edits the
                            // calibration it already carries.
                            onClick = { onCalibrateReading(point) },
                            onAddJournal = onAddJournalAt
                                ?.takeIf { ReadingActions.journalAvailable() }
                                ?.let { add -> { add(point) } },
                            modifier = Modifier.padding(horizontal = 15.dp),
                        )
                    }
                    // The phone puts History under the readings; same here.
                    item {
                        Box(Modifier.padding(horizontal = 15.dp, vertical = 2.dp)) {
                            CockpitListItem(
                                title = stringResource(R.string.historyname),
                                icon = Symbols.HistoryFilled,
                                onClick = onOpenReadings,
                            )
                        }
                    }
                }
                item {
                    HudMenuButton(
                        text = stringResource(R.string.wear_menu_title),
                        onClick = onOpenMenu,
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

/** Wellen Amber ground: night-blue field, blue halo, dot raster and wave lines. */
private fun DrawScope.hudBackdrop() {
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to Color(WellenDesign.FIELD_TOP),
                0.42f to Color(WellenDesign.FIELD_MID),
                1f to Color(WellenDesign.FIELD_DEEP),
            ),
            center = Offset(size.width * 0.36f, size.height * 0.12f),
            radius = maxOf(size.width, size.height) * 1.15f,
        ),
    )
    val heroCenter = Offset(size.width / 2f, size.height * 0.27f)
    val haloRadius = size.width * 0.9f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x2E3B8CD4), Color.Transparent),
            center = heroCenter,
            radius = haloRadius,
        ),
        radius = haloRadius,
        center = heroCenter,
    )
    val step = 15.dp.toPx()
    val dot = Color(0xFFA9D2FF).copy(alpha = 0.10f)
    val dotRadius = 0.9.dp.toPx()
    var y = step / 2f
    while (y < size.height) {
        var x = step / 2f
        while (x < size.width) {
            drawCircle(color = dot, radius = dotRadius, center = Offset(x, y))
            x += step
        }
        y += step
    }
    val wave = Path().apply {
        moveTo(0f, size.height * 0.52f)
        cubicTo(size.width * 0.22f, size.height * 0.49f, size.width * 0.32f, size.height * 0.50f, size.width * 0.48f, size.height * 0.535f)
        cubicTo(size.width * 0.66f, size.height * 0.57f, size.width * 0.78f, size.height * 0.565f, size.width, size.height * 0.515f)
    }
    drawPath(
        path = wave,
        brush = Brush.horizontalGradient(
            listOf(Color(0x008FC7FF), Color(0x2E8FC7FF), Color(0x008FC7FF)),
            startX = 0f,
            endX = size.width,
        ),
        style = Stroke(1.6.dp.toPx()),
    )
    val wave2 = Path().apply {
        moveTo(0f, size.height * 0.80f)
        cubicTo(size.width * 0.24f, size.height * 0.77f, size.width * 0.36f, size.height * 0.79f, size.width * 0.52f, size.height * 0.815f)
        cubicTo(size.width * 0.68f, size.height * 0.84f, size.width * 0.82f, size.height * 0.835f, size.width, size.height * 0.805f)
    }
    drawPath(
        path = wave2,
        color = Color(0xFF8FC7FF).copy(alpha = 0.09f),
        style = Stroke(1.2.dp.toPx()),
    )
}

/** Sweep stops of the Wellen ring in Compose colours, rotated to the arc start at draw time. */
private fun wellenSweepStops(): Array<Pair<Float, Color>> {
    val colors = ArrayList<Int>()
    val positions = ArrayList<Float>()
    colors += WellenDesign.ringStops.first().second
    positions += 0f
    for ((k, color) in WellenDesign.ringStops) {
        val position = ((k + 0.23f) / 1.88f).coerceIn(0f, 1f) * (WellenDesign.ARC_SWEEP / 360f)
        if (positions.last() == position) {
            colors[colors.lastIndex] = color
        } else {
            colors += color
            positions += position
        }
    }
    colors += WellenDesign.ringStops.last().second
    positions += 1f
    return Array(positions.size) { index -> positions[index] to Color(colors[index]) }
}

/** Alpha of the dial's quiet dot raster at a radius in 450 px design units. */
private fun wellenDotFade(radius: Float): Float {
    val stops = floatArrayOf(0f, 0.45f, 0.66f, 0.86f, 1f)
    val alphas = floatArrayOf(0.30f, 0.42f, 0.95f, 0.92f, 0.22f)
    val t = (radius / 225f).coerceIn(0f, 1f)
    for (i in 1 until stops.size) {
        if (t <= stops[i]) {
            val u = (t - stops[i - 1]) / (stops[i] - stops[i - 1])
            return alphas[i - 1] + (alphas[i] - alphas[i - 1]) * u
        }
    }
    return alphas.last()
}

/**
 * Glass surfaces share one frame: rounded gradient body, light top edge border.
 */
private fun Modifier.hudGlass(shape: RoundedCornerShape, top: Color, bottom: Color): Modifier =
    this
        .clip(shape)
        .background(Brush.verticalGradient(listOf(top, bottom)))
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f)),
            ),
            shape = shape,
        )

/**
 * Wellen Amber hero: the same night-blue field, dot raster, spectrum ring,
 * Reiter marker, state pill, reading, trend arrow, unit, age pill and limit
 * labels the watch face draws. Tapping the value still calibrates.
 */
@Composable
private fun WellenHeroDial(
    point: GlucosePoint,
    isMmol: Boolean,
    viewMode: Int,
    stale: Boolean,
    velocity: Float,
    deltaText: String,
    ageText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryValue = remember(point.value, point.rawValue, viewMode) {
        primaryLaneValue(point, viewMode)
    }
    val dvs = remember(point.timestamp, point.value, point.rawValue, viewMode, isMmol) {
        tk.glucodata.ui.DisplayValueResolver.resolve(
            autoValue = point.value,
            rawValue = point.rawValue,
            viewMode = viewMode,
            isMmol = isMmol,
        )
    }
    val targets = remember(isMmol) {
        val low = runCatching { Natives.targetlow() }.getOrDefault(Float.NaN)
        val high = runCatching { Natives.targethigh() }.getOrDefault(Float.NaN)
        bundledFaceTargets(isMmol, low, high)
    }
    val low = targets.low
    val high = targets.high
    val value = primaryValue.takeIf { it.isFinite() && it > 0f }
    val palette = remember(stale, value, low, high) {
        wellenPaletteFor(reading = !stale, value = value, low = low, high = high)
    }
    val stateLabel = when {
        stale || value == null -> ""
        value > high -> stringResource(R.string.high_range)
        value < low -> stringResource(R.string.low_range)
        else -> stringResource(R.string.in_range)
    }
    val secondLane = dvs.secondaryStr ?: dvs.tertiaryStr
    val paletteFill = Color(palette.pillFill)
    val paletteStroke = Color(palette.pillStroke)
    val paletteDot = Color(palette.pillDot)
    val paletteInk = Color(palette.pillInk)
    val paletteArrow = Color(palette.arrow)
    val unitText = if (isMmol) "MMOL/L" else "MG/DL"

    Box(
        modifier = modifier.fillMaxWidth().height(224.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.size(224.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = size.minDimension / WellenDesign.FIELD
            val c = Offset(WellenDesign.CENTER_X * s, WellenDesign.CENTER_Y * s)

            // Night-blue field, halo and core glow from the Wellen backdrop.
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color(WellenDesign.FIELD_TOP),
                        0.42f to Color(WellenDesign.FIELD_MID),
                        1f to Color(WellenDesign.FIELD_DEEP),
                    ),
                    center = Offset(153f * s, 90f * s),
                    radius = 430f * s,
                ),
                radius = 225f * s,
                center = Offset(225f * s, 225f * s),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color(0x002B6DA8),
                        0.40f to Color(0x002B6DA8),
                        0.76f to Color(0x2B3B8CD4),
                        1f to Color(0x0003060C),
                    ),
                    center = Offset(225f * s, 216f * s),
                    radius = 225f * s,
                ),
                radius = 225f * s,
                center = Offset(225f * s, 216f * s),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color(0x4D2C6FAE),
                        0.55f to Color(0x1A1B4878),
                        1f to Color(0x000A1A2E),
                    ),
                    center = Offset(225f * s, 235f * s),
                    radius = 195f * s,
                ),
                radius = 195f * s,
                center = Offset(225f * s, 235f * s),
            )
            drawCircle(
                color = Color(WellenDesign.CHROME).copy(alpha = 14f / 255f),
                radius = 204f * s,
                center = c,
                style = Stroke(1f * s),
            )

            // Quiet dot raster: twenty rings, odd rings offset by half a step.
            val dotColor = Color(0xFFA9D2FF)
            for (ring in 0 until 20) {
                val radius = 15f + 10.5f * ring
                val count = maxOf(10, (2.0 * Math.PI * radius / 9.42).roundToInt())
                val offset = if (ring % 2 == 0) 0f else 180f / count
                val alpha = 0.40f * wellenDotFade(radius)
                for (i in 0 until count) {
                    val a = Math.toRadians((offset + i * 360f / count).toDouble())
                    val x = c.x + radius * s * kotlin.math.cos(a).toFloat()
                    val y = c.y + radius * s * kotlin.math.sin(a).toFloat()
                    drawCircle(dotColor.copy(alpha = alpha), radius = 0.95f * s, center = Offset(x, y))
                }
            }

            // Faceted ring: dark channel, spectrum sweep gradient with soft glow, hairlines.
            val ringR = WellenDesign.RING_RADIUS * s
            val arcTopLeft = Offset(c.x - ringR, c.y - ringR)
            val arcSize = Size(ringR * 2f, ringR * 2f)
            drawArc(
                color = Color(0xFF081525).copy(alpha = 235f / 255f),
                startAngle = WellenDesign.ARC_START,
                sweepAngle = WellenDesign.ARC_SWEEP,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(27f * s, cap = StrokeCap.Round),
            )
            val sweep = Brush.sweepGradient(*wellenSweepStops(), center = c)
            rotate(degrees = WellenDesign.ARC_START, pivot = c) {
                drawArc(
                    brush = sweep,
                    startAngle = 0f,
                    sweepAngle = WellenDesign.ARC_SWEEP,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    alpha = 0.34f,
                    style = Stroke(24f * s, cap = StrokeCap.Round),
                )
                drawArc(
                    brush = sweep,
                    startAngle = 0f,
                    sweepAngle = WellenDesign.ARC_SWEEP,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(17f * s, cap = StrokeCap.Round),
                )
            }
            fun hairline(radius: Float, color: Int, alpha: Float) {
                val r = radius * s
                drawArc(
                    color = Color(color).copy(alpha = alpha),
                    startAngle = WellenDesign.ARC_START,
                    sweepAngle = WellenDesign.ARC_SWEEP,
                    useCenter = false,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(1.1f * s, cap = StrokeCap.Round),
                )
            }
            hairline(188.1f, 0xFF9FCBF2.toInt(), 77f / 255f)
            hairline(171.9f, WellenDesign.CHROME, 36f / 255f)

            fun polar(angle: Float, radius: Float): Offset {
                val rad = Math.toRadians(angle.toDouble())
                return Offset(
                    c.x + radius * s * kotlin.math.cos(rad).toFloat(),
                    c.y + radius * s * kotlin.math.sin(rad).toFloat(),
                )
            }
            val minorTick = Color(0xFFCFE6FB).copy(alpha = 82f / 255f)
            val majorTick = Color(0xFFE3F2FF).copy(alpha = 158f / 255f)
            var tickAngle = 160
            while (tickAngle <= 380) {
                if (tickAngle != 240) {
                    val major = tickAngle % 30 == 0
                    drawLine(
                        color = if (major) majorTick else minorTick,
                        start = polar(tickAngle.toFloat(), if (major) 190.5f else 191.5f),
                        end = polar(tickAngle.toFloat(), if (major) 197.2f else 195.2f),
                        strokeWidth = (if (major) 1.6f else 1.1f) * s,
                        cap = StrokeCap.Round,
                    )
                }
                tickAngle += 10
            }
            val targetTick = Color(0xFFF4FBFF).copy(alpha = 217f / 255f)
            listOf(low, high).forEach { limit ->
                drawLine(
                    color = targetTick,
                    start = polar(WellenDesign.angle(limit, low, high), 171.8f),
                    end = polar(WellenDesign.angle(limit, low, high), 189.8f),
                    strokeWidth = 2.2f * s,
                    cap = StrokeCap.Round,
                )
            }

            // Reiter marker: glowing capsule with rim and bright core on the ring band.
            if (value != null && !stale) {
                val markerAngle = WellenDesign.angle(value, low, high)
                val markerStart = markerAngle - WellenDesign.MARKER_HALF_SWEEP
                val markerSweep = WellenDesign.MARKER_HALF_SWEEP * 2f
                drawArc(
                    color = Color(palette.glow).copy(alpha = 107f / 255f),
                    startAngle = markerStart,
                    sweepAngle = markerSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(WellenDesign.MARKER_GLOW_WIDTH * s, cap = StrokeCap.Round),
                )
                drawArc(
                    color = Color(palette.capsule),
                    startAngle = markerStart,
                    sweepAngle = markerSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(WellenDesign.MARKER_CAPSULE_WIDTH * s, cap = StrokeCap.Round),
                )
                drawArc(
                    color = Color(palette.core),
                    startAngle = markerStart,
                    sweepAngle = markerSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(WellenDesign.MARKER_CORE_WIDTH * s, cap = StrokeCap.Round),
                )
            }

            // Wave glow lines of the Wellen backdrop.
            val wave = Path().apply {
                moveTo(74f * s, 299f * s)
                cubicTo(128f * s, 283f * s, 160f * s, 286f * s, 225f * s, 299f * s)
                cubicTo(290f * s, 312f * s, 322f * s, 312f * s, 376f * s, 296f * s)
            }
            drawPath(
                path = wave,
                brush = Brush.horizontalGradient(
                    listOf(Color(0x008FC7FF), Color(0x388FC7FF), Color(0x008FC7FF)),
                    startX = 74f * s,
                    endX = 376f * s,
                ),
                style = Stroke(2f * s),
            )
            val wave2 = Path().apply {
                moveTo(96f * s, 315f * s)
                cubicTo(148f * s, 301f * s, 178f * s, 303f * s, 225f * s, 313f * s)
                cubicTo(272f * s, 323f * s, 302f * s, 322f * s, 354f * s, 311f * s)
            }
            drawPath(
                path = wave2,
                color = Color(WellenDesign.CHROME).copy(alpha = 23f / 255f),
                style = Stroke(1.4f * s),
            )
            val wave3 = Path().apply {
                moveTo(132f * s, 86f * s)
                cubicTo(162f * s, 100f * s, 190f * s, 101f * s, 225f * s, 88f * s)
                cubicTo(260f * s, 75f * s, 288f * s, 76f * s, 318f * s, 90f * s)
            }
            drawPath(
                path = wave3,
                color = Color(WellenDesign.CHROME).copy(alpha = 18f / 255f),
                style = Stroke(1.4f * s),
            )
        }

        // Readout, pill, unit and age sit inside the ring like on the watch face.
        Column(
            modifier = Modifier.width(196.dp).offset(y = (-10).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (stateLabel.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(paletteFill)
                        .border(1.dp, paletteStroke, RoundedCornerShape(999.dp))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(5.dp).clip(CircleShape).background(paletteDot))
                    Text(
                        text = stateLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            lineHeight = 10.sp,
                            letterSpacing = 0.9.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = paletteInk,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 5.dp),
                    )
                }
                Spacer(Modifier.height(2.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = dvs.primaryStr,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onClick)
                        .padding(horizontal = 2.dp),
                    fontFamily = PlexDataCondensed,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (secondLane != null) 46.sp else 58.sp,
                    lineHeight = if (secondLane != null) 50.sp else 62.sp,
                    color = if (stale) Color(WellenDesign.DIM) else Color(WellenDesign.INK),
                    maxLines = 1,
                )
                TrendArrowCanvas(
                    velocity = velocity,
                    pulseKey = point.timestamp,
                    modifier = Modifier.size(28.dp),
                    color = paletteArrow,
                )
            }
            if (deltaText.isNotEmpty() || secondLane != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (deltaText.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(WellenDesign.PILL_SURFACE).copy(alpha = 0.72f))
                                .border(1.dp, Color(WellenDesign.CHROME).copy(alpha = 0.26f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Δ",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 8.sp),
                                color = Color(WellenDesign.CHROME),
                                maxLines = 1,
                            )
                            Text(
                                text = deltaText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 8.5.sp),
                                color = Color(WellenDesign.AGE_INK),
                                maxLines = 1,
                                modifier = Modifier.padding(start = 2.dp),
                            )
                        }
                    }
                    if (secondLane != null) {
                        Text(
                            text = secondLane,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = Color(WellenDesign.LABEL),
                            maxLines = 1,
                            modifier = Modifier.padding(start = if (deltaText.isNotEmpty()) 5.dp else 0.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = unitText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = Color(WellenDesign.UNIT_INK),
                maxLines = 1,
            )
            if (ageText.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = ageText,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(WellenDesign.PILL_SURFACE))
                        .border(1.dp, Color(WellenDesign.CHROME).copy(alpha = 0.30f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp),
                    color = Color(WellenDesign.AGE_INK),
                    maxLines = 1,
                )
            }
        }

        // Target limit labels beside the ring.
        Text(
            text = formatWearGlucose(low, isMmol),
            modifier = Modifier.align(Alignment.TopStart).offset(x = 19.dp, y = 112.dp).width(36.dp),
            fontFamily = PlexDataCondensed,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            color = Color(WellenDesign.LIMIT_INK),
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Text(
            text = formatWearGlucose(high, isMmol),
            modifier = Modifier.align(Alignment.TopStart).offset(x = 147.dp, y = 37.dp).width(36.dp),
            fontFamily = PlexDataCondensed,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            color = Color(WellenDesign.LIMIT_INK),
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        }
    }
}

/**
 * Rounded glass lens around the interactive chart. The bigger radius and the
 * halo make it sit under the round hero dial instead of reading as a pasted-on
 * rectangle; every existing gesture, the range chip and tap-to-calibrate stay.
 */
@Composable
private fun HudChartCard(
    chartRangeIndex: Int,
    onRangeIndexChange: (Int) -> Unit,
    onGestureOwnership: (Boolean) -> Unit,
    onCalibrateReading: (GlucosePoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xE6143253), Color(0xF2081727))))
            .border(1.dp, Color(WellenDesign.CHROME).copy(alpha = 0.24f), shape)
            .drawBehind {
                drawLine(
                    color = Color(WellenDesign.GLASS_EDGE).copy(alpha = 0.16f),
                    start = Offset(24.dp.toPx(), 8.dp.toPx()),
                    end = Offset(size.width - 24.dp.toPx(), 8.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        InteractiveWearChartPanel(
            initialRangeIndex = DEFAULT_DASHBOARD_RANGE_INDEX,
            requestInitialFocus = false,
            rangeIndexOverride = chartRangeIndex,
            showRangeOverlay = true,
            onRangeIndexChange = onRangeIndexChange,
            onGestureOwnership = onGestureOwnership,
            onSelectedReadingClick = onCalibrateReading,
            headlineTopPadding = 8.dp,
            wellen = true,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private data class HudMetric(
    val label: Int,
    val value: String,
    val unit: Int,
    val accent: Color,
)

/** IOB / COB / eIOB and the other shown sensors as glass pills. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HudMetrics(
    activity: WearJournalIobDisplay?,
    peers: List<PeerReading>,
    onPeerClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = buildList {
        activity?.iob?.let { add(HudMetric(R.string.wear_complication_iob_short, it, R.string.unit_insulin_value, Cockpit.Insulin)) }
        activity?.cob?.let { add(HudMetric(R.string.wear_complication_cob_short, it, R.string.unit_carbs_value, Cockpit.Carbs)) }
        activity?.eiob?.let { add(HudMetric(R.string.wear_complication_eiob_short, it, R.string.unit_insulin_value, Cockpit.Insulin)) }
    }
    if (metrics.isEmpty() && peers.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        metrics.forEach { HudMetricChip(it) }
        peers.forEach { peer -> HudPeerChip(peer, onPeerClick) }
    }
}

@Composable
private fun HudMetricChip(metric: HudMetric) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(Cockpit.Surface.copy(alpha = 0.94f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(metric.accent),
        )
        Text(
            text = stringResource(metric.label).uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                lineHeight = 10.sp,
                letterSpacing = 0.9.sp,
            ),
            color = Cockpit.TextSecondary,
            maxLines = 1,
            modifier = Modifier.padding(start = 5.dp),
        )
        Text(
            text = stringResource(metric.unit, metric.value),
            fontFamily = PlexDataCondensed,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 15.sp,
            color = Cockpit.TextPrimary,
            maxLines = 1,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

/** Other shown sensors: tinted pill with value, optional second lane, arrow. */
@Composable
private fun HudPeerChip(peer: PeerReading, onPeerClick: (String) -> Unit) {
    val identity = Color(peer.colorArgb)
    val textColor = androidx.compose.ui.graphics.lerp(
        Cockpit.TextPrimary,
        identity,
        tk.glucodata.SensorVisuals.PEER_TEXT_BLEND,
    )
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(identity.copy(alpha = 0.16f))
            .border(1.dp, identity.copy(alpha = 0.45f), shape)
            .clickable { onPeerClick(peer.sensorId) }
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = peer.primaryStr,
            fontFamily = PlexDataCondensed,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 15.sp,
            color = textColor,
            maxLines = 1,
        )
        peer.secondaryStr?.let { secondary ->
            Text(
                text = " · $secondary",
                style = MaterialTheme.typography.labelSmall,
                color = textColor.copy(alpha = 0.75f),
                maxLines = 1,
            )
        }
        TrendArrowCanvas(
            velocity = peer.velocity,
            pulseKey = null,
            modifier = Modifier.size(12.dp).padding(start = 3.dp),
            color = textColor,
        )
    }
}

/**
 * Sensor capsule: life ring with the percentage inside, name and
 * "Day X · connected" beside it. Display only, as before.
 */
@Composable
private fun HudSensorCard(
    sensorId: String?,
    revision: Long,
    now: Long,
    modifier: Modifier = Modifier,
) {
    val id = sensorId
        ?: runCatching { Natives.lastsensorname() }.getOrNull().takeUnless { it.isNullOrEmpty() }
        ?: return
    val sensor = remember(id, now / 60_000L) { loadWearSensorPresentation(id, now) }
    // Keep the 30-day history lookup inside loadWearSensorPresentation on its
    // 1-minute cadence, while refreshing the label immediately when WearPrefsSync
    // or a live BLE name update bumps UiRefreshBus.revision.
    val displayName = remember(id, revision, sensor.displayName) {
        tk.glucodata.SensorDisplayName.resolve(id)
    }
    val progress = sensor.lifecycleProgress?.coerceIn(0f, 1f)
    val progressColor = when {
        (progress ?: 0f) >= 0.95f -> Cockpit.Alarm
        (progress ?: 0f) >= 0.80f -> Cockpit.High
        else -> Cockpit.InRange
    }
    val connected = sensor.connectionStatus.ifEmpty {
        sensor.rssi?.let { "$it dBm" }.orEmpty()
    }
    val subtitle = listOfNotNull(
        sensor.dayValueText.takeIf { it.isNotEmpty() }
            ?.let { stringResource(R.string.wear_sensor_day_format, it) },
        connected.takeIf { it.isNotEmpty() },
    ).joinToString(" · ")
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .hudGlass(shape, Cockpit.SurfaceRaised, Cockpit.Surface)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SensorRing(progress = progress, color = progressColor)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Cockpit.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SensorRing(
    progress: Float?,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(modifier.size(44.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 4.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = Cockpit.SurfaceHigh,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke),
            )
            if (progress != null) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            text = if (progress != null) "${(progress * 100f).roundToInt()}%" else "–",
            fontFamily = PlexDataCondensed,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            lineHeight = 12.sp,
            color = if (progress != null) color else Cockpit.TextMuted,
            maxLines = 1,
        )
    }
}


/** No fresh reading: one glass card with the same state text as before. */
@Composable
private fun HudEmptyCard(
    text: String,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .hudGlass(shape, HudHeroTop, Cockpit.Surface)
            .padding(horizontal = 16.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = Cockpit.TextPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun HudSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.sp,
            lineHeight = 12.sp,
            letterSpacing = 1.6.sp,
        ),
        color = Cockpit.TextMuted,
        modifier = modifier.padding(start = 4.dp, top = 12.dp, bottom = 5.dp),
    )
}

@Composable
private fun HudMenuButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFFA9D8FF), Cockpit.Primary)))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Symbols.ListFilled,
            contentDescription = null,
            tint = Cockpit.OnPrimary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = Cockpit.OnPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun ReadingRow(
    point: GlucosePoint,
    isMmol: Boolean,
    viewMode: Int,
    velocity: Float,
    onClick: () -> Unit,
    peers: List<WearReadingPeer> = emptyList(),
    primaryColorArgb: Int? = null,
    onAddJournal: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val formatter = remember(context) { DateFormat.getTimeFormat(context) }
    val action = remember(point.timestamp) { ReadingActions.resolve(point.timestamp) }
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Cockpit.Surface.copy(alpha = 0.92f))
            .border(1.dp, Color.White.copy(alpha = 0.06f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    formatter.format(Date(point.timestamp)),
                    style = MaterialTheme.typography.labelMedium,
                    color = Cockpit.TextSecondary,
                )
                // Sits just right of the time, where the phone's rows put it:
                // the row calibrates, the "+" logs against that reading.
                if (onAddJournal != null) {
                    Box(
                        Modifier
                            .padding(start = 5.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Cockpit.SurfaceHigh)
                            .clickable(onClick = onAddJournal),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "+",
                            style = MaterialTheme.typography.labelMedium,
                            color = Cockpit.Primary,
                        )
                    }
                }
            }
            // A reading that already carries a calibration shows it, so tapping
            // is understood as editing rather than adding another.
            if (action.hasCalibration) {
                Text(
                    formatWearGlucose(
                        if (isMmol) action.calibrationUserValueMgdl / 18.0182f
                        else action.calibrationUserValueMgdl,
                        isMmol,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        ReadingValues(point, viewMode, isMmol, velocity, peers, primaryColorArgb)
    }
}

/**
 * A reading rendered in the sensor's view mode: the auto lane, the raw lane, or
 * both as "4,4 · 3,1" with the secondary lane subdued, exactly as the phone
 * draws it. Values arrive from [tk.glucodata.ui.WearGlucoseStore] already
 * calibrated, so no correction is applied a second time here.
 */
@Composable
internal fun WearGlucoseValue(
    point: GlucosePoint,
    isMmol: Boolean,
    viewMode: Int,
    style: androidx.compose.ui.text.TextStyle,
    primaryColor: Color,
    modifier: Modifier = Modifier,
) {
    val dvs = remember(point.timestamp, point.value, point.rawValue, viewMode, isMmol) {
        tk.glucodata.ui.DisplayValueResolver.resolve(
            autoValue = point.value,
            rawValue = point.rawValue,
            viewMode = viewMode,
            isMmol = isMmol,
        )
    }
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
    Text(
        text = tk.glucodata.ui.buildGlucoseString(
            dvs = dvs,
            primaryColor = primaryColor,
            secondaryColor = secondary,
            unitColor = secondary.copy(alpha = 0.6f),
            tertiaryColor = secondary.copy(alpha = 0.55f),
        ),
        // Time, value and arrow have to share a narrow round screen; wrapping a
        // two-lane value onto a second line would break the row's rhythm.
        style = style,
        maxLines = 1,
        modifier = modifier,
    )
}

/**
 * Row-sized style for a reading. A second lane roughly doubles the width the
 * value needs, so the dual modes step down one size rather than crowd out the
 * arrow; a single lane keeps the row's usual [singleLane] size.
 */
@Composable
internal fun readingValueStyle(
    viewMode: Int,
    singleLane: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleMedium,
    dualLane: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
): androidx.compose.ui.text.TextStyle =
    if (viewMode == 2 || viewMode == 3) dualLane else singleLane

/** Inline the common two-sensor case without truncating wide raw/auto or large-font layouts. */
internal fun heroFitsInline(screenWidthDp: Int, fontScale: Float, peerCount: Int, hasExtraLane: Boolean): Boolean =
    peerCount == 1 && !hasExtraLane && screenWidthDp / fontScale.coerceAtLeast(1f) >= 176f

/** Local layout to actual screen coordinates, including ScalingLazyColumn's
 * translation and scale. The full chip rectangle must fit the round bezel. */
internal data class HeroJournalScreen(
    val originX: Float, val originY: Float, val scaleX: Float, val scaleY: Float,
    val width: Int, val height: Int, val round: Boolean,
) {
    fun contains(x: Int, y: Int, w: Int, h: Int, margin: Int): Boolean {
        val x0 = originX + x * scaleX
        val x1 = originX + (x + w) * scaleX
        val y0 = originY + y * scaleY
        val y1 = originY + (y + h) * scaleY
        val inset = margin * maxOf(scaleX, scaleY)
        if (!round) return x0 >= inset && y0 >= inset && x1 <= width - inset && y1 <= height - inset
        val dx = maxOf(kotlin.math.abs(x0 - width / 2f), kotlin.math.abs(x1 - width / 2f))
        val dy = maxOf(kotlin.math.abs(y0 - height / 2f), kotlin.math.abs(y1 - height / 2f))
        val r = minOf(width, height) / 2f - inset
        return r > 0 && dx * dx + dy * dy <= r * r
    }
}

/** Find the first safe position, moving downward rather than pushing the chart
 * away. If the stack won't fit next to the hero, use the centered fallback. */
internal fun heroJournalSideY(
    screen: HeroJournalScreen, x: Int, width: Int, height: Int,
    preferredY: Int, maxY: Int, margin: Int,
): Int? = (preferredY..maxY).firstOrNull { y -> screen.contains(x, y, width, height, margin) }

/** A peer's newest reading, for a chip in the metric row. */
internal data class PeerReading(
    val sensorId: String,
    val primaryStr: String,
    val secondaryStr: String?,
    val velocity: Float,
    val colorArgb: Int,
)

/**
 * The newest reading of each peer that has one inside the staleness window,
 * formatted in that peer's own view mode.
 */
internal fun peerReadings(
    peers: List<WearGlucoseStore.PeerSeries>,
    isMmol: Boolean,
    now: Long,
): List<PeerReading> = peers.mapNotNull { peer ->
    val newest = peer.readings.lastOrNull() ?: return@mapNotNull null
    if (now - newest.timestamp >= tk.glucodata.Notify.glucosetimeout) return@mapNotNull null
    val dvs = tk.glucodata.ui.DisplayValueResolver.resolve(
        autoValue = newest.value,
        rawValue = newest.rawValue,
        viewMode = peer.viewMode,
        isMmol = isMmol,
    )
    val velocity = rowVelocities(peer.readings, listOf(newest), peer.isRawMode, isMmol)[newest.timestamp] ?: 0f
    PeerReading(peer.sensorId, dvs.primaryStr, dvs.secondaryStr, velocity, peer.colorArgb)
}
