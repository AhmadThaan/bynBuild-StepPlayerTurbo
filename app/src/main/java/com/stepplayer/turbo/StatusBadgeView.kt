package com.stepplayer.turbo

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** شارة حالة زجاجية داكنة بحد نيون وأيقونة مرسومة نابضة: صح عند الجاهزية وتنبيه فيما عداها. */
class StatusBadgeView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val path = Path()
    private var label = ""
    private var color = 0xFF00FFA3.toInt()
    private var ready = true

    init {
        isClickable = true
        isFocusable = true
    }

    fun show(text: String, newColor: Int, isReady: Boolean) {
        label = text
        color = newColor
        ready = isReady
        contentDescription = text
        invalidate()
    }

    fun showBusy(text: String) = show(text, color, ready)

    override fun onTouchEvent(event: MotionEvent): Boolean {
        springTouch(this, event)
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        Fx.click(context)
        return super.performClick()
    }

    private fun tint(alpha: Int) = (color and 0x00FFFFFF) or (alpha shl 24)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val pulse = (sin(SystemClock.uptimeMillis() % 1500L / 1500.0 * 2 * PI).toFloat() + 1f) / 2f

        // التخطيط: الأيقونة في بداية السطر (يمين للعربية ويسار للإنجليزية)
        val rtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val icon = 17 * dp
        val gap = 7 * dp
        paint.shader = null
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        paint.textSize = 13 * dp
        val room = w - icon - gap - 22 * dp
        val measured = paint.measureText(label)
        if (measured > room) paint.textSize *= room / measured
        val textWidth = paint.measureText(label)
        val content = icon + gap + textWidth
        val pillWidth = min(w - 4 * dp, maxOf(content + 30 * dp, w * 0.86f))

        box.set((w - pillWidth) / 2f, 5 * dp, (w + pillWidth) / 2f, h - 5 * dp)
        val radius = box.height() / 2f
        paint.style = Paint.Style.FILL
        paint.color = -1
        paint.shader = LinearGradient(0f, box.top, 0f, box.bottom, 0xE6241D38.toInt(), 0xF20C0A14.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(box, radius, radius, paint)
        paint.shader = LinearGradient(0f, box.top, 0f, box.centerY(), 0x30FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(box, radius, radius, paint)
        paint.shader = null

        paint.style = Paint.Style.STROKE
        paint.color = tint(35 + (30 * pulse).toInt())
        paint.strokeWidth = 6 * dp
        canvas.drawRoundRect(box, radius, radius, paint)
        paint.color = tint(230)
        paint.strokeWidth = 1.2f * dp
        canvas.drawRoundRect(box, radius, radius, paint)

        val start = (w - content) / 2f
        val iconX = if (rtl) start + content - icon / 2f else start + icon / 2f
        val cy = h / 2f
        val half = icon / 2f

        paint.style = Paint.Style.FILL
        paint.color = tint(40 + (60 * pulse).toInt())
        canvas.drawCircle(iconX, cy, half + (1.5f + 2.5f * pulse) * dp, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = tint(255)
        paint.strokeWidth = 1.4f * dp
        canvas.drawRoundRect(iconX - half, cy - half, iconX + half, cy + half, 4 * dp, 4 * dp, paint)
        paint.strokeWidth = 2.2f * dp
        path.reset()
        if (ready) {
            path.moveTo(iconX - half * 0.55f, cy)
            path.lineTo(iconX - half * 0.12f, cy + half * 0.45f)
            path.lineTo(iconX + half * 0.6f, cy - half * 0.42f)
        } else {
            path.moveTo(iconX, cy - half * 0.55f)
            path.lineTo(iconX, cy + half * 0.12f)
            path.moveTo(iconX, cy + half * 0.52f)
            path.lineTo(iconX, cy + half * 0.53f)
        }
        canvas.drawPath(path, paint)

        paint.style = Paint.Style.FILL
        paint.color = -1
        paint.textAlign = Paint.Align.LEFT
        val textX = if (rtl) start else start + icon + gap
        canvas.drawText(label, textX, cy - (paint.ascent() + paint.descent()) / 2f, paint)
        postInvalidateDelayed(40)
    }
}
