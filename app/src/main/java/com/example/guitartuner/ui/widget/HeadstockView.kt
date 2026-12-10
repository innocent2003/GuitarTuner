package com.example.guitartuner.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

/**
 * Guitar headstock (3 + 3 tuners) with a tappable note button for each string.
 * Left side, top to bottom: strings 4, 5, 6 (e.g. D3 A2 E2); right side: 3, 2, 1 (G3 B3 E4).
 */
class HeadstockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    enum class State { NORMAL, SELECTED, IN_TUNE }

    private val density = resources.displayMetrics.density

    /** Labels of the 6 strings, low to high. */
    var labels: List<String> = listOf("E2", "A2", "D3", "G3", "B3", "E4")
        set(value) {
            field = value
            layoutSlots(value.size)
            invalidate()
        }

    /** Index (0 = lowest string) of the highlighted string, or -1. */
    var highlighted: Int = -1
        set(value) { if (field != value) { field = value; invalidate() } }

    var highlightState: State = State.SELECTED
        set(value) { if (field != value) { field = value; invalidate() } }

    var onStringClick: ((Int) -> Unit)? = null

    /** Draw the headstock, strings and tuner keys; false = only the note buttons. */
    var showHeadstock = true
        set(value) { field = value; invalidate() }

    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.parseColor("#B8BCC4")
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#141518")
    }
    private val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#1F2125")
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = Color.parseColor("#9A9EA6")
    }
    private val buttonFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val buttonStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
        color = Color.parseColor("#3A3D44")
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = false
    }

    private var buttons = Array(6) { RectF() }
    private val path = Path()
    private val innerPath = Path()

    /** Visual position (0..5, left side top to bottom then right side top to bottom) -> string index. */
    private var slotToString = intArrayOf(2, 1, 0, 3, 4, 5)

    /** Tuners per side: the lower half of the strings on the left, the rest on the right. */
    private var rowCount = 3

    /**
     * Any number of strings (1..12): left side top to bottom holds strings L-1..0 (e.g. D3 A2 E2),
     * right side top to bottom holds L..n-1 (G3 B3 E4), where L = ceil(n / 2).
     */
    private fun layoutSlots(n: Int) {
        val leftCount = (n + 1) / 2
        rowCount = leftCount.coerceAtLeast(1)
        slotToString = ((leftCount - 1 downTo 0) + (leftCount until n)).toIntArray()
        buttons = Array(n) { RectF() }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f

        val n = slotToString.size
        if (n == 0) return

        // Tuner rows, evenly spaced; buttons sit a little above their tuner key.
        val rowStep = if (rowCount > 1) h * 0.56f / (rowCount - 1) else h
        // Note buttons: fixed size in dp, smaller on narrow screens or with many strings.
        val btn = min(min(56 * density, w * 0.15f), rowStep - 10 * density)
        val corner = 10 * density
        val btnMargin = w * 0.1f
        text.textSize = btn * 0.33f

        // Headstock: wide at the top, narrowing towards the nut at the bottom of the view.
        val top = btn * 0.15f
        val bottom = h
        val topHalf = w * 0.17f
        val bottomHalf = w * 0.1f
        fun halfAt(y: Float) = topHalf + (bottomHalf - topHalf) * (y - top) / (bottom - top)
        val crown = 6 * density // the top edge rises slightly towards the middle

        if (showHeadstock) drawBody(canvas, cx, top, bottom, topHalf, bottomHalf, crown)
        val firstRow = maxOf(top + h * 0.2f, btn + 10 * density)
        val rows = FloatArray(rowCount) { r ->
            if (rowCount == 1) maxOf(h * 0.45f, firstRow) else firstRow + r * rowStep
        }
        drawStrings(canvas, w, cx, bottom, btn, corner, btnMargin, rows, ::halfAt, bottomHalf)
    }

    private fun drawBody(canvas: Canvas, cx: Float, top: Float, bottom: Float, topHalf: Float, bottomHalf: Float, crown: Float) {
        path.reset()
        path.moveTo(cx - topHalf, top + crown)
        path.lineTo(cx, top)
        path.lineTo(cx + topHalf, top + crown)
        path.lineTo(cx + bottomHalf, bottom)
        path.lineTo(cx - bottomHalf, bottom)
        path.close()
        canvas.drawPath(path, fill)

        val inset = 7 * density
        innerPath.reset()
        innerPath.moveTo(cx - topHalf + inset, top + crown + inset)
        innerPath.lineTo(cx, top + inset)
        innerPath.lineTo(cx + topHalf - inset, top + crown + inset)
        innerPath.lineTo(cx + bottomHalf - inset * 0.8f, bottom)
        innerPath.lineTo(cx - bottomHalf + inset * 0.8f, bottom)
        innerPath.close()
        canvas.drawPath(innerPath, inner)
        canvas.drawPath(innerPath, line.apply { color = Color.parseColor("#6A6E76"); strokeWidth = 1.2f * density })
        canvas.drawPath(path, outline)
    }

    private fun drawStrings(
        canvas: Canvas, w: Float, cx: Float, bottom: Float, btn: Float, corner: Float, btnMargin: Float,
        rows: FloatArray, halfAt: (Float) -> Float, bottomHalf: Float,
    ) {
        val n = slotToString.size
        val holeOffset = w * 0.055f
        val holeR = btn * 0.17f
        val keyW = 13 * density
        val keyH = 22 * density
        val hiColor = if (highlightState == State.IN_TUNE) Color.parseColor("#22C55E") else Color.parseColor("#F5F6F7")

        val nutStep = 1.6f * bottomHalf / maxOf(n - 1, 1)
        for (slot in 0 until n) {
            val left = slot < rowCount
            val cy = rows[if (left) slot else slot - rowCount]
            val stringIdx = slotToString[slot]
            val isHi = stringIdx == highlighted
            val half = halfAt(cy)
            val edgeX = if (left) cx - half else cx + half

            // Note button; an L-shaped line connects it to the key.
            val bx = if (left) btnMargin else w - btnMargin - btn
            val by = cy - btn - 4 * density
            val b = buttons[slot]
            b.set(bx, by, bx + btn, by + btn)
            if (showHeadstock) {
                // String: from the peg hole down to the nut, converging.
                val holeX = if (left) cx - holeOffset else cx + holeOffset
                val nutX = cx + (stringIdx - (n - 1) / 2f) * nutStep
                line.color = if (isHi) hiColor else Color.parseColor("#9A9EA6")
                line.strokeWidth = (if (isHi) 2.4f else 1.2f) * density
                canvas.drawLine(holeX, cy + holeR, nutX, bottom, line)
                line.strokeWidth = 1.8f * density
                canvas.drawCircle(holeX, cy, holeR, line)
                if (isHi) {
                    buttonFill.color = hiColor
                    canvas.drawCircle(holeX, cy, holeR, buttonFill)
                }

                // Tuner key on the side of the headstock, with a short shaft.
                val shaft = 6 * density
                val keyX = if (left) edgeX - shaft - keyW else edgeX + shaft
                val keyRect = RectF(keyX, cy - keyH / 2f, keyX + keyW, cy + keyH / 2f)
                val shaftFrom = if (left) keyRect.right else keyRect.left
                canvas.drawLine(shaftFrom, cy, edgeX, cy, outline)
                buttonFill.color = hiColor
                canvas.drawRoundRect(keyRect, 4 * density, 4 * density, if (isHi) buttonFill else fill)
                canvas.drawRoundRect(keyRect, 4 * density, 4 * density, outline)

                val joinX = if (left) b.left + btn * 0.25f else b.right - btn * 0.25f
                val lineY = cy + keyH * 0.25f
                val connector = if (isHi) line.apply { color = hiColor; strokeWidth = 2f * density } else outline
                canvas.drawLine(joinX, b.bottom, joinX, lineY, connector)
                canvas.drawLine(joinX, lineY, if (left) keyRect.left else keyRect.right, lineY, connector)

            }

            buttonFill.color = if (isHi) hiColor else Color.parseColor("#1E2024")
            canvas.drawRoundRect(b, corner, corner, buttonFill)
            if (!isHi) canvas.drawRoundRect(b, corner, corner, buttonStroke)
            text.color = if (isHi) Color.parseColor("#0B0C0E") else Color.WHITE
            text.isFakeBoldText = isHi
            val label = labels.getOrElse(stringIdx) { "" }
            canvas.drawText(label, b.centerX(), b.centerY() - (text.descent() + text.ascent()) / 2f, text)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return buttonAt(event.x, event.y) >= 0
            MotionEvent.ACTION_UP -> {
                val slot = buttonAt(event.x, event.y)
                if (slot >= 0) {
                    performClick()
                    onStringClick?.invoke(slotToString[slot])
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    private fun buttonAt(px: Float, py: Float): Int {
        val slop = 8 * density
        return buttons.indexOfFirst {
            px >= it.left - slop && px <= it.right + slop && py >= it.top - slop && py <= it.bottom + slop
        }
    }
}
