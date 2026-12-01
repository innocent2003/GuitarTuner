package com.example.guitartuner.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.example.guitartuner.music.ChordVoicing

/** Fretboard diagram of a chord: 6 vertical strings, 5 frets, dots, x / o markers. */
class ChordDiagramView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val fretsShown = 5

    var voicing: ChordVoicing? = null
        set(value) { field = value; invalidate() }

    var accentColor: Int = Color.parseColor("#2DD4BF")
        set(value) { field = value; invalidate() }

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9A9EA6")
        strokeWidth = 1.5f * density
    }
    private val nut = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 5f * density
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        color = Color.parseColor("#D9DCE1")
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B8BCC4")
        textAlign = Paint.Align.RIGHT
        textSize = 12 * density
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(heightMeasureSpec)
        } else {
            (w * 1.15f).toInt()
        }
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val v = voicing ?: return
        val left = 28 * density
        val right = width - 12 * density
        val top = 26 * density
        val bottom = height - 8 * density
        val sx = (right - left) / 5f
        val fy = (bottom - top) / fretsShown

        // Start at fret 1 if the chord fits, otherwise at its lowest fretted note.
        val startFret = if (v.highestFret <= fretsShown) 1 else v.lowestFret

        for (s in 0 until 6) canvas.drawLine(left + s * sx, top, left + s * sx, bottom, line)
        for (f in 0..fretsShown) canvas.drawLine(left, top + f * fy, right, top + f * fy, line)
        if (startFret == 1) {
            canvas.drawLine(left, top, right, top, nut)
        } else {
            canvas.drawText("${startFret}fr", left - 6 * density, top + fy * 0.6f, text)
        }

        val r = minOf(sx, fy) * 0.34f
        dot.color = accentColor
        // Barre: the same fret on several strings at the lowest fretted position.
        val barreFret = v.lowestFret
        val barreStrings = v.frets.indices.filter { v.frets[it] == barreFret }
        if (barreFret > 0 && barreStrings.size >= 3) {
            val first = barreStrings.first()
            val last = v.frets.indices.last { v.frets[it] >= barreFret }
            if (v.frets.subList(first, last + 1).all { it >= barreFret }) {
                val y = top + (barreFret - startFret + 0.5f) * fy
                canvas.drawRoundRect(left + first * sx - r, y - r, left + last * sx + r, y + r, r, r, dot)
            }
        }

        for ((s, f) in v.frets.withIndex()) {
            val x = left + s * sx
            when {
                f < 0 -> {
                    val y = top - 12 * density
                    val m = 5 * density
                    canvas.drawLine(x - m, y - m, x + m, y + m, marker)
                    canvas.drawLine(x - m, y + m, x + m, y - m, marker)
                }
                f == 0 -> canvas.drawCircle(x, top - 12 * density, 5.5f * density, marker)
                else -> canvas.drawCircle(x, top + (f - startFret + 0.5f) * fy, r, dot)
            }
        }
    }
}
