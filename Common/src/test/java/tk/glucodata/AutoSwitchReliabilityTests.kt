package tk.glucodata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The automatic-switch handshake and heartbeat rules added for the
 * "phone off, watch did not take over" failure.
 */
class AutoSwitchReliabilityTests {
    @Test
    fun sensorAckRoundTripsAndRejectsNoise() {
        val payload = AutoSwitchAck.sensor(" 46HU804EBJ4 ")
        assertEquals("46HU804EBJ4", AutoSwitchAck.parseSensor(payload))
        assertNull(AutoSwitchAck.parseSensor(null))
        assertNull(AutoSwitchAck.parseSensor("sensor=".toByteArray()))
        assertNull(AutoSwitchAck.parseSensor("toggles=123".toByteArray()))
        assertNull(AutoSwitchAck.parseSensor("sensor=x".toByteArray() + ByteArray(600) { 32 }))
    }

    @Test
    fun toggleAckCarriesTheExactStateHash() {
        val payload = WearToggleSync.encode(
            listOf(WearToggleSync.Toggle(WearToggleSync.SCOPE_PREF, AutoSensorSwitch.TOGGLE_ID, true)),
        )
        val hash = payload.contentHashCode()
        assertEquals(hash, AutoSwitchAck.parseToggles(AutoSwitchAck.toggles(hash)))
        assertNull(AutoSwitchAck.parseToggles("toggles=abc".toByteArray()))
        assertNull(AutoSwitchAck.parseToggles("sensor=42".toByteArray()))
    }

    @Test
    fun aSilentPeerIsGoneAfterTheHeartbeatDeadline() {
        val silentAfter = 5L * 60_000L
        assertTrue(
            resolvePeerGone(
                autoSwitchEnabled = true,
                undiscoverableForMs = -1L,
                graceMs = 30_000L,
                msSincePeerReport = silentAfter,
                silentAfterMs = silentAfter,
            ),
        )
        assertFalse(
            resolvePeerGone(
                autoSwitchEnabled = true,
                undiscoverableForMs = -1L,
                graceMs = 30_000L,
                msSincePeerReport = silentAfter - 1L,
                silentAfterMs = silentAfter,
            ),
        )
        // Before any report has ever been seen, silence alone cannot declare
        // the peer gone; the normal ownership rule handles it.
        assertFalse(
            resolvePeerGone(
                autoSwitchEnabled = true,
                undiscoverableForMs = -1L,
                graceMs = 30_000L,
                msSincePeerReport = -1L,
                silentAfterMs = silentAfter,
            ),
        )
        assertFalse(
            resolvePeerGone(
                autoSwitchEnabled = false,
                undiscoverableForMs = -1L,
                graceMs = 30_000L,
                msSincePeerReport = silentAfter * 10L,
                silentAfterMs = silentAfter,
            ),
        )
    }
}
