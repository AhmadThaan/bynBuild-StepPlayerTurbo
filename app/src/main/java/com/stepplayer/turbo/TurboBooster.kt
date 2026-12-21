package com.stepplayer.turbo

import android.app.ActivityManager
import android.content.Context

object TurboBooster {

    data class Result(val beforeMb: Long, val afterMb: Long) {
        val freedMb get() = (afterMb - beforeMb).coerceAtLeast(0)
    }

    /** يُستدعى من خيط خلفي. الأرقام مقاسة قبل التنظيف وبعده. */
    fun boost(context: Context): Result {
        val before = SystemStats.ram(context).availableMb
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        context.packageManager.getInstalledApplications(0)
            .filter { it.packageName != context.packageName }
            .forEach {
                try {
                    manager.killBackgroundProcesses(it.packageName)
                } catch (_: SecurityException) {
                }
            }
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        context.externalCacheDir?.listFiles()?.forEach { it.deleteRecursively() }
        try {
            Thread.sleep(600) // مهلة ليحرر النظام الذاكرة
        } catch (_: InterruptedException) {
        }
        return Result(before, SystemStats.ram(context).availableMb)
    }
}
