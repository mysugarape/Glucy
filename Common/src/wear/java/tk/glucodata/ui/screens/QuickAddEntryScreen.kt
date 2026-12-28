package tk.glucodata.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tk.glucodata.R
import tk.glucodata.WearJournalSync
import tk.glucodata.tile.QuickAddEntry
import tk.glucodata.ui.CockpitButton
import tk.glucodata.ui.CockpitButtonStyle
import tk.glucodata.ui.CockpitListItem
import tk.glucodata.ui.CockpitScreenList
import tk.glucodata.ui.CockpitSectionLabel
import tk.glucodata.ui.LocalWearBackAction
import tk.glucodata.ui.WearSectionTitle
import tk.glucodata.ui.theme.Cockpit
import tk.glucodata.ui.theme.PlexDataCondensed

private data class QuickAddChoice(
    val type: Int,
    val name: String,
    val presetId: Long = 0L,
) {
    val isInsulin: Boolean get() = type == WearJournalSync.TYPE_INSULIN
}

/**
 * Manual quick entry opened by the header pill of the quick-add tile.
 *
 * Step 1 picks an insulin type from the phone's insulin library (favourite
 * types first) or carbs. Step 2 sets the amount: the crown, the two buttons or
 * both adjust the value in journal steps, and Save writes one entry through
 * the same journal outbox as the fixed tile values. Without a synced insulin
 * library a generic "Insulin" entry without a preset id is offered.
 */
@Composable
fun QuickAddEntryScreen(onDone: () -> Unit) {
    val journal by WearJournalSync.journal.collectAsState()
    LaunchedEffect(Unit) { WearJournalSync.requestSync() }
    var choice by remember { mutableStateOf<QuickAddChoice?>(null) }
    val selected = choice
    if (selected == null) {
        val favourites = remember { WearJournalExtras.favouritePresets() }
        val presets = remember(journal, favourites) {
            journal.presets
                .filter { it.name.isNotBlank() }
                .sortedByDescending { it.id in favourites }
        }
        QuickAddChooseStep(presets = presets, onPick = { choice = it })
    } else {
        CompositionLocalProvider(LocalWearBackAction provides { choice = null }) {
            BackHandler { choice = null }
            QuickAddAmountStep(choice = selected, onDone = onDone)
        }
    }
}

@Composable
private fun QuickAddChooseStep(
    presets: List<WearJournalSync.Preset>,
    onPick: (QuickAddChoice) -> Unit,
) {
    val insulinName = stringResource(R.string.quick_tile_insulin)
    val carbsName = stringResource(R.string.wear_journal_carbs)
    CockpitScreenList(title = stringResource(R.string.quick_add_title)) {
        item {
            Text(
                text = stringResource(R.string.quick_add_hint),
                style = MaterialTheme.typography.bodySmall,
                color = Cockpit.TextMuted,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
            )
        }
        item { CockpitSectionLabel(stringResource(R.string.quick_add_insulin_section)) }
        if (presets.isEmpty()) {
            item {
                CockpitListItem(
                    title = insulinName,
                    subtitle = stringResource(R.string.quick_add_insulin_generic),
                    onClick = { onPick(QuickAddChoice(WearJournalSync.TYPE_INSULIN, insulinName)) },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
                )
            }
        } else {
            presets.forEach { preset ->
                item {
                    CockpitListItem(
                        title = preset.name,
                        subtitle = stringResource(R.string.quick_tile_insulin_from_library),
                        onClick = {
                            onPick(
                                QuickAddChoice(
                                    type = WearJournalSync.TYPE_INSULIN,
                                    name = preset.name,
                                    presetId = preset.id,
                                ),
                            )
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
                    )
                }
            }
        }
        item { CockpitSectionLabel(stringResource(R.string.quick_add_carbs_section)) }
        item {
            CockpitListItem(
                title = carbsName,
                subtitle = stringResource(R.string.quick_add_carbs_hint),
                onClick = { onPick(QuickAddChoice(WearJournalSync.TYPE_CARBS, carbsName)) },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun QuickAddAmountStep(
    choice: QuickAddChoice,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    var value by remember(choice) { mutableFloatStateOf(QuickAddEntry.start(choice.type)) }
    var rotaryAccum by remember { mutableStateOf(0f) }
    var sending by remember { mutableStateOf(false) }
    var resultOk by remember { mutableStateOf<Boolean?>(null) }
    val accent = if (choice.isInsulin) Cockpit.Primary else Cockpit.Carbs

    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    ScreenScaffold(timeText = { TimeText() }) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
                .onRotaryScrollEvent { event ->
                    rotaryAccum += event.verticalScrollPixels
                    if (abs(rotaryAccum) > 20f) {
                        value = QuickAddEntry.adjust(
                            value,
                            choice.type,
                            if (rotaryAccum > 0) 1 else -1,
                        )
                        rotaryAccum = 0f
                    }
                    true
                }
                .focusRequester(focusRequester)
                .focusable(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            WearSectionTitle(text = choice.name, backEnabled = !sending)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = 6.dp),
            ) {
                CockpitButton(
                    text = "−",
                    onClick = {
                        value = QuickAddEntry.adjust(value, choice.type, -1)
                    },
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.width(56.dp),
                )
                Text(
                    text = QuickAddEntry.format(value, choice.type),
                    fontFamily = PlexDataCondensed,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 34.sp,
                    lineHeight = 38.sp,
                    color = accent,
                    maxLines = 1,
                )
                CockpitButton(
                    text = "+",
                    onClick = {
                        value = QuickAddEntry.adjust(value, choice.type, 1)
                    },
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.width(56.dp),
                )
            }
            Text(
                text = stringResource(R.string.quick_add_crown_hint),
                style = MaterialTheme.typography.labelSmall,
                color = Cockpit.TextMuted,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            CockpitButton(
                enabled = !sending,
                text = stringResource(R.string.save),
                onClick = {
                    sending = true
                    resultOk = null
                    val amount = value
                    val text = QuickAddEntry.format(amount, choice.type)
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            QuickAddEntry.createEntry(
                                type = choice.type,
                                amount = amount,
                                presetId = choice.presetId,
                                title = choice.name,
                            )
                        }
                        resultOk = ok
                        sending = false
                        if (ok) {
                            Toast.makeText(
                                context.applicationContext,
                                context.getString(R.string.quick_tile_added, choice.name + " " + text),
                                Toast.LENGTH_SHORT,
                            ).show()
                            onDone()
                        }
                    }
                },
            )
            resultOk?.let { ok ->
                if (!ok) {
                    Text(
                        text = stringResource(R.string.error),
                        style = MaterialTheme.typography.labelMedium,
                        color = Cockpit.Alarm,
                    )
                }
            }
        }
    }
}
