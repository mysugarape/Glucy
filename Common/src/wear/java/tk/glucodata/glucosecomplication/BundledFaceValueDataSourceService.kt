package tk.glucodata.glucosecomplication

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Build
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import tk.glucodata.Applic
import tk.glucodata.GlucosePoint
import tk.glucodata.GlucoseRangeColors
import tk.glucodata.Natives
import tk.glucodata.NotificationHistorySource
import tk.glucodata.R
import tk.glucodata.SensorVisuals
import tk.glucodata.ui.util.GlucoseFormatter

/** Dedicated wide slot of the bundled WFF face. Other faces retain their usual providers. */
class BundledFaceValueDataSourceService : MultiSensorComplicationBase() {
    override val showArrows = true
    override val previewSensorCount = 1
    override val renderedSensorLimit = BUNDLED_FACE_HEADER_MAX_LANES
    override val persistentMissingFallback = true

    internal override fun photoBitmap(values: List<MultiSensorValue>, atMillis: Long): Bitmap {
        val app = Applic.app
        val reading = values.firstOrNull()?.reading
        val isMmol = reading?.isMmol ?: ComplicationRenderer.isMmol()
        val targets = bundledFaceTargets(isMmol, null, null)
        return bundledFaceWellenBitmap(values, app.resources.getFont(R.font.ibm_plex_sans_var),
            app.getString(R.string.novalue), atMillis,
            timeInRangePercent = BundledFaceTimeInRange.percent(
                reading?.sensorId, isMmol, targets.low, targets.high, atMillis,
            ),
            eventLabel = app.getString(R.string.watchface_event_label),
            stepsLabel = app.getString(R.string.watchface_steps_label),
            batteryPercent = bundledFaceBatteryPercent(app))
    }
}

internal const val BUNDLED_FACE_HEADER_MAX_LANES = 3

internal const val BUNDLED_FACE_DIAL_SIZE = 450
private const val WELLEN_CENTER_X = 225f
private const val WELLEN_CENTER_Y = 212f
private const val WELLEN_RING_RADIUS = 180f
private const val WELLEN_ARC_START = 152f
private const val WELLEN_ARC_SWEEP = 236f

/** The Reiter marker: a short glowing capsule that sits on the ring band. */
private const val WELLEN_MARKER_HALF_SWEEP = 3.8f
private const val WELLEN_MARKER_GLOW_WIDTH = 31f
private const val WELLEN_MARKER_CAPSULE_WIDTH = 24f
private const val WELLEN_MARKER_CORE_WIDTH = 12.5f

internal const val BUNDLED_FACE_TIR_WINDOW_MS = 24L * 60L * 60L * 1000L

internal data class BundledFaceTargets(val low: Float, val high: Float)

internal fun bundledFaceTargets(
    isMmol: Boolean,
    lowOverride: Float?,
    highOverride: Float?,
): BundledFaceTargets {
    fun threshold(source: () -> Float, fallback: Float): Float =
        runCatching(source).getOrNull()?.takeIf { it.isFinite() && it > 0f } ?: fallback
    var low = lowOverride?.takeIf { it.isFinite() && it > 0f }
        ?: threshold(Natives::targetlow, GlucoseRangeColors.defaultLow(isMmol))
    var high = highOverride?.takeIf { it.isFinite() && it > 0f }
        ?: threshold(Natives::targethigh, GlucoseRangeColors.defaultHigh(isMmol))
    if (high <= low) {
        low = GlucoseRangeColors.defaultLow(isMmol)
        high = GlucoseRangeColors.defaultHigh(isMmol)
    }
    return BundledFaceTargets(low, high)
}

/** Share of measured values inside the current target limits, or null without data. */
internal fun bundledFaceTimeInRange(points: List<GlucosePoint>, low: Float, high: Float): Int? {
    val values = points.filter { it.value.isFinite() && it.value > 0f }
    if (values.isEmpty()) return null
    val inRange = values.count { it.value in low..high }
    return (inRange * 100f / values.size).roundToInt()
}

/** Reads the last 24 h at most once per five minutes; the dial rebuilds every minute for age. */
private object BundledFaceTimeInRange {
    private const val REFRESH_MS = 5L * 60_000L

    private data class Cached(
        val sensor: String?,
        val isMmol: Boolean,
        val low: Float,
        val high: Float,
        val atMillis: Long,
        val percent: Int?,
    )

    private var cached: Cached? = null

    @Synchronized
    fun percent(sensor: String?, isMmol: Boolean, low: Float, high: Float, atMillis: Long): Int? {
        val hit = cached
        if (hit != null && hit.sensor == sensor && hit.isMmol == isMmol && hit.low == low &&
            hit.high == high && atMillis >= hit.atMillis && atMillis - hit.atMillis < REFRESH_MS
        ) {
            return hit.percent
        }
        val percent = runCatching {
            val from = atMillis - BUNDLED_FACE_TIR_WINDOW_MS
            val points = NotificationHistorySource.getDisplayHistory(from, isMmol, sensor)
                .filter { it.timestamp in from..atMillis }
            bundledFaceTimeInRange(points, low, high)
        }.getOrNull()
        cached = Cached(sensor, isMmol, low, high, atMillis, percent)
        return percent
    }
}

/** Battery level for the battery icon in the left glass disc; the slot supplies the text. */
internal fun bundledFaceBatteryPercent(context: Context): Int? {
    val manager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        ?.takeIf { it in 0..100 }?.let { return it }
    return runCatching {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level >= 0 && scale > 0) (level * 100f / scale).roundToInt() else null
    }.getOrNull()
}

private data class WellenPalette(
    val glow: Int,
    val capsule: Int,
    val core: Int,
    val arrow: Int,
    val pillFill: Int,
    val pillStroke: Int,
    val pillDot: Int,
    val pillInk: Int,
)

/** Marker, arrow and state pill take the colour of the value's place on the ring. */
private object WellenPalettes {
    val rose = WellenPalette(
        glow = 0xFFFF7A8A.toInt(), capsule = 0xFFFF8C9B.toInt(), core = 0xFFFFB2BC.toInt(),
        arrow = 0xFFFF9BA8.toInt(),
        pillFill = 0x26FF7A8A, pillStroke = 0x80FF8E9C.toInt(),
        pillDot = 0xFFFF8E9C.toInt(), pillInk = 0xFFFFC4CC.toInt(),
    )
    val mint = WellenPalette(
        glow = 0xFF4FD18B.toInt(), capsule = 0xFF7BE0B8.toInt(), core = 0xFFAEF7D6.toInt(),
        arrow = 0xFF7BE0B8.toInt(),
        pillFill = 0x294FD18B, pillStroke = 0x737BE0B8,
        pillDot = 0xFF7BE0B8.toInt(), pillInk = 0xFF9AF0CA.toInt(),
    )
    val amber = WellenPalette(
        glow = 0xFFFFBE80.toInt(), capsule = 0xFFFFC489.toInt(), core = 0xFFFFF4E6.toInt(),
        arrow = 0xFFFFC98F.toInt(),
        pillFill = 0x26FFB774, pillStroke = 0x7AFFB774,
        pillDot = 0xFFFFB774.toInt(), pillInk = 0xFFFFD3A8.toInt(),
    )
    val neutral = WellenPalette(
        glow = 0xFF8FC7FF.toInt(), capsule = 0xFF8FC7FF.toInt(), core = 0xFFC9DCEC.toInt(),
        arrow = 0xFF8FC7FF.toInt(),
        pillFill = 0x1F8FC7FF, pillStroke = 0x668FC7FF,
        pillDot = 0xFF8FC7FF.toInt(), pillInk = 0xFFC9DCEC.toInt(),
    )
}

/**
 * Faceted spectrum ring from the Wellen Amber design. Positions are fractions
 * of the target span around the low and high limits; the preview values
 * (3,9 / 10,0 mmol/L) map to the same colours.
 */
private val WELLEN_RING_STOPS = listOf(
    -0.230f to 0xFFDD586F.toInt(),
    -0.180f to 0xFFFF7A8A.toInt(),
    -0.115f to 0xFFFF7A8A.toInt(),
    -0.057f to 0xFFFF9D8F.toInt(),
    0.000f to 0xFFF7C3A4.toInt(),
    0.057f to 0xFFBFE3B2.toInt(),
    0.115f to 0xFF7BE0B8.toInt(),
    0.484f to 0xFF8CEAC4.toInt(),
    0.869f to 0xFF7BE0B8.toInt(),
    0.943f to 0xFFAAE4B8.toInt(),
    1.008f to 0xFFEAD9A4.toInt(),
    1.074f to 0xFFFFCB92.toInt(),
    1.139f to 0xFFFFB774.toInt(),
    1.311f to 0xFFFFBE82.toInt(),
    1.385f to 0xFFF9A760.toInt(),
    1.475f to 0xFFFF987F.toInt(),
    1.549f to 0xFFFF8589.toInt(),
    1.615f to 0xFFFF7A8A.toInt(),
    1.650f to 0xFFE0576D.toInt(),
)

/**
 * Wellen Amber dial for the bundled watch face: wave backdrop with dot raster,
 * faceted ring with one continuous spectrum sweep gradient (rose, mint, sage,
 * gold, amber, rose red), Reiter marker, state pill, reading, trend arrow,
 * unit, age pill, glass battery and weather discs and the glass tile (Fuge).
 * The WFF face draws the clock, date, IOB/COB values, weather temperature,
 * next event, steps and battery text on top. Keeping the gauge here lets ring,
 * marker and state use the app's real target limits and reading.
 */
internal fun bundledFaceWellenBitmap(
    values: List<MultiSensorValue>,
    plex: Typeface,
    missingText: String,
    nowMillis: Long? = null,
    targetLowOverride: Float? = null,
    targetHighOverride: Float? = null,
    timeInRangePercent: Int? = null,
    eventLabel: String = "Event",
    stepsLabel: String = "Steps",
    batteryPercent: Int? = null,
): Bitmap {
    val size = BUNDLED_FACE_DIAL_SIZE
    val image = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(image)
    val cx = WELLEN_CENTER_X
    val cy = WELLEN_CENTER_Y
    val reading = values.firstOrNull()?.reading
    val isMmol = reading?.isMmol ?: ComplicationRenderer.isMmol()
    val app = Applic.app
    val locale = app?.resources?.configuration?.locales?.get(0) ?: Locale.getDefault()
    val targets = bundledFaceTargets(isMmol, targetLowOverride, targetHighOverride)
    val low = targets.low
    val high = targets.high
    val span = high - low
    val scaleMin = (low - span * 0.23f).coerceAtLeast(0f)
    val scaleMax = high + span * 0.65f
    val scaleSpan = (scaleMax - scaleMin).takeIf { it > 0f } ?: 1f
    fun fraction(v: Float): Float = ((v - scaleMin) / scaleSpan).coerceIn(0f, 1f)
    fun angle(v: Float): Float = WELLEN_ARC_START + WELLEN_ARC_SWEEP * fraction(v)
    fun polar(a: Float, radius: Float): Pair<Float, Float> {
        val rad = Math.toRadians(a.toDouble())
        return (cx + radius * cos(rad).toFloat()) to (cy + radius * sin(rad).toFloat())
    }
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

    val value = reading?.value?.takeIf { it.isFinite() && it > 0f }

    // Night-blue field, halo and core glow from the Wellen backdrop.
    canvas.drawCircle(225f, 225f, 225f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(153f, 90f, 430f,
            intArrayOf(0xFF1A385C.toInt(), 0xFF0B1B30.toInt(), 0xFF03060C.toInt()),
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
    canvas.drawCircle(cx, cy, 204f, strokePaint(0xFF8FC7FF.toInt(), 1f).apply { alpha = 14 })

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
            if (x >= 0f && x <= size && y >= 0f && y <= size) canvas.drawCircle(x, y, 0.95f, dotPaint)
        }
    }

    // Faceted ring: dark channel, spectrum sweep gradient with soft glow, hairlines.
    val arcBounds = RectF(cx - WELLEN_RING_RADIUS, cy - WELLEN_RING_RADIUS,
        cx + WELLEN_RING_RADIUS, cy + WELLEN_RING_RADIUS)
    canvas.drawArc(arcBounds, WELLEN_ARC_START, WELLEN_ARC_SWEEP, false,
        strokePaint(0xFF081525.toInt(), 27f, Paint.Cap.ROUND).apply { alpha = 235 })

    val sweepColors = ArrayList<Int>()
    val sweepPositions = ArrayList<Float>()
    sweepColors += WELLEN_RING_STOPS.first().second
    sweepPositions += 0f
    for ((k, color) in WELLEN_RING_STOPS) {
        val position = ((k + 0.23f) / 1.88f).coerceIn(0f, 1f) * (WELLEN_ARC_SWEEP / 360f)
        if (sweepPositions.last() == position) {
            sweepColors[sweepColors.lastIndex] = color
        } else {
            sweepColors += color
            sweepPositions += position
        }
    }
    sweepColors += WELLEN_RING_STOPS.last().second
    sweepPositions += 1f
    canvas.save()
    canvas.rotate(WELLEN_ARC_START, cx, cy)
    val sweep = SweepGradient(cx, cy, sweepColors.toIntArray(), sweepPositions.toFloatArray())
    canvas.drawArc(arcBounds, 0f, WELLEN_ARC_SWEEP, false,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 24f
            strokeCap = Paint.Cap.ROUND
            shader = sweep
            alpha = 87
            maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL)
        })
    canvas.drawArc(arcBounds, 0f, WELLEN_ARC_SWEEP, false,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 17f
            strokeCap = Paint.Cap.ROUND
            shader = sweep
        })
    canvas.restore()

    fun hairlineArc(radius: Float, color: Int, width: Float, alpha: Int) {
        canvas.drawArc(RectF(cx - radius, cy - radius, cx + radius, cy + radius),
            WELLEN_ARC_START, WELLEN_ARC_SWEEP, false,
            strokePaint(color, width, Paint.Cap.ROUND).apply { this.alpha = alpha })
    }
    hairlineArc(188.1f, 0xFF9FCBF2.toInt(), 1.1f, 77)
    hairlineArc(171.9f, 0xFF8FC7FF.toInt(), 1.1f, 36)

    // Scale ticks, major every 30 degrees; the 240 degree tick is omitted as in the design.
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
        val (x1, y1) = polar(angle(limit), 171.8f)
        val (x2, y2) = polar(angle(limit), 189.8f)
        canvas.drawLine(x1, y1, x2, y2, targetTick)
    }

    // Marker, arrow and pill colour follows the value's place on the ring.
    val topRoseStart = high + span * 0.475f
    val palette = when {
        reading == null || value == null -> WellenPalettes.neutral
        value < low -> WellenPalettes.rose
        value <= high -> WellenPalettes.mint
        value >= topRoseStart -> WellenPalettes.rose
        else -> WellenPalettes.amber
    }
    val stateText = when {
        reading == null || value == null -> missingText
        value > high -> app?.getString(R.string.high_range) ?: "High"
        value < low -> app?.getString(R.string.low_range) ?: "Low"
        else -> app?.getString(R.string.in_range) ?: "In range"
    }.uppercase(locale)

    // Reiter marker: glowing capsule with rim and bright core on the ring band.
    if (value != null) {
        val markerAngle = angle(value)
        val markerStart = markerAngle - WELLEN_MARKER_HALF_SWEEP
        val markerSweep = WELLEN_MARKER_HALF_SWEEP * 2f
        canvas.drawArc(arcBounds, markerStart, markerSweep, false,
            strokePaint(palette.glow, WELLEN_MARKER_GLOW_WIDTH, Paint.Cap.ROUND).apply {
                alpha = 107
                maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL)
            })
        canvas.drawArc(arcBounds, markerStart, markerSweep, false,
            strokePaint(palette.capsule, WELLEN_MARKER_CAPSULE_WIDTH, Paint.Cap.ROUND))
        canvas.drawArc(arcBounds, markerStart, markerSweep, false,
            strokePaint(palette.core, WELLEN_MARKER_CORE_WIDTH, Paint.Cap.ROUND))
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
    }, strokePaint(0xFF8FC7FF.toInt(), 1.4f).apply { alpha = 23 })
    canvas.drawPath(Path().apply {
        moveTo(132f, 86f)
        cubicTo(162f, 100f, 190f, 101f, 225f, 88f)
        cubicTo(260f, 75f, 288f, 76f, 318f, 90f)
    }, strokePaint(0xFF8FC7FF.toInt(), 1.4f).apply { alpha = 18 })

    val bold = bundledFaceTypeface(plex, 700)
    val semibold = bundledFaceTypeface(plex, 600)
    val medium = bundledFaceTypeface(plex, 500)
    val light = bundledFaceTypeface(plex, 300)

    fun textPaint(typeface: Typeface, sizePx: Float, color: Int, spacingEm: Float = 0f): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = sizePx
            this.color = color
            letterSpacing = spacingEm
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
    if (reading == null || value == null) {
        val dash = textPaint(light, 96f, 0xFFB0BEC5.toInt())
        dash.textAlign = Paint.Align.CENTER
        canvas.drawText("—", valueCenterX,
            valueCenterY - (dash.ascent() + dash.descent()) / 2f, dash)
    } else {
        val number = textPaint(semibold, 114f, 0xFFF2F8FF.toInt(), -0.021f)
        number.textAlign = Paint.Align.CENTER
        val measured = number.measureText(reading.text)
        if (measured > 168f) number.textSize *= 168f / measured
        canvas.drawText(reading.text, valueCenterX,
            valueCenterY - (number.ascent() + number.descent()) / 2f, number)
        val rate = reading.rate.takeIf { it.isFinite() }
        if (rate != null) {
            ComplicationRenderer.drawArrow(canvas, 48f, 48f, rate, palette.arrow, 281f, 152.6f)
        }
    }
    fun drawCentered(text: String, x: Float, centerY: Float, sizePx: Float, maxWidth: Float,
                     typeface: Typeface, color: Int, spacingEm: Float = 0f) {
        val p = textPaint(typeface, sizePx, color, spacingEm)
        p.textAlign = Paint.Align.CENTER
        val measured = p.measureText(text)
        if (maxWidth > 0f && measured > maxWidth) p.textSize *= maxWidth / measured
        canvas.drawText(text, x, centerY - (p.ascent() + p.descent()) / 2f, p)
    }

    // Target limit labels beside the ring.
    drawCentered(GlucoseFormatter.format(low, isMmol), 74f, 237.6f, 12.5f, 54f, semibold,
        0xFFC3D8EC.toInt())
    drawCentered(GlucoseFormatter.format(high, isMmol), 331f, 87.6f, 12.5f, 54f, semibold,
        0xFFC3D8EC.toInt())

    // Glass discs: battery on the left, weather on the right.
    fun drawDisc(centerX: Float, centerY: Float) {
        canvas.drawCircle(centerX, centerY, 27f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(centerX - 6.48f, centerY - 12.96f, 44.28f,
                intArrayOf(0x94356897.toInt(), 0x8C12293F.toInt(), 0xCC07121F.toInt()),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        })
        canvas.drawCircle(centerX, centerY, 27f,
            strokePaint(0xFF8FC7FF.toInt(), 1f).apply { alpha = 66 })
        canvas.drawArc(RectF(centerX - 27f, centerY - 27f, centerX + 27f, centerY + 27f),
            216f, 86f, false,
            strokePaint(0xFFDFF1FF.toInt(), 1.1f, Paint.Cap.ROUND).apply { alpha = 61 })
    }
    drawDisc(97f, 186f)
    drawDisc(357f, 186f)

    // Battery icon with a fill level from the watch battery.
    val batteryStroke = 0xFFC3D6EA.toInt()
    canvas.drawRoundRect(RectF(94f, 164.78f, 100f, 168.38f), 1.32f, 1.32f,
        fillPaint(batteryStroke))
    val batteryBody = RectF(90.4f, 167.6f, 103.6f, 190.4f)
    canvas.drawRoundRect(batteryBody, 3.6f, 3.6f, fillPaint(0x8C0B1828.toInt()))
    canvas.drawRoundRect(batteryBody, 3.6f, 3.6f, strokePaint(batteryStroke, 2.2f))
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

    // Weather icon: sun behind a cloud (scaled 24 px icon).
    val iconStroke = strokePaint(batteryStroke, 2.1f, Paint.Cap.ROUND).apply {
        strokeJoin = Paint.Join.ROUND
    }
    val cloud = Path().apply {
        moveTo(18f, 10f)
        lineTo(16.74f, 10f)
        arcTo(RectF(0.994f, 4f, 16.994f, 20f), -14.5f, -255.6f, false)
        lineTo(18f, 20f)
        arcTo(RectF(13f, 10f, 23f, 20f), 90f, -180f, false)
        close()
    }
    cloud.transform(Matrix().apply {
        setScale(1.02f, 1.02f)
        postTranslate(343.56f, 169.22f)
    })
    canvas.drawPath(cloud, iconStroke)
    val sunStroke = strokePaint(batteryStroke, 2.2f, Paint.Cap.ROUND)
    canvas.drawCircle(363.60f, 173.00f, 2.76f, sunStroke)
    canvas.drawLine(362.06f, 168.77f, 361.38f, 166.91f, sunStroke)
    canvas.drawLine(365.98f, 169.18f, 367.03f, 167.50f, sunStroke)
    canvas.drawLine(368.08f, 172.53f, 370.04f, 172.32f, sunStroke)

    // Unit and age pill.
    drawCentered(if (isMmol) "MMOL/L" else "MG/DL", cx, 255.3f, 13.5f, 170f, medium,
        0xFF8CA6C4.toInt(), 1.6f / 13.5f)
    if (nowMillis != null && reading != null) {
        val minutes = ((nowMillis - reading.timeMillis) / 60_000L).coerceAtLeast(0L)
        val age = if (minutes < 1L) {
            app?.getString(R.string.android_auto_just_now) ?: "just now"
        } else {
            app?.getString(R.string.android_auto_minutes_ago, minutes) ?: "$minutes min ago"
        }
        val agePaint = textPaint(medium, 13f, 0xFFD7E7F8.toInt())
        agePaint.textAlign = Paint.Align.CENTER
        val ageWidth = maxOf(80f, agePaint.measureText(age) + 36f)
        val ageLeft = cx - ageWidth / 2f
        val ageCenterY = 283f
        val ageRect = RectF(ageLeft, ageCenterY - 12f, ageLeft + ageWidth, ageCenterY + 12f)
        canvas.drawRoundRect(ageRect, 12f, 12f, fillPaint(0xFF0F2137.toInt()))
        canvas.drawRoundRect(ageRect, 12f, 12f,
            strokePaint(0xFF8FC7FF.toInt(), 1f).apply { alpha = 77 })
        canvas.drawText(age, cx, ageCenterY - (agePaint.ascent() + agePaint.descent()) / 2f, agePaint)
    }

    // Fuge auf Glas: glass tile with clock, date, range line, event and steps.
    val tileRect = RectF(86f, 310f, 364f, 407f)
    canvas.drawRoundRect(tileRect, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 310f, 0f, 407f,
            intArrayOf(0x92143253.toInt(), 0xAB081727.toInt()), null, Shader.TileMode.CLAMP)
    })
    canvas.drawRoundRect(tileRect, 22f, 22f,
        strokePaint(0xFF8FC7FF.toInt(), 1f).apply { alpha = 56 })
    val separators = strokePaint(0xFFDFF1FF.toInt(), 1f, Paint.Cap.ROUND).apply { alpha = 46 }
    canvas.drawLine(112f, 311.2f, 338f, 311.2f, separators)
    separators.color = 0xFF8FC7FF.toInt()
    canvas.drawLine(225f, 318f, 225f, 399f, separators)
    separators.alpha = 38
    canvas.drawLine(250f, 356f, 336f, 356f, separators)

    val labelPaint = textPaint(bold, 10.5f, 0xFF8FA9C6.toInt(), 1.25f / 10.5f)
    labelPaint.textAlign = Paint.Align.CENTER
    fun drawTileLabel(text: String, x: Float, centerY: Float, maxWidth: Float) {
        val p = Paint(labelPaint)
        val measured = p.measureText(text)
        if (measured > maxWidth && measured > 0f) p.textSize *= maxWidth / measured
        canvas.drawText(text, x, centerY - (p.ascent() + p.descent()) / 2f, p)
    }
    drawTileLabel(eventLabel.uppercase(locale), 293f, 322.2f, 84f)
    drawTileLabel(stepsLabel.uppercase(locale), 293f, 370.2f, 84f)

    // Range line bottom left: localized "in range" label and 24 h time-in-range share.
    val rangeLabel = (app?.getString(R.string.in_range) ?: "In range").uppercase(locale)
    val rangeValue = if (timeInRangePercent != null) "$timeInRangePercent %" else "—"
    val rangePaint = textPaint(bold, 10.8f, 0xFFE8F2FF.toInt(), 0.6f / 10.8f)
    val labelWidth = rangePaint.measureText(rangeLabel)
    val gapWidth = rangePaint.measureText(" ")
    val rangeWidth = labelWidth + gapWidth + rangePaint.measureText(rangeValue)
    if (rangeWidth > 128f) rangePaint.textSize *= 128f / rangeWidth
    val scaledLabel = rangePaint.measureText(rangeLabel)
    val scaledGap = rangePaint.measureText(" ")
    val scaledTotal = scaledLabel + scaledGap + rangePaint.measureText(rangeValue)
    val rangeStartX = 156f - scaledTotal / 2f
    val rangeBaseline = 387.2f - (rangePaint.ascent() + rangePaint.descent()) / 2f
    rangePaint.color = 0xFF8FA9C6.toInt()
    canvas.drawText(rangeLabel, rangeStartX, rangeBaseline, rangePaint)
    rangePaint.color = 0xFFE8F2FF.toInt()
    canvas.drawText(rangeValue, rangeStartX + scaledLabel + scaledGap, rangeBaseline, rangePaint)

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
