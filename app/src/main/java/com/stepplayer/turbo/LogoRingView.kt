package com.stepplayer.turbo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** الشعار داخل إطار نيون مربع مستدير، يدور وينبض ويتوهج عند اللمس. */
class LogoRingView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private val logo = BitmapFactory.decodeResource(
        resources, R.drawable.logo_xp, BitmapFactory.Options().apply { inScaled = false }
    )
    private val bitmapShader = BitmapShader(logo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    private val bitmapMatrix = Matrix()
    private val sweepMatrix = Matrix()
    private var sweep: SweepGradient? = null
    private val box = RectF()
    private val frame = RectF()
    private val image = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var phase = 0f
    private var flash = 0f

    private val spin = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2600
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    /** اهتزاز وتوهج عند الضغط على أزرار التيربو أو لمس الشعار. */
    fun kick() {
        ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 700
            addUpdateListener {
                flash = it.animatedValue as Float
                rotation = sin(flash * 30f) * flash * 4f
            }
            start()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) kick()
        return super.onTouchEvent(event)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        spin.start()
    }

    override fun onDetachedFromWindow() {
        spin.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val size = min(w, h).toFloat()
        val pad = size * 0.09f
        val cx = w / 2f
        val cy = h / 2f
        box.set(cx - size / 2f + pad, cy - size / 2f + pad, cx + size / 2f - pad, cy + size / 2f - pad)
        val primary = Palette.primary(context)
        sweep = SweepGradient(
            cx, cy,
            intArrayOf(primary, Palette.GOLD, Palette.CYAN, primary), null
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (box.width() <= 0f) return
        val size = min(width, height).toFloat()
        val radius = box.width() * 0.13f

        val scale = box.width() / min(logo.width, logo.height)
        bitmapMatrix.setScale(scale, scale)
        bitmapMatrix.postTranslate(box.left, box.top)
        bitmapShader.setLocalMatrix(bitmapMatrix)
        image.shader = bitmapShader
        canvas.drawRoundRect(box, radius, radius, image)

        sweepMatrix.setRotate(phase * 360f, box.centerX(), box.centerY())
        sweep?.setLocalMatrix(sweepMatrix)
        ring.shader = sweep
        val pulse = (sin(phase * 2 * PI).toFloat() + 1f) / 2f
        val grow = size * 0.025f
        frame.set(box.left - grow, box.top - grow, box.right + grow, box.bottom + grow)
        ring.alpha = (35 + 45 * pulse + 130 * flash).toInt().coerceAtMost(255)
        ring.strokeWidth = size * 0.085f
        canvas.drawRoundRect(frame, radius + grow, radius + grow, ring)
        ring.alpha = 255
        ring.strokeWidth = size * 0.028f
        canvas.drawRoundRect(frame, radius + grow, radius + grow, ring)
    }
}
