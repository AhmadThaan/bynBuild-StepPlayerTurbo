package com.stepplayer.turbo

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import java.io.File

object TurboBooster {

    data class Result(
        val beforeMb: Long, val afterMb: Long, val totalMb: Long,
        val cacheBytes: Long, val requested: Int
    ) {
        val freedMb get() = (afterMb - beforeMb).coerceAtLeast(0)

        fun report(context: Context): String {
            val note = if (Build.VERSION.SDK_INT >= 34)
                "\n" + context.getString(R.string.android14_note) else ""
            return context.getString(
                R.string.boost_report, freedMb.toString(), beforeMb.toString(), afterMb.toString(),
                totalMb.toString(), requested.toString(), (cacheBytes / 1024).toString()
            ) + note
        }
    }

    /** يُستدعى من خيط خلفي. الأرقام مقاسة قبل التنظيف وبعده. */
    fun boost(context: Context, keep: String? = null): Result {
        val before = SystemStats.ram(context)
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        var requested = 0
        context.packageManager.getInstalledApplications(0)
            .filter { it.packageName != context.packageName && it.packageName != keep }
            .forEach {
                try {
                    manager.killBackgroundProcesses(it.packageName)
                    requested++
                } catch (_: SecurityException) {
                }
            }
        var cache = 0L
        listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { dir ->
            dir.listFiles()?.forEach { file: File ->
                val size = file.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
                if (file.deleteRecursively()) cache += size
            }
        }
        try {
            Thread.sleep(600) // مهلة ليحرر النظام الذاكرة
        } catch (_: InterruptedException) {
        }
        return Result(before.availableMb, SystemStats.ram(context).availableMb, before.totalMb, cache, requested)
    }
}
