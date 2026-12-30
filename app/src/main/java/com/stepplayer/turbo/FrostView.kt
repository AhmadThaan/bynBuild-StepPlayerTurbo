package com.stepplayer.turbo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** بلورات ثلجية متساقطة وبخار بارد صاعد أثناء التبريد. */
class FrostView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private val flakes = List(38) { floatArrayOf(Random.nextFloat(), Random.nextFloat(), 0.4f + Random.nextFloat()) }
    private val puffs = List(12) { floatArrayOf(Random.nextFloat(), Random.nextFloat(), 0.6f + Random.nextFloat()) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val vapor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, 0x66CFF6FF, 0x00CFF6FF, Shader.TileMode.CLAMP)
    }
    private var time = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 3500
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
        canvas.drawColor(0x2200E5FF)
        puffs.forEach { puff ->
            val life = (time + puff[1]) % 1f
            val x = puff[0] * width + sin((life + puff[1]) * 6.283f) * 24 * dp
            val y = height * (1.05f - life * 0.55f)
            val size = (30 + 60 * life) * dp * puff[2]
            vapor.alpha = (sin(life * 3.1416f) * 255).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.translate(x, y)
            canvas.scale(size, size)
            canvas.drawCircle(0f, 0f, 1f, vapor)
            canvas.restore()
        }
        paint.style = Paint.Style.STROKE
        paint.color = 0xCCE8FBFF.toInt()
        flakes.forEachIndexed { i, flake ->
            val fall = (flake[1] + time * (if (flake[2] > 0.9f) 2f else 1f)) % 1f
            val x = flake[0] * width + sin((time + flake[1]) * 6.283f) * 16 * dp
            paint.strokeWidth = 1.3f * dp
            crystal(canvas, paint, x, fall * height, 6.5f * dp * flake[2], time * 360f + i * 23f)
        }
    }

    companion object {
        /** بلورة سداسية بأذرع متفرعة. */
        fun crystal(canvas: Canvas, paint: Paint, x: Float, y: Float, r: Float, turn: Float) {
            for (i in 0 until 6) {
                val angle = Math.toRadians((turn + i * 60).toDouble())
                val dx = cos(angle).toFloat()
                val dy = sin(angle).toFloat()
                canvas.drawLine(x, y, x + dx * r, y + dy * r, paint)
                val bx = x + dx * r * 0.55f
                val by = y + dy * r * 0.55f
                for (side in intArrayOf(-50, 50)) {
                    val branch = angle + Math.toRadians(side.toDouble())
                    canvas.drawLine(
                        bx, by, bx + cos(branch).toFloat() * r * 0.32f, by + sin(branch).toFloat() * r * 0.32f, paint
                    )
                }
            }
        }
    }
}
