package tk.glucodata.tile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tk.glucodata.WearJournalSync

class QuickAddTileConfigTests {
    @Test fun legacyLinesWithoutPresetIdStillLoad() {
        val line = listOf("d1", "2.0", WearJournalSync.TYPE_INSULIN.toString(), "NovoRapid")
            .joinToString("\u001F")
        val parsed = QuickAddTileConfig.decodeValues(line)
        assertEquals(1, parsed.size)
        assertEquals("NovoRapid", parsed[0].label)
        assertEquals(0L, parsed[0].presetId)
        assertTrue(parsed[0].isInsulin)
    }

    @Test fun insulinPresetIdSurvivesTheStore() {
        val values = listOf(
            QuickTileValue("a", "NovoRapid", 4f, WearJournalSync.TYPE_INSULIN, presetId = 7L),
            QuickTileValue("b", "Apfel", 15f, WearJournalSync.TYPE_CARBS),
            QuickTileValue("c", "Basal", 8f, WearJournalSync.TYPE_INSULIN, presetId = 9L),
            QuickTileValue("d", "Brot", 40f, WearJournalSync.TYPE_CARBS),
        )
        val decoded = QuickAddTileConfig.decodeValues(QuickAddTileConfig.encodeValues(values))
        assertEquals(values, decoded)
    }

    @Test fun badLinesDropAndBlankLabelsStayReadable() {
        val line = listOf("x", "1.5", WearJournalSync.TYPE_INSULIN.toString(), " ", "12")
            .joinToString("\u001F")
        val parsed = QuickAddTileConfig.decodeValues(line)
        assertEquals(1, parsed.size)
        assertEquals(12L, parsed[0].presetId)
        assertTrue(parsed[0].label.isNotBlank())
        assertTrue(QuickAddTileConfig.decodeValues("broken\n\u001Fx\u001Fy").isEmpty())
    }

    @Test fun amountsReadAsUnitsAndGrams() {
        val insulin = QuickAddTileConfig.formatAmount(4f, WearJournalSync.TYPE_INSULIN)
        assertTrue(insulin.startsWith("4"))
        assertTrue(insulin.endsWith(" U"))
        assertEquals("40 g", QuickAddTileConfig.formatAmount(40f, WearJournalSync.TYPE_CARBS))
    }

    @Test fun activeIndexFindsTheLastLoggedValue() {
        val values = listOf(
            QuickTileValue("a", "NovoRapid", 4f, WearJournalSync.TYPE_INSULIN),
            QuickTileValue("b", "Apfel", 15f, WearJournalSync.TYPE_CARBS),
            QuickTileValue("c", "Brot", 40f, WearJournalSync.TYPE_CARBS),
        )
        assertEquals(2, QuickAddTileConfig.activeIndexIn(values, "c"))
        assertEquals(-1, QuickAddTileConfig.activeIndexIn(values, "gone"))
        assertEquals(-1, QuickAddTileConfig.activeIndexIn(values, null))
        assertEquals(-1, QuickAddTileConfig.activeIndexIn(values, " "))
    }
}
