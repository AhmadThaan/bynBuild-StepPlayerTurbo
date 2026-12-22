package com.stepplayer.turbo

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.stepplayer.turbo.databinding.ActivityMainBinding
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.max

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val executor = Executors.newSingleThreadExecutor()
    private var busy = false
    private var started = false
    private var currentTab = R.id.tab_br

    var apps: List<AppEntry> = emptyList()
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.background = CyberGridDrawable(this)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.updatePadding(top = bars.top, bottom = max(bars.bottom, keyboard.bottom))
            WindowInsetsCompat.CONSUMED
        }

        updateMute()
        binding.mute.setOnClickListener {
            Prefs.setMuted(this, !Prefs.muted(this))
            updateMute()
            Fx.success(this)
        }
        binding.topLogo.setOnClickListener { Fx.turbo(this); pulse() }

        currentTab = savedInstanceState?.getInt(KEY_TAB) ?: R.id.tab_br
        binding.bottomNav.selectedItemId = currentTab
        showTab(currentTab, false)
        binding.bottomNav.setOnItemSelectedListener {
            if (it.itemId != currentTab) {
                Fx.nav(this)
                showTab(it.itemId, true)
                bounce(it.itemId)
            }
            true
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_TAB, currentTab)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        started = true
        finishSession()
        GameService.sync(this)
        loadApps()
    }

    override fun onStop() {
        started = false
        super.onStop()
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }

    /** عند العودة من اللعبة: يحفظ التقرير ويستعيد الإشعارات. */
    private fun finishSession() {
        val wasActive = Session.active
        val report = Session.finish()
        SystemModes.dndRestore(this)
        if (report != null) Prefs.get(this).edit().putString("report", report).apply()
        if (wasActive && report != null) {
            Toast.makeText(this, "تقرير الجلسة جاهز", Toast.LENGTH_LONG).show()
        }
    }

    private fun showTab(id: Int, animate: Boolean) {
        currentTab = id
        val tag = "tab$id"
        val transaction = supportFragmentManager.beginTransaction().setReorderingAllowed(true)
        if (animate) transaction.setCustomAnimations(R.anim.frag_enter, R.anim.frag_exit)
        supportFragmentManager.fragments.forEach { if (it.tag != tag) transaction.hide(it) }
        val existing = supportFragmentManager.findFragmentByTag(tag)
        if (existing != null) {
            transaction.show(existing)
        } else {
            val fragment = when (id) {
                R.id.tab_games -> GamesFragment()
                R.id.tab_net -> NetworkFragment()
                else -> BattleFragment()
            }
            transaction.add(R.id.pages, fragment, tag)
        }
        transaction.commit()
    }

    private fun bounce(id: Int) {
        val item = binding.bottomNav.findViewById<View>(id) ?: return
        item.scaleX = 0.8f
        item.scaleY = 0.8f
        item.animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(4f)).setDuration(400).start()
    }

    private fun updateMute() {
        binding.mute.text = if (Prefs.muted(this)) "🔇" else "🔊"
    }

    fun pulse() = binding.topLogo.kick()

    fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    fun loadApps() {
        if (executor.isShutdown) return
        executor.execute {
            val loaded = GameRepository.launchableApps(applicationContext)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                apps = loaded
                supportFragmentManager.fragments.forEach {
                    if (it is BattleFragment) it.refreshApps()
                    if (it is GamesFragment) it.refreshApps()
                }
            }
        }
    }

    /** أنيميشن مع تنظيف فعلي، ثم فتح اللعبة إن حُددت. */
    fun turbo(packageName: String?) {
        runWithOverlay("⚡ جارٍ تنظيف الذاكرة...", false, packageName) { result ->
            supportFragmentManager.fragments.filterIsInstance<GamesFragment>()
                .forEach { it.showResult(result.report()) }
            Toast.makeText(this, "تم تحرير ${result.freedMb} MB", Toast.LENGTH_SHORT).show()
            if (packageName != null && started) launch(packageName)
        }
    }

    fun deepBoost(onReport: (String) -> Unit) {
        runWithOverlay("⚡ Deep RAM Boost", false, null) { onReport(it.report()) }
    }

    fun coolPhone(onReport: (String) -> Unit) {
        val before = SystemStats.battery(this).temperature
        runWithOverlay("❄ جارٍ التبريد...", true, null) { result ->
            val dimmed = SystemModes.dimScreen(this)
            val after = SystemStats.battery(this).temperature
            val format = { t: Float? -> t?.let { "%.1f°C".format(Locale.US, it) } ?: "—" }
            val brightness = if (dimmed) "تم خفض السطوع" else "لم يُخفض السطوع: امنح صلاحية تعديل الإعدادات"
            onReport(
                "الحرارة قبل: ${format(before)} · الآن: ${format(after)}\n$brightness\n" +
                    "تنخفض الحرارة تدريجياً خلال دقائق.\n${result.report()}"
            )
            if (!dimmed && !Settings.System.canWrite(this)) {
                startActivity(
                    android.content.Intent(
                        Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        android.net.Uri.parse("package:$packageName")
                    )
                )
            }
        }
    }

    private fun runWithOverlay(
        message: String, frost: Boolean, keep: String?, done: (TurboBooster.Result) -> Unit
    ) {
        if (busy || executor.isShutdown) return
        busy = true
        pulse()
        if (frost) Fx.cool(this) else Fx.turbo(this)
        binding.fxText.text = message
        binding.frost.visibility = if (frost) View.VISIBLE else View.GONE
        if (frost) binding.frost.start()
        binding.fxOverlay.alpha = 0f
        binding.fxOverlay.visibility = View.VISIBLE
        binding.fxOverlay.animate().alpha(1f).setDuration(200).start()
        binding.fxLogo.kick()

        var result: TurboBooster.Result? = null
        var animationDone = false
        fun finishIfReady() {
            val value = result ?: return
            if (!animationDone || isDestroyed) return
            binding.fxOverlay.visibility = View.GONE
            binding.frost.stop()
            busy = false
            Fx.success(this)
            done(value)
        }
        binding.root.postDelayed({ animationDone = true; finishIfReady() }, 2000)
        executor.execute {
            val outcome = TurboBooster.boost(applicationContext, keep)
            runOnUiThread { result = outcome; finishIfReady() }
        }
    }

    private fun launch(packageName: String) {
        val intent = GameRepository.launchIntent(this, packageName)
        if (intent == null) {
            Toast.makeText(this, "تعذر فتح اللعبة", Toast.LENGTH_SHORT).show()
            return
        }
        if (Prefs.get(this).getBoolean("dnd", false)) SystemModes.dndOn(this)
        Session.begin()
        GameService.sync(this)
        startActivity(intent)
    }

    private companion object {
        const val KEY_TAB = "tab"
    }
}
