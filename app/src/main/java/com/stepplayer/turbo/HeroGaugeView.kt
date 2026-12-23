package com.stepplayer.turbo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/** عداد دائري مجسم ومضيء لنسبة الجاهزية. */
class HeroGaugeView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private var shown = 0f
    private var target = -1
    private var color = Palette.OK
    private var scanning = false
    private var animator: ValueAnimator? = null

    fun show(score: Int, newColor: Int) {
        if (color != newColor) {
            color = newColor
            invalidate()
        }
        if (score == target) return
        target = score
        contentDescription = "$score%"
        animator?.cancel()
        animator = ValueAnimator.ofFloat(shown, score.toFloat()).apply {
            duration = 1100
            addUpdateListener {
                shown = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    /** أثناء التنظيف يدور القوس دون عرض رقم، ثم يصعد العداد من الصفر إلى القراءة الجديدة. */
    fun setScanning(value: Boolean) {
        scanning = value
        if (value) {
            animator?.cancel()
            shown = 0f
            target = -1
        }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val size = min(width, height).toFloat()
        if (size <= 0f) return
        val cx = width / 2f
        val cy = height / 2f - size * 0.02f
        val outer = size * 0.46f
        val radius = size * 0.37f
        val stroke = size * 0.09f

        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = 0x66000000
        canvas.drawCircle(cx, cy + size * 0.04f, outer, paint)
        // حافة معدنية ثم قرص غائر
        paint.color = -1
        paint.shader = LinearGradient(
            cx - outer, cy - outer, cx + outer, cy + outer,
            0xFF5A4A78.toInt(), 0xFF0B0814.toInt(), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, outer, paint)
        paint.shader = RadialGradient(
            cx - radius * 0.35f, cy - radius * 0.45f, radius * 1.8f,
            0xFF2D2145.toInt(), 0xFF08060F.toInt(), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, outer * 0.93f, paint)

        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = stroke
        paint.color = 0xFF1B1429.toInt()
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(oval, 0f, 360f, false, paint)

        val start: Float
        val sweep: Float
        if (scanning) {
            start = (SystemClock.uptimeMillis() % 900L) * 0.4f
            sweep = 100f
        } else {
            start = -90f
            sweep = 3.6f * shown
        }
        for ((width, alpha) in GLOW) {
            paint.strokeWidth = stroke * width
            paint.color = (color and 0x00FFFFFF) or (alpha shl 24)
            canvas.drawArc(oval, start, sweep, false, paint)
        }
        // لمعة بيضاء رفيعة تعطي إحساس التجسيم
        paint.strokeWidth = stroke * 0.22f
        paint.color = 0x88FFFFFF.toInt()
        canvas.drawArc(oval, start, sweep, false, paint)

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        paint.textSize = size * 0.22f
        paint.color = -1
        paint.setShadowLayer(size * 0.07f, 0f, 0f, color)
        val text = if (scanning) "•••" else "${Math.round(shown)}%"
        canvas.drawText(text, cx, cy + size * 0.075f, paint)
        paint.clearShadowLayer()
        if (scanning) postInvalidateOnAnimation()
    }

    private companion object {
        /** (سماكة نسبية، شفافية) من التوهج الخارجي إلى قلب القوس. */
        val GLOW = listOf(2.1f to 30, 1.55f to 60, 1f to 255)
    }
}
