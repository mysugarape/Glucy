package tk.glucodata.tile

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import tk.glucodata.MainActivity
import tk.glucodata.R
import tk.glucodata.ui.PendingNavigation
import tk.glucodata.ui.WearRoutes

/**
 * Invisible one-tap receiver for the quick-add tile. The tile passes the cell
 * index, this activity logs that fixed value through the journal outbox and
 * finishes at once with a short confirmation toast. The header pill passes
 * [SLOT_ENTRY] instead and opens the manual entry (type choice and crown
 * amount dial) in the app.
 */
class QuickAddActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val slot = intent?.getIntExtra(EXTRA_SLOT, -1) ?: -1
        if (slot == SLOT_ENTRY) {
            openEntry()
            finish()
            overridePendingTransition(0, 0)
            return
        }
        val value = QuickTileConfigLookup.value(this, slot)
        if (value != null) {
            val ok = runCatching { QuickAddTileConfig.createEntry(value) }.getOrDefault(false)
            if (ok) {
                runCatching { QuickAddTileConfig.markActive(this, value.id) }
            }
            val message = if (ok) {
                getString(
                    R.string.quick_tile_added,
                    value.label + " " + QuickAddTileConfig.formatValue(value),
                )
            } else {
                getString(R.string.quick_tile_failed)
            }
            Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        }
        finish()
        overridePendingTransition(0, 0)
    }

    private fun openEntry() {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(PendingNavigation.EXTRA_ROUTE, WearRoutes.QUICK_ADD),
            )
        }
    }

    companion object {
        const val EXTRA_SLOT = "slot"

        /** Slot marker for the header pill: open the manual entry instead of logging a value. */
        const val SLOT_ENTRY = -2
    }
}

private object QuickTileConfigLookup {
    fun value(context: android.content.Context, slot: Int): QuickTileValue? =
        if (slot < 0) null else QuickAddTileConfig.values(context).getOrNull(slot)
}
