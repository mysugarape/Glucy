package tk.glucodata.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.wear.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import tk.glucodata.Applic
import tk.glucodata.Notify
import tk.glucodata.R
import tk.glucodata.alerts.AlertRepository
import tk.glucodata.alerts.AlertType
import tk.glucodata.UiRefreshBus
import tk.glucodata.WearToggleSync
import tk.glucodata.alerts.SleepSilence
import tk.glucodata.alerts.SnoozeManager
import tk.glucodata.ui.CockpitButton
import tk.glucodata.ui.CockpitButtonStyle
import tk.glucodata.ui.CockpitListItem
import tk.glucodata.ui.CockpitScreenList
import tk.glucodata.ui.CockpitSwitchRow
import tk.glucodata.ui.theme.Cockpit

/**
 * Alert enable/disable, thresholds and snooze cancel. Threshold *editing* stays
 * on the phone.
 *
 * Enabling used to write the watch's own AlertRepository and stop there — a
 * device-local preferences file the phone never reads — so turning an alert off
 * here left it firing on the phone, and the two screens disagreed for good. The
 * switch now asks the phone, which applies it, writes its own copy and reports
 * back; the watch's copy follows from that reply, so both fire the same set.
 */
@Composable
fun AlertsScreen(
    onOpenTestAlerts: () -> Unit = {},
) {
    var revision by remember { mutableIntStateOf(0) }
    var sleepSilenceEnabled by remember {
        mutableStateOf(runCatching { SleepSilence.isEnabled() }.getOrDefault(false))
    }
    val isMmol = remember(revision) { runCatching { Applic.unit == 1 }.getOrDefault(false) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        WearToggleSync.requestState()
        UiRefreshBus.revision.collect { revision++ }
    }

    CockpitScreenList(title = stringResource(R.string.alarms)) {
        item {
            CockpitSwitchRow(
                checked = sleepSilenceEnabled,
                onCheckedChange = { on ->
                    sleepSilenceEnabled = on
                    SleepSilence.setEnabled(on)
                },
                label = stringResource(R.string.sleep_silence_title),
                secondaryLabel = stringResource(R.string.sleep_silence_wear_summary),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
            )
        }
        items(AlertType.settingsEntries) { type ->
            val config = remember(type, revision) {
                runCatching { AlertRepository.loadConfig(type) }.getOrNull()
            } ?: return@items
            val snoozed = remember(type, revision) {
                runCatching { SnoozeManager.isSnoozed(type) }.getOrDefault(false)
            }
            // The phone's reply is the truth; until it has one, show what
            // this device holds so the list is never blank.
            val known = remember(type, revision) {
                WearToggleSync.knownEnabled(WearToggleSync.SCOPE_ALERT, type.id.toString())
            }
            val threshold = config.threshold?.let { value ->
                if (isMmol) String.format(java.util.Locale.US, "%.1f", value)
                else value.roundToInt().toString()
            }
            CockpitSwitchRow(
                checked = known ?: config.enabled,
                onCheckedChange = { on ->
                    WearToggleSync.request(WearToggleSync.SCOPE_ALERT, type.id.toString(), on)
                },
                label = stringResource(type.nameResId),
                secondaryLabel = threshold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
            )
            if (snoozed) {
                CockpitButton(
                    text = stringResource(R.string.cancel),
                    onClick = {
                        runCatching { SnoozeManager.clearSnooze(type) }
                        revision++
                    },
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
        item {
            val now = System.currentTimeMillis()
            val expiryEnd = runCatching {
                tk.glucodata.alerts.resolveSensorExpiryEndMs(null, now)
            }.getOrDefault(0L)
            val expiryText = if (expiryEnd > 0L) {
                android.text.format.DateUtils.formatDateTime(
                    Applic.app, expiryEnd,
                    android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME,
                )
            } else stringResource(R.string.sensor_expiry_none)
            val site = WearSensorSite.sites[runCatching { WearSensorSite.index() }.getOrDefault(0)]
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            ) {
                tk.glucodata.ui.CockpitDetailRow(
                    label = stringResource(R.string.alert_sensor_expiry),
                    value = expiryText,
                )
                tk.glucodata.ui.CockpitDetailRow(
                    label = stringResource(R.string.sensor_site),
                    value = site,
                )
            }
        }
        item {
            CockpitListItem(
                title = stringResource(R.string.test_alert),
                onClick = onOpenTestAlerts,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
    }
}

/**
 * Lets the user test each built-in alert directly on the watch using the shared
 * [Notify.testTrigger] flow (sample value, direction arrow, sound/vibration/delivery
 * settings, without affecting production snooze or episode state).
 */
@Composable
fun AlertTestScreen() {
    CockpitScreenList(title = stringResource(R.string.test_alert)) {
        items(AlertType.settingsEntries) { type ->
            CockpitButton(
                text = stringResource(type.nameResId),
                onClick = {
                    runCatching { Notify.testTrigger(type.id) }
                },
                style = CockpitButtonStyle.Secondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
    }
}
