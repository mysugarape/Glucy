package tk.glucodata

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Notes in the served journal and in the watch command, plus backwards compatibility. */
class WearJournalNotesCodecTests {
    private val noteText = "Vor dem Frühstück, 30 g"

    private fun journalFrame(notes: String?): ByteArray {
        val bytes = ByteArrayOutputStream()
        val out = DataOutputStream(bytes)
        out.writeByte(WearJournalSync.VERSION)
        out.writeByte(1)
        out.writeShort(1)
        out.writeLong(1_700_000_000_000L)
        out.writeLong(7L)
        out.writeByte(WearJournalSync.TYPE_CARBS)
        out.writeFloat(30f)
        val title = "Carbs 30 g".toByteArray(Charsets.UTF_8)
        out.writeByte(title.size)
        out.write(title)
        out.writeLong(0L)
        out.writeByte(0)
        out.writeShort(0)
        val identity = "wear:node-1:7".toByteArray(Charsets.UTF_8)
        out.writeShort(1)
        out.writeByte(identity.size)
        out.write(identity)
        out.writeShort(1)
        out.writeShort(0)
        if (notes != null) {
            val encoded = notes.toByteArray(Charsets.UTF_8)
            out.writeShort(1)
            out.writeShort(encoded.size)
            out.write(encoded)
        }
        out.writeShort(0)
        return bytes.toByteArray()
    }

    private fun commandFrame(
        command: Int = WearJournalSync.CMD_EDIT,
        identity: String? = "wear:node-1:7",
        note: String = noteText,
        title: String = "Carbs 30 g",
    ): ByteArray {
        val bytes = ByteArrayOutputStream()
        val out = DataOutputStream(bytes)
        out.writeByte(WearJournalSync.VERSION)
        out.writeByte(command)
        out.writeLong(1_700_000_000_000L)
        out.writeLong(42L)
        out.writeByte(WearJournalSync.TYPE_CARBS)
        out.writeFloat(30f)
        out.writeLong(0L)
        if (identity != null) {
            val encoded = identity.toByteArray(Charsets.UTF_8)
            out.writeShort(encoded.size)
            out.write(encoded)
        }
        val noteBytes = note.toByteArray(Charsets.UTF_8)
        out.writeShort(noteBytes.size)
        out.write(noteBytes)
        val titleBytes = title.toByteArray(Charsets.UTF_8)
        out.writeShort(titleBytes.size)
        out.write(titleBytes)
        return bytes.toByteArray()
    }

    @Test
    fun aServedNoteIsAttachedToItsEntry() {
        val journal = WearJournalSync.decode(journalFrame(noteText))
        assertEquals(1, journal.entries.size)
        assertEquals(noteText, journal.entries[0].note)
        assertEquals("wear:node-1:7", journal.entries[0].entryIdentity)
    }

    @Test
    fun aPayloadWithoutTheNoteBlockStillDecodesTheEntry() {
        val journal = WearJournalSync.decode(journalFrame(null))
        assertEquals(1, journal.entries.size)
        assertEquals("", journal.entries[0].note)
        assertEquals(30f, journal.entries[0].amount, 0.0001f)
    }

    @Test
    fun anEditCommandCarriesNoteAndTitle() {
        val command = WearJournalSync.decodeCommand(commandFrame())
        assertNotNull(command)
        assertEquals(WearJournalSync.CMD_EDIT, command!!.command)
        assertEquals(42L, command.id)
        assertEquals(noteText, command.note)
        assertEquals("Carbs 30 g", command.title)
        assertEquals("wear:node-1:7", command.entryIdentity)
    }

    @Test
    fun anOlderCommandWithoutTheOptionalTextsStillDecodes() {
        val out = ByteArrayOutputStream()
        val data = DataOutputStream(out)
        data.writeByte(WearJournalSync.VERSION)
        data.writeByte(WearJournalSync.CMD_ADD)
        data.writeLong(1_700_000_000_000L)
        data.writeLong(0L)
        data.writeByte(WearJournalSync.TYPE_INSULIN)
        data.writeFloat(2.5f)
        data.writeLong(11L)
        val identity = "wear:node-1:8".toByteArray(Charsets.UTF_8)
        data.writeShort(identity.size)
        data.write(identity)
        val command = WearJournalSync.decodeCommand(out.toByteArray())
        assertNotNull(command)
        assertEquals(WearJournalSync.CMD_ADD, command!!.command)
        assertEquals("wear:node-1:8", command.entryIdentity)
        assertEquals("", command.note)
        assertEquals("", command.title)
    }

    @Test
    fun aCutOffNoteDoesNotLoseTheCommand() {
        val full = commandFrame()
        val cut = full.copyOf(full.size - 4)
        val command = WearJournalSync.decodeCommand(cut)
        assertNotNull(command)
        assertEquals(42L, command!!.id)
    }

    @Test
    fun shortAndMalformedCommandFramesAreRejected() {
        assertNull(WearJournalSync.decodeCommand(byteArrayOf(WearJournalSync.VERSION.toByte(), 1)))
    }
}
