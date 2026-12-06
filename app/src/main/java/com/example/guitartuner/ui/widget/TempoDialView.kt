package com.example.guitartuner.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Tempo dial: a 270° arc open at the bottom, filled up to the current BPM, with a draggable
 * knob and the BPM in the middle. Drag along the arc to change the value.
 */
class TempoDialView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density

    var minValue = 20
    var maxValue = 300

    var value = 100
        set(v) {
            val c = v.coerceIn(minValue, maxValue)
            if (field != c) { field = c; invalidate() }
        }

    /** Called with the new value while the user drags. */
    var onValueChange: ((Int) -> Unit)? = null

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#2A2C31")
    }
    private val progress = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#2DE1C2")
    }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val knobShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#66000000") }
    private val ticks = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#55FFFFFF")
    }
    private val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val oval = RectF()
    private var cx = 0f
    private var cy = 0f
    private var radius = 0f
    private var dragging = false

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Square, as large as allowed.
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val size = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) w else min(w, h)
        setMeasuredDimension(size, size)
    }

    private fun angleFor(v: Int): Float = START + SWEEP * (v - minValue) / (maxValue - minValue).toFloat()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val stroke = width * 0.07f
        cx = width / 2f
        cy = height / 2f
        radius = width / 2f - stroke
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        track.strokeWidth = stroke
        progress.strokeWidth = stroke
        canvas.drawArc(oval, START, SWEEP, false, track)
        val angle = angleFor(value)
        canvas.drawArc(oval, START, angle - START, false, progress)

        // Grip lines past the knob, towards the end of the arc.
        ticks.strokeWidth = 1.5f * density
        val r1 = radius - stroke * 0.45f
        val r2 = radius + stroke * 0.45f
        for (i in 1..5) {
            val a = Math.toRadians((angle + 4f + i * 3f).coerceAtMost(START + SWEEP).toDouble())
            canvas.drawLine(
                cx + r1 * cos(a).toFloat(), cy + r1 * sin(a).toFloat(),
                cx + r2 * cos(a).toFloat(), cy + r2 * sin(a).toFloat(), ticks,
            )
        }

        val a = Math.toRadians(angle.toDouble())
        val kx = cx + radius * cos(a).toFloat()
        val ky = cy + radius * sin(a).toFloat()
        canvas.drawCircle(kx, ky + 2 * density, stroke * 0.85f, knobShadow)
        canvas.drawCircle(kx, ky, stroke * 0.8f, knob)

        number.textSize = width * 0.2f
        canvas.drawText(value.toString(), cx, cy - (number.descent() + number.ascent()) / 2f - width * 0.04f, number)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val dx = event.x - cx
                val dy = event.y - cy
                val d = kotlin.math.sqrt(dx * dx + dy * dy)
                // Only the ring is draggable; the centre is left to the play button.
                dragging = d > radius * 0.6f && d < radius * 1.35f
                if (dragging) {
                    parent.requestDisallowInterceptTouchEvent(true)
                    update(event)
                }
                return dragging
            }
            MotionEvent.ACTION_MOVE -> if (dragging) update(event)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging && event.actionMasked == MotionEvent.ACTION_UP) performClick()
                dragging = false
            }
        }
        return dragging || super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    private fun update(e: MotionEvent) {
        var deg = Math.toDegrees(atan2((e.y - cy).toDouble(), (e.x - cx).toDouble())).toFloat()
        // Map to START..START+360 so the arc is continuous.
        while (deg < START) deg += 360f
        val rel = deg - START
        val fraction = when {
            rel <= SWEEP -> rel / SWEEP
            rel < SWEEP + (360f - SWEEP) / 2f -> 1f // in the gap, nearer the end
            else -> 0f // in the gap, nearer the start
        }
        val v = (minValue + fraction * (maxValue - minValue)).roundToInt()
        if (v != value) {
            value = v
            onValueChange?.invoke(value)
        }
    }

    private companion object {
        const val START = 135f // bottom-left, clockwise
        const val SWEEP = 270f
    }
}
