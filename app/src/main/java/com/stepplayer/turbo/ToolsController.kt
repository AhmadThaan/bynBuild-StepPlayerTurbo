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
            Events.crosshair(activity, "app")
            if (!ensureOverlay()) return@setOnClickListener
            val prefs = Prefs.get(activity)
            val toggle = {
                prefs.edit().putBoolean("cross", !prefs.getBoolean("cross", false)).apply()
                GameService.sync(activity)
                activity.pulse()
                refresh()
            }
            toggle()
            activity.adBreak()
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

        ui.swHud.setOnClickListener {
            if (ui.swHud.isChecked && !ensureOverlay()) {
                ui.swHud.isChecked = false
                return@setOnClickListener
            }
            Prefs.get(activity).edit().putBoolean("hudMini", false).apply()
            if (!ui.swHud.isChecked) {
                toggle("hud", false)
            } else {
                ui.swHud.isChecked = false
                Ads.withReward(activity) {
                    ui.swHud.isChecked = true
                    toggle("hud", true)
                }
            }
        }
        ui.swAuto.setOnClickListener {
            if (!ui.swAuto.isChecked) {
                toggle("auto", false)
            } else {
                ui.swAuto.isChecked = false
                Ads.withReward(activity) {
                    ui.swAuto.isChecked = true
                    toggle("auto", true)
                }
            }
        }
        ui.swDnd.setOnClickListener {
            if (ui.swDnd.isChecked && !SystemModes.hasDndAccess(activity)) {
                ui.swDnd.isChecked = false
                toast(activity.getString(R.string.need_dnd))
                open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                return@setOnClickListener
            }
            Prefs.get(activity).edit().putBoolean("dnd", ui.swDnd.isChecked).apply()
            Fx.success(activity)
        }
        ui.swThermal.setOnClickListener {
            val enabled = ui.swThermal.isChecked
            if (!enabled && Prefs.get(activity).getBoolean("thermalDimmed", false)) {
                SystemModes.restoreScreen(activity)
                Prefs.get(activity).edit().putBoolean("thermalDimmed", false).apply()
            }
            toggle("thermal", enabled)
            if (enabled && !Settings.System.canWrite(activity)) {
                toast(activity.getString(R.string.thermal_need_perm))
                activity.requestWriteSettings()
            }
        }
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
        ui.btnCross.text = activity.getString(if (prefs.getBoolean("cross", false)) R.string.cross_hide else R.string.cross_show)
        colors.forEach { (color, chip) -> chip.isSelected = Prefs.crossColor(activity) == color }
        ui.crossSize.progress = Prefs.crossSize(activity)
        ui.crossPreview.text = activity.getString(R.string.size, Prefs.crossSize(activity).toString())
        ui.swHud.isChecked = prefs.getBoolean("hud", false) && Settings.canDrawOverlays(activity)
        ui.swAuto.isChecked = prefs.getBoolean("auto", false)
        ui.swDnd.isChecked = prefs.getBoolean("dnd", false) && SystemModes.hasDndAccess(activity)
        ui.swThermal.isChecked = prefs.getBoolean("thermal", false)
        val report = prefs.getString("reportData", null)?.let { Session.describe(activity, it) }
        ui.postReport.text = report ?: activity.getString(R.string.post_empty)
    }

    private fun updateAnalysis() {
        val frequencies = SystemStats.cpuFrequencies()
        ui.cpuText.text = if (frequencies.all { it == null }) {
            activity.getString(R.string.cpu_cores, frequencies.size.toString())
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
            activity.getString(R.string.battery_line, temp, volt, charge)
    }

    private fun setMode(max: Boolean) {
        if (Prefs.turboMax(activity) == max) {
            activity.adBreak()
            return
        }
        Ads.pending = true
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
        toast(activity.getString(R.string.need_overlay))
        open(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${activity.packageName}")
            )
        )
        return false
    }

    private fun open(intent: Intent) {
        try {
            activity.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            activity.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun toast(message: String) = Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
}
