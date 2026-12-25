package tk.glucodata.tile

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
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
 * Renders the "Glucy Wellen" tile in the 450 px design space of the watch face
 * and scales it to [sizePx]. It carries the same night-blue field, dot raster,
 * spectrum ring, Reiter marker, state pill, reading, trend arrow, unit, age
 * pill and glass discs as the face. The left glass disc shows the battery, the
 * right one the 24 h time in range; weather, calendar events and steps stay on
 * the watch face. The Fuge glass tile at the bottom holds the recent trace as
 * a wave, coloured with the ring's value scale and a soft mint target band.
 */
internal fun wellenTileBitmap(
    sizePx: Int,
    readingText: String,
    value: Float?,
    rate: Float?,
    isMmol: Boolean,
    low: Float,
    high: Float,
    lowText: String,
    highText: String,
    stateText: String,
    ageText: String?,
    unitText: String,
    timeInRangePercent: Int?,
    batteryPercent: Int?,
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
    val targetTick = strokePaint(0xFFF4FBFF.toInt(), 2.2f, Paint.Cap.ROUND).apply { alpha = 217 }
    listOf(low, high).forEach { limit ->
        val (x1, y1) = polar(WellenDesign.angle(limit, low, high), 171.8f)
        val (x2, y2) = polar(WellenDesign.angle(limit, low, high), 189.8f)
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

    // State pill above the value.
    val pillText = textPaint(bold, 11.4f, palette.pillInk, 0.75f / 11.4f)
    val pillTextWidth = pillText.measureText(stateText)
    val pillWidth = 35f + pillTextWidth
    val pillLeft = cx - pillWidth / 2f
    val pillCenterY = 104f
    val pillRect = RectF(pillLeft, pillCenterY - 12f, pillLeft + pillWidth, pillCenterY + 12f)
    canvas.drawRoundRect(pillRect, 12f, 12f, fillPaint(palette.pillFill))
    canvas.drawRoundRect(pillRect, 12f, 12f, strokePaint(palette.pillStroke, 1f))
    canvas.drawCircle(pillLeft + 14f, pillCenterY, 3f, fillPaint(palette.pillDot))
    canvas.drawText(stateText, pillLeft + 23f,
        pillCenterY - (pillText.ascent() + pillText.descent()) / 2f, pillText)

    // Reading, trend arrow and unit.
    val valueCenterX = 208f
    val valueCenterY = 186f
    if (value == null) {
        val dash = textPaint(light, 96f, WellenDesign.DIM)
        dash.textAlign = Paint.Align.CENTER
        canvas.drawText("—", valueCenterX,
            valueCenterY - (dash.ascent() + dash.descent()) / 2f, dash)
    } else {
        val number = textPaint(semibold, 114f, WellenDesign.INK, -0.021f)
        number.textAlign = Paint.Align.CENTER
        val measured = number.measureText(readingText)
        if (measured > 168f) number.textSize *= 168f / measured
        canvas.drawText(readingText, valueCenterX,
            valueCenterY - (number.ascent() + number.descent()) / 2f, number)
        val safeRate = rate?.takeIf { it.isFinite() }
        if (safeRate != null) {
            ComplicationRenderer.drawArrow(canvas, 48f, 48f, safeRate, palette.arrow, 281f, 152.6f)
        }
    }
    drawCentered(unitText, cx, 255.3f, 13.5f, 170f, medium, WellenDesign.UNIT_INK, 1.6f / 13.5f)

    // Age pill under the unit.
    if (!ageText.isNullOrEmpty()) {
        val agePaint = textPaint(medium, 13f, WellenDesign.AGE_INK)
        agePaint.textAlign = Paint.Align.CENTER
        val ageWidth = maxOf(80f, agePaint.measureText(ageText) + 36f)
        val ageLeft = cx - ageWidth / 2f
        val ageCenterY = 283f
        val ageRect = RectF(ageLeft, ageCenterY - 12f, ageLeft + ageWidth, ageCenterY + 12f)
        canvas.drawRoundRect(ageRect, 12f, 12f, fillPaint(WellenDesign.PILL_SURFACE))
        canvas.drawRoundRect(ageRect, 12f, 12f,
            strokePaint(WellenDesign.CHROME, 1f).apply { alpha = 77 })
        canvas.drawText(ageText, cx, ageCenterY - (agePaint.ascent() + agePaint.descent()) / 2f, agePaint)
    }

    // Target limit labels beside the ring.
    drawCentered(lowText, 74f, 237.6f, 12.5f, 54f, semibold, WellenDesign.LIMIT_INK)
    drawCentered(highText, 331f, 87.6f, 12.5f, 54f, semibold, WellenDesign.LIMIT_INK)

    // Glass discs: battery on the left, 24 h time in range on the right.
    fun drawDisc(centerX: Float, centerY: Float) {
        canvas.drawCircle(centerX, centerY, 27f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(centerX - 6.48f, centerY - 12.96f, 44.28f,
                intArrayOf(0x94356897.toInt(), 0x8C12293F.toInt(), 0xCC07121F.toInt()),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        })
        canvas.drawCircle(centerX, centerY, 27f,
            strokePaint(WellenDesign.CHROME, 1f).apply { alpha = 66 })
        canvas.drawArc(RectF(centerX - 27f, centerY - 27f, centerX + 27f, centerY + 27f),
            216f, 86f, false,
            strokePaint(WellenDesign.GLASS_EDGE, 1.1f, Paint.Cap.ROUND).apply { alpha = 61 })
    }
    drawDisc(97f, 186f)
    drawDisc(357f, 186f)

    // Battery icon with a fill level from the watch battery, percentage below it.
    val iconStroke = WellenDesign.LIMIT_INK
    canvas.drawRoundRect(RectF(94f, 164.78f, 100f, 168.38f), 1.32f, 1.32f, fillPaint(iconStroke))
    val batteryBody = RectF(90.4f, 167.6f, 103.6f, 190.4f)
    canvas.drawRoundRect(batteryBody, 3.6f, 3.6f, fillPaint(0x8C0B1828.toInt()))
    canvas.drawRoundRect(batteryBody, 3.6f, 3.6f, strokePaint(iconStroke, 2.2f))
    val level = batteryPercent?.coerceIn(0, 100)
    if (level != null && level > 0) {
        val fillBottom = 188f
        val fillTop = 169.6f
        val fillHeight = (fillBottom - fillTop) * (level / 100f)
        if (fillHeight > 0.5f) {
            val corner = minOf(1.8f, fillHeight / 2f)
            canvas.drawRoundRect(RectF(92.5f, fillBottom - fillHeight, 101.5f, fillBottom),
                corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(92.5f, fillTop, 92.5f, fillBottom,
                        intArrayOf(0xFFA9DCFF.toInt(), 0xFF6FB4F5.toInt()), null,
                        Shader.TileMode.CLAMP)
                    alpha = 242
                })
        }
    }
    drawCentered(if (level != null) "$level %" else "—", 97f, 200.5f, 12.5f, 44f, semibold,
        0xFFE8F2FF.toInt())

    // Time-in-range disc: small target ring icon plus the 24 h percentage.
    canvas.drawCircle(357f, 175.6f, 6.2f, strokePaint(iconStroke, 2.1f, Paint.Cap.ROUND))
    canvas.drawCircle(357f, 175.6f, 2.1f, fillPaint(iconStroke))
    drawCentered(if (timeInRangePercent != null) "$timeInRangePercent %" else "—",
        357f, 200.5f, 12.5f, 44f, semibold, 0xFFE8F2FF.toInt())

    // Fuge on glass: the bottom glass tile carries the wave trace.
    val tileRect = RectF(86f, 310f, 364f, 407f)
    canvas.drawRoundRect(tileRect, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 310f, 0f, 407f,
            intArrayOf(0xB3143253.toInt(), 0xC7081727.toInt()), null, Shader.TileMode.CLAMP)
    })
    canvas.drawRoundRect(tileRect, 22f, 22f,
        strokePaint(WellenDesign.CHROME, 1f).apply { alpha = 64 })
    canvas.drawLine(112f, 311.2f, 338f, 311.2f,
        strokePaint(WellenDesign.GLASS_EDGE, 1f, Paint.Cap.ROUND).apply { alpha = 46 })
    val labelPaint = textPaint(bold, 9.6f, WellenDesign.LABEL, 1.15f / 9.6f)
    canvas.drawText(chartLabel, 112f,
        322.8f - (labelPaint.ascent() + labelPaint.descent()) / 2f, labelPaint)

    drawWaveTrace(
        canvas = canvas,
        low = low,
        high = high,
        value = value,
        history = history,
        nowMillis = nowMillis,
        paletteCapsule = palette.capsule,
        left = 108f,
        top = 330f,
        right = 342f,
        bottom = 398f,
    )

    return image
}

/**
 * The recent trace inside the tile's Fuge glass: target band in the ring's
 * mint, a smooth wave in the ring's value scale (rose low, mint in target,
 * amber high, rose very high) and a dot on the latest reading.
 */
private fun drawWaveTrace(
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

    // Target band in the ring's mint, soft at both edges.
    val bandTop = y(high)
    val bandBottom = y(low)
    if (bandBottom > bandTop) {
        canvas.drawRect(left, bandTop, right, bandBottom, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, bandTop, 0f, bandBottom,
                intArrayOf(0x007BE0B8, 0x467BE0B8, 0x007BE0B8),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        })
    }
    val limitLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.8f
        color = WellenDesign.IN_RANGE
        alpha = 46
    }
    canvas.drawLine(left, bandTop, right, bandTop, limitLine)
    canvas.drawLine(left, bandBottom, right, bandBottom, limitLine)

    // The trace uses the ring's value scale as a vertical colour gradient.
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
        val path = Path()
        var previous: GlucosePoint? = null
        for (point in points) {
            val px = x(point.timestamp)
            val py = y(point.value)
            val last = previous
            if (last == null) {
                path.moveTo(px, py)
            } else {
                val controlX = (x(last.timestamp) + px) / 2f
                path.cubicTo(controlX, y(last.value), controlX, py, px, py)
            }
            previous = point
        }
        canvas.drawPath(path, tracePaint(6.2f, 70).apply {
            maskFilter = BlurMaskFilter(2.6f, BlurMaskFilter.Blur.NORMAL)
        })
        canvas.drawPath(path, tracePaint(2.4f, 255))

        val latest = points.last()
        val dotX = x(latest.timestamp)
        val dotY = y(latest.value)
        canvas.drawCircle(dotX, dotY, 5.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = paletteCapsule
            alpha = 70
        })
        canvas.drawCircle(dotX, dotY, 2.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = paletteCapsule
        })
        canvas.drawCircle(dotX, dotY, 1.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0xFFFFFFFF.toInt()
        })
    } else {
        // Without history the tile still shows the ring's wave language.
        val wave = Path().apply {
            moveTo(left, top + height * 0.55f)
            cubicTo(left + width * 0.22f, top + height * 0.38f,
                left + width * 0.34f, top + height * 0.42f,
                left + width * 0.52f, top + height * 0.55f)
            cubicTo(left + width * 0.70f, top + height * 0.68f,
                left + width * 0.82f, top + height * 0.66f,
                right, top + height * 0.48f)
        }
        canvas.drawPath(wave, tracePaint(1.8f, 95))
        val latestY = value?.let { y(it) } ?: (top + height * 0.55f)
        canvas.drawCircle(right, latestY, 2.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = paletteCapsule
        })
    }
    canvas.restore()
}

/** Vertical gradient from the ring's colour stops, top (high) to bottom (low). */
private fun traceShader(top: Float, bottom: Float): LinearGradient {
    val stops = WellenDesign.traceStops()
    val positions = FloatArray(stops.size) { stops[it].first }
    val colors = IntArray(stops.size) { stops[it].second }
    return LinearGradient(0f, top, 0f, bottom, colors, positions, Shader.TileMode.CLAMP)
}
