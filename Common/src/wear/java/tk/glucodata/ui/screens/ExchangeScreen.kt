package tk.glucodata.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.wear.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.launch
import tk.glucodata.ExchangeToggles
import tk.glucodata.R
import tk.glucodata.UiRefreshBus
import tk.glucodata.WearToggleSync
import tk.glucodata.ui.CockpitScreenList
import tk.glucodata.ui.CockpitSwitchRow
import tk.glucodata.ui.theme.Cockpit

/**
 * On/off for the exchange outputs that are a plain switch.
 *
 * The phone is the authority: the outputs only ever run there, so a switch here
 * asks it to change and renders what it reports back. A flip that does not take
 * therefore returns on its own rather than showing a state that is not real.
 *
 * Outputs configured by a URL or a recipient list — Nightscout, the outbound
 * API, the Juggluco / patched-Libre broadcasts — are not here: for
 * those "off" would mean discarding configuration, which a switch on a watch
 * should not do silently.
 */
@Composable
fun ExchangeScreen() {
    var revision by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        WearToggleSync.requestState()
        launch { UiRefreshBus.revision.collect { revision++ } }
    }

    CockpitScreenList(title = stringResource(R.string.wear_exchange_title)) {
        items(ExchangeToggles.all) { toggle ->
            val known = remember(revision, toggle.id) {
                WearToggleSync.knownEnabled(WearToggleSync.SCOPE_EXCHANGE, toggle.id)
            }
            CockpitSwitchRow(
                checked = known == true,
                // Until the phone has answered there is nothing truthful to
                // show, so the switch stays inert rather than guessing.
                enabled = known != null,
                onCheckedChange = { on ->
                    WearToggleSync.request(WearToggleSync.SCOPE_EXCHANGE, toggle.id, on)
                },
                label = stringResource(toggle.labelResId),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
            )
        }
        item {
            Text(
                text = stringResource(R.string.wear_exchange_phone_only),
                style = MaterialTheme.typography.bodySmall,
                color = Cockpit.TextMuted,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}
