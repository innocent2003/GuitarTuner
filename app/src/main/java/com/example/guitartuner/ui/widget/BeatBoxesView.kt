package com.example.guitartuner.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

/**
 * One box per beat of the bar. The white fill shows the beat's level: full = accent,
 * half = normal, empty = muted. Tapping a box cycles its level. While running, the boxes
 * are dimmed and the playing beat lights up.
 */
class BeatBoxesView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density

    /** Level per beat: [MUTE], [NORMAL] or [ACCENT]. */
    var levels: IntArray = intArrayOf(ACCENT, NORMAL, NORMAL, NORMAL)
        set(v) { field = v; invalidate() }

    /** Index of the beat being played, or -1. */
    var current = -1
        set(v) { if (field != v) { field = v; invalidate() } }

    var onLevelsChange: ((IntArray) -> Unit)? = null

    private val boxes = ArrayList<RectF>()
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
    }
    private val empty = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#26282D") }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.5f * resources.displayMetrics.density }
    private val clip = RectF()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (60 * density).toInt())
    }

    /** While the metronome runs the boxes are dimmed and the current beat is highlighted. */
    var running = false
        set(v) { if (field != v) { field = v; invalidate() } }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val n = levels.size
        if (n == 0) return
        val gap = 10 * density
        val boxW = min((width - gap * (n - 1)) / n, 44 * density)
        val total = boxW * n + gap * (n - 1)
        val left0 = (width - total) / 2f
        val corner = 7 * density
        outline.strokeWidth = 1.5f * density
        boxes.clear()
        for (i in 0 until n) {
            val r = RectF(left0 + i * (boxW + gap), 0f, left0 + i * (boxW + gap) + boxW, height.toFloat())
            r.inset(outline.strokeWidth, outline.strokeWidth)
            boxes += r
            val lit = running && i == current
            val dim = running && !lit
            val fillColor = when {
                lit -> TEAL
                dim -> Color.parseColor("#8E8E93")
                else -> Color.WHITE
            }
            empty.color = if (dim) Color.parseColor("#1A1B1E") else Color.parseColor("#2A2B2F")
            canvas.drawRoundRect(r, corner, corner, empty)
            val fraction = when (levels[i]) {
                ACCENT -> 1f
                NORMAL -> 0.5f
                else -> 0f
            }
            if (fraction > 0f) {
                fill.color = fillColor
                clip.set(r.left, r.bottom - r.height() * fraction, r.right, r.bottom)
                canvas.save()
                canvas.clipRect(clip)
                canvas.drawRoundRect(r, corner, corner, fill)
                canvas.restore()
            }
            // Accent boxes keep a thin line at the middle, like the normal level boundary.
            if (levels[i] == ACCENT) {
                divider.color = if (lit) Color.parseColor("#0E5F52") else Color.parseColor("#5A5B60")
                canvas.drawLine(r.left, r.centerY(), r.right, r.centerY(), divider)
            }
            outline.color = when {
                lit -> TEAL
                dim -> Color.parseColor("#6E6F75")
                else -> Color.WHITE
            }
            canvas.drawRoundRect(r, corner, corner, outline)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) return true
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val i = boxes.indexOfFirst { event.x >= it.left - 4 * density && event.x <= it.right + 4 * density }
            if (i >= 0) {
                performClick()
                val next = levels.copyOf()
                next[i] = when (next[i]) {
                    ACCENT -> NORMAL
                    NORMAL -> MUTE
                    else -> ACCENT
                }
                levels = next
                onLevelsChange?.invoke(next)
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    companion object {
        const val MUTE = 0
        const val NORMAL = 1
        const val ACCENT = 2
        private val TEAL = Color.parseColor("#1DE9C8")
    }
}
