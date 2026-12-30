package com.stepplayer.turbo

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast
import com.stepplayer.turbo.databinding.ViewToolsBinding
import java.util.Locale

/** بطاقات التحليل والأدوات المشتركة بين قسم الباتل رويال وقسم كل الألعاب. */
class ToolsController(private val activity: MainActivity, private val ui: ViewToolsBinding, private val postReport: TextView) {

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            updateAnalysis()
            handler.postDelayed(this, 1500)
        }
    }

    init {
        ui.modeBalanced.setOnClickListener { Ads.tap(activity) { setMode(false) } }
        ui.modeMax.setOnClickListener { Ads.tap(activity) { setMode(true) } }

        ui.btnCross.setOnClickListener {
            Events.crosshair(activity, "app")
            if (!ensureOverlay()) return@setOnClickListener
            val prefs = Prefs.get(activity)
            val enable = !prefs.getBoolean("cross", false)
            val apply = {
                prefs.edit().putBoolean("cross", enable).apply()
                GameService.sync(activity)
                activity.pulse()
                refresh()
            }
            // إظهار المؤشر أحد أزرار المكافأة، وإخفاؤه بلا إعلان
            if (enable) Ads.withReward(activity, apply) else Ads.tap(activity, apply)
        }
        ui.cross.tap = { action -> Ads.tap(activity, action) }

        ui.swHud.setOnClickListener {
            if (ui.swHud.isChecked && !ensureOverlay()) {
                ui.swHud.isChecked = false
                return@setOnClickListener
            }
            Prefs.get(activity).edit().putBoolean("hudMini", false).apply()
            if (!ui.swHud.isChecked) {
                Ads.tap(activity) { toggle("hud", false) }
            } else {
                ui.swHud.isChecked = false
                Ads.withReward(activity) {
                    ui.swHud.isChecked = true
                    toggle("hud", true)
                }
            }
        }
        ui.swAuto.setOnClickListener {
            val enabled = ui.swAuto.isChecked
            Ads.tap(activity) {
                ui.swAuto.isChecked = enabled
                toggle("auto", enabled)
            }
        }
        ui.swDnd.setOnClickListener {
            val enabled = ui.swDnd.isChecked
            if (enabled && !SystemModes.hasDndAccess(activity)) {
                ui.swDnd.isChecked = false
                toast(activity.getString(R.string.need_dnd))
                open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                return@setOnClickListener
            }
            Ads.tap(activity) {
                ui.swDnd.isChecked = enabled
                Prefs.get(activity).edit().putBoolean("dnd", enabled).apply()
                Fx.success(activity)
            }
        }
        ui.swThermal.setOnClickListener {
            val enabled = ui.swThermal.isChecked
            Ads.tap(activity) {
                ui.swThermal.isChecked = enabled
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
        ui.swHud.isChecked = prefs.getBoolean("hud", false) && Settings.canDrawOverlays(activity)
        ui.swAuto.isChecked = prefs.getBoolean("auto", false)
        ui.swDnd.isChecked = prefs.getBoolean("dnd", false) && SystemModes.hasDndAccess(activity)
        ui.swThermal.isChecked = prefs.getBoolean("thermal", false)
        val report = prefs.getString("reportData", null)?.let { Session.describe(activity, it) }
        postReport.text = report ?: activity.getString(R.string.post_empty)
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
        if (Prefs.turboMax(activity) == max) return
        Prefs.setTurboMax(activity, max)
        Sfx.play(activity, if (max) Sfx.Sound.SWITCH_HEAVY else Sfx.Sound.SWITCH_SOFT)
        Fx.tick(activity)
        activity.recreate()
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
