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
import kotlin.math.hypot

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
        variant: QuickTileVariant = QuickTileVariant.STACKS,
    ): Bitmap = wellenQuickTileBitmap(450, 450, "SCHNELL EINTRAGEN", list, Typeface.DEFAULT, variant)

    private fun cellInk(
        image: Bitmap,
        cell: QuickTileFrame.Cell,
        variant: QuickTileVariant,
        match: (Int, Int, Int) -> Boolean,
    ): Int {
        var count = 0
        val left = cell.left * image.width
        val right = cell.right * image.width
        val top = cell.top * image.height
        val bottom = cell.bottom * image.height
        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        // Round buttons are sampled inside the disc, away from the glass rim.
        val discRadius = (right - left) * 0.39f
        for (y in top.toInt() until bottom.toInt()) for (x in left.toInt() until right.toInt()) {
            if (variant == QuickTileVariant.BUTTONS) {
                if (hypot(x - cx, y - cy) > discRadius) continue
            } else if (x < left + 12 || x > right - 12 || y < top + 12 || y > bottom - 12) {
                continue
            }
            val pixel = image.getPixel(x, y)
            if (Color.alpha(pixel) > 150 &&
                match(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
            ) count++
        }
        return count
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
            assertTrue("$variant must render field and glass buttons", opaquePixels(image) > 8_000)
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
            val insulin0 = cellInk(image, cells[0], variant, chrome)
            val carbs0 = cellInk(image, cells[1], variant, amber)
            val insulin1 = cellInk(image, cells[2], variant, chrome)
            val carbs1 = cellInk(image, cells[3], variant, amber)
            assertTrue("$variant insulin buttons carry chrome ink: $insulin0/$insulin1",
                insulin0 > 30 && insulin1 > 30)
            assertTrue("$variant carb buttons carry amber ink: $carbs0/$carbs1",
                carbs0 > 30 && carbs1 > 30)
            assertTrue("$variant carb button must not carry insulin ink",
                cellInk(image, cells[1], variant, chrome) < 10)
            assertTrue("$variant insulin button must not carry carb ink",
                cellInk(image, cells[0], variant, amber) < 10)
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

    @Test fun variantsRenderDistinctLayouts() {
        val stack = render(variant = QuickTileVariant.STACKS)
        val buttons = render(variant = QuickTileVariant.BUTTONS)
        val list = render(variant = QuickTileVariant.LIST)
        assertFalse("stacks and buttons must differ", stack.sameAs(buttons))
        assertFalse("stacks and list must differ", stack.sameAs(list))
        assertFalse("buttons and list must differ", buttons.sameAs(list))
        stack.recycle()
        buttons.recycle()
        list.recycle()
    }
}
