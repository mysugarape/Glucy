package tk.glucodata.tile

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import tk.glucodata.GlucosePoint
import tk.glucodata.glucosecomplication.ComplicationRenderer
import tk.glucodata.glucosecomplication.WellenDesign
import tk.glucodata.glucosecomplication.bundledFaceTypeface
import tk.glucodata.glucosecomplication.wellenPaletteFor

/** Time window of the wave trace inside the tile's Fuge glass. */
internal const val WELLEN_TILE_RANGE_HOURS = 3
internal const val WELLEN_TILE_RANGE_MS = WELLEN_TILE_RANGE_HOURS * 60L * 60L * 1000L

/**
 * Renders the "Glucy Wellen" glucose tile in the 450 px design space of the
 * watch face and scales it to [sizePx]. The tile is made for the values only:
 * night-blue field with dot raster, spectrum ring with the Reiter marker,
 * state pill, large reading, trend arrow, unit, age pill, target-range labels
 * and the recent history chart in the bottom Fuge glass. Nothing from the
 * watch face's extra widgets (weather, battery, steps, time in range, clock)
 * is repeated here. The chart is a clean glass panel: quiet hour grid, mint
 * target band, smooth monotone wave in the ring's value scale with a soft area
 * fill and a glowing newest-reading marker.
 */
internal fun wellenTileBitmap(
    sizePx: Int,
    readingText: String,
    value: Float?,
    rate: Float?,
    low: Float,
    high: Float,
    lowText: String,
    highText: String,
    stateText: String,
    ageText: String?,
    unitText: String,
    chartLabel: String,
    history: List<GlucosePoint>,
    nowMillis: Long,
    typeface: Typeface,
): Bitmap {
    val side = sizePx.coerceAtLeast(1)
    val image = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(image)
    val scale = side / WellenDesign.FIELD
    canvas.scale(scale, scale)
    val cx = WellenDesign.CENTER_X
    val cy = WellenDesign.CENTER_Y

    fun fillPaint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = color
    }
    fun strokePaint(color: Int, width: Float, cap: Paint.Cap = Paint.Cap.BUTT): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = width
            strokeCap = cap
            this.color = color
        }
    fun polar(angle: Float, radius: Float): Pair<Float, Float> {
        val rad = Math.toRadians(angle.toDouble())
        return (cx + radius * cos(rad).toFloat()) to (cy + radius * sin(rad).toFloat())
    }

    // Night-blue field, halo and core glow — the same gradient stops as the face.
    canvas.drawCircle(225f, 225f, 225f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(153f, 90f, 430f,
            intArrayOf(WellenDesign.FIELD_TOP, WellenDesign.FIELD_MID, WellenDesign.FIELD_DEEP),
            floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP)
    })
    canvas.drawCircle(225f, 225f, 225f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(225f, 216f, 225f,
            intArrayOf(0x002B6DA8, 0x002B6DA8, 0x2B3B8CD4, 0x0003060C),
            floatArrayOf(0f, 0.40f, 0.76f, 1f), Shader.TileMode.CLAMP)
    })
    canvas.drawCircle(225f, 235f, 195f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(225f, 235f, 195f,
            intArrayOf(0x4D2C6FAE, 0x1A1B4878, 0x000A1A2E),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
    })
    canvas.drawCircle(cx, cy, 204f, strokePaint(WellenDesign.CHROME, 1f).apply { alpha = 14 })

    // Quiet dot raster: twenty rings, odd rings offset by half a step.
    val dotPaint = fillPaint(0xFFA9D2FF.toInt())
    val fadeStops = floatArrayOf(0f, 0.45f, 0.66f, 0.86f, 1f)
    val fadeAlphas = floatArrayOf(0.30f, 0.42f, 0.95f, 0.92f, 0.22f)
    fun dotFade(radius: Float): Float {
        val t = (radius / 225f).coerceIn(0f, 1f)
        for (i in 1 until fadeStops.size) {
            if (t <= fadeStops[i]) {
                val u = (t - fadeStops[i - 1]) / (fadeStops[i] - fadeStops[i - 1])
                return fadeAlphas[i - 1] + (fadeAlphas[i] - fadeAlphas[i - 1]) * u
            }
        }
        return fadeAlphas.last()
    }
    for (ring in 0 until 20) {
        val radius = 15f + 10.5f * ring
        val count = maxOf(10, (2.0 * Math.PI * radius / 9.42).roundToInt())
        val offset = if (ring % 2 == 0) 0f else 180f / count
        dotPaint.alpha = (255f * 0.40f * dotFade(radius)).roundToInt().coerceIn(0, 255)
        for (i in 0 until count) {
            val a = Math.toRadians((offset + i * 360f / count).toDouble())
            val x = cx + radius * cos(a).toFloat()
            val y = cy + radius * sin(a).toFloat()
            if (x >= 0f && x <= WellenDesign.FIELD && y >= 0f && y <= WellenDesign.FIELD) {
                canvas.drawCircle(x, y, 0.95f, dotPaint)
            }
        }
    }

    // Faceted ring: dark channel, spectrum sweep gradient with soft glow, hairlines.
    val ringRadius = WellenDesign.RING_RADIUS
    val arcBounds = RectF(cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius)
    canvas.drawArc(arcBounds, WellenDesign.ARC_START, WellenDesign.ARC_SWEEP, false,
        strokePaint(0xFF081525.toInt(), 27f, Paint.Cap.ROUND).apply { alpha = 235 })

    val sweepColors = ArrayList<Int>()
    val sweepPositions = ArrayList<Float>()
    sweepColors += WellenDesign.ringStops.first().second
    sweepPositions += 0f
    for ((k, color) in WellenDesign.ringStops) {
        val position = ((k + 0.23f) / 1.88f).coerceIn(0f, 1f) * (WellenDesign.ARC_SWEEP / 360f)
        if (sweepPositions.last() == position) {
            sweepColors[sweepColors.lastIndex] = color
        } else {
            sweepColors += color
            sweepPositions += position
        }
    }
    sweepColors += WellenDesign.ringStops.last().second
    sweepPositions += 1f
    canvas.save()
    canvas.rotate(WellenDesign.ARC_START, cx, cy)
    val sweep = SweepGradient(cx, cy, sweepColors.toIntArray(), sweepPositions.toFloatArray())
    canvas.drawArc(arcBounds, 0f, WellenDesign.ARC_SWEEP, false,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 24f
            strokeCap = Paint.Cap.ROUND
            shader = sweep
            alpha = 87
            maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL)
        })
    canvas.drawArc(arcBounds, 0f, WellenDesign.ARC_SWEEP, false,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 17f
            strokeCap = Paint.Cap.ROUND
            shader = sweep
        })
    canvas.restore()

    fun hairlineArc(radius: Float, color: Int, width: Float, alpha: Int) {
        canvas.drawArc(RectF(cx - radius, cy - radius, cx + radius, cy + radius),
            WellenDesign.ARC_START, WellenDesign.ARC_SWEEP, false,
            strokePaint(color, width, Paint.Cap.ROUND).apply { this.alpha = alpha })
    }
    hairlineArc(188.1f, 0xFF9FCBF2.toInt(), 1.1f, 77)
    hairlineArc(171.9f, WellenDesign.CHROME, 1.1f, 36)

    // Scale ticks, major every 30 degrees; the 240 degree tick is omitted as on the face.
    val minorTick = strokePaint(0xFFCFE6FB.toInt(), 1.1f, Paint.Cap.ROUND).apply { alpha = 82 }
    val majorTick = strokePaint(0xFFE3F2FF.toInt(), 1.6f, Paint.Cap.ROUND).apply { alpha = 158 }
    var tickAngle = 160
    while (tickAngle <= 380) {
        if (tickAngle != 240) {
            val major = tickAngle % 30 == 0
            val (x1, y1) = polar(tickAngle.toFloat(), if (major) 190.5f else 191.5f)
            val (x2, y2) = polar(tickAngle.toFloat(), if (major) 197.2f else 195.2f)
            canvas.drawLine(x1, y1, x2, y2, if (major) majorTick else minorTick)
        }
        tickAngle += 10
    }
    val targetTick = strokePaint(0xFFF4FBFF.toInt(), 2.4f, Paint.Cap.ROUND).apply { alpha = 230 }
    listOf(low, high).forEach { limit ->
        val (x1, y1) = polar(WellenDesign.angle(limit, low, high), 170.8f)
        val (x2, y2) = polar(WellenDesign.angle(limit, low, high), 190.4f)
        canvas.drawLine(x1, y1, x2, y2, targetTick)
    }

    // Marker, arrow and pill colour follows the value's place on the ring.
    val palette = wellenPaletteFor(reading = value != null, value = value, low = low, high = high)

    // Reiter marker: glowing capsule with rim and bright core on the ring band.
    if (value != null) {
        val markerAngle = WellenDesign.angle(value, low, high)
        val markerStart = markerAngle - WellenDesign.MARKER_HALF_SWEEP
        val markerSweep = WellenDesign.MARKER_HALF_SWEEP * 2f
        canvas.drawArc(arcBounds, markerStart, markerSweep, false,
            strokePaint(palette.glow, WellenDesign.MARKER_GLOW_WIDTH, Paint.Cap.ROUND).apply {
                alpha = 107
                maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL)
            })
        canvas.drawArc(arcBounds, markerStart, markerSweep, false,
            strokePaint(palette.capsule, WellenDesign.MARKER_CAPSULE_WIDTH, Paint.Cap.ROUND))
        canvas.drawArc(arcBounds, markerStart, markerSweep, false,
            strokePaint(palette.core, WellenDesign.MARKER_CORE_WIDTH, Paint.Cap.ROUND))
    }

    // Wave glow lines of the Wellen backdrop.
    canvas.drawPath(Path().apply {
        moveTo(74f, 299f)
        cubicTo(128f, 283f, 160f, 286f, 225f, 299f)
        cubicTo(290f, 312f, 322f, 312f, 376f, 296f)
    }, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        shader = LinearGradient(74f, 0f, 376f, 0f,
            intArrayOf(0x008FC7FF, 0x388FC7FF, 0x008FC7FF),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    })
    canvas.drawPath(Path().apply {
        moveTo(96f, 315f)
        cubicTo(148f, 301f, 178f, 303f, 225f, 313f)
        cubicTo(272f, 323f, 302f, 322f, 354f, 311f)
    }, strokePaint(WellenDesign.CHROME, 1.4f).apply { alpha = 23 })
    canvas.drawPath(Path().apply {
        moveTo(132f, 86f)
        cubicTo(162f, 100f, 190f, 101f, 225f, 88f)
        cubicTo(260f, 75f, 288f, 76f, 318f, 90f)
    }, strokePaint(WellenDesign.CHROME, 1.4f).apply { alpha = 18 })

    val bold = bundledFaceTypeface(typeface, 700)
    val semibold = bundledFaceTypeface(typeface, 600)
    val medium = bundledFaceTypeface(typeface, 500)
    val light = bundledFaceTypeface(typeface, 300)

    fun textPaint(typeface: Typeface, sizePx: Float, color: Int, spacingEm: Float = 0f): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = sizePx
            this.color = color
            letterSpacing = spacingEm
        }
    fun drawCentered(text: String, x: Float, centerY: Float, sizePx: Float, maxWidth: Float,
                     typeface: Typeface, color: Int, spacingEm: Float = 0f) {
        val paint = textPaint(typeface, sizePx, color, spacingEm)
        paint.textAlign = Paint.Align.CENTER
        val measured = paint.measureText(text)
        if (maxWidth > 0f && measured > maxWidth) paint.textSize *= maxWidth / measured
        canvas.drawText(text, x, centerY - (paint.ascent() + paint.descent()) / 2f, paint)
    }

    // State pill above the reading.
    val pillText = textPaint(bold, 12.6f, palette.pillInk, 0.7f / 12.6f)
    val pillTextWidth = pillText.measureText(stateText)
    val pillWidth = 39f + pillTextWidth
    val pillLeft = cx - pillWidth / 2f
    val pillCenterY = 100f
    val pillRect = RectF(pillLeft, pillCenterY - 13.5f, pillLeft + pillWidth, pillCenterY + 13.5f)
    canvas.drawRoundRect(pillRect, 13.5f, 13.5f, fillPaint(palette.pillFill))
    canvas.drawRoundRect(pillRect, 13.5f, 13.5f, strokePaint(palette.pillStroke, 1.1f))
    canvas.drawCircle(pillLeft + 15.5f, pillCenterY, 3.4f, fillPaint(palette.pillDot))
    canvas.drawText(stateText, pillLeft + 25.5f,
        pillCenterY - (pillText.ascent() + pillText.descent()) / 2f, pillText)

    // Reading, trend arrow and unit — larger and calmer without the face widgets.
    val valueCenterX = 197f
    val valueCenterY = 181f
    if (value == null) {
        val dash = textPaint(light, 104f, WellenDesign.DIM)
        dash.textAlign = Paint.Align.CENTER
        canvas.drawText("—", valueCenterX,
            valueCenterY - (dash.ascent() + dash.descent()) / 2f, dash)
    } else {
        val number = textPaint(semibold, 124f, WellenDesign.INK, -0.021f)
        number.textAlign = Paint.Align.CENTER
        val measured = number.measureText(readingText)
        if (measured > 180f) number.textSize *= 180f / measured
        canvas.drawText(readingText, valueCenterX,
            valueCenterY - (number.ascent() + number.descent()) / 2f, number)
        val safeRate = rate?.takeIf { it.isFinite() }
        if (safeRate != null) {
            ComplicationRenderer.drawArrow(canvas, 54f, 54f, safeRate, palette.arrow, 294f, 145f)
        }
    }
    drawCentered(unitText, cx, 251.3f, 17.5f, 200f, medium, WellenDesign.UNIT_INK, 1.5f / 17.5f)

    // Age pill under the unit.
    if (!ageText.isNullOrEmpty()) {
        val agePaint = textPaint(medium, 14.6f, WellenDesign.AGE_INK)
        agePaint.textAlign = Paint.Align.CENTER
        val ageWidth = maxOf(88f, agePaint.measureText(ageText) + 38f)
        val ageLeft = cx - ageWidth / 2f
        val ageCenterY = 284f
        val ageRect = RectF(ageLeft, ageCenterY - 13f, ageLeft + ageWidth, ageCenterY + 13f)
        canvas.drawRoundRect(ageRect, 13f, 13f, fillPaint(WellenDesign.PILL_SURFACE))
        canvas.drawRoundRect(ageRect, 13f, 13f,
            strokePaint(WellenDesign.CHROME, 1.1f).apply { alpha = 77 })
        canvas.drawText(ageText, cx, ageCenterY - (agePaint.ascent() + agePaint.descent()) / 2f, agePaint)
    }

    // Target limit labels beside the ring (the Zielbereich).
    drawCentered(lowText, 74f, 237.6f, 16f, 62f, semibold, WellenDesign.LIMIT_INK)
    drawCentered(highText, 331f, 87.6f, 16f, 62f, semibold, WellenDesign.LIMIT_INK)

    // Fuge on glass: the bottom glass panel carries the history chart.
    val tileRect = RectF(86f, 304f, 364f, 412f)
    canvas.drawRoundRect(tileRect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 304f, 0f, 412f,
            intArrayOf(0xB3143253.toInt(), 0xC7081727.toInt()), null, Shader.TileMode.CLAMP)
    })
    canvas.drawRoundRect(tileRect, 24f, 24f,
        strokePaint(WellenDesign.CHROME, 1f).apply { alpha = 64 })
    canvas.drawLine(112f, 305.2f, 338f, 305.2f,
        strokePaint(WellenDesign.GLASS_EDGE, 1f, Paint.Cap.ROUND).apply { alpha = 46 })

    // Chart header: label on the left, target range on the right.
    val labelPaint = textPaint(bold, 12.4f, WellenDesign.LABEL, 1.1f / 12.4f)
    val labelBaseline = 321.8f - (labelPaint.ascent() + labelPaint.descent()) / 2f
    canvas.drawText(chartLabel, 107f, labelBaseline, labelPaint)
    val rangePaint = textPaint(semibold, 12f, WellenDesign.LIMIT_INK)
    rangePaint.textAlign = Paint.Align.RIGHT
    val rangeBaseline = 321.8f - (rangePaint.ascent() + rangePaint.descent()) / 2f
    canvas.drawText("$lowText–$highText", 343f, rangeBaseline, rangePaint)

    drawWellenChart(
        canvas = canvas,
        low = low,
        high = high,
        value = value,
        history = history,
        nowMillis = nowMillis,
        paletteCapsule = palette.capsule,
        left = 107f,
        top = 335f,
        right = 343f,
        bottom = 398f,
    )

    return image
}

/**
 * The recent history inside the Fuge glass panel: a quiet hour grid, the mint
 * target band between the limits, and the readings as a smooth monotone wave
 * coloured by the ring's value scale with a soft area fill below it. The newest
 * reading carries a glowing dot in the ring's colour. Without history a quiet
 * wave line keeps the glass panel calm instead of empty.
 */
private fun drawWellenChart(
    canvas: Canvas,
    low: Float,
    high: Float,
    value: Float?,
    history: List<GlucosePoint>,
    nowMillis: Long,
    paletteCapsule: Int,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
) {
    val width = right - left
    val height = bottom - top
    if (width <= 0f || height <= 0f) return
    val start = nowMillis - WELLEN_TILE_RANGE_MS
    val span = (nowMillis - start).toFloat().coerceAtLeast(1f)
    val minValue = WellenDesign.scaleMin(low, high)
    val maxValue = WellenDesign.scaleMax(low, high)
    val valueSpan = (maxValue - minValue).takeIf { it.isFinite() && it > 0f } ?: 1f
    fun x(time: Long): Float = left + ((time - start).toFloat() / span).coerceIn(0f, 1f) * width
    fun y(v: Float): Float = bottom - ((v - minValue) / valueSpan).coerceIn(0f, 1f) * height

    val points = history
        .filter { it.timestamp in start..nowMillis && it.value.isFinite() && it.value > 0f }
        .sortedBy { it.timestamp }

    canvas.save()
    canvas.clipRect(left, top, right, bottom)

    // Quiet hour grid: one hairline per hour of the window, small foot ticks.
    val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.8f
        color = WellenDesign.CHROME
        alpha = 22
    }
    for (hour in 1 until WELLEN_TILE_RANGE_HOURS) {
        val gx = left + width * hour / WELLEN_TILE_RANGE_HOURS
        canvas.drawLine(gx, top, gx, bottom, gridPaint)
        canvas.drawLine(gx, bottom, gx, bottom + 3.4f, chartStroke(WellenDesign.CHROME, 1f).apply { alpha = 52 })
    }

    // Target band in the ring's mint with dashed limit lines.
    val bandTop = y(high)
    val bandBottom = y(low)
    if (bandBottom > bandTop) {
        canvas.drawRect(left, bandTop, right, bandBottom, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, bandTop, 0f, bandBottom,
                intArrayOf(0x147BE0B8, 0x3D7BE0B8, 0x147BE0B8),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        })
    }
    val limitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.9f
        color = WellenDesign.IN_RANGE
        alpha = 86
        pathEffect = DashPathEffect(floatArrayOf(3.2f, 3.2f), 0f)
    }
    canvas.drawLine(left, bandTop, right, bandTop, limitPaint)
    canvas.drawLine(left, bandBottom, right, bandBottom, limitPaint)

    val latestColor = value?.let { WellenDesign.ringColor(it, low, high) } ?: paletteCapsule
    val shader = traceShader(top, bottom)
    fun tracePaint(strokeWidth: Float, alpha: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        this.strokeWidth = strokeWidth
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        this.shader = shader
        this.alpha = alpha
    }

    if (points.size >= 2) {
        val xs = FloatArray(points.size) { x(points[it].timestamp) }
        val ys = FloatArray(points.size) { y(points[it].value) }
        val curve = monotonePath(xs, ys)

        // Soft area fill under the wave in the newest reading's ring colour.
        val area = Path(curve).apply {
            lineTo(xs.last(), bottom)
            lineTo(xs.first(), bottom)
            close()
        }
        canvas.drawPath(area, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.shader = LinearGradient(0f, top, 0f, bottom,
                intArrayOf(withAlpha(latestColor, 0x59), withAlpha(latestColor, 0x1F), 0x00000000),
                floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP)
        })

        canvas.drawPath(curve, tracePaint(7.2f, 74).apply {
            maskFilter = BlurMaskFilter(3f, BlurMaskFilter.Blur.NORMAL)
        })
        canvas.drawPath(curve, tracePaint(2.8f, 255))

        // Newest reading: glow, ring and bright core in the ring's colour.
        val dotX = xs.last()
        val dotY = ys.last()
        canvas.drawCircle(dotX, dotY, 9.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.shader = RadialGradient(dotX, dotY, 9.5f,
                intArrayOf(withAlpha(latestColor, 0x8C), withAlpha(latestColor, 0x00)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        })
        canvas.drawCircle(dotX, dotY, 4.6f, chartFill(0xE607121F.toInt()))
        canvas.drawCircle(dotX, dotY, 4.6f, chartStroke(latestColor, 2f))
        canvas.drawCircle(dotX, dotY, 2.2f, chartFill(latestColor))
        canvas.drawCircle(dotX, dotY, 0.9f, chartFill(0xFFFFFFFF.toInt()))
    } else {
        // Without history the panel still shows the Wellen wave language.
        val wave = Path().apply {
            moveTo(left, top + height * 0.56f)
            cubicTo(left + width * 0.22f, top + height * 0.36f,
                left + width * 0.36f, top + height * 0.40f,
                left + width * 0.54f, top + height * 0.56f)
            cubicTo(left + width * 0.72f, top + height * 0.72f,
                left + width * 0.84f, top + height * 0.68f,
                right, top + height * 0.48f)
        }
        canvas.drawPath(wave, tracePaint(5.6f, 44).apply {
            maskFilter = BlurMaskFilter(2.6f, BlurMaskFilter.Blur.NORMAL)
        })
        canvas.drawPath(wave, tracePaint(2f, 135))
        if (points.size == 1 || value != null) {
            val dotY = if (points.size == 1) y(points.first().value) else y(value!!)
            val dotX = if (points.size == 1) x(points.first().timestamp) else right - 2f
            canvas.drawCircle(dotX, dotY, 7.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                this.shader = RadialGradient(dotX, dotY, 7.5f,
                    intArrayOf(withAlpha(latestColor, 0x70), withAlpha(latestColor, 0x00)),
                    floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            })
            canvas.drawCircle(dotX, dotY, 3f, chartFill(latestColor))
            canvas.drawCircle(dotX, dotY, 1.2f, chartFill(0xFFFFFFFF.toInt()))
        }
    }
    canvas.restore()
}

/**
 * Smooth monotone cubic curve through the points (Fritsch-Carlson tangents):
 * the wave never overshoots between readings, so peaks and lows stay honest.
 */
private fun monotonePath(xs: FloatArray, ys: FloatArray): Path {
    val n = xs.size
    val path = Path()
    if (n == 0) return path
    path.moveTo(xs[0], ys[0])
    if (n == 1) return path
    val deltas = FloatArray(n - 1)
    for (i in 0 until n - 1) {
        val dx = xs[i + 1] - xs[i]
        deltas[i] = if (dx != 0f) (ys[i + 1] - ys[i]) / dx else 0f
    }
    val tangents = FloatArray(n)
    tangents[0] = deltas[0]
    tangents[n - 1] = deltas[n - 2]
    for (i in 1 until n - 1) {
        val a = deltas[i - 1]
        val b = deltas[i]
        tangents[i] = if (a * b <= 0f) 0f else (2f * a * b) / (a + b)
    }
    for (i in 0 until n - 1) {
        val dx = xs[i + 1] - xs[i]
        path.cubicTo(
            xs[i] + dx / 3f, ys[i] + tangents[i] * dx / 3f,
            xs[i + 1] - dx / 3f, ys[i + 1] - tangents[i + 1] * dx / 3f,
            xs[i + 1], ys[i + 1],
        )
    }
    return path
}

/** Vertical gradient from the ring's colour stops, top (high) to bottom (low). */
private fun traceShader(top: Float, bottom: Float): LinearGradient {
    val stops = WellenDesign.traceStops()
    val positions = FloatArray(stops.size) { stops[it].first }
    val colors = IntArray(stops.size) { stops[it].second }
    return LinearGradient(0f, top, 0f, bottom, colors, positions, Shader.TileMode.CLAMP)
}

private fun withAlpha(color: Int, alpha: Int): Int =
    (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

private fun chartFill(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
    this.color = color
}

private fun chartStroke(color: Int, width: Float): Paint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        this.color = color
    }
