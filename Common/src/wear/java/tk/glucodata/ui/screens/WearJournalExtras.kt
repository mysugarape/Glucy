package tk.glucodata.ui.screens

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tk.glucodata.Applic
import tk.glucodata.R
import tk.glucodata.WearJournalSync
import tk.glucodata.ui.CockpitButton
import tk.glucodata.ui.CockpitButtonStyle
import tk.glucodata.ui.CockpitCard
import tk.glucodata.ui.CockpitListItem
import tk.glucodata.ui.CockpitScreenList
import tk.glucodata.ui.theme.Cockpit

/** Watch-local quick templates and favourite insulin presets; no phone changes needed. */
object WearJournalExtras {
    private const val PREFS = "wear_journal_extras"
    private const val KEY_TEMPLATES = "templates"
    private const val KEY_FAVOURITES = "favourite_presets"

    data class Template(val id: String, val name: String, val amount: Float, val type: Int)

    private fun prefs(): android.content.SharedPreferences? =
        Applic.app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun templates(): List<Template> = runCatching {
        prefs()?.getString(KEY_TEMPLATES, null).orEmpty().lineSequence()
            .filter { it.isNotBlank() }.mapNotNull { line ->
                val f = line.split('\u001F')
                if (f.size < 4) return@mapNotNull null
                val amount = f[1].toFloatOrNull() ?: return@mapNotNull null
                val type = f[2].toIntOrNull() ?: return@mapNotNull null
                Template(f[0], f[3], amount, type)
            }.toList()
    }.getOrDefault(emptyList())

    fun addTemplate(name: String, amount: Float, type: Int) {
        val clean = name.trim().take(24).ifBlank {
            if (type == WearJournalSync.TYPE_INSULIN) "Insulin" else "Carbs"
        }
        val template = Template(System.nanoTime().toString(), clean, amount, type)
        store((templates() + template).takeLast(12))
    }

    fun removeTemplate(id: String) {
        store(templates().filterNot { it.id == id })
    }

    private fun store(items: List<Template>) {
        val text = items.joinToString("\n") { item ->
            listOf(item.id, item.amount, item.type, item.name).joinToString("\u001F")
        }
        runCatching { prefs()?.edit()?.putString(KEY_TEMPLATES, text)?.apply() }
    }

    fun favouritePresets(): Set<Long> = runCatching {
        prefs()?.getStringSet(KEY_FAVOURITES, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    }.getOrDefault(emptySet())

    fun toggleFavouritePreset(id: Long): Boolean {
        val next = favouritePresets().let { if (id in it) it - id else it + id }
        runCatching { prefs()?.edit()?.putStringSet(KEY_FAVOURITES, next.map { it.toString() }.toSet())?.apply() }
        return id in next
    }
}

@Composable
internal fun WatchTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        textStyle = TextStyle(color = Cockpit.TextPrimary, fontSize = 15.sp),
        cursorBrush = SolidColor(Cockpit.Primary),
        modifier = modifier
            .fillMaxWidth()
            .background(Cockpit.Surface, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    )
}

@Composable
private fun VoiceButton(onText: (String) -> Unit, onFailed: () -> Unit) {
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!heard.isNullOrBlank()) onText(heard)
    }
    CockpitButton(
        text = stringResource(R.string.journal_voice),
        onClick = {
            onFailed()
            runCatching {
                voice.launch(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                )
            }.onFailure { onFailed() }
        },
        style = CockpitButtonStyle.Quiet,
    )
}

@Composable
fun JournalTemplatesScreen(onDone: () -> Unit) {
    var revision by remember { mutableIntStateOf(0) }
    val templates = remember(revision) { WearJournalExtras.templates() }
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableFloatStateOf(2f) }
    var isInsulin by remember { mutableStateOf(true) }
    val step = if (isInsulin) 0.5f else 5f
    fun fmt(v: Float) = if (isInsulin) String.format(Locale.getDefault(), "%.1f", v) else v.toInt().toString()

    CockpitScreenList(title = stringResource(R.string.journal_templates_title)) {
        item {
            CockpitCard(modifier = Modifier.padding(horizontal = 10.dp)) {
                WatchTextField(name, { name = it.take(24) }, singleLine = true)
                Text(
                    text = stringResource(R.string.journal_template_name),
                    style = MaterialTheme.typography.labelSmall,
                    color = Cockpit.TextMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    CockpitButton(
                        text = if (isInsulin) stringResource(R.string.wear_journal_insulin) else stringResource(R.string.wear_journal_carbs),
                        onClick = { isInsulin = !isInsulin },
                        style = CockpitButtonStyle.Quiet,
                        modifier = Modifier.weight(1f),
                    )
                    CockpitButton(
                        text = "−",
                        onClick = { amount = (amount - step).coerceAtLeast(step) },
                        style = CockpitButtonStyle.Secondary,
                    )
                    Text(
                        text = fmt(amount) + if (isInsulin) " U" else " g",
                        style = MaterialTheme.typography.titleMedium,
                        color = Cockpit.TextPrimary,
                    )
                    CockpitButton(
                        text = "+",
                        onClick = { amount += step },
                        style = CockpitButtonStyle.Secondary,
                    )
                }
                CockpitButton(
                    text = stringResource(R.string.journal_template_add),
                    onClick = {
                        WearJournalExtras.addTemplate(
                            name, amount,
                            if (isInsulin) WearJournalSync.TYPE_INSULIN else WearJournalSync.TYPE_CARBS,
                        )
                        name = ""
                        revision++
                    },
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        if (templates.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.journal_no_templates),
                    style = MaterialTheme.typography.bodySmall,
                    color = Cockpit.TextMuted,
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
            }
        }
        templates.asReversed().forEach { template ->
            item {
                CockpitCard(modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = template.name + " · " +
                                if (template.type == WearJournalSync.TYPE_INSULIN) String.format(Locale.getDefault(), "%.1f U", template.amount)
                                else template.amount.toInt().toString() + " g",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Cockpit.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        CockpitButton(
                            text = stringResource(R.string.delete),
                            onClick = { WearJournalExtras.removeTemplate(template.id); revision++ },
                            style = CockpitButtonStyle.Secondary,
                        )
                    }
                }
            }
        }
        item {
            CockpitButton(
                text = stringResource(R.string.cancel),
                onClick = onDone,
                style = CockpitButtonStyle.Quiet,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun JournalNoteScreen(onDone: () -> Unit) {
    var note by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    CockpitScreenList(title = stringResource(R.string.journal_note_title)) {
        item {
            CockpitCard(modifier = Modifier.padding(horizontal = 10.dp)) {
                WatchTextField(
                    value = note,
                    onValueChange = { note = it.take(400) },
                    modifier = Modifier.focusRequester(focus),
                )
                Text(
                    text = stringResource(R.string.journal_note_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = Cockpit.TextMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
                VoiceButton(
                    onText = { note = (note + " " + it).trim() },
                    onFailed = { failed = true },
                )
            }
        }
        if (failed) {
            item {
                Text(
                    text = stringResource(R.string.journal_voice_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = Cockpit.Alarm,
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
            }
        }
        item {
            CockpitButton(
                text = stringResource(R.string.save),
                enabled = note.isNotBlank(),
                onClick = {
                    val text = note.trim()
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            WearJournalSync.sendAdd(
                                timestampMs = System.currentTimeMillis(),
                                type = WearJournalSync.TYPE_NOTE,
                                amount = Float.NaN,
                                title = "Notiz",
                                note = text,
                            )
                        }
                        if (ok) onDone()
                    }
                },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun JournalMealsScreen(onDone: () -> Unit) {
    val journal by WearJournalSync.journal.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { WearJournalSync.requestSync() }
    CockpitScreenList(title = stringResource(R.string.journal_meal_title)) {
        if (journal.foods.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.journal_no_meals),
                    style = MaterialTheme.typography.bodySmall,
                    color = Cockpit.TextMuted,
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
            }
        }
        journal.foods.forEach { food ->
            item {
                CockpitListItem(
                    title = food.name,
                    subtitle = String.format(Locale.getDefault(), "%.0f", food.carbsGrams) +
                        " " + stringResource(R.string.journal_carbs_short),
                    onClick = {
                        if (food.carbsGrams.isFinite() && food.carbsGrams > 0f) {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    WearJournalSync.sendAdd(
                                        timestampMs = System.currentTimeMillis(),
                                        type = WearJournalSync.TYPE_CARBS,
                                        amount = food.carbsGrams,
                                        title = food.name,
                                    )
                                }
                                if (ok) onDone()
                            }
                        }
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
fun JournalEditScreen(entry: WearJournalSync.Entry, onDone: () -> Unit) {
    val context = LocalContext.current
    val timeFormat = remember(context) { android.text.format.DateFormat.getTimeFormat(context) }
    val scope = rememberCoroutineScope()
    val isNote = entry.type == WearJournalSync.TYPE_NOTE
    val isInsulin = entry.type == WearJournalSync.TYPE_INSULIN
    val isCarb = entry.type == WearJournalSync.TYPE_CARBS
    val editableAmount = isInsulin || isCarb
    var timestamp by remember { mutableLongStateOf(entry.timestampMs) }
    var amount by remember {
        mutableFloatStateOf(if (entry.amount.isFinite() && entry.amount > 0f) entry.amount else if (isInsulin) 2f else 20f)
    }
    var note by remember { mutableStateOf(entry.note) }
    var voiceFailed by remember { mutableStateOf(false) }
    val step = if (isInsulin) 0.5f else 5f
    fun fmt(v: Float) = if (isInsulin) String.format(Locale.getDefault(), "%.1f", v) else v.toInt().toString()

    CockpitScreenList(title = stringResource(R.string.journal_edit_title)) {
        item {
            CockpitCard(modifier = Modifier.padding(horizontal = 10.dp)) {
                Text(
                    text = entry.note.ifBlank { entry.title },
                    style = MaterialTheme.typography.titleMedium,
                    color = Cockpit.TextPrimary,
                )
                if (entry.pending) {
                    Text(
                        text = stringResource(R.string.journal_edit_pending),
                        style = MaterialTheme.typography.bodySmall,
                        color = Cockpit.TextMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (editableAmount) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        CockpitButton(
                            text = "−",
                            onClick = { amount = (amount - step).coerceAtLeast(step) },
                            style = CockpitButtonStyle.Secondary,
                        )
                        Text(
                            text = fmt(amount) + if (isInsulin) " U" else " g",
                            style = MaterialTheme.typography.titleLarge,
                            color = if (isInsulin) Cockpit.Primary else Cockpit.Carbs,
                        )
                        CockpitButton(
                            text = "+",
                            onClick = { amount += step },
                            style = CockpitButtonStyle.Secondary,
                        )
                    }
                }
            }
        }
        item {
            CockpitCard(modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)) {
                Text(
                    text = stringResource(R.string.journal_time) + ": " + timeFormat.format(Date(timestamp)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Cockpit.TextPrimary,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    CockpitButton(
                        text = stringResource(R.string.journal_time_minus),
                        onClick = { timestamp -= 15 * 60_000L },
                        style = CockpitButtonStyle.Secondary,
                        modifier = Modifier.weight(1f),
                    )
                    CockpitButton(
                        text = stringResource(R.string.journal_time_plus),
                        onClick = { timestamp += 15 * 60_000L },
                        style = CockpitButtonStyle.Secondary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        item {
            CockpitCard(modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)) {
                Text(
                    text = stringResource(R.string.journal_note),
                    style = MaterialTheme.typography.labelMedium,
                    color = Cockpit.TextSecondary,
                )
                WatchTextField(note, { note = it.take(400) }, modifier = Modifier.padding(top = 4.dp))
                VoiceButton(
                    onText = { note = (note + " " + it).trim() },
                    onFailed = { voiceFailed = true },
                )
                if (voiceFailed) {
                    Text(
                        text = stringResource(R.string.journal_voice_unavailable),
                        style = MaterialTheme.typography.labelSmall,
                        color = Cockpit.Alarm,
                    )
                }
            }
        }
        if (!entry.pending && entry.id > 0L) {
            item {
                CockpitButton(
                    text = stringResource(R.string.save),
                    onClick = {
                        val type = when {
                            isNote -> WearJournalSync.TYPE_NOTE
                            isInsulin -> WearJournalSync.TYPE_INSULIN
                            isCarb -> WearJournalSync.TYPE_CARBS
                            else -> entry.type
                        }
                        val title = when {
                            isNote -> "Notiz"
                            isInsulin || isCarb -> fmt(amount) + if (isInsulin) " U" else " g"
                            else -> entry.title
                        }
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                WearJournalSync.sendEdit(
                                    id = entry.id,
                                    timestampMs = timestamp,
                                    type = type,
                                    amount = if (editableAmount) amount else Float.NaN,
                                    presetId = entry.presetId,
                                    title = title,
                                    note = note.trim(),
                                )
                            }
                            if (ok) onDone()
                        }
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            item {
                CockpitButton(
                    text = stringResource(R.string.wear_journal_delete),
                    onClick = {
                        WearJournalSync.sendDelete(entry.id, entry.timestampMs)
                        onDone()
                    },
                    style = CockpitButtonStyle.Secondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
    }
}
