package com.stepplayer.turbo

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner

/**
 * مدير الإعلانات المركزي: بانر ثابت، وبطاقة بينية بفاصل تهدئة (40 ثانية أو القيمة البعيدة).
 * مدد العداد: 3 ثوانٍ للأزرار العامة، 5 للأدوات، 1 لتحدي الصديق.
 */
object Ads {
    private const val ROTATE = 60_000L

    private val handler = Handler(Looper.getMainLooper())
    private var host: MainActivity? = null
    private var banner: PromoBannerView? = null
    private var dialog: Dialog? = null
    private var closedAt = 0L
    private var shownOnce = false
    private var openingDone = false

    private val rotate = object : Runnable {
        override fun run() {
            banner?.let {
                it.change()
                it.visibility = android.view.View.VISIBLE
            }
            handler.postDelayed(this, ROTATE)
        }
    }

    /** يُستدعى من MainActivity.onCreate بعد ضبط الواجهة. */
    fun attach(activity: MainActivity, container: FrameLayout) {
        AdConfig.load(activity)
        host = activity
        val view = PromoBannerView(activity)
        view.onOpen = { open(activity, AdConfig.current.bannerLink) }
        // الإغلاق يخفيه حتى التبديل التالي
        view.onClose = { view.visibility = android.view.View.GONE }
        container.removeAllViews()
        container.addView(view, FrameLayout.LayoutParams.MATCH_PARENT, (56 * activity.resources.displayMetrics.density).toInt())
        view.change()
        banner = view
        handler.removeCallbacks(rotate)
        handler.postDelayed(rotate, ROTATE)
        if (!openingDone) handler.postDelayed({ showOpening() }, 2000)
    }

    fun detach(activity: MainActivity) {
        if (host !== activity) return
        handler.removeCallbacksAndMessages(null)
        dialog?.dismiss()
        dialog = null
        banner = null
        host = null
    }

    /** بطاقة الافتتاح: مرة لكل تشغيل، دون شرط التهدئة. */
    private fun showOpening() {
        val activity = host ?: return
        if (openingDone) return
        whenResumed(activity) {
            if (!openingDone && dialog == null) {
                openingDone = true
                show(activity, 3) {}
            }
        }
    }

    /** زر عام. */
    fun tap(context: Context, action: () -> Unit) = request(context, 3, action)

    /** أداة أو ميزة متقدمة. */
    fun tool(context: Context, action: () -> Unit) = request(context, 5, action)

    /** تحدي صديق. */
    fun challenge(context: Context, action: () -> Unit) = request(context, 1, action)

    /** بعد ظهور نتيجة التبريد أو تحسين الذاكرة بلحظات، إن بقي المستخدم على الشاشة. */
    fun afterResult(activity: MainActivity) {
        handler.postDelayed({
            if (host === activity && activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                activity.hasWindowFocus()
            ) tap(activity) {}
        }, 1800)
    }

    private fun request(context: Context, seconds: Int, action: () -> Unit) {
        val activity = context as? MainActivity
        if (dialog != null) return
        val cooling = shownOnce && SystemClock.elapsedRealtime() - closedAt < AdConfig.current.cooldownMs
        if (activity == null || activity.isFinishing || cooling) {
            action()
            return
        }
        show(activity, seconds, action)
    }

    private fun show(activity: MainActivity, seconds: Int, action: () -> Unit) {
        val card = PromoCardView(activity, seconds)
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
