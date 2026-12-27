package com.stepplayer.turbo

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.Toast
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.startapp.sdk.ads.banner.Banner
import com.startapp.sdk.adsbase.Ad
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.adlisteners.AdDisplayListener
import com.startapp.sdk.adsbase.adlisteners.AdEventListener

/** إعلانات Start.io: بانر دائم، وإعلان بيني كل 45 ثانية، وإعلان مكافأة كل 90 ثانية. */
object Ads {
    const val APP_ID = "211998201"

    /** مؤقت للاختبار: اجعله false قبل نشر التطبيق. */
    const val TEST_ADS = true
    private const val INTERSTITIAL_GAP = 45_000L
    private const val REWARD_GAP = 90_000L
    private const val RETRY = 30_000L

    private val handler = Handler(Looper.getMainLooper())
    private var host: MainActivity? = null
    private val reported = mutableSetOf<String>()

    private var interstitial: StartAppAd? = null
    private var rewarded: StartAppAd? = null
    private var loadingInterstitial = false
    private var loadingRewarded = false

    private var interstitialClosedAt = -INTERSTITIAL_GAP
    private var rewardShownAt = -REWARD_GAP
    private var showingSince = -10_000L

    /** يضيف البانر ويحمّل الإعلانات الكاملة مسبقاً. */
    fun attach(activity: MainActivity, container: FrameLayout) {
        host = activity
        container.addView(
            Banner(activity),
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL
            )
        )
        loadInterstitial()
        loadRewarded()
    }

    fun detach(activity: MainActivity) {
        if (host !== activity) return
        host = null
        handler.removeCallbacksAndMessages(null)
        interstitial = null
        rewarded = null
        loadingInterstitial = false
        loadingRewarded = false
        showingSince = -10_000L
    }

    private fun loadInterstitial() {
        val activity = host ?: return
        if (loadingInterstitial || interstitial != null) return
        loadingInterstitial = true
        val ad = StartAppAd(activity)
        ad.loadAd(object : AdEventListener {
            override fun onReceiveAd(received: Ad) {
                if (host !== activity) return
                loadingInterstitial = false
                interstitial = ad
                report(activity, "interstitial", null, true)
            }

            override fun onFailedToReceiveAd(failed: Ad?) {
                if (host !== activity) return
                loadingInterstitial = false
                report(activity, "interstitial", failed?.errorMessage, false)
                handler.postDelayed({ loadInterstitial() }, RETRY)
            }
        })
    }

    private fun loadRewarded() {
        val activity = host ?: return
        if (loadingRewarded || rewarded != null) return
        loadingRewarded = true
        val ad = StartAppAd(activity)
        ad.loadAd(StartAppAd.AdMode.REWARDED_VIDEO, object : AdEventListener {
            override fun onReceiveAd(received: Ad) {
                if (host !== activity) return
                loadingRewarded = false
                rewarded = ad
                report(activity, "rewarded", null, true)
            }

            override fun onFailedToReceiveAd(failed: Ad?) {
                if (host !== activity) return
                loadingRewarded = false
                report(activity, "rewarded", failed?.errorMessage, false)
                handler.postDelayed({ loadRewarded() }, RETRY)
            }
        })
    }

    /** في وضع الاختبار فقط: يعرض مرة لكل نوع هل وصل الإعلان، أو سبب فشله كما يذكره Start.io. */
    private fun report(context: Context, type: String, error: String?, ready: Boolean) {
        if (!TEST_ADS || !reported.add("$type-$ready")) return
        val text = if (ready) "Start.io $type: ready" else "Start.io $type: ${error ?: "no ad"}"
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }

    /** ضغطة على زر عام: إعلان بيني إن مرّت المدة وكان جاهزاً، ثم ينفذ أمر الزر. */
    fun tap(context: Context, action: () -> Unit) {
        val activity = context as? MainActivity
        val now = SystemClock.elapsedRealtime()
        // ضغطة مزدوجة قبل ظهور الإعلان
        if (now - showingSince < 1500L) return
        val ad = interstitial
        if (activity == null || ad == null || now - interstitialClosedAt < INTERSTITIAL_GAP) {
            if (ad == null) loadInterstitial()
            action()
            return
        }
        interstitial = null
        showingSince = now
        var finished = false
        fun finish(shown: Boolean) {
            if (finished) return
            finished = true
            showingSince = -10_000L
            if (shown) interstitialClosedAt = SystemClock.elapsedRealtime()
            loadInterstitial()
            whenResumed(activity, action)
        }
        ad.showAd(object : AdDisplayListener {
            override fun adHidden(hidden: Ad) = finish(true)
            override fun adNotDisplayed(missed: Ad) = finish(false)
            override fun adDisplayed(displayed: Ad) = Unit
            override fun adClicked(clicked: Ad) = Unit
        })
    }

    /**
     * أزرار المكافأة الخمسة: إعلان إن مرّت 90 ثانية وكان جاهزاً، ولا تُنفذ الميزة إلا بعد إكماله.
     * إذا لم تمر المدة أو لم يتوفر إعلان تُنفذ فوراً. لا تشغّل هذه الأزرار الإعلان البيني أبداً.
     */
    fun withReward(activity: MainActivity, action: () -> Unit) {
        val now = SystemClock.elapsedRealtime()
        if (now - showingSince < 1500L) return
        val ad = rewarded
        if (ad == null || now - rewardShownAt < REWARD_GAP) {
            if (ad == null) loadRewarded()
            action()
            return
        }
        rewarded = null
        showingSince = now
        val previous = rewardShownAt
        rewardShownAt = now
        var completed = false
        var finished = false
        ad.setVideoListener { completed = true }
        ad.showAd(object : AdDisplayListener {
            override fun adHidden(hidden: Ad) {
                if (finished) return
                finished = true
                showingSince = -10_000L
                loadRewarded()
                // إشعار إكمال الفيديو قد يصل بعد الإغلاق بقليل
                handler.postDelayed({
                    whenResumed(activity) {
                        if (completed) action()
                        else Toast.makeText(activity, R.string.reward_incomplete, Toast.LENGTH_LONG).show()
                    }
                }, 300)
            }

            override fun adNotDisplayed(missed: Ad) {
                if (finished) return
                finished = true
                showingSince = -10_000L
                rewardShownAt = previous
                loadRewarded()
                whenResumed(activity, action)
            }

            override fun adDisplayed(displayed: Ad) = Unit
            override fun adClicked(clicked: Ad) = Unit
        })
    }

    /** ينفذ الأمر عندما تعود الشاشة إلى الواجهة (فوراً إن كانت ظاهرة). */
    private fun whenResumed(activity: MainActivity, action: () -> Unit) {
        if (activity.isDestroyed) return
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                owner.lifecycle.removeObserver(this)
                action()
            }
        })
    }
}
