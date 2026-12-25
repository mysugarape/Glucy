package tk.glucodata.tile

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import kotlin.math.min
import tk.glucodata.Applic
import tk.glucodata.Log
import tk.glucodata.R

/**
 * Swipeable quick-add tile: four to six fixed values in the main screen's
 * dark glass style. One tap launches [QuickAddActivity] for that cell, which
 * logs the value through the journal outbox and returns immediately.
 */
class QuickTileService : TileService() {

    private class Frame(
        val png: ByteArray? = null,
        val widthPx: Int = 0,
        val heightPx: Int = 0,
        val count: Int = 0,
    ) {
        val version = QuickTileFrame.version(png)
    }

    @Volatile
    private var lastFrame: Frame? = null

    private val blankPng: ByteArray by lazy {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).toPng()
    }

    override fun onTileRequest(
        requestParams: RequestBuilders.TileRequest,
    ): ListenableFuture<TileBuilders.Tile> {
        val device = requestParams.deviceConfiguration
        val widthDp = screenDp(device.screenWidthDp)
        val heightDp = screenDp(device.screenHeightDp)
        return background("tile") {
            val frame = render(widthDp, heightDp, device.screenDensity)
            lastFrame = frame
            buildQuickTile(
                version = frame.version,
                layout = layout(frame, widthDp, heightDp),
            )
        }
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> {
        val device = requestParams.deviceConfiguration
        val widthDp = screenDp(device.screenWidthDp)
        val heightDp = screenDp(device.screenHeightDp)
        return background("resources") {
            val version = requestParams.version
            val frame = lastFrame?.takeIf { it.version == version }
                ?: render(widthDp, heightDp, device.screenDensity)
            val png = frame.png ?: blankPng
            val widthPx = if (frame.png == null) 1 else frame.widthPx
            val heightPx = if (frame.png == null) 1 else frame.heightPx
            ResourceBuilders.Resources.Builder()
                .setVersion(version)
                .addIdToImageMapping(
                    IMAGE_ID,
                    ResourceBuilders.ImageResource.Builder()
                        .setInlineResource(
                            ResourceBuilders.InlineImageResource.Builder()
                                .setData(png)
                                .setWidthPx(widthPx)
                                .setHeightPx(heightPx)
                                .setFormat(ResourceBuilders.IMAGE_FORMAT_UNDEFINED)
                                .build(),
                        )
                        .build(),
                )
                .build()
        }
    }

    private fun screenDp(value: Int): Int = value.takeIf { it > 0 } ?: 192

    private fun render(widthDp: Int, heightDp: Int, density: Float): Frame {
        val values = QuickAddTileConfig.values(Applic.app)
            .take(QuickAddTileConfig.MAX)
        val dpi = density.takeIf { it.isFinite() && it > 0f } ?: 2f
        val size = QuickTileFrame.size(widthDp, heightDp, dpi)
        val width = size.widthPx
        val height = size.heightPx
        val bitmap = runCatching {
            val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            drawBackdrop(canvas, width, height, dpi)
            drawHeader(canvas, width, height, dpi)
            val cells = QuickTileFrame.cells(values.size)
            values.forEachIndexed { index, value ->
                val cell = cells.getOrNull(index) ?: return@forEachIndexed
                drawCell(
                    canvas,
                    RectF(
                        cell.left * width,
                        cell.top * height,
                        cell.right * width,
                        cell.bottom * height,
                    ),
                    value,
                    dpi,
                    rows = if (values.size <= 4) 2 else 3,
                )
            }
            image
        }.onFailure { Log.stack(LOG_ID, "render", it) }.getOrNull() ?: return Frame()
        return Frame(bitmap.toPng(), width, height, values.size)
    }

    private fun drawBackdrop(canvas: Canvas, width: Int, height: Int, density: Float) {
        val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                intArrayOf(0xFF101B2D.toInt(), 0xFF0B1017.toInt(), 0xFF05080E.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), background)

        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                width * 0.5f, height * 0.30f, width * 0.80f,
                intArrayOf(0x338FC7FF, 0x00000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glow)

        // Quiet dot raster, same rhythm as the app's HUD backdrop.
        val step = 16f * density
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x12FFFFFF
            style = Paint.Style.FILL
        }
        val radius = 0.9f * density
        var y = step / 2f
        while (y < height) {
            var x = step / 2f
            while (x < width) {
                canvas.drawCircle(x, y, radius, dotPaint)
                x += step
            }
            y += step
        }
    }

    private fun drawHeader(canvas: Canvas, width: Int, height: Int, density: Float) {
        val text = Applic.app?.getString(R.string.quick_tile_header) ?: "QUICK ADD"
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFA9C1DA.toInt()
            textAlign = Paint.Align.CENTER
            textSize = 8.8f * density
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.20f
        }
        val headerY = height * 0.115f
        canvas.drawText(text, width / 2f, headerY, paint)
        // Thin Halo divider: a short gradient light rather than a hard rule.
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 1.2f * density
            strokeCap = Paint.Cap.ROUND
            shader = LinearGradient(
                width * 0.30f, 0f, width * 0.70f, 0f,
                intArrayOf(0x008FC7FF, 0x808FC7FF.toInt(), 0x008FC7FF),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
            )
        }
        canvas.drawLine(width * 0.30f, headerY + height * 0.022f, width * 0.70f, headerY + height * 0.022f, line)
    }

    private fun drawCell(
        canvas: Canvas,
        bounds: RectF,
        value: QuickTileValue,
        density: Float,
        rows: Int,
    ) {
        val accent = if (value.isInsulin) INSULIN_COLOR else CARBS_COLOR
        val corner = 18f * density
        // Halo glass cell: deep gradient body with an accent-tinted corner glow
        // so each cell reads as a lit lens, not a flat rectangle.
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                bounds.left, bounds.top, bounds.left, bounds.bottom,
                intArrayOf(0xFF213350.toInt(), 0xFF101D31.toInt(), 0xFF0A1424.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(bounds, corner, corner, body)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                bounds.right - bounds.width() * 0.18f, bounds.top + bounds.height() * 0.20f,
                bounds.width() * 0.85f,
                intArrayOf((accent and 0x00FFFFFF) or (0x40 shl 24), 0x00000000),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(bounds, corner, corner, glow)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * density
            shader = LinearGradient(
                bounds.left, bounds.top, bounds.left, bounds.bottom,
                intArrayOf((accent and 0x00FFFFFF) or (0xB8 shl 24), (accent and 0x00FFFFFF) or (0x2E shl 24)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(bounds, corner, corner, border)

        val pad = bounds.width() * 0.14f
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent; style = Paint.Style.FILL }
        canvas.drawCircle(bounds.right - pad * 0.9f, bounds.top + pad * 0.85f, 2.6f * density, dot)
        canvas.drawCircle(bounds.right - pad * 0.9f, bounds.top + pad * 0.85f, 5.4f * density,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (accent and 0x00FFFFFF) or (0x33 shl 24) })

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textAlign = Paint.Align.LEFT
            textSize = 8.2f * density
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.12f
        }
        val label = fitText(
            value.label.uppercase(),
            labelPaint,
            (bounds.width() - pad * 2.6f).coerceAtLeast(1f),
        )
        canvas.drawText(label, bounds.left + pad, bounds.top + pad * 1.20f, labelPaint)

        val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF4F8FD.toInt()
            textAlign = Paint.Align.LEFT
            textSize = (if (rows <= 2) 27f else 22f) * density
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        }
        val amount = QuickAddTileConfig.formatValue(value)
        canvas.drawText(amount, bounds.left + pad, bounds.bottom - pad * 0.95f, amountPaint)
    }

    private fun fitText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) end--
        return text.substring(0, end) + "…"
    }

    private fun layout(
        frame: Frame,
        widthDp: Int,
        heightDp: Int,
    ): LayoutElementBuilders.LayoutElement {
        val image = LayoutElementBuilders.Image.Builder()
            .setResourceId(IMAGE_ID)
            .setWidth(dp(widthDp.toFloat()))
            .setHeight(dp(heightDp.toFloat()))
            .setContentScaleMode(LayoutElementBuilders.CONTENT_SCALE_MODE_FIT)
            .build()

        val cells = QuickTileFrame.cells(frame.count)
        val column = LayoutElementBuilders.Column.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setTop(dp((cells.firstOrNull()?.top ?: 0.2f) * heightDp))
                            .build(),
                    )
                    .build(),
            )
        val gapY = if (cells.size > 2) cells[2].top - cells[0].bottom else 0f
        val gapX = if (cells.size > 1) cells[1].left - cells[0].right else 0f
        cells.chunked(2).forEachIndexed { rowIndex, rowCells ->
            val row = LayoutElementBuilders.Row.Builder()
            rowCells.forEachIndexed { colIndex, cell ->
                val index = cells.indexOf(cell)
                val cellWidth = (cell.right - cell.left) * widthDp
                val cellHeight = (cell.bottom - cell.top) * heightDp
                row.addContent(
                    LayoutElementBuilders.Box.Builder()
                        .setWidth(dp(cellWidth))
                        .setHeight(dp(cellHeight))
                        .addContent(
                            LayoutElementBuilders.Spacer.Builder()
                                .setWidth(expand())
                                .setHeight(expand())
                                .build(),
                        )
                        .setModifiers(
                            ModifiersBuilders.Modifiers.Builder()
                                .setClickable(
                                    ModifiersBuilders.Clickable.Builder()
                                        .setId("quick$index")
                                        .setOnClick(
                                            ActionBuilders.launchAction(
                                                ComponentName(this, QuickAddActivity::class.java),
                                                mapOf<String, ActionBuilders.AndroidExtra>(
                                                    QuickAddActivity.EXTRA_SLOT to
                                                        ActionBuilders.intExtra(index),
                                                ),
                                            ),
                                        )
                                        .build(),
                                )
                                .build(),
                        )
                        .build(),
                )
                if (colIndex < rowCells.lastIndex) {
                    row.addContent(
                        LayoutElementBuilders.Spacer.Builder()
                            .setWidth(dp(gapX * widthDp))
                            .setHeight(dp(1f))
                            .build(),
                    )
                }
            }
            column.addContent(row.build())
            if (rowIndex < (cells.size - 1) / 2) {
                column.addContent(
                    LayoutElementBuilders.Spacer.Builder()
                        .setWidth(dp(1f))
                        .setHeight(dp(gapY * heightDp))
                        .build(),
                )
            }
        }

        return LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .addContent(image)
            .addContent(column.build())
            .build()
    }

    private fun Bitmap.toPng(): ByteArray =
        ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    private fun <T> background(tag: String, work: () -> T): ListenableFuture<T> =
        CallbackToFutureAdapter.getFuture { completer ->
            worker.execute {
                try {
                    completer.set(work())
                } catch (t: Throwable) {
                    Log.stack(LOG_ID, tag, t)
                    completer.setException(t)
                }
            }
            tag
        }

    companion object {
        private const val LOG_ID = "QuickTileService"
        private const val IMAGE_ID = "quick"
        private const val INSULIN_COLOR = 0xFF8FC7FF.toInt()
        private const val CARBS_COLOR = 0xFFFFB774.toInt()

        private val worker = Executors.newSingleThreadExecutor()

        /** Redraw the tile after its fixed values changed. */
        fun update() {
            runCatching {
                getUpdater(Applic.app).requestUpdate(QuickTileService::class.java)
            }
        }
    }
}

private fun buildQuickTile(
    version: String,
    layout: LayoutElementBuilders.LayoutElement,
): TileBuilders.Tile {
    val timeline = TimelineBuilders.Timeline.Builder()
        .addTimelineEntry(TimelineBuilders.TimelineEntry.fromLayoutElement(layout))
        .build()
    return TileBuilders.Tile.Builder()
        .setResourcesVersion(version)
        .setTileTimeline(timeline)
        .build()
}
