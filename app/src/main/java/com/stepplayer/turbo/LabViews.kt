package com.stepplayer.turbo

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** ألوان المختبر النيونية. */
private const val PINK = 0xFFFF2E63.toInt()
private const val ORANGE = 0xFFFF8C00.toInt()
private const val CYAN = 0xFF00F0FF.toInt()

/** ساحة لمس بشبكة تقنية ودوائر رادار، مع موجات وشرر عند اللمس. */
abstract class PadView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    protected val dp = resources.displayMetrics.density
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private class Burst(val x: Float, val y: Float, val color: Int, val start: Long, val angles: FloatArray)
    private val bursts = mutableListOf<Burst>()

    var message: String = ""
        set(value) {
            field = value
            invalidate()
        }

    fun burst(x: Float, y: Float, color: Int) {
        val angles = FloatArray(10) { Random.nextFloat() * 6.283f }
        bursts.add(Burst(x, y, color, SystemClock.uptimeMillis(), angles))
        if (bursts.size > 12) bursts.removeAt(0)
        invalidate()
    }

    protected open fun drawContent(canvas: Canvas) = Unit

    final override fun onDraw(canvas: Canvas) {
        drawArena(canvas)
        drawContent(canvas)
        drawBursts(canvas)
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 14 * resources.displayMetrics.scaledDensity
        paint.color = 0xFFFFF4F6.toInt()
        message.split("\n").forEachIndexed { i, line ->
            canvas.drawText(line, width / 2f, 28 * dp + i * 20 * dp, paint)
        }
    }

    private fun drawArena(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        paint.style = Paint.Style.FILL
        paint.color = 0xF00D0A16.toInt()
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp
        paint.color = 0x2200F0FF
        var x = w % (24 * dp) / 2
        while (x < w) {
            canvas.drawLine(x, 0f, x, h, paint)
            x += 24 * dp
        }
        var y = h % (24 * dp) / 2
        while (y < h) {
            canvas.drawLine(0f, y, w, y, paint)
            y += 24 * dp
        }
        paint.color = 0x33FF2E63
        for (i in 1..3) canvas.drawCircle(w / 2, h / 2, min(w, h) * i / 6.5f, paint)
        canvas.drawLine(w / 2, 0f, w / 2, h, paint)
        canvas.drawLine(0f, h / 2, w, h / 2, paint)
        paint.strokeWidth = 1.5f * dp
        paint.color = CYAN
        canvas.drawRect(dp, dp, w - dp, h - dp, paint)
    }

    private fun drawBursts(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        bursts.removeAll { now - it.start >= BURST }
        for (b in bursts) {
            val t = (now - b.start) / BURST.toFloat()
            val alpha = ((1 - t) * 255).toInt()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3 * dp * (1 - t) + dp
            paint.color = b.color and 0x00FFFFFF or (alpha shl 24)
            canvas.drawCircle(b.x, b.y, 12 * dp + 46 * dp * t, paint)
            paint.style = Paint.Style.FILL
            for (angle in b.angles) {
                val distance = 16 * dp + 56 * dp * t
                canvas.drawCircle(b.x + cos(angle) * distance, b.y + sin(angle) * distance, 3 * dp * (1 - t), paint)
            }
        }
        if (bursts.isNotEmpty()) postInvalidateOnAnimation()
    }

    protected fun glow(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int) {
        paint.style = Paint.Style.FILL
        for ((scale, alpha) in listOf(1.5f to 40, 1.22f to 80, 1f to 230)) {
            paint.color = color and 0x00FFFFFF or (alpha shl 24)
            canvas.drawCircle(x, y, radius * scale, paint)
        }
    }

    protected fun holdScroll() = parent.requestDisallowInterceptTouchEvent(true)

    private companion object {
        const val BURST = 450L
    }
}

/** هدف يظهر في مكان عشوائي، ويقاس زمن لمسه منذ رسمه على الشاشة. */
class ReactionView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : PadView(context, attrs) {
    var onHit: (Long) -> Unit = {}
    var onEarly: () -> Unit = {}
    var onMiss: () -> Unit = {}
    var onTouched: () -> Unit = {}

    private var waiting = false
    private var targetX = 0f
    private var targetY = 0f
    private var visible = false
    private var shownAt = 0L
    private val radius = 30 * dp

    private val show = Runnable {
        if (width == 0) return@Runnable
        val edge = radius * 1.5f
        targetX = edge + Random.nextFloat() * (width - 2 * edge)
        targetY = edge + Random.nextFloat() * (height - 2 * edge)
        waiting = false
        visible = true
        shownAt = 0L
        message = ""
    }

    fun next() {
        stop()
        waiting = true
        postDelayed(show, Random.nextLong(600, 2000))
    }

    fun stop() {
        removeCallbacks(show)
        waiting = false
        visible = false
        invalidate()
    }

    override fun drawContent(canvas: Canvas) {
        if (!visible) return
        if (shownAt == 0L) shownAt = SystemClock.elapsedRealtime()
        glow(canvas, targetX, targetY, radius, PINK)
        paint.color = ORANGE
        canvas.drawCircle(targetX, targetY, radius * 0.3f, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_DOWN) return true
        holdScroll()
        if (!waiting && !visible) return true
        burst(event.x, event.y, if (visible) CYAN else PINK)
        onTouched()
        if (visible && shownAt > 0L && hypot(event.x - targetX, event.y - targetY) <= radius * 1.3f) {
            val time = SystemClock.elapsedRealtime() - shownAt
            stop()
            onHit(time)
        } else if (waiting) {
            onEarly()
        } else {
            onMiss()
        }
        return true
    }
}

/** يعدّ كل إصبع يلمس المساحة خلال 5 ثوانٍ تبدأ من أول لمسة. */
class CpsView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : PadView(context, attrs) {
    var onFinish: (Int) -> Unit = {}
    var onTouched: () -> Unit = {}
    var progress: (Int, Long) -> String = { _, _ -> "" }
    var idle = ""

    private var taps = 0
    private var startedAt = 0L
    private var lockedUntil = 0L
    private var lastX = -1f
    private var lastY = -1f

    private val tick = object : Runnable {
        override fun run() {
            val left = DURATION - (SystemClock.elapsedRealtime() - startedAt)
            if (left <= 0) {
                startedAt = 0L
                lockedUntil = SystemClock.elapsedRealtime() + 1500
                onFinish(taps)
            } else {
                message = progress(taps, left)
                postDelayed(this, 50)
            }
        }
    }

    fun reset() {
        removeCallbacks(tick)
        startedAt = 0L
        taps = 0
        lastX = -1f
        message = idle
    }

    override fun drawContent(canvas: Canvas) {
        if (lastX >= 0 && startedAt > 0) glow(canvas, lastX, lastY, 18 * dp, ORANGE)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_POINTER_DOWN) return true
        holdScroll()
        val now = SystemClock.elapsedRealtime()
        if (now < lockedUntil) return true
        lastX = event.getX(event.actionIndex)
        lastY = event.getY(event.actionIndex)
        if (startedAt == 0L) {
            startedAt = now
            taps = 1
            tick.run()
        } else if (now - startedAt < DURATION) {
            taps++
        }
        burst(lastX, lastY, ORANGE)
        onTouched()
        return true
    }

    private companion object {
        const val DURATION = 5000L
    }
}

/** دائرة متوهجة تحت كل إصبع ملامس في اللحظة نفسها. */
class MultiTouchView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : PadView(context, attrs) {
    var onCount: (Int) -> Unit = {}
    var onTouched: () -> Unit = {}
    private val points = mutableListOf<Pair<Float, Float>>()
    private val colors = intArrayOf(PINK, CYAN, ORANGE, 0xFF2BFF9A.toInt(), 0xFFFFFF00.toInt())

    fun reset() {
        points.clear()
        invalidate()
    }

    override fun drawContent(canvas: Canvas) {
        val radius = min(34 * dp, width / 10f)
        points.forEachIndexed { i, (x, y) -> glow(canvas, x, y, radius, colors[i % colors.size]) }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        holdScroll()
        points.clear()
        val action = event.actionMasked
        if (action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL) {
            for (i in 0 until event.pointerCount) {
                if (action == MotionEvent.ACTION_POINTER_UP && i == event.actionIndex) continue
                points.add(event.getX(i) to event.getY(i))
            }
        }
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            val i = event.actionIndex
            burst(event.getX(i), event.getY(i), colors[(points.size - 1).coerceAtLeast(0) % colors.size])
            onTouched()
        }
        onCount(points.size)
        invalidate()
        return true
    }
}

/** رادار دائري بزوايا وتوهج وذيل حركة: موضع النقطة هو زاوية الإمالة من قراءات الجيروسكوب. */
class GyroRadarView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var x01 = 0f
    private var y01 = 0f
    /** مواضع حديثة: x و y والوقت. */
    private val trail = ArrayDeque<Triple<Float, Float, Long>>()

    /** القيمتان من -1 إلى 1. */
    fun move(x: Float, y: Float) {
        val length = hypot(x, y)
        x01 = if (length > 1f) x / length else x
        y01 = if (length > 1f) y / length else y
        trail.addLast(Triple(x01, y01, SystemClock.uptimeMillis()))
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(cx, cy) - 20 * dp
        if (r <= 0) return
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(cx, cy, r, 0x55FF2E63, 0x1100F0FF, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp
        paint.color = 0x6600F0FF
        for (i in 1..3) canvas.drawCircle(cx, cy, r * i / 3f, paint)
        canvas.drawLine(cx - r, cy, cx + r, cy, paint)
        canvas.drawLine(cx, cy - r, cx, cy + r, paint)
        for (degrees in 0 until 360 step 15) {
            val a = Math.toRadians(degrees.toDouble()).toFloat()
            val inner = if (degrees % 45 == 0) r - 9 * dp else r - 4 * dp
            canvas.drawLine(cx + sin(a) * inner, cy - cos(a) * inner, cx + sin(a) * r, cy - cos(a) * r, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = ORANGE
        paint.textSize = 10 * resources.displayMetrics.scaledDensity
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("0°", cx, cy - r - 6 * dp, paint)
        canvas.drawText("180°", cx, cy + r + 14 * dp, paint)
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("90°", cx + r + 4 * dp, cy + 4 * dp, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("270°", cx - r - 4 * dp, cy + 4 * dp, paint)

        val now = SystemClock.uptimeMillis()
        while (trail.isNotEmpty() && now - trail.first().third > TRAIL) trail.removeFirst()
        for ((x, y, time) in trail) {
            val life = 1f - (now - time) / TRAIL.toFloat()
            paint.color = 0x00F0FF or ((life * 120).toInt() shl 24)
            canvas.drawCircle(cx + x * r, cy + y * r, 6 * dp * life, paint)
        }
        val px = cx + x01 * r
        val py = cy + y01 * r
        paint.shader = RadialGradient(px, py, 22 * dp, 0xCCFF2E63.toInt(), 0x00FF2E63, Shader.TileMode.CLAMP)
        canvas.drawCircle(px, py, 22 * dp, paint)
        paint.shader = null
        paint.color = PINK
        canvas.drawCircle(px, py, 7 * dp, paint)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(px, py, 2.5f * dp, paint)
    }

    private companion object {
        const val TRAIL = 450L
    }
}
