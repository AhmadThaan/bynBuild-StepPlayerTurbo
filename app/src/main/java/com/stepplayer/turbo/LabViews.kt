package com.stepplayer.turbo

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.min
import kotlin.random.Random

/** ألوان المختبر النيونية. */
private const val PINK = 0xFFFF2E63.toInt()
private const val ORANGE = 0xFFFF8C00.toInt()
private const val CYAN = 0xFF00F0FF.toInt()

/** مساحة لمس مظلمة بإطار نيوني؛ تمنع التمرير من خطف اللمسات. */
abstract class PadView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    protected val dp = resources.displayMetrics.density
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    var message: String = ""
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = 0xF00D0A16.toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f * dp
        paint.color = CYAN
        canvas.drawRect(dp, dp, width - dp, height - dp, paint)
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 14 * resources.displayMetrics.scaledDensity
        paint.color = 0xFFFFF4F6.toInt()
        message.split("\n").forEachIndexed { i, line ->
            canvas.drawText(line, width / 2f, 28 * dp + i * 20 * dp, paint)
        }
    }

    protected fun glow(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int) {
        paint.style = Paint.Style.FILL
        for ((scale, alpha) in listOf(1.5f to 40, 1.22f to 80, 1f to 230)) {
            paint.color = color and 0x00FFFFFF or (alpha shl 24)
            canvas.drawCircle(x, y, radius * scale, paint)
        }
    }

    protected fun holdScroll() = parent.requestDisallowInterceptTouchEvent(true)
}

/** هدف يظهر في مكان عشوائي، ويقاس زمن لمسه منذ رسمه على الشاشة. */
class ReactionView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : PadView(context, attrs) {
    var onHit: (Long) -> Unit = {}
    var onEarly: () -> Unit = {}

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

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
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
        if (visible && shownAt > 0L && hypot(event.x - targetX, event.y - targetY) <= radius * 1.3f) {
            val time = SystemClock.elapsedRealtime() - shownAt
            stop()
            onHit(time)
        } else if (waiting) {
            onEarly()
        }
        return true
    }
}

/** يعدّ كل إصبع يلمس المساحة خلال 5 ثوانٍ تبدأ من أول لمسة. */
class CpsView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : PadView(context, attrs) {
    var onFinish: (Int) -> Unit = {}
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

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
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
        invalidate()
        return true
    }

    private companion object {
        const val DURATION = 5000L
    }
}

/** دائرة متوهجة تحت كل إصبع ملامس في اللحظة نفسها. */
class MultiTouchView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : PadView(context, attrs) {
    var onCount: (Int) -> Unit = {}
    private val points = mutableListOf<Pair<Float, Float>>()
    private val colors = intArrayOf(PINK, CYAN, ORANGE, 0xFF2BFF9A.toInt(), 0xFFFFFF00.toInt())

    fun reset() {
        points.clear()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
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
        onCount(points.size)
        invalidate()
        return true
    }
}

/** رادار دائري: موضع النقطة هو زاوية الإمالة المحسوبة من قراءات الجيروسكوب. */
class GyroRadarView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var x01 = 0f
    private var y01 = 0f

    /** القيمتان من -1 إلى 1. */
    fun move(x: Float, y: Float) {
        x01 = x
        y01 = y
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(cx, cy) - 10 * dp
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp
        paint.color = 0x6600F0FF
        for (i in 1..3) canvas.drawCircle(cx, cy, r * i / 3f, paint)
        canvas.drawLine(cx - r, cy, cx + r, cy, paint)
        canvas.drawLine(cx, cy - r, cx, cy + r, paint)
        var px = x01
        var py = y01
        val length = hypot(px, py)
        if (length > 1f) {
            px /= length
            py /= length
        }
        paint.style = Paint.Style.FILL
        paint.color = 0x55FF2E63
        canvas.drawCircle(cx + px * r, cy + py * r, 14 * dp, paint)
        paint.color = PINK
        canvas.drawCircle(cx + px * r, cy + py * r, 7 * dp, paint)
    }
}
