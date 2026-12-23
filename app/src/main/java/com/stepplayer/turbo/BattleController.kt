package com.stepplayer.turbo

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.widget.TextView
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
        ui.btnConfig.setOnClickListener { showSoon() }
        ui.btnVideo.setOnClickListener { showSoon() }
    }

    fun start() {
        stop()
        ticker.run()
    }

    fun stop() = handler.removeCallbacks(ticker)

    fun release() {
        stop()
        sensitivity.release()
    }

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

    private fun showSoon() {
        // TODO: عند تجهيز ملف الأداء أو رابط الشرح استبدل هذه الرسالة بالوظيفة الفعلية.
        AlertDialog.Builder(context)
            .setMessage("ستتوفر قريباً")
            .setPositiveButton("حسناً", null)
            .show()
    }
}
