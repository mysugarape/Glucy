package tk.glucodata.tile

import java.security.MessageDigest
import java.util.Base64
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Geometry and cache identity of the quick-add tile. Kept free of Android
 * types so the grid stays testable on the JVM.
 */
internal object QuickTileFrame {
    private const val FALLBACK_SCREEN_DP = 192
    private const val MAX_SIDE_PX = 640

    // Normalised grid: a small header stays clear at the top, the 2-column
    // grid uses the rest of the round surface.
    private const val LEFT = 0.17f
    private const val RIGHT = 0.83f
    private const val TOP = 0.165f
    private const val BOTTOM = 0.875f
    private const val GAP_X = 0.05f
    private const val GAP_Y = 0.04f

    // Glass header pill above the first row; tapping it opens the editor.
    private const val HEADER_LEFT = 0.25f
    private const val HEADER_RIGHT = 0.75f
    private const val HEADER_TOP = 0.065f
    private const val HEADER_BOTTOM = 0.135f

    data class Size(val widthPx: Int, val heightPx: Int)

    /** Cell bounds as fractions of the tile image (0..1). */
    data class Cell(val left: Float, val top: Float, val right: Float, val bottom: Float)

    fun size(screenWidthDp: Int, screenHeightDp: Int, density: Float): Size {
        val dpi = density.takeIf { it.isFinite() && it > 0f } ?: 2f
        val widthDp = screenWidthDp.takeIf { it > 0 } ?: FALLBACK_SCREEN_DP
        val heightDp = screenHeightDp.takeIf { it > 0 } ?: FALLBACK_SCREEN_DP
        val width = min((widthDp * dpi).roundToInt(), MAX_SIDE_PX)
        val height = min((heightDp * dpi).roundToInt(), MAX_SIDE_PX)
        return Size(maxOf(width, 1), maxOf(height, 1))
    }

    /**
     * Two columns, two rows for four values and three rows for five or six.
     * An odd last value is centred in its row instead of hanging left.
     */
    fun cells(count: Int): List<Cell> {
        val n = count.coerceIn(QuickAddTileConfig.MIN, QuickAddTileConfig.MAX)
        val rows = if (n <= 4) 2 else 3
        val cellW = (RIGHT - LEFT - GAP_X) / 2f
        val cellH = (BOTTOM - TOP - GAP_Y * (rows - 1)) / rows
        val result = ArrayList<Cell>(n)
        for (index in 0 until n) {
            val row = index / 2
            val col = index % 2
            val centered = index == n - 1 && n % 2 == 1
            val left = if (centered) (LEFT + RIGHT) / 2f - cellW / 2f else LEFT + col * (cellW + GAP_X)
            val top = TOP + row * (cellH + GAP_Y)
            result += Cell(left, top, left + cellW, top + cellH)
        }
        return result
    }

    /** Header pill bounds as fractions of the tile image; opens the quick-tile editor. */
    fun header(): Cell = Cell(HEADER_LEFT, HEADER_TOP, HEADER_RIGHT, HEADER_BOTTOM)

    /** Horizontal and vertical gap between cells, as fractions of the tile. */
    fun gap(): Pair<Float, Float> = GAP_X to GAP_Y

    fun version(png: ByteArray?): String {
        if (png == null) return "quick|1|0"
        val digest = MessageDigest.getInstance("SHA-256").digest(png)
        return "quick|1|" + Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }
}
