package com.stepplayer.turbo

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.GridLayout
import com.stepplayer.turbo.databinding.ItemAddGameBinding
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
        val density = context.resources.displayMetrics.density
        val inflater = LayoutInflater.from(context)
        // خانة شبكة: ثلث العرض، وبنفس ارتفاع جاراتها
        fun place(view: View) {
            val params = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED, GridLayout.FILL),
                GridLayout.spec(GridLayout.UNDEFINED, GridLayout.FILL, 1f)
            )
            params.width = 0
            val margin = (3 * density).toInt()
            params.setMargins(margin, margin, margin, margin)
            ui.gameCards.addView(view, params)
        }
        allApps = apps
        val manual = GameRepository.manual(context)
        val order = GameRepository.battleRoyale.keys.toList()
        apps.filter { it.isGame || it.packageName in manual }
            .sortedBy { order.indexOf(it.packageName).let { i -> if (i < 0) order.size else i } }
            .forEach { app ->
            val packageName = app.packageName
            val card = ItemBattleBinding.inflate(inflater, ui.gameCards, false)
            card.icon.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) =
                    outline.setRoundRect(0, 0, view.width, view.height, 10 * density)
            }
            card.icon.clipToOutline = true
            card.icon.setImageDrawable(app.icon)
            card.name.text = app.label
            card.launch.setOnClickListener {
                Events.launchTurbo(context, packageName)
                Ads.tap(context) { onLaunch(packageName) }
            }
            place(card.root)
        }
        val add = ItemAddGameBinding.inflate(inflater, ui.gameCards, false).root
        add.setOnClickListener { Ads.tap(context) { pickManual() } }
        add.setOnTouchListener { view, event -> springTouch(view, event); false }
        place(add)
        // خانات فارغة حتى لا تتمدد البطاقة الوحيدة
        for (i in ui.gameCards.childCount until 3) place(View(context))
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
