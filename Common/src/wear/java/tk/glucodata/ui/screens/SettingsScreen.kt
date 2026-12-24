package tk.glucodata.ui.screens

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import tk.glucodata.BuildConfig
import tk.glucodata.R
import tk.glucodata.ui.CockpitCard
import tk.glucodata.ui.CockpitScreenList
import tk.glucodata.ui.CockpitSectionLabel
import tk.glucodata.ui.CockpitSwitchRow
import tk.glucodata.ui.theme.Cockpit
import tk.glucodata.tile.WearTileStyle

/**
 * Cockpit settings: display switches and the version.
 *
 * The menu owns navigation. Alarms, Sensor and Exchange now have exactly one
 * entry point (the Menu); they are not repeated here.
 */
@Composable
fun SettingsScreen(onOpenQuickTile: () -> Unit = {}) {
    val context = LocalContext.current
    val deltaSettings = androidx.compose.runtime.remember(context) { tk.glucodata.settings.DisplayDeltaSettings(context) }
    val deltaState by deltaSettings.state.collectAsState(tk.glucodata.settings.DisplayDeltaSettings.State())
    val journalSettings = androidx.compose.runtime.remember(context) { WearJournalChartSettings(context) }
    val showJournal by journalSettings.visible.collectAsState(journalSettings.current())
    val journal by tk.glucodata.WearJournalSync.journal.collectAsState()
    var tileStyle by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(WearTileStyle.style(context)) }

    CockpitScreenList(title = stringResource(R.string.settings)) {
        item {
            CockpitSectionLabel(stringResource(R.string.wear_settings_display))
        }
        // Reading colours are no longer a watch-local choice: the palette,
        // the band overrides and the "colour values by range" switch all
        // arrive from the phone, so the two surfaces cannot disagree.
        item {
            CockpitSwitchRow(
                checked = tk.glucodata.WearToggleSync
                    .knownEnabled(tk.glucodata.WearToggleSync.SCOPE_PREF, "prediction")
                    ?: tk.glucodata.ui.WearPrediction.isEnabled(),
                onCheckedChange = { on ->
                    tk.glucodata.WearToggleSync
                        .request(tk.glucodata.WearToggleSync.SCOPE_PREF, "prediction", on)
                },
                label = stringResource(R.string.wear_prediction_title),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
            )
        }
        item {
            CockpitSwitchRow(
                checked = deltaState.wearEnabled,
                onCheckedChange = { on -> deltaSettings.setWearEnabled(on) },
                label = stringResource(R.string.display_show_delta_title),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
            )
        }
        if (journal.enabled) {
            item {
                CockpitSwitchRow(
                    checked = showJournal,
                    onCheckedChange = journalSettings::setVisible,
                    label = stringResource(R.string.wear_journal_on_chart),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
                )
            }
        }
        item {
            val labels = listOf(
                stringResource(R.string.wear_tile_style_chart),
                stringResource(R.string.wear_tile_style_value),
                stringResource(R.string.wear_tile_style_iob),
            )
            tk.glucodata.ui.CockpitButton(
                text = stringResource(R.string.wear_tile_style) + ": " + labels[tileStyle],
                onClick = {
                    tileStyle = (tileStyle + 1) % WearTileStyle.COUNT
                    WearTileStyle.setStyle(context, tileStyle)
                },
                style = tk.glucodata.ui.CockpitButtonStyle.Secondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
        item {
            tk.glucodata.ui.CockpitButton(
                text = stringResource(R.string.quick_tile_settings_button),
                onClick = onOpenQuickTile,
                style = tk.glucodata.ui.CockpitButtonStyle.Secondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
        if (tk.glucodata.AutoSwitchDiag.ENABLED) {
            // DIAGNOSE-TESTPHASE: temporary button, remove with AutoSwitchDiag.
            item {
                tk.glucodata.ui.CockpitButton(
                    text = stringResource(R.string.auto_switch_diag_send),
                    onClick = { tk.glucodata.AutoSwitchDiag.sendToPhone() },
                    style = tk.glucodata.ui.CockpitButtonStyle.Secondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
        item {
            CockpitSectionLabel(stringResource(R.string.wear_settings_about))
        }
        item {
            CockpitCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.wear_settings_version),
                            style = MaterialTheme.typography.labelMedium,
                            color = Cockpit.TextSecondary,
                        )
                        Text(
                            text = BuildConfig.VERSION_NAME,
                            style = MaterialTheme.typography.labelLarge,
                            color = Cockpit.TextPrimary,
                        )
                    }
                }
            }
        }
    }
}
