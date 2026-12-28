package com.stepplayer.turbo

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable

private fun withAlpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)

/** خلفية كربونية متدرجة مع شبكة هندسية. */
class CyberGridDrawable(context: Context) : Drawable() {
    private val dp = context.resources.displayMetrics.density
    private val accent = Palette.primary(context)
    private val fill = Paint()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = dp }

    override fun onBoundsChange(bounds: Rect) {
        fill.shader = LinearGradient(
            0f, 0f, bounds.width() * 0.4f, bounds.height().toFloat(),
            0xFF07070C.toInt(), 0xFF110B1E.toInt(), Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        canvas.drawRect(0f, 0f, w, h, fill)
        val step = 34 * dp
        line.color = withAlpha(accent, 22)
        var x = 0f
        while (x < w) {
            canvas.drawLine(x, 0f, x, h, line)
            x += step
        }
        var y = 0f
        while (y < h) {
            canvas.drawLine(0f, y, w, y, line)
            y += step
        }
        line.color = withAlpha(accent, 40)
        canvas.drawLine(w * 0.55f, 0f, w, h * 0.22f, line)
        canvas.drawLine(0f, h * 0.72f, w * 0.45f, h, line)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}

/** سطح زجاجي بحواف مشطوفة وحدود متوهجة. kind: card / primary / outline / chip */
class CutDrawable(context: Context, private val kind: String, accent: Int? = null) : Drawable() {
    private val dp = context.resources.displayMetrics.density
    private val primary = accent ?: Palette.primary(context)
    private val secondary = accent ?: Palette.secondary(context)
    /** شفافية التعبئة (للنافذة العائمة). */
    var fillAlpha = 1f
        set(value) {
            field = value
            invalidateSelf()
        }
    private val cut = (if (kind == "card") 18f else 10f) * dp
    private val path = Path()
    private var selected = false
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    override fun onBoundsChange(bounds: Rect) {
        val inset = 2 * dp
        val l = bounds.left + inset
        val t = bounds.top + inset
        val r = bounds.right - inset
        val b = bounds.bottom - inset
        path.reset()
        path.moveTo(l + cut, t)
        path.lineTo(r, t)
        path.lineTo(r, b - cut)
        path.lineTo(r - cut, b)
        path.lineTo(l, b)
        path.lineTo(l, t + cut)
        path.close()
    }

    override fun draw(canvas: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        val solid = kind == "primary" || (kind == "chip" && selected)
        fill.shader = if (solid) {
            LinearGradient(0f, 0f, w, h, primary, secondary, Shader.TileMode.CLAMP)
        } else {
            LinearGradient(0f, 0f, 0f, h, 0xF0241A36.toInt(), 0xF00D0A16.toInt(), Shader.TileMode.CLAMP)
        }
        fill.alpha = (fillAlpha * 255).toInt()
        canvas.drawPath(path, fill)

        stroke.shader = null
        stroke.color = withAlpha(primary, 45)
        stroke.strokeWidth = 4 * dp
        canvas.drawPath(path, stroke)
        stroke.strokeWidth = 1.2f * dp
        stroke.shader = LinearGradient(
            0f, 0f, w, h, intArrayOf(primary, withAlpha(primary, 40), secondary), null, Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, stroke)

        if (kind == "card") {
            stroke.shader = null
            stroke.color = secondary
            stroke.strokeWidth = 3 * dp
            canvas.drawLine(w - 56 * dp, 3 * dp, w - 14 * dp, 3 * dp, stroke)
        }
    }

    override fun getOutline(outline: Outline) {
        @Suppress("DEPRECATION")
        outline.setConvexPath(path)
        outline.alpha = 0.9f
    }

    override fun isStateful() = kind == "chip"

    override fun onStateChange(state: IntArray): Boolean {
        val now = state.contains(android.R.attr.state_selected)
        if (now == selected) return false
        selected = now
        invalidateSelf()
        return true
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
