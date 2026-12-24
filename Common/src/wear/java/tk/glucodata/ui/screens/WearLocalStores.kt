package tk.glucodata.ui.screens

import android.content.Context
import tk.glucodata.Applic
import tk.glucodata.Natives

/** Watch-local quick templates and favourite insulin presets; no phone changes needed. */
object WearJournalExtras {
    private const val PREFS = "wear_journal_extras"
    private const val KEY_TEMPLATES = "templates"
    private const val KEY_FAVOURITES = "favourite_presets"

    data class Template(val id: String, val name: String, val amount: Float, val type: Int)

    private fun prefs() = Applic.app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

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
            if (type == tk.glucodata.WearJournalSync.TYPE_INSULIN) "Insulin" else "Carbs"
        }
        val template = Template(System.nanoTime().toString(), clean, amount, type)
        store((templates() + template).takeLast(12))
    }

    fun removeTemplate(id: String) {
        store(templates().filterNot { it.id == id })
    }

    private fun store(items: List<Template>) {
        val text = items.joinToString("\n") { listOf(it.id, it.amount.toString(), it.type.toString(), it.name.replace('\n', ' ')).joinToString("\u001F") }
        runCatching { prefs()?.edit()?.putString(KEY_TEMPLATES, text)?.apply() }
    }

    fun favouritePresets(): Set<Long> =
        prefs()?.getStringSet(KEY_FAVOURITES, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    fun toggleFavouritePreset(presetId: Long) {
        val next = favouritePresets().toMutableSet()
        if (!next.add(presetId)) next.remove(presetId)
        runCatching { prefs()?.edit()?.putStringSet(KEY_FAVOURITES, next.map { it.toString() }.toSet())?.apply() }
    }
}

/** Watch-local insertion site rotation; helps remind where to place the next sensor. */
object WearSensorSite {
    private const val PREFS = "wear_sensor_site"
    private const val KEY_INDEX = "site_index"
    private const val KEY_LAST = "last_change_ms"
    val sites = listOf("Abdomen L", "Abdomen R", "Oberarm L", "Oberarm R", "Gesäß L", "Gesäß R")

    private fun prefs() = Applic.app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun index(): Int = runCatching { prefs()?.getInt(KEY_INDEX, 0) ?: 0 }.getOrDefault(0)
        .coerceIn(0, sites.lastIndex)

    fun lastChangeMs(): Long = runCatching { prefs()?.getLong(KEY_LAST, 0L) ?: 0L }.getOrDefault(0L)

    fun nextSite() { runCatching { prefs()?.edit()?.putInt(KEY_INDEX, (index() + 1) % sites.size)?.apply() } }

    fun markChanged() {
        runCatching { prefs()?.edit()?.putLong(KEY_LAST, System.currentTimeMillis())?.apply() }
    }
}

internal fun currentPanelSensorId(): String? = runCatching { Natives.lastsensorname() }.getOrNull()
