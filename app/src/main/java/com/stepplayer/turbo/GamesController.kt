package com.stepplayer.turbo

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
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
    private var games: List<AppEntry> = emptyList()

    private val pulse = ObjectAnimator.ofPropertyValuesHolder(
        ui.boost,
        PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.07f),
        PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.07f)
    ).apply {
        duration = 800
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = games.size
        override fun getItem(position: Int) = games[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val item = convertView?.let { ItemGameBinding.bind(it) }
                ?: ItemGameBinding.inflate(LayoutInflater.from(context), parent, false)
            val app = games[position]
            item.icon.setImageDrawable(app.icon)
            item.name.text = app.label
            return item.root
        }
    }

    init {
        ui.grid.adapter = adapter
        ui.grid.setOnItemClickListener { _, _, position, _ -> onLaunch(games[position].packageName) }
        ui.boost.setOnClickListener { onBoost() }
        ui.add.setOnClickListener { pickManual() }
    }

    fun start() = pulse.start()

    fun stop() = pulse.cancel()

    fun showApps(apps: List<AppEntry>) {
        allApps = apps
        val manual = GameRepository.manual(context)
        games = apps.filter { it.isGame || it.packageName in manual }
        adapter.notifyDataSetChanged()
        ui.empty.visibility = if (games.isEmpty()) View.VISIBLE else View.GONE
    }

    fun showResult(result: TurboBooster.Result) {
        ui.result.text = "تم تحرير ${result.freedMb} MB\n" +
            "المتاح قبل: ${result.beforeMb} MB · بعد: ${result.afterMb} MB"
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
