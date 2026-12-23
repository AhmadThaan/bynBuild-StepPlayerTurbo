package com.stepplayer.turbo

/** يراقب سرعة ارتفاع الرام وهبوط البطارية من قياسات فعلية. */
object Trend {
    private data class Point(val time: Long, val ram: Float, val battery: Int?, val charging: Boolean)

    private val points = ArrayDeque<Point>()

    fun add(time: Long, ramPercent: Float, battery: Int?, charging: Boolean) {
        points.addLast(Point(time, ramPercent, battery, charging))
        while (points.isNotEmpty() && time - points.first().time > 180_000L) points.removeFirst()
    }

    fun clear() = points.clear()

    /** ram = true لتنبيه الرام، وإلا للبطارية. */
    data class Warning(val ram: Boolean, val change: Int, val seconds: Long)

    /** التنبيه الحالي، أو null إذا لم يوجد تغير سريع. */
    fun warning(): Warning? {
        val last = points.lastOrNull() ?: return null
        val recent = points.firstOrNull { last.time - it.time <= 30_000L } ?: return null
        if (last.time - recent.time >= 8_000L && last.ram - recent.ram >= 5f) {
            return Warning(true, (last.ram - recent.ram).toInt(), (last.time - recent.time) / 1000)
        }
        if (last.charging || last.battery == null) return null
        // أقدم قياس بعد آخر مرة كان الهاتف فيها على الشاحن
        val start = points.toList().takeLastWhile { !it.charging }.firstOrNull { it.battery != null } ?: return null
        val drop = (start.battery ?: return null) - last.battery
        return if (drop >= 2) Warning(false, drop, (last.time - start.time) / 1000) else null
    }
}
