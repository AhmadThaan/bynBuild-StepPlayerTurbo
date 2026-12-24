package com.stepplayer.turbo

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable

/** إطار تقني بزوايا مقصوصة وحد ناري متوهج فوق خلفية بنفسجية داكنة بشبكة خفيفة. */
class HeroFrameDrawable(context: Context) : Drawable() {
    private val dp = context.resources.displayMetrics.density
    private val path = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    override fun onBoundsChange(bounds: Rect) {
        val i = 2 * dp
        val cut = 16 * dp
        val l = bounds.left + i
        val t = bounds.top + i
        val r = bounds.right - i
        val b = bounds.bottom - i
        path.reset()
        path.moveTo(l + cut, t)
        path.lineTo(r - cut, t)
        path.lineTo(r, t + cut)
        path.lineTo(r, b - cut)
        path.lineTo(r - cut, b)
        path.lineTo(l + cut, b)
        path.lineTo(l, b - cut)
        path.lineTo(l, t + cut)
        path.close()
    }

    override fun draw(canvas: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        fill.color = 0xFF181224.toInt()
        canvas.drawPath(path, fill)

        canvas.save()
        canvas.clipPath(path)
        stroke.shader = null
        stroke.color = 0x14FFFFFF
        stroke.strokeWidth = dp * 0.7f
        val step = 18 * dp
        var x = step
        while (x < w) {
            canvas.drawLine(x, 0f, x, h, stroke)
            x += step
        }
        var y = step
        while (y < h) {
            canvas.drawLine(0f, y, w, y, stroke)
            y += step
        }
        canvas.restore()

        stroke.color = -1
        stroke.shader = LinearGradient(
            0f, 0f, w, h, intArrayOf(0xFFFF3B5C.toInt(), 0xFFFF7A00.toInt(), 0xFFFF3B5C.toInt()),
            null, Shader.TileMode.CLAMP
        )
        stroke.strokeWidth = 7 * dp
        stroke.alpha = 40
        canvas.drawPath(path, stroke)
        stroke.strokeWidth = 1.3f * dp
        stroke.alpha = 255
        canvas.drawPath(path, stroke)
        // لمسات تقنية: شريطان أعلى وأسفل، وإطار داخلي جزئي
        stroke.strokeWidth = 3 * dp
        canvas.drawLine(w * 0.12f, 3 * dp, w * 0.28f, 3 * dp, stroke)
        canvas.drawLine(w * 0.72f, 3 * dp, w * 0.88f, 3 * dp, stroke)
        canvas.drawLine(w * 0.4f, h - 3 * dp, w * 0.6f, h - 3 * dp, stroke)
        stroke.strokeWidth = dp
        stroke.alpha = 110
        val m = 7 * dp
        val arm = 22 * dp
        canvas.drawLine(m, m + arm, m, m + 8 * dp, stroke)
        canvas.drawLine(m, m + 8 * dp, m + 8 * dp, m, stroke)
        canvas.drawLine(m + 8 * dp, m, m + arm, m, stroke)
        canvas.drawLine(w - m, h - m - arm, w - m, h - m - 8 * dp, stroke)
        canvas.drawLine(w - m, h - m - 8 * dp, w - m - 8 * dp, h - m, stroke)
        canvas.drawLine(w - m - 8 * dp, h - m, w - m - arm, h - m, stroke)
        stroke.alpha = 255
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
