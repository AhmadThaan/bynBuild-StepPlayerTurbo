package com.stepplayer.turbo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.sin
import kotlin.random.Random

/** أنيميشن ثلج متساقط أثناء التبريد. */
class FrostView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private val flakes = List(60) { floatArrayOf(Random.nextFloat(), Random.nextFloat(), 0.4f + Random.nextFloat()) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private var time = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2500
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            time = it.animatedValue as Float
            invalidate()
        }
    }

    fun start() = animator.start()
    fun stop() = animator.cancel()

    override fun onDraw(canvas: Canvas) {
        val dp = resources.displayMetrics.density
        canvas.drawColor(0x3300E5FF)
        flakes.forEach { flake ->
            val x = flake[0] * width + sin((time + flake[1]) * 6.28f) * 14 * dp
            val y = ((flake[1] + time * flake[2]) % 1f) * height
            val r = 5 * dp * flake[2]
            paint.color = 0xCCE8FBFF.toInt()
            paint.strokeWidth = 1.4f * dp
            canvas.drawLine(x - r, y, x + r, y, paint)
            canvas.drawLine(x - r * 0.5f, y - r * 0.87f, x + r * 0.5f, y + r * 0.87f, paint)
            canvas.drawLine(x - r * 0.5f, y + r * 0.87f, x + r * 0.5f, y - r * 0.87f, paint)
        }
    }
}
