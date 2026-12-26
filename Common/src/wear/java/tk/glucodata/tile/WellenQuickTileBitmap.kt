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
 * six fixed values as glass capsules on the "Etagen" layout (two columns whose
 * row widths follow the round rim). Three switchable design variants share
 * that layout ([QuickTileVariant]): "Gliederung" with header rail, divider and
 * shelf steps; "Kompakt" close to the rim with large calm values; "Tiefe" with
 * deep shadows, strong rim and a highlighted active capsule. Insulin capsules
 * use the chrome blue, carb capsules the amber of the ring; the big value stays
 * in reading ink. All capsules fit inside the round tile with clear, separate
 * hit areas. Coordinates use the 450 px design space of the watch face, scaled
 * to the tile size.
 */
internal fun wellenQuickTileBitmap(
    widthPx: Int,
    heightPx: Int,
    headerText: String,
    values: List<QuickTileValue>,
    typeface: Typeface,
    variant: QuickTileVariant = QuickTileFrame.variant,
    activeIndex: Int = -1,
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

    // Fixed values as glass capsules of the active Etagen variant.
    val rows = QuickTileFrame.cellRows(values.size, variant)
    val rowCount = if (values.size <= 4) 2 else 3
    var slot = 0
    rows.forEachIndexed { rowIndex, rowCells ->
        if (variant == QuickTileVariant.STRUCTURE) {
            rows.getOrNull(rowIndex + 1)?.let { nextRow ->
                drawRowShelf(canvas, rowCells, nextRow, width, height, s)
            }
        }
        rowCells.forEach { cell ->
            val value = values.getOrNull(slot)
            if (value != null) {
                val bounds = RectF(
                    cell.left * width, cell.top * height,
                    cell.right * width, cell.bottom * height,
                )
                when (variant) {
                    QuickTileVariant.STRUCTURE ->
                        drawStructureCell(canvas, bounds, s, value, rowCount, bold, semibold)
                    QuickTileVariant.COMPACT ->
                        drawCompactCell(canvas, bounds, s, value, rowCount, bold, semibold)
                    QuickTileVariant.DEPTH ->
                        drawDepthCell(canvas, bounds, s, value, rowCount, bold, semibold, slot == activeIndex)
                }
                slot++
            }
        }
    }

    return image
}

// Dark glass step under a row of capsules, with a bright front edge.
private fun drawRowShelf(
    canvas: Canvas,
    row: List<QuickTileFrame.Cell>,
    nextRow: List<QuickTileFrame.Cell>,
    width: Int,
    height: Int,
    s: Float,
) {
    val left = row.minOf { it.left } * width
    val right = row.maxOf { it.right } * width
    val bottom = row.maxOf { it.bottom } * height
    val nextTop = nextRow.minOf { it.top } * height
    val gap = nextTop - bottom
    if (gap <= 4f * s) return
    val shelfHeight = gap * 0.58f
    val shelfTop = bottom + gap * 0.16f
    val inset = 12f * s
    val rect = RectF(left + inset, shelfTop, right - inset, shelfTop + shelfHeight)
    val radius = shelfHeight / 2f
    canvas.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            intArrayOf(0xE00E2238.toInt(), 0xF503060C.toInt()),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
    })
    canvas.drawRoundRect(rect, radius, radius,
        strokePaint(WellenDesign.CHROME, 0.9f * s).apply { alpha = 86 })
    canvas.drawLine(
        rect.left + radius, rect.top + 1.1f * s,
        rect.right - radius, rect.top + 1.1f * s,
        strokePaint(WellenDesign.GLASS_EDGE, 1.15f * s, Paint.Cap.ROUND).apply { alpha = 130 },
    )
}

// Variant A "Gliederung": header rail with marker and name, engraved divider,
// big number with smaller accent unit, and a shelf step between rows.
private fun drawStructureCell(
    canvas: Canvas,
    bounds: RectF,
    s: Float,
    value: QuickTileValue,
    rows: Int,
    bold: Typeface,
    semibold: Typeface,
) {
    val accent = if (value.isInsulin) WellenDesign.CHROME else WellenDesign.HIGH
    val corner = 22f * s
    drawGlassRect(canvas, bounds, corner, s, accent)

    val h = bounds.height()
    val pad = 13f * s
    val bandHeight = (h * 0.38f).coerceIn(32f * s, 46f * s)
    val bandBottom = bounds.top + bandHeight

    // Dark header rail behind marker and name, clipped to the capsule shape.
    canvas.save()
    val clip = Path().apply { addRoundRect(bounds, corner, corner, Path.Direction.CW) }
    canvas.clipPath(clip)
    canvas.drawRect(bounds.left, bounds.top, bounds.right, bandBottom, fillPaint(0x9906121F.toInt()))
    canvas.restore()

    // Engraved divider: bright hairline with a dark shadow underneath.
    canvas.drawLine(
        bounds.left + 13f * s, bandBottom,
        bounds.right - 13f * s, bandBottom,
        strokePaint(WellenDesign.GLASS_EDGE, 1f * s).apply { alpha = 72 },
    )
    canvas.drawLine(
        bounds.left + 13f * s, bandBottom + 1.4f * s,
        bounds.right - 13f * s, bandBottom + 1.4f * s,
        strokePaint(0xFF03060C.toInt(), 1.2f * s).apply { alpha = 130 },
    )

    // Header rail: vertical Reiter tab and the name beside it.
    val railY = bounds.top + bandHeight / 2f
    val markerWidth = 5.5f * s
    val markerHeight = minOf(bandHeight * 0.46f, 22f * s)
    val marker = RectF(
        bounds.left + pad, railY - markerHeight / 2f,
        bounds.left + pad + markerWidth, railY + markerHeight / 2f,
    )
    drawMarkerCapsule(canvas, marker, s, accent)
    val labelLeft = bounds.left + pad + markerWidth + 8f * s
    val labelMax = (bounds.right - pad - labelLeft).coerceAtLeast(1f)
    val labelBase = if (rows <= 2) 19f else 16.5f
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = bold
        color = accent
        textSize = labelBase * s
        letterSpacing = 0.45f / labelBase
        textAlign = Paint.Align.LEFT
    }
    val label = value.label.uppercase(Locale.getDefault())
    fitText(labelPaint, label, labelMax)
    canvas.drawText(
        label, labelLeft,
        railY - (labelPaint.ascent() + labelPaint.descent()) / 2f, labelPaint,
    )

    // Value zone: big number in reading ink, smaller unit in the accent colour.
    val maxText = (bounds.width() - pad * 2f).coerceAtLeast(1f)
    val text = QuickAddTileConfig.formatValue(value)
    val cut = text.lastIndexOf(' ')
    val number = if (cut > 0) text.substring(0, cut) else text
    val unit = if (cut > 0) text.substring(cut + 1) else ""
    val numberBase = if (rows <= 2) 58f else 42f
    val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = semibold
        color = WellenDesign.INK
        textSize = numberBase * s
        textScaleX = 0.90f
        textAlign = Paint.Align.LEFT
    }
    val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = semibold
        color = accent
        textSize = numberBase * 0.52f * s
        textScaleX = 0.90f
        textAlign = Paint.Align.LEFT
    }
    val unitGap = 5f * s
    val total = numberPaint.measureText(number) +
        if (unit.isNotEmpty()) unitGap + unitPaint.measureText(unit) else 0f
    if (total > maxText && total > 0f) {
        val fit = maxText / total
        numberPaint.textSize *= fit
        unitPaint.textSize *= fit
    }
    val valueCenterY = bounds.top + bandHeight + (h - bandHeight) * 0.52f
    val baseline = valueCenterY - (numberPaint.ascent() + numberPaint.descent()) / 2f
    canvas.drawText(number, bounds.left + pad, baseline, numberPaint)
    if (unit.isNotEmpty()) {
        val unitX = bounds.left + pad + numberPaint.measureText(number) + unitGap
        canvas.drawText(unit, unitX, baseline, unitPaint)
    }
}

// Variant B "Kompakt": bigger capsules close to the rim, flat quiet glass,
// accent marker with a muted name rail and one oversized reading value.
private fun drawCompactCell(
    canvas: Canvas,
    bounds: RectF,
    s: Float,
    value: QuickTileValue,
    rows: Int,
    bold: Typeface,
    semibold: Typeface,
) {
    val accent = if (value.isInsulin) WellenDesign.CHROME else WellenDesign.HIGH
    val corner = 22f * s

    // Calm glass: plain gradient and a fine rim, no glow and no highlight line.
    canvas.drawRoundRect(bounds, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            bounds.left, bounds.top, bounds.left, bounds.bottom,
            intArrayOf(
                (WellenDesign.GLASS_TOP and 0x00FFFFFF) or (0xB0 shl 24),
                (WellenDesign.GLASS_BOTTOM and 0x00FFFFFF) or (0xC8 shl 24),
            ),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
    })
    canvas.drawRoundRect(bounds, corner, corner,
        strokePaint(WellenDesign.CHROME, 1f * s).apply { alpha = 52 })

    val pad = 8f * s
    val railY = bounds.top + pad + 8f * s
    val capWidth = 22f * s
    val capHeight = 5.5f * s
    val marker = RectF(
        bounds.left + pad, railY - capHeight / 2f,
        bounds.left + pad + capWidth, railY + capHeight / 2f,
    )
    drawMarkerCapsule(canvas, marker, s, accent, glowAlpha = 0, blur = 0f)

    val labelLeft = bounds.left + pad + capWidth + 6f * s
    val labelMax = (bounds.right - pad - labelLeft).coerceAtLeast(1f)
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = bold
        color = WellenDesign.DIM
        textSize = 15.5f * s
        letterSpacing = 0.03f
        textAlign = Paint.Align.LEFT
    }
    val label = value.label.uppercase(Locale.getDefault())
    fitText(labelPaint, label, labelMax)
    canvas.drawText(
        label, labelLeft,
        railY - (labelPaint.ascent() + labelPaint.descent()) / 2f, labelPaint,
    )

    val maxText = (bounds.width() - pad * 2f).coerceAtLeast(1f)
    val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = semibold
        color = WellenDesign.INK
        textSize = (if (rows <= 2) 64f else 46f) * s
        textScaleX = 0.90f
        textAlign = Paint.Align.LEFT
    }
    val text = QuickAddTileConfig.formatValue(value)
    fitText(valuePaint, text, maxText)
    val valueCenterY = bounds.top + bounds.height() * 0.64f
    canvas.drawText(
        text, bounds.left + pad,
        valueCenterY - (valuePaint.ascent() + valuePaint.descent()) / 2f, valuePaint,
    )
}

// Variant C "Tiefe": deeper glass, strong accent rim, drop shadow, bold value
// with a shadow, and an active capsule with halo and bright rim.
private fun drawDepthCell(
    canvas: Canvas,
    bounds: RectF,
    s: Float,
    value: QuickTileValue,
    rows: Int,
    bold: Typeface,
    semibold: Typeface,
    active: Boolean,
) {
    val accent = if (value.isInsulin) WellenDesign.CHROME else WellenDesign.HIGH
    val corner = 24f * s

    // Active capsule: soft outer halo.
    if (active) {
        val halo = RectF(
            bounds.left - 2f * s, bounds.top - 2f * s,
            bounds.right + 2f * s, bounds.bottom + 2f * s,
        )
        canvas.drawRoundRect(halo, corner + 2f * s, corner + 2f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f * s
            color = accent
            alpha = 150
            maskFilter = BlurMaskFilter(8f * s, BlurMaskFilter.Blur.NORMAL)
        })
    }

    // Deep shadow below the capsule.
    val shadowOffset = (if (active) 7f else 5f) * s
    val shadow = RectF(
        bounds.left + 1.5f * s, bounds.top + shadowOffset,
        bounds.right - 1.5f * s, bounds.bottom + shadowOffset,
    )
    canvas.drawRoundRect(shadow, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF03060C.toInt()
        alpha = if (active) 235 else 205
        maskFilter = BlurMaskFilter((if (active) 9f else 7f) * s, BlurMaskFilter.Blur.NORMAL)
    })

    // Darker, higher-contrast glass body and stronger accent glow.
    val topColor = blendColor(WellenDesign.GLASS_TOP, WellenDesign.CHROME, if (active) 0.42f else 0.24f)
    val bottomColor = blendColor(WellenDesign.GLASS_BOTTOM, WellenDesign.FIELD_DEEP, 0.55f)
    val topAlpha = if (active) 0xF0 else 0xE0
    val bottomAlpha = if (active) 0xF8 else 0xF0
    canvas.drawRoundRect(bounds, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            bounds.left, bounds.top, bounds.left, bounds.bottom,
            intArrayOf(
                (topColor and 0x00FFFFFF) or (topAlpha shl 24),
                (bottomColor and 0x00FFFFFF) or (bottomAlpha shl 24),
            ),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
    })
    canvas.drawRoundRect(bounds, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            bounds.right - bounds.width() * 0.22f, bounds.top + bounds.height() * 0.18f,
            maxOf(bounds.width(), bounds.height()) * 0.9f,
            intArrayOf(
                (accent and 0x00FFFFFF) or ((if (active) 0x70 else 0x50) shl 24),
                0x00000000,
            ),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
    })
    if (active) {
        canvas.drawRoundRect(bounds, corner, corner,
            fillPaint((accent and 0x00FFFFFF) or (0x26 shl 24)))
    }

    // Strong rim and crisp specular line.
    canvas.drawRoundRect(bounds, corner, corner,
        strokePaint(accent, (if (active) 2.4f else 1.7f) * s).apply {
            alpha = if (active) 230 else 120
        })
    val inset = minOf(16f * s, bounds.width() * 0.2f)
    canvas.drawLine(
        bounds.left + inset, bounds.top + 2.1f * s,
        bounds.right - inset, bounds.top + 2.1f * s,
        strokePaint(WellenDesign.GLASS_EDGE, 1.3f * s, Paint.Cap.ROUND).apply {
            alpha = if (active) 140 else 90
        },
    )

    val pad = 12f * s
    val capWidth = 30f * s
    val capHeight = 6.5f * s
    val capsule = RectF(
        bounds.left + pad, bounds.top + pad,
        bounds.left + pad + capWidth, bounds.top + pad + capHeight,
    )
    drawMarkerCapsule(
        canvas, capsule, s, accent,
        glowAlpha = if (active) 210 else 150,
        blur = if (active) 6f else 4.5f,
    )

    val maxText = (bounds.width() - pad * 2f).coerceAtLeast(1f)
    val labelBase = if (rows <= 2) 19f else 17f
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = bold
        color = if (active) WellenDesign.INK else accent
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
        typeface = bold
        color = WellenDesign.INK
        textSize = (if (rows <= 2) 58f else 42f) * s
        textScaleX = 0.90f
        textAlign = Paint.Align.LEFT
    }
    val text = QuickAddTileConfig.formatValue(value)
    fitText(valuePaint, text, maxText)
    val valueCenterY = bounds.top + bounds.height() * (if (rows <= 2) 0.67f else 0.69f)
    val baseline = valueCenterY - (valuePaint.ascent() + valuePaint.descent()) / 2f
    val shadowPaint = Paint(valuePaint).apply {
        color = 0xFF02060C.toInt()
        alpha = 190
        maskFilter = BlurMaskFilter(2.6f * s, BlurMaskFilter.Blur.NORMAL)
    }
    canvas.drawText(text, bounds.left + pad, baseline + 2f * s, shadowPaint)
    canvas.drawText(text, bounds.left + pad, baseline, valuePaint)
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

// Reiter marker capsule: optional soft glow, accent capsule and bright core.
private fun drawMarkerCapsule(
    canvas: Canvas,
    rect: RectF,
    s: Float,
    accent: Int,
    glowAlpha: Int = 110,
    blur: Float = 3.4f,
) {
    val radius = minOf(rect.width(), rect.height()) / 2f
    if (glowAlpha > 0 && blur > 0f) {
        canvas.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            alpha = glowAlpha
            maskFilter = BlurMaskFilter(blur * s, BlurMaskFilter.Blur.NORMAL)
        })
    }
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
