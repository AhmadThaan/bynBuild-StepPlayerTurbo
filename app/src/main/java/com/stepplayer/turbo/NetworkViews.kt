package com.stepplayer.turbo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** رادار: كل نقطة خادم مقاس، وبعدها عن المركز يمثل زمن استجابته الحقيقي. */
class RadarView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blips = linkedMapOf<String, Long>()
    private var angle = 0f
    private val spin = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 3000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            angle = it.animatedValue as Float
            invalidate()
        }
    }

    fun setBlip(name: String, latency: Long?) {
        if (latency == null) blips.remove(name) else blips[name] = latency
        invalidate()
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
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) / 2f - 8 * dp
        if (radius <= 0f) return
        val primary = Palette.primary(context)

        paint.shader = SweepGradient(cx, cy, 0, (primary and 0x00FFFFFF) or (0x99 shl 24))
        paint.style = Paint.Style.FILL
        canvas.save()
        canvas.rotate(angle, cx, cy)
        canvas.drawCircle(cx, cy, radius, paint)
        canvas.restore()

        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp
        paint.color = (primary and 0x00FFFFFF) or (0x77 shl 24)
        for (i in 1..3) canvas.drawCircle(cx, cy, radius * i / 3f, paint)
        canvas.drawLine(cx - radius, cy, cx + radius, cy, paint)
        canvas.drawLine(cx, cy - radius, cx, cy + radius, paint)

        paint.style = Paint.Style.FILL
        paint.textSize = 10 * dp
        paint.textAlign = Paint.Align.CENTER
        blips.entries.forEachIndexed { i, (name, latency) ->
            val theta = Math.toRadians(35.0 + i * 100.0)
            val distance = radius * (latency / 300f).coerceIn(0.15f, 0.95f)
            val x = cx + (cos(theta) * distance).toFloat()
            val y = cy + (sin(theta) * distance).toFloat()
            paint.color = Palette.CYAN
            canvas.drawCircle(x, y, 5 * dp, paint)
            paint.color = 0xFFFFF4F6.toInt()
            canvas.drawText("$name ${latency}ms", x, y - 9 * dp, paint)
        }
    }
}

/** رسم بياني حي لآخر 60 قياس. الخانة الحمراء تعني فشل الاتصال. */
class PingGraphView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val samples = ArrayDeque<Long?>()

    fun add(value: Long?) {
        samples.addLast(value)
        if (samples.size > 60) samples.removeFirst()
        invalidate()
    }

    fun clear() {
        samples.clear()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val top = maxOf(100L, samples.filterNotNull().maxOrNull() ?: 0L)
        val peak = (ceil(top / 50.0) * 50).toFloat()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp
        paint.color = 0x33FFFFFF
        for (i in 0..4) canvas.drawLine(0f, h * i / 4f, w, h * i / 4f, paint)

        val step = w / 59f
        path.reset()
        var drawing = false
        samples.forEachIndexed { i, value ->
            val x = i * step
            if (value == null) {
                drawing = false
                paint.color = Palette.RED
                paint.strokeWidth = 3 * dp
                canvas.drawLine(x, h * 0.75f, x, h, paint)
            } else {
                val y = h - (value / peak) * (h - 6 * dp) - 3 * dp
                if (drawing) path.lineTo(x, y) else path.moveTo(x, y)
                drawing = true
                paint.style = Paint.Style.FILL
                paint.color = Palette.CYAN
                canvas.drawCircle(x, y, 2 * dp, paint)
                paint.style = Paint.Style.STROKE
            }
        }
        paint.color = Palette.GOLD
        paint.strokeWidth = 2 * dp
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
        paint.color = 0xFF9D93B5.toInt()
        paint.textSize = 10 * dp
        canvas.drawText("${peak.toInt()} ms", 4 * dp, 12 * dp, paint)
    }
}

/** عداد سرعة بإبرة. يتوسع المقياس إذا تجاوزت السرعة نهايته. */
class SpeedometerView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private var shown = 0f
    private var value: Double? = null
    private var limit = 100f
    private var animator: ValueAnimator? = null

    fun setSpeed(mbps: Double?) {
        value = mbps
        val target = mbps?.toFloat() ?: 0f
        limit = when {
            target > 500f -> 1000f
            target > 100f -> 500f
            else -> 100f
        }
        animator?.cancel()
        animator = ValueAnimator.ofFloat(shown, target).apply {
            duration = 350
            addUpdateListener {
                shown = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f + 10 * dp
        val radius = min(width, height) / 2f - 16 * dp
        if (radius <= 0f) return
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        val fraction = (shown / limit).coerceIn(0f, 1f)

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.BUTT
        paint.strokeWidth = 14 * dp
        paint.color = 0xFF2A1F38.toInt()
        canvas.drawArc(oval, 150f, 240f, false, paint)
        paint.color = Palette.primary(context)
        canvas.drawArc(oval, 150f, 240f * fraction, false, paint)

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 10 * dp
        paint.color = 0xFF9D93B5.toInt()
        for (i in 0..5) {
            val theta = Math.toRadians(150.0 + i * 48.0)
            val r = radius - 24 * dp
            canvas.drawText(
                "${(limit * i / 5).toInt()}",
                cx + (cos(theta) * r).toFloat(), cy + (sin(theta) * r).toFloat(), paint
            )
        }

        val theta = Math.toRadians(150.0 + 240.0 * fraction)
        paint.color = Palette.GOLD
        paint.strokeWidth = 4 * dp
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(
            cx, cy, cx + (cos(theta) * radius * 0.65).toFloat(), cy + (sin(theta) * radius * 0.65).toFloat(), paint
        )
        canvas.drawCircle(cx, cy, 8 * dp, paint)

        paint.color = 0xFFFFF4F6.toInt()
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        paint.textSize = 26 * dp
        val text = value?.let { "%.2f".format(Locale.US, it) } ?: "—"
        canvas.drawText(text, cx, cy + radius * 0.55f, paint)
        paint.textSize = 12 * dp
        canvas.drawText("Mbps", cx, cy + radius * 0.55f + 16 * dp, paint)
        paint.typeface = Typeface.DEFAULT
    }
}
