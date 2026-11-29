package com.example.guitartuner

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Semicircular gauge showing -50..+50 cents with an animated needle. */
class TunerGaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private var needleCents = 0f
    private var active = false
    private var animator: ValueAnimator? = null

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10 * density
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#33FFFFFF")
    }
    private val zonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10 * density
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#2ECC71")
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#99FFFFFF")
        strokeWidth = 2 * density
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#99FFFFFF")
        textSize = 12 * density
        textAlign = Paint.Align.CENTER
    }
    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 4 * density
        strokeCap = Paint.Cap.ROUND
    }
    private val hubPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()

    fun setCents(cents: Float?) {
        active = cents != null
        val target = (cents ?: 0f).coerceIn(-50f, 50f)
        animator?.cancel()
        animator = ValueAnimator.ofFloat(needleCents, target).apply {
            duration = 120
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                needleCents = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, (w * 0.62f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pad = 24 * density
        val radius = min(width / 2f - pad, height - pad * 1.5f)
        val cx = width / 2f
        val cy = height - pad
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)

        // Arc from 180° (left, -50c) to 360° (right, +50c)
        canvas.drawArc(oval, 180f, 180f, false, arcPaint)
        // In-tune zone ±5 cents
        canvas.drawArc(oval, 270f - 9f, 18f, false, zonePaint)

        for (c in -50..50 step 10) {
            val a = Math.toRadians(270.0 + c * 1.8)
            val inner = radius - (if (c == 0) 26 else 16) * density
            val outer = radius - 8 * density
            canvas.drawLine(
                cx + (inner * cos(a)).toFloat(), cy + (inner * sin(a)).toFloat(),
                cx + (outer * cos(a)).toFloat(), cy + (outer * sin(a)).toFloat(),
                tickPaint,
            )
            if (c % 50 == 0) {
                val lr = radius - 40 * density
                val label = if (c > 0) "+$c" else "$c"
                canvas.drawText(label, cx + (lr * cos(a)).toFloat(), cy + (lr * sin(a)).toFloat(), labelPaint)
            }
        }

        val color = when {
            !active -> Color.parseColor("#66FFFFFF")
            abs(needleCents) <= 5f -> Color.parseColor("#2ECC71")
            abs(needleCents) <= 15f -> Color.parseColor("#F1C40F")
            else -> Color.parseColor("#E74C3C")
        }
        needlePaint.color = color
        hubPaint.color = color
        val a = Math.toRadians(270.0 + needleCents * 1.8)
        val len = radius - 20 * density
        canvas.drawLine(cx, cy, cx + (len * cos(a)).toFloat(), cy + (len * sin(a)).toFloat(), needlePaint)
        canvas.drawCircle(cx, cy, 8 * density, hubPaint)
    }
}
