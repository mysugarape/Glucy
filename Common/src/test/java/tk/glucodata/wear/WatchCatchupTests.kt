package tk.glucodata.wear

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tk.glucodata.WearSync2

class WatchCatchupTests {

    @Test
    fun requestRoundTripsAndKeepsPerSensorStarts() {
        val request = WatchCatchup.Request(
            ticket = 42L,
            endSec = 1_800_000_000L,
            fromSecBySerial = linkedMapOf(
                "ABC123" to 1_799_900_000L,
                "DEF456" to 1_799_950_000L,
            ),
        )
        val decoded = WatchCatchup.decode(WatchCatchup.encode(request))
        assertEquals(request, decoded)
    }

    @Test
    fun requestRejectsWrongTagTruncationAndTooManySensors() {
        val valid = WatchCatchup.encode(
            WatchCatchup.Request(7L, 1_800_000_000L, mapOf("ABC" to 1_799_999_000L)),
        )
        assertNotNull(WatchCatchup.decode(valid))
        val badTag = valid.copyOf().also { ByteBuffer.wrap(it).putInt(1, 0x00000000) }
        assertNull(WatchCatchup.decode(badTag))
        assertNull(WatchCatchup.decode(valid.copyOf(valid.size - 1)))
        assertFalse(
            runCatching {
                WatchCatchup.encode(
                    WatchCatchup.Request(
                        9L,
                        1_800_000_000L,
                        (1..WatchCatchup.MAX_SENSORS + 1).associate { "S$it" to 1_799_999_000L },
                    ),
                )
            }.isSuccess,
        )
    }

    @Test
    fun catchupChunkCarriesFlagAndTicketWithoutChangingLegacyPrefix() {
        val serial = "493008040"
        val triples = longArrayOf(1_795_000_020L, 1100L, 1080L)
        val legacy = WearSync2.encodeChunk(serial, triples, 0, 1, true, 0L)
        val catchup = WearSync2.encodeChunk(
            serial = serial,
            triples = triples,
            offset = 0,
            count = 1,
            final = true,
            libre3Grid = 0L,
            includeSealedTrailer = false,
            freezeEnabled = false,
            sealedMgdl10 = null,
            sealedViewModes = null,
            catchupTicket = 77L,
        )
        assertEquals(1, legacy[1].toInt())
        assertEquals(1 or 32, catchup[1].toInt())
        assertEquals(legacy[0], catchup[0])
        assertTrue(catchup.copyOfRange(2, legacy.size).contentEquals(legacy.copyOfRange(2, legacy.size)))
        val buf = ByteBuffer.wrap(catchup)
        buf.get()
        buf.get()
        val count = buf.short.toInt() and 0xffff
        val serialLen = buf.get().toInt() and 0xff
        val trailerAt = buf.position() + serialLen + count * 16
        val trailers = WearSync2.decodeTrailers(buf, trailerAt, count)
        assertEquals(77L, trailers.catchupTicket)
        assertEquals(0L, trailers.repairTicket)
    }

    @Test
    fun catchupStartUsesLastOwnValueWithOverlapAndFourteenDayFloor() {
        val nowSec = 1_800_000_000L
        val floor = nowSec - 14L * 24L * 3600L
        val lastOwn = nowSec - 3600L
        assertEquals(floor, WearSync2.incrementalFromSec(nowSec, 0L, false))
        assertEquals(lastOwn - 15L * 60L, WearSync2.incrementalFromSec(nowSec, lastOwn, false))
        assertEquals(floor, WearSync2.incrementalFromSec(nowSec, floor - 10_000L, false))
    }
}
