package com.stepplayer.turbo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.min
import kotlin.math.sin

/** شاشة البداية: شخصية XP، أيقونة بإطار نيون ولمعة ضوئية، وشريط تحميل. */
class SplashView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private val dp = resources.displayMetrics.density
    private val hero = load(R.drawable.xp_hero)
    private val icon = load(R.drawable.logo_xp)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()
    private val clip = Path()
    private val started = SystemClock.uptimeMillis()

    private fun load(id: Int): Bitmap =
        BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inScaled = false })

    override fun onDraw(canvas: Canvas) {
        val time = (SystemClock.uptimeMillis() - started).toFloat()
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val pulse = (sin(time / 180f) + 1f) / 2f

        // توهج خلفي نابض
        val heroSize = min(w * 0.94f, h * 0.47f)
        val heroTop = h * 0.08f
        val glowY = heroTop + heroSize * 0.5f
        reset()
        paint.shader = RadialGradient(
            cx, glowY, heroSize * 0.72f,
            intArrayOf(alpha(PINK, 80 + (50 * pulse).toInt()), alpha(ORANGE, 30), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, glowY, heroSize * 0.72f, paint)

        // الشخصية: ظهور مع تكبير ناعم
        val heroIn = ease(time / 1200f)
        val half = heroSize * (0.82f + 0.18f * heroIn) / 2f
        box.set(cx - half, glowY - half, cx + half, glowY + half)
        reset()
        paint.alpha = (255 * heroIn).toInt()
        canvas.drawBitmap(hero, null, box, paint)

        // الأيقونة داخل إطار النيون
        val side = min(w * 0.34f, h * 0.17f)
        val iconY = heroTop + heroSize * 0.98f
        val iconIn = ease((time - 250f) / 800f)
        if (iconIn > 0f) {
            val r = side * (0.4f + 0.6f * iconIn) / 2f
            val corner = r * 0.34f
            box.set(cx - r, iconY - r, cx + r, iconY + r)
            reset()
            paint.style = Paint.Style.STROKE
            for (layer in 4 downTo 1) {
                paint.strokeWidth = layer * (4f + 2f * pulse) * dp
                paint.color = alpha(if (layer > 2) PINK else ORANGE, (90 / layer * iconIn).toInt())
                canvas.drawRoundRect(box, corner, corner, paint)
            }
            clip.reset()
            clip.addRoundRect(box, corner, corner, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clip)
            reset()
            canvas.drawBitmap(icon, null, box, paint)
            // لمعة ضوئية مائلة تتكرر
            val sweep = ((time - 800f) % 1300f) / 700f
            if (time > 800f && sweep <= 1f) {
                val x = box.left - box.width() + box.width() * 3f * sweep
                paint.shader = LinearGradient(
                    x, box.top, x + box.width() * 0.6f, box.top + box.height() * 0.35f,
                    intArrayOf(Color.TRANSPARENT, alpha(Color.WHITE, 150), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
                canvas.drawRect(box, paint)
            }
            canvas.restore()
            reset()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * dp
            paint.shader = LinearGradient(box.left, box.top, box.right, box.bottom, PINK, ORANGE, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(box, corner, corner, paint)
        }

        reset()
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = min(24 * dp, w * 0.064f)
        paint.color = alpha(Color.WHITE, (255 * ease((time - 450f) / 700f)).toInt())
        paint.setShadowLayer(14 * dp, 0f, 0f, PINK)
        canvas.drawText("STEP PLAYER TURBO", cx, iconY + side / 2f + 52 * dp, paint)

        loader(canvas, time, w, h)
        postInvalidateOnAnimation()
    }

    private fun loader(canvas: Canvas, time: Float, w: Float, h: Float) {
        val progress = (time / (DURATION - 250f)).coerceIn(0f, 1f)
        val left = w * 0.14f
        val right = w - left
        val top = h - 64 * dp
        val bottom = top + 4 * dp
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL

        reset()
        box.set(left, top, right, bottom)
        paint.color = 0x33FFFFFF
        canvas.drawRoundRect(box, 2 * dp, 2 * dp, paint)

        val length = (right - left) * progress
        if (rtl) box.set(right - length, top, right, bottom) else box.set(left, top, left + length, bottom)
        reset()
        paint.shader = LinearGradient(
            if (rtl) right else left, 0f, if (rtl) left else right, 0f, PINK, ORANGE, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(box, 2 * dp, 2 * dp, paint)

        val stage = context.getString(
            if (progress < 0.45f) R.string.splash_init
            else if (progress < 0.95f) R.string.splash_modules else R.string.splash_ready
        )
        reset()
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 12 * dp
        paint.color = if (progress >= 0.95f) ORANGE else 0xFFC9C2D6.toInt()
        canvas.drawText(stage, w / 2f, top - 14 * dp, paint)
    }

    private fun reset() {
        paint.reset()
        paint.isAntiAlias = true
        paint.isFilterBitmap = true
    }

    private fun ease(value: Float): Float {
        val t = 1f - value.coerceIn(0f, 1f)
        return 1f - t * t * t
    }

    private fun alpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

    companion object {
        /** مدة شاشة البداية قبل التلاشي إلى الشاشة الرئيسية. */
        const val DURATION = 2500L
        private const val PINK = 0xFFFF1E56.toInt()
        private const val ORANGE = 0xFFFF8A1E.toInt()
    }
}
