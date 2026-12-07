package com.example.guitartuner.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Row of vertical bars. The center bar is "in tune"; a highlighted bar moves left (flat)
 * or right (sharp) to show the deviation, -[range]..+[range] cents.
 *
 * Detailed mode ([detailed] = true) adds a scale, a note label above the center and the cents
 * value under the pointer. The scale shows -50..+50 cents, or the neighbouring notes when
 * [leftLabel] / [rightLabel] are set (guitar tuner).
 */
class TunerMeterView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    /** Number of bars (odd, so there is a center bar). */
    var barCount = 29
        set(value) { field = value or 1; heights = makeHeights(field); invalidate() }
    private val center get() = barCount / 2

    var detailed = false
        set(value) { field = value; invalidate() }

    /** Text above the center bar in detailed mode (e.g. the target note). */
    var centerLabel: String = ""
        set(value) { field = value; invalidate() }

    /** Neighbouring notes shown on the scale instead of cents (empty = cents scale). */
    var leftLabel: String = ""
        set(value) { field = value; invalidate() }
    var rightLabel: String = ""
        set(value) { field = value; invalidate() }

    /** Shown under the pointer when the pitch is beyond the scale (> +50 / < -50 cents). */
    var tooHighText: String = ""
    var tooLowText: String = ""

    /** Half-range of the scale in cents (the ends of the meter are -range / +range). */
    var range = 50f
        set(value) { field = value.coerceAtLeast(1f); invalidate() }

    /** ± cents treated as in tune. */
    var tolerance = 5f
        set(value) { field = value; invalidate() }

    /** Decorative bar heights (0..1), symmetric around the center. */
    private var heights = makeHeights(barCount)

    private fun makeHeights(count: Int): FloatArray {
        val pattern = floatArrayOf(
            1f, 0.55f, 0.62f, 0.72f, 0.48f, 0.85f, 0.5f, 0.35f, 0.66f, 0.4f, 0.3f, 0.75f, 0.28f, 0.22f, 0.2f,
        )
        return FloatArray(count) { i -> pattern[abs(i - count / 2).coerceAtMost(pattern.size - 1)] }
    }

    private var position = 0f // displayed cents, animated
    private var rawCents = 0f // last real value (may be outside ±50)
    private var active = false
    private var animator: ValueAnimator? = null

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8A8F98")
        textSize = 13 * density
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val bigLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 20 * density
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val markerPath = Path()

    /** Pass null when no pitch is detected. */
    fun setCents(cents: Float?) {
        active = cents != null
        rawCents = cents ?: 0f
        val target = rawCents.coerceIn(-range, range)
        animator?.cancel()
        animator = ValueAnimator.ofFloat(position, target).apply {
            duration = 120
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                position = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun colorFor(cents: Float): Int = when {
        abs(cents) <= tolerance -> Color.parseColor("#22C55E")
        abs(cents) <= maxOf(tolerance * 3, range * 0.3f) -> Color.parseColor("#FACC15")
        else -> Color.parseColor("#FF5A2C")
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val step = width / barCount.toFloat()
        val top = if (detailed) 58 * density else 22 * density
        val bottom = if (detailed) 44 * density else 30 * density
        val maxH = height - top - bottom
        val midY = top + maxH / 2f
        barPaint.strokeWidth = (step * 0.3f).coerceAtMost(6 * density)
        fun barX(i: Int) = step * (i + 0.5f)
        fun xForCents(c: Float) = barX(center) + c / range * center * step

        if (detailed) {
            val scaleY = top - 10 * density
            canvas.drawText("···", barX(0), scaleY, labelPaint)
            canvas.drawText("···", barX(barCount - 1), scaleY, labelPaint)
            if (leftLabel.isNotEmpty() || rightLabel.isNotEmpty()) {
                canvas.drawText(leftLabel, xForCents(-range * 0.72f), scaleY, labelPaint)
                canvas.drawText(rightLabel, xForCents(range * 0.72f), scaleY, labelPaint)
            } else {
                val r = range.roundToInt()
                for (c in listOf(-r, -r / 2, r / 2, r)) {
                    canvas.drawText(if (c > 0) "+$c" else "$c", xForCents(c.toFloat()), scaleY, labelPaint)
                }
            }
            // Note label + small down-pointing triangle above the center bar.
            canvas.drawText(centerLabel, barX(center), 22 * density, bigLabelPaint)
            markerPaint.style = Paint.Style.STROKE
            markerPaint.strokeWidth = 1.5f * density
            markerPaint.color = Color.WHITE
            val ty = 28 * density
            markerPath.reset()
            markerPath.moveTo(barX(center) - 5 * density, ty)
            markerPath.lineTo(barX(center) + 5 * density, ty)
            markerPath.lineTo(barX(center), ty + 8 * density)
            markerPath.close()
            canvas.drawPath(markerPath, markerPaint)
        } else {
            canvas.drawText("♭", barX(1), top - 6 * density, labelPaint)
            canvas.drawText("♯", barX(barCount - 2), top - 6 * density, labelPaint)
        }

        val inTune = active && abs(position) <= tolerance
        val pointer = center + (position / range * center).roundToInt()
        val strong = colorFor(position)
        val idle = Color.parseColor("#3A3D44")
        val centerColor = Color.parseColor("#D9DCE1")

        for (i in 0 until barCount) {
            var h = heights[i] * maxH
            barPaint.color = when {
                !active -> if (i == center) centerColor else idle
                inTune && abs(i - center) <= 1 -> strong
                i == pointer -> strong
                i == center -> centerColor
                // Trail between the center and the pointer.
                i in (minOf(center, pointer) + 1) until maxOf(center, pointer) -> (strong and 0x00FFFFFF) or 0x55000000
                else -> idle
            }
            if (i == center) h = maxH
            if (active && i == pointer && i != center) h = maxH * 0.55f
            canvas.drawLine(barX(i), midY - h / 2f, barX(i), midY + h / 2f, barPaint)
        }

        val beyond = rawCents > range || rawCents < -range
        if (active && (detailed || beyond)) {
            val px = barX(pointer)
            val ty = midY + maxH / 2f + 6 * density
            markerPaint.style = Paint.Style.FILL
            markerPaint.color = strong
            markerPath.reset()
            markerPath.moveTo(px, ty)
            markerPath.lineTo(px - 5 * density, ty + 8 * density)
            markerPath.lineTo(px + 5 * density, ty + 8 * density)
            markerPath.close()
            canvas.drawPath(markerPath, markerPaint)

            val v = rawCents.roundToInt()
            val text = when {
                rawCents > range && tooHighText.isNotEmpty() -> tooHighText
                rawCents < -range && tooLowText.isNotEmpty() -> tooLowText
                v > 0 -> "+$v"
                else -> "$v"
            }
            labelPaint.color = strong
            labelPaint.textSize = 16 * density
            // Keep long labels ("Too high") inside the view at the ends of the scale.
            val half = labelPaint.measureText(text) / 2f
            val tx = px.coerceIn(half, width - half)
            canvas.drawText(text, tx, ty + 26 * density, labelPaint)
            labelPaint.color = Color.parseColor("#8A8F98")
            labelPaint.textSize = 13 * density
        }
    }
}
