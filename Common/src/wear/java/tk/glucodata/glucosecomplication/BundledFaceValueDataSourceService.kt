package tk.glucodata.glucosecomplication

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import tk.glucodata.Applic
import tk.glucodata.GlucoseRangeColors
import tk.glucodata.Natives
import tk.glucodata.R
import tk.glucodata.SensorVisuals
import tk.glucodata.ui.util.GlucoseFormatter

/** Dedicated wide slot of the bundled WFF face. Other faces retain their usual providers. */
class BundledFaceValueDataSourceService : MultiSensorComplicationBase() {
    override val showArrows = true
    override val previewSensorCount = 1
    override val renderedSensorLimit = BUNDLED_FACE_HEADER_MAX_LANES
    override val persistentMissingFallback = true
    internal override fun photoBitmap(values: List<MultiSensorValue>, atMillis: Long): Bitmap =
        bundledFaceHaloBitmap(values, Applic.app.resources.getFont(R.font.ibm_plex_sans_var),
            Applic.app.getString(R.string.novalue), atMillis)
}

internal const val BUNDLED_FACE_HEADER_MAX_LANES = 3

internal const val BUNDLED_FACE_HALO_SIZE = 450
private const val HALO_CENTER_X = 225f
private const val HALO_CENTER_Y = 238f
private const val HALO_RING_RADIUS = 168f
private const val HALO_DISC_RADIUS = 128f
private const val HALO_ARC_START = 170f
private const val HALO_ARC_SWEEP = 260f

/**
 * Halo dial for the bundled watch face: target ring with its in-range band,
 * marker, state pill, reading, trend arrow, unit and age sit on one transparent
 * 320 px bitmap. The WFF face draws the backdrop and the twin IOB/COB rings
 * around it; keeping the dynamic gauge here lets the ring, marker and state use
 * the app's real target limits and reading instead of a painted approximation.
 */
internal fun bundledFaceHaloBitmap(
    values: List<MultiSensorValue>,
    plex: Typeface,
    missingText: String,
    nowMillis: Long? = null,
    targetLowOverride: Float? = null,
    targetHighOverride: Float? = null,
): Bitmap {
    val size = BUNDLED_FACE_HALO_SIZE
    val image = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(image)
    val cx = HALO_CENTER_X
    val cy = HALO_CENTER_Y
    val reading = values.firstOrNull()?.reading
    val isMmol = reading?.isMmol ?: ComplicationRenderer.isMmol()
    val app = Applic.app
    val locale = app?.resources?.configuration?.locales?.get(0) ?: Locale.getDefault()
    fun threshold(source: () -> Float, fallback: Float): Float =
        runCatching(source).getOrNull()?.takeIf { it.isFinite() && it > 0f } ?: fallback
    var low = targetLowOverride?.takeIf { it.isFinite() && it > 0f }
        ?: threshold(Natives::targetlow, GlucoseRangeColors.defaultLow(isMmol))
    var high = targetHighOverride?.takeIf { it.isFinite() && it > 0f }
        ?: threshold(Natives::targethigh, GlucoseRangeColors.defaultHigh(isMmol))
    if (high <= low) {
        low = GlucoseRangeColors.defaultLow(isMmol)
        high = GlucoseRangeColors.defaultHigh(isMmol)
    }
    val span = high - low
    val scaleMin = (low - span * 0.23f).coerceAtLeast(0f)
    val scaleMax = high + span * 0.65f
    val scaleSpan = (scaleMax - scaleMin).takeIf { it > 0f } ?: 1f
    fun fraction(v: Float): Float = ((v - scaleMin) / scaleSpan).coerceIn(0f, 1f)
    fun angle(v: Float): Float = HALO_ARC_START + HALO_ARC_SWEEP * fraction(v)

    val inRange = 0xFF7BE0B8.toInt()
    val highColor = 0xFFFFB774.toInt()
    val lowColor = 0xFFFF7A8A.toInt()
    val neutral = 0xFF7E9CBE.toInt()
    val value = reading?.value?.takeIf { it.isFinite() && it > 0f }
    val stateColor = when {
        reading == null -> neutral
        value == null -> neutral
        value > high -> highColor
        value < low -> lowColor
        else -> inRange
    }
    val stateText = when {
        reading == null || value == null -> missingText
        value > high -> app?.getString(R.string.high_range) ?: "High"
        value < low -> app?.getString(R.string.low_range) ?: "Low"
        else -> app?.getString(R.string.in_range) ?: "In range"
    }.uppercase(locale)

    // Inner glass disc: a slightly lifted blue centre that fades into the night
    // edge, with a hairline rim. Matches the Halo glass surface.
    val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = RadialGradient(
            cx - 28f, cy - 40f, 172f,
            intArrayOf(0xB817345A.toInt(), 0xCC071322.toInt()), null, Shader.TileMode.CLAMP,
        )
    }
    canvas.drawCircle(cx, cy, HALO_DISC_RADIUS, disc)
    val discRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        color = 0x14FFFFFF
    }
    canvas.drawCircle(cx, cy, HALO_DISC_RADIUS, discRim)
    discRim.strokeWidth = 1.4f
    discRim.color = 0xCC0A1626.toInt()
    canvas.drawCircle(cx, cy, HALO_DISC_RADIUS + 0.7f, discRim)

    // The 260 degree gauge track, open at the bottom.
    val arcBounds = RectF(cx - HALO_RING_RADIUS, cy - HALO_RING_RADIUS,
        cx + HALO_RING_RADIUS, cy + HALO_RING_RADIUS)
    val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 13f
        strokeCap = Paint.Cap.ROUND
        color = 0xFF132840.toInt()
    }
    canvas.drawArc(arcBounds, HALO_ARC_START, HALO_ARC_SWEEP, false, track)

    // In-range band: a soft bloom under the crisp mint arc, with limit ticks.
    val bandStart = angle(low)
    val bandSweep = (angle(high) - bandStart).coerceAtLeast(0f)
    val bloom = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 19f
        strokeCap = Paint.Cap.ROUND
        color = 0x4D4FD18B
    }
    canvas.drawArc(arcBounds, bandStart, bandSweep, false, bloom)
    val band = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10.5f
        strokeCap = Paint.Cap.ROUND
        shader = LinearGradient(
            cx - HALO_RING_RADIUS, cy - HALO_RING_RADIUS,
            cx + HALO_RING_RADIUS, cy + HALO_RING_RADIUS,
            intArrayOf(0xFF3BBF8C.toInt(), 0xFF7BE0B8.toInt(), 0xFF40C896.toInt()),
            null, Shader.TileMode.CLAMP,
        )
    }
    canvas.drawArc(arcBounds, bandStart, bandSweep, false, band)

    fun polar(angleDeg: Float, radius: Float): Pair<Float, Float> {
        val rad = Math.toRadians(angleDeg.toDouble())
        return (cx + radius * cos(rad).toFloat()) to (cy + radius * sin(rad).toFloat())
    }
    val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f
        strokeCap = Paint.Cap.ROUND
        color = 0x8CE8F5FF.toInt()
    }
    listOf(bandStart, bandStart + bandSweep).forEach { a ->
        val (x1, y1) = polar(a, HALO_RING_RADIUS - 10f)
        val (x2, y2) = polar(a, HALO_RING_RADIUS + 10f)
        canvas.drawLine(x1, y1, x2, y2, tick)
    }

    if (value != null) {
        val (mx, my) = polar(angle(value), HALO_RING_RADIUS)
        canvas.drawCircle(mx, my, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (stateColor and 0x00FFFFFF) or (0x3D shl 24)
        })
        canvas.drawCircle(mx, my, 10.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = stateColor })
        canvas.drawCircle(mx, my, 4.4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() })
    }

    val bold = bundledFaceTypeface(plex, 700)
    val semibold = bundledFaceTypeface(plex, 600)
    val medium = bundledFaceTypeface(plex, 500)
    val light = bundledFaceTypeface(plex, 300)
    fun drawCentered(text: String, x: Float, centerY: Float, sizePx: Float, maxWidth: Float,
                     typeface: Typeface, color: Int, spacing: Float = 0f) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = sizePx
            this.color = color
            textAlign = Paint.Align.CENTER
            letterSpacing = spacing
        }
        val measured = p.measureText(text)
        if (measured > maxWidth && maxWidth > 0f) p.textSize *= maxWidth / measured
        canvas.drawText(text, x, centerY - (p.ascent() + p.descent()) / 2f, p)
    }

    // Target limits beside the ends of the band (e.g. 3,9 and 10,0).
    val lowLabel = GlucoseFormatter.format(low, isMmol)
    val highLabel = GlucoseFormatter.format(high, isMmol)
    drawCentered(lowLabel, cx - 190f, cy - 36f, 14f, 52f, medium, 0xFFB9D1EA.toInt())
    drawCentered(highLabel, cx + 190f, cy - 36f, 14f, 52f, medium, 0xFFB9D1EA.toInt())

    // State pill at the top of the glass.
    fun drawPill(text: String, centerY: Float, bg: Int, stroke: Int, dot: Int?, textColor: Int,
                 sizePx: Float, typeface: Typeface) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = sizePx
            textAlign = Paint.Align.LEFT
        }
        val measured = p.measureText(text)
        val dotWidth = if (dot == null) 0f else 5f + 4f
        val pad = 8f
        val width = measured + dotWidth + pad * 2
        val height = 19f
        val left = cx - width / 2f
        val rect = RectF(left, centerY - height / 2f, left + width, centerY + height / 2f)
        val radius = height / 2f
        canvas.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bg
            style = Paint.Style.FILL
        })
        canvas.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stroke
            style = Paint.Style.STROKE
            strokeWidth = 1f
        })
        if (dot != null) {
            canvas.drawCircle(left + pad + 2.5f, centerY, 2.5f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dot })
        }
        p.color = textColor
        val baseline = centerY - (p.ascent() + p.descent()) / 2f
        canvas.drawText(text, left + pad + dotWidth, baseline, p)
    }
    val stateBg = when (stateColor) {
        highColor -> 0x29FFB774
        lowColor -> 0x29FF5560
        neutral -> 0x1F8FC7FF
        else -> 0x264FD18B
    }
    val stateStroke = when (stateColor) {
        highColor -> 0x66FFB774
        lowColor -> 0x66FF7A8A
        neutral -> 0x4D8FC7FF
        else -> 0x597BE0B8
    }
    val stateInk = when (stateColor) {
        highColor -> 0xFFFFD3A8.toInt()
        lowColor -> 0xFFFFBFC6.toInt()
        neutral -> 0xFFC9DCEC.toInt()
        else -> 0xFF9AF0CA.toInt()
    }
    drawPill(stateText, cy - 86f, stateBg, stateStroke, stateColor, stateInk, 12f, bold)

    if (reading == null || value == null) {
        drawCentered("—", cx, cy + 2f, 78f, 210f, light, 0xFFB0BEC5.toInt())
        return image
    }

    // Reading and trend arrow as one centred group; shrink long values so they
    // stay inside the glass instead of running into the ring.
    val rate = reading.rate.takeIf { it.isFinite() }
    val arrowSize = if (rate == null) 0f else 46f
    val gap = if (rate == null) 0f else 5f
    val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = semibold
        textSize = 88f
        color = 0xFFF2F8FF.toInt()
        textAlign = Paint.Align.LEFT
        letterSpacing = -0.02f
    }
    val maxTextWidth = 170f
    var measured = valuePaint.measureText(reading.text)
    if (measured > maxTextWidth) {
        valuePaint.textSize *= maxTextWidth / measured
        measured = valuePaint.measureText(reading.text)
    }
    val valueY = cy
    val groupWidth = measured + gap + arrowSize
    val left = cx - groupWidth / 2f
    canvas.drawText(reading.text, left, valueY - (valuePaint.ascent() + valuePaint.descent()) / 2f, valuePaint)
    if (rate != null) {
        ComplicationRenderer.drawArrow(canvas, arrowSize, arrowSize, rate, stateColor,
            left + measured + gap, valueY - arrowSize / 2f - 4f)
    }

    drawCentered(if (isMmol) "MMOL/L" else "MG/DL", cx, cy + 52f, 14f, 170f, medium,
        0xFF8CA6C4.toInt(), 0.12f)

    if (nowMillis != null) {
        val minutes = ((nowMillis - reading.timeMillis) / 60_000L).coerceAtLeast(0L)
        val age = if (minutes < 1L) {
            app?.getString(R.string.android_auto_just_now) ?: "just now"
        } else {
            app?.getString(R.string.android_auto_minutes_ago, minutes) ?: "$minutes min ago"
        }
        drawPill(age, cy + 84f, 0xFF0F2137.toInt(), 0x428FC7FF, null,
            0xFFD7E7F8.toInt(), 9.5f, medium)
    }
    return image
}

// The weighted overload exists only on API 28+. The watch app still runs
// on API 26/27, and this complication may be discovered by their pickers.
internal fun bundledFaceTypeface(plex: Typeface, weight: Int): Typeface =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Typeface.create(plex, weight, false)
    } else {
        Typeface.create(plex, if (weight >= 700) Typeface.BOLD else Typeface.NORMAL)
    }

// Use the XML viewport size: the complete timeline contains one bitmap per
// deadline, so avoid oversized parcels while keeping the native 450px face sharp.
// Fresh readings show only the value and arrow. The explicit missing state
// replaces an expired value, without relying on another provider callback.
internal fun bundledFaceHeaderBitmap(
    values: List<MultiSensorValue>,
    plex: Typeface,
    missingText: String,
    nowMillis: Long? = null,
): Bitmap {
    val width = 390
    val height = 78
    val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(image)
    val bold = bundledFaceTypeface(plex, 700)
    val light = bundledFaceTypeface(plex, 300)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    fun text(s: String, x: Float, y: Float, size: Float, maxWidth: Float, type: Typeface, color: Int) {
        paint.typeface = type
        paint.textSize = size
        paint.color = color
        val measured = paint.measureText(s)
        if (measured > maxWidth) paint.textSize *= maxWidth / measured
        val baseline = y - (paint.ascent() + paint.descent()) / 2f
        canvas.drawText(s, x, baseline, paint)
    }

    fun ageText(readingMillis: Long): String? {
        val now = nowMillis ?: return null
        val app = Applic.app ?: return null
        val minutes = ((now - readingMillis) / 60_000L).coerceAtLeast(0L)
        return if (minutes < 1L) app.getString(R.string.android_auto_just_now)
        else app.getString(R.string.android_auto_minutes_ago, minutes)
    }

    if (values.isEmpty() || values.size == 1 && values[0].reading == null) {
        text(missingText, 195f, 39f, 30f, 350f, light, 0xffb0bec5.toInt())
        return image
    }
    if (values.size == 1) {
        val reading = requireNotNull(values[0].reading)
        // Center the number and arrow as one group, not two fixed columns.
        paint.typeface = bold
        paint.textSize = 66f
        val numberWidth = paint.measureText(reading.text).coerceAtMost(270f)
        val rate = reading.rate?.takeIf { it.isFinite() }
        val arrowWidth = if (rate == null) 0f else 52.64f
        val gap = if (rate == null) 0f else 14f
        val left = (width - numberWidth - gap - arrowWidth) / 2f
        val valueY = if (nowMillis != null) 30f else 39f
        text(reading.text, left + numberWidth / 2f, valueY, 66f, 270f, bold, 0xffffffff.toInt())
        rate?.let {
            val arrowY = if (nowMillis != null) valueY - arrowWidth / 2f else (height - arrowWidth) / 2f
            ComplicationRenderer.drawArrow(canvas, arrowWidth, arrowWidth, it,
                0xffffffff.toInt(), left + numberWidth + gap, arrowY)
        }
        ageText(reading.timeMillis)?.let { label ->
            text(label, width / 2f, 64f, 16f, 220f, light, 0xffb0bec5.toInt())
        }
        return image
    }
    // Keep at most three readable lanes, in the same order as the chart.
    // The remaining selected sensors still appear in the chart; mark their
    // count instead of squeezing all values into illegible columns.
    val visible = values.take(BUNDLED_FACE_HEADER_MAX_LANES)
    val hiddenCount = values.size - visible.size
    val primaryWidth = width * if (visible.size == 2) .56f else .42f
    val peerWidth = (width - primaryWidth) / (visible.size - 1)
    visible.forEachIndexed { index, value ->
        val cell = if (index == 0) primaryWidth else peerWidth
        val x = if (index == 0) 0f else primaryWidth + peerWidth * (index - 1)
        val ink = SensorVisuals.blendArgb(0xffe3e2de.toInt(), value.colorArgb,
            if (index == 0) SensorVisuals.PRIMARY_TEXT_BLEND else SensorVisuals.PEER_TEXT_BLEND)
        val reading = value.reading
        val rate = reading?.rate?.takeIf { it.isFinite() }
        val arrow = if (rate == null) 0f else (cell * .24f).coerceAtMost(if (index == 0) 49f else 34f)
        val gap = if (rate == null) 0f else 8f
        val hasOverflow = hiddenCount > 0 && index == visible.lastIndex
        val markerWidth = if (hasOverflow) 28f else 0f
        val textWidth = cell - arrow - gap - markerWidth - 10f
        val valueText = reading?.text ?: missingText
        val font = if (reading == null) light else bold
        val size = if (reading == null) 24f else if (index == 0) 66f else 45f
        paint.typeface = font
        paint.textSize = size
        val measured = paint.measureText(valueText).coerceAtMost(textWidth)
        val left = x + (cell - markerWidth - measured - gap - arrow) / 2f
        val valueY = if (nowMillis != null && index == 0) 30f else 39f
        text(valueText, left + measured / 2f, valueY, size, textWidth, font, ink)
        rate?.let {
            val arrowY = if (nowMillis != null && index == 0) valueY - arrow / 2f else (height - arrow) / 2f
            ComplicationRenderer.drawArrow(canvas, arrow, arrow, it, ink,
                left + measured + gap, arrowY)
        }
        if (hasOverflow) {
            text("+$hiddenCount", x + cell - markerWidth / 2f, 39f, 17f,
                markerWidth - 4f, light, 0xffb0bec5.toInt())
        }
        if (nowMillis != null && index == 0 && reading != null) {
            ageText(reading.timeMillis)?.let { label ->
                text(label, x + cell / 2f, 65f, 14f, cell - 12f, light, 0xffb0bec5.toInt())
            }
        }
    }
    return image
}
