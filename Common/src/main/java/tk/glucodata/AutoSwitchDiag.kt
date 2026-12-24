package tk.glucodata

import android.content.Context
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * DIAGNOSE-TESTPHASE – nur für die Fehlersuche beim automatischen
 * Sensorwechsel. Diese Datei und ihre Aufrufstellen (Kommentar
 * "DIAGNOSE-TESTPHASE") können nach der Testphase vollständig entfernt werden.
 * Siehe docs/auto-switch-diagnose.md.
 *
 * The log is deliberately local and boring: one small text file per device,
 * written synchronously so the last line before a crash is not lost. On the
 * watch it is sent to the phone when the phone is reachable again; on the phone
 * it is shown under Settings -> Debug-Protokolle.
 */
object AutoSwitchDiag {
    /** Temporary switch: set to false to silence all diagnostic hooks. */
    const val ENABLED = true

    private const val LOG_ID = "AutoSwitchDiag"
    private const val FILE_NAME = "logs/auto-switch-diag.log"
    private const val MAX_BYTES = 128 * 1024L
    private const val SEND_MAX_CHARS = 32 * 1024
    private const val WATCH_SEND_INTERVAL_MS = 60_000L

    @Volatile private var lastWatchSendAtMs = 0L
    private val lock = Any()

    private fun file(): File? {
        val app = Applic.app ?: return null
        val dir = File(app.filesDir, "logs")
        if (!dir.exists() && !dir.mkdirs()) return null
        return File(app.filesDir, FILE_NAME)
    }

    /** Path for the phone's debug-log screen. */
    @JvmStatic
    fun fileName(): String = FILE_NAME

    @JvmStatic
    fun log(event: String, detail: String = "") {
        if (!ENABLED) return
        append("${stamp()} ${if (Applic.isWearable) "W" else "P"} $event${if (detail.isEmpty()) "" else " | $detail"}")
    }

    private fun append(line: String) {
        synchronized(lock) {
            runCatching {
                val target = file() ?: return
                if (target.length() > MAX_BYTES) {
                    val kept = target.readLines().takeLast(1200)
                    target.writeText(kept.joinToString("\n", postfix = "\n"))
                }
                target.appendText(line + "\n")
            }.onFailure { Log.stack(LOG_ID, "append", it) }
        }
        runCatching { Log.i(LOG_ID, line) }
    }

    private fun stamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())

    @JvmStatic
    fun snapshot(): String = synchronized(lock) {
        runCatching { file()?.takeIf { it.exists() }?.readText().orEmpty() }.getOrDefault("")
    }

    @JvmStatic
    fun clear() {
        synchronized(lock) {
            runCatching { file()?.delete() }
        }
    }

    /** Watch: send the current log to the phone. */
    @JvmStatic
    fun sendToPhone() {
        if (!ENABLED || !Applic.isWearable) return
        lastWatchSendAtMs = System.currentTimeMillis()
        val text = snapshot().takeLast(SEND_MAX_CHARS)
        if (text.isBlank()) {
            log("diag send skipped", "empty")
            return
        }
        val sender = MessageSender.getMessageSender()
        if (sender == null || !MessageSender.outgoingAllowed()) {
            log("diag send skipped", "no sender")
            return
        }
        MessageSender.scope.launch {
            runCatching {
                // The cached node set can be stale right after the phone returns.
                sender.findWearDevicesWithApp()
                sender.sendDiag(text.toByteArray(Charsets.UTF_8))
                log("diag sent to phone", "chars=${text.length}")
            }.onFailure { Log.stack(LOG_ID, "sendToPhone", it) }
        }
    }

    /** Watch: piggyback on contact from the phone, at most once a minute. */
    @JvmStatic
    fun onPhoneContact(reason: String) {
        if (!ENABLED || !Applic.isWearable) return
        val now = System.currentTimeMillis()
        if (now - lastWatchSendAtMs < WATCH_SEND_INTERVAL_MS) return
        log("phone contact", reason)
        sendToPhone()
    }

    /** Phone: append a log chunk sent by the watch. */
    @JvmStatic
    fun onWatchReport(sourceNodeId: String?, data: ByteArray?) {
        if (!ENABLED || data == null || data.isEmpty()) return
        val text = runCatching { String(data, Charsets.UTF_8) }.getOrNull() ?: return
        append("--- Watch-Log von ${sourceNodeId ?: "?"} ---")
        synchronized(lock) {
            runCatching {
                val target = file() ?: return
                target.appendText(text.trimEnd() + "\n--- Ende Watch-Log ---\n")
            }.onFailure { Log.stack(LOG_ID, "onWatchReport", it) }
        }
    }
}
