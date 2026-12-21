package com.stepplayer.turbo

import android.animation.ValueAnimator
import android.os.Bundle
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.stepplayer.turbo.databinding.ActivityMainBinding
import com.stepplayer.turbo.databinding.PageBattleBinding
import com.stepplayer.turbo.databinding.PageGamesBinding
import com.stepplayer.turbo.databinding.PageNetworkBinding
import java.util.concurrent.Executors
import kotlin.math.max

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var battle: BattleController
    private lateinit var games: GamesController
    private lateinit var network: NetworkController
    private lateinit var pages: List<View>
    private val executor = Executors.newSingleThreadExecutor()
    private var ringAnimator: ValueAnimator? = null
    private var boosting = false
    private var visible = false
    private var currentTab = R.id.tab_br

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.updatePadding(top = bars.top, bottom = max(bars.bottom, keyboard.bottom))
            WindowInsetsCompat.CONSUMED
        }

        val battlePage = PageBattleBinding.inflate(layoutInflater, binding.pages, true)
        val gamesPage = PageGamesBinding.inflate(layoutInflater, binding.pages, true)
        val networkPage = PageNetworkBinding.inflate(layoutInflater, binding.pages, true)
        pages = listOf(battlePage.root, gamesPage.root, networkPage.root)

        battle = BattleController(this, battlePage, ::turboLaunch, ::pulseTurbo)
        games = GamesController(this, gamesPage, { turbo(null) }, ::turboLaunch, ::loadApps)
        network = NetworkController(this, networkPage, ::pulseTurbo)

        binding.logoButton.setOnClickListener { pulseTurbo() }
        binding.bottomNav.setOnItemSelectedListener {
            showTab(it.itemId)
            true
        }
        currentTab = savedInstanceState?.getInt(KEY_TAB) ?: R.id.tab_br
        binding.bottomNav.selectedItemId = currentTab
        showTab(currentTab)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_TAB, currentTab)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        visible = true
        showTab(currentTab)
        loadApps() // يُحدّث القائمة بعد تثبيت أو حذف لعبة
    }

    override fun onStop() {
        visible = false
        battle.stop()
        games.stop()
        network.stopPing()
        super.onStop()
    }

    override fun onDestroy() {
        ringAnimator?.cancel()
        battle.release()
        network.release()
        executor.shutdown()
        super.onDestroy()
    }

    private fun showTab(id: Int) {
        currentTab = id
        val index = when (id) {
            R.id.tab_games -> 1
            R.id.tab_net -> 2
            else -> 0
        }
        pages.forEachIndexed { i, page -> page.visibility = if (i == index) View.VISIBLE else View.GONE }
        battle.stop()
        games.stop()
        if (index != 2) network.stopPing()
        if (!visible) return
        if (index == 0) battle.start()
        if (index == 1) games.start()
    }

    private fun loadApps() {
        if (executor.isShutdown) return
        executor.execute {
            val apps = GameRepository.launchableApps(applicationContext)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                battle.showGames(apps)
                games.showApps(apps)
            }
        }
    }

    private fun turboLaunch(packageName: String) = turbo(packageName)

    /** أنيميشن ثانيتين مع تنظيف فعلي، ثم فتح اللعبة إن حُددت. */
    private fun turbo(packageName: String?) {
        if (boosting) return
        boosting = true
        pulseTurbo()
        binding.turboOverlay.visibility = View.VISIBLE
        binding.overlayText.text = "جارٍ تنظيف الذاكرة..."
        ringAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2000
            addUpdateListener { binding.overlayRing.progress = it.animatedValue as Float }
            start()
        }

        var result: TurboBooster.Result? = null
        var animationDone = false
        fun finishTurbo() {
            val done = result ?: return
            if (!animationDone || isDestroyed) return
            binding.turboOverlay.visibility = View.GONE
            boosting = false
            games.showResult(done)
            Toast.makeText(this, "تم تحرير ${done.freedMb} MB", Toast.LENGTH_SHORT).show()
            if (packageName != null && visible) {
                val intent = GameRepository.launchIntent(this, packageName)
                if (intent != null) startActivity(intent)
                else Toast.makeText(this, "تعذر فتح اللعبة", Toast.LENGTH_SHORT).show()
            }
        }
        binding.root.postDelayed({ animationDone = true; finishTurbo() }, 2000)
        executor.execute {
            val outcome = TurboBooster.boost(applicationContext)
            runOnUiThread { result = outcome; finishTurbo() }
        }
    }

    fun pulseTurbo() {
        binding.topGlow.animate().cancel()
        binding.topLogo.animate().cancel()
        binding.topGlow.alpha = 1f
        binding.topGlow.scaleX = 1.4f
        binding.topGlow.scaleY = 1.4f
        binding.topGlow.animate().alpha(0.3f).scaleX(1f).scaleY(1f).setDuration(700).start()
        binding.topLogo.scaleX = 0.8f
        binding.topLogo.scaleY = 0.8f
        binding.topLogo.animate().scaleX(1f).scaleY(1f)
            .setInterpolator(OvershootInterpolator(3f)).setDuration(450).start()
    }

    private companion object {
        const val KEY_TAB = "tab"
    }
}
