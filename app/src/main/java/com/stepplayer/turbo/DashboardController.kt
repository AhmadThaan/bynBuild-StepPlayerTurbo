package com.stepplayer.turbo

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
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

/** بطاقة الجاهزية بشخصية XP والعدادات الثلاثة والتنبيه الاستباقي. */
class DashboardController(private val activity: MainActivity, private val ui: ViewDashboardBinding) {

    private val handler = Handler(Looper.getMainLooper())
    private val reader = Executors.newSingleThreadExecutor()
    private var released = false
    private var boosting = false

    /** وميض زر التنظيف في الحالة البرتقالية. */
    private val blink = ObjectAnimator.ofFloat(ui.verdict, View.ALPHA, 1f, 0.75f).apply {
        duration = 600
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
    }

    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1500)
        }
    }

    init {
        ui.heroCard.background = HeroFrameDrawable(activity)
        ui.verdict.setOnClickListener { Ads.tap(activity) { heroBoost() } }
        ui.hero.setOnClickListener { Ads.tap(activity) { heroBoost() } }
        ui.btnRam.setOnClickListener {
            Ads.tap(activity) {
                activity.deepBoost {
                    ui.score.replay() // يصعد العداد من جديد إلى القراءة بعد التنظيف
                    showReport(it)
                }
            }
        }
        ui.btnCool.setOnClickListener { Ads.tap(activity) { activity.coolPhone { showReport(it) } } }
        ui.btnRestore.setOnClickListener {
            Ads.tap(activity) {
                val done = SystemModes.restoreScreen(activity)
                if (done) Prefs.get(activity).edit().putBoolean("thermalDimmed", false).apply()
                toast(activity.getString(if (done) R.string.bright_restored else R.string.bright_none))
            }
        }
        ui.btnSaver.setOnClickListener { Ads.tap(activity) { toggleSaver() } }
    }

    fun start() {
        stop()
        ticker.run()
    }

    fun stop() {
        handler.removeCallbacks(ticker)
        blink.cancel()
        ui.verdict.alpha = 1f
    }

    fun release() {
        stop()
        released = true
        reader.shutdownNow()
    }

    /** يسرّع الحلقات ويضيء الشخصية وينفذ تنظيف الرام، ثم يصعد العداد إلى القراءة الحقيقية الجديدة. */
    private fun heroBoost() {
        if (boosting) return
        val accepted = activity.quickBoost { result ->
            boosting = false
            if (!released) {
                ui.hero.setBoosting(false)
                ui.score.setScanning(false)
                showReport(result.report(activity))
            }
        }
        if (!accepted) return
        boosting = true
        blink.cancel()
        ui.verdict.alpha = 1f
        ui.verdict.showBusy(activity.getString(R.string.hero_cleaning))
        ui.hero.setBoosting(true)
        ui.score.setScanning(true)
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
            toast(activity.getString(R.string.saver_need_perm))
            activity.requestWriteSettings()
            return
        }
        AlertDialog.Builder(activity)
            .setMessage(R.string.saver_dialog)
            .setPositiveButton(R.string.open) { _, _ ->
                try {
                    activity.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
                } catch (_: ActivityNotFoundException) {
                    activity.startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
            .setNegativeButton(R.string.no, null)
            .show()
    }

    /** قراءة مستشعرات المعالج تتم في خيط خلفي لأنها تفتح عدة ملفات. */
    private fun refresh() {
        if (released) return
        reader.execute {
            val cpu = SystemStats.cpuTemperature()
            handler.post { if (!released) render(cpu) }
        }
    }

    private fun render(cpu: Float?) {
        val ram = SystemStats.ram(activity)
        val battery = SystemStats.battery(activity)
        val temp = battery.temperature

        renderHero(Readiness.evaluate(ram.usedPercent, ram.low, temp, cpu, battery.percent, battery.charging))

        Trend.add(SystemClock.elapsedRealtime(), ram.usedPercent, battery.percent, battery.charging)
        val warning = Trend.warning()
        ui.alert.visibility = if (warning == null) View.GONE else View.VISIBLE
        if (warning != null) {
            ui.alert.text = if (warning.ram) activity.getString(R.string.warn_ram, warning.change.toString())
            else activity.getString(R.string.warn_battery, warning.change.toString(), warning.seconds.toString())
        }

        val ramColor = if (ram.usedPercent >= 75f) Palette.RED else Palette.CYAN
        ui.ramGauge.update(ram.usedPercent / 100f, "${ram.usedPercent.toInt()}%", "RAM", ramColor)
        ui.ramText.text = activity.getString(
            R.string.ram_status, gigabytes(ram.usedMb), gigabytes(ram.totalMb), gigabytes(ram.availableMb)
        )

        val heatColor = if (temp != null && temp >= 40f) Palette.RED
        else if (temp != null && temp >= 37.5f) Palette.GOLD else Palette.OK
        ui.batteryGauge.update(
            (battery.percent ?: 0) / 100f, battery.percent?.let { "$it%" } ?: "—",
            activity.getString(R.string.battery_label), heatColor
        )
        ui.batteryText.text = if (temp == null) activity.getString(R.string.temp_na) else {
            val state = activity.getString(
                if (temp >= 40f) R.string.temp_high else if (temp >= 37.5f) R.string.temp_warm else R.string.temp_ideal
            )
            val charging = if (battery.charging) " · " + activity.getString(R.string.charging) else ""
            "$state\n${"%.1f".format(Locale.US, temp)}°$charging"
        }
        ui.btnSaver.setText(
            if (Prefs.get(activity).getBoolean("saver", false)) R.string.btn_saver_off else R.string.btn_saver
        )

        val cpuColor = if (cpu != null && cpu >= 75f) Palette.RED
        else if (cpu != null && cpu >= 60f) Palette.GOLD else Palette.CYAN
        ui.cpuGauge.update((cpu ?: 0f) / 100f, cpu?.let { "${it.toInt()}°" } ?: "—", "CPU", cpuColor)
        ui.cpuTempText.text = if (cpu != null) {
            activity.getString(if (cpu >= 75f) R.string.cpu_hot else if (cpu >= 60f) R.string.cpu_warm else R.string.cpu_ok)
        } else {
            activity.getString(R.string.cpu_blocked) + (SystemStats.thermalStatus(activity)
                ?.let { "\n" + activity.getString(R.string.device_state, it) } ?: "")
        }
    }

    private fun renderHero(result: Readiness.Result) {
        if (boosting) return
        val color = when (result.level) {
            0 -> EMERALD
            1 -> Palette.GOLD
            else -> Palette.RED
        }
        ui.score.show(result.score, color)
        ui.hero.setState(result.level)
        val status = activity.getString(
            when (result.verdict) {
                Readiness.Verdict.READY -> R.string.v_ready
                Readiness.Verdict.HOT -> R.string.v_hot
                Readiness.Verdict.CHARGE -> R.string.v_charge
                Readiness.Verdict.RAM -> R.string.v_ram
                Readiness.Verdict.GOOD -> R.string.v_good
                Readiness.Verdict.NOT_READY -> R.string.v_not
            }
        )
        ui.verdict.show(status, color, result.level == 0)
        if (result.level == 1) {
            if (!blink.isStarted) blink.start()
        } else {
            blink.cancel()
            ui.verdict.alpha = 1f
        }
    }

    private companion object {
        const val EMERALD = 0xFF00FFA3.toInt()
    }

    private fun gigabytes(mb: Long) = "%.1fGB".format(Locale.US, mb / 1024f)

    private fun toast(message: String) = Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
}
