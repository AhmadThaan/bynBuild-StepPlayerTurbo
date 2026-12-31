package com.stepplayer.turbo

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.firebase.firestore.ListenerRegistration
import com.unity3d.services.banners.BannerErrorInfo
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize

/**
 * مدير الإعلانات المركزي: بانر دائم، وإعلان بيني محكوم بفاصل cooldown_seconds
 * إلا في المؤشر واللوحة العائمة. حين يُفعَّل Unity Ads ويجهز إعلانه يُقدَّم على الرابط المباشر،
 * وإلا ظهرت بطاقتنا (عداد 5 ثوانٍ) إن كان direct_link_enabled.
 */
object Ads {
    private const val ROTATE = 60_000L

    private val handler = Handler(Looper.getMainLooper())
    private var host: MainActivity? = null
    private var container: FrameLayout? = null
    private var banner: PromoBannerView? = null
    private var unityBanner: BannerView? = null
    private var unityBannerLoaded = false
    private var registration: ListenerRegistration? = null
    private var observer: DefaultLifecycleObserver? = null
    private var dialog: Dialog? = null
    private var unityShowing = false
    private var closedAt = 0L
    private var shownOnce = false
    private var openingDone = false

    private val rotate = object : Runnable {
        override fun run() {
            banner?.change()
            // إعادة محاولة بانر Unity الذي تعذر تحميله
            if (!unityBannerLoaded) destroyUnityBanner()
            refresh()
            handler.postDelayed(this, ROTATE)
        }
    }

    /** يُستدعى من MainActivity.onCreate بعد ضبط الواجهة. */
    fun attach(activity: MainActivity, container: FrameLayout) {
        AdConfig.restore(activity)
        host = activity
        this.container = container
        val view = PromoBannerView(activity)
        view.onOpen = { open(activity, AdConfig.current.bannerLink) }
        container.removeAllViews()
        container.addView(view, FrameLayout.LayoutParams.MATCH_PARENT, (56 * activity.resources.displayMetrics.density).toInt())
        view.change()
        banner = view
        // الاستماع لـ Firestore ما دامت الشاشة ظاهرة فقط، فلا يعمل شيء أثناء اللعب
        val watcher = object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                registration = AdConfig.listen(activity) { refresh() }
                refresh()
            }

            override fun onStop(owner: LifecycleOwner) {
                registration?.remove()
                registration = null
            }
        }
        observer = watcher
        activity.lifecycle.addObserver(watcher)
        updateBanner()
        handler.removeCallbacks(rotate)
        handler.postDelayed(rotate, ROTATE)
        if (!openingDone) handler.postDelayed({ showOpening() }, 2000)
    }

    fun detach(activity: MainActivity) {
        if (host !== activity) return
        handler.removeCallbacksAndMessages(null)
        observer?.let { activity.lifecycle.removeObserver(it) }
        observer = null
        registration?.remove()
        registration = null
        dialog?.dismiss()
        dialog = null
        destroyUnityBanner()
        unityShowing = false
        banner = null
        container = null
        host = null
    }

    /** يطبق الإعدادات الحالية على Unity والبانر. */
    private fun refresh() {
        val activity = host ?: return
        UnityBridge.sync(activity) { refresh() }
        updateBanner()
    }

    private fun updateBanner() {
        val activity = host ?: return
        val box = container ?: return
        val config = AdConfig.current
        val id = config.unityBannerId
        if (UnityBridge.active && id.isNotEmpty()) {
            if (unityBanner?.placementId != id) createUnityBanner(activity, box, id)
        } else {
            destroyUnityBanner()
        }
        val unity = unityBannerLoaded
        val direct = !unity && config.directLinkEnabled
        unityBanner?.visibility = if (unity) View.VISIBLE else View.GONE
        banner?.visibility = if (direct) View.VISIBLE else View.GONE
        box.visibility = if (config.adsEnabled && (unity || direct)) View.VISIBLE else View.GONE
    }

    private fun createUnityBanner(activity: MainActivity, box: FrameLayout, id: String) {
        destroyUnityBanner()
        val view = BannerView(activity, id, UnityBannerSize(320, 50))
        view.setListener(object : BannerView.IListener {
            override fun onBannerLoaded(bannerAdView: BannerView?) = bannerState(bannerAdView, true)
            override fun onBannerFailedToLoad(bannerAdView: BannerView?, errorInfo: BannerErrorInfo?) =
                bannerState(bannerAdView, false)
            override fun onBannerShown(bannerAdView: BannerView?) = Unit
            override fun onBannerClick(bannerAdView: BannerView?) = Unit
            override fun onBannerLeftApplication(bannerView: BannerView?) = Unit
        })
        unityBanner = view
        view.visibility = View.GONE
        box.addView(view, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        view.load()
    }

    private fun bannerState(view: BannerView?, loaded: Boolean) {
        handler.post {
            if (view == null || view !== unityBanner) return@post
            unityBannerLoaded = loaded
            updateBanner()
        }
    }

    private fun destroyUnityBanner() {
        unityBanner?.let {
            container?.removeView(it)
            it.destroy()
        }
        unityBanner = null
        unityBannerLoaded = false
    }

    /** إعلان الافتتاح: مرة لكل تشغيل. */
    private fun showOpening() {
        val activity = host ?: return
        if (openingDone) return
        whenResumed(activity) {
            // لا تغطِّ نافذة ظاهرة مثل نافذة التحديث
            if (!openingDone && dialog == null && activity.hasWindowFocus()) {
                openingDone = true
                request(activity, false) {}
            }
        }
    }

    /** بطاقة بشرط مرور فترة التهدئة. */
    fun tap(context: Context, action: () -> Unit) = request(context, false, action)

    /** بطاقة في كل ضغطة دون تهدئة: إظهار المؤشر وتفعيل اللوحة العائمة. */
    fun always(context: Context, action: () -> Unit) = request(context, true, action)

    /** بعد ظهور نتيجة التبريد أو تحسين الذاكرة بلحظات، إن بقي المستخدم على الشاشة. */
    fun afterResult(activity: MainActivity) {
        handler.postDelayed({
            if (host === activity && activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                activity.hasWindowFocus()
            ) tap(activity) {}
        }, 1800)
    }

    private fun request(context: Context, forced: Boolean, action: () -> Unit) {
        val activity = context as? MainActivity
        if (dialog != null || unityShowing) return
        val config = AdConfig.current
        val cooling = shownOnce && SystemClock.elapsedRealtime() - closedAt < config.cooldownMs
        if (activity == null || activity.isFinishing || !config.adsEnabled || (cooling && !forced)) {
            action()
            return
        }
        if (showUnity(activity, action)) return
        if (config.directLinkEnabled) show(activity, action) else action()
    }

    /** إعلان Unity إن كان جاهزاً؛ عند فشل العرض نعود إلى بطاقتنا. */
    private fun showUnity(activity: MainActivity, action: () -> Unit): Boolean {
        var done = false
        var started = false
        fun end(shown: Boolean) {
            if (done) return
            done = true
            unityShowing = false
            if (shown) {
                shownOnce = true
                closedAt = SystemClock.elapsedRealtime()
                whenResumed(activity, action)
            } else {
                whenResumed(activity) {
                    if (AdConfig.current.directLinkEnabled && dialog == null) show(activity, action) else action()
                }
            }
        }
        val accepted = UnityBridge.show(activity, { started = true }, ::end)
        if (!accepted) return false
        unityShowing = true
        openingDone = true
        // حارس: إن لم يبدأ العرض خلال مهلة لا تبقى الأزرار معطلة
        handler.postDelayed({ if (!started) end(false) }, 8000)
        return true
    }

    private fun show(activity: MainActivity, action: () -> Unit) {
        // أي بطاقة ظهرت تغني عن بطاقة الافتتاح، فلا تتتابع بطاقتان
        openingDone = true
        val card = PromoCardView(activity)
        val created = object : Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar) {
            @Deprecated("Deprecated in Java")
            override fun onBackPressed() {
                if (card.canClose) card.onClose()
            }
        }
        fun finish() {
            if (dialog !== created) return
            dialog = null
            shownOnce = true
            closedAt = SystemClock.elapsedRealtime()
            created.dismiss()
        }
        card.onClose = {
            finish()
            whenResumed(activity, action)
        }
        card.onOpen = {
            finish()
            // ينفذ أمر الزر بعد العودة من المتصفح
            if (open(activity, AdConfig.current.cardLink)) afterReturn(activity, action) else whenResumed(activity, action)
        }
        created.setContentView(card, ViewGroup.LayoutParams(-1, -1))
        created.setCancelable(false)
        created.window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            setBackgroundDrawableResource(android.R.color.transparent)
        }
        dialog = created
        created.show()
    }

    /** يفتح الرابط في Chrome Custom Tabs؛ لا يحدث إلا بضغطة من المستخدم على زر الإعلان. */
    private fun open(activity: MainActivity, link: String): Boolean = try {
        val colors = CustomTabColorSchemeParams.Builder().setToolbarColor(0xFF120E1A.toInt()).build()
        CustomTabsIntent.Builder().setDefaultColorSchemeParams(colors).setShowTitle(true).build()
            .launchUrl(activity, Uri.parse(link))
        true
    } catch (_: ActivityNotFoundException) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
            true
        } catch (_: ActivityNotFoundException) {
            android.widget.Toast.makeText(activity, R.string.no_link_app, android.widget.Toast.LENGTH_SHORT).show()
            false
        }
    }

    /** ينفذ الأمر عندما تكون الشاشة في الواجهة (فوراً إن كانت ظاهرة). */
    private fun whenResumed(activity: MainActivity, action: () -> Unit) {
        if (activity.isDestroyed) return
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                owner.lifecycle.removeObserver(this)
                action()
            }
        })
    }

    /** ينتظر مغادرة الشاشة ثم العودة إليها. */
    private fun afterReturn(activity: MainActivity, action: () -> Unit) {
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            private var left = false
            override fun onPause(owner: LifecycleOwner) {
                left = true
            }

            override fun onResume(owner: LifecycleOwner) {
                if (!left) return
                owner.lifecycle.removeObserver(this)
                action()
            }
        })
    }
}
