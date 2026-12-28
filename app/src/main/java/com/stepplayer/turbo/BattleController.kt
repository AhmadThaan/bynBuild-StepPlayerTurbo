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
    onAction: () -> Unit,
    private val onManualChanged: () -> Unit
) {
    private var allApps: List<AppEntry> = emptyList()
    private val handler = Handler(Looper.getMainLooper())
    private val sensitivity = SensitivityController(context, ui.sens, onAction)

    private val ticker = object : Runnable {
        override fun run() {
            updateStats()
            handler.postDelayed(this, 1500)
        }
    }

    init {
        ui.btnRefresh.setOnClickListener { Ads.tap(context) { onAction(); openDisplaySettings() } }
        ui.addGame.setOnClickListener { Ads.tap(context) { pickManual() } }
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
        allApps = apps
        val manual = GameRepository.manual(context)
        val order = GameRepository.battleRoyale.keys.toList()
        apps.filter { it.isGame || it.packageName in manual }
            .sortedBy { order.indexOf(it.packageName).let { i -> if (i < 0) order.size else i } }
            .forEach { app ->
            val packageName = app.packageName
            val edition = GameRepository.editionFor(packageName, app.label)
                ?: if (app.isGame) R.string.game_generic else R.string.added_manual
            val card = ItemBattleBinding.inflate(LayoutInflater.from(context), ui.gameCards, true)
            card.icon.setImageDrawable(app.icon)
            card.name.text = app.label
            card.edition.setText(edition)
            card.launch.setOnClickListener {
                Events.launchTurbo(context, packageName)
                Ads.tap(context) { onLaunch(packageName) }
            }
        }
        if (ui.gameCards.childCount == 0) {
            ui.gameCards.addView(TextView(context).apply {
                setText(R.string.no_br)
                setTextColor(context.getColor(R.color.text_muted))
                setPadding(0, 0, 0, (16 * resources.displayMetrics.density).toInt())
            })
        }
    }

    private fun updateStats() {
        ui.refreshText.text = context.getString(
            R.string.refresh_info, Math.round(SystemStats.currentRefreshRate(context)).toString(),
            Math.round(SystemStats.maxRefreshRate(context)).toString()
        )
    }

    private fun openDisplaySettings() {
        try {
            context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun pickManual() {
        val candidates = allApps.filter { !it.isGame }
        if (candidates.isEmpty()) return
        val selected = GameRepository.manual(context).toMutableSet()
        AlertDialog.Builder(context)
            .setTitle(R.string.pick_games)
            .setMultiChoiceItems(
                candidates.map { it.label }.toTypedArray(),
                BooleanArray(candidates.size) { candidates[it].packageName in selected }
            ) { _, index, checked ->
                if (checked) selected.add(candidates[index].packageName)
                else selected.remove(candidates[index].packageName)
            }
            .setPositiveButton(R.string.save) { _, _ ->
                GameRepository.saveManual(context, selected)
                onManualChanged()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
