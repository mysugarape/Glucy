package tk.glucodata.tile

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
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
import tk.glucodata.MainActivity
import tk.glucodata.Notify
import tk.glucodata.R
import tk.glucodata.WearJournalSync
import tk.glucodata.data.journal.WearJournalIobDisplay
import tk.glucodata.glucosecomplication.ComplicationRenderer
import tk.glucodata.glucosecomplication.GlucoseComplicationData
import java.util.Locale

/**
 * The current glucose on a tile: value, trend arrow, reading time and the recent trace, drawn
 * by the same renderer as the chart complications. Tapping it opens the app.
 *
 * Tiles are laid out by the system, which can only show what a layout describes, so the
 * picture is rendered here and handed over as one image resource. Rendering reads history
 * through the native store, so both callbacks do it off the main thread.
 */
/** Watch-local tile style: 0 trace, 1 large value, 2 value with IOB/COB. */
object WearTileStyle {
    private const val PREFS = "wear_tile_style"
    private const val KEY = "style"
    const val COUNT = 3

    fun style(context: android.content.Context?): Int =
        if (context == null) 0 else runCatching {
            context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getInt(KEY, 0)
        }.getOrDefault(0).coerceIn(0, COUNT - 1)

    fun setStyle(context: android.content.Context, value: Int) {
        runCatching {
            context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
                .edit().putInt(KEY, value.coerceIn(0, COUNT - 1)).apply()
        }
        GlucoseTileService.update()
    }
}

class GlucoseTileService : TileService() {

    /** One rendering: the picture's PNG, or null when there is no reading to show. */
    private class Frame(
        val png: ByteArray? = null,
        val widthPx: Int = 0,
        val heightPx: Int = 0,
        val readingTimeMillis: Long = 0L,
    ) {
        val version = GlucoseTileFrame.version(readingTimeMillis, png)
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
        return background("tile") {
            val frame = render(device.screenWidthDp, device.screenHeightDp, device.screenDensity)
            lastFrame = frame
            buildGlucoseTile(
                version = frame.version,
                noValue = layout(null, device.screenDensity),
                reading = frame.takeIf { it.png != null }?.let { layout(it, device.screenDensity) },
                readingTimeMillis = frame.readingTimeMillis,
                tileCreatedAtMillis = System.currentTimeMillis(),
            )
        }
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> {
        val device = requestParams.deviceConfiguration
        return background("resources") {
            // A saved layout has a validity window for one reading. On service recreation,
            // only redraw the image if the current reading still has that timestamp.
            val version = requestParams.version
            val frame = lastFrame?.takeIf { it.version == version }
                ?: GlucoseTileFrame.readingTimeFromVersion(version)?.takeIf { it > 0L }?.let {
                    render(device.screenWidthDp, device.screenHeightDp, device.screenDensity, it)
                }
            // Always name the image: a layout saved while a reading was shown still points at
            // it, and the reading may have expired since. A blank one stands in then.
            val png = frame?.png ?: blankPng
            val widthPx = if (frame?.png == null) 1 else frame.widthPx
            val heightPx = if (frame?.png == null) 1 else frame.heightPx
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

    private fun render(
        screenWidthDp: Int,
        screenHeightDp: Int,
        density: Float,
        expectedReadingTimeMillis: Long? = null,
    ): Frame {
        val isMmol = ComplicationRenderer.isMmol()
        val size = GlucoseTileFrame.chartSize(screenWidthDp, screenHeightDp, density)
        val reading = runCatching { GlucoseComplicationData.currentReading() }.getOrNull()
            ?.takeIf { expectedReadingTimeMillis == null || it.timeMillis == expectedReadingTimeMillis }
        if (reading == null) return Frame()
        val style = runCatching { WearTileStyle.style(Applic.app) }.getOrDefault(0)
        val bitmap = runCatching {
            when (style) {
                1, 2 -> {
                    val side = if (style == 2) GlucoseTileFrame.valueSide(size) else (size.heightPx * 1.5f).toInt()
                    val base = ComplicationRenderer.valueWithArrowBitmap(
                        side, reading.text, reading.value, reading.rate, isMmol, icon = style == 1,
                    )
                    if (style == 2) withIobCob(base, reading.timeMillis) else base
                }
                else -> ComplicationRenderer.chartBitmap(
                    width = size.widthPx,
                    height = size.heightPx,
                    isMmol = isMmol,
                    valueText = reading.text,
                    value = reading.value,
                    rate = reading.rate,
                    timeMillis = reading.timeMillis,
                    showArrow = true,
                    showTime = true,
                    inset = false,
                ) ?: ComplicationRenderer.valueWithArrowBitmap(
                    GlucoseTileFrame.valueSide(size), reading.text, reading.value, reading.rate, isMmol,
                )
            }
        }.onFailure { Log.stack(LOG_ID, "render", it) }.getOrNull()
            ?: return Frame()
        val halo = drawHaloDisc(bitmap)
        return Frame(halo.toPng(), halo.width, halo.height, reading.timeMillis)
    }

    /** Halo disc behind the trace: full-size square, dark gradient, lifted glass disc, rim and ring. */
    private fun drawHaloDisc(base: Bitmap): Bitmap {
        val side = maxOf(base.width, base.height)
        val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, side.toFloat(), intArrayOf(0xFF101B2D.toInt(), 0xFF0B1017.toInt(), 0xFF05080E.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, side.toFloat(), side.toFloat(), bg)
        val cx = side / 2f
        val cy = side / 2f
        val discR = side * 0.46f
        val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(cx - side * 0.04f, cy - side * 0.06f, side * 0.36f, intArrayOf(0xB817345A.toInt(), 0xCC071322.toInt()), null, Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(cx, cy, discR, disc)
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.4f; color = 0x26FFFFFF }
        canvas.drawCircle(cx, cy, discR, rim)
        val ringR = side * 0.485f
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = side * 0.014f; strokeCap = Paint.Cap.ROUND; color = 0xFF132840.toInt() }
        canvas.drawArc(android.graphics.RectF(cx - ringR, cy - ringR, cx + ringR, cy + ringR), 170f, 260f, false, track)
        val band = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = side * 0.014f; strokeCap = Paint.Cap.ROUND; color = 0xFF4FD18B.toInt() }
        canvas.drawArc(android.graphics.RectF(cx - ringR, cy - ringR, cx + ringR, cy + ringR), -30f, 90f, false, band)
        val contentSize = side * 0.80f
        val scale = contentSize / maxOf(base.width, base.height)
        val drawW = base.width * scale
        val drawH = base.height * scale
        val src = android.graphics.Rect(0, 0, base.width, base.height)
        val dst = android.graphics.RectF(cx - drawW / 2f, cy - drawH / 2f, cx + drawW / 2f, cy + drawH / 2f)
        canvas.drawBitmap(base, src, dst, Paint(Paint.ANTI_ALIAS_FLAG))
        return out
    }

    /** Value tile plus the watch's local IOB/COB line; returns the base tile if none exists. */
    private fun withIobCob(base: Bitmap, readingTimeMillis: Long): Bitmap {
        val journal = runCatching { WearJournalSync.journal.value }.getOrNull() ?: return base
        val display = runCatching {
            WearJournalIobDisplay.activeOnly(journal, System.currentTimeMillis(), Locale.getDefault())
        }.getOrNull() ?: return base
        val line = listOfNotNull(
            display.iob?.let { "IOB $it U" },
            display.cob?.let { "COB $it g" },
        ).joinToString(" · ")
        if (line.isBlank()) return base
        val width = base.width
        val extra = (base.height * 0.22f).toInt().coerceAtLeast(1)
        val result = Bitmap.createBitmap(width, base.height + extra, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawBitmap(base, 0f, 0f, null)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_COLOR
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = extra * 0.70f
        }
        canvas.drawText(line, width / 2f, base.height + extra * 0.78f, paint)
        return result
    }

    private fun layout(frame: Frame?, density: Float): LayoutElementBuilders.LayoutElement {
        val open = ModifiersBuilders.Clickable.Builder()
            .setId("open")
            .setOnClick(ActionBuilders.launchAction(ComponentName(this, MainActivity::class.java)))
            .build()
        val content: LayoutElementBuilders.LayoutElement = if (frame?.png == null) {
            LayoutElementBuilders.Text.Builder()
                .setText(getString(R.string.novalue))
                .setFontStyle(
                    LayoutElementBuilders.FontStyle.Builder()
                        .setSize(sp(20f))
                        .setColor(argb(TEXT_COLOR))
                        .build(),
                )
                .build()
        } else {
            LayoutElementBuilders.Image.Builder()
                .setResourceId(IMAGE_ID)
                .setWidth(dp(GlucoseTileFrame.dp(frame.widthPx, density)))
                .setHeight(dp(GlucoseTileFrame.dp(frame.heightPx, density)))
                .setContentScaleMode(LayoutElementBuilders.CONTENT_SCALE_MODE_FIT)
                .build()
        }
        return LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(open).build())
            .addContent(content)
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
        private const val LOG_ID = "GlucoseTileService"
        private const val IMAGE_ID = "glucose"
        private const val TEXT_COLOR = 0xFFE3E2DE.toInt()

        private val worker = Executors.newSingleThreadExecutor()

        /** Redraw an added tile after a new reading, like the complications. */
        fun update() {
            runCatching {
                getUpdater(Applic.app).requestUpdate(GlucoseTileService::class.java)
            }
        }
    }
}

/** Wear OS switches to the fallback at expiry without calling back into the service. */
internal fun buildGlucoseTile(
    version: String,
    noValue: LayoutElementBuilders.LayoutElement,
    reading: LayoutElementBuilders.LayoutElement?,
    readingTimeMillis: Long,
    tileCreatedAtMillis: Long,
): TileBuilders.Tile {
    val timeline = TimelineBuilders.Timeline.Builder()
        .addTimelineEntry(TimelineBuilders.TimelineEntry.fromLayoutElement(noValue))
    if (reading != null && readingTimeMillis > 0) {
        timeline.addTimelineEntry(
            TimelineBuilders.TimelineEntry.Builder()
                .setLayout(LayoutElementBuilders.Layout.fromLayoutElement(reading))
                .setValidity(
                    TimelineBuilders.TimeInterval.Builder()
                        // The reading already passed freshness checks. A peer clock ahead of
                        // the watch must not delay showing it.
                        .setStartMillis(minOf(tileCreatedAtMillis, readingTimeMillis))
                        .setEndMillis(readingTimeMillis + Notify.glucosetimeout)
                        .build(),
                )
                .build(),
        )
    }
    return TileBuilders.Tile.Builder()
        .setResourcesVersion(version)
        .setTileTimeline(timeline.build())
        .build()
}
