package com.stepplayer.turbo

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.widget.Toast
import com.stepplayer.turbo.databinding.ViewDashboardBinding
import java.util.Locale
import java.util.concurrent.Executors

/** بطاقة الجاهزية والعدادات الثلاثة والتنبيه الاستباقي. */
class DashboardController(private val activity: MainActivity, private val ui: ViewDashboardBinding) {

    private val handler = Handler(Looper.getMainLooper())
    private val reader = Executors.newSingleThreadExecutor()

    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1500)
        }
    }

    init {
        ui.btnRam.setOnClickListener { activity.deepBoost { showReport(it) } }
        ui.btnCool.setOnClickListener { activity.coolPhone { showReport(it) } }
        ui.btnRestore.setOnClickListener {
            val done = SystemModes.restoreScreen(activity)
            if (done) Prefs.get(activity).edit().putBoolean("thermalDimmed", false).apply()
            toast(if (done) "تمت استعادة السطوع" else "لا يوجد سطوع لاستعادته")
        }
        ui.btnSaver.setOnClickListener { toggleSaver() }
    }

    fun start() {
        stop()
        ticker.run()
    }

    fun stop() = handler.removeCallbacks(ticker)

    fun release() {
        stop()
        reader.shutdownNow()
    }

    private fun showReport(text: String) {
        ui.report.text = text
        ui.report.visibility = View.VISIBLE
        refresh()
    }

    private fun toggleSaver() {
        val enable = !Prefs.get(activity).getBoolean("saver", false)
        SystemModes.setSaver(activity, enable)
        Fx.success(activity)
        activity.pulse()
        refresh()
        if (!enable) return
        if (!Settings.System.canWrite(activity)) {
            toast("أوقفت المزامنة. لخفض السطوع امنح صلاحية تعديل الإعدادات")
            activity.requestWriteSettings()
            return
        }
        AlertDialog.Builder(activity)
            .setMessage("تم إيقاف المزامنة وخفض السطوع. هل تريد فتح موفر الطاقة في النظام أيضاً؟")
            .setPositiveButton("فتح") { _, _ ->
                try {
                    activity.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
                } catch (_: ActivityNotFoundException) {
                    activity.startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
            .setNegativeButton("لا", null)
            .show()
    }

    /** قراءة مستشعرات المعالج تتم في خيط خلفي لأنها تفتح عدة ملفات. */
    private fun refresh() {
        if (reader.isShutdown) return
        reader.execute {
            val cpu = SystemStats.cpuTemperature()
            handler.post { if (!reader.isShutdown) render(cpu) }
        }
    }

    private fun render(cpu: Float?) {
        val ram = SystemStats.ram(activity)
        val battery = SystemStats.battery(activity)
        val temp = battery.temperature

        val result = Readiness.evaluate(ram.usedPercent, ram.low, temp, cpu, battery.percent, battery.charging)
        val color = if (result.score >= 80) Palette.OK else if (result.score >= 60) Palette.GOLD else Palette.RED
        ui.score.text = "${result.score}%"
        ui.score.setTextColor(color)
        ui.verdict.text = result.verdict
        ui.verdict.setTextColor(color)
        ui.details.text = result.details

        Trend.add(SystemClock.elapsedRealtime(), ram.usedPercent, battery.percent, battery.charging)
        val warning = Trend.warning()
        ui.alert.visibility = if (warning == null) View.GONE else View.VISIBLE
        ui.alert.text = warning.orEmpty()

        val ramColor = if (ram.usedPercent >= 75f) Palette.RED else Palette.CYAN
        ui.ramGauge.update(ram.usedPercent / 100f, "${ram.usedPercent.toInt()}%", "RAM", ramColor)
        val freed = Prefs.get(activity).getLong("lastFreed", -1L)
        ui.ramText.text = "مستخدم ${gigabytes(ram.usedMb)}\nمتاح ${gigabytes(ram.availableMb)}" +
            if (freed >= 0) "\nآخر تنظيف: $freed MB" else ""

        val heatColor = if (temp != null && temp >= 40f) Palette.RED
        else if (temp != null && temp >= 37.5f) Palette.GOLD else Palette.OK
        ui.batteryGauge.update(
            (battery.percent ?: 0) / 100f, battery.percent?.let { "$it%" } ?: "—", "البطارية", heatColor
        )
        ui.batteryText.text = if (temp == null) "الحرارة غير متاحة" else {
            val state = if (temp >= 40f) "حرارة مرتفعة" else if (temp >= 37.5f) "دافئة" else "الحرارة مثالية"
            "$state\n${"%.1f".format(Locale.US, temp)}°" + if (battery.charging) "\nيشحن" else ""
        }
        ui.btnSaver.text = if (Prefs.get(activity).getBoolean("saver", false)) "إيقاف التوفير" else "توفير الطاقة"

        val cpuColor = if (cpu != null && cpu >= 75f) Palette.RED
        else if (cpu != null && cpu >= 60f) Palette.GOLD else Palette.CYAN
        ui.cpuGauge.update(
            (cpu ?: 0f) / 100f, cpu?.let { "${it.toInt()}°" } ?: "—", "CPU", cpuColor
        )
        ui.cpuTempText.text = if (cpu != null) {
            if (cpu >= 75f) "المعالج ساخن" else if (cpu >= 60f) "المعالج دافئ" else "المعالج مستقر"
        } else {
            "النظام يمنع قراءتها" + (SystemStats.thermalStatus(activity)?.let { "\nحالة الجهاز: $it" } ?: "")
        }
    }

    private fun gigabytes(mb: Long) = "%.1fGB".format(Locale.US, mb / 1024f)

    private fun toast(message: String) = Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
}
