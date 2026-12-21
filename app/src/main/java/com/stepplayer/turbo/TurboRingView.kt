package com.stepplayer.turbo

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View

/** حلقة عداد تيربو: progress من 0 إلى 1 يملأ العداد ويدير مذنّب النيون. */
class TurboRingView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var progress = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    private val dp = resources.displayMetrics.density
    private val blue = context.getColor(R.color.neon_blue)
    private val green = context.getColor(R.color.neon_green)
    private val oval = RectF()
    private val matrixShader = Matrix()
    private var sweep: SweepGradient? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val pad = 14 * dp
        oval.set(pad, pad, w - pad, h - pad)
        sweep = SweepGradient(w / 2f, h / 2f, intArrayOf(Color.TRANSPARENT, blue, green), null)
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f

        // تدريجات العداد
        paint.shader = null
        paint.strokeWidth = 2 * dp
        val lit = (progress * 48).toInt()
        for (i in 0 until 48) {
            paint.color = if (i < lit) green else Color.argb(50, 255, 255, 255)
            canvas.save()
            canvas.rotate(i * 7.5f, cx, cy)
            canvas.drawLine(cx, 2 * dp, cx, 7 * dp, paint)
            canvas.restore()
        }

        // المذنّب الدوّار مع توهج
        matrixShader.setRotate(progress * 720f - 90f, cx, cy)
        sweep?.setLocalMatrix(matrixShader)
        paint.color = Color.WHITE
        paint.shader = sweep
        paint.alpha = 70
        paint.strokeWidth = 12 * dp
        canvas.drawOval(oval, paint)
        paint.alpha = 255
        paint.strokeWidth = 4 * dp
        canvas.drawOval(oval, paint)
    }
}
