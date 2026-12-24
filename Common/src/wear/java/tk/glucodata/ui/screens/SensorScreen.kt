package tk.glucodata.ui.screens

import androidx.wear.compose.foundation.lazy.items
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tk.glucodata.ManagedCurrentSensor
import tk.glucodata.Natives
import tk.glucodata.R
import tk.glucodata.SensorBluetooth
import tk.glucodata.UiRefreshBus
import tk.glucodata.ui.CockpitButton
import tk.glucodata.ui.CockpitButtonStyle
import tk.glucodata.ui.CockpitCard
import tk.glucodata.ui.CockpitDetailRow
import tk.glucodata.ui.CockpitDialog
import tk.glucodata.ui.CockpitListItem
import tk.glucodata.ui.CockpitScreenList
import tk.glucodata.ui.CockpitStateBadge
import tk.glucodata.ui.symbols.Symbols
import tk.glucodata.ui.theme.Cockpit

private const val SENSOR_TICK_MS = 60_000L

private data class SensorRow(
    val serial: String,
    /** The primary: the one the chart, the hero and the complications show. */
    val isCurrent: Boolean,
    val isConnected: Boolean,
    /** On the chart at all — the primary or a peer. */
    val isShown: Boolean,
    /** Drawn beside the primary on the chart, in this colour. */
    val peerColorArgb: Int? = null,
)

/**
 * Every sensor the watch knows, in the phone's order: the primary first, then
 * the peers drawn with it, then the rest. The list used to come out in
 * whatever order native and the driver registry happened to produce, with
 * "current" following whichever sensor's chunk had landed last.
 */
private fun loadSensors(): List<SensorRow> = runCatching {
    val selected = tk.glucodata.ui.WearSensorSelection.selected()
    val current = selected.firstOrNull()
        ?: ManagedCurrentSensor.get()
        ?: Natives.lastsensorname()
    val colors = tk.glucodata.ui.WearSensorSelection.colors()
    val active = Natives.activeSensors()?.toList().orEmpty()
    val connected = SensorBluetooth.mygatts()?.mapNotNull { it.SerialNumber }.orEmpty()
    // One physical sensor can appear under several ids at once (native alias
    // plus the managed record synced by a handoff), which listed it twice.
    // Collapse by canonical identity, keeping the connected/managed form.
    val visible = active + connected
    val managed = runCatching {
        tk.glucodata.drivers.ManagedSensorIdentityRegistry
            .persistedSensorIds(tk.glucodata.Applic.app)
    }.getOrDefault(emptyList())
        .filter { managedId ->
            visible.any { candidate -> tk.glucodata.SensorIdentity.matches(managedId, candidate) }
        }
    // A sensor the phone displays stays listed for as long as it has a record
    // here, whatever native's streaming heuristic says about it today.
    val ordered = managed + connected + active + selected.filter {
        tk.glucodata.WearSensorSelectionSync.hasLocalRecord(it)
    }
    val kept = tk.glucodata.SensorIdentity.distinctLogicalSensorIds(ordered)
    fun selectionIndex(id: String): Int =
        selected.indexOfFirst { tk.glucodata.SensorIdentity.matches(id, it) }
            .takeIf { it >= 0 } ?: Int.MAX_VALUE
    kept.withIndex()
        .sortedWith(compareBy<IndexedValue<String>> { selectionIndex(it.value) }.thenBy { it.index })
        .map { (_, id) ->
            val isCurrent = tk.glucodata.SensorIdentity.matches(id, current)
            SensorRow(
                serial = id,
                isCurrent = isCurrent,
                isConnected = connected.any { tk.glucodata.SensorIdentity.matches(it, id) },
                isShown = isCurrent || selectionIndex(id) != Int.MAX_VALUE,
                peerColorArgb = if (!isCurrent && selectionIndex(id) != Int.MAX_VALUE) {
                    tk.glucodata.ui.WearSensorSelection.colorOf(id, colors)
                } else {
                    null
                },
            )
        }
}.getOrDefault(emptyList())

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun SensorScreen(onCalibrate: () -> Unit, onOpenSettings: (() -> Unit)? = null) {
    var forgetTarget by remember { mutableStateOf<String?>(null) }
    var forgetName by remember { mutableStateOf("") }
    val storeSnapshot by tk.glucodata.ui.WearGlucoseStore.snapshot.collectAsState()
    val displayedSensor = storeSnapshot.sensorId
    var revision by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val sensors = remember(revision) { loadSensors() }
    val canCalibrate = remember(revision) {
        findCalibratableDriver() != null ||
            (tk.glucodata.MessageSender.isWearTransportAvailable() &&
                tk.glucodata.MessageSender.getMessageSender() != null)
    }
    val context = LocalContext.current
    val dateFormat = remember(context) { DateFormat.getMediumDateFormat(context) }
    // The mode belongs to whichever sensor the screens actually draw — pinning a
    // second sensor otherwise left this row editing the other one's mode.
    val currentSensor = displayedSensor
        ?: sensors.firstOrNull { it.isCurrent }?.serial
    val viewMode = remember(currentSensor, revision, storeSnapshot.viewMode) {
        tk.glucodata.CurrentDisplaySource.resolveViewModeForSensor(currentSensor)
    }
    val claim = remember(currentSensor, revision) { tk.glucodata.WearSensorClaim.currentState() }
    val readsHere = remember(currentSensor, revision) {
        runCatching { tk.glucodata.SensorOwnershipRuntime.readsLocally(currentSensor) }
            .getOrDefault(false)
    }
    val claimText = stringResource(
        when {
            readsHere -> R.string.wear_claim_watch_owns
            claim == tk.glucodata.WearSensorClaimState.CONNECTED -> R.string.wear_claim_watch_owns
            claim == tk.glucodata.WearSensorClaimState.REQUESTING -> R.string.wear_claim_waiting
            else -> R.string.wear_claim_state_phone_owns
        },
    )
    val currentDetails = remember(currentSensor, revision, now / SENSOR_TICK_MS) {
        currentSensor?.let { loadWearSensorPresentation(it, now) }
    }
    var siteRevision by remember { mutableStateOf(0) }
    val siteIndex = remember(siteRevision) { tk.glucodata.ui.screens.WearSensorSite.index() }
    val siteLast = remember(siteRevision) { tk.glucodata.ui.screens.WearSensorSite.lastChangeMs() }

    LaunchedEffect(Unit) {
        launch { UiRefreshBus.revision.collect { revision = it; now = System.currentTimeMillis() } }
        launch { tk.glucodata.WearSensorClaim.revision.collect { revision += 1L } }
        while (true) { delay(SENSOR_TICK_MS); now = System.currentTimeMillis() }
    }

    CockpitScreenList(title = stringResource(R.string.sensor)) {
        item {
            CockpitCard(modifier = Modifier.padding(horizontal = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = claimText,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (readsHere || claim == tk.glucodata.WearSensorClaimState.CONNECTED) {
                            Cockpit.Primary
                        } else {
                            Cockpit.TextSecondary
                        },
                        modifier = Modifier.weight(1f),
                    )
                    CockpitStateBadge(
                        text = stringResource(
                            if (readsHere || claim == tk.glucodata.WearSensorClaimState.CONNECTED) {
                                R.string.wear_sensor_standalone
                            } else {
                                R.string.wear_sensor_companion
                            },
                        ),
                        color = if (readsHere || claim == tk.glucodata.WearSensorClaimState.CONNECTED) {
                            Cockpit.Primary
                        } else {
                            Cockpit.TextSecondary
                        },
                    )
                }
            }
        }
        item {
            CockpitCard(modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)) {
                currentDetails?.let { details ->
                    if (details.expectedEndMs > 0L) {
                        CockpitDetailRow(
                            label = stringResource(R.string.status_sensor_end),
                            value = DateFormat.getMediumDateFormat(context).format(Date(details.expectedEndMs)),
                        )
                    }
                    if (details.batteryPercent in 0..100) {
                        CockpitDetailRow(
                            label = stringResource(R.string.status_sensor_battery),
                            value = "${details.batteryPercent} %",
                        )
                    }
                }
                CockpitDetailRow(
                    label = stringResource(R.string.sensor_site),
                    value = WearSensorSite.sites[siteIndex],
                )
                if (siteLast > 0L) {
                    CockpitDetailRow(
                        label = stringResource(R.string.sensor_site_last),
                        value = DateFormat.getMediumDateFormat(context).format(Date(siteLast)),
                    )
                }
                Row(
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) {
                    CockpitButton(
                        text = stringResource(R.string.sensor_site_next),
                        onClick = { WearSensorSite.nextSite(); siteRevision++ },
                        style = CockpitButtonStyle.Secondary,
                        modifier = Modifier.weight(1f),
                    )
                    CockpitButton(
                        text = stringResource(R.string.sensor_site_changed),
                        onClick = {
                            WearSensorSite.markChanged()
                            WearSensorSite.nextSite()
                            siteRevision++
                        },
                        style = CockpitButtonStyle.Secondary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (sensors.isEmpty()) {
            item {
                CockpitCard(modifier = Modifier.padding(horizontal = 10.dp)) {
                    Text(
                        text = stringResource(R.string.no_sensors_found),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Cockpit.TextPrimary,
                    )
                    Text(
                        text = stringResource(R.string.wear_libre_nfc_caveat),
                        style = MaterialTheme.typography.bodySmall,
                        color = Cockpit.TextSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        items(sensors, key = { it.serial }) { row ->
            val details = remember(row, revision, now / SENSOR_TICK_MS) {
                loadWearSensorPresentation(row.serial, now)
            }
            val displayed = displayedSensor != null &&
                tk.glucodata.SensorIdentity.matches(displayedSensor, row.serial)
            // The check is the phone's sensor-card control: it shows or
            // hides the sensor on the chart. With one sensor there is
            // nothing to hide, so the card is not offered as pressable.
            val selectable = sensors.size > 1
            val identityColor = when {
                displayed || row.isCurrent -> Cockpit.Primary
                row.peerColorArgb != null -> Color(row.peerColorArgb)
                else -> Cockpit.TextPrimary
            }
            val connection = details.connectionStatus.ifEmpty {
                if (row.isConnected) stringResource(R.string.status_connected) else ""
            }
            CockpitCard(
                highlighted = displayed,
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 2.dp)
                    .combinedClickable(
                        onClick = {
                            if (selectable) tk.glucodata.ui.WearSensorSelection.toggle(row.serial)
                        },
                        // Long press offers to drop a sensor this watch holds
                        // on its own, which the phone cannot remove for it.
                        onLongClick = {
                            forgetName = details.displayName
                            forgetTarget = row.serial
                        },
                    ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selectable) {
                        Icon(
                            imageVector = if (row.isShown) {
                                Symbols.CheckCircleFilled
                            } else {
                                Symbols.RadioButtonUncheckedFilled
                            },
                            contentDescription = stringResource(
                                if (row.isShown) R.string.sensor_display_selected
                                else R.string.sensor_display_select,
                            ),
                            tint = if (row.isShown) identityColor else identityColor.copy(alpha = 0.55f),
                            modifier = Modifier.padding(end = 6.dp).size(18.dp),
                        )
                    }
                    Text(
                        text = details.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (selectable && !row.isShown) identityColor.copy(alpha = 0.6f) else identityColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (connection.isNotEmpty()) {
                        CockpitStateBadge(text = connection, color = Cockpit.Primary)
                    }
                }
                details.detailedStatus
                    .takeIf { it.isNotEmpty() && !it.equals(connection, ignoreCase = true) }
                    ?.let { CockpitDetailRow(stringResource(R.string.status), it) }
                details.dayValueText.takeIf { it.isNotEmpty() }?.let {
                    CockpitDetailRow(stringResource(R.string.wear_sensor_day_label), it)
                }
                details.lifecycleProgress?.let { progress ->
                    val progressColor = when {
                        progress >= 0.95f -> Cockpit.Alarm
                        progress >= 0.80f -> Cockpit.High
                        else -> Cockpit.InRange
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .height(5.dp)
                            .background(Cockpit.SurfaceHigh, RoundedCornerShape(3.dp)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(progressColor, RoundedCornerShape(3.dp)),
                        )
                    }
                }
                details.startTimeMs.takeIf { it > 0L }?.let {
                    CockpitDetailRow(stringResource(R.string.sensor_started), dateFormat.format(Date(it)))
                }
                details.lastReadingMs.takeIf { it > 0L }?.let {
                    // A reading stamped by the phone can sit a few seconds
                    // ahead of this clock; "in 0 minutes" is not an age.
                    val age = DateUtils.getRelativeTimeSpanString(
                        minOf(it, now),
                        now,
                        DateUtils.MINUTE_IN_MILLIS,
                    ).toString()
                    CockpitDetailRow(stringResource(R.string.readings), age)
                }
            }
        }
        if (currentSensor != null) {
            item {
                val modeLabel = stringResource(
                    when (viewMode) {
                        1 -> R.string.raw
                        2 -> R.string.auto_raw
                        3 -> R.string.raw_auto
                        else -> R.string.auto
                    },
                )
                CockpitListItem(
                    title = stringResource(R.string.display),
                    trailingText = modeLabel,
                    onClick = {
                        val nextMode = (viewMode + 1) % 4
                        if (tk.glucodata.CurrentDisplaySource.setViewModeForSensor(currentSensor, nextMode)) {
                            // Force the reload rather than let the bus's
                            // coalescing window hold it: this is a direct
                            // tap, and a few seconds of the old lanes reads
                            // as the control having done nothing.
                            tk.glucodata.ui.WearGlucoseStore.refresh(force = true)
                            UiRefreshBus.requestImmediateDataRefresh()
                        }
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
        if (canCalibrate) {
            item {
                CockpitButton(
                    text = stringResource(R.string.calibrate_action),
                    onClick = onCalibrate,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        onOpenSettings?.let { open ->
            item {
                CockpitListItem(
                    title = stringResource(R.string.settings),
                    icon = Symbols.SettingsFilled,
                    onClick = open,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
        item {
            Text(
                text = stringResource(R.string.wear_sensor_claim_phone_only),
                style = MaterialTheme.typography.bodySmall,
                color = Cockpit.TextMuted,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            )
        }
        if (claim != tk.glucodata.WearSensorClaimState.PHONE_OWNS) {
            item {
                CockpitButton(
                    text = stringResource(R.string.wear_return_sensor_to_phone),
                    onClick = {
                        tk.glucodata.WearSensorClaim.setDirectRequested(false)
                        // setDirectRequested publishes both the claim state and netinfo.
                    },
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
    }

    if (forgetTarget != null) {
        CockpitDialog(
            title = forgetName,
            onDismissRequest = { forgetTarget = null },
            confirmText = stringResource(R.string.wear_sensor_forget),
            onConfirm = {
                val serial = forgetTarget
                forgetTarget = null
                if (serial != null) tk.glucodata.WearSync2.forgetSensorLocally(serial)
            },
            dismissText = stringResource(R.string.cancel),
        ) {
            Text(
                text = stringResource(R.string.wear_sensor_forget_hint),
                style = MaterialTheme.typography.bodySmall,
                color = Cockpit.TextSecondary,
            )
        }
    }
}
