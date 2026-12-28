package com.stepplayer.turbo

import android.content.Context
import java.util.TimeZone
import kotlin.random.Random

enum class Drill(val title: Int, val hint: Int) {
    FLICK(R.string.drill_flick, R.string.hint_flick),
    TRACK(R.string.drill_track, R.string.hint_track),
    RECOIL(R.string.drill_recoil, R.string.hint_recoil),
    GYRO(R.string.drill_gyro, R.string.hint_gyro)
}

/** حفظ النقاط والرتبة والسلسلة وخريطة الضعف ورموز التحدي. */
object Warmup {
    private val RANKS = listOf(
        0 to R.string.rank_bronze, 3000 to R.string.rank_silver, 10000 to R.string.rank_gold,
        25000 to R.string.rank_diamond, 60000 to R.string.rank_legend
    )

    fun xp(context: Context) = Prefs.get(context).getInt("wuXp", 0)
    fun rankName(context: Context): String = context.getString(RANKS.last { xp(context) >= it.first }.second)
    fun nextRankAt(context: Context): Int? = RANKS.firstOrNull { it.first > xp(context) }?.first

    fun today(): Long {
        val now = System.currentTimeMillis()
        return (now + TimeZone.getDefault().getOffset(now)) / 86_400_000L
    }

    /** السلسلة تبقى حية إذا كان آخر تمرين اليوم أو أمس. */
    fun streak(context: Context): Int {
        val prefs = Prefs.get(context)
        return if (today() - prefs.getLong("wuDay", -10L) <= 1) prefs.getInt("wuStreak", 0) else 0
    }

    /** أفضل نتيجة للتمرين اليومي لكل يوم. */
    fun history(context: Context): Map<Long, Int> =
        Prefs.get(context).getString("wuHistory", "").orEmpty().split(",").mapNotNull {
            val parts = it.split(":")
            val day = parts.getOrNull(0)?.toLongOrNull()
            val score = parts.getOrNull(1)?.toIntOrNull()
            if (day != null && score != null) day to score else null
        }.toMap()

    fun record(context: Context, earnedXp: Int, dailyScore: Int?) {
        val prefs = Prefs.get(context)
        val today = today()
        val last = prefs.getLong("wuDay", -10L)
        val streak = when (today - last) {
            0L -> prefs.getInt("wuStreak", 1)
            1L -> prefs.getInt("wuStreak", 0) + 1
            else -> 1
        }
        val history = history(context).toMutableMap()
        if (dailyScore != null) history[today] = maxOf(dailyScore, history[today] ?: 0)
        prefs.edit().putInt("wuXp", xp(context) + earnedXp).putLong("wuDay", today).putInt("wuStreak", streak)
            .putString("wuHistory", history.entries.sortedBy { it.key }.takeLast(14).joinToString(",") { "${it.key}:${it.value}" })
            .apply()
    }

    // خريطة الضعف: 9 مناطق (3×3)، مجموع أزمنة الاستجابة وعددها
    fun addZones(context: Context, samples: List<Pair<Int, Long>>) {
        val prefs = Prefs.get(context)
        val edit = prefs.edit()
        samples.groupBy({ it.first }, { it.second }).forEach { (zone, times) ->
            edit.putLong("wuSum$zone", prefs.getLong("wuSum$zone", 0) + times.sum())
            edit.putInt("wuCount$zone", prefs.getInt("wuCount$zone", 0) + times.size)
        }
        edit.apply()
    }

    /** متوسط كل منطقة، أو null إذا كانت عيناتها أقل من 3. */
    fun zoneAverages(context: Context): List<Int?> {
        val prefs = Prefs.get(context)
        return List(9) {
            val count = prefs.getInt("wuCount$it", 0)
            if (count < 3) null else (prefs.getLong("wuSum$it", 0) / count).toInt()
        }
    }

    fun weakness(context: Context): String {
        val zones = zoneAverages(context)
        val known = zones.filterNotNull()
        if (known.size < 4) return context.getString(R.string.weak_need_data)
        val average = known.average()
        val worst = zones.indices.filter { zones[it] != null }.maxByOrNull { zones[it] ?: 0 } ?: 0
        val gap = ((zones[worst] ?: 0) - average).toInt()
        if (gap < 40) return context.getString(R.string.weak_none)
        val name = context.resources.getStringArray(R.array.zones)[worst]
        return context.getString(R.string.weak_zone, name, gap.toString())
    }

    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun newCode(): String = (1..6).map { ALPHABET[Random.nextInt(ALPHABET.length)] }.joinToString("")

    /** الرمز نفسه يعطي البذرة نفسها على كل هاتف، أو null إذا كان غير صالح. */
    fun seed(code: String): Long? {
        if (code.length != 6 || code.any { it !in ALPHABET }) return null
        return code.fold(0L) { total, c -> total * ALPHABET.length + ALPHABET.indexOf(c) }
    }
}
