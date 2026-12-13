package com.example.guitartuner.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import kotlin.math.max

/**
 * Row of outlined note boxes ("E2 A2 D3 …") that wraps onto more lines when needed.
 * Drawn directly (no child views), so long lists of tunings scroll smoothly.
 */
class NoteBoxesView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val boxH = 34 * density
    private val minW = 36 * density
    private val padX = 6 * density
    private val gap = 4 * density

    var labels: List<String> = emptyList()
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
            invalidate()
        }

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = Color.parseColor("#FF5A5E66")
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics)
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()

    private fun boxWidth(label: String) = max(minW, text.measureText(label) + 2 * padX)

    /** Lays the boxes out for [width]; calls [place] for each and returns the total height. */
    private inline fun layout(width: Int, place: (String, Float, Float, Float) -> Unit): Float {
        if (labels.isEmpty()) return 0f
        var x = 0f
        var y = 0f
        for (label in labels) {
            val w = boxWidth(label)
            if (x > 0f && x + w > width) {
                x = 0f
                y += boxH + gap
            }
            place(label, x, y, w)
            x += w + gap
        }
        return y + boxH
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = layout(width - paddingLeft - paddingRight) { _, _, _, _ -> } + paddingTop + paddingBottom
        setMeasuredDimension(width, resolveSize(height.toInt() + 1, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val corner = 4 * density
        val baseline = boxH / 2f - (text.descent() + text.ascent()) / 2f
        layout(width - paddingLeft - paddingRight) { label, x, y, w ->
            val left = paddingLeft + x
            val top = paddingTop + y
            rect.set(left + stroke.strokeWidth / 2, top + stroke.strokeWidth / 2,
                left + w - stroke.strokeWidth / 2, top + boxH - stroke.strokeWidth / 2)
            canvas.drawRoundRect(rect, corner, corner, stroke)
            canvas.drawText(label, left + w / 2f, top + baseline, text)
        }
    }
}
