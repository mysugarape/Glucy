package tk.glucodata.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import tk.glucodata.R
import tk.glucodata.ui.CockpitButton
import tk.glucodata.ui.CockpitButtonStyle
import tk.glucodata.ui.CockpitScreenList

/**
 * What the phone shows when a reading is tapped and the journal is on: add a
 * journal item against that reading, or calibrate it. With the journal off the
 * caller skips this and goes straight to calibration.
 */
@Composable
fun ReadingActionChooser(
    hasCalibration: Boolean,
    onAddCarbs: () -> Unit,
    onAddInsulin: () -> Unit,
    onCalibrate: () -> Unit,
) {
    val journal by tk.glucodata.WearJournalSync.journal.collectAsState()
    CockpitScreenList(title = stringResource(R.string.wear_reading_actions_title)) {
        item {
            CockpitButton(
                text = stringResource(
                    if (hasCalibration) R.string.wear_calibration_edit
                    else R.string.calibrate_action,
                ),
                onClick = onCalibrate,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
        if (journal.enabled) {
            item {
                CockpitButton(
                    text = stringResource(R.string.wear_journal_carbs),
                    onClick = onAddCarbs,
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
            item {
                CockpitButton(
                    text = stringResource(R.string.wear_journal_insulin),
                    onClick = onAddInsulin,
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
    }
}
