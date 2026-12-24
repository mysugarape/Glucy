package tk.glucodata.ui.screens

import androidx.wear.compose.foundation.lazy.items
import android.text.format.DateFormat
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tk.glucodata.R
import tk.glucodata.WearJournalSync
import tk.glucodata.data.journal.WearJournalIobDisplay
import tk.glucodata.ui.CockpitButton
import tk.glucodata.ui.CockpitButtonStyle
import tk.glucodata.ui.CockpitCard
import tk.glucodata.ui.CockpitDetailRow
import tk.glucodata.ui.CockpitDialog
import tk.glucodata.ui.CockpitListItem
import tk.glucodata.ui.CockpitScreenList
import tk.glucodata.ui.theme.Cockpit
import tk.glucodata.ui.theme.PlexDataCondensed

/** Active insulin and carbs decay with time; once a minute is enough for a one-decimal figure. */
private const val ACTIVITY_REFRESH_MS = 60_000L

/**
 * The journal as the watch sees it: entries the phone served, and adding insulin
 * or carbs back. The entries themselves live in Room on the phone — the watch
 * holds a cache of the last serve and relays additions.
 */
@Composable
fun JournalScreen(
    onAddInsulin: () -> Unit,
    onAddCarbs: () -> Unit,
    onAddNote: () -> Unit = {},
    onOpenMeals: () -> Unit = {},
    onOpenTemplates: () -> Unit = {},
    onEdit: (WearJournalSync.Entry) -> Unit = {},
) {
    // Collected, not polled: the old loop checked the cache ten times at 600 ms
    // and gave up, so a serve arriving a moment later never showed at all.
    val journal by WearJournalSync.journal.collectAsState()
    val context = LocalContext.current
    val timeFormat = remember(context) { DateFormat.getTimeFormat(context) }

    LaunchedEffect(Unit) { WearJournalSync.requestSync() }

    // Recomputed when the journal changes and once a minute. The maths is a handful of entries,
    // so it runs inline rather than off the main thread.
    // The tick only invalidates; the clock is read when computing, so a journal that changes
    // between ticks is evaluated at the current time (a dose arriving after the tick would
    // otherwise look future-dated and count as zero).
    var tick by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(ACTIVITY_REFRESH_MS)
            tick++
        }
    }
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val activity = remember(journal, tick, locale) {
        WearJournalIobDisplay.activeOnly(journal, System.currentTimeMillis(), locale)
    }

    CockpitScreenList(title = stringResource(R.string.journal_title)) {
        if (!journal.enabled) {
            item {
                CockpitCard {
                    Text(
                        text = stringResource(R.string.wear_journal_disabled),
                        style = MaterialTheme.typography.bodySmall,
                        color = Cockpit.TextSecondary,
                    )
                }
            }
            return@CockpitScreenList
        }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            ) {
                CockpitButton(
                    text = stringResource(R.string.wear_journal_insulin),
                    onClick = onAddInsulin,
                    modifier = Modifier.weight(1f),
                )
                CockpitButton(
                    text = stringResource(R.string.wear_journal_carbs),
                    onClick = onAddCarbs,
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            ) {
                CockpitButton(
                    text = stringResource(R.string.journal_note),
                    onClick = onAddNote,
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.weight(1f),
                )
                CockpitButton(
                    text = stringResource(R.string.journal_meals),
                    onClick = onOpenMeals,
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.weight(1f),
                )
                CockpitButton(
                    text = stringResource(R.string.journal_templates),
                    onClick = onOpenTemplates,
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (!activity.isEmpty) {
            item { JournalActivityBlock(activity) }
        }
        if (journal.entries.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.nodata),
                    style = MaterialTheme.typography.bodySmall,
                    color = Cockpit.TextMuted,
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
            }
        }
        items(journal.entries, key = { "${it.id}:${it.entryIdentity}:${it.timestampMs}" }) { entry ->
            JournalEntryRow(
                entry = entry,
                time = timeFormat.format(Date(entry.timestampMs)),
                onClick = { onEdit(entry) },
            )
        }
    }
}

/**
 * Journal-derived IOB / eIOB / COB, in the screen's ordinary text colours: no risk tint (#500).
 * Pending watch-only entries are not counted; their rows say "Waiting for the phone".
 */
@Composable
private fun JournalActivityBlock(activity: WearJournalIobDisplay) {
    CockpitCard(modifier = Modifier.padding(horizontal = 10.dp)) {
        activity.iob?.let {
            CockpitDetailRow(
                label = stringResource(R.string.wear_complication_iob_short),
                value = stringResource(R.string.unit_insulin_value, it),
                valueColor = Cockpit.Primary,
            )
        }
        activity.eiob?.let {
            CockpitDetailRow(
                label = stringResource(R.string.wear_complication_eiob_short),
                value = stringResource(R.string.unit_insulin_value, it),
                valueColor = Cockpit.Primary,
            )
        }
        activity.cob?.let {
            CockpitDetailRow(
                label = stringResource(R.string.wear_complication_cob_short),
                value = stringResource(R.string.unit_carbs_value, it),
                valueColor = Cockpit.Carbs,
            )
        }
    }
}

@Composable
private fun JournalEntryRow(
    entry: WearJournalSync.Entry,
    time: String,
    onClick: () -> Unit,
) {
    val pendingSuffix = if (entry.pending) " · " + stringResource(R.string.wear_journal_pending) else ""
    val shownTitle = if (entry.type == WearJournalSync.TYPE_NOTE && entry.note.isNotBlank()) entry.note else entry.title
    CockpitListItem(
        title = shownTitle,
        subtitle = time + pendingSuffix +
            if (entry.note.isNotBlank() && entry.type != WearJournalSync.TYPE_NOTE) " · " + entry.note else "",
        onClick = onClick,
        showChevron = true,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
    )
}

/**
 * Amount dial for a journal entry, shaped like the calibration screen: rotary or
 * the two buttons, then one confirm.
 */
@Composable
fun JournalEntryScreen(
    isInsulin: Boolean,
    timestampMs: Long,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // A dose with no preset carries no insulin curve, so the forecast cannot
    // model it — it would predict as though the dose never happened. Default to
    // the first preset the phone sent and let the user step through them.
    var presetRevision by remember { mutableStateOf(0) }
    val favourites = remember(presetRevision) { WearJournalExtras.favouritePresets() }
    val presets = remember(presetRevision) {
        WearJournalSync.cached().presets.sortedByDescending { it.id in favourites }
    }
    val templates = remember(presetRevision) {
        WearJournalExtras.templates().filter {
            it.type == (if (isInsulin) WearJournalSync.TYPE_INSULIN else WearJournalSync.TYPE_CARBS)
        }
    }
    var presetIndex by remember { mutableStateOf(0) }
    val preset = presets.getOrNull(presetIndex)
    var note by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val step = if (isInsulin) 0.5f else 5f
    val min = if (isInsulin) 0.5f else 5f
    val max = if (isInsulin) 30f else 200f
    var value by remember { mutableFloatStateOf(if (isInsulin) 2f else 20f) }
    var rotaryAccum by remember { mutableStateOf(0f) }
    var sending by remember { mutableStateOf(false) }
    var resultOk by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    fun format(v: Float) =
        if (isInsulin) String.format(java.util.Locale.getDefault(), "%.1f", v)
        else v.roundToInt().toString()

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
            tk.glucodata.ui.WearSectionTitle(
                text = stringResource(if (isInsulin) R.string.wear_journal_insulin else R.string.wear_journal_carbs),
                backEnabled = !sending,
            )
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
                    text = format(value) + if (isInsulin) " U" else " g",
                    fontFamily = PlexDataCondensed,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 38.sp,
                    lineHeight = 42.sp,
                    color = if (isInsulin) Cockpit.Primary else Cockpit.Carbs,
                    maxLines = 1,
                )
                CockpitButton(
                    text = "+",
                    onClick = { value = (value + step).coerceIn(min, max) },
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.width(56.dp),
                )
            }
            if (isInsulin && presets.size > 1) {
                CockpitButton(
                    text = preset?.name ?: "",
                    onClick = { presetIndex = (presetIndex + 1) % presets.size },
                    style = CockpitButtonStyle.Quiet,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            } else if (isInsulin && preset != null) {
                Text(
                    text = preset.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = Cockpit.TextSecondary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            if (isInsulin && preset != null) {
                CockpitButton(
                    text = if (preset.id in favourites) "★ " + preset.name else "☆ " + preset.name,
                    onClick = {
                        WearJournalExtras.toggleFavouritePreset(preset.id)
                        presetRevision++
                    },
                    style = CockpitButtonStyle.Quiet,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
            if (templates.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(vertical = 2.dp),
                ) {
                    templates.take(3).forEach { template ->
                        CockpitButton(
                            text = template.name,
                            onClick = { value = template.amount },
                            style = CockpitButtonStyle.Secondary,
                        )
                    }
                }
            }
            WatchTextField(
                value = note,
                onValueChange = { note = it.take(400) },
                modifier = Modifier.padding(vertical = 4.dp),
            )
            CockpitButton(
                enabled = !sending,
                text = stringResource(R.string.save),
                onClick = {
                    sending = true
                    resultOk = null
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            // `ok` now means the entry is saved in the watch's outbox, not that
                            // a transport took it, and the outbox publishes it as pending -- so
                            // there is nothing to add here (#502).
                            WearJournalSync.sendAdd(
                                timestampMs = timestampMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                type = if (isInsulin) WearJournalSync.TYPE_INSULIN else WearJournalSync.TYPE_CARBS,
                                amount = value,
                                presetId = if (isInsulin) preset?.id ?: 0L else 0L,
                                title = format(value) + if (isInsulin) " U" else " g",
                                note = note.trim(),
                            )
                        }
                        resultOk = ok
                        sending = false
                        if (ok) onDone()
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
