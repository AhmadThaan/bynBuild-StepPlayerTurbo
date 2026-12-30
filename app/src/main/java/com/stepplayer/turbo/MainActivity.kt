package com.stepplayer.turbo

import androidx.core.view.isVisible
import android.Manifest
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.Lifecycle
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

    @Volatile private var networkPing: Long? = null
    @Volatile private var dnsPing: Long? = null

    var apps: List<AppEntry> = emptyList()
        private set

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // تهيئة Appodeal (الوضع الحقيقي) قبل أي إعلان
        Ads.init(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.background = CyberGridDrawable(this)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.updatePadding(top = bars.top, bottom = max(bars.bottom, keyboard.bottom))
            WindowInsetsCompat.CONSUMED
        }

        binding.lang.text = Lang.label(this)
        binding.lang.setOnClickListener {
            Lang.toggle(this)
            // إعادة تشغيل اللوحة العائمة لتأخذ اللغة الجديدة
            stopService(Intent(this, GameService::class.java))
            recreate()
        }
        updateMute()
        binding.mute.setOnClickListener {
            Prefs.setMuted(this, !Prefs.muted(this))
            updateMute()
            Fx.success(this)
        }
        binding.topLogo.setOnClickListener { Fx.turbo(this); pulse() }
        // ضغطة مطوّلة على الشعار: تشخيص الإعلانات
        binding.topLogo.setOnLongClickListener { showAdsReport(); true }
        setupDrawer()
        Ads.attach(this)
        UpdateChecker.check(this)

        currentTab = savedInstanceState?.getInt(KEY_TAB) ?: R.id.tab_br
        binding.bottomNav.selectedItemId = currentTab
        showTab(currentTab, false)
        binding.bottomNav.setOnItemSelectedListener {
            if (it.itemId != currentTab) {
                Fx.nav(this)
                val id = it.itemId
                Ads.tap(this) {
                    showTab(id, true)
                    bounce(id)
                }
            }
            true
        }
    }

    private fun showAdsReport() {
        val report = Ads.report()
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.ads_report)
            .setMessage(report)
            .setPositiveButton(R.string.ads_report_copy) { _, _ ->
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("ads", report))
            }
            .setNegativeButton(R.string.ok, null)
            .show()
    }

    private fun setupDrawer() {
        var animated = false
        val back = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                binding.drawer.closeDrawer(GravityCompat.START)
            }
        }
        onBackPressedDispatcher.addCallback(this, back)
        binding.menu.setOnClickListener {
            Fx.nav(this)
            binding.drawer.openDrawer(GravityCompat.START)
        }
        binding.drawer.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerSlide(drawerView: View, slideOffset: Float) {
                if (slideOffset > 0f && !animated) {
                    animated = true
                    staggerIn(binding.side.drawerLinks)
                    binding.side.drawerLogo.kick()
                }
                if (slideOffset == 0f) animated = false
            }

            override fun onDrawerOpened(drawerView: View) {
                back.isEnabled = true
            }

            override fun onDrawerClosed(drawerView: View) {
                back.isEnabled = false
                animated = false
            }
        })

        val side = binding.side
        link(side.linkYouTube, side.iconYouTube, 0xFFFF1E56.toInt(),
            "https://youtube.com/@step_player?si=pXxxNIkkgJOC6v9r")
        link(side.linkTelegram, side.iconTelegram, 0xFF00E5FF.toInt(), "https://t.me/Step2Player")
        link(side.linkInstagram, side.iconInstagram, 0xFFFF3DF0.toInt(),
            "https://www.instagram.com/step._.player?knvt=dXc1bTNqcmZibmVj")
        link(side.linkWeb, side.iconWeb, 0xFFFF9A00.toInt(), "https://www.steply.click")
        link(side.linkPrivacy, side.iconPrivacy, 0xFF00FFA3.toInt(),
            "https://www.steply.click/p/privacy-policy_10.html")
        setupAdChoices()
    }

    /** يظهر فقط في المناطق التي تشترط إتاحة تغيير الموافقة (GDPR وقوانين الولايات الأمريكية). */
    private fun setupAdChoices() {
        val side = binding.side
        side.adChoices.background = CutDrawable(this, "card", 0xFF00FFA3.toInt())
        side.iconAdChoices.setColorFilter(0xFF00FFA3.toInt())
        side.adChoices.setOnClickListener {
            Fx.nav(this)
            Ads.showPrivacyOptions(this)
        }
        // الحالة تُعرف بعد رد خادم الموافقة، لذا تُفحص عند كل فتح للقائمة
        binding.drawer.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerSlide(drawerView: View, slideOffset: Float) {
                side.adChoices.isVisible = Ads.privacyOptionsRequired()
            }
        })
    }

    private fun link(card: View, icon: ImageView, accent: Int, url: String) {
        card.background = CutDrawable(this, "card", accent)
        icon.setColorFilter(accent)
        card.setOnTouchListener { view, event: MotionEvent ->
            springTouch(view, event)
            false
        }
        card.setOnClickListener {
            Fx.nav(this)
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, R.string.no_link_app, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun requestWriteSettings() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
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

    override fun onResume() {
        super.onResume()
        Ads.showBanner()
    }

    override fun onStop() {
        started = false
        super.onStop()
    }

    override fun onDestroy() {
        Ads.detach(this)
        executor.shutdown()
        super.onDestroy()
    }

    /** عند العودة من اللعبة: يحفظ التقرير ويستعيد الإشعارات. */
    private fun finishSession() {
        val wasActive = Session.active
        val report = Session.finish()
        SystemModes.dndRestore(this)
        if (report != null) Prefs.get(this).edit().putString("reportData", report).apply()
        if (wasActive && report != null) {
            Toast.makeText(this, R.string.report_ready, Toast.LENGTH_LONG).show()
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
                R.id.tab_lab -> LabFragment()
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
                }
            }
        }
    }

    /** تنظيف فعلي دون شاشة كاملة، ليظهر أنيميشن بطاقة الجاهزية. يعيد false إذا كان تنظيف آخر جارياً. */
    fun quickBoost(done: (TurboBooster.Result) -> Unit): Boolean {
        if (busy || executor.isShutdown) return false
        busy = true
        Fx.charge(this)
        pulse()
        val started = SystemClock.elapsedRealtime()
        executor.execute {
            val outcome = TurboBooster.boost(applicationContext)
            val wait = (2200L - (SystemClock.elapsedRealtime() - started)).coerceAtLeast(0L)
            binding.root.postDelayed({
                busy = false
                if (!isDestroyed) {
                    Fx.success(this)
                    Prefs.get(this).edit().putLong("lastFreed", outcome.freedMb).apply()
                    done(outcome)
                }
            }, wait)
        }
        return true
    }

    /** تنظيف وقياس فعلي مع واجهة HUD، ثم فتح اللعبة إن حُددت. */
    fun turbo(packageName: String?) {
        runWithOverlay(BoostOverlayView.Mode.TURBO, packageName, Sfx.Sound.TURBO_CHARGE, ::turboSteps) { result ->
            Toast.makeText(this, memoryLine(result), Toast.LENGTH_SHORT).show()
            if (packageName != null && started) launch(packageName)
        }
    }

    fun deepBoost(onReport: (String) -> Unit) {
        runWithOverlay(BoostOverlayView.Mode.RADAR, null, Sfx.Sound.RADAR_PING, ::radarLines) {
            onReport(it.report(this))
        }
    }

    fun coolPhone(onReport: (String) -> Unit) {
        val before = SystemStats.battery(this).temperature
        val format = { t: Float? -> t?.let { "%.1f°C".format(Locale.US, it) } ?: "—" }
        var dimmed = false
        runWithOverlay(BoostOverlayView.Mode.COOL, null, Sfx.Sound.CRYO_COOL, { result ->
            listOf(
                getString(R.string.step_stop, result.requested.toString()),
                memoryLine(result),
                getString(R.string.step_temp, format(before), format(SystemStats.battery(this).temperature))
            )
        }) { result ->
            dimmed = SystemModes.dimScreen(this)
            val after = SystemStats.battery(this).temperature
            val brightness = getString(if (dimmed) R.string.dimmed else R.string.not_dimmed)
            onReport(
                getString(R.string.cool_report, format(before), format(after), brightness, result.report(this))
            )
            if (!dimmed && !Settings.System.canWrite(this)) requestWriteSettings()
        }
    }

    private fun radarLines(result: TurboBooster.Result): List<String> {
        val apps = result.apps.take(6).map { getString(R.string.step_app, it) }
        val rest = result.apps.size - apps.take(3).size
        return listOf(DeviceProfile.line(this)) + apps.take(3) +
            (if (rest > 0) listOf(getString(R.string.step_more, rest.toString())) else emptyList()) +
            getString(R.string.step_cache, (result.cacheBytes / 1024).toString()) +
            memoryLine(result) +
            (if (Build.VERSION.SDK_INT >= 34) listOf(getString(R.string.step_limit)) else emptyList())
    }

    /** رقم المحرر الفعلي، وإن لم يتغير المتاح نقول ذلك بدل 0 MB. */
    private fun memoryLine(result: TurboBooster.Result): String =
        if (result.freedMb > 0) getString(R.string.step_memory, result.freedMb.toString())
        else getString(R.string.step_available, result.afterMb.toString())

    private fun turboSteps(result: TurboBooster.Result): List<String> = listOf(
        DeviceProfile.line(this),
        memoryLine(result),
        getString(R.string.step_cache, (result.cacheBytes / 1024).toString()),
        getString(R.string.step_stop, result.requested.toString()),
        getString(R.string.step_ping, networkPing?.let { "$it ms" } ?: getString(R.string.no_reply)),
        getString(R.string.step_dns, dnsPing?.let { "$it ms" } ?: getString(R.string.no_reply)),
        getString(R.string.step_refresh, Math.round(SystemStats.currentRefreshRate(this)).toString())
    )

    private fun runWithOverlay(
        mode: BoostOverlayView.Mode, keep: String?, sound: Sfx.Sound,
        lines: (TurboBooster.Result) -> List<String>, done: (TurboBooster.Result) -> Unit
    ) {
        if (busy || executor.isShutdown) return
        busy = true
        pulse()
        Sfx.play(this, sound)
        val cool = mode == BoostOverlayView.Mode.COOL
        val title = getString(
            when (mode) {
                BoostOverlayView.Mode.RADAR -> R.string.hud_radar
                BoostOverlayView.Mode.COOL -> R.string.cooling
                BoostOverlayView.Mode.TURBO -> R.string.hud_turbo
            }
        )
        binding.fxView.onStep = { Fx.tick(this) }
        binding.fxView.onHit = {
            Sfx.play(this, Sfx.Sound.RADAR_TICK)
            Fx.tick(this)
        }
        binding.fxView.onLock = {
            Sfx.play(this, Sfx.Sound.TURBO_LOCK)
            Fx.lock(this)
        }
        val icon = apps.firstOrNull { it.packageName == keep }?.icon
        binding.fxView.begin(mode, title, SystemStats.battery(this).temperature, icon)
        if (cool) watchTemperature()
        binding.frost.visibility = if (cool) View.VISIBLE else View.GONE
        if (cool) binding.frost.start()
        binding.fxOverlay.alpha = 0f
        binding.fxOverlay.visibility = View.VISIBLE
        binding.fxOverlay.animate().alpha(1f).setDuration(200).start()

        val begun = SystemClock.elapsedRealtime()
        executor.execute {
            val outcome = TurboBooster.boost(applicationContext, keep)
            if (mode == BoostOverlayView.Mode.TURBO) {
                networkPing = NetworkTester.gamePing()
                dnsPing = NetworkTester.ping("8.8.8.8", 53, 1500)
            }
            // مهلة دنيا ليظهر الأنيميشن قبل النتائج
            val wait = (1200L - (SystemClock.elapsedRealtime() - begun)).coerceAtLeast(0L)
            binding.root.postDelayed({
                if (isDestroyed) return@postDelayed
                val duration = binding.fxView.reveal(
                    outcome, lines(outcome), SystemStats.battery(this).temperature
                )
                binding.root.postDelayed({
                    if (isDestroyed) return@postDelayed
                    binding.fxOverlay.visibility = View.GONE
                    binding.fxView.stop()
                    binding.frost.stop()
                    busy = false
                    Sfx.stopAll()
                    if (mode != BoostOverlayView.Mode.TURBO) Fx.success(this)
                    Prefs.get(this).edit().putLong("lastFreed", outcome.freedMb).apply()
                    done(outcome)
                }, duration)
            }, wait)
        }
    }

    /** يحدّث رقم الحرارة على الشاشة من قراءة البطارية الفعلية طوال التبريد. */
    private fun watchTemperature() {
        binding.root.postDelayed({
            if (!isDestroyed && busy) {
                binding.fxView.updateTemperature(SystemStats.battery(this).temperature)
                watchTemperature()
            }
        }, 500)
    }

    private fun launch(packageName: String) {
        val intent = GameRepository.launchIntent(this, packageName)
        if (intent == null) {
            Toast.makeText(this, R.string.open_failed, Toast.LENGTH_SHORT).show()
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
