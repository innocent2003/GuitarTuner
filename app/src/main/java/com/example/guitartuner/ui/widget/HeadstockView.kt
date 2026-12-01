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
        set(value) { field = value; invalidate() }

    /** Index (0 = lowest string) of the highlighted string, or -1. */
    var highlighted: Int = -1
        set(value) { if (field != value) { field = value; invalidate() } }

    var highlightState: State = State.SELECTED
        set(value) { if (field != value) { field = value; invalidate() } }

    var onStringClick: ((Int) -> Unit)? = null

    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.parseColor("#B8BCC4")
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#1A1C20")
    }
    private val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#26292E")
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
        color = Color.parseColor("#4A4E56")
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = false
    }

    private val buttons = Array(6) { RectF() }
    private val path = Path()
    private val innerPath = Path()

    /** Visual position (0..5, left side top to bottom then right side top to bottom) -> string index. */
    private val slotToString = intArrayOf(2, 1, 0, 3, 4, 5)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // Work inside a box with a fixed aspect ratio, centered in the view.
        val boxW = min(width.toFloat(), height * 0.95f)
        val boxH = min(height.toFloat(), boxW * 1.05f)
        val ox = (width - boxW) / 2f
        val oy = (height - boxH) / 2f
        fun x(f: Float) = ox + boxW * f
        fun y(f: Float) = oy + boxH * f

        // Headstock outline: wide at the top, narrowing towards the nut at the bottom.
        val topY = 0.06f
        val botY = 1.0f
        val topL = 0.26f
        val topR = 0.74f
        val botL = 0.36f
        val botR = 0.64f
        fun leftEdge(fy: Float) = topL + (botL - topL) * (fy - topY) / (botY - topY)
        fun rightEdge(fy: Float) = topR + (botR - topR) * (fy - topY) / (botY - topY)

        path.reset()
        path.moveTo(x(topL), y(topY + 0.02f))
        path.lineTo(x(0.5f), y(topY - 0.025f))
        path.lineTo(x(topR), y(topY + 0.02f))
        path.lineTo(x(botR), y(botY))
        path.lineTo(x(botL), y(botY))
        path.close()
        canvas.drawPath(path, fill)

        innerPath.reset()
        innerPath.moveTo(x(topL + 0.025f), y(topY + 0.04f))
        innerPath.lineTo(x(0.5f), y(topY + 0.005f))
        innerPath.lineTo(x(topR - 0.025f), y(topY + 0.04f))
        innerPath.lineTo(x(botR - 0.02f), y(botY))
        innerPath.lineTo(x(botL + 0.02f), y(botY))
        innerPath.close()
        canvas.drawPath(innerPath, inner)
        canvas.drawPath(path, outline)

        val rows = floatArrayOf(0.17f, 0.40f, 0.63f)
        val pegR = 0.028f * boxW
        val btnW = 0.15f * boxW
        val btnH = 0.14f * boxW
        val corner = 8 * density
        text.textSize = btnH * 0.32f

        for (slot in 0 until 6) {
            val left = slot < 3
            val fy = rows[slot % 3]
            val edge = if (left) leftEdge(fy) else rightEdge(fy)
            val cy = y(fy)
            val stringIdx = slotToString[slot]
            val isHi = stringIdx == highlighted
            val hiColor = if (highlightState == State.IN_TUNE) Color.parseColor("#22C55E") else Color.parseColor("#2DD4BF")

            // Peg hole inside the headstock.
            val holeX = x(if (left) edge + 0.08f else edge - 0.08f)
            line.color = if (isHi) hiColor else Color.parseColor("#9A9EA6")
            canvas.drawCircle(holeX, cy, pegR, line)

            // String from the peg hole down to the nut.
            val nutX = x(0.455f + 0.018f * stringIdx)
            line.strokeWidth = (if (isHi) 2.5f else 1.3f) * density
            canvas.drawLine(holeX, cy + pegR, nutX, y(botY), line)
            line.strokeWidth = 1.5f * density

            // Tuner key sticking out of the side.
            val keyW = 0.05f * boxW
            val keyH = 0.07f * boxW
            val keyX = if (left) x(edge) - keyW else x(edge)
            val keyRect = RectF(keyX, cy - keyH / 2f, keyX + keyW, cy + keyH / 2f)
            canvas.drawRoundRect(keyRect, 4 * density, 4 * density, fill)
            canvas.drawRoundRect(keyRect, 4 * density, 4 * density, outline)

            // Note button and the connector line.
            val bx = if (left) x(0.03f) else x(0.97f) - btnW
            val b = buttons[slot]
            b.set(bx, cy - btnH / 2f, bx + btnW, cy + btnH / 2f)
            val connStart = if (left) b.right else b.left
            val connEnd = if (left) keyRect.left else keyRect.right
            canvas.drawLine(connStart, cy, connEnd, cy, outline)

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
