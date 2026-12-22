package com.stepplayer.turbo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** الشعار داخل حلقة نيون دوّارة مع توهج نابض. */
class LogoRingView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private val logo = BitmapFactory.decodeResource(
        resources, R.drawable.logo_xp, BitmapFactory.Options().apply { inScaled = false }
    )
    private val shader = BitmapShader(logo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    private val matrix2 = Matrix()
    private val oval = RectF()
    private val image = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private var flash = 0f

    private val spin = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2400
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    /** اهتزاز وتوهج عند الضغط على أزرار التيربو. */
    fun kick() {
        ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 700
            addUpdateListener {
                flash = it.animatedValue as Float
                translationX = sin(flash * 30f) * flash * 6f * resources.displayMetrics.density
            }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        spin.start()
    }

    override fun onDetachedFromWindow() {
        spin.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val size = min(width, height).toFloat()
        if (size <= 0f) return
        val cx = width / 2f
        val cy = height / 2f
        val primary = Palette.primary(context)
        val gold = Palette.secondary(context)

        val pulse = (sin(phase * 2 * PI).toFloat() + 1f) / 2f
        val strength = (90 + 80 * pulse + 85 * flash).toInt().coerceAtMost(255)
        glow.shader = RadialGradient(
            cx, cy, size / 2f,
            intArrayOf((primary and 0x00FFFFFF) or (strength shl 24), primary and 0x00FFFFFF),
            floatArrayOf(0.6f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, size / 2f, glow)

        val radius = size * 0.36f
        disc.color = 0xFF150E24.toInt()
        canvas.drawCircle(cx, cy, radius, disc)
        val scale = radius * 2f / min(logo.width, logo.height)
        matrix2.setScale(scale, scale)
        matrix2.postTranslate(cx - logo.width * scale / 2f, cy - logo.height * scale / 2f)
        shader.setLocalMatrix(matrix2)
        image.shader = shader
        canvas.drawCircle(cx, cy, radius, image)

        val outer = size * 0.43f
        oval.set(cx - outer, cy - outer, cx + outer, cy + outer)
        ring.strokeWidth = size * 0.028f
        val angle = phase * 360f
        for (i in 0 until 3) {
            ring.color = if (i == 1) gold else primary
            canvas.drawArc(oval, angle + i * 120f, 72f + 20f * flash, false, ring)
        }
        val inner = size * 0.392f
        oval.set(cx - inner, cy - inner, cx + inner, cy + inner)
        ring.strokeWidth = size * 0.012f
        ring.color = gold
        for (i in 0 until 8) canvas.drawArc(oval, -angle + i * 45f, 14f, false, ring)
    }
}
