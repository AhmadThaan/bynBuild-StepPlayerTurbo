package com.stepplayer.turbo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** شاشة التحسين: رادار للذاكرة، ومقياس حرارة للتبريد، وحلقات طاقة حول أيقونة اللعبة للتيربو. */
class BoostOverlayView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    enum class Mode { RADAR, COOL, TURBO }

    private class Dot(val x: Float, val y: Float, val angle: Float, var hit: Long = 0L)

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private val clip = Path()
    private var mode = Mode.TURBO
    private var title = ""
    private var temperature: Float? = null
    private var freed = 0L
    private var available = 0L
    private var lines: List<String> = emptyList()
    private var names: List<String> = emptyList()
    private var dots: List<Dot> = emptyList()
    private var icon: Drawable? = null
    private var started = 0L
    private var revealed = 0L
    private var lockAt = 0L
    private var progressAtReveal = 0f
    private var locked = false
    private var shownLines = 0
    private var hapticStep = 0
    private var lastFrame = 0L
    private var spin = 0f
    private var running = false

    /** اهتزاز خفيف مع خطوات التيربو. */
    var onStep: (() -> Unit)? = null

    /** مرور شعاع الرادار على تطبيق. */
    var onHit: (() -> Unit)? = null

    /** وصول التيربو إلى 100%. */
    var onLock: (() -> Unit)? = null

    fun begin(newMode: Mode, newTitle: String, temp: Float?, gameIcon: Drawable?) {
        mode = newMode
        title = newTitle
        temperature = temp
        icon = gameIcon?.constantState?.newDrawable()?.mutate() ?: gameIcon
        freed = 0L
        available = 0L
        lines = emptyList()
        names = emptyList()
        dots = emptyList()
        shownLines = 0
        hapticStep = 0
        revealed = 0L
        lockAt = 0L
        progressAtReveal = 0f
        locked = false
        spin = 0f
        started = SystemClock.uptimeMillis()
        lastFrame = started
        running = true
        invalidate()
    }

    /** يعرض النتائج الحقيقية، ويعيد المدة اللازمة لإكمال الأنيميشن. */
    fun reveal(result: TurboBooster.Result, results: List<String>, temp: Float?): Long {
        val now = SystemClock.uptimeMillis()
        progressAtReveal = progress(now)
        freed = result.freedMb
        available = result.afterMb
        names = result.apps.take(MAX_DOTS)
        lines = results
        temperature = temp ?: temperature
        revealed = now
        return when (mode) {
            Mode.TURBO -> {
                lockAt = maxOf(started + CHARGE, now + results.size * TURBO_STEP)
                lockAt + FLASH - now
            }
            Mode.RADAR -> maxOf(SWEEP + 900L, results.size * STEP + 600L)
            Mode.COOL -> maxOf(1800L, results.size * STEP + 1000L)
        }
    }

    /** قراءة حرارة حية أثناء التبريد. */
    fun updateTemperature(temp: Float?) {
        if (temp != null) temperature = temp
    }

    fun stop() {
        running = false
        icon = null
    }

    private fun progress(now: Long): Float {
        if (revealed == 0L) return ((now - started) / CHARGE.toFloat()).coerceAtMost(0.85f)
        val span = (lockAt - revealed).coerceAtLeast(1L)
        return (progressAtReveal + (1f - progressAtReveal) * (now - revealed) / span).coerceAtMost(1f)
    }

    override fun onDraw(canvas: Canvas) {
        if (!running) return
        val now = SystemClock.uptimeMillis()
        val w = width.toFloat()
        val cx = w / 2f
        val cy = height * 0.34f
        val radius = min(w, height.toFloat()) * 0.28f

        val step = if (mode == Mode.TURBO) TURBO_STEP else STEP
        val visible = if (revealed == 0L) 0 else min(lines.size.toLong(), (now - revealed) / step + 1).toInt()
        shownLines = maxOf(shownLines, visible)

        text(canvas, title, cx, cy - radius - 30 * dp, 18f, Palette.GOLD, w - 32 * dp)
        when (mode) {
            Mode.RADAR -> radar(canvas, cx, cy, radius, now)
            Mode.COOL -> thermal(canvas, cx, cy, radius, now)
            Mode.TURBO -> turbo(canvas, cx, cy, radius, now)
        }

        var y = cy + radius + 52 * dp
        val color = if (mode == Mode.COOL) CYAN else Palette.OK
        for (i in 0 until shownLines) {
            text(canvas, "✓ " + lines[i], cx, y, 13f, if (i == shownLines - 1) Color.WHITE else color, w - 28 * dp)
            y += 21 * dp
        }
        lastFrame = now
        postInvalidateOnAnimation()
    }

    // ---------- رادار الذاكرة ----------

    private fun radar(canvas: Canvas, cx: Float, cy: Float, r: Float, now: Long) {
        // نبضات تتمدد من المركز
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * dp
        for (i in 0 until 3) {
            val t = ((now - started) % 1800L / 1800f + i / 3f) % 1f
            paint.color = alpha(CYAN, ((1f - t) * 150).toInt())
            canvas.drawCircle(cx, cy, r * t, paint)
        }
        paint.strokeWidth = dp
        paint.color = alpha(CYAN, 0x66)
        for (i in 1..3) canvas.drawCircle(cx, cy, r * i / 3f, paint)
        canvas.drawLine(cx - r, cy, cx + r, cy, paint)
        canvas.drawLine(cx, cy - r, cx, cy + r, paint)

        val sweep = (now - started) % SWEEP * 360f / SWEEP
        paint.style = Paint.Style.FILL
        paint.color = -1
        paint.shader = SweepGradient(cx, cy, alpha(CYAN, 0), alpha(CYAN, 0x99))
        canvas.save()
        canvas.rotate(sweep, cx, cy)
        canvas.drawCircle(cx, cy, r, paint)
        canvas.restore()
        paint.shader = null

        if (revealed != 0L && dots.size != names.size) {
            dots = names.indices.map { i ->
                val angle = (i * 137.5f + 20f) % 360f
                val distance = r * (0.5f + (i % 3) * 0.19f)
                val radians = Math.toRadians(angle.toDouble())
                Dot(cx + (cos(radians) * distance).toFloat(), cy + (sin(radians) * distance).toFloat(), angle)
            }
        }
        // أندرويد 14+ يتجاهل طلب الإيقاف، فلا نلوّن النقطة بالأخضر
        val done = if (Build.VERSION.SDK_INT >= 34) Palette.GOLD else Palette.OK
        val previous = (lastFrame - started) % SWEEP * 360f / SWEEP
        val turned = (sweep - previous + 360f) % 360f
        dots.forEachIndexed { i, dot ->
            if (dot.hit == 0L && (dot.angle - previous + 360f) % 360f <= turned) {
                dot.hit = now
                onHit?.invoke()
            }
            val color = if (dot.hit == 0L) Palette.RED else done
            paint.color = alpha(color, 0x55)
            canvas.drawCircle(dot.x, dot.y, (8 + 2 * sin((now + i * 200) / 160.0).toFloat()) * dp, paint)
            paint.color = color
            canvas.drawCircle(dot.x, dot.y, 4.5f * dp, paint)
            text(canvas, names[i], dot.x, dot.y - 10 * dp, 9f, alpha(Color.WHITE, 0xCC), 80 * dp)
            if (dot.hit != 0L) particles(canvas, dot, cx, cy, now, color)
        }

        // لا نعرض 0 وهمياً: إن لم يتغير المتاح نعرض المتاح الفعلي
        if (revealed != 0L) {
            val part = ((now - revealed) / SWEEP.toFloat()).coerceAtMost(1f)
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.color = 0xE60D0A16.toInt()
            canvas.drawCircle(cx, cy, r * 0.34f, paint)
            val value = if (freed > 0) "+${(freed * part).toLong()} MB" else "$available MB"
            text(canvas, value, cx, cy + 4 * dp, 22f, Color.WHITE, r * 0.62f)
            val label = context.getString(if (freed > 0) R.string.radar_freed else R.string.radar_available)
            text(canvas, label, cx, cy + 21 * dp, 10f, CYAN, r * 0.62f)
        }
    }

    private fun particles(canvas: Canvas, dot: Dot, cx: Float, cy: Float, now: Long, color: Int) {
        val age = now - dot.hit
        if (age > 900) return
        val dx = cx - dot.x
        val dy = cy - dot.y
        val length = hypot(dx, dy).coerceAtLeast(1f)
        for (i in 0 until 6) {
            val t = (age - i * 60) / 540f
            if (t < 0f || t > 1f) continue
            val bend = sin(t * Math.PI).toFloat() * (i - 2.5f) * 5 * dp
            paint.color = alpha(color, (255 * (1f - t * 0.5f)).toInt())
            canvas.drawCircle(
                dot.x + dx * t * t - dy / length * bend, dot.y + dy * t * t + dx / length * bend,
                (3f - 2f * t) * dp, paint
            )
        }
    }

    // ---------- التبريد ----------

    private fun thermal(canvas: Canvas, cx: Float, cy: Float, r: Float, now: Long) {
        // اللون يتدرج من الدافئ إلى الجليدي خلال العملية، والرقم قراءة حقيقية لحرارة البطارية
        val t = ((now - started) / 3200f).coerceAtMost(1f)
        val color = if (t < 0.5f) blend(HOT, ORANGE, t * 2) else blend(ORANGE, CYAN, (t - 0.5f) * 2)
        oval.set(cx - r, cy - r, cx + r, cy + r)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 14 * dp
        paint.color = 0xFF2A1F38.toInt()
        canvas.drawArc(oval, 135f, 270f, false, paint)
        val level = (((temperature ?: 35f) - 20f) / 30f).coerceIn(0.05f, 1f)
        paint.color = alpha(color, 0x44)
        paint.strokeWidth = 26 * dp
        canvas.drawArc(oval, 135f, 270f * level, false, paint)
        paint.color = color
        paint.strokeWidth = 14 * dp
        canvas.drawArc(oval, 135f, 270f * level, false, paint)
        text(canvas, temperature?.let { "%.1f°".format(Locale.US, it) } ?: "—", cx, cy + 10 * dp, 34f, color, r * 1.6f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.8f * dp
        paint.color = color
        FrostView.crystal(canvas, paint, cx, cy + r * 0.56f, 14 * dp, (now - started) * 0.05f)
        paint.strokeCap = Paint.Cap.BUTT
    }

    // ---------- التيربو ----------

    private fun turbo(canvas: Canvas, cx: Float, cy: Float, r: Float, now: Long) {
        val progress = progress(now)
        // الحلقات تتسارع مع النسبة
        spin += (now - lastFrame).coerceAtMost(50L) / 1000f * (70f + 650f * progress * progress)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        ring(canvas, cx, cy, r, CYAN, spin, 3, 72f)
        ring(canvas, cx, cy, r - 14 * dp, GOLD, -spin * 1.3f, 4, 48f)
        ring(canvas, cx, cy, r - 28 * dp, CRIMSON, spin * 1.7f, 2, 110f)
        paint.strokeCap = Paint.Cap.BUTT

        val size = (r - 40 * dp).coerceAtLeast(24 * dp)
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(cx, cy, size * 1.5f, alpha(CYAN, (40 + 90 * progress).toInt()), 0, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, size * 1.5f, paint)
        paint.shader = null
        val image = icon
        if (image != null) {
            clip.reset()
            clip.addCircle(cx, cy, size * 0.82f, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clip)
            val half = (size * 0.82f).toInt()
            image.setBounds(cx.toInt() - half, cy.toInt() - half, cx.toInt() + half, cy.toInt() + half)
            image.draw(canvas)
            canvas.restore()
        } else {
            text(canvas, "TURBO", cx, cy + 7 * dp, 20f, Color.WHITE, size * 1.6f)
        }
        text(canvas, "${(progress * 100).toInt()}%", cx, cy + r + 27 * dp, 20f, GOLD, r)

        val reached = (progress * 10).toInt()
        if (reached > hapticStep) {
            hapticStep = reached
            onStep?.invoke()
        }
        if (progress >= 1f) {
            if (!locked) {
                locked = true
                onLock?.invoke()
            }
            val since = now - lockAt
            val flash = (1f - since / 300f).coerceIn(0f, 1f)
            paint.style = Paint.Style.FILL
            paint.color = alpha(CYAN, (110 * flash).toInt())
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.color = 0xF007070C.toInt()
            canvas.drawRect(0f, cy - 34 * dp, width.toFloat(), cy + 40 * dp, paint)
            paint.color = CRIMSON
            canvas.drawRect(0f, cy - 34 * dp, width.toFloat(), cy - 31 * dp, paint)
            canvas.drawRect(0f, cy + 37 * dp, width.toFloat(), cy + 40 * dp, paint)
            text(canvas, "جاهز للانطلاق", cx, cy, 24f, Color.WHITE, width - 32 * dp)
            text(canvas, "LOCKED & READY", cx, cy + 26 * dp, 18f, CYAN, width - 32 * dp)
        }
    }

    private fun ring(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, angle: Float, arcs: Int, length: Float) {
        oval.set(cx - r, cy - r, cx + r, cy + r)
        paint.strokeWidth = dp
        paint.color = alpha(color, 0x33)
        canvas.drawOval(oval, paint)
        for (i in 0 until arcs) {
            val start = angle + i * 360f / arcs
            paint.strokeWidth = 9 * dp
            paint.color = alpha(color, 0x40)
            canvas.drawArc(oval, start, length, false, paint)
            paint.strokeWidth = 3 * dp
            paint.color = color
            canvas.drawArc(oval, start, length, false, paint)
        }
    }

    private fun text(canvas: Canvas, value: String, x: Float, y: Float, size: Float, color: Int, room: Float) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = size * dp
        paint.color = color
        val measured = paint.measureText(value)
        if (measured > room && measured > 0f) paint.textSize *= room / measured
        canvas.drawText(value, x, y, paint)
    }

    private fun alpha(color: Int, value: Int) = (color and 0x00FFFFFF) or (value.coerceIn(0, 255) shl 24)

    private fun blend(from: Int, to: Int, t: Float): Int = Color.rgb(
        (Color.red(from) + (Color.red(to) - Color.red(from)) * t).toInt(),
        (Color.green(from) + (Color.green(to) - Color.green(from)) * t).toInt(),
        (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t).toInt()
    )

    private companion object {
        const val STEP = 300L
        const val TURBO_STEP = 130L
        const val CHARGE = 2200L
        const val FLASH = 900L
        const val SWEEP = 1600L
        const val MAX_DOTS = 8
        const val CYAN = 0xFF00E5FF.toInt()
        const val GOLD = 0xFFFFB300.toInt()
        const val CRIMSON = 0xFFDC143C.toInt()
        const val HOT = 0xFFFF2E2E.toInt()
        const val ORANGE = 0xFFFF8C00.toInt()
    }
}
