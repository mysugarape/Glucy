package tk.glucodata.ui.screens

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tk.glucodata.Applic
import tk.glucodata.MessageSender
import tk.glucodata.R
import tk.glucodata.drivers.ManagedCalibration
import tk.glucodata.ui.CockpitButton
import tk.glucodata.ui.CockpitButtonStyle
import tk.glucodata.ui.theme.Cockpit
import tk.glucodata.ui.theme.PlexDataCondensed

// Single conversion point, same constant as CurrentDisplaySource.
private const val MGDL_PER_MMOLL = 18.0182f

internal fun findCalibratableDriver() = ManagedCalibration.findCalibratableDriver()

// Fingerstick calibration sent to the driver that owns the BLE connection:
// applied locally in standalone mode, relayed to the phone over /calibrate
// in companion mode.
@Composable
fun CalibrationEntryScreen(
    onDone: () -> Unit,
    editTimestamp: Long = 0L,
    editUserValueMgdl: Float = Float.NaN,
    sensorValueMgdl: Float = Float.NaN,
    readingTimestamp: Long = 0L,
) {
    val editing = editTimestamp > 0L
    val isMmol = remember { runCatching { Applic.unit == 1 }.getOrDefault(false) }
    val hasLocalDriver = remember { findCalibratableDriver() != null }
    val canRelay = remember { MessageSender.isWearTransportAvailable() && MessageSender.getMessageSender() != null }
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    val step = if (isMmol) 0.1f else 1f
    val min = if (isMmol) 2.2f else 40f
    val max = if (isMmol) 27.7f else 500f
    // Opens on the value being corrected — the stored fingerstick when editing,
    // otherwise the sensor's own reading — so the screen starts by showing what
    // is there rather than an arbitrary 5.5.
    val seedDisplay = remember {
        val editSeed = editUserValueMgdl.takeIf { it.isFinite() && it > 0f }
            ?.let { if (isMmol) it / MGDL_PER_MMOLL else it }
        val sensorSeed = sensorValueMgdl.takeIf { it.isFinite() && it > 0f }
            ?.let { if (isMmol) it / MGDL_PER_MMOLL else it }
        editSeed ?: sensorSeed ?: (if (isMmol) 5.5f else 100f)
    }
    var value by remember { mutableFloatStateOf(seedDisplay) }
    val changed = kotlin.math.abs(value - seedDisplay) > 0.001f
    var rotaryAccum by remember { mutableStateOf(0f) }
    var sending by remember { mutableStateOf(false) }
    var resultOk by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    fun format(v: Float) =
        if (isMmol) String.format(java.util.Locale.getDefault(), "%.1f", v) else v.roundToInt().toString()

    ScreenScaffold(timeText = { TimeText() }) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
                .onRotaryScrollEvent { event ->
                    rotaryAccum += event.verticalScrollPixels
                    if (abs(rotaryAccum) > 20f) {
                        value = (value + if (rotaryAccum > 0) step else -step).coerceIn(min, max)
                        rotaryAccum = 0f
                    }
                    true
                }
                .focusRequester(focusRequester)
                .focusable(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (!editing && !hasLocalDriver && !canRelay) {
                // No locally connected calibratable sensor and no phone link.
                tk.glucodata.ui.WearSectionTitle(
                    text = stringResource(R.string.no_sensor_title),
                    color = Cockpit.TextSecondary,
                )
                return@Column
            }

            // Same shape as the phone's calibration sheet: what the sensor
            // reads, and under it the value you correct it to.
            // For a stored entry this is the sensor value recorded with it; when
            // adding a new one it is what the sensor reads right now. Either
            // way the screen reads "sensor value -> corrected value".
            val currentDisplay = remember {
                runCatching { tk.glucodata.CurrentDisplaySource.resolveCurrent() }
                    .getOrNull()
                    ?.primaryValue
                    ?.takeIf { it.isFinite() && it > 0f }
            }
            val sensorDisplay = sensorValueMgdl.takeIf { it.isFinite() && it > 0f }
                ?.let { if (isMmol) it / MGDL_PER_MMOLL else it }
                ?: currentDisplay
            tk.glucodata.ui.WearSectionTitle(
                text = if (changed && sensorDisplay != null) format(sensorDisplay)
                    else stringResource(R.string.calibrate_action),
                style = if (changed && sensorDisplay != null) MaterialTheme.typography.titleLarge
                    else MaterialTheme.typography.titleMedium,
                color = if (changed && sensorDisplay != null) Cockpit.TextSecondary
                    else Cockpit.TextPrimary,
                backEnabled = !sending,
            )
            if (changed && sensorDisplay != null) {
                Text(
                    text = "\u2193",
                    style = MaterialTheme.typography.labelLarge,
                    color = Cockpit.TextSecondary,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = 8.dp),
            ) {
                CockpitButton(
                    text = "−",
                    onClick = { value = (value - step).coerceIn(min, max) },
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.width(56.dp),
                )
                Text(
                    text = format(value),
                    fontFamily = PlexDataCondensed,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 38.sp,
                    lineHeight = 42.sp,
                    color = Cockpit.Primary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                CockpitButton(
                    text = "+",
                    onClick = { value = (value + step).coerceIn(min, max) },
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.width(56.dp),
                )
            }
            CockpitButton(
                enabled = !sending,
                text = stringResource(if (editing) R.string.save else R.string.calibrate_action),
                onClick = {
                    sending = true
                    resultOk = null
                    val mgdl = if (isMmol) (value * MGDL_PER_MMOLL).roundToInt() else value.roundToInt()
                    // The work goes to IO, but onDone() navigates and
                    // NavController may only be touched from the main thread —
                    // calling it from the IO dispatcher crashed right after the
                    // confirmation appeared.
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            when {
                                editing -> tk.glucodata.WearCalibrationCommand.send(
                                    tk.glucodata.WearCalibrationCommand.EDIT,
                                    editTimestamp,
                                    mgdl.toFloat(),
                                )
                                hasLocalDriver -> ManagedCalibration.applyFingerstickCalibration(mgdl)
                                // Companion mode: record it on the phone, where
                                // the calibrations live, so it appears in the
                                // list on both devices instead of only nudging
                                // the driver.
                                // A reading tapped in a list calibrates against
                                // that reading, like the phone's sheet does.
                                else -> tk.glucodata.WearCalibrationCommand.send(
                                    tk.glucodata.WearCalibrationCommand.ADD,
                                    readingTimestamp,
                                    mgdl.toFloat(),
                                )
                            }
                        }
                        resultOk = ok
                        sending = false
                        if (ok) onDone()
                    }
                },
            )
            if (editing) {
                CockpitButton(
                    enabled = !sending,
                    text = stringResource(R.string.wear_calibration_delete),
                    onClick = {
                        sending = true
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                tk.glucodata.WearCalibrationCommand.send(
                                    tk.glucodata.WearCalibrationCommand.DELETE,
                                    editTimestamp,
                                )
                            }
                            resultOk = ok
                            sending = false
                            if (ok) onDone()
                        }
                    },
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            resultOk?.let { ok ->
                Text(
                    text = if (ok) stringResource(R.string.calibrated) else stringResource(R.string.error),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (ok) Cockpit.InRange else Cockpit.Alarm,
                )
            }
        }
    }
}
