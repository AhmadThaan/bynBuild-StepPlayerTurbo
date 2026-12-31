package com.stepplayer.turbo

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import kotlin.math.cos
import kotlin.math.sin

/** رسوم الإعلانات بـ Canvas: الإطار المشطوف والأيقونات الست والمؤثرات. */
class AdArt(private val dp: Float) {

    companion object {
        const val ICONS = 6
    }

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private val matrix = Matrix()

    fun alpha(color: Int, value: Int) = (color and 0x00FFFFFF) or (value.coerceIn(0, 255) shl 24)

    private fun chamfer(r: RectF, cut: Float, style: Int) {
        val big = cut * 1.9f
        val a = if (style == 1) big else cut
        val b = if (style == 2) big else cut
        path.reset()
        path.moveTo(r.left + a, r.top)
        path.lineTo(r.right - b, r.top)
        path.lineTo(r.right, r.top + b)
        path.lineTo(r.right, r.bottom - a)
        path.lineTo(r.right - a, r.bottom)
        path.lineTo(r.left + b, r.bottom)
        path.lineTo(r.left, r.bottom - b)
        path.lineTo(r.left, r.top + a)
        path.close()
    }

    /** خلفية #120E1A بزوايا مشطوفة وحدود نيون؛ في نمط الفيديو يدور الضوء حول الحدود. */
    fun frame(
        canvas: Canvas, r: RectF, cut: Float, creative: AdCreative, time: Long,
        lightX: Float, lightY: Float, rays: Boolean
    ) {
        val colors = creative.palette
        chamfer(r, cut, creative.frame)
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = 0xFF120E1A.toInt()
        canvas.drawPath(path, paint)
        // عمق داخل الإطار: ضوء خلف الأيقونة وأشعة دوارة ولمعة تعبر السطح
        canvas.save()
        canvas.clipPath(path)
        val reach = if (rays) r.width() * 0.75f else r.height() * 1.8f
        paint.color = -1
        paint.shader = RadialGradient(lightX, lightY, reach, alpha(colors.main, 0x55), alpha(colors.main, 0), Shader.TileMode.CLAMP)
        canvas.drawRect(r, paint)
        if (rays) {
            paint.shader = RadialGradient(lightX, lightY, reach, alpha(colors.second, 0x38), alpha(colors.second, 0), Shader.TileMode.CLAMP)
            rect.set(lightX - reach, lightY - reach, lightX + reach, lightY + reach)
            val turn = time % 12000 * 0.03f
            for (i in 0 until 12) canvas.drawArc(rect, turn + i * 30f, 12f, true, paint)
        }
        val sweep = r.left - r.width() * 0.5f + time % 3200 / 3200f * r.width() * 2f
        paint.shader = LinearGradient(
            sweep, r.top, sweep + r.width() * 0.22f, r.top + r.width() * 0.08f,
            intArrayOf(0x00FFFFFF, 0x16FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(r, paint)
        paint.shader = null
        canvas.restore()
        val border: Shader = if (creative.video) {
            SweepGradient(
                r.centerX(), r.centerY(),
                intArrayOf(colors.main, alpha(colors.second, 0x55), colors.second, alpha(colors.main, 0x55), colors.main),
                null
            ).also {
                matrix.setRotate(time % 3000 * 0.12f, r.centerX(), r.centerY())
                it.setLocalMatrix(matrix)
            }
        } else {
            LinearGradient(r.left, r.top, r.right, r.bottom, colors.main, colors.second, Shader.TileMode.CLAMP)
        }
        paint.style = Paint.Style.STROKE
        paint.color = -1
        paint.shader = border
        paint.strokeWidth = 7 * dp
        paint.alpha = 0x44
        canvas.drawPath(path, paint)
        paint.strokeWidth = 2 * dp
        paint.alpha = 0xFF
        canvas.drawPath(path, paint)
        paint.shader = null
        // زوايا سميكة بأسلوب واجهات الألعاب
        val arm = cut * 2.2f
        paint.strokeWidth = 4 * dp
        paint.strokeCap = Paint.Cap.SQUARE
        paint.color = colors.main
        canvas.drawLine(r.left, r.top + cut, r.left + cut, r.top, paint)
        canvas.drawLine(r.left + cut, r.top, r.left + cut + arm, r.top, paint)
        paint.color = colors.second
        canvas.drawLine(r.right, r.bottom - cut, r.right - cut, r.bottom, paint)
        canvas.drawLine(r.right - cut, r.bottom, r.right - cut - arm, r.bottom, paint)
        paint.strokeCap = Paint.Cap.BUTT
    }

    /** جواهر وعملات صغيرة تطفو حول الأيقونة الكبيرة. */
    fun treasures(canvas: Canvas, cx: Float, cy: Float, size: Float, creative: AdCreative, time: Long) {
        val colors = creative.palette
        val tints = intArrayOf(colors.main, colors.second, 0xFFFFD54A.toInt(), 0xFF4DD8FF.toInt())
        paint.shader = null
        for (i in 0 until 7) {
            val angle = i * 0.898f + 0.35f
            val x = cx + cos(angle) * size * 1.85f
            val y = cy + sin(angle) * size * 1.15f + sin(time / 420.0 + i * 1.7).toFloat() * 4 * dp
            val r = (4f + i % 3 * 1.8f) * dp
            paint.style = Paint.Style.FILL
            paint.color = alpha(tints[i % 4], 0x40)
            canvas.drawCircle(x, y, r * 1.8f, paint)
            if (i % 2 == 0) {
                path.reset()
                path.moveTo(x, y - r * 1.3f); path.lineTo(x + r, y); path.lineTo(x, y + r * 1.3f)
                path.lineTo(x - r, y); path.close()
                paint.color = tints[i % 4]
                canvas.drawPath(path, paint)
            } else {
                circle(canvas, x, y, r, 0xFFFFC933.toInt())
                circle(canvas, x, y, r * 0.55f, 0xFFFFE89A.toInt())
            }
        }
    }

    /** أسهم متتابعة تشير إلى الزر باتجاه القراءة. */
    fun chevrons(canvas: Canvas, x: Float, cy: Float, rtl: Boolean, color: Int, time: Long) {
        val step = if (rtl) -8 * dp else 8 * dp
        val active = (time / 220 % 3).toInt()
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f * dp
        for (i in 0 until 3) {
            paint.color = alpha(color, if (i == active) 0xFF else 0x55)
            val tip = x + i * step
            canvas.drawLine(tip - step * 0.6f, cy - 6 * dp, tip, cy, paint)
            canvas.drawLine(tip, cy, tip - step * 0.6f, cy + 6 * dp, paint)
        }
    }

    /** خلفية كبسولة لوسم الإعلان. */
    fun pill(canvas: Canvas, r: RectF, color: Int) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = 0xCC120E1A.toInt()
        canvas.drawRoundRect(r, r.height() / 2, r.height() / 2, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp
        paint.color = alpha(color, 0xAA)
        canvas.drawRoundRect(r, r.height() / 2, r.height() / 2, paint)
    }

    /** زر متوهج مع لمعة تمر فوقه. */
    fun button(canvas: Canvas, r: RectF, creative: AdCreative, time: Long) {
        val colors = creative.palette
        val radius = 9 * dp
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = alpha(colors.main, 0x40)
        rect.set(r)
        rect.inset(-4 * dp, -4 * dp)
        canvas.drawRoundRect(rect, radius * 1.4f, radius * 1.4f, paint)
        paint.color = -1
        paint.shader = LinearGradient(r.left, r.top, r.right, r.bottom, colors.main, colors.second, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(r, radius, radius, paint)
        val x = r.left - r.width() * 0.4f + (time % 1800) / 1800f * r.width() * 1.8f
        paint.shader = LinearGradient(
            x, r.top, x + r.width() * 0.25f, r.top + r.height() * 0.5f,
            intArrayOf(0, 0x99FFFFFF.toInt(), 0), null, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(r, radius, radius, paint)
        paint.shader = null
    }

    /** حلقات طاقة وشرارات حول الأيقونة (قوالب الفيديو). */
    fun energy(canvas: Canvas, cx: Float, cy: Float, size: Float, creative: AdCreative, time: Long) {
        val colors = creative.palette
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        for (i in 0 until 2) {
            val color = if (i == 0) colors.main else colors.second
            val rx = size * (0.95f + i * 0.2f)
            rect.set(cx - rx, cy - rx * 0.36f, cx + rx, cy + rx * 0.36f)
            paint.strokeWidth = 2 * dp
            paint.color = alpha(color, 0xCC)
            val turn = time * (if (i == 0) 0.2f else -0.14f) % 360f
            canvas.drawArc(rect, turn, 130f, false, paint)
            canvas.drawArc(rect, turn + 180f, 90f, false, paint)
        }
        paint.strokeCap = Paint.Cap.BUTT
        paint.style = Paint.Style.FILL
        for (i in 0 until 14) {
            val life = ((time + i * 137L) % 1600L) / 1600f
            val angle = i * 2.4f
            val distance = size * (0.45f + life * 0.85f)
            paint.color = alpha(if (i % 3 == 0) colors.second else 0xFFFFD54A.toInt(), (255 * (1f - life)).toInt())
            canvas.drawCircle(cx + cos(angle) * distance, cy + sin(angle) * distance * 0.75f - life * size * 0.25f, (2.6f - 1.8f * life) * dp, paint)
        }
    }

    /** أيقونة: 0 صندوق، 1 مفتاح، 2 تاج، 3 نواة طاقة، 4 صاروخ، 5 جوهرة. */
    fun icon(canvas: Canvas, kind: Int, cx: Float, cy: Float, size: Float, creative: AdCreative, time: Long) {
        val colors = creative.palette
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(cx, cy, size * 1.3f, alpha(colors.main, 0x66), 0, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, size * 1.3f, paint)
        paint.shader = null
        canvas.save()
        canvas.translate(cx, cy + sin(time / 350.0).toFloat() * size * 0.06f)
        canvas.scale(size / 50f, size / 50f)
        val gold = 0xFFFFC933.toInt()
        val dark = 0xFF2A1F38.toInt()
        when (kind) {
            0 -> {
                box(canvas, -34f, -4f, 34f, 30f, dark, gold)
                path.reset()
                path.moveTo(-34f, -8f)
                path.quadTo(0f, -48f, 34f, -8f)
                path.close()
                shape(canvas, colors.second, gold)
                box(canvas, -6f, -8f, 6f, 8f, gold, dark)
            }
            1 -> {
                canvas.rotate(-35f)
                circle(canvas, -20f, 0f, 17f, gold)
                circle(canvas, -20f, 0f, 7f, 0xFF120E1A.toInt())
                box(canvas, -5f, -5f, 36f, 5f, gold, gold)
                box(canvas, 20f, 4f, 26f, 17f, gold, gold)
                box(canvas, 30f, 4f, 36f, 13f, gold, gold)
                circle(canvas, -20f, -12f, 3f, colors.main)
            }
            2 -> {
                path.reset()
                path.moveTo(-34f, 20f); path.lineTo(-38f, -18f); path.lineTo(-16f, 0f); path.lineTo(0f, -30f)
                path.lineTo(16f, 0f); path.lineTo(38f, -18f); path.lineTo(34f, 20f); path.close()
                shape(canvas, gold, colors.second)
                box(canvas, -34f, 24f, 34f, 32f, colors.second, gold)
                circle(canvas, 0f, 8f, 6f, colors.main)
                circle(canvas, -20f, 10f, 4f, colors.second)
                circle(canvas, 20f, 10f, 4f, colors.second)
            }
            3 -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3f
                for (i in 0 until 3) {
                    canvas.save()
                    canvas.rotate(i * 60f + time * 0.06f % 360f)
                    paint.color = if (i == 1) colors.second else colors.main
                    rect.set(-38f, -13f, 38f, 13f)
                    canvas.drawOval(rect, paint)
                    canvas.restore()
                }
                circle(canvas, 0f, 0f, 13f, colors.main)
                circle(canvas, 0f, 0f, 6f, -1)
            }
            4 -> {
                canvas.rotate(35f)
                val flame = 8f + (time % 240) / 30f
                path.reset()
                path.moveTo(-9f, 22f); path.lineTo(0f, 30f + flame); path.lineTo(9f, 22f); path.close()
                shape(canvas, gold, colors.second)
                path.reset()
                path.moveTo(0f, -40f); path.quadTo(20f, -16f, 12f, 22f); path.lineTo(-12f, 22f)
                path.quadTo(-20f, -16f, 0f, -40f); path.close()
                shape(canvas, -1, colors.main)
                path.reset()
                path.moveTo(-12f, 4f); path.lineTo(-25f, 26f); path.lineTo(-12f, 20f)
                path.moveTo(12f, 4f); path.lineTo(25f, 26f); path.lineTo(12f, 20f)
                shape(canvas, colors.second, colors.second)
                circle(canvas, 0f, -10f, 7f, colors.main)
            }
            else -> {
                path.reset()
                path.moveTo(-22f, -24f); path.lineTo(22f, -24f); path.lineTo(38f, -6f)
                path.lineTo(0f, 34f); path.lineTo(-38f, -6f); path.close()
                shape(canvas, colors.main, -1)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.5f
                paint.color = 0xAAFFFFFF.toInt()
                canvas.drawLine(-38f, -6f, 38f, -6f, paint)
                for (x in floatArrayOf(-14f, 14f)) {
                    canvas.drawLine(x, -6f, 0f, 34f, paint)
                    canvas.drawLine(x, -6f, x * 1.5f, -24f, paint)
                }
            }
        }
        canvas.restore()
    }

    private fun shape(canvas: Canvas, fill: Int, line: Int) {
        paint.style = Paint.Style.FILL
        paint.color = fill
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = line
        canvas.drawPath(path, paint)
    }

    private fun box(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, fill: Int, line: Int) {
        path.reset()
        path.addRoundRect(RectF(l, t, r, b), 3f, 3f, Path.Direction.CW)
        shape(canvas, fill, line)
    }

    private fun circle(canvas: Canvas, x: Float, y: Float, r: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawCircle(x, y, r, paint)
    }
}
