package com.stepplayer.turbo

import kotlin.math.roundToInt

/** جاهزية المباراة من 100 بناءً على قراءات حقيقية. */
object Readiness {
    enum class Verdict { READY, HOT, CHARGE, RAM, GOOD, NOT_READY }

    /** level: صفر أخضر، 1 برتقالي، 2 أحمر. */
    data class Result(val score: Int, val verdict: Verdict) {
        val level: Int
            get() = when {
                score < 70 -> 2
                score < 85 || verdict != Verdict.READY -> 1
                else -> 0
            }
    }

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
            batteryTemp != null && batteryTemp >= 40f -> Verdict.HOT
            batteryPercent != null && batteryPercent < 20 && !charging -> Verdict.CHARGE
            score >= 85 -> Verdict.READY
            lowMemory || ramPercent >= 75f -> Verdict.RAM
            score >= 70 -> Verdict.GOOD
            else -> Verdict.NOT_READY
        }
        return Result(score, verdict)
    }
}
