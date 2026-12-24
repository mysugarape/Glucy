package tk.glucodata.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import java.util.Locale
import tk.glucodata.R
import tk.glucodata.WearJournalSync
import tk.glucodata.tile.QuickAddTileConfig
import tk.glucodata.ui.CockpitButton
import tk.glucodata.ui.CockpitButtonStyle
import tk.glucodata.ui.CockpitCard
import tk.glucodata.ui.CockpitScreenList
import tk.glucodata.ui.CockpitSectionLabel
import tk.glucodata.ui.theme.Cockpit
import tk.glucodata.ui.theme.PlexDataCondensed

/** Watch-side editor for the quick-add tile's four to six fixed values. */
@Composable
fun QuickTileSettingsScreen() {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    val values = remember(revision) { QuickAddTileConfig.values(context) }
    val canAdd = values.size < QuickAddTileConfig.MAX
    val canRemove = values.size > QuickAddTileConfig.MIN

    var name by remember { mutableStateOf("") }
    var isInsulin by remember { mutableStateOf(true) }
    var amount by remember { mutableFloatStateOf(2f) }
    val step = if (isInsulin) 0.5f else 5f
    fun amountText(v: Float): String =
        if (isInsulin) String.format(Locale.getDefault(), "%.1f U", v)
        else v.toInt().toString() + " g"

    CockpitScreenList(title = stringResource(R.string.quick_tile_settings_title)) {
        item {
            Text(
                text = stringResource(R.string.quick_tile_settings_hint),
                style = MaterialTheme.typography.bodySmall,
                color = Cockpit.TextMuted,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
            )
        }
        item {
            CockpitSectionLabel(stringResource(R.string.quick_tile_settings_title) + " · " + values.size + "/" + QuickAddTileConfig.MAX)
        }
        values.forEach { value ->
            item {
                CockpitCard(modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = value.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = Cockpit.TextSecondary,
                                maxLines = 1,
                            )
                            Text(
                                text = QuickAddTileConfig.formatValue(value),
                                fontFamily = PlexDataCondensed,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 22.sp,
                                lineHeight = 24.sp,
                                color = if (value.isInsulin) Cockpit.Primary else Cockpit.Carbs,
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = stringResource(R.string.quick_tile_delete),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (canRemove) Cockpit.Alarm else Cockpit.TextMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(enabled = canRemove) {
                                    if (QuickAddTileConfig.remove(context, value.id)) revision++
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
        item {
            CockpitSectionLabel(stringResource(R.string.quick_tile_add_title))
        }
        item {
            CockpitCard(modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)) {
                WatchTextField(name, { name = it.take(24) }, singleLine = true)
                Text(
                    text = stringResource(R.string.quick_tile_name),
                    style = MaterialTheme.typography.labelSmall,
                    color = Cockpit.TextMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    CockpitButton(
                        text = if (isInsulin) stringResource(R.string.quick_tile_insulin)
                        else stringResource(R.string.quick_tile_carbs),
                        onClick = {
                            isInsulin = !isInsulin
                            amount = if (isInsulin) 2f else 20f
                        },
                        style = CockpitButtonStyle.Quiet,
                        modifier = Modifier.weight(1f),
                    )
                    StepChip("−") { amount = (amount - step).coerceAtLeast(step) }
                    Text(
                        text = amountText(amount),
                        fontFamily = PlexDataCondensed,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = Cockpit.TextPrimary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    StepChip("+") { amount += step }
                }
                CockpitButton(
                    text = stringResource(R.string.quick_tile_add),
                    enabled = canAdd,
                    onClick = {
                        if (QuickAddTileConfig.add(
                                context,
                                name,
                                amount,
                                if (isInsulin) WearJournalSync.TYPE_INSULIN else WearJournalSync.TYPE_CARBS,
                            )
                        ) {
                            name = ""
                            revision++
                        }
                    },
                    modifier = Modifier.padding(top = 6.dp),
                )
                if (!canAdd) {
                    Text(
                        text = stringResource(R.string.quick_tile_max),
                        style = MaterialTheme.typography.labelSmall,
                        color = Cockpit.TextMuted,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StepChip(symbol: String, onClick: () -> Unit) {
    Text(
        text = symbol,
        style = MaterialTheme.typography.labelMedium,
        color = Cockpit.TextPrimary,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Cockpit.SurfaceRaised)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}
