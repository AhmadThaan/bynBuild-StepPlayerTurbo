package com.stepplayer.turbo

import android.os.SystemClock
import java.util.Locale
import kotlin.math.abs

/** قياسات جلسة اللعب الحالية. */
object Session {
    var active = false
        private set
    private var startedAt = 0L
    private var maxTemp: Float? = null
    private var ramSum = 0.0
    private var ramCount = 0
    private val pings = mutableListOf<Long>()
    private var failures = 0

    fun begin() {
        active = true
        startedAt = SystemClock.elapsedRealtime()
        maxTemp = null
        ramSum = 0.0
        ramCount = 0
        pings.clear()
        failures = 0
    }

    fun sample(temp: Float?, ramPercent: Float, ping: Long?) {
        if (!active) return
        if (temp != null) maxTemp = maxOf(temp, maxTemp ?: temp)
        ramSum += ramPercent
        ramCount++
        if (ping == null) failures++ else pings.add(ping)
    }

    /** ينهي الجلسة ويعيد التقرير، أو null إذا كانت أقصر من 15 ثانية. */
    fun finish(): String? {
        if (!active) return null
        active = false
        val seconds = (SystemClock.elapsedRealtime() - startedAt) / 1000
        if (seconds < 15 || ramCount == 0) return null
        val jitter = if (pings.size < 2) 0 else pings.zipWithNext { a, b -> abs(a - b) }.average().toInt()
        val network = if (pings.isEmpty()) "لا توجد قياسات ناجحة (فشل $failures)" else
            "متوسط ${pings.average().toInt()} ms · أعلى ${pings.maxOrNull()} ms · تذبذب $jitter ms · فشل $failures"
        val temp = maxTemp?.let { "%.1f°C".format(Locale.US, it) } ?: "غير متاحة"
        return "المدة: ${seconds / 60} د ${seconds % 60} ث\nأعلى حرارة: $temp\n" +
            "متوسط استهلاك الرام: ${(ramSum / ramCount).toInt()}%\nالشبكة: $network"
    }
}
