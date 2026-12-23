package com.stepplayer.turbo

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

/** زر TURBO BOOST المستطيل: تدرج ناري، برق متوهج، لمعة متحركة ونبض. */
class TurboBarView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private val dp = resources.displayMetrics.density
    private val face = CutDrawable(context, "primary")
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val bolt = Path()

    init {
        isClickable = true
        isFocusable = true
        contentDescription = "TURBO BOOST"
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        face.setBounds(0, 0, w, h)
        val cut = 10 * dp
        val i = 2 * dp
        clip.reset()
        clip.moveTo(i + cut, i)
        clip.lineTo(w - i, i)
        clip.lineTo(w - i, h - i - cut)
        clip.lineTo(w - i - cut, h - i)
        clip.lineTo(i, h - i)
        clip.lineTo(i, i + cut)
        clip.close()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        springTouch(this, event)
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        Fx.click(context)
        return super.performClick()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val time = SystemClock.uptimeMillis()
        val pulse = (sin(time % 1400L / 1400.0 * 2 * PI).toFloat() + 1f) / 2f
        face.draw(canvas)

        canvas.save()
        canvas.clipPath(clip)
        val x = (time % 2400L / 2400f) * (w * 1.8f) - w * 0.4f
        paint.shader = LinearGradient(
            x, 0f, x + 70 * dp, h * 0.6f,
            intArrayOf(0x00FFFFFF, 0x55FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)

        paint.textSize = 21 * dp
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textAlign = Paint.Align.LEFT
        val text = "TURBO BOOST"
        val icon = 26 * dp
        val gap = 10 * dp
        val start = (w - icon - gap - paint.measureText(text)) / 2f
        val cx = start + icon / 2f
        val cy = h / 2f

        val radius = (20 + 9 * pulse) * dp
        paint.color = -1
        paint.shader = RadialGradient(cx, cy, radius, 0xCCFFF4B0.toInt(), 0x00FFE066, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, radius, paint)

        bolt.reset()
        val s = icon / 24f
        bolt.moveTo(start + 14 * s, cy - 14 * s)
        bolt.lineTo(start + 4 * s, cy + 2 * s)
        bolt.lineTo(start + 11 * s, cy + 2 * s)
        bolt.lineTo(start + 9 * s, cy + 14 * s)
        bolt.lineTo(start + 20 * s, cy - 3 * s)
        bolt.lineTo(start + 13 * s, cy - 3 * s)
        bolt.close()
        paint.shader = null
        paint.color = 0xFFFFF4B0.toInt()
        canvas.drawPath(bolt, paint)

        paint.color = 0xFF0A0610.toInt()
        canvas.drawText(text, start + icon + gap, cy - (paint.ascent() + paint.descent()) / 2f, paint)
        canvas.restore()
        postInvalidateOnAnimation()
    }
}
