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
 * half = normal, empty = muted. Tapping a box cycles its level; the playing beat lights up.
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
    private val clip = RectF()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (60 * density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val n = levels.size
        if (n == 0) return
        val gap = 8 * density
        val boxW = min((width - gap * (n - 1)) / n, 44 * density)
        val total = boxW * n + gap * (n - 1)
        val left0 = (width - total) / 2f
        val corner = 5 * density
        outline.strokeWidth = 1.5f * density
        boxes.clear()
        for (i in 0 until n) {
            val r = RectF(left0 + i * (boxW + gap), 0f, left0 + i * (boxW + gap) + boxW, height.toFloat())
            r.inset(outline.strokeWidth, outline.strokeWidth)
            boxes += r
            val lit = i == current
            canvas.drawRoundRect(r, corner, corner, empty)
            val fraction = when (levels[i]) {
                ACCENT -> 1f
                NORMAL -> 0.5f
                else -> 0f
            }
            if (fraction > 0f) {
                fill.color = if (lit) Color.parseColor("#2DE1C2") else Color.WHITE
                clip.set(r.left, r.bottom - r.height() * fraction, r.right, r.bottom)
                canvas.save()
                canvas.clipRect(clip)
                canvas.drawRoundRect(r, corner, corner, fill)
                canvas.restore()
            }
            outline.color = if (lit) Color.parseColor("#2DE1C2") else Color.WHITE
            canvas.drawRoundRect(r, corner, corner, outline)
            if (fraction in 0.01f..0.99f) {
                canvas.drawLine(r.left, r.bottom - r.height() * fraction, r.right, r.bottom - r.height() * fraction, outline)
            }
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
    }
}
