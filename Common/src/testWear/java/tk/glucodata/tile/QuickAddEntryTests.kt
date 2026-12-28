package tk.glucodata.tile

import org.junit.Assert.assertEquals
import org.junit.Test
import tk.glucodata.WearJournalSync

class QuickAddEntryTests {
    @Test fun insulinStepsInHalfUnitsAndStopsAtItsBounds() {
        var value = QuickAddEntry.start(WearJournalSync.TYPE_INSULIN)
        assertEquals(2f, value, 0f)
        value = QuickAddEntry.adjust(value, WearJournalSync.TYPE_INSULIN, 1)
        assertEquals(2.5f, value, 0f)
        value = QuickAddEntry.adjust(value, WearJournalSync.TYPE_INSULIN, -1)
        assertEquals(2f, value, 0f)
        var low = QuickAddEntry.INSULIN_MIN
        repeat(5) { low = QuickAddEntry.adjust(low, WearJournalSync.TYPE_INSULIN, -1) }
        assertEquals(QuickAddEntry.INSULIN_MIN, low, 0f)
        var high = QuickAddEntry.INSULIN_MAX
        repeat(5) { high = QuickAddEntry.adjust(high, WearJournalSync.TYPE_INSULIN, 1) }
        assertEquals(QuickAddEntry.INSULIN_MAX, high, 0f)
    }

    @Test fun carbsStepInFiveGramsAndStopAtTheirBounds() {
        var value = QuickAddEntry.start(WearJournalSync.TYPE_CARBS)
        assertEquals(20f, value, 0f)
        value = QuickAddEntry.adjust(value, WearJournalSync.TYPE_CARBS, 1)
        assertEquals(25f, value, 0f)
        value = QuickAddEntry.adjust(value, WearJournalSync.TYPE_CARBS, -1)
        assertEquals(20f, value, 0f)
        var low = QuickAddEntry.CARBS_MIN
        repeat(5) { low = QuickAddEntry.adjust(low, WearJournalSync.TYPE_CARBS, -1) }
        assertEquals(QuickAddEntry.CARBS_MIN, low, 0f)
        var high = QuickAddEntry.CARBS_MAX
        repeat(5) { high = QuickAddEntry.adjust(high, WearJournalSync.TYPE_CARBS, 1) }
        assertEquals(QuickAddEntry.CARBS_MAX, high, 0f)
    }

    @Test fun limitsAndStepsMatchTheJournalEntryDial() {
        assertEquals(0.5f, QuickAddEntry.step(WearJournalSync.TYPE_INSULIN), 0f)
        assertEquals(0.5f, QuickAddEntry.min(WearJournalSync.TYPE_INSULIN), 0f)
        assertEquals(30f, QuickAddEntry.max(WearJournalSync.TYPE_INSULIN), 0f)
        assertEquals(5f, QuickAddEntry.step(WearJournalSync.TYPE_CARBS), 0f)
        assertEquals(5f, QuickAddEntry.min(WearJournalSync.TYPE_CARBS), 0f)
        assertEquals(200f, QuickAddEntry.max(WearJournalSync.TYPE_CARBS), 0f)
    }
}
