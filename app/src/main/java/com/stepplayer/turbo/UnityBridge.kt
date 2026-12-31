package com.stepplayer.turbo

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsLoadOptions
import com.unity3d.ads.UnityAdsShowOptions

/**
 * Unity Ads: لا يُهيأ إلا حين unity_enabled = true ويوجد Game ID.
 * تغيير Game ID أو وضع الاختبار بعد التهيئة يسري عند تشغيل التطبيق من جديد.
 */
object UnityBridge {
    private const val TAG = "UnityBridge"
    private val handler = Handler(Looper.getMainLooper())
    private var initializing = false
    private var initialized = false
    private var loading = false
    private var loadedId: String? = null

    val active: Boolean
        get() = initialized && AdConfig.current.let { it.adsEnabled && it.unityEnabled }

    /** onReady يُستدعى مرة عند اكتمال التهيئة. */
    fun sync(activity: Activity, onReady: () -> Unit) {
        val config = AdConfig.current
        if (!config.adsEnabled || !config.unityEnabled || config.unityGameId.isEmpty()) return
        if (initialized) {
            load()
            return
        }
        if (initializing) return
        initializing = true
        UnityAds.initialize(
            activity.applicationContext, config.unityGameId, config.unityTestMode,
            object : IUnityAdsInitializationListener {
                override fun onInitializationComplete() {
                    handler.post {
                        initializing = false
                        initialized = true
                        load()
                        onReady()
                    }
                }

                override fun onInitializationFailed(error: UnityAds.UnityAdsInitializationError?, message: String?) {
                    Log.w(TAG, "init failed: $error $message")
                    handler.post { initializing = false }
                }
            }
        )
    }

    private fun load() {
        val id = AdConfig.current.unityInterstitialId
        if (!active || loading || id.isEmpty() || loadedId == id) return
        loading = true
        UnityAds.load(id, UnityAdsLoadOptions(), object : IUnityAdsLoadListener {
            override fun onUnityAdsAdLoaded(placementId: String?) {
                handler.post {
                    loading = false
                    loadedId = placementId
                }
            }

            override fun onUnityAdsFailedToLoad(placementId: String?, error: UnityAds.UnityAdsLoadError?, message: String?) {
                Log.w(TAG, "load failed: $error $message")
                handler.post { loading = false }
            }
        })
    }

    /** يعيد false إن لم يكن هناك إعلان جاهز. onStart و onEnd على الخيط الرئيسي. */
    fun show(activity: Activity, onStart: () -> Unit, onEnd: (Boolean) -> Unit): Boolean {
        val id = AdConfig.current.unityInterstitialId
        if (!active || loadedId != id) {
            load()
            return false
        }
        loadedId = null
        UnityAds.show(activity, id, UnityAdsShowOptions(), object : IUnityAdsShowListener {
            override fun onUnityAdsShowFailure(placementId: String?, error: UnityAds.UnityAdsShowError?, message: String?) {
                Log.w(TAG, "show failed: $error $message")
                handler.post {
                    onEnd(false)
                    load()
                }
            }

            override fun onUnityAdsShowStart(placementId: String?) {
                handler.post { onStart() }
            }

            override fun onUnityAdsShowClick(placementId: String?) = Unit

            override fun onUnityAdsShowComplete(placementId: String?, state: UnityAds.UnityAdsShowCompletionState?) {
                handler.post {
                    onEnd(true)
                    load()
                }
            }
        })
        return true
    }
}
