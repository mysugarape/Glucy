package tk.glucodata.tile

import java.security.MessageDigest
import java.util.Base64
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Layout variants of the quick-add tile; one switch selects the active one. */
internal enum class QuickTileVariant(val id: String) {
    /** Two columns of glass capsules; row widths follow the round rim. */
    STACKS("etagen"),

    /** Round glass buttons in two columns; spacing follows the round rim. */
    BUTTONS("knoepfe"),

    /** One column of horizontal glass bars; widths follow the round rim. */
    LIST("zeilen"),
}

/**
 * Geometry and cache identity of the quick-add tile. Kept free of Android
 * types so the layouts stay testable on the JVM.
 *
 * All shapes are laid out in the 450 px design space of the watch face
 * (centre 225, 225; radius 225) and stored as fractions of the tile image.
 * The buttons stay inside a 212 px safe radius, so their corners never touch
 * the round rim. Hit areas are the button shapes plus a small margin; they
 * never overlap, so every tap lands on exactly one value.
 */
internal object QuickTileFrame {
    private const val FALLBACK_SCREEN_DP = 192
    private const val MAX_SIDE_PX = 640

    // Design space of the round tile.
    private const val SIDE = 450f
    private const val CENTER = 225f
    private const val SAFE_RADIUS = 212f
    private const val GAP_X = 13.5f

    // Glass header pill above the first row; tapping it opens the editor.
    private const val HEADER_LEFT = 0.25f
    private const val HEADER_RIGHT = 0.75f
    private const val HEADER_TOP = 0.065f
    private const val HEADER_BOTTOM = 0.135f

    /** Active layout; change this one value to switch the quick-add tile. */
    var variant: QuickTileVariant = QuickTileVariant.STACKS

    data class Size(val widthPx: Int, val heightPx: Int)

    /** Bounds as fractions of the tile image (0..1). */
    data class Cell(val left: Float, val top: Float, val right: Float, val bottom: Float)

    fun size(screenWidthDp: Int, screenHeightDp: Int, density: Float): Size {
        val dpi = density.takeIf { it.isFinite() && it > 0f } ?: 2f
        val widthDp = screenWidthDp.takeIf { it > 0 } ?: FALLBACK_SCREEN_DP
        val heightDp = screenHeightDp.takeIf { it > 0 } ?: FALLBACK_SCREEN_DP
        val width = min((widthDp * dpi).roundToInt(), MAX_SIDE_PX)
        val height = min((heightDp * dpi).roundToInt(), MAX_SIDE_PX)
        return Size(maxOf(width, 1), maxOf(height, 1))
    }

    /** Drawn button shapes of [variant] for [count] values, in value order. */
    fun cells(count: Int, variant: QuickTileVariant = this.variant): List<Cell> {
        val n = count.coerceIn(QuickAddTileConfig.MIN, QuickAddTileConfig.MAX)
        return when (variant) {
            QuickTileVariant.STACKS -> stackCells(n)
            QuickTileVariant.BUTTONS -> buttonCells(n)
            QuickTileVariant.LIST -> listCells(n)
        }
    }

    /** Clickable areas in value order; each one contains its drawn button. */
    fun hits(count: Int, variant: QuickTileVariant = this.variant): List<Cell> {
        val n = count.coerceIn(QuickAddTileConfig.MIN, QuickAddTileConfig.MAX)
        val cells = cells(n, variant)
        return when (variant) {
            QuickTileVariant.STACKS -> {
                val gapY = if (n <= 4) 20.25f else 13.5f
                cells.map { expand(it, GAP_X * 0.28f, gapY * 0.28f) }
            }
            QuickTileVariant.BUTTONS -> cells.map { expand(it, 1.5f, 1.5f) }
            QuickTileVariant.LIST -> {
                val gapY = listGap(n)
                cells.map { expand(it, 4f, gapY / 2f - 2f) }
            }
        }
    }

    /** Clickable areas grouped into rows, ready for the tile layout. */
    fun hitRows(count: Int, variant: QuickTileVariant = this.variant): List<List<Cell>> {
        val rows = ArrayList<MutableList<Cell>>()
        for (hit in hits(count, variant)) {
            val current = rows.lastOrNull()
            if (current != null && abs(current.first().top - hit.top) < 0.0001f) {
                current += hit
            } else {
                rows += mutableListOf(hit)
            }
        }
        return rows
    }

    /** Header pill bounds as fractions of the tile image; opens the quick-tile editor. */
    fun header(): Cell = Cell(HEADER_LEFT, HEADER_TOP, HEADER_RIGHT, HEADER_BOTTOM)

    fun version(png: ByteArray?): String {
        if (png == null) return "quick|1|0"
        val digest = MessageDigest.getInstance("SHA-256").digest(png)
        return "quick|1|" + Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    // Two columns of glass capsules. Row widths follow the round rim; the last
    // odd value is a centred capsule in its own row.
    private fun stackCells(n: Int): List<Cell> {
        val rows = if (n <= 4) 2 else 3
        val top = if (rows == 2) 85.5f else 83.25f
        val bottom = if (rows == 2) 380.25f else 382.5f
        val gapY = if (rows == 2) 20.25f else 13.5f
        val rowHeight = (bottom - top - gapY * (rows - 1)) / rows
        val maxRowWidth = if (rows == 2) 315f else 324f
        val result = ArrayList<Cell>(n)
        for (index in 0 until n) {
            val row = index / 2
            val col = index % 2
            val rowTop = top + row * (rowHeight + gapY)
            val rowBottom = rowTop + rowHeight
            if (index == n - 1 && n % 2 == 1) {
                result += fraction(CENTER - 94.5f, rowTop, CENTER + 94.5f, rowBottom)
            } else {
                val rowWidth = fitWidth(rowTop, rowBottom, maxRowWidth)
                val cellWidth = (rowWidth - GAP_X) / 2f
                val left = CENTER - rowWidth / 2f + col * (cellWidth + GAP_X)
                result += fraction(left, rowTop, left + cellWidth, rowBottom)
            }
        }
        return result
    }

    // Round glass buttons in two columns. Four values use two rows of large
    // discs; five and six use three rows whose outer rows sit closer together
    // so the cluster follows the round rim.
    private fun buttonCells(n: Int): List<Cell> {
        if (n == 4) {
            val radius = 65f
            val centers = listOf(153f to 153f, 297f to 153f, 153f to 297f, 297f to 297f)
            return centers.map { (cx, cy) -> disc(cx, cy, radius) }
        }
        val radius = 51.5f
        val centers = if (n == 5) {
            listOf(
                165f to 132f, 285f to 132f,
                151f to 243f, 299f to 243f,
                225f to 354f,
            )
        } else {
            listOf(
                169f to 132f, 281f to 132f,
                151f to 243f, 299f to 243f,
                169f to 354f, 281f to 354f,
            )
        }
        return centers.map { (cx, cy) -> disc(cx, cy, radius) }
    }

    // One column of horizontal glass bars; every row spans the widest chord
    // that still leaves a rim margin, capped for a calm silhouette.
    private fun listCells(n: Int): List<Cell> {
        val top = 83.25f
        val bottom = 384.75f
        val gapY = listGap(n)
        val rowHeight = (bottom - top - gapY * (n - 1)) / n
        return (0 until n).map { index ->
            val rowTop = top + index * (rowHeight + gapY)
            val rowBottom = rowTop + rowHeight
            val rowWidth = fitWidth(rowTop, rowBottom, 333f)
            fraction(CENTER - rowWidth / 2f, rowTop, CENTER + rowWidth / 2f, rowBottom)
        }
    }

    private fun listGap(n: Int): Float = when {
        n <= 4 -> 13.5f
        n == 5 -> 11.7f
        else -> 9.9f
    }

    // Widest rectangle that fits into the safe circle between rowTop and
    // rowBottom: both outer corners stay on or inside SAFE_RADIUS.
    private fun fitWidth(rowTop: Float, rowBottom: Float, maxWidth: Float): Float {
        val far = maxOf(abs(rowTop - CENTER), abs(rowBottom - CENTER))
        if (far >= SAFE_RADIUS) return 0f
        return min(maxWidth, 2f * sqrt(SAFE_RADIUS * SAFE_RADIUS - far * far))
    }

    private fun disc(cx: Float, cy: Float, radius: Float): Cell =
        fraction(cx - radius, cy - radius, cx + radius, cy + radius)

    private fun fraction(left: Float, top: Float, right: Float, bottom: Float): Cell =
        Cell(left / SIDE, top / SIDE, right / SIDE, bottom / SIDE)

    // Hit areas grow by [padX] and [padY] design pixels, but never past the
    // tile edge. The pads stay below half the gap between buttons, so hit
    // areas never overlap.
    private fun expand(cell: Cell, padX: Float, padY: Float): Cell {
        val dx = padX / SIDE
        val dy = padY / SIDE
        return Cell(
            (cell.left - dx).coerceAtLeast(0f),
            (cell.top - dy).coerceAtLeast(0f),
            (cell.right + dx).coerceAtMost(1f),
            (cell.bottom + dy).coerceAtMost(1f),
        )
    }
}
