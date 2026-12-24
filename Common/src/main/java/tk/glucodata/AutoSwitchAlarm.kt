package tk.glucodata

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock

/**
 * Wake-capable tick for automatic sensor switching.
 *
 * The ownership arbitration normally runs on a ScheduledExecutor every minute.
 * A dozing watch stops that executor, so the switch could miss the whole night
 * with the setting still reading "on". While automatic switching is enabled
 * this alarm wakes the process every minute; it is cancelled when the setting
 * goes off.
 */
object AutoSwitchAlarm {
    const val INTERVAL_MS = 60_000L
    private const val LOG_ID = "AutoSwitchAlarm"
    private const val REQUEST_CODE = 0x4175

    private fun pending(context: Context): PendingIntent {
        val intent = Intent(context, AutoSwitchAlarmReceiver::class.java)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags)
    }

    @JvmStatic
    fun sync(enabled: Boolean = AutoSensorSwitch.isEnabled()) {
        val context = Applic.app ?: return
        runCatching {
            val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pending = pending(context)
            if (!enabled) {
                manager.cancel(pending)
                AutoSwitchDiag.log("alarm cancelled")
                return
            }
            val trigger = SystemClock.elapsedRealtime() + INTERVAL_MS
            if (Applic.isWearable) {
                // setAlarmClock is the one alarm Wear OS does not defer in doze.
                val wall = System.currentTimeMillis() + INTERVAL_MS
                manager.setAlarmClock(AlarmManager.AlarmClockInfo(wall, pending), pending)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger, pending)
            } else {
                manager.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger, pending)
            }
        }.onFailure { Log.stack(LOG_ID, "sync($enabled)", it) }
    }
}

/** DIAGNOSE-TESTPHASE: the diagnostic log line here is removable with AutoSwitchDiag. */
class AutoSwitchAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val app = context?.applicationContext as? Applic ?: return
        if (!AutoSensorSwitch.isEnabled()) return
        app.initproc()
        val lock = runCatching {
            (app.getSystemService(Context.POWER_SERVICE) as? PowerManager)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Juggluco::AutoSwitchAlarm")
                ?.apply {
                    setReferenceCounted(false)
                    acquire(20_000L)
                }
        }.getOrNull()
        AutoSwitchDiag.log("alarm wake")
        // Keep the CPU until the async tick finishes. The 20s timeout releases
        // it even if the process dies mid-tick.
        SensorOwnershipRuntime.wakeTick { runCatching { lock?.release() } }
    }
}
