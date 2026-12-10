package com.example.guitartuner.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/** Green-tinted header of the result screen whose lower edge narrows in, outlined in teal. */
class ResultHeaderView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#1DE9A0")
        strokeWidth = 2f * density
        pathEffect = CornerPathEffect(18f * density)
    }
    private val shape = Path()
    private val outline = Path()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val side = h * 0.78f
        val bottom = h - edge.strokeWidth
        val inset = w * 0.16f
        shape.reset()
        shape.moveTo(0f, 0f)
        shape.lineTo(w.toFloat(), 0f)
        shape.lineTo(w.toFloat(), side)
        shape.lineTo(w - inset, bottom)
        shape.lineTo(inset, bottom)
        shape.lineTo(0f, side)
        shape.close()
        outline.reset()
        outline.moveTo(0f, side)
        outline.lineTo(inset, bottom)
        outline.lineTo(w - inset, bottom)
        outline.lineTo(w.toFloat(), side)
        fill.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            Color.parseColor("#0E3B2E"), Color.parseColor("#0C1814"), Shader.TileMode.CLAMP,
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawPath(shape, fill)
        canvas.drawPath(outline, edge)
    }
}
