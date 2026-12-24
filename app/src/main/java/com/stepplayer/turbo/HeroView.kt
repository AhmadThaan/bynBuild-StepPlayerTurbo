package com.stepplayer.turbo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** شخصية XP البارزة: طفو وتنفس فوق توهج دائري ناري. */
class HeroView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private val dp = resources.displayMetrics.density
    private val hero = BitmapFactory.decodeResource(
        resources, R.drawable.xp_hero, BitmapFactory.Options().apply { inScaled = false }
    )

    // ظل ضبابي لحدود الشخصية يُصنع مرة واحدة من نسخة مصغرة ثم يلوَّن حسب الحالة
    private val glowOffset = IntArray(2)
    private val glow = android.graphics.Bitmap.createScaledBitmap(hero, 150, 150, true).extractAlpha(
        Paint().apply { maskFilter = BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL) }, glowOffset
    )

    private val image = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val aura = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val glowBox = RectF()

    private var level = 0
    private var boosting = false

    private val clock = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { invalidate() }
    }

    /** الحالة تغيّر شدة النبض والاهتزاز، أما ألوان التوهج فنارية دائماً. */
    fun setState(newLevel: Int) {
        level = newLevel
        invalidate()
    }

    fun setBoosting(value: Boolean) {
        boosting = value
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) {
            clock.start()
        } else {
            clock.cancel()
        }
    }

    override fun onDetachedFromWindow() {
        clock.cancel()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        springTouch(this, event)
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val time = SystemClock.uptimeMillis()
        val float = sin(time % 3200L / 3200.0 * 2 * PI).toFloat()
        // البرتقالي والأحمر ينبضان أسرع من الأخضر
        val period = if (level == 0) 3000L else if (level == 1) 1300L else 800L
        val pulse = (sin(time % period / period.toDouble() * 2 * PI).toFloat() + 1f) / 2f
        val strength = if (boosting) 1f else 0.6f + 0.25f * pulse

        // توهج دائري ناعم خلف الشخصية مباشرة
        val auraRadius = min(w, h) * 0.56f
        aura.shader = RadialGradient(
            w / 2f, h * 0.45f, auraRadius,
            intArrayOf(withAlpha(FIRE, (175 * strength).toInt()), withAlpha(CRIMSON, (105 * strength).toInt()), withAlpha(CRIMSON, 0)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(w / 2f, h * 0.45f, auraRadius, aura)

        // التنفس والطفو، مع اهتزاز خفيف متقطع في الحالة الحمراء
        val side = min(h * 0.95f, w * 1.2f) * (1f + 0.012f * float)
        val shake = if (level == 2 && !boosting && time % 2200L < 450L) sin(time / 18.0).toFloat() * 2.2f * dp else 0f
        val left = (w - side) / 2f + shake
        val bottom = h - 2 * dp + (float - 1f) * 2.5f * dp
        box.set(left, bottom - side, left + side, bottom)

        val scale = side / 150f
        glowBox.set(
            box.left + glowOffset[0] * scale, box.top + glowOffset[1] * scale,
            box.left + (glowOffset[0] + glow.width) * scale, box.top + (glowOffset[1] + glow.height) * scale
        )
        glowPaint.color = withAlpha(CRIMSON, (170 * strength).toInt())
        canvas.drawBitmap(glow, null, glowBox, glowPaint)

        canvas.drawBitmap(hero, null, box, image)
    }

    private fun withAlpha(value: Int, alpha: Int) = (value and 0x00FFFFFF) or (alpha shl 24)

    private companion object {
        const val FIRE = 0xFFFF7A00.toInt()
        const val CRIMSON = 0xFFFF3B5C.toInt()
    }
}
