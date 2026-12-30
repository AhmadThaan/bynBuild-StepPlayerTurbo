package com.stepplayer.turbo

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.appodeal.ads.Appodeal
import com.appodeal.ads.BannerCallbacks
import com.appodeal.ads.InterstitialCallbacks
import com.appodeal.ads.RewardedVideoCallbacks
import com.appodeal.consent.ConsentManager
import com.appodeal.consent.ConsentManagerError
import com.appodeal.consent.OnConsentFormDismissedListener
import com.appodeal.consent.PrivacyOptionsRequirementStatus

/** إعلانات Appodeal: بانر أسفل الشاشة، وإعلان بيني كل 45 ثانية، وإعلان مكافأة كل 90 ثانية. */
object Ads {
    private const val APP_KEY = "2e05cc305d0b7d62c42e8056a339f15a5a5fd03068a2c9ee"

    /** false = إعلانات حقيقية. */
    private const val TEST_ADS = false
    private const val INTERSTITIAL_GAP = 45_000L
    private const val REWARD_GAP = 90_000L
    private const val TAG = "Ads"

    private val handler = Handler(Looper.getMainLooper())
    private var initialized = false
    private var host: MainActivity? = null

    private var interstitialClosedAt = -INTERSTITIAL_GAP
    private var rewardShownAt = -REWARD_GAP
    private var showingSince = -10_000L

    /** ما ينتظر إغلاق الإعلان المعروض حالياً؛ true إن ظهر الإعلان فعلاً. */
    private var onInterstitialDone: ((Boolean) -> Unit)? = null
    private var onRewardedDone: ((Boolean) -> Unit)? = null
    private var rewardEarned = false

    /** تُستدعى من MainActivity.onCreate؛ التهيئة مرة واحدة والتخزين المسبق تلقائي. */
    fun init(activity: Activity) {
        if (initialized) return
        initialized = true
        Appodeal.setTesting(TEST_ADS)
        setCallbacks()
        Appodeal.initialize(
            activity,
            APP_KEY,
            Appodeal.BANNER or Appodeal.INTERSTITIAL or Appodeal.REWARDED_VIDEO
        ) { errors ->
            errors?.forEach { Log.w(TAG, "init", it) }
        }
    }

    fun privacyOptionsRequired(): Boolean =
        ConsentManager.getPrivacyOptionsRequirementStatus() == PrivacyOptionsRequirementStatus.Required

    /** نافذة تغيير الموافقة، بطلب من المستخدم فقط. نافذة الموافقة الأولى تعرضها initialize تلقائياً. */
    fun showPrivacyOptions(activity: Activity) {
        ConsentManager.showPrivacyOptionsForm(
            activity = activity,
            listener = object : OnConsentFormDismissedListener {
                override fun onConsentFormDismissed(error: ConsentManagerError?) {
                    if (error != null) Log.w(TAG, "privacy options: ${error.localizedMessage}")
                }
            }
        )
    }

    /** يضع البانر في مكانه أعلى شريط التنقل. */
    fun attach(activity: MainActivity, container: FrameLayout) {
        host = activity
        val banner = Appodeal.getBannerView(activity)
        (banner.parent as? ViewGroup)?.removeView(banner)
        container.addView(
            banner,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL
            )
        )
        showBanner()
    }

    fun detach(activity: MainActivity) {
        if (host !== activity) return
        host = null
        handler.removeCallbacksAndMessages(null)
        onInterstitialDone = null
        onRewardedDone = null
        showingSince = -10_000L
    }

    private fun showBanner() {
        val activity = host ?: return
        Appodeal.show(activity, Appodeal.BANNER_VIEW)
    }

    private fun setCallbacks() {
        Appodeal.setBannerCallbacks(object : BannerCallbacks {
            override fun onBannerLoaded(height: Int, isPrecache: Boolean) {
                handler.post { showBanner() }
            }

            override fun onBannerFailedToLoad() = Unit
            override fun onBannerShown() = Unit
            override fun onBannerShowFailed() = Unit
            override fun onBannerClicked() = Unit
            override fun onBannerExpired() = Unit
        })
        Appodeal.setInterstitialCallbacks(object : InterstitialCallbacks {
            override fun onInterstitialClosed() {
                handler.post { onInterstitialDone?.invoke(true) }
            }

            override fun onInterstitialShowFailed() {
                handler.post { onInterstitialDone?.invoke(false) }
            }

            override fun onInterstitialLoaded(isPrecache: Boolean) = Unit
            override fun onInterstitialFailedToLoad() = Unit
            override fun onInterstitialShown() = Unit
            override fun onInterstitialClicked() = Unit
            override fun onInterstitialExpired() = Unit
        })
        Appodeal.setRewardedVideoCallbacks(object : RewardedVideoCallbacks {
            override fun onRewardedVideoFinished(amount: Double, currency: String) {
                handler.post { rewardEarned = true }
            }

            override fun onRewardedVideoClosed(finished: Boolean) {
                handler.post {
                    if (finished) rewardEarned = true
                    onRewardedDone?.invoke(true)
                }
            }

            override fun onRewardedVideoShowFailed() {
                handler.post { onRewardedDone?.invoke(false) }
            }

            override fun onRewardedVideoLoaded(isPrecache: Boolean) = Unit
            override fun onRewardedVideoFailedToLoad() = Unit
            override fun onRewardedVideoShown() = Unit
            override fun onRewardedVideoClicked() = Unit
            override fun onRewardedVideoExpired() = Unit
        })
    }

    /** ضغطة على زر عام: إعلان بيني إن مرّت المدة وكان جاهزاً، ثم ينفذ أمر الزر. */
    fun tap(context: android.content.Context, action: () -> Unit) {
        val activity = context as? MainActivity
        val now = SystemClock.elapsedRealtime()
        // ضغطة مزدوجة قبل ظهور الإعلان
        if (now - showingSince < 1500L) return
        if (activity == null || now - interstitialClosedAt < INTERSTITIAL_GAP ||
            !Appodeal.isLoaded(Appodeal.INTERSTITIAL)
        ) {
            action()
            return
        }
        showingSince = now
        onInterstitialDone = { shown ->
            onInterstitialDone = null
            showingSince = -10_000L
            if (shown) interstitialClosedAt = SystemClock.elapsedRealtime()
            whenResumed(activity, action)
        }
        if (!Appodeal.show(activity, Appodeal.INTERSTITIAL)) onInterstitialDone?.invoke(false)
    }

    /**
     * أزرار المكافأة: إعلان إن مرّت 90 ثانية وكان جاهزاً، ولا تُنفذ الميزة إلا بعد إكماله.
     * إذا لم تمر المدة أو لم يتوفر إعلان تُنفذ فوراً. لا تشغّل هذه الأزرار الإعلان البيني أبداً.
     */
    fun withReward(activity: MainActivity, action: () -> Unit) {
        val now = SystemClock.elapsedRealtime()
        if (now - showingSince < 1500L) return
        if (now - rewardShownAt < REWARD_GAP || !Appodeal.isLoaded(Appodeal.REWARDED_VIDEO)) {
            action()
            return
        }
        showingSince = now
        val previous = rewardShownAt
        rewardShownAt = now
        rewardEarned = false
        onRewardedDone = { shown ->
            onRewardedDone = null
            showingSince = -10_000L
            if (shown) {
                // إشعار إكمال الفيديو قد يصل بعد الإغلاق بقليل
                handler.postDelayed({
                    whenResumed(activity) {
                        if (rewardEarned) action()
                        else Toast.makeText(activity, R.string.reward_incomplete, Toast.LENGTH_LONG).show()
                    }
                }, 300)
            } else {
                rewardShownAt = previous
                whenResumed(activity, action)
            }
        }
        if (!Appodeal.show(activity, Appodeal.REWARDED_VIDEO)) onRewardedDone?.invoke(false)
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
