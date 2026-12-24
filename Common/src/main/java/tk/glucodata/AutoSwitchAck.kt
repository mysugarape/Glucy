package tk.glucodata

import java.nio.charset.StandardCharsets

/**
 * Tiny acknowledgement payloads for automatic sensor switching.
 *
 * The Data Layer accepting a message only means it was queued, not that the
 * other device applied it. The watch answers each applied sensor setup and
 * toggle state on its own path; the phone keeps repeating until that answer
 * arrives.
 *
 * Plain UTF-8, no JSON, so it is cheap and safe to parse on either side.
 */
internal object AutoSwitchAck {
    private const val SENSOR_PREFIX = "sensor="
    private const val TOGGLE_PREFIX = "toggles="

    @JvmStatic
    fun sensor(sensorId: String): ByteArray =
        (SENSOR_PREFIX + sensorId.trim()).toByteArray(StandardCharsets.UTF_8)

    @JvmStatic
    fun parseSensor(data: ByteArray?): String? {
        val text = text(data) ?: return null
        if (!text.startsWith(SENSOR_PREFIX)) return null
        return text.removePrefix(SENSOR_PREFIX).trim().takeIf { it.isNotEmpty() }
    }

    @JvmStatic
    fun toggles(hash: Int): ByteArray =
        (TOGGLE_PREFIX + hash).toByteArray(StandardCharsets.UTF_8)

    @JvmStatic
    fun parseToggles(data: ByteArray?): Int? {
        val text = text(data) ?: return null
        if (!text.startsWith(TOGGLE_PREFIX)) return null
        return text.removePrefix(TOGGLE_PREFIX).trim().toIntOrNull()
    }

    private fun text(data: ByteArray?): String? {
        if (data == null || data.isEmpty() || data.size > 512) return null
        return runCatching { String(data, StandardCharsets.UTF_8).trim() }.getOrNull()
    }
}
