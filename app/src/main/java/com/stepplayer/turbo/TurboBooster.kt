package com.stepplayer.turbo

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import java.io.File

object TurboBooster {

    data class Result(
        val beforeMb: Long, val afterMb: Long, val totalMb: Long,
        val cacheBytes: Long, val requested: Int, val apps: List<String> = emptyList()
    ) {
        val freedMb get() = (afterMb - beforeMb).coerceAtLeast(0)

        fun report(context: Context): String {
            val note = if (Build.VERSION.SDK_INT >= 34)
                "\n" + context.getString(R.string.android14_note) else ""
            val memory = if (freedMb > 0) "$freedMb MB" else context.getString(R.string.no_change)
            return context.getString(
                R.string.boost_report, memory, beforeMb.toString(), afterMb.toString(),
                totalMb.toString(), requested.toString(), (cacheBytes / 1024).toString()
            ) + note
        }
    }

    /** يُستدعى من خيط خلفي. الأرقام مقاسة قبل التنظيف وبعده. */
    fun boost(context: Context, keep: String? = null): Result {
        val before = SystemStats.ram(context)
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val passes = DeviceProfile.tier(before.totalMb).passes
        var requested = 0
        // أسماء تطبيقات المستخدم النشطة التي أُرسل لها طلب إيقاف (للعرض على الرادار)
        val names = mutableListOf<String>()
        context.packageManager.getInstalledApplications(0)
            .filter { it.packageName != context.packageName && it.packageName != keep }
            .forEach {
                try {
                    repeat(passes) { _ -> manager.killBackgroundProcesses(it.packageName) }
                    requested++
                    if (it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_STOPPED) == 0) {
                        names.add(context.packageManager.getApplicationLabel(it).toString())
                    }
                } catch (_: SecurityException) {
                }
            }
        var cache = 0L
        // نُبقي ملفات آخر ساعة لأن إعلانات محمّلة وملفات مفتوحة قد تكون بينها
        val old = System.currentTimeMillis() - 60 * 60 * 1000L
        listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { dir ->
            dir.walkBottomUp().filter { it != dir }.forEach { file: File ->
                if (file.isFile && file.lastModified() < old) {
                    val size = file.length()
                    if (file.delete()) cache += size
                } else if (file.isDirectory) {
                    file.delete() // لا يُحذف إلا إن كان فارغاً
                }
            }
        }
        try {
            Thread.sleep(600) // مهلة ليحرر النظام الذاكرة
        } catch (_: InterruptedException) {
        }
        return Result(before.availableMb, SystemStats.ram(context).availableMb, before.totalMb, cache, requested, names)
    }
}
