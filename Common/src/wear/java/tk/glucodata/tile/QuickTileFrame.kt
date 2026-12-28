package tk.glucodata.tile

import java.security.MessageDigest
import java.util.Base64
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Design variants built on the chosen "Etagen" layout. All three share the
 * two-column rows whose widths follow the round rim; they differ in how the
 * rows are styled: structure, compact calm, or contrast and depth.
 */
internal enum class QuickTileVariant(val id: String) {
    /** Header rail, split number/unit value zone and clear spacing, no lines. */
    STRUCTURE("gliederung"),

    /** Etagen pulled close to the rim: bigger values, smaller gaps, calm glass. */
    COMPACT("kompakt"),

    /** Deep shadows, strong rim and a clearly highlighted active capsule. */
    DEPTH("tiefe"),
}

/**
 * Geometry and cache identity of the quick-add tile. Kept free of Android
 * types so the layouts stay testable on the JVM.
 *
 * All shapes are laid out in the 450 px design space of the watch face
 * (centre 225, 225; radius 225) and stored as fractions of the tile image.
 * The Etagen buttons stay inside a 212 px safe radius, the compact rows inside
 * 217 px, so their corners never touch the round rim. Hit areas are the button
 * shapes plus a small margin; they never overlap, so every tap lands on
 * exactly one value.
 */
internal object QuickTileFrame {
    private const val FALLBACK_SCREEN_DP = 192
    private const val MAX_SIDE_PX = 640

    // Design space of the round tile.
    private const val SIDE = 450f
    private const val CENTER = 225f
    private const val SAFE_RADIUS = 212f
    private const val COMPACT_SAFE_RADIUS = 217f
    private const val GAP_X = 13.5f
    private const val COMPACT_GAP_X = 9f

    // Glass header pill above the first row; tapping it opens the manual entry.
    private const val HEADER_LEFT = 0.25f
    private const val HEADER_RIGHT = 0.75f
    private const val HEADER_TOP = 0.065f
    private const val HEADER_BOTTOM = 0.135f

    /** Active layout; change this one value to switch the quick-add tile. */
    var variant: QuickTileVariant = QuickTileVariant.STRUCTURE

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

    /** Drawn capsule shapes of [variant] for [count] values, in value order. */
    fun cells(count: Int, variant: QuickTileVariant = this.variant): List<Cell> {
        val n = count.coerceIn(QuickAddTileConfig.MIN, QuickAddTileConfig.MAX)
        return etagenCells(n, compact = variant == QuickTileVariant.COMPACT)
    }

    /** Clickable areas in value order; each one contains its drawn capsule. */
    fun hits(count: Int, variant: QuickTileVariant = this.variant): List<Cell> {
        val n = count.coerceIn(QuickAddTileConfig.MIN, QuickAddTileConfig.MAX)
        val cells = cells(n, variant)
        if (variant == QuickTileVariant.COMPACT) {
            return cells.map { expand(it, 2f, 2f) }
        }
        val gapY = if (n <= 4) 20.25f else 13.5f
        return cells.map { expand(it, GAP_X * 0.28f, gapY * 0.28f) }
    }

    /** Drawn capsules grouped into rows, in value order. */
    fun cellRows(count: Int, variant: QuickTileVariant = this.variant): List<List<Cell>> =
        groupRows(cells(count, variant))

    /** Clickable areas grouped into rows, ready for the tile layout. */
    fun hitRows(count: Int, variant: QuickTileVariant = this.variant): List<List<Cell>> =
        groupRows(hits(count, variant))

    /** Header pill bounds as fractions of the tile image; opens the manual quick entry. */
    fun header(): Cell = Cell(HEADER_LEFT, HEADER_TOP, HEADER_RIGHT, HEADER_BOTTOM)

    fun version(png: ByteArray?): String {
        if (png == null) return "quick|1|0"
        val digest = MessageDigest.getInstance("SHA-256").digest(png)
        return "quick|1|" + Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    // Two columns of glass capsules. Row widths follow the round rim; the last
    // odd value is a centred capsule in its own row. The compact variant pulls
    // the grid closer to the rim with smaller gaps and larger capsules.
    private fun etagenCells(n: Int, compact: Boolean): List<Cell> {
        val rows = if (n <= 4) 2 else 3
        val top = if (compact) {
            if (rows == 2) 80f else 78f
        } else {
            if (rows == 2) 85.5f else 83.25f
        }
        val bottom = if (compact) {
            if (rows == 2) 386f else 388f
        } else {
            if (rows == 2) 380.25f else 382.5f
        }
        val gapY = if (compact) {
            if (rows == 2) 11f else 8f
        } else {
            if (rows == 2) 20.25f else 13.5f
        }
        val gapX = if (compact) COMPACT_GAP_X else GAP_X
        val rowHeight = (bottom - top - gapY * (rows - 1)) / rows
        val maxRowWidth = if (compact) {
            if (rows == 2) 340f else 348f
        } else {
            if (rows == 2) 315f else 324f
        }
        val singleWidth = if (compact) 196f else 189f
        val safeRadius = if (compact) COMPACT_SAFE_RADIUS else SAFE_RADIUS
        val result = ArrayList<Cell>(n)
        for (index in 0 until n) {
            val row = index / 2
            val col = index % 2
            val rowTop = top + row * (rowHeight + gapY)
            val rowBottom = rowTop + rowHeight
            if (index == n - 1 && n % 2 == 1) {
                result += fraction(CENTER - singleWidth / 2f, rowTop, CENTER + singleWidth / 2f, rowBottom)
            } else {
                val rowWidth = fitWidth(rowTop, rowBottom, maxRowWidth, safeRadius)
                val cellWidth = (rowWidth - gapX) / 2f
                val left = CENTER - rowWidth / 2f + col * (cellWidth + gapX)
                result += fraction(left, rowTop, left + cellWidth, rowBottom)
            }
        }
        return result
    }

    // Groups cells with the same top edge into rows (one or two per row).
    private fun groupRows(items: List<Cell>): List<List<Cell>> {
        val rows = ArrayList<MutableList<Cell>>()
        for (item in items) {
            val current = rows.lastOrNull()
            if (current != null && abs(current.first().top - item.top) < 0.0001f) {
                current += item
            } else {
                rows += mutableListOf(item)
            }
        }
        return rows
    }

    // Widest rectangle that fits into the safe circle between rowTop and
    // rowBottom: both outer corners stay on or inside the safe radius.
    private fun fitWidth(rowTop: Float, rowBottom: Float, maxWidth: Float, safeRadius: Float): Float {
        val far = maxOf(abs(rowTop - CENTER), abs(rowBottom - CENTER))
        if (far >= safeRadius) return 0f
        return min(maxWidth, 2f * sqrt(safeRadius * safeRadius - far * far))
    }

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
