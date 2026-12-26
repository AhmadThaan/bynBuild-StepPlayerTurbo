package com.stepplayer.turbo

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.FrameLayout
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import com.wortise.ads.AdError
import com.wortise.ads.AdSize
import com.wortise.ads.banner.BannerAd
import com.wortise.ads.interstitial.InterstitialAd
import com.wortise.ads.rewarded.RewardedAd
import com.wortise.ads.rewarded.models.Reward

/** إعلانات Wortise: بانر، وإعلان بيني بفاصل زمني، وإعلان مكافأة للميزات المتقدمة. */
object Ads {
    const val APP_ID = "1beb3e3b-1935-4f64-a458-88a563de7530"
    private const val BANNER_ID = "23a38cb6-4374-452d-8108-c2d4fe3cbe57"
    private const val INTERSTITIAL_ID = "d65af4ca-a8bb-43da-9df3-0a6a643a1032"
    private const val REWARDED_ID = "fe9d36a3-18e6-4e50-8ede-374c147e8db5"

    /** أقل فاصل بين إعلانين بينيين. */
    private const val INTERSTITIAL_GAP = 60 * 1000L
    private const val RETRY = 30_000L
    /** مدة استخدام الميزات بحرية بعد مشاهدة إعلان المكافأة. */
    private const val UNLOCK_TIME = 120 * 1000L

    private val handler = Handler(Looper.getMainLooper())
    private var interstitial: InterstitialAd? = null
    private var rewarded: RewardedAd? = null
    private var lastInterstitial = -INTERSTITIAL_GAP
    private var unlockedUntil = 0L
    private var onReward: (() -> Unit)? = null
    private var host: MainActivity? = null
    private var earned = false

    /** إعلان بيني مؤجل إلى ما بعد إعادة إنشاء الشاشة. */
    var pending = false

    fun banner(activity: Activity, container: FrameLayout): BannerAd {
        val metrics = activity.resources.displayMetrics
        val widthDp = (metrics.widthPixels / metrics.density).toInt()
        return BannerAd(activity).also {
            it.adSize = AdSize.getAnchoredAdaptiveBannerAdSize(activity, widthDp)
            it.adUnitId = BANNER_ID
            container.addView(it)
            it.loadAd()
        }
    }

    /** يحمّل الإعلانات الكاملة مرة واحدة، بعد انتهاء طلب الموافقة. */
    fun preload(context: Context) {
        val app = context.applicationContext
        if (interstitial == null) {
            interstitial = InterstitialAd(app, INTERSTITIAL_ID).also {
                it.listener = interstitialListener
                it.loadAd()
            }
        }
        if (rewarded == null) {
            rewarded = RewardedAd(app, REWARDED_ID).also {
                it.listener = rewardedListener
                it.loadAd()
            }
        }
    }

    fun showInterstitial(activity: Activity) {
        val ad = interstitial ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - lastInterstitial < INTERSTITIAL_GAP || !ad.isAvailable) return
        lastInterstitial = now
        ad.showAd(activity)
    }

    /**
     * يعرض إعلان المكافأة مباشرة دون أي سؤال، وينفذ action بعد إكماله، ثم تبقى الميزات مفتوحة دقيقتين.
     * إذا لم يتوفر إعلان تُنفذ الميزة مباشرة.
     */
    fun withReward(activity: MainActivity, action: () -> Unit) {
        val ad = rewarded
        if (SystemClock.elapsedRealtime() < unlockedUntil || ad == null || !ad.isAvailable) {
            action()
            return
        }
        host = activity
        onReward = action
        earned = false
        ad.showAd(activity)
    }

    private val interstitialListener = object : InterstitialAd.Listener {
        override fun onInterstitialDismissed(ad: InterstitialAd) {
            ad.loadAd()
        }

        override fun onInterstitialFailedToShow(ad: InterstitialAd, error: AdError) {
            ad.loadAd()
        }

        override fun onInterstitialFailedToLoad(ad: InterstitialAd, error: AdError) {
            handler.postDelayed({ ad.loadAd() }, maxOf(ad.cooldownRemainingMs, RETRY))
        }
    }

    private val rewardedListener = object : RewardedAd.Listener {
        override fun onRewardedCompleted(ad: RewardedAd, reward: Reward) {
            if (reward.success) earned = true
        }

        override fun onRewardedDismissed(ad: RewardedAd) {
            // المكافأة قد تصل بعد الإغلاق بقليل
            handler.postDelayed({ deliver(0) }, 300)
            ad.loadAd()
        }

        override fun onRewardedFailedToShow(ad: RewardedAd, error: AdError) {
            // تعذر العرض: ننفذ الميزة كما لو لم يتوفر إعلان
            val action = onReward
            val activity = host
            onReward = null
            host = null
            if (activity != null && !activity.isDestroyed) action?.invoke()
            ad.loadAd()
        }

        override fun onRewardedFailedToLoad(ad: RewardedAd, error: AdError) {
            handler.postDelayed({ ad.loadAd() }, maxOf(ad.cooldownRemainingMs, RETRY))
        }
    }

    /** ينتظر عودة الشاشة إلى الواجهة قبل تنفيذ الميزة. */
    private fun deliver(tries: Int) {
        val activity = host ?: return
        val action = onReward ?: return
        if (earned) {
            unlockedUntil = SystemClock.elapsedRealtime() + UNLOCK_TIME
            // لا إعلان بيني مباشرة بعد إعلان المكافأة
            lastInterstitial = SystemClock.elapsedRealtime()
            if (!activity.isDestroyed && !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && tries < 25) {
                handler.postDelayed({ deliver(tries + 1) }, 200)
                return
            }
        }
        onReward = null
        host = null
        if (activity.isDestroyed) return
        if (earned) action()
        else Toast.makeText(activity, R.string.reward_incomplete, Toast.LENGTH_LONG).show()
    }
}
