package tk.glucodata.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import kotlin.math.roundToInt
import tk.glucodata.R
import tk.glucodata.WearJournalSync
import tk.glucodata.tile.QuickAddTileConfig
import tk.glucodata.ui.CockpitButton
import tk.glucodata.ui.CockpitButtonStyle
import tk.glucodata.ui.CockpitCard
import tk.glucodata.ui.CockpitListItem
import tk.glucodata.ui.CockpitScreenList
import tk.glucodata.ui.CockpitSectionLabel
import tk.glucodata.ui.theme.Cockpit
import tk.glucodata.ui.theme.PlexDataCondensed

private enum class QuickTilePicker { NONE, INSULIN, FOOD }

/**
 * Watch-side editor for the quick-add tile's four to six fixed values.
 *
 * Insulin types come from the phone's insulin library and foods from its food
 * library, both served through the journal sync. Without a library (phone not
 * yet synced or journal off) the name is typed in by hand. The selected name,
 * amount and insulin preset id are stored on the watch, so one tap on the tile
 * logs the value later even without a phone nearby.
 */
@Composable
fun QuickTileSettingsScreen() {
    val context = LocalContext.current
    val journal by WearJournalSync.journal.collectAsState()
    LaunchedEffect(Unit) { WearJournalSync.requestSync() }
    var revision by remember { mutableIntStateOf(0) }
    val values = remember(revision) { QuickAddTileConfig.values(context) }
    val canAdd = values.size < QuickAddTileConfig.MAX
    val canRemove = values.size > QuickAddTileConfig.MIN

    var isInsulin by remember { mutableStateOf(true) }
    var amount by remember { mutableFloatStateOf(2f) }
    var manualName by remember { mutableStateOf("") }
    var chosenLabel by remember { mutableStateOf("") }
    var chosenPresetId by remember { mutableLongStateOf(0L) }
    var manualChoice by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(QuickTilePicker.NONE) }

    val presets = journal.presets
    val foods = journal.foods
    val libraryAvailable = if (isInsulin) presets.isNotEmpty() else foods.isNotEmpty()
    val usingManual = manualChoice || !libraryAvailable
    val name = if (usingManual) manualName else chosenLabel
    val step = if (isInsulin) 0.5f else 5f
    fun amountText(v: Float): String =
        if (isInsulin) String.format(Locale.getDefault(), "%.1f U", v)
        else v.toInt().toString() + " g"

    CockpitScreenList(title = stringResource(R.string.quick_tile_settings_title)) {
        when (picker) {
            QuickTilePicker.INSULIN -> {
                item { CockpitSectionLabel(stringResource(R.string.quick_tile_choose_insulin)) }
                presets.forEach { preset ->
                    item {
                        CockpitListItem(
                            title = preset.name,
                            subtitle = stringResource(R.string.quick_tile_insulin_from_library),
                            onClick = {
                                chosenLabel = preset.name
                                chosenPresetId = preset.id
                                manualChoice = false
                                picker = QuickTilePicker.NONE
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
                        )
                    }
                }
                item {
                    CockpitListItem(
                        title = stringResource(R.string.quick_tile_manual_name),
                        onClick = {
                            manualChoice = true
                            picker = QuickTilePicker.NONE
                        },
                        showChevron = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
                    )
                }
                item {
                    CockpitButton(
                        text = stringResource(R.string.cancel),
                        onClick = { picker = QuickTilePicker.NONE },
                        style = CockpitButtonStyle.Quiet,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            QuickTilePicker.FOOD -> {
                item { CockpitSectionLabel(stringResource(R.string.quick_tile_choose_food)) }
                foods.forEach { food ->
                    item {
                        CockpitListItem(
                            title = food.name,
                            subtitle = foodSubtitle(food, stringResource(R.string.quick_tile_carbs)),
                            onClick = {
                                chosenLabel = food.name
                                chosenPresetId = 0L
                                manualChoice = false
                                amount = food.carbsGrams
                                    .takeIf { it.isFinite() && it > 0f }
                                    ?.roundToInt()?.coerceAtLeast(1)?.toFloat()
                                    ?: amount
                                picker = QuickTilePicker.NONE
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
                        )
                    }
                }
                item {
                    CockpitListItem(
                        title = stringResource(R.string.quick_tile_manual_name),
                        onClick = {
                            manualChoice = true
                            picker = QuickTilePicker.NONE
                        },
                        showChevron = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
                    )
                }
                item {
                    CockpitButton(
                        text = stringResource(R.string.cancel),
                        onClick = { picker = QuickTilePicker.NONE },
                        style = CockpitButtonStyle.Quiet,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            QuickTilePicker.NONE -> {
                item {
                    Text(
                        text = stringResource(R.string.quick_tile_settings_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = Cockpit.TextMuted,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                    )
                }
                item {
                    CockpitSectionLabel(
                        stringResource(R.string.quick_tile_settings_title) + " · " +
                            values.size + "/" + QuickAddTileConfig.MAX,
                    )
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            CockpitButton(
                                text = if (isInsulin) stringResource(R.string.quick_tile_insulin)
                                else stringResource(R.string.quick_tile_carbs),
                                onClick = {
                                    isInsulin = !isInsulin
                                    amount = if (isInsulin) 2f else 20f
                                    chosenLabel = ""
                                    chosenPresetId = 0L
                                    manualChoice = false
                                    picker = QuickTilePicker.NONE
                                },
                                style = CockpitButtonStyle.Quiet,
                                modifier = Modifier.weight(1f),
                            )
                            StepChip("−") {
                                amount = (amount - step).coerceAtLeast(if (isInsulin) step else 1f)
                            }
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
                        if (libraryAvailable) {
                            if (usingManual) {
                                WatchTextField(
                                    value = manualName,
                                    onValueChange = { manualName = it.take(24) },
                                    singleLine = true,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                                Text(
                                    text = stringResource(R.string.quick_tile_name),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Cockpit.TextMuted,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                                CockpitButton(
                                    text = stringResource(R.string.quick_tile_library_pick),
                                    onClick = {
                                        manualChoice = false
                                        picker = if (isInsulin) QuickTilePicker.INSULIN else QuickTilePicker.FOOD
                                    },
                                    style = CockpitButtonStyle.Quiet,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            } else {
                                CockpitButton(
                                    text = chosenLabel.ifBlank {
                                        stringResource(
                                            if (isInsulin) R.string.quick_tile_choose_insulin
                                            else R.string.quick_tile_choose_food,
                                        )
                                    },
                                    onClick = {
                                        picker = if (isInsulin) QuickTilePicker.INSULIN else QuickTilePicker.FOOD
                                    },
                                    style = CockpitButtonStyle.Quiet,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                                Text(
                                    text = stringResource(
                                        if (isInsulin) R.string.quick_tile_insulin_from_library
                                        else R.string.quick_tile_food_from_library,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Cockpit.TextMuted,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        } else {
                            WatchTextField(
                                value = manualName,
                                onValueChange = { manualName = it.take(24) },
                                singleLine = true,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                            Text(
                                text = stringResource(R.string.quick_tile_name),
                                style = MaterialTheme.typography.labelSmall,
                                color = Cockpit.TextMuted,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                            Text(
                                text = stringResource(
                                    if (isInsulin) R.string.quick_tile_no_insulin_library
                                    else R.string.quick_tile_no_food_library,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = Cockpit.TextMuted,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        CockpitButton(
                            text = stringResource(R.string.quick_tile_add),
                            enabled = canAdd && name.isNotBlank(),
                            onClick = {
                                val type = if (isInsulin) WearJournalSync.TYPE_INSULIN else WearJournalSync.TYPE_CARBS
                                val presetId = if (isInsulin && !usingManual) chosenPresetId else 0L
                                if (QuickAddTileConfig.add(context, name, amount, type, presetId)) {
                                    manualName = ""
                                    chosenLabel = ""
                                    chosenPresetId = 0L
                                    manualChoice = false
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
    }
}

/** "14 g KH · 100 g" when the phone sends a reference weight, else just the carbs. */
private fun foodSubtitle(food: WearJournalSync.Food, carbsLabel: String): String {
    val carbs = food.carbsGrams.takeIf { it.isFinite() && it > 0f }
    val grams = if (carbs != null) String.format(Locale.getDefault(), "%.0f", carbs) else "–"
    val base = "$grams g $carbsLabel"
    val reference = food.referenceGrams.takeIf { it.isFinite() && it > 0f } ?: return base
    return base + " · " + reference.roundToInt().toString() + " g"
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
