package com.stepplayer.turbo

import android.content.Context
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

    /** ينهي الجلسة ويعيد أرقامها، أو null إذا كانت أقصر من 15 ثانية. */
    fun finish(): String? {
        if (!active) return null
        active = false
        val seconds = (SystemClock.elapsedRealtime() - startedAt) / 1000
        if (seconds < 15 || ramCount == 0) return null
        val jitter = if (pings.size < 2) 0 else pings.zipWithNext { a, b -> abs(a - b) }.average().toInt()
        val average = if (pings.isEmpty()) -1 else pings.average().toInt()
        return listOf(
            seconds, maxTemp?.let { "%.1f".format(Locale.US, it) } ?: "-", (ramSum / ramCount).toInt(),
            average, pings.maxOrNull() ?: -1L, jitter, failures
        ).joinToString(";")
    }

    /** يحوّل أرقام الجلسة إلى نص بلغة التطبيق الحالية. */
    fun describe(context: Context, data: String): String? {
        val v = data.split(";")
        if (v.size != 7) return null
        val seconds = v[0].toLongOrNull() ?: return null
        val network = if (v[3] == "-1") context.getString(R.string.s_no_net, v[6])
        else context.getString(R.string.s_net, v[3], v[4], v[5], v[6])
        val temp = if (v[1] == "-") context.getString(R.string.na) else "${v[1]}°C"
        return context.getString(
            R.string.s_report, (seconds / 60).toString(), (seconds % 60).toString(), temp, v[2], network
        )
    }
}
