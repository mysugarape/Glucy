package tk.glucodata.wear

import java.nio.ByteBuffer
import java.util.Locale

/**
 * Phone-initiated history catch-up request (phone asks the watch for values
 * stored while the phone was away).
 *
 * The request lists at most [MAX_SENSORS] sensors and, per sensor, the first
 * wire second the phone wants. [endSec] bounds the reply to the request time.
 * The request travels on the existing `/sync2/req` path; older watches ignore
 * it, and new watches only answer this tagged shape.
 */
internal object WatchCatchup {
    private const val VERSION = 1
    private const val REQUEST_TAG = 0x48435231 // HCR1
    private const val MAX_PAYLOAD_BYTES = 1024
    const val MAX_SENSORS = WearHistoryRepair.MAX_SENSORS

    data class Request(
        val ticket: Long,
        val endSec: Long,
        val fromSecBySerial: Map<String, Long>,
    )

    fun encode(request: Request): ByteArray {
        require(request.ticket != 0L)
        require(request.endSec > 0L)
        require(request.fromSecBySerial.isNotEmpty() && request.fromSecBySerial.size <= MAX_SENSORS)
        val buf = ByteBuffer.allocate(MAX_PAYLOAD_BYTES)
        buf.put(VERSION.toByte())
        buf.putInt(REQUEST_TAG)
        buf.putLong(request.ticket)
        buf.putLong(request.endSec)
        buf.put(request.fromSecBySerial.size.toByte())
        for ((serial, fromSec) in request.fromSecBySerial) {
            val id = serial.toByteArray(Charsets.UTF_8)
            require(id.size in 1..255)
            require(fromSec > 0L && fromSec <= request.endSec)
            buf.put(id.size.toByte())
            buf.put(id)
            buf.putLong(fromSec)
        }
        return buf.array().copyOf(buf.position())
    }

    fun decode(data: ByteArray?): Request? {
        if (data == null) return null
        return runCatching {
            val buf = ByteBuffer.wrap(data)
            require(buf.remaining() in 1..MAX_PAYLOAD_BYTES)
            require(buf.get().toInt() == VERSION)
            require(buf.int == REQUEST_TAG)
            val ticket = buf.long
            require(ticket != 0L)
            val endSec = buf.long
            require(endSec > 0L)
            val count = buf.get().toInt() and 0xff
            require(count in 1..MAX_SENSORS)
            val fromBySerial = LinkedHashMap<String, Long>()
            val seen = HashSet<String>()
            repeat(count) {
                val len = buf.get().toInt() and 0xff
                require(len in 1..255 && buf.remaining() >= len + 8)
                val id = ByteArray(len).also(buf::get)
                val serial = String(id, Charsets.UTF_8)
                require(serial.isNotBlank())
                require(seen.add(serial.lowercase(Locale.ROOT)))
                val fromSec = buf.long
                require(fromSec > 0L && fromSec <= endSec)
                fromBySerial[serial] = fromSec
            }
            require(!buf.hasRemaining())
            Request(ticket, endSec, fromBySerial)
        }.getOrNull()
    }
}
