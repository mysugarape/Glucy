package tk.glucodata.tile

import tk.glucodata.WearJournalSync

/**
 * Rules of the manual quick entry opened by the quick-add tile's header pill:
 * a chosen insulin type or carbs, then an amount set in the journal's usual
 * steps (0.5 U or 5 g) and written through the same journal outbox as the
 * fixed tile values. Kept free of Android types so the dial maths stays
 * testable on the JVM.
 */
internal object QuickAddEntry {
    const val INSULIN_STEP = 0.5f
    const val CARBS_STEP = 5f
    const val INSULIN_MIN = 0.5f
    const val CARBS_MIN = 5f
    const val INSULIN_MAX = 30f
    const val CARBS_MAX = 200f
    const val INSULIN_START = 2f
    const val CARBS_START = 20f

    fun step(type: Int): Float =
        if (type == WearJournalSync.TYPE_INSULIN) INSULIN_STEP else CARBS_STEP

    fun min(type: Int): Float =
        if (type == WearJournalSync.TYPE_INSULIN) INSULIN_MIN else CARBS_MIN

    fun max(type: Int): Float =
        if (type == WearJournalSync.TYPE_INSULIN) INSULIN_MAX else CARBS_MAX

    fun start(type: Int): Float =
        if (type == WearJournalSync.TYPE_INSULIN) INSULIN_START else CARBS_START

    /** One crown or button step: [direction] -1 lowers, +1 raises, clamped to the type range. */
    fun adjust(value: Float, type: Int, direction: Int): Float =
        (value + step(type) * direction).coerceIn(min(type), max(type))

    fun format(amount: Float, type: Int): String =
        QuickAddTileConfig.formatAmount(amount, type)

    fun createEntry(
        type: Int,
        amount: Float,
        presetId: Long,
        title: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean = WearJournalSync.sendAdd(
        timestampMs = nowMillis,
        type = type,
        amount = amount,
        presetId = if (type == WearJournalSync.TYPE_INSULIN) presetId else 0L,
        title = title,
        note = "",
    )
}
