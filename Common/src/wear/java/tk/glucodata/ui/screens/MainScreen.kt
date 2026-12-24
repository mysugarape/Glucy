package tk.glucodata.ui.screens

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tk.glucodata.CurrentDisplaySource
import tk.glucodata.DisplayDataState
import tk.glucodata.GlucosePoint
import tk.glucodata.Natives
import tk.glucodata.NotificationHistorySource
import tk.glucodata.NotificationMultiSensorSource
import tk.glucodata.R
import tk.glucodata.TrendAccess
import tk.glucodata.UiRefreshBus
import tk.glucodata.WearJournalSync
import tk.glucodata.data.journal.WearJournalIobDisplay
import tk.glucodata.sensorReadingAge
import tk.glucodata.ui.WearGlucoseStore
import tk.glucodata.ui.CockpitButton
import tk.glucodata.ui.CockpitListItem
import tk.glucodata.ui.symbols.Symbols
import tk.glucodata.ui.theme.Cockpit
import tk.glucodata.ui.theme.PlexDataCondensed
import tk.glucodata.ui.components.TrendArrowCanvas

private const val TICK_MS = 30_000L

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
 * Cockpit main screen (concept A).
 *
 * One viewport, top to bottom: the value very large with its trend arrow,
 * the delta and the reading age, the chart, the one-line chip row
 * (IOB / COB / eIOB / delta / peers) and the sensor card as a life bar.
 * Below the viewport the last readings, the History entry and the Menu
 * button keep their function — no feature is lost, the chart simply sits
 * inside the cockpit now instead of filling the whole screen behind a
 * floating hero.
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
    val recent = remember(storeSnapshot) { WearGlucoseStore.recent(count = 6) }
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
    // The other shown sensors' newest readings, for the chip row and the hero.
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
        ScalingLazyColumn(
            modifier = Modifier.focusRequester(listFocusRequester),
            contentPadding = PaddingValues(top = 34.dp, bottom = 28.dp),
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
                CockpitViewport(
                    snap = snap,
                    status = status,
                    newestReading = newestReading,
                    isMmol = isMmol,
                    viewMode = viewMode,
                    storeSensorId = storeSnapshot.sensorId,
                    revision = revision,
                    now = now,
                    chartRangeIndex = chartRangeIndex,
                    onRangeIndexChange = { chartRangeIndex = it },
                    onGestureOwnership = { chartOwnsDrag = it },
                    onCalibrateReading = onCalibrateReading,
                    deltaText = if (showDelta && status.isFresh) deltaText else "",
                    velocity = velocities[newestReading?.timestamp] ?: 0f,
                    peers = peerReadings,
                    journalActivity = journalActivity,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            }
            if (recent.isNotEmpty()) {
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
                        modifier = Modifier.padding(horizontal = 18.dp),
                    )
                }
                // The phone puts History under the readings; same here.
                item {
                    Box(Modifier.padding(horizontal = 18.dp)) {
                        CockpitListItem(
                            title = stringResource(R.string.historyname),
                            icon = Symbols.HistoryFilled,
                            onClick = onOpenReadings,
                        )
                    }
                }
            }
            item {
                Box(Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                    CockpitButton(
                        text = stringResource(R.string.wear_menu_title),
                        onClick = onOpenMenu,
                        leadingIcon = Symbols.ListFilled,
                    )
                }
            }
        }
    }
}

/**
 * The cockpit viewport: value, delta/age, chart, chips and sensor life bar in
 * one card, arranged exactly like the concept mock. Without a fresh reading
 * the card keeps the old empty-state text so the screen is never blank.
 */
@Composable
private fun CockpitViewport(
    snap: CurrentDisplaySource.Snapshot?,
    status: DisplayDataState.Status,
    newestReading: GlucosePoint?,
    isMmol: Boolean,
    viewMode: Int,
    storeSensorId: String?,
    revision: Long,
    now: Long,
    chartRangeIndex: Int,
    onRangeIndexChange: (Int) -> Unit,
    onGestureOwnership: (Boolean) -> Unit,
    onCalibrateReading: (GlucosePoint) -> Unit,
    deltaText: String,
    velocity: Float,
    peers: List<PeerReading>,
    journalActivity: WearJournalIobDisplay?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Cockpit.Surface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        if (newestReading != null && status.isFresh) {
            CockpitHeadline(
                point = newestReading,
                isMmol = isMmol,
                viewMode = viewMode,
                stale = status.isStale,
                sensorId = storeSensorId,
                velocity = velocity,
                deltaText = deltaText,
                ageText = sensorReadingAge(now, newestReading.timestamp).format(context),
                onClick = { onCalibrateReading(newestReading) },
            )
            Box(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .fillMaxWidth()
                    .height(108.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Cockpit.Background),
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
            // Same chip row as in the concept: journal totals, delta, peers.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 10.dp).fillMaxWidth(),
            ) {
                journalActivity?.let { activity ->
                    journalTotalLabels(activity).forEach { (label, value, unit) ->
                        JournalTotalChip(label, value, unit, inline = true)
                    }
                }
                if (deltaText.isNotEmpty()) {
                    DeltaChip(deltaText)
                }
                if (peers.isNotEmpty()) {
                    HeroPeerStrip(
                        peers = peers,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onPeerClick = { tk.glucodata.ui.WearSensorSelection.makePrimary(it) },
                    )
                }
            }
            SensorLifeBar(
                sensorId = snap?.sensorId,
                revision = revision,
                now = now,
                modifier = Modifier.padding(top = 12.dp),
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    when {
                        status.isStale && peers.isNotEmpty() ->
                            NotificationMultiSensorSource.UNAVAILABLE_VALUE + " " +
                                sensorReadingAge(now, status.latestTimestampMillis).format(context)
                        status.isStale -> tk.glucodata.Notify.staleReadingStatus(status.latestTimestampMillis)
                        status.kind == DisplayDataState.Kind.NO_SENSOR -> stringResource(R.string.no_sensor_title)
                        else -> stringResource(R.string.nodata)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                if (peers.isNotEmpty()) {
                    HeroPeerStrip(
                        peers = peers,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onPeerClick = { tk.glucodata.ui.WearSensorSelection.makePrimary(it) },
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                journalActivity?.let { activity ->
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        journalTotalLabels(activity).forEach { (label, value, unit) ->
                            JournalTotalChip(label, value, unit, inline = true)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Value very large in condensed numerals, trend arrow beside it, delta and
 * reading age underneath — the top of the cockpit concept.
 */
@Composable
private fun CockpitHeadline(
    point: GlucosePoint,
    isMmol: Boolean,
    viewMode: Int,
    stale: Boolean,
    sensorId: String?,
    velocity: Float,
    deltaText: String,
    ageText: String,
    onClick: () -> Unit,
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
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onClick)
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 4.dp),
                text = dvs.primaryStr,
                fontFamily = PlexDataCondensed,
                fontWeight = FontWeight.Bold,
                fontSize = 64.sp,
                lineHeight = 68.sp,
                color = valueColor,
                maxLines = 1,
            )
            TrendArrowCanvas(
                velocity = velocity,
                pulseKey = point.timestamp,
                modifier = Modifier.size(36.dp).padding(start = 6.dp),
                color = valueColor,
            )
        }
        val secondLane = dvs.secondaryStr ?: dvs.tertiaryStr
        if (secondLane != null) {
            Text(
                secondLane,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Text(
            text = listOfNotNull(deltaText.ifEmpty { null }, ageText).joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            color = valueColor.copy(alpha = 0.85f),
            maxLines = 1,
            modifier = Modifier.padding(top = 1.dp),
        )
    }
}

/** Delta chip in the same style as the journal totals. */
@Composable
private fun DeltaChip(deltaText: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Cockpit.PrimaryContainer.copy(alpha = 0.55f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Δ",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = Cockpit.Primary,
            maxLines = 1,
        )
        Text(
            text = deltaText,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.padding(start = 3.dp),
        )
    }
}

/**
 * Sensor card as a life bar, as in the concept: name and days left on the
 * left, the percentage on the right, a thin bar under the row.
 */
@Composable
private fun SensorLifeBar(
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
    val connected = sensor.connectionStatus.ifEmpty { sensor.rssi?.let { "$it dBm" } }
    val subtitle = listOfNotNull(
        sensor.dayValueText.takeIf { it.isNotEmpty() }
            ?.let { stringResource(R.string.wear_sensor_day_format, it) },
        connected,
    ).joinToString(" · ")
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    displayName,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotEmpty()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (progress != null) {
                Text(
                    text = "${(progress * 100f).toInt()}%",
                    fontFamily = PlexDataCondensed,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    color = progressColor,
                    maxLines = 1,
                )
            }
        }
        if (progress != null) {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Cockpit.SurfaceHigh),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(progressColor),
                )
            }
        }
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
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Cockpit.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    formatter.format(Date(point.timestamp)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Sits just right of the time, where the phone's rows put it:
                // the row calibrates, the "+" logs against that reading.
                if (onAddJournal != null) {
                    Box(
                        Modifier
                            .padding(start = 4.dp)
                            .size(20.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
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

private fun journalTotalLabels(activity: WearJournalIobDisplay) = listOfNotNull(
    activity.iob?.let { Triple(R.string.wear_complication_iob_short, it, R.string.unit_insulin_value) },
    activity.eiob?.let { Triple(R.string.wear_complication_eiob_short, it, R.string.unit_insulin_value) },
    activity.cob?.let { Triple(R.string.wear_complication_cob_short, it, R.string.unit_carbs_value) },
)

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

@Composable
private fun JournalTotalChip(label: Int, value: String, unit: Int, inline: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val amount = stringResource(unit, value)
    val ink = buildAnnotatedString {
        append(amount)
        val start = amount.indexOf(value)
        if (start >= 0) {
            addStyle(SpanStyle(color = scheme.onSurface, fontWeight = FontWeight.SemiBold),
                start, start + value.length)
        }
    }
    val chip = Modifier
        .clip(RoundedCornerShape(999.dp))
        .background(Cockpit.SurfaceHigh.copy(alpha = 0.75f))
        .padding(horizontal = 8.dp, vertical = 3.dp)
    val labelContent: @Composable () -> Unit = {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.sp, lineHeight = 9.sp, fontWeight = FontWeight.Normal,
            ),
            color = scheme.onSurfaceVariant.copy(alpha = 0.77f),
            maxLines = 1,
        )
    }
    val amountContent: @Composable () -> Unit = {
        Text(
            text = ink,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
    if (inline) {
        Row(chip, verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            labelContent()
            amountContent()
        }
    } else {
        Column(chip, horizontalAlignment = Alignment.CenterHorizontally) {
            labelContent()
            amountContent()
        }
    }
}

/** A peer's newest reading, for a chip in the chip row. */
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

/**
 * Compact per-peer chips: the tinted value (and second lane when the peer's
 * mode has one) and a small arrow. The phone's hero has the same strip,
 * and tapping a chip there makes that sensor the primary; here too.
 */
@Composable
private fun HeroPeerStrip(
    peers: List<PeerReading>,
    contentColor: Color,
    onPeerClick: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        peers.forEach { peer ->
            val identity = Color(peer.colorArgb)
            val textColor = androidx.compose.ui.graphics.lerp(
                contentColor,
                identity,
                tk.glucodata.SensorVisuals.PEER_TEXT_BLEND,
            )
            Row(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(identity.copy(alpha = 0.14f))
                    .then(
                        onPeerClick?.let { act -> Modifier.clickable { act(peer.sensorId) } } ?: Modifier,
                    )
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    peer.primaryStr,
                    style = if (prominent) MaterialTheme.typography.titleLarge.copy(
                        fontSize = 21.sp, lineHeight = 26.sp,
                        fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum",
                    ) else MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = textColor,
                    maxLines = 1,
                )
                peer.secondaryStr?.let { secondary ->
                    Text(
                        " · $secondary",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = textColor.copy(alpha = 0.72f),
                        maxLines = 1,
                    )
                }
                TrendArrowCanvas(
                    velocity = peer.velocity,
                    pulseKey = null,
                    modifier = Modifier.size(if (prominent) 18.dp else 12.dp).padding(start = 3.dp),
                    color = textColor,
                )
            }
        }
    }
}
