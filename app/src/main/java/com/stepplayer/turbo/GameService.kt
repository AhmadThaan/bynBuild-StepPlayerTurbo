package com.stepplayer.turbo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.stepplayer.turbo.databinding.ViewHudBinding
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

    private val autoBoost = object : Runnable {
        override fun run() {
            boost()
            main.postDelayed(this, AUTO_PERIOD)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windows = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 1, notification(), type)
        if (intent?.action == ACTION_STOP) {
            Prefs.get(this).edit().putBoolean("hud", false).putBoolean("cross", false)
                .putBoolean("auto", false).apply()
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

        removeCross()
        if (wantCross) showCross()
        if (wantHud) showHud() else removeHud()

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

        if (!wantHud && !wantCross && !wantAuto && !Session.active) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun publish(ping: Long?) {
        val temp = SystemStats.battery(this).temperature
        val ram = SystemStats.ram(this).usedPercent
        Session.sample(temp, ram, ping)
        if (System.currentTimeMillis() < messageUntil) return
        val tempText = temp?.let { "%.1f°".format(it) } ?: "—"
        val pingText = ping?.let { "${it}ms" } ?: "—"
        hud?.stats?.text = "RAM ${ram.toInt()}% · $tempText · $pingText"
    }

    private fun boost() {
        if (booster.isShutdown) return
        booster.execute {
            val result = TurboBooster.boost(applicationContext)
            main.post {
                messageUntil = System.currentTimeMillis() + 3000
                hud?.stats?.text = "⚡ تم تحرير ${result.freedMb} MB"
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
        params.alpha = 0.9f
        makeDraggable(view.stats, params)
        view.hudBoost.setOnClickListener {
            Fx.turbo(this)
            view.root.animate().scaleX(1.12f).scaleY(1.12f).setDuration(150)
                .withEndAction { view.root.animate().scaleX(1f).scaleY(1f).setDuration(250).start() }
                .start()
            messageUntil = System.currentTimeMillis() + 3000
            view.stats.text = "جارٍ التنظيف..."
            boost()
        }
        view.hudCross.setOnClickListener {
            val prefs = Prefs.get(this)
            prefs.edit().putBoolean("cross", !prefs.getBoolean("cross", false)).apply()
            apply()
        }
        view.hudClose.setOnClickListener {
            Prefs.get(this).edit().putBoolean("hud", false).apply()
            apply()
        }
        windows.addView(view.root, params)
        hud = view
        hudParams = params
    }

    private fun makeDraggable(handle: View, params: WindowManager.LayoutParams) {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        handle.setOnTouchListener { _, event ->
            val root = hud?.root ?: return@setOnTouchListener false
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
        val size = (Prefs.crossSize(this) * resources.displayMetrics.density).toInt()
        val view = CrosshairView(this)
        view.color = Prefs.crossColor(this)
        val params = overlayParams(
            size, size,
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
        windows.addView(view, params)
        cross = view
    }

    private fun removeCross() {
        cross?.let { windows.removeView(it) }
        cross = null
    }

    private fun notification(): Notification {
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
            .setContentTitle("Step Player Turbo يعمل")
            .setContentIntent(open)
            .addAction(0, "إيقاف", stop)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        sampling = false
        main.removeCallbacksAndMessages(null)
        removeHud()
        removeCross()
        worker.shutdownNow()
        booster.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "turbo"
        private const val ACTION_STOP = "com.stepplayer.turbo.STOP"
        private const val AUTO_PERIOD = 10 * 60 * 1000L

        /** يشغّل الخدمة أو يوقفها حسب المفاتيح المفعلة. يُستدعى من شاشة ظاهرة. */
        fun sync(context: Context) {
            val prefs = Prefs.get(context)
            val overlay = Settings.canDrawOverlays(context) &&
                (prefs.getBoolean("hud", false) || prefs.getBoolean("cross", false))
            val intent = Intent(context, GameService::class.java)
            if (overlay || prefs.getBoolean("auto", false) || Session.active) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.stopService(intent)
            }
        }
    }
}
