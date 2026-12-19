package com.smolkat.tickflow.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * High-precision circular dial for countdowns and intervals.
 */
class CircularTimerDial(context: Context) : View(context) {

    var progress: Float = 1f
        set(value) { field = value.coerceIn(0f, 1f); invalidate() }
    var primaryText: String = "00:00"
        set(value) { if (field != value) { field = value; invalidate() } }
    var topLabel: String = ""
        set(value) { if (field != value) { field = value; invalidate() } }
    var bottomLabel: String = ""
        set(value) { if (field != value) { field = value; invalidate() } }
    var arcStartColor: Int = 0xFF22D3EE.toInt()
        set(value) { field = value; shaderDirty = true; invalidate() }
    var arcEndColor: Int = 0xFF3B82F6.toInt()
        set(value) { field = value; shaderDirty = true; invalidate() }
    var trackColor: Int = 0xFF1F2736.toInt()
        set(value) { field = value; invalidate() }
    var tickColor: Int = 0xFF2D394F.toInt()
        set(value) { field = value; invalidate() }
    var textPrimaryColor: Int = 0xFFF8FAFC.toInt()
        set(value) { field = value; invalidate() }
    var textSecondaryColor: Int = 0xFFA3B1C6.toInt()
        set(value) { field = value; invalidate() }
    var badgeColor: Int = 0xFF22D3EE.toInt()
        set(value) { field = value; invalidate() }
    var showPulseRing: Boolean = false
        set(value) { field = value; invalidate() }

    private val rect = RectF()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val mainTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        fontFeatureSettings = "tnum"
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private var shaderDirty = true
    private var lastW = 0
    private var lastH = 0
    private val matrix = Matrix()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return

        val cx = w / 2f
        val cy = h / 2f
        val density = resources.displayMetrics.density
        val strokeW = 12f * density
        val maxR = min(w, h) / 2f - strokeW - 14f * density
        if (maxR <= 10f) return

        // Outer tick marks
        val outerR = maxR + 14f * density
        tickPaint.color = tickColor
        for (i in 0 until 60) {
            val major = i % 5 == 0
            val len = if (major) 7f * density else 3.5f * density
            tickPaint.strokeWidth = if (major) 2f * density else 1f * density
            tickPaint.alpha = if (major) 190 else 85
            val angle = Math.toRadians((i * 6 - 90).toDouble())
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            canvas.drawLine(
                cx + (outerR - len) * cosA,
                cy + (outerR - len) * sinA,
                cx + outerR * cosA,
                cy + outerR * sinA,
                tickPaint
            )
        }

        rect.set(cx - maxR, cy - maxR, cx + maxR, cy + maxR)

        // Track
        trackPaint.strokeWidth = strokeW
        trackPaint.color = trackColor
        canvas.drawOval(rect, trackPaint)

        // Shader update
        if (shaderDirty || w != lastW || h != lastH) {
            val grad = SweepGradient(cx, cy, intArrayOf(arcStartColor, arcEndColor, arcStartColor), floatArrayOf(0f, 0.55f, 1f))
            matrix.setRotate(-90f, cx, cy)
            grad.setLocalMatrix(matrix)
            arcPaint.shader = grad
            shaderDirty = false
            lastW = w
            lastH = h
        }

        // Glow + Sweep arc
        val sweep = if (showPulseRing) 360f else (progress * 360f)
        if (sweep > 0.5f) {
            glowPaint.strokeWidth = strokeW + 8f * density
            glowPaint.color = UiTheme.withAlpha(arcStartColor, if (showPulseRing) 65 else 38)
            canvas.drawArc(rect, -90f, sweep, false, glowPaint)

            arcPaint.strokeWidth = strokeW
            canvas.drawArc(rect, -90f, sweep, false, arcPaint)

            // Tip knob dot
            if (!showPulseRing && sweep < 359f) {
                val endRad = Math.toRadians((sweep - 90f).toDouble())
                val tx = cx + maxR * cos(endRad).toFloat()
                val ty = cy + maxR * sin(endRad).toFloat()
                dotPaint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(tx, ty, 3.8f * density, dotPaint)
            }
        }

        // Center text
        val timeSize = if (primaryText.length >= 8) 38f * density else 48f * density
        mainTextPaint.textSize = timeSize
        mainTextPaint.color = textPrimaryColor
        val baseline = cy - (mainTextPaint.descent() + mainTextPaint.ascent()) / 2f
        canvas.drawText(primaryText, cx, baseline, mainTextPaint)

        if (topLabel.isNotEmpty()) {
            subTextPaint.textSize = 13f * density
            subTextPaint.letterSpacing = 0.14f
            subTextPaint.color = badgeColor
            canvas.drawText(topLabel.uppercase(), cx, baseline - timeSize * 0.96f, subTextPaint)
            subTextPaint.letterSpacing = 0f
        }

        if (bottomLabel.isNotEmpty()) {
            subTextPaint.textSize = 13.5f * density
            subTextPaint.color = textSecondaryColor
            canvas.drawText(bottomLabel, cx, baseline + 34f * density, subTextPaint)
        }
    }
}

/**
 * Analog + digital precision dial for the Stopwatch tab.
 */
class StopwatchDial(context: Context) : View(context) {

    var elapsedMillis: Long = 0L
        set(value) { field = value; invalidate() }
    var mainText: String = "00:00"
        set(value) { field = value; invalidate() }
    var centisText: String = ".00"
        set(value) { field = value; invalidate() }
    var running: Boolean = false
        set(value) { field = value; invalidate() }
    var accentColor: Int = 0xFF22D3EE.toInt()
        set(value) { field = value; invalidate() }
    var accentEndColor: Int = 0xFF3B82F6.toInt()
        set(value) { field = value; invalidate() }
    var trackColor: Int = 0xFF1F2736.toInt()
        set(value) { field = value; invalidate() }
    var tickColor: Int = 0xFF334155.toInt()
        set(value) { field = value; invalidate() }
    var textPrimaryColor: Int = 0xFFF8FAFC.toInt()
        set(value) { field = value; invalidate() }
    var textSecondaryColor: Int = 0xFFA3B1C6.toInt()
        set(value) { field = value; invalidate() }

    private val rect = RectF()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val mainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        fontFeatureSettings = "tnum"
    }
    private val csPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        fontFeatureSettings = "tnum"
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val cx = w / 2f
        val cy = h / 2f
        val density = resources.displayMetrics.density
        val strokeW = 9f * density
        val maxR = min(w, h) / 2f - strokeW - 14f * density
        if (maxR <= 10f) return

        val outerR = maxR + 13f * density
        for (i in 0 until 60) {
            val major = i % 5 == 0
            val len = if (major) 8f * density else 4f * density
            tickPaint.strokeWidth = if (major) 2f * density else 1.1f * density
            tickPaint.color = tickColor
            tickPaint.alpha = if (major) 210 else 90
            val a = Math.toRadians((i * 6 - 90).toDouble())
            canvas.drawLine(
                cx + (outerR - len) * cos(a).toFloat(),
                cy + (outerR - len) * sin(a).toFloat(),
                cx + outerR * cos(a).toFloat(),
                cy + outerR * sin(a).toFloat(),
                tickPaint
            )
        }

        rect.set(cx - maxR, cy - maxR, cx + maxR, cy + maxR)
        trackPaint.strokeWidth = strokeW
        trackPaint.color = trackColor
        canvas.drawOval(rect, trackPaint)

        val secondFrac = (elapsedMillis % 60_000L) / 60_000f
        val sweep = secondFrac * 360f
        if (elapsedMillis > 0L && sweep > 0.3f) {
            glowPaint.strokeWidth = strokeW + 7f * density
            glowPaint.color = UiTheme.withAlpha(accentColor, 40)
            canvas.drawArc(rect, -90f, sweep, false, glowPaint)

            arcPaint.strokeWidth = strokeW
            arcPaint.color = accentColor
            canvas.drawArc(rect, -90f, sweep, false, arcPaint)

            val rad = Math.toRadians((sweep - 90f).toDouble())
            val dx = cx + maxR * cos(rad).toFloat()
            val dy = cy + maxR * sin(rad).toFloat()
            dotPaint.color = accentColor
            canvas.drawCircle(dx, dy, 6.5f * density, dotPaint)
            dotPaint.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(dx, dy, 3f * density, dotPaint)
        }

        val mainSize = if (mainText.length >= 7) 36f * density else 46f * density
        mainPaint.textSize = mainSize
        mainPaint.color = textPrimaryColor
        val base = cy - 4f * density - (mainPaint.descent() + mainPaint.ascent()) / 2f
        canvas.drawText(mainText, cx, base, mainPaint)

        csPaint.textSize = 26f * density
        csPaint.color = accentColor
        canvas.drawText(centisText, cx, base + 34f * density, csPaint)

        badgePaint.textSize = 11.5f * density
        badgePaint.letterSpacing = 0.16f
        badgePaint.color = if (running) accentColor else textSecondaryColor
        val status = when {
            running -> "RUNNING"
            elapsedMillis > 0L -> "PAUSED"
            else -> "READY"
        }
        canvas.drawText(status, cx, base - mainSize * 0.92f, badgePaint)
        badgePaint.letterSpacing = 0f
    }
}

/**
 * Compact circular ring indicator for individual multi-timer cards.
 */
class MiniRingView(context: Context) : View(context) {
    var progress: Float = 1f
        set(value) { field = value.coerceIn(0f, 1f); invalidate() }
    var ringColor: Int = 0xFF22D3EE.toInt()
        set(value) { field = value; invalidate() }
    var trackColor: Int = 0xFF253044.toInt()
        set(value) { field = value; invalidate() }

    private val rect = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        val stroke = 4.5f * density
        val r = min(width, height) / 2f - stroke
        if (r <= 2f) return
        val cx = width / 2f
        val cy = height / 2f
        rect.set(cx - r, cy - r, cx + r, cy + r)
        paint.strokeWidth = stroke
        paint.color = trackColor
        canvas.drawOval(rect, paint)
        val sweep = progress * 360f
        if (sweep > 0.5f) {
            paint.color = ringColor
            canvas.drawArc(rect, -90f, sweep, false, paint)
        }
    }
}
