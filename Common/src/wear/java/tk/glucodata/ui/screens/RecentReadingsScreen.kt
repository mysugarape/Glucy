package tk.glucodata.ui.screens

import androidx.wear.compose.foundation.lazy.items
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import java.util.Date
import java.util.Locale
import tk.glucodata.GlucosePoint
import tk.glucodata.R
import tk.glucodata.ui.CockpitCard
import tk.glucodata.ui.CockpitScreenList
import tk.glucodata.ui.theme.Cockpit

internal fun formatWearGlucose(value: Float, isMmol: Boolean): String =
    if (isMmol) String.format(Locale.getDefault(), "%.1f", value) else String.format(Locale.getDefault(), "%.0f", value)

/** Band colour for chart traces, following the palette the phone mirrors over. */
internal fun rangeColor(value: Float, isMmol: Boolean, neutral: Color): Color =
    tk.glucodata.ui.WearGlucoseColors.bandColor(value, isMmol, neutral)

@Composable
fun RecentReadingsScreen(onCalibrateReading: ((GlucosePoint) -> Unit)? = null) {
    val storeSnapshot by tk.glucodata.ui.WearGlucoseStore.snapshot.collectAsState()
    val isMmol = storeSnapshot.isMmol
    val readings = remember(storeSnapshot) { tk.glucodata.ui.WearGlucoseStore.recent(48, 24 * 3_600_000L) }
    val viewMode = storeSnapshot.viewMode
    val rowPeers = remember(storeSnapshot, readings) {
        readingPeers(readings, storeSnapshot.peers, isMmol)
    }
    val primaryIdentity = remember(storeSnapshot.sensorId, storeSnapshot.peers) {
        if (storeSnapshot.peers.isEmpty()) null
        else tk.glucodata.ui.WearSensorSelection.colorOf(storeSnapshot.sensorId)
    }
    val context = LocalContext.current
    val formatter = remember(context) { DateFormat.getTimeFormat(context) }
    LaunchedEffect(Unit) {
        tk.glucodata.ui.WearGlucoseStore.start()
    }
    val velocities = remember(storeSnapshot, readings, isMmol) {
        rowVelocities(storeSnapshot.readings, readings, storeSnapshot.isRawMode, isMmol)
    }
    CockpitScreenList(title = stringResource(R.string.readings)) {
        if (readings.isEmpty()) {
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
        items(readings, key = { it.timestamp }) { point ->
            val action = remember(point.timestamp) { ReadingActions.resolve(point.timestamp) }
            CockpitCard(
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 2.dp)
                    .then(
                        onCalibrateReading?.let { calibrate ->
                            Modifier.clickable { calibrate(point) }
                        } ?: Modifier,
                    ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = formatter.format(Date(point.timestamp)),
                            style = MaterialTheme.typography.labelLarge,
                            color = Cockpit.TextPrimary,
                        )
                        // Marks a reading that already carries a calibration, so
                        // tapping it edits instead of adding a second one.
                        if (action.hasCalibration) {
                            Text(
                                text = formatWearGlucose(
                                    if (isMmol) action.calibrationUserValueMgdl / 18.0182f
                                    else action.calibrationUserValueMgdl,
                                    isMmol,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = Cockpit.Primary,
                            )
                        }
                    }
                    ReadingValues(
                        point, viewMode, isMmol, velocities[point.timestamp] ?: 0f,
                        rowPeers[point.timestamp].orEmpty(), primaryIdentity,
                    )
                }
            }
        }
    }
}
