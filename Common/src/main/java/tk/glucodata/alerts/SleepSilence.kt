package tk.glucodata.alerts

import android.content.Context
import tk.glucodata.Applic

/**
 * Sleep silence: an opt-in, per-device choice to keep every alarm quiet
 * while the system runs Do Not Disturb or a sleep mode.
 *
 * Each device reads and writes its own copy in the shared alert
 * preferences file, so the phone and the watch can make different
 * choices, and a change on one device needs no phone–watch sync.
 *
 * The rule is read at the moment an alarm fires, from the one path that
 * already decides alert output ([tk.glucodata.AlertDeliveryPolicy]).
 * Turning the option on therefore does not require a restart, and it
 * never changes alert evaluation, thresholds, episodes or retries.
 */
object SleepSilence {
    private const val PREFS_NAME = "tk.glucodata.alerts"
    const val KEY_ENABLED = "sleep_silence_enabled"

    /** The current device's choice. Off by default. */
    @JvmStatic
    fun isEnabled(): Boolean {
        val app = Applic.app ?: return false
        return app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)
    }

    /** Stores this device's choice. */
    @JvmStatic
    fun setEnabled(enabled: Boolean) {
        val app = Applic.app ?: return
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
    }
}

