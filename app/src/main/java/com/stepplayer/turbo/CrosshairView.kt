package com.stepplayer.turbo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/** رسم المؤشر بخمسة أشكال مع حد أسود بسمك 1dp ليبقى واضحاً فوق الخلفيات الفاتحة. */
class CrosshairView(context: Context) : View(context) {
    var color = Palette.RED
    var shape = CROSS_DOT
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        val stroke = (width / 16f).coerceAtLeast(2f)
        draw(canvas, stroke, dp, Color.BLACK)
        draw(canvas, stroke, 0f, color)
    }

    private fun draw(canvas: Canvas, stroke: Float, outline: Float, tint: Int) {
        val cx = width / 2f
        val cy = height / 2f
        val half = width / 2f - stroke - dp
        val gap = half * 0.35f
        paint.color = tint
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke + outline * 2
        if (shape == CROSS_DOT || shape == CROSS) {
            canvas.drawLine(cx - half, cy, cx - gap, cy, paint)
            canvas.drawLine(cx + gap, cy, cx + half, cy, paint)
            canvas.drawLine(cx, cy - half, cx, cy - gap, paint)
            canvas.drawLine(cx, cy + gap, cx, cy + half, paint)
        }
        if (shape == CIRCLE_DOT) canvas.drawCircle(cx, cy, half * 0.8f, paint)
        if (shape == CHEVRON) {
            // رأس السهم عند نقطة التصويب تماماً
            path.reset()
            path.moveTo(cx - half * 0.7f, cy + half * 0.6f)
            path.lineTo(cx, cy)
            path.lineTo(cx + half * 0.7f, cy + half * 0.6f)
            canvas.drawPath(path, paint)
        }
        paint.style = Paint.Style.FILL
        val dot = when (shape) {
            CROSS_DOT, CIRCLE_DOT -> stroke * 0.8f
            DOT -> (width / 9f).coerceAtLeast(3f)
            else -> 0f
        }
        if (dot > 0f) canvas.drawCircle(cx, cy, dot + outline, paint)
    }

    companion object {
        const val CROSS_DOT = 0
        const val DOT = 1
        const val CROSS = 2
        const val CIRCLE_DOT = 3
        const val CHEVRON = 4
    }
}
