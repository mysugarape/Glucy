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
    /** Phone insulin-library id; 0 for carbs and manual insulin names. */
    val presetId: Long = 0L,
) {
    val isInsulin: Boolean get() = type == WearJournalSync.TYPE_INSULIN
}

/**
 * Watch-local configuration of the quick-add tile: four to six fixed values
 * that are logged with a single tap. Insulin values picked from the phone's
 * insulin library carry the library id; the phone then links the dose to that
 * insulin type (and its IOB curve). Carb values can come from the phone's food
 * library with the carbs prefilled, and still log through the same journal
 * outbox as the journal screens.
 */
object QuickAddTileConfig {
    private const val PREFS = "wear_quick_add_tile"
    private const val KEY_VALUES = "values"
    private const val KEY_ACTIVE = "active"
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
        val parsed = decodeValues(stored)
        return if (parsed.size in MIN..MAX) parsed else defaults(context).take(MAX)
    }

    /** Parses the stored lines; a line without a preset id still loads with id 0. */
    internal fun decodeValues(stored: String?): List<QuickTileValue> = stored
        ?.lineSequence()
        ?.filter { it.isNotBlank() }
        ?.mapNotNull { line ->
            val f = line.split(SEP)
            if (f.size < 4) return@mapNotNull null
            val amount = f[1].toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: return@mapNotNull null
            val type = f[2].toIntOrNull()?.takeIf {
                it == WearJournalSync.TYPE_INSULIN || it == WearJournalSync.TYPE_CARBS
            } ?: return@mapNotNull null
            val presetId = f.getOrNull(4)?.toLongOrNull()?.takeIf { it > 0L } ?: 0L
            QuickTileValue(f[0], f[3].trim().take(24).ifBlank { "–" }, amount, type, presetId)
        }
        ?.toList()
        .orEmpty()

    internal fun encodeValues(items: List<QuickTileValue>): String =
        items.joinToString("\n") { item ->
            listOf(
                item.id,
                item.amount.toString(),
                item.type.toString(),
                item.label.replace('\n', ' ').replace(SEP, ' '),
                item.presetId.toString(),
            ).joinToString(SEP.toString())
        }

    fun canAdd(context: Context? = Applic.app): Boolean = values(context).size < MAX

    fun canRemove(context: Context? = Applic.app): Boolean = values(context).size > MIN

    fun add(
        context: Context?,
        label: String,
        amount: Float,
        type: Int,
        presetId: Long = 0L,
    ): Boolean {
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
            presetId = presetId.takeIf { it > 0L && type == WearJournalSync.TYPE_INSULIN } ?: 0L,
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
        runCatching {
            prefs(context)?.edit()?.remove(KEY_VALUES)?.remove(KEY_ACTIVE)?.apply()
        }
        QuickTileService.update()
    }

    /** Remembers the value logged last so the tile can highlight it. */
    fun markActive(context: Context?, id: String) {
        runCatching { prefs(context)?.edit()?.putString(KEY_ACTIVE, id)?.apply() }
        QuickTileService.update()
    }

    /** Index of the value logged last, or -1 when none is stored. */
    fun activeIndex(context: Context? = Applic.app): Int {
        val id = runCatching { prefs(context)?.getString(KEY_ACTIVE, null) }.getOrNull()
        return activeIndexIn(values(context), id)
    }

    internal fun activeIndexIn(items: List<QuickTileValue>, id: String?): Int =
        if (id.isNullOrBlank()) -1 else items.indexOfFirst { it.id == id }

    private fun store(context: Context?, items: List<QuickTileValue>) {
        runCatching { prefs(context)?.edit()?.putString(KEY_VALUES, encodeValues(items))?.apply() }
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
            presetId = if (value.isInsulin) value.presetId else 0L,
            title = value.label,
            note = "",
        )
}
