package com.stepplayer.turbo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/** عداد تيربو دائري بإبرة قوسية متحركة. */
class TurboGaugeView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val dp = resources.displayMetrics.density
    private val oval = RectF()
    private var fraction = 0f
    private var valueText = "—"
    private var label = ""
    private var color = context.getColor(R.color.neon_blue)
    private var animator: ValueAnimator? = null

    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    fun update(newFraction: Float, newValue: String, newLabel: String, newColor: Int) {
        valueText = newValue
        label = newLabel
        color = newColor
        contentDescription = "$newLabel $newValue"
        animator?.cancel()
        animator = ValueAnimator.ofFloat(fraction, newFraction.coerceIn(0f, 1f)).apply {
            duration = 500
            addUpdateListener {
                fraction = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val size = min(width, height).toFloat()
        val cx = width / 2f
        val cy = height / 2f
        val radius = size / 2f - 12 * dp
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)

        arc.color = Color.parseColor("#232A35")
        arc.strokeWidth = 8 * dp
        canvas.drawArc(oval, 135f, 270f, false, arc)

        arc.color = color
        arc.alpha = 60
        arc.strokeWidth = 16 * dp
        canvas.drawArc(oval, 135f, 270f * fraction, false, arc)
        arc.alpha = 255
        arc.strokeWidth = 8 * dp
        canvas.drawArc(oval, 135f, 270f * fraction, false, arc)

        text.color = Color.WHITE
        text.textSize = size * 0.15f
        canvas.drawText(valueText, cx, cy + size * 0.04f, text)
        text.color = color
        text.textSize = size * 0.09f
        canvas.drawText(label, cx, cy + size * 0.22f, text)
    }
}
