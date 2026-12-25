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
import tk.glucodata.GlucosePoint

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WellenTileBitmapTests {
    private val now = 10_000_000L

    private fun history(): List<GlucosePoint> =
        (0..35).map { index ->
            GlucosePoint(now - (36 - index) * 5 * 60_000L, 5.4f + (index % 8) * 0.45f, 0f)
        }

    private fun render(
        value: Float?,
        text: String = "6,8",
        history: List<GlucosePoint> = history(),
    ): Bitmap = wellenTileBitmap(
        sizePx = 450,
        readingText = text,
        value = value,
        rate = 0.5f,
        low = 3.9f,
        high = 10.0f,
        lowText = "3,9",
        highText = "10,0",
        stateText = "IM ZIEL",
        ageText = "vor 2 Min.",
        unitText = "MMOL/L",
        chartLabel = "VERLAUF · 3 H",
        history = history,
        nowMillis = now,
        typeface = Typeface.DEFAULT,
    )

    @Test fun tileDrawsRoundWellenFieldRingMarkerGlassAndWaveTrace() {
        val image = render(6.8f)
        assertEquals(450, image.width)
        assertEquals(450, image.height)
        // Opaque night-blue field inside the round display, transparent corners.
        assertEquals(255, Color.alpha(image.getPixel(8, 225)))
        assertEquals(0, Color.alpha(image.getPixel(0, 0)))
        var ink = 0
        for (y in 0 until image.height) for (x in 0 until image.width) {
            if (Color.alpha(image.getPixel(x, y)) > 80) ink++
        }
        assertTrue("Wellen tile must render dial, glass and trace", ink > 8_000)
        // The wave trace and target band draw inside the bottom Fuge glass tile.
        var traceInk = 0
        for (y in 330 until 398) for (x in 108 until 342) {
            val pixel = image.getPixel(x, y)
            val spread = maxOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel)) -
                minOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
            if (Color.alpha(pixel) > 150 && spread > 45) traceInk++
        }
        assertTrue("wave trace must draw inside the Fuge tile", traceInk > 40)
        image.recycle()
    }

    @Test fun tileMarkerAndReadingFollowTheValue() {
        val low = render(4.2f, "4,2")
        val high = render(11.4f, "11,4")
        assertFalse("a high reading must move the Reiter marker and value", low.sameAs(high))
        low.recycle()
        high.recycle()
    }

    @Test fun tileWithoutHistoryStillDrawsTheGlassTileAndBand() {
        val withHistory = render(6.8f)
        val withoutHistory = render(6.8f, history = emptyList())
        assertFalse("history must change the wave trace", withHistory.sameAs(withoutHistory))
        withHistory.recycle()
        withoutHistory.recycle()
    }

    @Test fun tileShowsNoBatteryOrTimeInRangeDiscs() {
        val image = render(6.8f)
        // Where the face has its glass discs the value tile keeps the quiet field.
        for ((x, y) in listOf(97 to 186, 357 to 186, 97 to 200, 357 to 200)) {
            val pixel = image.getPixel(x, y)
            val brightness = (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3
            assertTrue("value tile must not draw face widgets at $x/$y", brightness < 110)
        }
        // The target range appears in the chart header on the right.
        var rangeInk = 0
        for (y in 310 until 334) for (x in 260 until 346) {
            val pixel = image.getPixel(x, y)
            val brightness = (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3
            if (Color.alpha(pixel) > 120 && brightness > 150) rangeInk++
        }
        assertTrue("chart header must show the target range", rangeInk > 10)
        image.recycle()
    }
}
