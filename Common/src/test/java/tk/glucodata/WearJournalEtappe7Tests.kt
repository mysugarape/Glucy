package tk.glucodata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Outbox, notes and edits added with the watch journal enhancements. */
class WearJournalEtappe7Tests {
    private val add = WearJournalSync.Pending(
        identity = "wear:node-1:7",
        command = WearJournalSync.CMD_ADD,
        timestampMs = 1_700_000_000_000L,
        entryId = 0L,
        type = WearJournalSync.TYPE_CARBS,
        amount = 30f,
        presetId = 0L,
        sentOnce = false,
        title = "Carbs 30 g",
        note = "Vor dem Frühstück",
    )

    @Test
    fun aNoteSurvivesThePersistedOutbox() {
        val restored = WearJournalSync.decodeOutbox(WearJournalSync.encodeOutbox(listOf(add)))
        assertEquals(listOf(add), restored)
        assertEquals("Vor dem Frühstück", restored[0].note)
    }

    @Test
    fun anOlderQueueLineWithoutANoteStillDecodes() {
        val sep = "\u001F"
        val oldLine = listOf(
            "wear:old:1", WearJournalSync.CMD_ADD.toString(), "1700000000000", "0",
            WearJournalSync.TYPE_CARBS.toString(), "30.0", "0", "false", "Carbs 30 g",
        ).joinToString(sep)
        val restored = WearJournalSync.decodeOutbox(oldLine)
        assertEquals(1, restored.size)
        assertEquals("", restored[0].note)
    }

    @Test
    fun aPendingNoteIsShownBeforeTheSync() {
        val served = WearJournalSync.Journal(enabled = true, identityEcho = true)
        val shown = WearJournalSync.displayJournal(served, listOf(add))
        assertEquals(1, shown.entries.size)
        assertTrue(shown.entries[0].pending)
        assertEquals("Vor dem Frühstück", shown.entries[0].note)
    }

    @Test
    fun anEditInTheOutboxSurvivesAndCanRepeatWithoutEcho() {
        val edit = add.copy(command = WearJournalSync.CMD_EDIT, entryId = 42L, sentOnce = true, note = "Nach dem Essen")
        val restored = WearJournalSync.decodeOutbox(WearJournalSync.encodeOutbox(listOf(edit)))
        assertEquals(listOf(edit), restored)
        assertTrue("an edit names the phone row, so it is safe to repeat", WearJournalSync.mayRepeat(edit, false))
    }

    @Test
    fun anEditIsConfirmedOnlyByTheSameRowTimeAndAmount() {
        val edit = add.copy(command = WearJournalSync.CMD_EDIT, entryId = 42L, sentOnce = true, note = "neu")
        val matching = WearJournalSync.Entry(
            timestampMs = edit.timestampMs, id = 42L, type = edit.type, amount = edit.amount,
            title = "Carbs 30 g", note = "neu",
        )
        val served = WearJournalSync.Journal(enabled = true, entries = listOf(matching), identityEcho = true)
        assertTrue(WearJournalSync.confirmedBy(served, edit))
        assertFalse(WearJournalSync.confirmedBy(served.copy(entries = listOf(matching.copy(timestampMs = edit.timestampMs + 1))), edit))
        assertFalse(WearJournalSync.confirmedBy(served.copy(entries = listOf(matching.copy(amount = 31f))), edit))
    }

    @Test
    fun aPendingEditIsNotShownAsANewEntry() {
        val served = WearJournalSync.Journal(enabled = true, identityEcho = true)
        val edit = add.copy(command = WearJournalSync.CMD_EDIT, entryId = 42L)
        val shown = WearJournalSync.displayJournal(served, listOf(edit))
        assertTrue(shown.entries.isEmpty())
    }
}
