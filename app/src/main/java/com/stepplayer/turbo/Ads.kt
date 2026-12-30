package com.stepplayer.turbo

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** إعلانات Appodeal: بانر أسفل الشاشة، وإعلان بيني بفاصل 40 ثانية على الأقل، ومكافأة على أربع ميزات. */
object Ads {
    private const val APP_KEY = "2e05cc305d0b7d62c42e8056a339f15a5a5fd03068a2c9ee"

    /** false = إعلانات حقيقية. */
    private const val TEST_ADS = false
    private const val INTERSTITIAL_GAP = 40_000L
    private const val TAG = "Ads"

    private val handler = Handler(Looper.getMainLooper())
    private var initialized = false
    private var host: MainActivity? = null

    private var interstitialClosedAt = -INTERSTITIAL_GAP
    private var showingSince = -10_000L

    /** ما ينتظر إغلاق الإعلان المعروض حالياً؛ true إن ظهر الإعلان فعلاً. */
    private var onInterstitialDone: ((Boolean) -> Unit)? = null
    private var onRewardedDone: ((Boolean) -> Unit)? = null
    private var rewardEarned = false

    /** آخر أحداث الإعلانات، تظهر في شاشة التشخيص. */
    private val events = ArrayDeque<String>()

    private fun note(event: String) {
        Log.d(TAG, event)
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        handler.post {
            events.addLast("$time $event")
            while (events.size > 30) events.removeFirst()
        }
    }

    /** تقرير حالة Appodeal (بالإنجليزية ليسهل إرساله للدعم). */
    fun report(): String {
        val types = listOf(
            "banner" to Appodeal.BANNER,
            "interstitial" to Appodeal.INTERSTITIAL,
            "rewarded" to Appodeal.REWARDED_VIDEO
        )
        val status = types.joinToString("\n") { (name, type) ->
            "$name: initialized=${Appodeal.isInitialized(type)} loaded=${Appodeal.isLoaded(type)}"
        }
        val banner = host?.findViewById<View>(R.id.appodealBannerView)
        val size = "banner view: ${banner?.width}x${banner?.height} shown=${banner?.isShown}"
        return "$size\n" +
            "Appodeal ${Appodeal.getVersion()} | app ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
            "consent: ${ConsentManager.status}\n$status\n\n" +
            events.joinToString("\n").ifEmpty { "no events" }
    }

    /** تُستدعى من MainActivity.onCreate؛ التهيئة مرة واحدة والتخزين المسبق تلقائي. */
    fun init(activity: Activity) {
        if (initialized) return
        initialized = true
        Appodeal.setTesting(TEST_ADS)
        // يجب تحديد مكان البانر قبل التهيئة
        Appodeal.setBannerViewId(R.id.appodealBannerView)
        Appodeal.setSharedAdsInstanceAcrossActivities(true)
        setCallbacks()
        Appodeal.initialize(
            activity,
            APP_KEY,
            Appodeal.BANNER or Appodeal.INTERSTITIAL or Appodeal.REWARDED_VIDEO
        ) { errors ->
            note("init finished, errors=${errors?.size ?: 0}")
            errors?.forEach { note("init error: ${it.message}") }
            handler.post { showBanner() }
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

    /** يعرض البانر داخل BannerView الموجود في activity_main (الطريقة الموثقة من Appodeal). */
    fun attach(activity: MainActivity) {
        host = activity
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

    /** يُستدعى أيضاً بعد التهيئة وعند العودة للتطبيق، كما يوصي توثيق Appodeal. */
    fun showBanner() {
        val activity = host ?: return
        val shown = Appodeal.show(activity, Appodeal.BANNER_VIEW)
        note("banner show() = $shown")
    }

    private fun setCallbacks() {
        Appodeal.setBannerCallbacks(object : BannerCallbacks {
            override fun onBannerLoaded(height: Int, isPrecache: Boolean) {
                note("banner loaded")
                handler.post { showBanner() }
            }

            override fun onBannerFailedToLoad() = note("banner failed to load")
            override fun onBannerShown() = note("banner shown")
            override fun onBannerShowFailed() = note("banner show failed")
            override fun onBannerClicked() = Unit
            override fun onBannerExpired() = Unit
        })
        Appodeal.setInterstitialCallbacks(object : InterstitialCallbacks {
            override fun onInterstitialClosed() {
                handler.post { onInterstitialDone?.invoke(true) }
            }

            override fun onInterstitialShowFailed() {
                note("interstitial show failed")
                handler.post { onInterstitialDone?.invoke(false) }
            }

            override fun onInterstitialLoaded(isPrecache: Boolean) = note("interstitial loaded")
            override fun onInterstitialFailedToLoad() = note("interstitial failed to load")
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
                note("rewarded show failed")
                handler.post { onRewardedDone?.invoke(false) }
            }

            override fun onRewardedVideoLoaded(isPrecache: Boolean) = note("rewarded loaded")
            override fun onRewardedVideoFailedToLoad() = note("rewarded failed to load")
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
        val previous = interstitialClosedAt
        interstitialClosedAt = now
        onInterstitialDone = { shown ->
            onInterstitialDone = null
            showingSince = -10_000L
            // الفاصل يُحسب من إغلاق الإعلان؛ وإن لم يظهر لا يُحتسب
            interstitialClosedAt = if (shown) SystemClock.elapsedRealtime() else previous
            whenResumed(activity, action)
        }
        if (!Appodeal.show(activity, Appodeal.INTERSTITIAL)) onInterstitialDone?.invoke(false)
    }

    /**
     * أزرار المكافأة: إعلان عند كل ضغطة إن كان محمّلاً، ولا تُنفذ الميزة إلا بعد إكماله.
     * إذا لم يتوفر إعلان تُنفذ فوراً. لا تشغّل هذه الأزرار الإعلان البيني أبداً.
     */
    fun withReward(activity: MainActivity, action: () -> Unit) {
        val now = SystemClock.elapsedRealtime()
        if (now - showingSince < 1500L) return
        if (!Appodeal.isLoaded(Appodeal.REWARDED_VIDEO)) {
            action()
            return
        }
        showingSince = now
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
