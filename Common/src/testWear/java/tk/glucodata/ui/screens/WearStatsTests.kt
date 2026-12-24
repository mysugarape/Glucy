package tk.glucodata.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tk.glucodata.GlucosePoint

class WearStatsTests {
    private val now = 1_700_000_000_000L
    private val day = 24L * 60L * 60L * 1000L

    @Test
    fun computesTirAverageAndGmiForTheWindow() {
        val points = listOf(
            GlucosePoint(now - 1_000L, 100f),
            GlucosePoint(now - 2_000L, 180f),
            GlucosePoint(now - 3_000L, 69f),
            GlucosePoint(now - 4_000L, 70f),
            GlucosePoint(now - day - 1L, 300f),
            GlucosePoint(now - 5_000L, 0f),
            GlucosePoint(now - 6_000L, Float.NaN),
        )
        val stats = computeWearStats(points, now, day)
        assertEquals(4, stats.readings)
        assertEquals(75f, stats.tirPercent!!, 0.001f)
        assertEquals(104.75f, stats.averageMgDl!!, 0.001f)
        assertEquals(3.31f + 0.02392f * 104.75f, stats.gmiPercent!!, 0.001f)
    }

    @Test
    fun aWindowWithoutReadingsHasNoValues() {
        val stats = computeWearStats(emptyList(), now, day)
        assertEquals(0, stats.readings)
        assertNull(stats.tirPercent)
        assertNull(stats.averageMgDl)
        assertNull(stats.gmiPercent)
    }

    @Test
    fun onlyReadingsInsideTheSelectedPeriodCount() {
        val week = 7L * day
        val points = listOf(
            GlucosePoint(now - day, 120f),
            GlucosePoint(now - 3L * day, 120f),
            GlucosePoint(now - 7L * day, 120f),
            GlucosePoint(now - 7L * day - 1L, 200f),
            GlucosePoint(now + 1L, 200f),
        )
        assertEquals(3, computeWearStats(points, now, week).readings)
        assertEquals(1, computeWearStats(points, now, day).readings)
    }
}
