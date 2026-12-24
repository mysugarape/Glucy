package tk.glucodata.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.wear.compose.foundation.lazy.items
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import java.util.Date
import tk.glucodata.Applic
import tk.glucodata.CalibrationAccess
import tk.glucodata.R
import tk.glucodata.ui.CockpitCard
import tk.glucodata.ui.CockpitListItem
import tk.glucodata.ui.CockpitScreenList
import tk.glucodata.ui.theme.Cockpit

private data class WearCalibration(val sourceValue: Float, val userValue: Float, val timestamp: Long)

private fun calibrations(): List<WearCalibration> {
    val sensor = tk.glucodata.ui.WearGlucoseStore.currentSensor()
    val rawMode = runCatching {
        tk.glucodata.CurrentDisplaySource.resolveViewModeForSensor(sensor) in setOf(1, 3)
    }.getOrDefault(false)
    val packed = CalibrationAccess.getActiveCalibrationAnchors(sensor, rawMode)
    return packed.indices.step(3).mapNotNull { offset ->
        if (offset + 2 >= packed.size) null else WearCalibration(
            packed[offset].toFloat(), packed[offset + 1].toFloat(), packed[offset + 2].toLong(),
        ).takeIf { it.timestamp > 0L && it.userValue.isFinite() && it.userValue > 0f }
    }.asReversed()
}

@Composable
fun CalibrationScreen(
    onCalibrate: () -> Unit,
    onEditCalibration: ((timestamp: Long, userValueMgdl: Float, sensorValueMgdl: Float) -> Unit)? = null,
) {
    var revision by remember { mutableIntStateOf(0) }
    val isMmol = remember { runCatching { Applic.unit == 1 }.getOrDefault(false) }
    val conversion = if (isMmol) 18.0182f else 1f
    val entries = remember(revision) { calibrations() }
    val enabled = remember(revision) {
        runCatching { tk.glucodata.CalibrationAccess.hasActiveCalibration(false, null) }.getOrDefault(false)
    }
    val context = LocalContext.current
    val formatter = remember(context) { DateFormat.getDateFormat(context) }
    val timeFormatter = remember(context) { DateFormat.getTimeFormat(context) }
    val canCalibrate = remember {
        findCalibratableDriver() != null ||
            (tk.glucodata.MessageSender.isWearTransportAvailable() &&
                tk.glucodata.MessageSender.getMessageSender() != null)
    }

    CockpitScreenList(title = stringResource(R.string.calibration)) {
        if (canCalibrate) {
            item {
                CockpitListItem(
                    title = stringResource(R.string.calibrate_action),
                    subtitle = stringResource(R.string.glucose_value),
                    onClick = onCalibrate,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
        // CalibrationManager lives on the phone, so these relay a command
        // and let the resulting calibration state sync back.
        item {
            CockpitListItem(
                title = stringResource(if (enabled) R.string.wear_calibration_on else R.string.wear_calibration_off),
                showChevron = false,
                onClick = {
                    tk.glucodata.WearCalibrationCommand.send(
                        if (enabled) tk.glucodata.WearCalibrationCommand.DISABLE
                        else tk.glucodata.WearCalibrationCommand.ENABLE,
                    )
                    revision++
                },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
        if (entries.isNotEmpty()) {
            item {
                CockpitListItem(
                    title = stringResource(R.string.wear_calibration_clear),
                    showChevron = false,
                    onClick = {
                        tk.glucodata.WearCalibrationCommand.send(tk.glucodata.WearCalibrationCommand.CLEAR)
                        revision++
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
        if (entries.isEmpty()) {
            item {
                CockpitCard(modifier = Modifier.padding(horizontal = 10.dp)) {
                    Text(
                        text = stringResource(R.string.nodata),
                        style = MaterialTheme.typography.bodySmall,
                        color = Cockpit.TextSecondary,
                    )
                }
            }
        }
        items(entries, key = { it.timestamp }) { entry ->
            val edit = onEditCalibration
            CockpitListItem(
                title = timeFormatter.format(Date(entry.timestamp)),
                subtitle = formatter.format(Date(entry.timestamp)),
                trailingText = formatWearGlucose(entry.sourceValue / conversion, isMmol) + " → " +
                    formatWearGlucose(entry.userValue / conversion, isMmol),
                showChevron = edit != null,
                onClick = { edit?.invoke(entry.timestamp, entry.userValue, entry.sourceValue) },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
    }
}
