package com.example.guitartuner

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Row of vertical bars. The center bar is "in tune"; a highlighted bar moves left (flat)
 * or right (sharp) to show the deviation, -50..+50 cents.
 */
class TunerMeterView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val barCount = 25
    private val center = barCount / 2

    /** Decorative bar heights (0..1), symmetric around the center. */
    private val heights = FloatArray(barCount) { i ->
        val pattern = floatArrayOf(1f, 0.55f, 0.62f, 0.72f, 0.48f, 0.85f, 0.5f, 0.35f, 0.66f, 0.4f, 0.3f, 0.45f, 0.28f)
        pattern[abs(i - center).coerceAtMost(pattern.size - 1)]
    }

    private var position = 0f // in cents, animated
    private var active = false
    private var animator: ValueAnimator? = null

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8A8F98")
        textSize = 14 * density
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    /** Pass null when no pitch is detected. */
    fun setCents(cents: Float?) {
        active = cents != null
        val target = (cents ?: 0f).coerceIn(-50f, 50f)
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

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val step = width / barCount.toFloat()
        val labelSpace = 22 * density
        val maxH = height - labelSpace - 8 * density
        val midY = labelSpace + maxH / 2f
        barPaint.strokeWidth = (step * 0.28f).coerceAtMost(5 * density)

        canvas.drawText("♭", step * 1.5f, labelSpace - 6 * density, labelPaint)
        canvas.drawText("♯", width - step * 1.5f, labelSpace - 6 * density, labelPaint)

        val inTune = active && abs(position) <= 5f
        val pointer = center + (position / 50f * center).roundToInt()
        val strong = when {
            inTune -> Color.parseColor("#22C55E")
            abs(position) <= 15f -> Color.parseColor("#FACC15")
            else -> Color.parseColor("#F97316")
        }

        for (i in 0 until barCount) {
            val x = step * (i + 0.5f)
            var h = heights[i] * maxH
            barPaint.color = when {
                !active -> if (i == center) Color.parseColor("#D9DCE1") else Color.parseColor("#3A3D44")
                inTune && abs(i - center) <= 1 -> Color.parseColor("#22C55E")
                i == pointer -> strong
                i == center -> Color.parseColor("#D9DCE1")
                // Trail between the center and the pointer.
                (i in (minOf(center, pointer) + 1) until maxOf(center, pointer)) -> (strong and 0x00FFFFFF) or 0x66000000
                else -> Color.parseColor("#3A3D44")
            }
            if (active && i == pointer) h = maxH
            canvas.drawLine(x, midY - h / 2f, x, midY + h / 2f, barPaint)
        }
    }
}
