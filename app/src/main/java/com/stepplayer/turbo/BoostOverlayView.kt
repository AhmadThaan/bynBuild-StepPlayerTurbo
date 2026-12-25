package com.stepplayer.turbo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** شاشة التحسين: رادار للرام، مقياس حرارة للتبريد، وواجهة HUD بخطوات متتالية للتيربو. */
class BoostOverlayView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    enum class Mode { RADAR, COOL, TURBO }

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private var mode = Mode.TURBO
    private var title = ""
    private var temperature: Float? = null
    private var freed = 0L
    private var lines: List<String> = emptyList()
    private var started = 0L
    private var revealed = 0L
    private var shownLines = 0
    private var running = false

    /** يُستدعى عند ظهور كل سطر (للاهتزاز الخفيف). */
    var onStep: (() -> Unit)? = null

    fun begin(newMode: Mode, newTitle: String, temp: Float?) {
        mode = newMode
        title = newTitle
        temperature = temp
        freed = 0L
        lines = emptyList()
        shownLines = 0
        revealed = 0L
        started = SystemClock.uptimeMillis()
        running = true
        invalidate()
    }

    /** يعرض النتائج الحقيقية سطراً بعد سطر، ويعيد المدة اللازمة لعرضها. */
    fun reveal(freedMb: Long, results: List<String>, temp: Float?): Long {
        freed = freedMb
        lines = results
        temperature = temp ?: temperature
        revealed = SystemClock.uptimeMillis()
        return results.size * STEP + 900L
    }

    fun stop() {
        running = false
    }

    override fun onDraw(canvas: Canvas) {
        if (!running) return
        val now = SystemClock.uptimeMillis()
        val w = width.toFloat()
        val cx = w / 2f
        val cy = height * 0.3f
        val radius = min(w, height.toFloat()) * 0.25f

        val visible = if (revealed == 0L) 0 else min(lines.size.toLong(), (now - revealed) / STEP + 1).toInt()
        if (visible > shownLines) {
            shownLines = visible
            onStep?.invoke()
        }

        text(canvas, title, cx, cy - radius - 28 * dp, 18f, Palette.GOLD, w - 32 * dp)
        when (mode) {
            Mode.RADAR -> radar(canvas, cx, cy, radius, now)
            Mode.COOL -> thermal(canvas, cx, cy, radius, now)
            Mode.TURBO -> hud(canvas, cx, cy, radius, now)
        }

        var y = cy + radius + 44 * dp
        val color = if (mode == Mode.COOL) Palette.CYAN else Palette.OK
        for (i in 0 until shownLines) {
            text(canvas, "✓ " + lines[i], cx, y, 13.5f, if (i == shownLines - 1) Color.WHITE else color, w - 28 * dp)
            y += 23 * dp
        }
        postInvalidateOnAnimation()
    }

    private fun radar(canvas: Canvas, cx: Float, cy: Float, r: Float, now: Long) {
        val primary = Palette.CYAN
        paint.style = Paint.Style.FILL
        paint.color = -1
        paint.shader = SweepGradient(cx, cy, primary and 0x00FFFFFF, (primary and 0x00FFFFFF) or (0x88 shl 24))
        canvas.save()
        canvas.rotate((now - started) % 1600L * 0.225f, cx, cy)
        canvas.drawCircle(cx, cy, r, paint)
        canvas.restore()
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp
        paint.color = (primary and 0x00FFFFFF) or (0x88 shl 24)
        for (i in 1..3) canvas.drawCircle(cx, cy, r * i / 3f, paint)
        canvas.drawLine(cx - r, cy, cx + r, cy, paint)
        canvas.drawLine(cx, cy - r, cx, cy + r, paint)

        // نقطة لكل نتيجة ظهرت
        paint.style = Paint.Style.FILL
        for (i in 0 until shownLines) {
            val angle = i * 2.4
            val distance = r * (0.3f + (i % 4) * 0.17f)
            paint.color = Palette.RED
            canvas.drawCircle(cx + (cos(angle) * distance).toFloat(), cy + (sin(angle) * distance).toFloat(), 4 * dp, paint)
        }
        if (revealed != 0L) {
            val progress = ((now - revealed) / 900f).coerceAtMost(1f)
            text(canvas, "${(freed * progress).toLong()} MB", cx, cy + 9 * dp, 28f, Color.WHITE, r * 1.8f)
        }
    }

    private fun thermal(canvas: Canvas, cx: Float, cy: Float, r: Float, now: Long) {
        // اللون يتحول من الأحمر إلى الأزرق أثناء التبريد، والرقم قراءة حقيقية لحرارة البطارية
        val t = ((now - started) / 2200f).coerceAtMost(1f)
        val color = blend(Palette.RED, 0xFF2F9BFF.toInt(), t)
        oval.set(cx - r, cy - r, cx + r, cy + r)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 14 * dp
        paint.color = 0xFF2A1F38.toInt()
        canvas.drawArc(oval, 135f, 270f, false, paint)
        val level = (((temperature ?: 35f) - 20f) / 30f).coerceIn(0.05f, 1f)
        paint.color = (color and 0x00FFFFFF) or (0x44 shl 24)
        paint.strokeWidth = 26 * dp
        canvas.drawArc(oval, 135f, 270f * level, false, paint)
        paint.color = color
        paint.strokeWidth = 14 * dp
        canvas.drawArc(oval, 135f, 270f * level, false, paint)
        text(canvas, temperature?.let { "%.1f°".format(java.util.Locale.US, it) } ?: "—", cx, cy + 10 * dp, 32f, color, r * 1.6f)
        text(canvas, "❄", cx, cy + r * 0.62f, 22f, color, r)
    }

    private fun hud(canvas: Canvas, cx: Float, cy: Float, r: Float, now: Long) {
        val progress = if (lines.isEmpty()) 0f else shownLines / lines.size.toFloat()
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.BUTT
        val spin = (now - started) % 3000L * 0.12f
        paint.strokeWidth = 2 * dp
        paint.color = Palette.RED
        oval.set(cx - r, cy - r, cx + r, cy + r)
        for (i in 0 until 4) canvas.drawArc(oval, spin + i * 90f, 55f, false, paint)
        paint.color = Palette.CYAN
        oval.inset(9 * dp, 9 * dp)
        for (i in 0 until 3) canvas.drawArc(oval, -spin * 1.5f + i * 120f, 70f, false, paint)
        oval.inset(14 * dp, 14 * dp)
        paint.strokeWidth = 9 * dp
        paint.color = 0xFF2A1F38.toInt()
        canvas.drawArc(oval, -90f, 360f, false, paint)
        paint.color = Palette.GOLD
        canvas.drawArc(oval, -90f, 360f * progress, false, paint)
        // أقواس الزوايا
        paint.strokeWidth = 2 * dp
        paint.color = Palette.RED
        val m = 16 * dp
        val arm = 34 * dp
        val w = width.toFloat()
        val h = height.toFloat()
        for ((x, y) in listOf(m to m, w - m to m, m to h - m, w - m to h - m)) {
            canvas.drawLine(x, y, x + if (x < cx) arm else -arm, y, paint)
            canvas.drawLine(x, y, x, y + if (y < h / 2) arm else -arm, paint)
        }
        text(canvas, "TURBO", cx, cy - 2 * dp, 20f, Color.WHITE, r)
        text(canvas, "${(progress * 100).toInt()}%", cx, cy + 24 * dp, 22f, Palette.GOLD, r)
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

    private fun blend(from: Int, to: Int, t: Float): Int = Color.rgb(
        (Color.red(from) + (Color.red(to) - Color.red(from)) * t).toInt(),
        (Color.green(from) + (Color.green(to) - Color.green(from)) * t).toInt(),
        (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t).toInt()
    )

    private companion object {
        const val STEP = 380L
    }
}
