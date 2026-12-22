package com.stepplayer.turbo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

class CrosshairView(context: Context) : View(context) {
    var color = Palette.RED
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val half = width / 2f - 2f
        val gap = half * 0.35f
        paint.color = color
        paint.strokeWidth = (width / 16f).coerceAtLeast(2f)
        canvas.drawLine(cx - half, cy, cx - gap, cy, paint)
        canvas.drawLine(cx + gap, cy, cx + half, cy, paint)
        canvas.drawLine(cx, cy - half, cx, cy - gap, paint)
        canvas.drawLine(cx, cy + gap, cx, cy + half, paint)
        canvas.drawCircle(cx, cy, paint.strokeWidth * 0.8f, paint)
    }
}
