package com.stepplayer.turbo

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.view.Display
import java.io.File
import java.io.IOException

object SystemStats {

    data class Ram(val totalMb: Long, val availableMb: Long, val low: Boolean) {
        val usedMb get() = totalMb - availableMb
        val usedPercent get() = if (totalMb > 0) usedMb * 100f / totalMb else 0f
    }

    /** temperature أو percent تكون null إذا لم يوفرها الجهاز. */
    data class Battery(val temperature: Float?, val percent: Int?, val voltageMv: Int?, val charging: Boolean)

    fun ram(context: Context): Ram {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        return Ram(info.totalMem / MB, info.availMem / MB, info.lowMemory)
    }

    fun battery(context: Context): Battery {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val temp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return Battery(
            if (temp == Int.MIN_VALUE) null else temp / 10f,
            if (level >= 0 && scale > 0) level * 100 / scale else null,
            intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)?.takeIf { it > 0 },
            (intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        )
    }

    /** أعلى حرارة بين مستشعرات المعالج في /sys/class/thermal، أو null إذا منعها النظام. */
    fun cpuTemperature(): Float? {
        var highest: Float? = null
        for (zone in 0 until 100) {
            val base = "/sys/class/thermal/thermal_zone$zone"
            val type = readLine("$base/type")?.lowercase() ?: continue
            if (type == "soc" || NOT_CPU.any { type.contains(it) }) continue
            if (type !in CLUSTER_ZONES && CPU_ZONES.none { type.contains(it) }) continue
            var value = readLine("$base/temp")?.toFloatOrNull() ?: continue
            if (value > 1000f) value /= 1000f else if (value > 200f) value /= 10f
            if (value < 10f || value > 120f) continue
            highest = maxOf(value, highest ?: value)
        }
        return highest
    }

    /** حالة الحرارة التي يعلنها أندرويد 10 وما بعده. */
    fun thermalStatus(context: Context): String? {
        if (Build.VERSION.SDK_INT < 29) return null
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val label = when (power.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> R.string.th_none
            PowerManager.THERMAL_STATUS_LIGHT -> R.string.th_light
            PowerManager.THERMAL_STATUS_MODERATE -> R.string.th_moderate
            else -> R.string.th_severe
        }
        return context.getString(label)
    }

    private fun readLine(path: String): String? = try {
        File(path).readText().trim()
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private val CPU_ZONES = listOf("cpu", "tsens", "soc", "apss")

    /** أسماء أنوية المعالج في أجهزة Exynos و Tensor. */
    private val CLUSTER_ZONES = listOf("big", "mid", "little")

    /** قراءات كهربائية تحمل أسماء مشابهة لكنها ليست حرارة. */
    private val NOT_CPU = listOf("bcl", "ibat", "vbat", "lowf")

    /** تردد كل نواة بالميغاهرتز، أو null إذا كانت متوقفة أو يمنع النظام قراءتها. */
    fun cpuFrequencies(): List<Long?> = List(Runtime.getRuntime().availableProcessors()) { core ->
        try {
            File("/sys/devices/system/cpu/cpu$core/cpufreq/scaling_cur_freq")
                .readText().trim().toLong() / 1000
        } catch (_: IOException) {
            null
        } catch (_: NumberFormatException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun display(context: Context): Display? =
        (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
            .getDisplay(Display.DEFAULT_DISPLAY)

    fun currentRefreshRate(context: Context): Float = display(context)?.refreshRate ?: 60f

    fun maxRefreshRate(context: Context): Float =
        display(context)?.supportedModes?.maxOfOrNull { it.refreshRate } ?: currentRefreshRate(context)

    private const val MB = 1024L * 1024L
}
