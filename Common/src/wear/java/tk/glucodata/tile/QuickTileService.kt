package tk.glucodata.tile

import android.content.ComponentName
import android.graphics.Bitmap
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
import tk.glucodata.Applic
import tk.glucodata.Log
import tk.glucodata.R

/**
 * Swipeable quick-add tile in the "Glucy Wellen" design: four to six fixed
 * values as Fuge glass tiles on the night-blue field, one tap logs a value
 * through the journal outbox. The glass header pill opens the editor where the
 * insulin type and amount or a food from the phone libraries are chosen.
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
        val app = Applic.app
        val values = QuickAddTileConfig.values(app)
            .take(QuickAddTileConfig.MAX)
        val dpi = density.takeIf { it.isFinite() && it > 0f } ?: 2f
        val size = QuickTileFrame.size(widthDp, heightDp, dpi)
        val header = app.getString(R.string.quick_tile_header)
        val bitmap = runCatching {
            wellenQuickTileBitmap(
                widthPx = size.widthPx,
                heightPx = size.heightPx,
                headerText = header,
                values = values,
                typeface = app.resources.getFont(R.font.ibm_plex_sans_var),
            )
        }.onFailure { Log.stack(LOG_ID, "render", it) }.getOrNull() ?: return Frame()
        return Frame(bitmap.toPng(), bitmap.width, bitmap.height, values.size)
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

        val header = QuickTileFrame.header()
        val headerOverlay = LayoutElementBuilders.Column.Builder()
            .setWidth(expand())
            .setHeight(dp(heightDp.toFloat()))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setTop(dp(header.top * heightDp))
                            .build(),
                    )
                    .build(),
            )
            .addContent(
                LayoutElementBuilders.Box.Builder()
                    .setWidth(dp((header.right - header.left) * widthDp))
                    .setHeight(dp((header.bottom - header.top) * heightDp))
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
                                    .setId("edit")
                                    .setOnClick(
                                        ActionBuilders.launchAction(
                                            ComponentName(this, QuickAddActivity::class.java),
                                            mapOf<String, ActionBuilders.AndroidExtra>(
                                                QuickAddActivity.EXTRA_SLOT to
                                                    ActionBuilders.intExtra(QuickAddActivity.SLOT_EDITOR),
                                            ),
                                        ),
                                    )
                                    .build(),
                            )
                            .build(),
                    )
                    .build(),
            )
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
            .addContent(headerOverlay)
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
