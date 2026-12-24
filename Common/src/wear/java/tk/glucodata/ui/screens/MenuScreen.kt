package tk.glucodata.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import tk.glucodata.R
import tk.glucodata.WearJournalSync
import tk.glucodata.ui.CockpitScreenList
import tk.glucodata.ui.symbols.Symbols
import tk.glucodata.ui.theme.Cockpit

/**
 * Cockpit menu (concept A): one destination per tile, two columns.
 *
 * This is the single entry point for the top-level areas. Main stays the start
 * destination and opens this menu; every other area is reached from here, so
 * no area has a second entry point elsewhere. Swipe-back returns to the menu
 * (or to Main), and the Menu tile for Main pops back to the root.
 */
@Composable
fun MenuScreen(
    onOpenMain: () -> Unit,
    onOpenJournal: () -> Unit,
    onOpenSensor: () -> Unit,
    onOpenCalibration: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenExchange: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStatus: () -> Unit = {},
    onOpenStats: () -> Unit = {},
) {
    val journal by WearJournalSync.journal.collectAsState()
    val journalAvailable = journal.enabled && ReadingActions.journalAvailable()

    CockpitScreenList(title = stringResource(R.string.wear_menu_title)) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MenuTile(
                    label = stringResource(R.string.wear_nav_main),
                    icon = Symbols.SpaceDashboardFilled,
                    onClick = onOpenMain,
                    modifier = Modifier.weight(1f),
                )
                MenuTile(
                    label = stringResource(R.string.journal_title),
                    icon = Symbols.EditNoteFilled,
                    onClick = onOpenJournal,
                    enabled = journalAvailable,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MenuTile(
                    label = stringResource(R.string.sensor),
                    icon = Symbols.SensorsFilled,
                    onClick = onOpenSensor,
                    modifier = Modifier.weight(1f),
                )
                MenuTile(
                    label = stringResource(R.string.calibration),
                    icon = Symbols.TrackChangesFilled,
                    onClick = onOpenCalibration,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MenuTile(
                    label = stringResource(R.string.alarms),
                    icon = Symbols.NotificationsActiveFilled,
                    onClick = onOpenAlerts,
                    modifier = Modifier.weight(1f),
                )
                MenuTile(
                    label = stringResource(R.string.wear_exchange_title),
                    icon = Symbols.SwapHorizFilled,
                    onClick = onOpenExchange,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MenuTile(
                    label = stringResource(R.string.settings),
                    icon = Symbols.SettingsFilled,
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f),
                )
                MenuTile(
                    label = stringResource(R.string.status_menu),
                    icon = Symbols.SensorsFilled,
                    onClick = onOpenStatus,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MenuTile(
                    label = stringResource(R.string.stats_menu),
                    icon = Symbols.TrackChangesFilled,
                    onClick = onOpenStats,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.weight(1f))
            }
        }
        if (!journalAvailable) {
            item {
                Text(
                    text = stringResource(R.string.wear_journal_disabled),
                    style = MaterialTheme.typography.bodySmall,
                    color = Cockpit.TextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun MenuTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Cockpit.Surface)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) Cockpit.Primary else Cockpit.TextMuted,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) Cockpit.TextPrimary else Cockpit.TextMuted,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
