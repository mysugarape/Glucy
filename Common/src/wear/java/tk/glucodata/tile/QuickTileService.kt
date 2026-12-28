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
 * values as glass capsules on the "Etagen" layout (two columns whose row
 * widths follow the round rim), one tap logs a value through the journal
 * outbox. The capsules use the active design variant of [QuickTileFrame]
 * (Gliederung, Kompakt or Tiefe). The glass header pill opens the manual
 * quick entry where an insulin type or carbs is chosen and the amount is set
 * with the crown. The fixed values are edited in Settings, Quick-add tile.
 */
class QuickTileService : TileService() {

    private class Frame(
        val png: ByteArray? = null,
        val widthPx: Int = 0,
        val heightPx: Int = 0,
        val count: Int = 0,
        val variant: QuickTileVariant = QuickTileFrame.variant,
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
        val variant = QuickTileFrame.variant
        val activeIndex = QuickAddTileConfig.activeIndex(app)
        val bitmap = runCatching {
            wellenQuickTileBitmap(
                widthPx = size.widthPx,
                heightPx = size.heightPx,
                headerText = header,
                values = values,
                typeface = app.resources.getFont(R.font.ibm_plex_sans_var),
                variant = variant,
                activeIndex = activeIndex,
            )
        }.onFailure { Log.stack(LOG_ID, "render", it) }.getOrNull() ?: return Frame()
        return Frame(bitmap.toPng(), bitmap.width, bitmap.height, values.size, variant)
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
                                                    ActionBuilders.intExtra(QuickAddActivity.SLOT_ENTRY),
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

        val hitRows = QuickTileFrame.hitRows(frame.count, frame.variant)
        val column = LayoutElementBuilders.Column.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setTop(dp((hitRows.firstOrNull()?.firstOrNull()?.top ?: 0.2f) * heightDp))
                            .build(),
                    )
                    .build(),
            )
        var slot = 0
        hitRows.forEachIndexed { rowIndex, rowCells ->
            val row = LayoutElementBuilders.Row.Builder()
            rowCells.forEachIndexed { colIndex, hit ->
                val hitWidth = (hit.right - hit.left) * widthDp
                val hitHeight = (hit.bottom - hit.top) * heightDp
                val index = slot
                slot++
                row.addContent(
                    LayoutElementBuilders.Box.Builder()
                        .setWidth(dp(hitWidth))
                        .setHeight(dp(hitHeight))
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
                val next = rowCells.getOrNull(colIndex + 1)
                if (next != null) {
                    val gapX = (next.left - hit.right) * widthDp
                    if (gapX > 0.01f) {
                        row.addContent(
                            LayoutElementBuilders.Spacer.Builder()
                                .setWidth(dp(gapX))
                                .setHeight(dp(1f))
                                .build(),
                        )
                    }
                }
            }
            column.addContent(row.build())
            val nextRow = hitRows.getOrNull(rowIndex + 1)?.firstOrNull()
            if (nextRow != null) {
                val gapY = (nextRow.top - rowCells.first().bottom) * heightDp
                if (gapY > 0.01f) {
                    column.addContent(
                        LayoutElementBuilders.Spacer.Builder()
                            .setWidth(dp(1f))
                            .setHeight(dp(gapY))
                            .build(),
                    )
                }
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
