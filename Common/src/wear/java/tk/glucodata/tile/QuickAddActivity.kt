package tk.glucodata.tile

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import tk.glucodata.R

/**
 * Invisible one-tap receiver for the quick-add tile. The tile passes the cell
 * index, this activity logs that fixed value through the journal outbox and
 * finishes at once with a short confirmation toast.
 */
class QuickAddActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val slot = intent?.getIntExtra(EXTRA_SLOT, -1) ?: -1
        val value = QuickTileConfigLookup.value(this, slot)
        if (value != null) {
            val ok = runCatching { QuickAddTileConfig.createEntry(value) }.getOrDefault(false)
            val message = if (ok) {
                getString(R.string.quick_tile_added, QuickAddTileConfig.formatValue(value))
            } else {
                getString(R.string.quick_tile_failed)
            }
            Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        }
        finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_SLOT = "slot"
    }
}

private object QuickTileConfigLookup {
    fun value(context: android.content.Context, slot: Int): QuickTileValue? =
        if (slot < 0) null else QuickAddTileConfig.values(context).getOrNull(slot)
}
