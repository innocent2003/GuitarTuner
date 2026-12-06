package com.example.guitartuner.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.example.guitartuner.music.Fingering
import com.example.guitartuner.music.Instrument
import kotlin.math.min

/**
 * Vertical chord diagram: strings top to bottom from the nut, four frets, fret numbers on the
 * left, x / o above the strings and string names below. Dots (and the barre) are white, or
 * coloured by finger when [colored] (index teal, middle orange, ring red, little purple).
 */
class ChordDiagramView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density

    var instrument: Instrument = Instrument.GUITAR
        set(value) { field = value; invalidate() }

    var fingering: Fingering? = null
        set(value) { field = value; invalidate() }

    var colored = false
        set(value) { field = value; invalidate() }

    private val stringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.BUTT }
    private val fretPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#3A3B40") }
    private val nutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F2F2F4") }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val f = fingering
        val n = instrument.tuning.size
        val top = 26 * density
        val bottom = 24 * density
        val gridH = height - top - bottom
        // Column for the fret numbers, then the strings; the nut sticks out OVERHANG steps on each side.
        val numbers = 28 * density
        val step = min(
            (width - numbers - 4 * density) / (n - 1 + 2 * OVERHANG),
            gridH * (if (n <= 4) 0.62f else 0.82f) / (n - 1),
        )
        val block = numbers + step * (n - 1 + 2 * OVERHANG)
        val blockLeft = (width - block) / 2f
        val x0 = blockLeft + numbers + step * OVERHANG
        val fretStep = gridH / FRETS
        fun sx(s: Int) = x0 + s * step
        val base = f?.baseFret ?: 1

        // Frets.
        for (i in 1..FRETS) {
            val y = top + i * fretStep
            rect.set(x0 - step * 0.25f, y - 3 * density, sx(n - 1) + step * 0.25f, y + 3 * density)
            canvas.drawRect(rect, fretPaint)
        }
        // Fret numbers.
        text.textSize = 15 * density
        text.color = Color.WHITE
        for (i in 0 until FRETS) {
            val y = top + (i + 0.5f) * fretStep
            canvas.drawText((base + i).toString(), blockLeft + numbers / 2f, y - (text.descent() + text.ascent()) / 2f, text)
        }

        // Strings: thicker for lower notes; unplayed strings dark.
        val lowest = instrument.tuning.min()
        val highest = instrument.tuning.max()
        for (s in 0 until n) {
            val muted = f != null && f.frets[s] < 0
            val t = (instrument.tuning[s] - lowest).toFloat() / (highest - lowest).coerceAtLeast(1)
            stringPaint.strokeWidth = (6.5f - 3.5f * t) * density
            stringPaint.color = if (muted) Color.parseColor("#123128") else Color.parseColor("#D4D5D9")
            canvas.drawLine(sx(s), top, sx(s), top + gridH, stringPaint)
        }

        // Nut (open position) or a thin line where the drawn frets start.
        if (base == 1) {
            rect.set(x0 - step * OVERHANG, top - 9 * density, sx(n - 1) + step * OVERHANG, top + 3 * density)
            canvas.drawRoundRect(rect, 5 * density, 5 * density, nutPaint)
        } else {
            rect.set(x0 - step * 0.25f, top - 2 * density, sx(n - 1) + step * 0.25f, top + 2 * density)
            canvas.drawRect(rect, fretPaint)
        }

        // String names.
        text.textSize = 11 * density
        text.isFakeBoldText = false
        instrument.stringLabels.forEachIndexed { s, label ->
            val muted = f != null && f.frets[s] < 0
            text.color = if (muted) Color.parseColor("#4A4D55") else Color.parseColor("#9A9EA6")
            canvas.drawText(label, sx(s), height - 6 * density, text)
        }
        text.isFakeBoldText = true
        if (f == null) return

        // x / o above the nut.
        markPaint.strokeWidth = 1.6f * density
        val my = top - 19 * density
        val m = 4 * density
        for (s in 0 until n) {
            when {
                f.frets[s] < 0 -> {
                    markPaint.color = Color.parseColor("#9A9EA6")
                    canvas.drawLine(sx(s) - m, my - m, sx(s) + m, my + m, markPaint)
                    canvas.drawLine(sx(s) - m, my + m, sx(s) + m, my - m, markPaint)
                }
                f.frets[s] == 0 -> {
                    markPaint.color = Color.WHITE
                    canvas.drawCircle(sx(s), my, m + 0.5f * density, markPaint)
                }
            }
        }

        // Barre and finger dots, in the middle of their fret.
        val r = min(step * 0.36f, fretStep * 0.3f)
        fun fy(fret: Int) = top + (fret - base + 0.5f) * fretStep
        f.barre?.let { b ->
            dotPaint.color = colorFor(1)
            rect.set(sx(b.from) - r, fy(b.fret) - r * 0.75f, sx(b.to) + r, fy(b.fret) + r * 0.75f)
            canvas.drawRoundRect(rect, r, r, dotPaint)
        }
        for (s in 0 until n) {
            val fret = f.frets[s]
            if (fret <= 0) continue
            val b = f.barre
            if (b != null && fret == b.fret && s in b.from..b.to && f.fingers[s] == 1) continue
            dotPaint.color = colorFor(f.fingers[s])
            canvas.drawCircle(sx(s), fy(fret), r, dotPaint)
        }
    }

    private fun colorFor(finger: Int): Int = if (!colored) Color.parseColor("#E6E7EA") else when (finger) {
        1 -> Color.parseColor("#1DE9C8")
        2 -> Color.parseColor("#F5A623")
        3 -> Color.parseColor("#F0553A")
        4 -> Color.parseColor("#A855F7")
        else -> Color.WHITE
    }

    private companion object {
        const val FRETS = 4
        const val OVERHANG = 0.45f
    }
}
