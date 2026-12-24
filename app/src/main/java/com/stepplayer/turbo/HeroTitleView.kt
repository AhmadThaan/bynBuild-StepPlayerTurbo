package com.stepplayer.turbo

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView

/** عنوان البطاقة مع خط نيون رفيع تتوسطه نقطة رادار نابضة (داخل الحشوة السفلية). */
class HeroTitleView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    AppCompatTextView(context, attrs) {

    private val dp = resources.displayMetrics.density
    private val line = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setShadowLayer(8 * dp, 0f, 0f, 0x99FF3B5C.toInt())
        // تباعد الحروف يفكك الخط العربي، لذلك يُطبق على الإنجليزية فقط
        if (Lang.code(context) == "en") letterSpacing = 0.04f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val y = height - 3 * dp
        val half = width * 0.38f
        line.shader = LinearGradient(
            cx - half, y, cx + half, y,
            intArrayOf(0x00FF3B5C, 0xFFFF3B5C.toInt(), 0xFFFF7A00.toInt(), 0x00FF7A00), null, Shader.TileMode.CLAMP
        )
        line.strokeWidth = dp
        line.style = Paint.Style.STROKE
        canvas.drawLine(cx - half, y, cx - 7 * dp, y, line)
        canvas.drawLine(cx + 7 * dp, y, cx + half, y, line)

        val phase = SystemClock.uptimeMillis() % 1600L / 1600f
        line.shader = null
        line.color = 0xFFFF7A00.toInt()
        line.alpha = (220 * (1f - phase)).toInt()
        canvas.drawCircle(cx, y, (1.5f + 3.5f * phase) * dp, line)
        line.style = Paint.Style.FILL
        line.alpha = 255
        canvas.drawCircle(cx, y, 1.6f * dp, line)
        postInvalidateDelayed(40)
    }
}
