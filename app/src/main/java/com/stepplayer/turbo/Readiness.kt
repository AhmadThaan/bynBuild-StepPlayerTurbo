package com.stepplayer.turbo

import kotlin.math.roundToInt

/** جاهزية المباراة من 100 بناءً على قراءات حقيقية، مع تفصيل الخصم. */
object Readiness {
    data class Result(val score: Int, val verdict: String, val details: String)

    fun evaluate(
        ramPercent: Float, lowMemory: Boolean, batteryTemp: Float?, cpuTemp: Float?,
        batteryPercent: Int?, charging: Boolean
    ): Result {
        val ram = (((ramPercent - 60f).coerceAtLeast(0f)).roundToInt()).coerceAtMost(40) +
            if (lowMemory) 15 else 0
        val heat = ((((batteryTemp ?: 0f) - 36f).coerceAtLeast(0f) * 5f).roundToInt()).coerceAtMost(35)
        val cpu = (((cpuTemp ?: 0f) - 60f).coerceAtLeast(0f).roundToInt()).coerceAtMost(15)
        val battery = if (batteryPercent == null || charging || batteryPercent >= 30) 0
        else (((30 - batteryPercent) * 0.8f).roundToInt()).coerceAtMost(25)
        val score = (100 - ram - heat - cpu - battery).coerceIn(0, 100)

        val verdict = when {
            batteryTemp != null && batteryTemp >= 40f -> "برّد الهاتف أولاً"
            batteryPercent != null && batteryPercent < 20 && !charging -> "اشحن الهاتف أولاً"
            lowMemory || ramPercent >= 75f -> "يحتاج تنظيف الرام أولاً"
            score >= 80 -> "ممتاز للمباريات ✅"
            score >= 60 -> "جيد، يمكنك اللعب"
            else -> "غير جاهز حالياً"
        }
        return Result(score, verdict, "الخصم: رام $ram · حرارة ${heat + cpu} · شحن $battery")
    }
}
