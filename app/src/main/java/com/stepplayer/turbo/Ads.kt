package com.stepplayer.turbo

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.FrameLayout
import android.widget.Toast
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
    private const val INTERSTITIAL_GAP = 3 * 60 * 1000L
    private const val RETRY = 30_000L
    private const val UNLOCK_TIME = 24 * 60 * 60 * 1000L

    private val handler = Handler(Looper.getMainLooper())
    private var interstitial: InterstitialAd? = null
    private var rewarded: RewardedAd? = null
    private var lastInterstitial = SystemClock.elapsedRealtime() - INTERSTITIAL_GAP + 60_000L
    private var onReward: (() -> Unit)? = null
    private var earned = false
    private var rewardContext: Context? = null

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

    fun unlocked(context: Context): Boolean =
        System.currentTimeMillis() - Prefs.get(context).getLong("unlockedAt", 0L) in 0 until UNLOCK_TIME

    /**
     * ينفذ action مباشرة إذا كانت الميزات مفتوحة، وإلا يعرض إعلان مكافأة يفتحها 24 ساعة.
     * إذا لم يتوفر إعلان (دون إنترنت مثلاً) لا نمنع المستخدم.
     */
    fun withReward(activity: Activity, action: () -> Unit) {
        val ad = rewarded
        rewardContext = activity.applicationContext
        if (unlocked(activity) || ad == null || !ad.isAvailable) {
            action()
            return
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.reward_title)
            .setMessage(R.string.reward_message)
            .setPositiveButton(R.string.reward_watch) { _, _ ->
                if (ad.isAvailable) {
                    onReward = action
                    earned = false
                    ad.showAd(activity)
                } else {
                    action()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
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
            handler.postDelayed({ deliver() }, 300)
            ad.loadAd()
        }

        override fun onRewardedFailedToShow(ad: RewardedAd, error: AdError) {
            onReward?.invoke()
            onReward = null
            ad.loadAd()
        }

        override fun onRewardedFailedToLoad(ad: RewardedAd, error: AdError) {
            handler.postDelayed({ ad.loadAd() }, maxOf(ad.cooldownRemainingMs, RETRY))
        }
    }

    private fun deliver() {
        val action = onReward ?: return
        onReward = null
        // سياق الشاشة الملفوف باللغة غير محفوظ لتجنب تسرب الذاكرة
        val context = rewardContext?.let { Lang.wrap(it) } ?: return
        if (earned) {
            Prefs.get(context).edit().putLong("unlockedAt", System.currentTimeMillis()).apply()
            action()
        } else {
            Toast.makeText(context, context.getString(R.string.reward_incomplete), Toast.LENGTH_LONG).show()
        }
    }
}
