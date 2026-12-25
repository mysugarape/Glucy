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
    private fun values() = listOf(
        QuickTileValue("a", "NovoRapid", 4f, WearJournalSync.TYPE_INSULIN, presetId = 7L),
        QuickTileValue("b", "Apfel", 15f, WearJournalSync.TYPE_CARBS),
        QuickTileValue("c", "Basal", 8f, WearJournalSync.TYPE_INSULIN, presetId = 9L),
        QuickTileValue("d", "Brot", 40f, WearJournalSync.TYPE_CARBS),
    )

    private fun render(list: List<QuickTileValue> = values()): Bitmap =
        wellenQuickTileBitmap(450, 450, "SCHNELL EINTRAGEN", list, Typeface.DEFAULT)

    private fun cellInk(
        image: Bitmap,
        cell: QuickTileFrame.Cell,
        match: (Int, Int, Int) -> Boolean,
    ): Int {
        var count = 0
        val left = (cell.left * image.width).toInt() + 2
        val right = (cell.right * image.width).toInt() - 2
        val top = (cell.top * image.height).toInt() + 2
        val bottom = (cell.bottom * image.height).toInt() - 2
        for (y in top until bottom) for (x in left until right) {
            val pixel = image.getPixel(x, y)
            if (Color.alpha(pixel) > 150 &&
                match(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
            ) count++
        }
        return count
    }

    @Test fun tileDrawsRoundWellenFieldAndGlassHeader() {
        val image = render()
        assertEquals(450, image.width)
        assertEquals(450, image.height)
        // Opaque night-blue field inside the round display, transparent corners.
        assertEquals(255, Color.alpha(image.getPixel(8, 225)))
        assertEquals(0, Color.alpha(image.getPixel(0, 0)))
        var ink = 0
        for (y in 0 until image.height) for (x in 0 until image.width) {
            if (Color.alpha(image.getPixel(x, y)) > 80) ink++
        }
        assertTrue("Wellen quick tile must render field and glass cells", ink > 8_000)
        image.recycle()
    }

    @Test fun insulinAndCarbCellsUseTheWellenAccents() {
        val image = render()
        val cells = QuickTileFrame.cells(4)
        val chrome = { r: Int, _: Int, b: Int -> r > 90 && b - r > 50 }
        val amber = { r: Int, _: Int, b: Int -> r > 180 && r - b > 60 }
        val insulin0 = cellInk(image, cells[0], chrome)
        val carbs0 = cellInk(image, cells[1], amber)
        val insulin1 = cellInk(image, cells[2], chrome)
        val carbs1 = cellInk(image, cells[3], amber)
        assertTrue("insulin cells carry the chrome capsule and label: $insulin0/$insulin1",
            insulin0 > 30 && insulin1 > 30)
        assertTrue("carb cells carry the amber capsule and label: $carbs0/$carbs1",
            carbs0 > 30 && carbs1 > 30)
        assertTrue("a carb cell must not carry the insulin accent", cellInk(image, cells[1], chrome) < 10)
        assertTrue("an insulin cell must not carry the carb accent", cellInk(image, cells[0], amber) < 10)
        image.recycle()
    }

    @Test fun changingAValueRedrawsTheTile() {
        val a = render()
        val changed = values().mapIndexed { index, value ->
            if (index == 1) value.copy(amount = 25f) else value
        }
        val b = render(changed)
        assertFalse(a.sameAs(b))
        a.recycle()
        b.recycle()
    }
}
