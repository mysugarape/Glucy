package tk.glucodata.glucosecomplication

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared numbers and colours of the Wellen Amber dial ("Glucy Wellen").
 *
 * The bundled watch face, the glucose tile and the Wear main screen draw the
 * same ring, Reiter marker, dot raster, glass and card palette from here so the
 * three surfaces cannot drift apart. Coordinates stay in the 450 px design
 * space of the watch face.
 */
internal object WellenDesign {
    const val FIELD = 450f
    const val CENTER_X = 225f
    const val CENTER_Y = 212f
    const val RING_RADIUS = 180f
    const val ARC_START = 152f
    const val ARC_SWEEP = 236f
    const val MARKER_HALF_SWEEP = 3.8f
    const val MARKER_GLOW_WIDTH = 31f
    const val MARKER_CAPSULE_WIDTH = 24f
    const val MARKER_CORE_WIDTH = 12.5f

    // Night-blue field, halo and core glow.
    const val FIELD_TOP = 0xFF1A385C.toInt()
    const val FIELD_MID = 0xFF0B1B30.toInt()
    const val FIELD_DEEP = 0xFF03060C.toInt()

    // Chrome and ink.
    const val CHROME = 0xFF8FC7FF.toInt()
    const val INK = 0xFFF2F8FF.toInt()
    const val UNIT_INK = 0xFF8CA6C4.toInt()
    const val LABEL = 0xFF8FA9C6.toInt()
    const val LIMIT_INK = 0xFFC3D8EC.toInt()
    const val DIM = 0xFFB0BEC5.toInt()
    const val PILL_SURFACE = 0xFF0F2137.toInt()
    const val AGE_INK = 0xFFD7E7F8.toInt()

    // Glass surfaces: discs and the Fuge tile.
    const val GLASS_TOP = 0xFF143253.toInt()
    const val GLASS_BOTTOM = 0xFF081727.toInt()
    const val GLASS_EDGE = 0xFFDFF1FF.toInt()

    // Range tones taken from the ring stops, for chart traces and bands.
    const val VERY_LOW = 0xFFDD586F.toInt()
    const val LOW = 0xFFFF7A8A.toInt()
    const val IN_RANGE = 0xFF7BE0B8.toInt()
    const val HIGH = 0xFFFFB774.toInt()
    const val VERY_HIGH = 0xFFFF7A8A.toInt()

    /**
     * Faceted spectrum ring stops in k units: fractions of the target span
     * around the low and high limits. The tile chart redraws the same stops as
     * a vertical value scale, so trace and ring agree on every colour.
     */
    val ringStops: List<Pair<Float, Int>> = listOf(
        -0.230f to 0xFFDD586F.toInt(),
        -0.180f to 0xFFFF7A8A.toInt(),
        -0.115f to 0xFFFF7A8A.toInt(),
        -0.057f to 0xFFFF9D8F.toInt(),
        0.000f to 0xFFF7C3A4.toInt(),
        0.057f to 0xFFBFE3B2.toInt(),
        0.115f to 0xFF7BE0B8.toInt(),
        0.484f to 0xFF8CEAC4.toInt(),
        0.869f to 0xFF7BE0B8.toInt(),
        0.943f to 0xFFAAE4B8.toInt(),
        1.008f to 0xFFEAD9A4.toInt(),
        1.074f to 0xFFFFCB92.toInt(),
        1.139f to 0xFFFFB774.toInt(),
        1.311f to 0xFFFFBE82.toInt(),
        1.385f to 0xFFF9A760.toInt(),
        1.475f to 0xFFFF987F.toInt(),
        1.549f to 0xFFFF8589.toInt(),
        1.615f to 0xFFFF7A8A.toInt(),
        1.650f to 0xFFE0576D.toInt(),
    )

    fun scaleMin(low: Float, high: Float): Float =
        (low - (high - low) * 0.23f).coerceAtLeast(0f)

    fun scaleMax(low: Float, high: Float): Float = high + (high - low) * 0.65f

    /** Position of [value] on the 0..1 ring scale, the same scale the ring uses. */
    fun fraction(value: Float, low: Float, high: Float): Float {
        val span = high - low
        if (!span.isFinite() || span <= 0f) return 0.5f
        val min = scaleMin(low, high)
        val max = scaleMax(low, high)
        val range = max - min
        if (!range.isFinite() || range <= 0f) return 0.5f
        return ((value - min) / range).coerceIn(0f, 1f)
    }

    /** Angle on the Wellen ring in degrees for [value]. */
    fun angle(value: Float, low: Float, high: Float): Float =
        ARC_START + ARC_SWEEP * fraction(value, low, high)

    /** Colour of the ring at [value], blended between the two closest stops. */
    fun ringColor(value: Float, low: Float, high: Float): Int {
        val span = high - low
        if (!span.isFinite() || span <= 0f) return IN_RANGE
        val k = (value - low) / span
        val stops = ringStops
        if (k <= stops.first().first) return stops.first().second
        if (k >= stops.last().first) return stops.last().second
        for (index in 1 until stops.size) {
            val (nextK, nextColor) = stops[index]
            if (k <= nextK) {
                val (prevK, prevColor) = stops[index - 1]
                val t = if (nextK == prevK) 0f else ((k - prevK) / (nextK - prevK)).coerceIn(0f, 1f)
                return blendArgb(prevColor, nextColor, t)
            }
        }
        return stops.last().second
    }

    /**
     * Colour stops of the ring's value scale for a vertical gradient, sorted
     * from top (0, rose-red at the top of the ring) to bottom (1, rose-red at
     * the bottom). Used by the tile's wave trace.
     */
    fun traceStops(): List<Pair<Float, Int>> {
        val pairs = ArrayList<Pair<Float, Int>>().apply {
            add(0f to ringStops.last().second)
            add(1f to ringStops.first().second)
            for ((k, color) in ringStops) {
                val fraction = ((k + 0.23f) / 1.88f).coerceIn(0f, 1f)
                add((1f - fraction) to color)
            }
        }.sortedBy { it.first }
        val result = ArrayList<Pair<Float, Int>>()
        for ((position, color) in pairs) {
            if (result.isNotEmpty() && abs(result.last().first - position) < 0.0001f) {
                result[result.lastIndex] = position to color
            } else {
                result += position to color
            }
        }
        return result
    }

    private fun blendArgb(from: Int, to: Int, t: Float): Int {
        fun channel(shift: Int): Int {
            val a = (from ushr shift) and 0xFF
            val b = (to ushr shift) and 0xFF
            return (a + (b - a) * t).roundToInt().coerceIn(0, 255)
        }
        return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
}
