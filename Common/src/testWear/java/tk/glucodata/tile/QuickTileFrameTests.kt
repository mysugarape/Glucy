package tk.glucodata.tile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class QuickTileFrameTests {
    @Test fun gridStaysInsideARoundSurface() {
        val density = 2f
        val screenDp = 192f
        val size = QuickTileFrame.size(192, 192, density)
        QuickTileFrame.cells(6).forEach { cell ->
            val corners = listOf(
                cell.left to cell.top,
                cell.right to cell.top,
                cell.left to cell.bottom,
                cell.right to cell.bottom,
            )
            corners.forEach { (x, y) ->
                val dx = (x - 0.5f) * size.widthPx / density
                val dy = (y - 0.5f) * size.heightPx / density
                assertTrue("corner (${x},${y}) must fit the round tile", hypot(dx, dy) <= screenDp / 2f + 1f)
            }
        }
    }

    @Test fun fourValuesUseTwoRowsAndSixUseThree() {
        val four = QuickTileFrame.cells(4)
        val six = QuickTileFrame.cells(6)
        assertEquals(4, four.size)
        assertEquals(6, six.size)
        assertTrue("two rows are taller", four[0].bottom - four[0].top > six[0].bottom - six[0].top)
        assertEquals(four[0].top, four[1].top, 0.0001f)
        assertEquals(six[0].top, six[1].top, 0.0001f)
        assertTrue("third row exists for six values", six[4].top > six[0].bottom)
    }

    @Test fun fifthValueIsCentredInItsRow() {
        val five = QuickTileFrame.cells(5)
        val last = five.last()
        val middle = (last.left + last.right) / 2f
        assertEquals(0.5f, middle, 0.0001f)
    }

    @Test fun cellsDoNotOverlap() {
        val cells = QuickTileFrame.cells(6)
        for (i in cells.indices) {
            for (j in i + 1 until cells.size) {
                val a = cells[i]
                val b = cells[j]
                val overlap = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom
                assertTrue("cells $i and $j overlap", !overlap)
            }
        }
    }

    @Test fun headerPillFitsTheRoundTopAboveTheFirstRow() {
        val density = 2f
        val screenDp = 192f
        val size = QuickTileFrame.size(192, 192, density)
        val header = QuickTileFrame.header()
        listOf(
            header.left to header.top,
            header.right to header.top,
            header.left to header.bottom,
            header.right to header.bottom,
        ).forEach { (x, y) ->
            val dx = (x - 0.5f) * size.widthPx / density
            val dy = (y - 0.5f) * size.heightPx / density
            assertTrue("header corner (${x},${y}) must fit the round tile", hypot(dx, dy) <= screenDp / 2f + 1f)
        }
        assertTrue("header sits above the first cell", header.bottom < QuickTileFrame.cells(4).first().top)
        assertTrue("header is centred", kotlin.math.abs((header.left + header.right) / 2f - 0.5f) < 0.001f)
    }

    @Test fun versionChangesWithTheBitmap() {
        val a = QuickTileFrame.version(byteArrayOf(1, 2, 3))
        val b = QuickTileFrame.version(byteArrayOf(1, 2, 4))
        assertNotEquals(a, b)
        assertEquals(a, QuickTileFrame.version(byteArrayOf(1, 2, 3)))
        assertEquals("quick|1|0", QuickTileFrame.version(null))
    }
}
