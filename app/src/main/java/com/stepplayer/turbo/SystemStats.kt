package com.stepplayer.turbo

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.view.Display

object SystemStats {

    data class Ram(val totalMb: Long, val availableMb: Long) {
        val usedMb get() = totalMb - availableMb
        val usedPercent get() = if (totalMb > 0) usedMb * 100f / totalMb else 0f
    }

    /** temperature أو percent تكون null إذا لم يوفرها الجهاز. */
    data class Battery(val temperature: Float?, val percent: Int?)

    fun ram(context: Context): Ram {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        return Ram(info.totalMem / MB, info.availMem / MB)
    }

    fun battery(context: Context): Battery {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val temp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return Battery(
            if (temp == Int.MIN_VALUE) null else temp / 10f,
            if (level >= 0 && scale > 0) level * 100 / scale else null
        )
    }

    private fun display(context: Context): Display? =
        (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
            .getDisplay(Display.DEFAULT_DISPLAY)

    fun currentRefreshRate(context: Context): Float = display(context)?.refreshRate ?: 60f

    fun maxRefreshRate(context: Context): Float =
        display(context)?.supportedModes?.maxOfOrNull { it.refreshRate } ?: currentRefreshRate(context)

    private const val MB = 1024L * 1024L
}
