package tk.glucodata.tile

import android.content.Context
import java.util.Locale
import kotlin.math.roundToInt
import tk.glucodata.Applic
import tk.glucodata.R
import tk.glucodata.WearJournalSync

/** One fixed value on the quick-add tile. */
data class QuickTileValue(
    val id: String,
    val label: String,
    val amount: Float,
    val type: Int,
) {
    val isInsulin: Boolean get() = type == WearJournalSync.TYPE_INSULIN
}

/**
 * Watch-local configuration of the quick-add tile: four to six fixed values
 * that are logged with a single tap. It uses the same journal add path as the
 * journal screens, so entries still reach the phone through the existing outbox.
 */
object QuickAddTileConfig {
    private const val PREFS = "wear_quick_add_tile"
    private const val KEY_VALUES = "values"
    private const val SEP = '\u001F'
    const val MIN = 4
    const val MAX = 6

    private fun prefs(context: Context? = Applic.app) =
        context?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun defaults(context: Context? = Applic.app): List<QuickTileValue> {
        val insulin = context?.getString(R.string.quick_tile_insulin) ?: "Insulin"
        val carbs = context?.getString(R.string.quick_tile_carbs) ?: "Carbs"
        return listOf(
            QuickTileValue("d1", insulin, 1f, WearJournalSync.TYPE_INSULIN),
            QuickTileValue("d2", insulin, 2f, WearJournalSync.TYPE_INSULIN),
            QuickTileValue("d4", insulin, 4f, WearJournalSync.TYPE_INSULIN),
            QuickTileValue("d20", carbs, 20f, WearJournalSync.TYPE_CARBS),
            QuickTileValue("d40", carbs, 40f, WearJournalSync.TYPE_CARBS),
            QuickTileValue("d60", carbs, 60f, WearJournalSync.TYPE_CARBS),
        )
    }

    fun values(context: Context? = Applic.app): List<QuickTileValue> {
        val stored = runCatching { prefs(context)?.getString(KEY_VALUES, null) }.getOrNull()
        val parsed = stored?.lineSequence()?.filter { it.isNotBlank() }?.mapNotNull { line ->
            val f = line.split(SEP)
            if (f.size < 4) return@mapNotNull null
            val amount = f[1].toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: return@mapNotNull null
            val type = f[2].toIntOrNull()?.takeIf {
                it == WearJournalSync.TYPE_INSULIN || it == WearJournalSync.TYPE_CARBS
            } ?: return@mapNotNull null
            QuickTileValue(f[0], f[3].trim().take(24).ifBlank { "–" }, amount, type)
        }?.toList().orEmpty()
        return if (parsed.size in MIN..MAX) parsed else defaults(context).take(MAX)
    }

    fun canAdd(context: Context? = Applic.app): Boolean = values(context).size < MAX

    fun canRemove(context: Context? = Applic.app): Boolean = values(context).size > MIN

    fun add(context: Context?, label: String, amount: Float, type: Int): Boolean {
        val current = values(context)
        if (current.size >= MAX) return false
        if (!amount.isFinite() || amount <= 0f) return false
        val clean = label.trim().take(24).ifBlank {
            if (type == WearJournalSync.TYPE_INSULIN) {
                context?.getString(R.string.quick_tile_insulin) ?: "Insulin"
            } else {
                context?.getString(R.string.quick_tile_carbs) ?: "Carbs"
            }
        }
        val next = current + QuickTileValue(
            id = "u" + System.nanoTime().toString(),
            label = clean,
            amount = amount,
            type = type,
        )
        store(context, next.take(MAX))
        return true
    }

    fun remove(context: Context?, id: String): Boolean {
        val current = values(context)
        if (current.size <= MIN) return false
        store(context, current.filterNot { it.id == id })
        return true
    }

    fun reset(context: Context?) {
        runCatching { prefs(context)?.edit()?.remove(KEY_VALUES)?.apply() }
        QuickTileService.update()
    }

    private fun store(context: Context?, items: List<QuickTileValue>) {
        val text = items.joinToString("\n") { item ->
            listOf(
                item.id,
                item.amount.toString(),
                item.type.toString(),
                item.label.replace('\n', ' ').replace(SEP, ' '),
            ).joinToString(SEP.toString())
        }
        runCatching { prefs(context)?.edit()?.putString(KEY_VALUES, text)?.apply() }
        QuickTileService.update()
    }

    fun formatAmount(amount: Float, type: Int): String =
        if (type == WearJournalSync.TYPE_INSULIN) {
            String.format(Locale.getDefault(), "%.1f U", amount)
        } else {
            amount.roundToInt().toString() + " g"
        }

    fun formatValue(value: QuickTileValue): String = formatAmount(value.amount, value.type)

    fun createEntry(value: QuickTileValue, nowMillis: Long = System.currentTimeMillis()): Boolean =
        WearJournalSync.sendAdd(
            timestampMs = nowMillis,
            type = value.type,
            amount = value.amount,
            presetId = 0L,
            title = value.label,
            note = "",
        )
}
