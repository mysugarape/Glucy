package tk.glucodata.ui.screens

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateUtils
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tk.glucodata.GlucosePoint
import tk.glucodata.MessageSender
import tk.glucodata.NotificationHistorySource
import tk.glucodata.R
import tk.glucodata.SensorOwnershipRuntime
import tk.glucodata.UiRefreshBus
import tk.glucodata.ui.WearGlucoseStore
import tk.glucodata.glucosecomplication.ComplicationRenderer
import tk.glucodata.ui.CockpitButton
import tk.glucodata.ui.CockpitButtonStyle
import tk.glucodata.ui.CockpitCard
import tk.glucodata.ui.CockpitDetailRow
import tk.glucodata.ui.CockpitScreenList
import tk.glucodata.ui.CockpitSectionLabel
import tk.glucodata.ui.theme.Cockpit

data class WearStats(
    val readings: Int,
    val tirPercent: Float?,
    val averageMgDl: Float?,
    val gmiPercent: Float?,
)

internal fun computeWearStats(points: List<GlucosePoint>, nowMs: Long, windowMs: Long): WearStats {
    val from = nowMs - windowMs
    val values = points.filter { it.timestamp in from..nowMs && it.value.isFinite() && it.value > 0f }
        .map { it.value }
    if (values.isEmpty()) return WearStats(0, null, null, null)
    val inRange = values.count { it in 70f..180f }
    val average = values.average().toFloat()
    val gmi = 3.31f + 0.02392f * average
    return WearStats(values.size, inRange * 100f / values.size, average, gmi)
}

private fun relativeTime(timestampMs: Long, nowMs: Long): String =
    if (timestampMs <= 0L) "—"
    else DateUtils.getRelativeTimeSpanString(timestampMs, nowMs, DateUtils.MINUTE_IN_MILLIS).toString()

private fun watchBatteryPercent(context: Context): Int? = runCatching {
    val manager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
}.getOrNull() ?: runCatching {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    if (level >= 0 && scale > 0) (level * 100f / scale).toInt() else null
}.getOrNull()

@Composable
fun StatusScreen() {
    val context = LocalContext.current
    val snapshot by WearGlucoseStore.snapshot.collectAsState()
    var revision by remember { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        launch { UiRefreshBus.revision.collect { revision++; now = System.currentTimeMillis() } }
        while (true) { delay(30_000L); now = System.currentTimeMillis() }
    }
    val sender = MessageSender.getMessageSender()
    val phoneConnected = MessageSender.isWearTransportAvailable() && sender?.nodes?.isNotEmpty() == true
    val lastExchange = MessageSender.lastNetInfoExchangeMs()
    val lastSync = maxOf(snapshot.loadedAtMs, lastExchange)
    val sensorId = snapshot.sensorId ?: currentPanelSensorId()
    val sensor = remember(sensorId, revision, now / 60_000L) {
        sensorId?.takeIf { it.isNotBlank() }?.let { loadWearSensorPresentation(it, now) }
    }
    val watchBattery = remember(revision, now / 60_000L) { watchBatteryPercent(context) }
    val holder = if (sensorId != null && runCatching { SensorOwnershipRuntime.readsLocally(sensorId) }.getOrDefault(false))
        stringResource(R.string.status_watch_holds) else stringResource(R.string.status_phone_holds)

    CockpitScreenList(title = stringResource(R.string.status_title)) {
        item { CockpitSectionLabel(stringResource(R.string.status_connection)) }
        item {
            CockpitCard(modifier = Modifier.padding(horizontal = 10.dp)) {
                CockpitDetailRow(
                    label = stringResource(R.string.status_phone),
                    value = stringResource(if (phoneConnected) R.string.status_connected else R.string.status_disconnected),
                )
                CockpitDetailRow(
                    label = stringResource(R.string.status_last_sync),
                    value = relativeTime(lastSync, now),
                )
                CockpitDetailRow(
                    label = stringResource(R.string.status_readings),
                    value = snapshot.points.size.toString(),
                )
            }
        }
        item { CockpitSectionLabel(stringResource(R.string.status_sensor)) }
        item {
            CockpitCard(modifier = Modifier.padding(horizontal = 10.dp)) {
                CockpitDetailRow(
                    label = stringResource(R.string.status_sensor),
                    value = sensor?.displayName ?: stringResource(R.string.nodata),
                )
                CockpitDetailRow(
                    label = stringResource(R.string.status_holder),
                    value = holder,
                )
                val sensorState = sensor?.connectionStatus?.takeIf { it.isNotBlank() }
                    ?: sensor?.detailedStatus?.takeIf { it.isNotBlank() }
                if (sensorState != null) {
                    CockpitDetailRow(label = stringResource(R.string.status_connection), value = sensorState)
                }
                sensor?.dayValueText?.takeIf { it.isNotEmpty() }?.let {
                    CockpitDetailRow(label = stringResource(R.string.status_sensor_day), value = it)
                }
                CockpitDetailRow(
                    label = stringResource(R.string.status_sensor_battery),
                    value = sensor?.batteryPercent?.takeIf { it in 0..100 }?.let { "$it %" }
                        ?: "—",
                )
                sensor?.expectedEndMs?.takeIf { it > 0L }?.let {
                    CockpitDetailRow(
                        label = stringResource(R.string.status_sensor_end),
                        value = DateUtils.formatDateTime(context, it, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME),
                    )
                }
            }
        }
        item { CockpitSectionLabel(stringResource(R.string.status_battery)) }
        item {
            CockpitCard(modifier = Modifier.padding(horizontal = 10.dp)) {
                CockpitDetailRow(
                    label = stringResource(R.string.status_watch_battery),
                    value = watchBattery?.let { "$it %" } ?: "—",
                )
                CockpitDetailRow(
                    label = stringResource(R.string.status_sensor_battery),
                    value = sensor?.batteryPercent?.takeIf { it in 0..100 }?.let { "$it %" } ?: "—",
                )
            }
        }
    }
}

@Composable
fun StatsScreen() {
    val context = LocalContext.current
    val snapshot by WearGlucoseStore.snapshot.collectAsState()
    var windowIndex by remember { mutableIntStateOf(0) }
    var revision by remember { mutableIntStateOf(0) }
    var stats by remember { mutableStateOf<WearStats?>(null) }
    var failed by remember { mutableStateOf(false) }
    val windows = remember { listOf(24L * 60L * 60L * 1000L, 7L * 24L * 60L * 60L * 1000L, 14L * 24L * 60L * 60L * 1000L) }
    val labels = listOf("24 h", "7 d", "14 d")
    val isMmol = remember { runCatching { ComplicationRenderer.isMmol() }.getOrDefault(false) }
    LaunchedEffect(windowIndex, revision, snapshot.sensorId) {
        failed = false
        stats = withContext(Dispatchers.IO) {
            runCatching {
                val now = System.currentTimeMillis()
                val points = NotificationHistorySource.getDisplayHistory(
                    now - windows[windowIndex], false, snapshot.sensorId,
                )
                computeWearStats(points, now, windows[windowIndex])
            }.onFailure { failed = true }.getOrNull()
        }
    }
    CockpitScreenList(title = stringResource(R.string.stats_title)) {
        item {
            androidx.compose.foundation.layout.Row(
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 10.dp),
            ) {
                labels.forEachIndexed { index, label ->
                    CockpitButton(
                        text = label,
                        onClick = { windowIndex = index; revision++ },
                        style = if (index == windowIndex) CockpitButtonStyle.Primary else CockpitButtonStyle.Secondary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        val current = stats
        if (current == null || current.readings == 0) {
            item {
                CockpitCard(modifier = Modifier.padding(horizontal = 10.dp)) {
                    Text(
                        text = stringResource(R.string.stats_no_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Cockpit.TextSecondary,
                    )
                }
            }
        } else {
            item {
                CockpitCard(modifier = Modifier.padding(horizontal = 10.dp)) {
                    CockpitDetailRow(
                        label = stringResource(R.string.stats_tir),
                        value = current.tirPercent?.let { String.format(Locale.getDefault(), "%.1f %%", it) } ?: "—",
                        valueColor = Cockpit.Primary,
                    )
                    CockpitDetailRow(
                        label = stringResource(R.string.stats_average),
                        value = current.averageMgDl?.let { avg ->
                            if (isMmol) String.format(Locale.getDefault(), "%.1f mmol/L", avg / 18.0182f)
                            else String.format(Locale.getDefault(), "%.0f mg/dL", avg)
                        } ?: "—",
                    )
                    CockpitDetailRow(
                        label = stringResource(R.string.stats_gmi),
                        value = current.gmiPercent?.let { String.format(Locale.getDefault(), "%.1f %%", it) } ?: "—",
                    )
                    CockpitDetailRow(
                        label = stringResource(R.string.status_readings),
                        value = current.readings.toString(),
                    )
                }
            }
            item {
                Text(
                    text = stringResource(R.string.stats_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = Cockpit.TextMuted,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                )
            }
        }
        if (failed) {
            item {
                Text(
                    text = stringResource(R.string.error),
                    style = MaterialTheme.typography.bodySmall,
                    color = Cockpit.Alarm,
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
            }
        }
    }
}
