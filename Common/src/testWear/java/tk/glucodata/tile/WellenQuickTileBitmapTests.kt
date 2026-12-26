package tk.glucodata.tile

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import tk.glucodata.WearJournalSync

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WellenQuickTileBitmapTests {
    private val variants = QuickTileVariant.entries

    private fun values() = listOf(
        QuickTileValue("a", "NovoRapid", 4f, WearJournalSync.TYPE_INSULIN, presetId = 7L),
        QuickTileValue("b", "Apfel", 15f, WearJournalSync.TYPE_CARBS),
        QuickTileValue("c", "Basal", 8f, WearJournalSync.TYPE_INSULIN, presetId = 9L),
        QuickTileValue("d", "Brot", 40f, WearJournalSync.TYPE_CARBS),
    )

    private fun render(
        list: List<QuickTileValue> = values(),
        variant: QuickTileVariant = QuickTileVariant.STRUCTURE,
        activeIndex: Int = -1,
    ): Bitmap = wellenQuickTileBitmap(450, 450, "SCHNELL EINTRAGEN", list, Typeface.DEFAULT, variant, activeIndex)

    private fun cellInk(
        image: Bitmap,
        cell: QuickTileFrame.Cell,
        match: (Int, Int, Int) -> Boolean,
    ): Int {
        var count = 0
        val left = (cell.left * image.width).toInt() + 12
        val right = (cell.right * image.width).toInt() - 12
        val top = (cell.top * image.height).toInt() + 12
        val bottom = (cell.bottom * image.height).toInt() - 12
        for (y in top until bottom) for (x in left until right) {
            val pixel = image.getPixel(x, y)
            if (Color.alpha(pixel) > 150 &&
                match(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
            ) count++
        }
        return count
    }

    private fun cellBrightness(image: Bitmap, cell: QuickTileFrame.Cell): Long {
        var total = 0L
        val left = (cell.left * image.width).toInt() + 2
        val right = (cell.right * image.width).toInt() - 2
        val top = (cell.top * image.height).toInt() + 2
        val bottom = (cell.bottom * image.height).toInt() - 2
        for (y in top until bottom) for (x in left until right) {
            val pixel = image.getPixel(x, y)
            total += Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)
        }
        return total
    }

    private fun opaquePixels(image: Bitmap): Int {
        var ink = 0
        for (y in 0 until image.height) for (x in 0 until image.width) {
            if (Color.alpha(image.getPixel(x, y)) > 80) ink++
        }
        return ink
    }

    @Test fun allVariantsDrawTheRoundWellenFieldAndHeader() {
        variants.forEach { variant ->
            val image = render(variant = variant)
            assertEquals(450, image.width)
            assertEquals(450, image.height)
            // Opaque night-blue field inside the round display, transparent corners.
            assertEquals(255, Color.alpha(image.getPixel(8, 225)))
            assertEquals(0, Color.alpha(image.getPixel(0, 0)))
            assertTrue("$variant must render field and glass capsules", opaquePixels(image) > 8_000)
            image.recycle()
        }
    }

    @Test fun allCountsAndVariantsRender() {
        variants.forEach { variant ->
            for (count in 4..6) {
                val image = render(values().take(count), variant)
                assertTrue("$variant with $count values must render", opaquePixels(image) > 8_000)
                image.recycle()
            }
        }
    }

    @Test fun insulinAndCarbButtonsUseTheWellenAccents() {
        val chrome = { r: Int, _: Int, b: Int -> r > 90 && b - r > 50 }
        val amber = { r: Int, _: Int, b: Int -> r > 180 && r - b > 60 }
        variants.forEach { variant ->
            val image = render(variant = variant)
            val cells = QuickTileFrame.cells(4, variant)
            val insulin0 = cellInk(image, cells[0], chrome)
            val carbs0 = cellInk(image, cells[1], amber)
            val insulin1 = cellInk(image, cells[2], chrome)
            val carbs1 = cellInk(image, cells[3], amber)
            assertTrue("$variant insulin capsules carry chrome ink: $insulin0/$insulin1",
                insulin0 > 30 && insulin1 > 30)
            assertTrue("$variant carb capsules carry amber ink: $carbs0/$carbs1",
                carbs0 > 30 && carbs1 > 30)
            assertTrue("$variant carb capsule must not carry insulin ink",
                cellInk(image, cells[1], chrome) < 10)
            assertTrue("$variant insulin capsule must not carry carb ink",
                cellInk(image, cells[0], amber) < 10)
            image.recycle()
        }
    }

    @Test fun changingAValueRedrawsEveryVariant() {
        variants.forEach { variant ->
            val a = render(variant = variant)
            val changed = values().mapIndexed { index, value ->
                if (index == 1) value.copy(amount = 25f) else value
            }
            val b = render(changed, variant)
            assertFalse("$variant must redraw on value change", a.sameAs(b))
            a.recycle()
            b.recycle()
        }
    }

    @Test fun variantsRenderDistinctDesigns() {
        val structure = render(variant = QuickTileVariant.STRUCTURE)
        val compact = render(variant = QuickTileVariant.COMPACT)
        val depth = render(variant = QuickTileVariant.DEPTH)
        assertFalse("structure and compact must differ", structure.sameAs(compact))
        assertFalse("structure and depth must differ", structure.sameAs(depth))
        assertFalse("compact and depth must differ", compact.sameAs(depth))
        structure.recycle()
        compact.recycle()
        depth.recycle()
    }

    @Test fun depthHighlightsTheActiveCapsule() {
        val inactive = render(variant = QuickTileVariant.DEPTH)
        val active = render(variant = QuickTileVariant.DEPTH, activeIndex = 1)
        assertFalse("active capsule must change the tile", inactive.sameAs(active))
        val cell = QuickTileFrame.cells(4, QuickTileVariant.DEPTH)[1]
        assertTrue("active capsule must be brighter",
            cellBrightness(active, cell) > cellBrightness(inactive, cell) + 2000L)
        inactive.recycle()
        active.recycle()
    }

    @Test fun otherVariantsIgnoreTheActiveCapsule() {
        val a = render(variant = QuickTileVariant.STRUCTURE)
        val b = render(variant = QuickTileVariant.STRUCTURE, activeIndex = 1)
        assertTrue("structure keeps its look independent of the active value", a.sameAs(b))
        a.recycle()
        b.recycle()
    }
}
