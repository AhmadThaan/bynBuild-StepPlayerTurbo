package com.stepplayer.turbo

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.GridLayout
import com.stepplayer.turbo.databinding.ItemGameBinding
import com.stepplayer.turbo.databinding.PageGamesBinding

class GamesController(
    private val context: Context,
    private val ui: PageGamesBinding,
    onBoost: () -> Unit,
    private val onLaunch: (String) -> Unit,
    private val onManualChanged: () -> Unit
) {
    private var allApps: List<AppEntry> = emptyList()

    private val pulse = ObjectAnimator.ofPropertyValuesHolder(
        ui.boost,
        PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.75f),
        PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, 0f, -8f)
    ).apply {
        duration = 800
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
    }

    init {
        ui.boost.setOnClickListener { onBoost() }
        ui.add.setOnClickListener { pickManual() }
    }

    fun start() = pulse.start()

    fun stop() = pulse.cancel()

    fun showApps(apps: List<AppEntry>) {
        allApps = apps
        val manual = GameRepository.manual(context)
        val games = apps.filter { it.isGame || it.packageName in manual }
        val margin = (4 * context.resources.displayMetrics.density).toInt()
        ui.grid.removeAllViews()
        games.forEach { app ->
            val item = ItemGameBinding.inflate(LayoutInflater.from(context), ui.grid, false)
            item.icon.setImageDrawable(app.icon)
            item.name.text = app.label
            val params = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)
            )
            params.width = 0
            params.setMargins(margin, margin, margin, margin)
            item.root.setOnTouchListener { view, event -> springTouch(view, event); false }
            item.root.setOnClickListener { onLaunch(app.packageName) }
            ui.grid.addView(item.root, params)
        }
        // خانات فارغة حتى لا تتمدد البطاقات عندما تقل الألعاب عن صف كامل
        for (i in games.size until 4) {
            val params = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)
            )
            params.width = 0
            ui.grid.addView(View(context), params)
        }
        ui.empty.visibility = if (games.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun pickManual() {
        val candidates = allApps.filter { !it.isGame }
        if (candidates.isEmpty()) return
        val selected = GameRepository.manual(context).toMutableSet()
        AlertDialog.Builder(context)
            .setTitle("اختر الألعاب")
            .setMultiChoiceItems(
                candidates.map { it.label }.toTypedArray(),
                BooleanArray(candidates.size) { candidates[it].packageName in selected }
            ) { _, index, checked ->
                if (checked) selected.add(candidates[index].packageName)
                else selected.remove(candidates[index].packageName)
            }
            .setPositiveButton("حفظ") { _, _ ->
                GameRepository.saveManual(context, selected)
                onManualChanged()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }
}
