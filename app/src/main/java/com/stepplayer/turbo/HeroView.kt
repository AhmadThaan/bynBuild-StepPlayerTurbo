package com.stepplayer.turbo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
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

/** شخصية XP البارزة: طفو وتنفس، حلقات هولوغرامية، هالة طاقة وخط مسح ضوئي. */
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
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val scan = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) }
    private val box = RectF()
    private val oval = RectF()
    private val glowBox = RectF()

    private var color = Palette.OK
    private var level = 0
    private var boosting = false
    private var spin = 0f
    private var speed = 1f
    private var lastFrame = 0L

    private val clock = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { step() }
    }

    fun setState(newColor: Int, newLevel: Int) {
        color = newColor
        level = newLevel
        invalidate()
    }

    fun setBoosting(value: Boolean) {
        boosting = value
    }

    private fun step() {
        val now = SystemClock.uptimeMillis()
        val delta = if (lastFrame == 0L) 0L else (now - lastFrame).coerceAtMost(50L)
        lastFrame = now
        speed += ((if (boosting) 6f else 1f) - speed) * 0.08f
        spin = (spin + delta * 0.045f * speed) % 360f
        invalidate()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) {
            lastFrame = 0L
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
        val strength = if (boosting) 1f else if (level == 0) 0.55f else 0.35f + 0.65f * pulse

        // هالة الطاقة
        val auraRadius = min(w, h) * 0.52f
        aura.shader = RadialGradient(
            w / 2f, h * 0.45f, auraRadius,
            (color and 0x00FFFFFF) or ((150 * strength).toInt() shl 24), color and 0x00FFFFFF,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(w / 2f, h * 0.45f, auraRadius, aura)

        drawRings(canvas, w, h, false)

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
        glowPaint.color = (color and 0x00FFFFFF) or ((255 * strength).toInt() shl 24)
        canvas.drawBitmap(glow, null, glowBox, glowPaint)

        val layer = canvas.saveLayer(0f, 0f, w, h, null)
        canvas.drawBitmap(hero, null, box, image)
        val scanY = box.top + box.height() * (time % 2600L / 2600f)
        val band = 14 * dp
        scan.shader = LinearGradient(
            0f, scanY - band, 0f, scanY + 2 * dp,
            color and 0x00FFFFFF, (color and 0x00FFFFFF) or (0xAA shl 24), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, scanY - band, w, scanY + 2 * dp, scan)
        if (boosting) {
            scan.shader = null
            scan.color = 0x44FFFFFF
            canvas.drawRect(0f, 0f, w, h, scan)
        }
        canvas.restoreToCount(layer)

        drawRings(canvas, w, h, true)
    }

    /** نصف الحلقة الخلفي يُرسم قبل الشخصية والأمامي بعدها فتبدو محيطة بها. */
    private fun drawRings(canvas: Canvas, w: Float, h: Float, front: Boolean) {
        RINGS.forEachIndexed { index, spec ->
            val (y, radiusX, tilt) = spec
            val rx = w * radiusX
            val ry = rx * 0.27f
            oval.set(w / 2f - rx, h * y - ry, w / 2f + rx, h * y + ry)
            val turn = spin * (if (index == 1) -1.6f else 1f + index * 0.3f)
            canvas.save()
            canvas.rotate(tilt, w / 2f, h * y)
            var angle = 0f
            while (angle < 360f) {
                val start = ((angle + turn) % 360f + 360f) % 360f
                val inFront = start < 180f
                if (inFront == front && (angle % 72f) < 48f) {
                    ring.color = (color and 0x00FFFFFF) or ((if (front) 0x33 else 0x22) shl 24)
                    ring.strokeWidth = 6 * dp
                    canvas.drawArc(oval, start, 8f, false, ring)
                    ring.color = (color and 0x00FFFFFF) or ((if (front) 0xEE else 0x77) shl 24)
                    ring.strokeWidth = 1.6f * dp
                    canvas.drawArc(oval, start, 8f, false, ring)
                }
                angle += 8f
            }
            canvas.restore()
        }
    }

    private companion object {
        /** (الارتفاع، نصف القطر الأفقي، الميل) كنسب من حجم العنصر. */
        val RINGS = listOf(
            Triple(0.30f, 0.40f, -14f), Triple(0.58f, 0.47f, 10f), Triple(0.80f, 0.43f, -6f)
        )
    }
}
