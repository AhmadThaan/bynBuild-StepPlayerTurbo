package com.stepplayer.turbo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/** حلقة تقدم رفيعة بشرطات تقنية لنسبة الجاهزية. */
class HeroGaugeView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private val matrix2 = Matrix()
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

    /** يعيد تشغيل صعود العداد عند القراءة التالية. */
    fun replay() {
        animator?.cancel()
        shown = 0f
        target = -1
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
        val cy = height / 2f
        val radius = size * 0.37f
        val stroke = size * 0.05f
        // الأخضر بتدرج زمردي، والبرتقالي والأحمر بتدرج ناري
        val end = when (color) {
            Palette.GOLD -> 0xFFFF7A00.toInt()
            Palette.RED -> 0xFFFF3B5C.toInt()
            else -> 0xFF00D180.toInt()
        }
        val start: Float
        val sweep: Float
        if (scanning) {
            start = (SystemClock.uptimeMillis() % 900L) * 0.4f
            sweep = 100f
        } else {
            start = -90f
            sweep = 3.6f * shown
        }

        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.BUTT
        // شرطات تقنية تضيء مع التقدم
        paint.strokeWidth = size * 0.012f
        for (i in 0 until TICKS) {
            val angle = i * 360f / TICKS
            val lit = ((angle - 90f - start + 720f) % 360f) <= sweep
            paint.color = if (lit) color else 0x40FFFFFF
            val long = i % 5 == 0
            canvas.save()
            canvas.rotate(angle, cx, cy)
            canvas.drawLine(cx, cy - size * 0.435f, cx, cy - size * (if (long) 0.49f else 0.47f), paint)
            canvas.restore()
        }
        paint.color = 0x33FFFFFF
        paint.strokeWidth = size * 0.008f
        canvas.drawCircle(cx, cy, size * 0.3f, paint)

        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        paint.color = 0xFF2A2238.toInt()
        paint.strokeWidth = stroke
        canvas.drawArc(oval, 0f, 360f, false, paint)

        paint.strokeCap = Paint.Cap.ROUND
        paint.color = (color and 0x00FFFFFF) or (45 shl 24)
        paint.strokeWidth = stroke * 2.6f
        canvas.drawArc(oval, start, sweep, false, paint)
        paint.color = -1
        val gradient = SweepGradient(cx, cy, intArrayOf(color, end, color), null)
        matrix2.setRotate(start, cx, cy)
        gradient.setLocalMatrix(matrix2)
        paint.shader = gradient
        paint.strokeWidth = stroke
        canvas.drawArc(oval, start, sweep, false, paint)
        paint.shader = null

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        paint.textSize = size * 0.21f
        paint.color = -1
        paint.setShadowLayer(size * 0.06f, 0f, 0f, color)
        val text = if (scanning) "•••" else "${Math.round(shown)}%"
        canvas.drawText(text, cx, cy - (paint.ascent() + paint.descent()) / 2f, paint)
        paint.clearShadowLayer()
        if (scanning) postInvalidateOnAnimation()
    }

    private companion object {
        const val TICKS = 60
    }
}
