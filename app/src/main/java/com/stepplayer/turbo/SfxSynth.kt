package com.stepplayer.turbo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/** توليد مؤثرات واجهة بطابع مستقبلي من طبقات صوتية (بدون ملفات صوت). */
object SfxSynth {
    const val RATE = 44100

    /** لوحة مزج: نضيف إليها طبقات ثم نحولها إلى عينات 16 بت. */
    private class Mix(ms: Int) {
        val data = DoubleArray(RATE * ms / 1000)

        /** نغمة تنزلق أسياً من from إلى to مع تلاشٍ. fm يضيف لمعاناً معدنياً. */
        fun tone(
            startMs: Int, ms: Int, from: Double, to: Double, gain: Double,
            decay: Double = 3.0, fm: Double = 0.0, attackMs: Double = 2.0, tremolo: Double = 0.0
        ) {
            val offset = RATE * startMs / 1000
            val count = RATE * ms / 1000
            val attack = (RATE * attackMs / 1000).coerceAtLeast(1.0)
            var phase = 0.0
            var mod = 0.0
            for (i in 0 until count) {
                if (offset + i >= data.size) break
                val t = i.toDouble() / count
                val freq = from * (to / from).pow(t)
                phase += 2 * PI * freq / RATE
                mod += 2 * PI * freq * 2.01 / RATE
                val envelope = min(1.0, i / attack) * exp(-decay * t) * min(1.0, (count - i) / 300.0)
                val gate = if (tremolo > 0) 0.65 + 0.35 * sin(2 * PI * tremolo * (1 + 2 * t) * i / RATE) else 1.0
                data[offset + i] += sin(phase + fm * (1 - t) * sin(mod)) * envelope * gate * gain
            }
        }

        /** ضجيج مرشَّح: يعطي نقرة حادة أو اندفاع هواء. rising يعلو تدريجياً. */
        fun noise(startMs: Int, ms: Int, gain: Double, fromCut: Double, toCut: Double, rising: Boolean = false) {
            val offset = RATE * startMs / 1000
            val count = RATE * ms / 1000
            val random = Random(ms + startMs)
            var low = 0.0
            for (i in 0 until count) {
                if (offset + i >= data.size) break
                val t = i.toDouble() / count
                val cut = fromCut * (toCut / fromCut).pow(t)
                val alpha = 1 - exp(-2 * PI * cut / RATE)
                low += alpha * (random.nextDouble() * 2 - 1 - low)
                val envelope = (if (rising) t * t else exp(-4 * t)) * min(1.0, (count - i) / 400.0)
                data[offset + i] += low * envelope * gain
            }
        }

        /** صدى قصير يعطي إحساس الفضاء. */
        fun echo(delayMs: Int, feedback: Double) {
            val delay = RATE * delayMs / 1000
            for (i in delay until data.size) data[i] += data[i - delay] * feedback
        }

        /** ضغط ناعم يمنع التشويه، مع ضبط أعلى ذروة على level. */
        fun render(level: Double): ShortArray {
            val peak = data.maxOfOrNull { abs(it) }?.takeIf { it > 0 } ?: 1.0
            val tail = 400
            return ShortArray(data.size) { i ->
                val shaped = tanh(data[i] / peak * 1.4) / tanh(1.4)
                (shaped * level * min(1.0, (data.size - i).toDouble() / tail) * 32000).toInt().toShort()
            }
        }
    }

    /** نقرة تقنية حادة. */
    fun click() = Mix(70).run {
        noise(0, 12, 0.9, 9000.0, 5000.0)
        tone(0, 45, 3200.0, 1900.0, 0.8, decay = 5.0, attackMs = 0.3)
        tone(8, 55, 1250.0, 1250.0, 0.35, decay = 6.0, fm = 1.5)
        render(0.42)
    }

    /** انتقال بين التبويبات. */
    fun nav() = Mix(190).run {
        tone(0, 90, 620.0, 1250.0, 0.7, fm = 2.0)
        tone(55, 130, 1870.0, 1870.0, 0.45, decay = 4.0, fm = 0.8)
        echo(45, 0.25)
        render(0.42)
    }

    /** شحن طاقة متصاعد لتحسين الذاكرة. */
    fun charge() = Mix(1150).run {
        tone(0, 900, 110.0, 880.0, 0.7, decay = 0.2, fm = 3.0, attackMs = 60.0, tremolo = 11.0)
        tone(0, 900, 221.0, 1765.0, 0.3, decay = 0.2, attackMs = 200.0, tremolo = 11.0)
        noise(150, 750, 0.5, 500.0, 9000.0, rising = true)
        listOf(880.0, 1108.7, 1318.5, 1760.0).forEachIndexed { i, note ->
            tone(830 + i * 45, 230, note, note, 0.45, decay = 3.5, fm = 0.6)
        }
        echo(70, 0.2)
        render(0.6)
    }

    /** انطلاق تيربو: شحن سريع ثم ضربة عميقة واندفاع. */
    fun turbo() = Mix(1350).run {
        tone(0, 330, 140.0, 1900.0, 0.55, decay = 0.1, fm = 4.0, attackMs = 40.0, tremolo = 18.0)
        noise(0, 330, 0.55, 600.0, 11000.0, rising = true)
        tone(320, 650, 160.0, 38.0, 1.3, decay = 2.6, attackMs = 3.0)
        noise(320, 800, 1.0, 9000.0, 250.0)
        tone(330, 850, 220.0, 222.0, 0.35, decay = 2.0, fm = 2.5)
        tone(330, 850, 330.0, 333.0, 0.3, decay = 2.0, fm = 2.0)
        tone(330, 850, 440.0, 444.0, 0.25, decay = 2.2, fm = 1.5)
        tone(360, 600, 900.0, 3600.0, 0.18, decay = 2.5)
        echo(95, 0.22)
        render(0.78)
    }

    /** تبريد: شحنة صاعدة قصيرة ثم لمعان جليدي هابط. */
    fun cool() = Mix(1300).run {
        tone(0, 450, 180.0, 1400.0, 0.6, decay = 0.3, fm = 2.0, attackMs = 50.0, tremolo = 13.0)
        noise(300, 800, 0.45, 12000.0, 1800.0)
        listOf(2637.0, 2093.0, 1760.0, 1318.5, 1046.5).forEachIndexed { i, note ->
            tone(430 + i * 95, 360, note, note * 0.98, 0.45, decay = 4.0, fm = 0.9)
        }
        echo(85, 0.3)
        render(0.55)
    }

    /** اكتمال العملية. */
    fun success() = Mix(480).run {
        listOf(1046.5, 1568.0, 2093.0).forEachIndexed { i, note ->
            tone(i * 70, 250, note, note, 0.6, decay = 4.0, fm = 0.7)
        }
        echo(60, 0.28)
        render(0.48)
    }

    /** تشغيل التطبيق. */
    fun startup() = Mix(1500).run {
        tone(0, 800, 70.0, 440.0, 0.8, decay = 0.3, fm = 2.0, attackMs = 120.0)
        noise(150, 650, 0.45, 300.0, 8000.0, rising = true)
        tone(780, 600, 110.0, 55.0, 1.0, decay = 2.5)
        listOf(440.0, 659.3, 880.0, 1318.5).forEachIndexed { i, note ->
            tone(780 + i * 60, 560, note, note, 0.35, decay = 2.5, fm = 1.2)
        }
        echo(110, 0.25)
        render(0.6)
    }
}
