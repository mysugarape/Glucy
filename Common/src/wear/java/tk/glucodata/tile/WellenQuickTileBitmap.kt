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
import android.graphics.Typeface
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import tk.glucodata.glucosecomplication.WellenDesign
import tk.glucodata.glucosecomplication.bundledFaceTypeface

/**
 * Renders the quick-add tile in the "Glucy Wellen" design: round night-blue
 * field with dot raster and wave lines, a glass header pill, and the four to
 * six fixed values as glass buttons. Three switchable layouts share the same
 * look ([QuickTileVariant]): two-column glass capsules ("Etagen"), round glass
 * buttons ("Knöpfe") and single-column glass bars ("Zeilen"). Insulin buttons
 * use the chrome blue, carb buttons the amber of the ring; the big value stays
 * in reading ink. All buttons fit inside the round tile with clear, separate
 * hit areas and readable labels. Coordinates use the 450 px design space of
 * the watch face, scaled to the tile size.
 */
internal fun wellenQuickTileBitmap(
    widthPx: Int,
    heightPx: Int,
    headerText: String,
    values: List<QuickTileValue>,
    typeface: Typeface,
    variant: QuickTileVariant = QuickTileFrame.variant,
): Bitmap {
    val width = widthPx.coerceAtLeast(1)
    val height = heightPx.coerceAtLeast(1)
    val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(image)
    val s = minOf(width, height) / WellenDesign.FIELD
    val cx = width / 2f
    val cy = height / 2f

    // Night-blue field, halo and core glow — the same gradient stops as the face.
    canvas.drawCircle(cx, cy, 225f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx - 72f * s, cy - 135f * s, 430f * s,
            intArrayOf(WellenDesign.FIELD_TOP, WellenDesign.FIELD_MID, WellenDesign.FIELD_DEEP),
            floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP,
        )
    })
    canvas.drawCircle(cx, cy, 225f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx, cy - 9f * s, 225f * s,
            intArrayOf(0x002B6DA8, 0x002B6DA8, 0x2B3B8CD4, 0x0003060C),
            floatArrayOf(0f, 0.40f, 0.76f, 1f), Shader.TileMode.CLAMP,
        )
    })
    canvas.drawCircle(cx, cy + 10f * s, 195f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx, cy + 10f * s, 195f * s,
            intArrayOf(0x4D2C6FAE, 0x1A1B4878, 0x000A1A2E),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
    })
    canvas.drawCircle(cx, cy, 204f * s, strokePaint(WellenDesign.CHROME, 1f * s).apply { alpha = 14 })

    // Quiet dot raster: twenty rings, odd rings offset by half a step (face geometry).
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
            val x = cx + radius * cos(a).toFloat() * s
            val y = cy + radius * sin(a).toFloat() * s
            canvas.drawCircle(x, y, 0.95f * s, dotPaint)
        }
    }

    // Wave glow lines of the Wellen backdrop, in the face's 450 px coordinates.
    canvas.save()
    canvas.translate(cx - 225f * s, cy - 225f * s)
    canvas.scale(s, s)
    canvas.drawPath(Path().apply {
        moveTo(74f, 299f)
        cubicTo(128f, 283f, 160f, 286f, 225f, 299f)
        cubicTo(290f, 312f, 322f, 312f, 376f, 296f)
    }, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        shader = LinearGradient(
            74f, 0f, 376f, 0f,
            intArrayOf(0x008FC7FF, 0x388FC7FF, 0x008FC7FF),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
        )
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
    canvas.restore()

    val bold = bundledFaceTypeface(typeface, 700)
    val semibold = bundledFaceTypeface(typeface, 600)

    // Glass header pill: state-pill shape with a mint dot and the header text.
    val head = QuickTileFrame.header()
    val headerCenterX = (head.left + head.right) / 2f * width
    val headerCenterY = (head.top + head.bottom) / 2f * height
    val headerMaxWidth = (head.right - head.left) * width
    // Header text at tile size: nearly the height of the header band.
    val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = bold
        textSize = 16.4f * s
        color = WellenDesign.INK
        letterSpacing = 0.55f / 16.4f
    }
    val textWidth = headerPaint.measureText(headerText)
    val pillWidth = minOf(40f * s + textWidth, headerMaxWidth)
    val pillHeight = 27f * s
    val pillLeft = headerCenterX - pillWidth / 2f
    val pillRect = RectF(
        pillLeft, headerCenterY - pillHeight / 2f,
        pillLeft + pillWidth, headerCenterY + pillHeight / 2f,
    )
    canvas.drawRoundRect(pillRect, 13.5f * s, 13.5f * s, fillPaint(WellenDesign.PILL_SURFACE))
    canvas.drawRoundRect(pillRect, 13.5f * s, 13.5f * s,
        strokePaint(WellenDesign.CHROME, 1.1f * s).apply { alpha = 77 })
    canvas.drawCircle(pillLeft + 16f * s, headerCenterY, 3.4f * s, fillPaint(WellenDesign.IN_RANGE))
    headerPaint.textAlign = Paint.Align.LEFT
    val maxHeaderText = (pillWidth - 40f * s).coerceAtLeast(1f)
    if (headerPaint.measureText(headerText) > maxHeaderText) {
        headerPaint.textSize *= maxHeaderText / headerPaint.measureText(headerText)
    }
    canvas.drawText(
        headerText, pillLeft + 26f * s,
        headerCenterY - (headerPaint.ascent() + headerPaint.descent()) / 2f, headerPaint,
    )

    // Fixed values as glass buttons of the active layout variant.
    val cells = QuickTileFrame.cells(values.size, variant)
    val stackRows = if (values.size <= 4) 2 else 3
    values.forEachIndexed { index, value ->
        val cell = cells.getOrNull(index) ?: return@forEachIndexed
        val bounds = RectF(cell.left * width, cell.top * height, cell.right * width, cell.bottom * height)
        when (variant) {
            QuickTileVariant.STACKS ->
                drawStackCell(canvas, bounds, s, value, stackRows, bold, semibold)
            QuickTileVariant.BUTTONS ->
                drawButtonCell(canvas, bounds, s, value, bold, semibold)
            QuickTileVariant.LIST ->
                drawListRow(canvas, bounds, s, value, bold, semibold)
        }
    }

    return image
}

// Glass capsule in two columns: Reiter marker, accent label, big reading value.
private fun drawStackCell(
    canvas: Canvas,
    bounds: RectF,
    s: Float,
    value: QuickTileValue,
    rows: Int,
    bold: Typeface,
    semibold: Typeface,
) {
    val accent = if (value.isInsulin) WellenDesign.CHROME else WellenDesign.HIGH
    drawGlassRect(canvas, bounds, 24f * s, s, accent)

    val pad = 12f * s
    val capWidth = 30f * s
    val capHeight = (if (rows <= 2) 6f else 5.5f) * s
    val capsule = RectF(
        bounds.left + pad, bounds.top + pad,
        bounds.left + pad + capWidth, bounds.top + pad + capHeight,
    )
    drawMarkerCapsule(canvas, capsule, s, accent)

    val maxText = (bounds.width() - pad * 2f).coerceAtLeast(1f)
    val labelBase = if (rows <= 2) 19f else 17f
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = bold
        color = accent
        textSize = labelBase * s
        letterSpacing = 0.45f / labelBase
        textAlign = Paint.Align.LEFT
    }
    val label = value.label.uppercase(Locale.getDefault())
    fitText(labelPaint, label, maxText)
    val labelCenterY = bounds.top + pad + capHeight + (if (rows <= 2) 13f else 11f) * s
    canvas.drawText(
        label, bounds.left + pad,
        labelCenterY - (labelPaint.ascent() + labelPaint.descent()) / 2f, labelPaint,
    )

    val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = semibold
        color = WellenDesign.INK
        textSize = (if (rows <= 2) 56f else 40f) * s
        textScaleX = 0.90f
        textAlign = Paint.Align.LEFT
    }
    val text = QuickAddTileConfig.formatValue(value)
    fitText(valuePaint, text, maxText)
    val valueCenterY = bounds.top + bounds.height() * (if (rows <= 2) 0.67f else 0.69f)
    canvas.drawText(
        text, bounds.left + pad,
        valueCenterY - (valuePaint.ascent() + valuePaint.descent()) / 2f, valuePaint,
    )
}

// Round glass button: capsule, accent label and value centred inside a disc.
private fun drawButtonCell(
    canvas: Canvas,
    bounds: RectF,
    s: Float,
    value: QuickTileValue,
    bold: Typeface,
    semibold: Typeface,
) {
    val accent = if (value.isInsulin) WellenDesign.CHROME else WellenDesign.HIGH
    val cx = bounds.centerX()
    val cy = bounds.centerY()
    val diameter = minOf(bounds.width(), bounds.height())
    val radius = diameter / 2f

    // Glass disc: deep gradient body, accent glow and bright rim.
    canvas.drawCircle(cx, cy, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            cx, cy - radius, cx, cy + radius,
            intArrayOf(
                (WellenDesign.GLASS_TOP and 0x00FFFFFF) or (0xB8 shl 24),
                (WellenDesign.GLASS_BOTTOM and 0x00FFFFFF) or (0xCC shl 24),
            ),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
    })
    canvas.drawCircle(cx, cy, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx + radius * 0.32f, cy - radius * 0.36f, radius * 1.15f,
            intArrayOf((accent and 0x00FFFFFF) or (0x40 shl 24), 0x00000000),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
    })
    canvas.drawCircle(cx, cy, radius - 0.5f * s,
        strokePaint(WellenDesign.CHROME, 1.1f * s).apply { alpha = 72 })
    val arcBounds = RectF(
        cx - radius + 2.2f * s, cy - radius + 2.2f * s,
        cx + radius - 2.2f * s, cy + radius - 2.2f * s,
    )
    canvas.drawArc(arcBounds, 208f, 124f, false,
        strokePaint(WellenDesign.GLASS_EDGE, 1.2f * s, Paint.Cap.ROUND).apply { alpha = 54 })

    val capWidth = diameter * 0.24f
    val capHeight = maxOf(4.5f * s, diameter * 0.055f)
    val capsule = RectF(
        cx - capWidth / 2f, cy - radius * 0.60f,
        cx + capWidth / 2f, cy - radius * 0.60f + capHeight,
    )
    drawMarkerCapsule(canvas, capsule, s, accent)

    val maxText = diameter * 0.78f
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = bold
        color = accent
        textSize = diameter * 0.165f
        letterSpacing = 0.45f * s / (diameter * 0.165f)
        textAlign = Paint.Align.CENTER
    }
    val label = value.label.uppercase(Locale.getDefault())
    fitText(labelPaint, label, maxText)
    val labelCenterY = cy - radius * 0.21f
    canvas.drawText(
        label, cx,
        labelCenterY - (labelPaint.ascent() + labelPaint.descent()) / 2f, labelPaint,
    )

    val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = semibold
        color = WellenDesign.INK
        textSize = diameter * 0.33f
        textScaleX = 0.90f
        textAlign = Paint.Align.CENTER
    }
    val text = QuickAddTileConfig.formatValue(value)
    fitText(valuePaint, text, maxText)
    val valueCenterY = cy + radius * 0.29f
    canvas.drawText(
        text, cx,
        valueCenterY - (valuePaint.ascent() + valuePaint.descent()) / 2f, valuePaint,
    )
}

// Horizontal glass bar: vertical Reiter marker left, label beside it, value right.
private fun drawListRow(
    canvas: Canvas,
    bounds: RectF,
    s: Float,
    value: QuickTileValue,
    bold: Typeface,
    semibold: Typeface,
) {
    val accent = if (value.isInsulin) WellenDesign.CHROME else WellenDesign.HIGH
    val rowHeight = bounds.height()
    val corner = minOf(26f * s, rowHeight / 2f)
    drawGlassRect(canvas, bounds, corner, s, accent)

    val pad = (rowHeight * 0.22f).coerceIn(10f * s, 16f * s)
    val markerWidth = (rowHeight * 0.12f).coerceAtLeast(6f * s)
    val markerHeight = rowHeight * 0.48f
    val gap = (rowHeight * 0.18f).coerceIn(8f * s, 12f * s)
    val marker = RectF(
        bounds.left + pad, bounds.centerY() - markerHeight / 2f,
        bounds.left + pad + markerWidth, bounds.centerY() + markerHeight / 2f,
    )
    drawMarkerCapsule(canvas, marker, s, accent)

    val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = semibold
        color = WellenDesign.INK
        textSize = (rowHeight * 0.62f).coerceIn(26f * s, 40f * s)
        textScaleX = 0.90f
        textAlign = Paint.Align.RIGHT
    }
    val text = QuickAddTileConfig.formatValue(value)
    fitText(valuePaint, text, bounds.width() * 0.42f)
    val valueX = bounds.right - pad
    canvas.drawText(
        text, valueX,
        bounds.centerY() - (valuePaint.ascent() + valuePaint.descent()) / 2f, valuePaint,
    )

    val labelLeft = bounds.left + pad + markerWidth + gap
    val valueWidth = valuePaint.measureText(text)
    val labelMax = (valueX - valueWidth - gap - labelLeft).coerceAtLeast(1f)
    val labelSize = (rowHeight * 0.36f).coerceIn(15f * s, 20f * s)
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = bold
        color = accent
        textSize = labelSize
        letterSpacing = 0.45f * s / labelSize
        textAlign = Paint.Align.LEFT
    }
    val label = value.label.uppercase(Locale.getDefault())
    fitText(labelPaint, label, labelMax)
    canvas.drawText(
        label, labelLeft,
        bounds.centerY() - (labelPaint.ascent() + labelPaint.descent()) / 2f, labelPaint,
    )
}

// Fuge glass surface: deep gradient, accent glow, glass edge and top highlight.
private fun drawGlassRect(canvas: Canvas, bounds: RectF, corner: Float, s: Float, accent: Int) {
    canvas.drawRoundRect(bounds, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            bounds.left, bounds.top, bounds.left, bounds.bottom,
            intArrayOf(
                (WellenDesign.GLASS_TOP and 0x00FFFFFF) or (0xB8 shl 24),
                (WellenDesign.GLASS_BOTTOM and 0x00FFFFFF) or (0xCC shl 24),
            ),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
    })
    canvas.drawRoundRect(bounds, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            bounds.right - bounds.width() * 0.22f, bounds.top + bounds.height() * 0.18f,
            maxOf(bounds.width(), bounds.height()) * 0.9f,
            intArrayOf((accent and 0x00FFFFFF) or (0x38 shl 24), 0x00000000),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
    })
    canvas.drawRoundRect(bounds, corner, corner, strokePaint(WellenDesign.CHROME, 1f * s).apply { alpha = 64 })
    val inset = minOf(14f * s, bounds.width() * 0.2f)
    canvas.drawLine(
        bounds.left + inset, bounds.top + 1.4f * s,
        bounds.right - inset, bounds.top + 1.4f * s,
        strokePaint(WellenDesign.GLASS_EDGE, 1f * s, Paint.Cap.ROUND).apply { alpha = 46 },
    )
}

// Reiter marker capsule: soft glow, accent capsule and bright core.
private fun drawMarkerCapsule(canvas: Canvas, rect: RectF, s: Float, accent: Int) {
    val radius = minOf(rect.width(), rect.height()) / 2f
    canvas.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        alpha = 110
        maskFilter = BlurMaskFilter(3.4f * s, BlurMaskFilter.Blur.NORMAL)
    })
    canvas.drawRoundRect(rect, radius, radius, fillPaint(accent))
    val core = RectF(
        rect.left + rect.width() * 0.23f,
        rect.top + rect.height() * 0.33f,
        rect.right - rect.width() * 0.23f,
        rect.bottom - rect.height() * 0.33f,
    )
    val coreRadius = minOf(core.width(), core.height()) / 2f
    canvas.drawRoundRect(core, coreRadius, coreRadius,
        fillPaint(blendColor(accent, 0xFFFFFFFF.toInt(), 0.5f)))
}

private fun fitText(paint: Paint, text: String, maxWidth: Float) {
    val measured = paint.measureText(text)
    if (measured > maxWidth && measured > 0f) {
        paint.textSize *= maxWidth / measured
    }
}

private fun fillPaint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
    this.color = color
}

private fun strokePaint(color: Int, width: Float, cap: Paint.Cap = Paint.Cap.BUTT): Paint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = cap
        this.color = color
    }

private fun blendColor(from: Int, to: Int, t: Float): Int {
    fun channel(shift: Int): Int {
        val a = (from ushr shift) and 0xFF
        val b = (to ushr shift) and 0xFF
        return (a + (b - a) * t).roundToInt().coerceIn(0, 255)
    }
    return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}
