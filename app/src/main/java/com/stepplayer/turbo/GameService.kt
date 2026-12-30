package com.stepplayer.turbo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Choreographer
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.SeekBar
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.stepplayer.turbo.databinding.ViewHudBinding
import com.stepplayer.turbo.databinding.ViewMiniBinding
import java.util.Locale
import java.util.concurrent.Executors

/** خدمة اللوحة العائمة والمؤشر والتنظيف التلقائي وتسجيل الجلسة. */
class GameService : Service() {

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val booster = Executors.newSingleThreadExecutor()
    private lateinit var windows: WindowManager
    private var hud: ViewHudBinding? = null
    private var hudParams: WindowManager.LayoutParams? = null
    private var cross: CrosshairView? = null
    private var sampling = false
    private var autoRunning = false
    private var messageUntil = 0L
    private var mini: ViewMiniBinding? = null
    private var lastTemp = "—"
    private var thermalRunning = false
    private var lastThermalAction = 0L
    private var lastPing: Long? = null
    private var fps = 0
    private var frames = 0
    private var frameStart = 0L
    private var countingFrames = false
    private var wifiLock: WifiManager.WifiLock? = null

    /** يعدّ إطارات الشاشة الفعلية كل ثانية. */
    private val frameCounter = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!countingFrames) return
            if (frameStart == 0L) {
                frameStart = frameTimeNanos
            } else {
                frames++
                val elapsed = frameTimeNanos - frameStart
                if (elapsed >= 1_000_000_000L) {
                    fps = Math.round(frames * 1_000_000_000.0 / elapsed).toInt()
                    frames = 0
                    frameStart = frameTimeNanos
                    showSecondLine()
                }
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    /** الحماية الحرارية: عند 45° تخفض السطوع وتنظف، وتستعيد السطوع تحت 38°. */
    private val thermalWatch = object : Runnable {
        override fun run() {
            checkHeat()
            main.postDelayed(this, THERMAL_PERIOD)
        }
    }

    private val sampler = object : Runnable {
        override fun run() {
            if (worker.isShutdown) return
            worker.execute {
                val prefs = Prefs.get(this@GameService)
                val ping = NetworkTester.ping(
                    prefs.getString("pingHost", "1.1.1.1") ?: "1.1.1.1",
                    prefs.getInt("pingPort", 443), 1500
                )
                main.post { if (sampling) publish(ping) }
            }
            main.postDelayed(this, 2000)
        }
    }

    /** أي تغيير في إعدادات المؤشر (من التطبيق أو اللوحة) يظهر فوراً على الشاشة. */
    private val crossListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "crossColor" || key == "crossShape" || key == "crossSize" ||
            key == "crossX" || key == "crossY"
        ) updateCross()
    }

    private val autoBoost = object : Runnable {
        override fun run() {
            boost()
            main.postDelayed(this, AUTO_PERIOD)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate() {
        super.onCreate()
        windows = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        Prefs.get(this).registerOnSharedPreferenceChangeListener(crossListener)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 1, notification(), type)
        if (intent?.action == ACTION_STOP) {
            Prefs.get(this).edit().putBoolean("hud", false).putBoolean("cross", false)
                .putBoolean("auto", false).putBoolean("thermal", false).apply()
            Session.finish()
            SystemModes.dndRestore(this)
        }
        apply()
        return START_NOT_STICKY
    }

    private fun apply() {
        val prefs = Prefs.get(this)
        val overlayAllowed = Settings.canDrawOverlays(this)
        val wantHud = prefs.getBoolean("hud", false) && overlayAllowed
        val wantCross = prefs.getBoolean("cross", false) && overlayAllowed
        val wantAuto = prefs.getBoolean("auto", false)
        val wantThermal = prefs.getBoolean("thermal", false)
        val small = prefs.getBoolean("hudMini", false)

        holdWifi(Session.active)

        removeCross()
        if (wantCross) showCross()
        if (wantHud && !small) showHud() else removeHud()
        if (wantHud && small) showMini() else removeMini()
        if (wantHud) startFrames() else stopFrames()

        if (wantThermal && !thermalRunning) {
            thermalRunning = true
            thermalWatch.run()
        } else if (!wantThermal) {
            thermalRunning = false
            main.removeCallbacks(thermalWatch)
            restoreAfterHeat()
        }

        val wantSampling = wantHud || Session.active
        if (wantSampling && !sampling) {
            sampling = true
            sampler.run()
        } else if (!wantSampling && sampling) {
            sampling = false
            main.removeCallbacks(sampler)
        }

        if (wantAuto && !autoRunning) {
            autoRunning = true
            main.postDelayed(autoBoost, AUTO_PERIOD)
        } else if (!wantAuto && autoRunning) {
            autoRunning = false
            main.removeCallbacks(autoBoost)
        }

        if (!wantHud && !wantCross && !wantAuto && !wantThermal && !Session.active) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    /** قفل واي فاي منخفض التأخير طوال جلسة اللعب (أندرويد قد يفعّله فقط حين يعدّ التطبيق في الواجهة). */
    @Suppress("DEPRECATION")
    private fun holdWifi(hold: Boolean) {
        if (!hold) {
            wifiLock?.let { if (it.isHeld) it.release() }
            wifiLock = null
            return
        }
        if (wifiLock != null) return
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        else WifiManager.WIFI_MODE_FULL_HIGH_PERF
        wifiLock = wifi.createWifiLock(mode, "StepPlayerTurbo:game").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun publish(ping: Long?) {
        val temp = SystemStats.battery(this).temperature
        val ram = SystemStats.ram(this).usedPercent
        Session.sample(temp, ram, ping)
        if (System.currentTimeMillis() < messageUntil) return
        val tempText = temp?.let { "%.1f°".format(Locale.US, it) } ?: "—"
        lastPing = ping
        lastTemp = tempText
        hud?.stats?.text = "RAM ${ram.toInt()}% · $tempText"
        showSecondLine()
    }

    private fun showSecondLine() {
        val pingText = lastPing?.let { "${it}ms" } ?: "—"
        val fpsText = if (fps > 0) "$fps" else "—"
        hud?.stats2?.text = getString(R.string.hud_screen, fpsText, pingText)
        mini?.miniStats?.text = "$fpsText FPS • $pingText • $lastTemp"
    }

    private fun checkHeat() {
        val temp = SystemStats.battery(this).temperature ?: return
        val now = SystemClock.elapsedRealtime()
        if (temp >= HOT && (lastThermalAction == 0L || now - lastThermalAction >= THERMAL_COOLDOWN)) {
            lastThermalAction = now
            val prefs = Prefs.get(this)
            // لا نعلّم السطوع كمخفَّض منا إذا كان المستخدم قد خفضه يدوياً بزر التبريد
            val alreadyDimmed = prefs.contains("oldBright")
            val dimmed = SystemModes.dimScreen(this)
            if (dimmed && !alreadyDimmed) prefs.edit().putBoolean("thermalDimmed", true).apply()
            boost()
            val action = getString(if (dimmed) R.string.hud_dim_clean else R.string.hud_clean_only)
            updateNotification(getString(R.string.hud_heat, temp.toInt().toString(), action))
        } else if (temp < SAFE) {
            if (restoreAfterHeat()) updateNotification(null)
            lastThermalAction = 0L
        }
    }

    private fun restoreAfterHeat(): Boolean {
        val prefs = Prefs.get(this)
        if (!prefs.getBoolean("thermalDimmed", false)) return false
        if (!SystemModes.restoreScreen(this) && prefs.contains("oldBright")) return false
        prefs.edit().putBoolean("thermalDimmed", false).apply()
        return true
    }

    private fun updateNotification(text: String?) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(1, notification(text))
    }

    private fun boost() {
        if (booster.isShutdown) return
        booster.execute {
            val result = TurboBooster.boost(applicationContext)
            main.post {
                messageUntil = System.currentTimeMillis() + 3000
                hud?.stats?.text = if (result.freedMb > 0) getString(R.string.hud_freed, result.freedMb.toString())
                else getString(R.string.step_available, result.afterMb.toString())
            }
        }
    }

    private fun overlayParams(width: Int, height: Int, extraFlags: Int) = WindowManager.LayoutParams(
        width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or extraFlags, PixelFormat.TRANSLUCENT
    )

    private fun showHud() {
        if (hud != null) return
        val themed = ContextThemeWrapper(this, R.style.Theme_Turbo)
        val view = ViewHudBinding.inflate(LayoutInflater.from(themed))
        view.root.background = CutDrawable(this, "card")
        val params = overlayParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, 0
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 40
        params.y = 120
        makeDraggable(view.header, view.root, params)
        val background = view.root.background as CutDrawable
        val saved = Prefs.get(this).getInt("hudAlpha", 90)
        background.fillAlpha = saved / 100f
        view.opacity.min = 30
        view.opacity.max = 100
        view.opacity.progress = saved
        view.opacityText.text = getString(R.string.hud_opacity, saved.toString())
        view.opacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                background.fillAlpha = progress / 100f
                view.opacityText.text = getString(R.string.hud_opacity, progress.toString())
                if (fromUser) Prefs.get(this@GameService).edit().putInt("hudAlpha", progress).apply()
            }

            override fun onStartTrackingTouch(bar: SeekBar) = Unit
            override fun onStopTrackingTouch(bar: SeekBar) = Unit
        })
        view.hudBoost.setOnClickListener {
            Fx.turbo(this)
            view.root.animate().scaleX(1.12f).scaleY(1.12f).setDuration(150)
                .withEndAction { view.root.animate().scaleX(1f).scaleY(1f).setDuration(250).start() }
                .start()
            messageUntil = System.currentTimeMillis() + 3000
            view.stats.text = getString(R.string.hud_cleaning)
            boost()
        }
        view.hudCross.setOnClickListener {
            Events.crosshair(this, "floating_panel")
            val prefs = Prefs.get(this)
            val enable = !prefs.getBoolean("cross", false)
            prefs.edit().putBoolean("cross", enable).apply()
            apply()
        }
        view.hudAdjust.setOnClickListener {
            if (view.crossPanel.visibility == View.VISIBLE) closeAdjust(view) else openAdjust(view, params)
        }
        view.hudMin.setOnClickListener {
            Prefs.get(this).edit().putBoolean("hudMini", true).apply()
            apply()
        }
        view.hudClose.setOnClickListener {
            Prefs.get(this).edit().putBoolean("hud", false).apply()
            apply()
        }
        windows.addView(view.root, params)
        hud = view
        hudParams = params
        showSecondLine()
    }

    private fun closeAdjust(view: ViewHudBinding) {
        view.crossPanel.visibility = View.GONE
    }

    /** نافذة ضيقة: ارتفاعها الكلي لا يتجاوز 65% من الشاشة، وما زاد يُمرَّر. */
    private fun openAdjust(view: ViewHudBinding, params: WindowManager.LayoutParams) {
        val screen = Resources.getSystem().displayMetrics
        fun px(dp: Int) = (dp * screen.density).toInt()
        val width = View.MeasureSpec.makeMeasureSpec(px(212), View.MeasureSpec.EXACTLY)
        val free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        view.main.measure(width, free)
        view.options.measure(width, free)
        val room = screen.heightPixels * 65 / 100 - px(16) - view.main.measuredHeight
        view.crossPanel.layoutParams.height = minOf(view.options.measuredHeight, maxOf(room, px(48)))
        view.crossPanel.visibility = View.VISIBLE
        // إبقاء النافذة كاملة داخل الشاشة
        view.root.measure(free, free)
        params.x = params.x.coerceAtMost(screen.widthPixels - view.root.measuredWidth).coerceAtLeast(0)
        params.y = params.y.coerceAtMost(screen.heightPixels - view.root.measuredHeight - px(48)).coerceAtLeast(0)
        windows.updateViewLayout(view.root, params)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        hud?.let {
            closeAdjust(it)
            showSecondLine()
        }
    }

    private fun startFrames() {
        if (countingFrames) return
        countingFrames = true
        frames = 0
        frameStart = 0L
        fps = 0
        Choreographer.getInstance().postFrameCallback(frameCounter)
    }

    private fun stopFrames() {
        countingFrames = false
        fps = 0
        Choreographer.getInstance().removeFrameCallback(frameCounter)
    }

    /** شريط رفيع: قراءات حية مع أيقونة للتوسيع. يُسحب من منطقة النص. */
    private fun showMini() {
        if (mini != null) return
        val themed = ContextThemeWrapper(this, R.style.Theme_Turbo)
        val view = ViewMiniBinding.inflate(LayoutInflater.from(themed))
        view.root.background = CutDrawable(this, "outline").apply {
            fillAlpha = Prefs.get(this@GameService).getInt("hudAlpha", 90) / 100f
        }
        view.expand.contentDescription = getString(R.string.hud_open)
        val params = overlayParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, 0
        )
        params.gravity = Gravity.TOP or Gravity.LEFT
        params.x = 40
        params.y = 60
        makeDraggable(view.miniStats, view.root, params)
        view.expand.setOnClickListener {
            Prefs.get(this).edit().putBoolean("hudMini", false).apply()
            apply()
        }
        windows.addView(view.root, params)
        mini = view
        showSecondLine()
    }

    private fun removeMini() {
        mini?.let { windows.removeView(it.root) }
        mini = null
    }

    private fun makeDraggable(handle: View, root: View, params: WindowManager.LayoutParams) {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        handle.setOnTouchListener { _, event ->
            if (!root.isAttachedToWindow) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - touchX).toInt()
                    params.y = startY + (event.rawY - touchY).toInt()
                    windows.updateViewLayout(root, params)
                }
            }
            true
        }
    }

    private fun removeHud() {
        hud?.let { windows.removeView(it.root) }
        hud = null
        hudParams = null
    }

    private fun showCross() {
        val view = CrosshairView(this)
        val params = overlayParams(
            0, 0,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        )
        params.gravity = Gravity.CENTER
        params.alpha = 0.8f // أندرويد 12+ يمنع مرور اللمس عبر نافذة أكثر عتامة
        if (Build.VERSION.SDK_INT >= 28) {
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        configureCross(view, params)
        windows.addView(view, params)
        cross = view
    }

    private fun configureCross(view: CrosshairView, params: WindowManager.LayoutParams) {
        val size = (Prefs.crossSize(this) * resources.displayMetrics.density).toInt()
        params.width = size
        params.height = size
        params.x = Prefs.crossX(this)
        params.y = Prefs.crossY(this)
        view.color = Prefs.crossColor(this)
        view.shape = Prefs.crossShape(this)
        view.invalidate()
    }

    private fun updateCross() {
        val view = cross ?: return
        val params = view.layoutParams as WindowManager.LayoutParams
        configureCross(view, params)
        windows.updateViewLayout(view, params)
    }

    private fun removeCross() {
        cross?.let { windows.removeView(it) }
        cross = null
    }

    private fun notification(text: String? = null): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Turbo", NotificationManager.IMPORTANCE_LOW)
        )
        val flags = PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, GameService::class.java).setAction(ACTION_STOP), flags
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(text)
            .setContentIntent(open)
            .addAction(0, getString(R.string.stop), stop)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        sampling = false
        Prefs.get(this).unregisterOnSharedPreferenceChangeListener(crossListener)
        main.removeCallbacksAndMessages(null)
        stopFrames()
        holdWifi(false)
        removeHud()
        removeCross()
        removeMini()
        worker.shutdownNow()
        booster.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "turbo"
        private const val ACTION_STOP = "com.stepplayer.turbo.STOP"
        private const val AUTO_PERIOD = 10 * 60 * 1000L
        private const val THERMAL_PERIOD = 5_000L
        private const val THERMAL_COOLDOWN = 120_000L
        private const val HOT = 45f
        private const val SAFE = 38f

        /** يشغّل الخدمة أو يوقفها حسب المفاتيح المفعلة. يُستدعى من شاشة ظاهرة. */
        fun sync(context: Context) {
            val prefs = Prefs.get(context)
            val overlay = Settings.canDrawOverlays(context) &&
                (prefs.getBoolean("hud", false) || prefs.getBoolean("cross", false))
            val intent = Intent(context, GameService::class.java)
            if (overlay || prefs.getBoolean("auto", false) || prefs.getBoolean("thermal", false) || Session.active) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.stopService(intent)
            }
        }
    }
}
