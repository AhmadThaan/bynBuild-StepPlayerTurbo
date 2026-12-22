package com.stepplayer.turbo

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.SeekBar
import android.widget.Toast
import com.stepplayer.turbo.databinding.ViewToolsBinding
import java.util.Locale

/** بطاقات التحليل والأدوات المشتركة بين قسم الباتل رويال وقسم كل الألعاب. */
class ToolsController(private val activity: MainActivity, private val ui: ViewToolsBinding) {

    private val handler = Handler(Looper.getMainLooper())
    private val colors = listOf(Palette.RED to ui.colorRed, Palette.OK to ui.colorGreen, Palette.CYAN to ui.colorCyan)

    private val ticker = object : Runnable {
        override fun run() {
            updateAnalysis()
            handler.postDelayed(this, 1500)
        }
    }

    init {
        ui.modeBalanced.setOnClickListener { setMode(false) }
        ui.modeMax.setOnClickListener { setMode(true) }

        ui.btnCross.setOnClickListener {
            if (!ensureOverlay()) return@setOnClickListener
            val prefs = Prefs.get(activity)
            prefs.edit().putBoolean("cross", !prefs.getBoolean("cross", false)).apply()
            GameService.sync(activity)
            activity.pulse()
            refresh()
        }
        colors.forEach { (color, chip) ->
            chip.setOnClickListener {
                Prefs.setCrossColor(activity, color)
                applyCross()
            }
        }
        ui.crossSize.min = 12
        ui.crossSize.max = 80
        ui.crossSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    Prefs.setCrossSize(activity, progress)
                    refresh()
                }
            }

            override fun onStartTrackingTouch(bar: SeekBar) = Unit
            override fun onStopTrackingTouch(bar: SeekBar) = applyCross()
        })

        ui.btnCool.setOnClickListener { activity.coolPhone { ui.toolReport.show(it) } }
        ui.btnRestore.setOnClickListener {
            toast(if (SystemModes.restoreScreen(activity)) "تمت استعادة السطوع" else "لا يوجد سطوع لاستعادته")
        }
        ui.btnDeep.setOnClickListener { activity.deepBoost { ui.toolReport.show(it) } }

        ui.swHud.setOnClickListener {
            if (ui.swHud.isChecked && !ensureOverlay()) {
                ui.swHud.isChecked = false
                return@setOnClickListener
            }
            toggle("hud", ui.swHud.isChecked)
        }
        ui.swAuto.setOnClickListener { toggle("auto", ui.swAuto.isChecked) }
        ui.swDnd.setOnClickListener {
            if (ui.swDnd.isChecked && !SystemModes.hasDndAccess(activity)) {
                ui.swDnd.isChecked = false
                toast("امنح التطبيق الوصول إلى عدم الإزعاج ثم فعّل المفتاح")
                open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                return@setOnClickListener
            }
            Prefs.get(activity).edit().putBoolean("dnd", ui.swDnd.isChecked).apply()
            Fx.success(activity)
        }
        ui.swSaver.setOnClickListener {
            SystemModes.setSaver(activity, ui.swSaver.isChecked)
            if (ui.swSaver.isChecked && !Settings.System.canWrite(activity)) {
                toast("أوقفت المزامنة. لخفض السطوع امنح صلاحية تعديل الإعدادات")
                requestWriteSettings()
            }
            Fx.success(activity)
        }
        ui.btnSystemSaver.setOnClickListener { open(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) }
    }

    fun start() {
        stop()
        refresh()
        ticker.run()
    }

    fun stop() = handler.removeCallbacks(ticker)

    fun refresh() {
        val prefs = Prefs.get(activity)
        val max = Prefs.turboMax(activity)
        ui.modeMax.isSelected = max
        ui.modeBalanced.isSelected = !max
        ui.btnCross.text = if (prefs.getBoolean("cross", false)) "🎯 إخفاء مؤشر التصويب" else "🎯 إظهار مؤشر التصويب"
        colors.forEach { (color, chip) -> chip.isSelected = Prefs.crossColor(activity) == color }
        ui.crossSize.progress = Prefs.crossSize(activity)
        ui.crossPreview.text = "الحجم ${Prefs.crossSize(activity)}dp"
        ui.swHud.isChecked = prefs.getBoolean("hud", false) && Settings.canDrawOverlays(activity)
        ui.swAuto.isChecked = prefs.getBoolean("auto", false)
        ui.swDnd.isChecked = prefs.getBoolean("dnd", false) && SystemModes.hasDndAccess(activity)
        ui.swSaver.isChecked = prefs.getBoolean("saver", false)
        val report = prefs.getString("report", null)
        ui.postReport.text = report ?: "يظهر هنا ملخص آخر جلسة لعب تشغّلها من التطبيق (15 ثانية على الأقل)."
    }

    private fun android.widget.TextView.show(value: String) {
        text = value
        visibility = android.view.View.VISIBLE
    }

    private fun updateAnalysis() {
        val frequencies = SystemStats.cpuFrequencies()
        ui.cpuText.text = if (frequencies.all { it == null }) {
            "المعالج: ${frequencies.size} أنوية · النظام يمنع قراءة التردد"
        } else {
            frequencies.mapIndexed { i, mhz -> "CPU$i ${mhz?.let { "$it MHz" } ?: "—"}" }
                .chunked(2).joinToString("\n") { it.joinToString("     ") }
        }
        val ram = SystemStats.ram(activity)
        val battery = SystemStats.battery(activity)
        val temp = battery.temperature?.let { "%.1f°C".format(Locale.US, it) } ?: "—"
        val volt = battery.voltageMv?.let { "$it mV" } ?: "—"
        val charge = battery.percent?.let { "$it%" } ?: "—"
        ui.memText.text = "RAM ${ram.usedMb} / ${ram.totalMb} MB (${ram.usedPercent.toInt()}%)\n" +
            "البطارية: $temp · $volt · $charge"
    }

    private fun setMode(max: Boolean) {
        if (Prefs.turboMax(activity) == max) return
        Prefs.setTurboMax(activity, max)
        Fx.turbo(activity)
        activity.recreate()
    }

    private fun applyCross() {
        if (Prefs.get(activity).getBoolean("cross", false)) GameService.sync(activity)
        refresh()
    }

    private fun toggle(key: String, value: Boolean) {
        Prefs.get(activity).edit().putBoolean(key, value).apply()
        if (value) activity.askNotifications()
        GameService.sync(activity)
        activity.pulse()
        Fx.success(activity)
    }

    private fun ensureOverlay(): Boolean {
        if (Settings.canDrawOverlays(activity)) return true
        toast("فعّل \"الظهور فوق التطبيقات\" ثم أعد المحاولة")
        open(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${activity.packageName}")
            )
        )
        return false
    }

    fun requestWriteSettings() = open(
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${activity.packageName}"))
    )

    private fun open(intent: Intent) {
        try {
            activity.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            activity.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun toast(message: String) = Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
}
