package com.stepplayer.turbo

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.widget.TextView
import android.widget.Toast
import com.stepplayer.turbo.databinding.ItemBattleBinding
import com.stepplayer.turbo.databinding.PageBattleBinding

class BattleController(
    private val context: Context,
    private val ui: PageBattleBinding,
    private val onLaunch: (String) -> Unit,
    onAction: () -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private val sensitivity = SensitivityController(context, ui.sens, onAction)

    private val ticker = object : Runnable {
        override fun run() {
            updateStats()
            handler.postDelayed(this, 1500)
        }
    }

    init {
        ui.btnRefresh.setOnClickListener { onAction(); openDisplaySettings() }
        ui.btnConfig.setOnClickListener { exportPerformanceConfig() }
        ui.btnVideo.setOnClickListener { openTutorialVideo() }
    }

    fun start() {
        handler.removeCallbacks(ticker)
        ticker.run()
    }

    fun stop() = handler.removeCallbacks(ticker)

    fun release() = sensitivity.release()

    fun showGames(apps: List<AppEntry>) {
        ui.gameCards.removeAllViews()
        val byPackage = apps.associateBy { it.packageName }
        GameRepository.battleRoyale.forEach { (packageName, edition) ->
            val app = byPackage[packageName] ?: return@forEach
            val card = ItemBattleBinding.inflate(LayoutInflater.from(context), ui.gameCards, true)
            card.icon.setImageDrawable(app.icon)
            card.name.text = app.label
            card.edition.text = edition
            card.launch.setOnClickListener { onLaunch(packageName) }
        }
        if (ui.gameCards.childCount == 0) {
            ui.gameCards.addView(TextView(context).apply {
                text = "لم يُعثر على ببجي أو فري فاير على هذا الهاتف"
                setTextColor(context.getColor(R.color.text_muted))
                setPadding(0, 0, 0, (16 * resources.displayMetrics.density).toInt())
            })
        }
    }

    private fun updateStats() {
        val battery = SystemStats.battery(context)
        val temp = battery.temperature
        val tempColor = context.getColor(
            if (temp != null && temp >= 42f) R.color.danger
            else if (temp != null && temp >= 37f) R.color.warning
            else R.color.neon_green
        )
        ui.tempGauge.update(
            (temp ?: 0f) / 60f, temp?.let { "%.1f°".format(it) } ?: "—", "البطارية °C", tempColor
        )
        val ram = SystemStats.ram(context)
        ui.ramGauge.update(
            ram.usedPercent / 100f, "${ram.usedPercent.toInt()}%", "RAM", context.getColor(R.color.neon_blue)
        )
        val charge = battery.percent?.let { "$it%" } ?: "—"
        ui.statsText.text =
            "المستخدم ${ram.usedMb} MB · المتاح ${ram.availableMb} MB · الإجمالي ${ram.totalMb} MB\nشحن البطارية $charge"
        ui.refreshText.text = "معدل الشاشة الآن ${Math.round(SystemStats.currentRefreshRate(context))}Hz" +
            " · أقصى ما تدعمه ${Math.round(SystemStats.maxRefreshRate(context))}Hz"
    }

    private fun openDisplaySettings() {
        try {
            context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun exportPerformanceConfig() {
        // TODO: أضف هنا ملف الأداء العالي لاحقاً (مثلاً انسخه من assets إلى مجلد التنزيلات عبر MediaStore).
        toast("ملف الأداء لم يُضف بعد")
    }

    private fun openTutorialVideo() {
        if (TUTORIAL_URL.isEmpty()) {
            toast("رابط الفيديو لم يُضف بعد")
            return
        }
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TUTORIAL_URL)))
        } catch (_: ActivityNotFoundException) {
            toast("لا يوجد تطبيق لفتح الرابط")
        }
    }

    private fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    private companion object {
        // ضع رابط الفيديو هنا بين علامتي التنصيص
        const val TUTORIAL_URL = ""
    }
}
