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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import tk.glucodata.sensorReadingAge
import tk.glucodata.ui.CockpitListItem
import tk.glucodata.ui.WearGlucoseStore
import tk.glucodata.ui.components.TrendArrowCanvas
import tk.glucodata.ui.symbols.Symbols
import tk.glucodata.ui.theme.Cockpit
import tk.glucodata.ui.theme.PlexDataCondensed

private const val TICK_MS = 30_000L

// Cockpit HUD surfaces (see docs/wear-main-screen-hud.md).
private val HudHeroTop = Color(0xFF1A2638)
private val HudCardTop = Color(0xFF0C1522)
private val HudCardBottom = Color(0xFF070D16)
private val HudGroundTop = Color(0xFF101B2D)
private val HudGroundBottom = Color(0xFF05080E)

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
    // One glow behind the hero, tinted by the state that is actually shown.
    val glowColor = remember(storeSnapshot, newestReading, isMmol, viewMode) {
        if (newestReading == null) Cockpit.Primary
        else if (tk.glucodata.ui.WearGlucoseColors.valueRangeColorsEnabled())
            tk.glucodata.ui.WearGlucoseColors.valueColor(
                primaryLaneValue(newestReading, viewMode), isMmol, Cockpit.Primary,
            )
        else Cockpit.Primary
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
                .drawBehind { hudBackdrop(glowColor) },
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
                            HudHeroDial(
                                point = newestReading,
                                isMmol = isMmol,
                                viewMode = viewMode,
                                stale = status.isStale,
                                sensorId = storeSnapshot.sensorId,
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

/** Ground gradient, one state-tinted glow behind the hero and a faint dot raster. */
private fun DrawScope.hudBackdrop(glow: Color) {
    drawRect(
        brush = Brush.verticalGradient(
            listOf(HudGroundTop, Cockpit.Background, HudGroundBottom),
        ),
    )
    val center = Offset(size.width / 2f, size.height * 0.32f)
    val radius = size.width * 0.95f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(glow.copy(alpha = 0.22f), Color.Transparent),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
    val step = 16.dp.toPx()
    val dot = Color.White.copy(alpha = 0.04f)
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
 * Hero dial: the current value sits in the middle of a circular target gauge.
 * The green arc is the target range, the tick marks are its limits, and the
 * glowing dot is the current value. The round glass body replaces the old
 * rectangular hero card; tapping the value still calibrates.
 */
@Composable
private fun HudHeroDial(
    point: GlucosePoint,
    isMmol: Boolean,
    viewMode: Int,
    stale: Boolean,
    sensorId: String?,
    velocity: Float,
    deltaText: String,
    ageText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryValue = remember(point.value, point.rawValue, viewMode) {
        primaryLaneValue(point, viewMode)
    }
    val neutral = MaterialTheme.colorScheme.onSurface
    val identity = Color(tk.glucodata.SensorVisuals.primaryValueColor(
        neutral.toArgb(), sensorId, tk.glucodata.ui.WearSensorSelection.selected(),
    ))
    val valueColor = if (stale) MaterialTheme.colorScheme.onSurfaceVariant else
        if (tk.glucodata.ui.WearGlucoseColors.valueRangeColorsEnabled())
            tk.glucodata.ui.WearGlucoseColors.valueColor(primaryValue, isMmol, neutral)
        else identity
    val dvs = remember(point.timestamp, point.value, point.rawValue, viewMode, isMmol) {
        tk.glucodata.ui.DisplayValueResolver.resolve(
            autoValue = point.value,
            rawValue = point.rawValue,
            viewMode = viewMode,
            isMmol = isMmol,
        )
    }
    val low = remember { runCatching { Natives.targetlow() }.getOrDefault(Float.NaN) }
    val high = remember { runCatching { Natives.targethigh() }.getOrDefault(Float.NaN) }
    val hasTarget = low.isFinite() && high.isFinite() && high > low
    val stateLabel = when {
        !hasTarget -> ""
        primaryValue > high -> stringResource(R.string.high_range)
        primaryValue < low -> stringResource(R.string.low_range)
        else -> stringResource(R.string.in_range)
    }
    val secondLane = dvs.secondaryStr ?: dvs.tertiaryStr

    Box(
        modifier = modifier.fillMaxWidth().height(224.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(222.dp)) {
            val c = center
            val outer = size.minDimension / 2f
            // One state-tinted halo behind the glass body.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(valueColor.copy(alpha = 0.26f), Color.Transparent),
                    center = c,
                    radius = outer * 1.06f,
                ),
                radius = outer * 1.06f,
                center = c,
            )
            val bodyR = outer * 0.95f
            drawCircle(
                brush = Brush.verticalGradient(
                    listOf(HudHeroTop, HudCardTop, HudCardBottom),
                    startY = 0f,
                    endY = size.height,
                ),
                radius = bodyR,
                center = c,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.17f),
                radius = bodyR,
                center = c,
                style = Stroke(1.dp.toPx(), cap = StrokeCap.Round),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.055f),
                radius = bodyR * 0.88f,
                center = c,
                style = Stroke(1.dp.toPx(), cap = StrokeCap.Round),
            )
            // Minute ticks around the dial — instrument feel, fills the bezel.
            for (i in 0..59) {
                val a = Math.toRadians((i * 6f - 90f).toDouble())
                val big = i % 5 == 0
                val r0 = outer * (if (big) 0.965f else 0.978f)
                val r1 = outer * 0.985f
                drawLine(
                    color = Color.White.copy(alpha = if (big) 0.28f else 0.13f),
                    start = Offset(c.x + r0 * kotlin.math.cos(a).toFloat(), c.y + r0 * kotlin.math.sin(a).toFloat()),
                    end = Offset(c.x + r1 * kotlin.math.cos(a).toFloat(), c.y + r1 * kotlin.math.sin(a).toFloat()),
                    strokeWidth = (if (big) 1.6f else 1f).dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            val ringR = outer * 0.86f
            val stroke = 7.dp.toPx()
            val startAngle = 135f
            val sweepAngle = 270f
            val arcTopLeft = Offset(c.x - ringR, c.y - ringR)
            val arcSize = Size(ringR * 2f, ringR * 2f)
            drawArc(
                color = Cockpit.SurfaceHigh,
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            if (hasTarget) {
                val span = high - low
                val scaleMin = low - span * 0.45f
                val scaleMax = high + span * 0.55f
                val total = (scaleMax - scaleMin).takeIf { it > 0f } ?: 1f
                fun fraction(v: Float): Float = ((v - scaleMin) / total).coerceIn(0f, 1f)
                val lowF = fraction(low)
                val highF = fraction(high)
                val valueF = fraction(primaryValue)
                val targetStart = startAngle + sweepAngle * lowF
                val targetSweep = sweepAngle * (highF - lowF)
                // Soft green bloom, then the crisp target band.
                drawArc(
                    color = Cockpit.InRange.copy(alpha = 0.30f),
                    startAngle = targetStart,
                    sweepAngle = targetSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(stroke * 1.75f, cap = StrokeCap.Round),
                )
                drawArc(
                    color = Cockpit.InRange,
                    startAngle = targetStart,
                    sweepAngle = targetSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
                fun polar(angleDeg: Float, radius: Float): Offset {
                    val rad = Math.toRadians(angleDeg.toDouble())
                    return Offset(
                        c.x + radius * kotlin.math.cos(rad).toFloat(),
                        c.y + radius * kotlin.math.sin(rad).toFloat(),
                    )
                }
                fun limitTick(angleDeg: Float) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.58f),
                        start = polar(angleDeg, ringR - stroke * 1.2f),
                        end = polar(angleDeg, ringR + stroke * 1.2f),
                        strokeWidth = 1.4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                limitTick(targetStart)
                limitTick(targetStart + targetSweep)
                val marker = polar(startAngle + sweepAngle * valueF, ringR)
                drawCircle(color = valueColor.copy(alpha = 0.28f), radius = 10.dp.toPx(), center = marker)
                drawCircle(color = valueColor, radius = 5.8.dp.toPx(), center = marker)
                drawCircle(color = Color.White, radius = 2.2.dp.toPx(), center = marker)
            }
        }

        // Content stays inside the inner disc of the dial.
        Column(
            modifier = Modifier.width(168.dp).padding(top = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (stateLabel.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(valueColor.copy(alpha = 0.15f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(4.dp).clip(CircleShape).background(valueColor),
                        )
                        Text(
                            text = stateLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 7.5.sp,
                                lineHeight = 8.sp,
                                letterSpacing = 0.8.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = valueColor,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 3.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = ageText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 9.sp),
                    color = Cockpit.TextMuted,
                    maxLines = 1,
                )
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
                    fontSize = if (secondLane != null) 50.sp else 64.sp,
                    lineHeight = if (secondLane != null) 54.sp else 68.sp,
                    color = valueColor,
                    maxLines = 1,
                )
                TrendArrowCanvas(
                    velocity = velocity,
                    pulseKey = point.timestamp,
                    modifier = Modifier.size(29.dp),
                    color = valueColor,
                )
            }
            if (deltaText.isNotEmpty() || secondLane != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (deltaText.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Cockpit.PrimaryContainer.copy(alpha = 0.55f))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Δ",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 8.sp),
                                color = Cockpit.Primary,
                                maxLines = 1,
                            )
                            Text(
                                text = deltaText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 8.5.sp),
                                color = Cockpit.TextPrimary,
                                maxLines = 1,
                                modifier = Modifier.padding(start = 2.dp),
                            )
                        }
                    }
                    if (secondLane != null) {
                        Text(
                            text = secondLane,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = Cockpit.TextSecondary,
                            maxLines = 1,
                            modifier = Modifier.padding(start = if (deltaText.isNotEmpty()) 5.dp else 0.dp),
                        )
                    }
                }
            }
        }

        if (hasTarget) {
            Row(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).width(166.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatWearGlucose(low, isMmol),
                    fontFamily = PlexDataCondensed,
                    fontWeight = FontWeight.Medium,
                    fontSize = 9.sp,
                    color = Cockpit.TextSecondary,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.target_short_title).uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 7.sp,
                        lineHeight = 8.sp,
                        letterSpacing = 1.2.sp,
                    ),
                    color = Cockpit.TextMuted,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = formatWearGlucose(high, isMmol),
                    fontFamily = PlexDataCondensed,
                    fontWeight = FontWeight.Medium,
                    fontSize = 9.sp,
                    color = Cockpit.TextSecondary,
                    maxLines = 1,
                )
            }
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
    val shape = RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp, bottomStart = 56.dp, bottomEnd = 56.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(118.dp)
            .drawBehind {
                drawRoundRect(
                    color = Color(0xFF8FC7FF).copy(alpha = 0.14f),
                    topLeft = Offset(-3.dp.toPx(), -3.dp.toPx()),
                    size = Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()),
                    cornerRadius = CornerRadius(44.dp.toPx(), 44.dp.toPx()),
                    style = Stroke(1.dp.toPx()),
                )
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.45f),
                    topLeft = Offset(0.dp.toPx(), 6.dp.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(48.dp.toPx(), 48.dp.toPx()),
                    style = Stroke(6.dp.toPx()),
                )
            }
            .hudGlass(shape, HudCardTop, HudCardBottom)
            .padding(horizontal = 8.dp, vertical = 4.dp),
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
