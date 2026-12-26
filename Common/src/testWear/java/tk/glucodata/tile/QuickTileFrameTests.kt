package tk.glucodata.tile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class QuickTileFrameTests {
    private val variants = QuickTileVariant.entries
    private val counts = listOf(4, 5, 6)

    private fun checkInsideRound(cell: QuickTileFrame.Cell, label: String) {
        val corners = listOf(
            cell.left to cell.top,
            cell.right to cell.top,
            cell.left to cell.bottom,
            cell.right to cell.bottom,
        )
        corners.forEach { (x, y) ->
            val dx = x - 0.5f
            val dy = y - 0.5f
            assertTrue("$label corner ($x,$y) must fit the round tile", hypot(dx, dy) <= 0.5f)
        }
    }

    private fun maxCornerRadius(cell: QuickTileFrame.Cell): Float {
        val corners = listOf(
            cell.left to cell.top,
            cell.right to cell.top,
            cell.left to cell.bottom,
            cell.right to cell.bottom,
        )
        return corners.maxOf { (x, y) -> hypot(x - 0.5f, y - 0.5f) }
    }

    @Test fun allVariantsStayInsideARoundSurface() {
        variants.forEach { variant ->
            counts.forEach { count ->
                val cells = QuickTileFrame.cells(count, variant)
                val hits = QuickTileFrame.hits(count, variant)
                assertEquals("$variant/$count cells", count, cells.size)
                assertEquals("$variant/$count hits", count, hits.size)
                cells.forEachIndexed { index, cell ->
                    checkInsideRound(cell, "$variant/$count cell $index")
                    val hit = hits[index]
                    assertTrue("$variant/$count hit $index contains its capsule",
                        hit.left <= cell.left + 0.0001f && hit.top <= cell.top + 0.0001f &&
                            hit.right >= cell.right - 0.0001f && hit.bottom >= cell.bottom - 0.0001f)
                    assertTrue("$variant/$count hit $index is larger than its capsule",
                        hit.right - hit.left > cell.right - cell.left &&
                            hit.bottom - hit.top > cell.bottom - cell.top)
                    checkInsideRound(hit, "$variant/$count hit $index")
                }
            }
        }
    }

    @Test fun buttonsKeepAClearRimMargin() {
        variants.forEach { variant ->
            counts.forEach { count ->
                QuickTileFrame.cells(count, variant).forEachIndexed { index, cell ->
                    assertTrue("$variant/$count cell $index corners must stay off the rim",
                        maxCornerRadius(cell) <= 0.485f)
                }
                QuickTileFrame.hits(count, variant).forEachIndexed { index, hit ->
                    assertTrue("$variant/$count hit $index corners must stay inside the tile",
                        maxCornerRadius(hit) <= 0.495f)
                }
            }
        }
    }

    @Test fun hitAreasDoNotOverlap() {
        variants.forEach { variant ->
            counts.forEach { count ->
                val hits = QuickTileFrame.hits(count, variant)
                for (i in hits.indices) for (j in i + 1 until hits.size) {
                    val a = hits[i]
                    val b = hits[j]
                    val overlap = a.left < b.right - 0.0001f && b.left < a.right - 0.0001f &&
                        a.top < b.bottom - 0.0001f && b.top < a.bottom - 0.0001f
                    assertTrue("$variant/$count hits $i and $j overlap", !overlap)
                }
            }
        }
    }

    @Test fun rowsFollowValueOrderAndKeepAGap() {
        variants.forEach { variant ->
            counts.forEach { count ->
                val cells = QuickTileFrame.cells(count, variant)
                val hits = QuickTileFrame.hits(count, variant)
                val rows = QuickTileFrame.hitRows(count, variant)
                val cellRows = QuickTileFrame.cellRows(count, variant)
                assertEquals("$variant/$count hit rows keep value order", hits, rows.flatten())
                assertEquals("$variant/$count cell rows keep value order", cells, cellRows.flatten())
                val expectedRows = if (count <= 4) 2 else 3
                assertEquals("$variant/$count hit row count", expectedRows, rows.size)
                assertEquals("$variant/$count cell rows match hit rows",
                    rows.map { it.size }, cellRows.map { it.size })
                rows.forEachIndexed { rowIndex, row ->
                    assertTrue("$variant/$count row $rowIndex holds one or two capsules", row.size in 1..2)
                    assertTrue("$variant/$count row $rowIndex shares a top edge",
                        row.all { abs(it.top - row.first().top) < 0.0001f })
                    val next = rows.getOrNull(rowIndex + 1)
                    if (next != null) {
                        assertTrue("$variant/$count rows $rowIndex and ${rowIndex + 1} keep a gap",
                            next.first().top > row.first().bottom)
                    }
                }
            }
        }
    }

    @Test fun allVariantsStayOnTheEtagenLayout() {
        counts.forEach { count ->
            val base = QuickTileFrame.cells(count, QuickTileVariant.STRUCTURE)
            val depth = QuickTileFrame.cells(count, QuickTileVariant.DEPTH)
            val compact = QuickTileFrame.cells(count, QuickTileVariant.COMPACT)
            assertEquals("structure and depth share the Etagen grid", base, depth)
            assertNotEquals("compact uses its own tighter grid", base, compact)
        }
        val base = QuickTileFrame.cells(6, QuickTileVariant.STRUCTURE)
        val compact = QuickTileFrame.cells(6, QuickTileVariant.COMPACT)
        assertTrue("compact rows are taller",
            compact[0].bottom - compact[0].top > base[0].bottom - base[0].top)
        assertTrue("compact middle row reaches wider",
            compact[2].right - compact[2].left > base[2].right - base[2].left)
        assertTrue("compact capsules sit closer to the rim",
            maxCornerRadius(compact[0]) > maxCornerRadius(base[0]))
        assertEquals(listOf("gliederung", "kompakt", "tiefe"), QuickTileVariant.entries.map { it.id })
    }

    @Test fun fifthValueIsCentredInItsRow() {
        variants.forEach { variant ->
            val last = QuickTileFrame.cells(5, variant).last()
            val middle = (last.left + last.right) / 2f
            assertTrue("$variant fifth value is centred", abs(middle - 0.5f) < 0.0001f)
        }
    }

    @Test fun headerPillFitsTheRoundTopAboveTheFirstCapsule() {
        val header = QuickTileFrame.header()
        // The pill is drawn with 13.5 px round corners; the bounding box corner
        // may touch the rim while the drawn corner arcs stay inside.
        val cornerRadius = 13.5f / 450f
        val pillCore = QuickTileFrame.Cell(
            header.left + cornerRadius, header.top + cornerRadius,
            header.right - cornerRadius, header.bottom - cornerRadius,
        )
        assertTrue("header pill stays inside the round tile",
            maxCornerRadius(pillCore) + cornerRadius <= 0.5f)
        assertTrue("header is centred", abs((header.left + header.right) / 2f - 0.5f) < 0.001f)
        variants.forEach { variant ->
            counts.forEach { count ->
                assertTrue("$variant/$count header sits above the first capsule",
                    header.bottom < QuickTileFrame.cells(count, variant).first().top)
                assertTrue("$variant/$count header sits above the first hit area",
                    header.bottom < QuickTileFrame.hits(count, variant).first().top)
            }
        }
    }

    @Test fun defaultLayoutUsesTheActiveVariant() {
        val active = QuickTileFrame.variant
        assertTrue(QuickTileVariant.entries.contains(active))
        assertEquals(QuickTileFrame.cells(6, active), QuickTileFrame.cells(6))
        assertEquals(QuickTileFrame.hits(6, active), QuickTileFrame.hits(6))
        assertEquals(QuickTileFrame.hitRows(6, active), QuickTileFrame.hitRows(6))
        assertEquals(QuickTileFrame.cellRows(6, active), QuickTileFrame.cellRows(6))
    }

    @Test fun versionChangesWithTheBitmap() {
        val a = QuickTileFrame.version(byteArrayOf(1, 2, 3))
        val b = QuickTileFrame.version(byteArrayOf(1, 2, 4))
        assertNotEquals(a, b)
        assertEquals(a, QuickTileFrame.version(byteArrayOf(1, 2, 3)))
        assertEquals("quick|1|0", QuickTileFrame.version(null))
    }
}
