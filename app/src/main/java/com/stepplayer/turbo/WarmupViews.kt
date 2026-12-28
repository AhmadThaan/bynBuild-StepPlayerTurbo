package com.stepplayer.turbo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/** أعمدة آخر 7 أيام لنتيجة التمرين اليومي (من 1000). */
class HistoryChartView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val history = Warmup.history(context)
        val today = Warmup.today()
        val slot = width / 7f
        val floor = height - 4 * dp
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 10 * resources.displayMetrics.scaledDensity
        for (i in 0 until 7) {
            val score = history[today - 6 + i]
            val left = i * slot + 6 * dp
            val barTop = floor - (floor - 16 * dp) * (score ?: 0) / 1000f
            paint.color = if (i == 6) 0xFFFF2E63.toInt() else 0xFF00F0FF.toInt()
            canvas.drawRect(left, if (score == null) floor - 2 * dp else barTop, left + slot - 12 * dp, floor, paint)
            if (score != null) {
                paint.color = 0xFFFFF4F6.toInt()
                canvas.drawText("$score", left + slot / 2 - 6 * dp, barTop - 4 * dp, paint)
            }
        }
    }
}

/** شبكة 3×3 تمثل ساحة Flick: كلما احمرّت المنطقة كانت أبطأ. */
class WeakMapView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val zones = Warmup.zoneAverages(context)
        val known = zones.filterNotNull()
        val low = known.minOrNull() ?: 0
        val spread = maxOf(1, (known.maxOrNull() ?: 0) - low)
        val w = width / 3f
        val h = height / 3f
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 11 * resources.displayMetrics.scaledDensity
        // المناطق بحسب مكانها على الشاشة، بلا انعكاس في العربية
        for (i in 0 until 9) {
            val x = (i % 3) * w
            val y = (i / 3) * h
            val value = zones[i]
            paint.color = if (value == null) 0x22FFFFFF
            else {
                val heat = (value - low).toFloat() / spread
                val red = (heat * 255).toInt()
                val green = (240 - heat * 194).toInt()
                val blue = (255 - heat * 156).toInt()
                0x99000000.toInt() or (red shl 16) or (green shl 8) or blue
            }
            canvas.drawRect(x + 2 * dp, y + 2 * dp, x + w - 2 * dp, y + h - 2 * dp, paint)
            paint.color = 0xFFFFF4F6.toInt()
            canvas.drawText(value?.let { "$it ms" } ?: "—", x + w / 2, y + h / 2 + 4 * dp, paint)
        }
    }
}
