package com.stepplayer.turbo

import android.content.Context
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import org.json.JSONException
import org.json.JSONObject

/**
 * إعدادات الإعلانات من Firestore (config/ads_settings) لحظياً، مع نسخة محلية للعمل دون إنترنت.
 * الأولوية: ما في الخادم، ثم المحفوظ سابقاً، ثم القيم المزروعة في الكود.
 */
object AdConfig {
    private const val KEY = "adSettings"

    data class Values(
        val adsEnabled: Boolean = true,
        val cooldownSeconds: Long = 40,
        val directLinkEnabled: Boolean = true,
        val bannerLink: String = "https://asiafilm.org/4/4b79521f12499718152ef363ef120301",
        val cardLink: String = "https://full-measure.org/4/3affc250f72ff9db781e19eaf92b5d52",
        val unityEnabled: Boolean = false,
        val unityTestMode: Boolean = false,
        val unityGameId: String = "",
        val unityInterstitialId: String = "Interstitial_Android",
        val unityBannerId: String = "Banner_Android"
    ) {
        val cooldownMs get() = cooldownSeconds * 1000L
    }

    var current = Values()
        private set

    private var restored = false

    fun restore(context: Context) {
        if (restored) return
        restored = true
        val saved = Prefs.get(context).getString(KEY, null) ?: return
        try {
            val json = JSONObject(saved)
            current = parse { json.opt(it) }
        } catch (error: JSONException) {
            Log.w("AdConfig", "bad saved settings", error)
        }
    }

    /** يستمع للوثيقة؛ onChange يُستدعى على الخيط الرئيسي عند تغير أي قيمة. */
    fun listen(context: Context, onChange: () -> Unit): ListenerRegistration {
        val prefs = Prefs.get(context.applicationContext)
        return FirebaseFirestore.getInstance().collection("config").document("ads_settings")
            .addSnapshotListener { snapshot, error ->
                if (error != null) Log.w("AdConfig", "listen failed", error)
                val data = snapshot?.data ?: return@addSnapshotListener
                val values = parse { data[it] }
                if (values == current) return@addSnapshotListener
                current = values
                prefs.edit().putString(KEY, toJson(values)).apply()
                onChange()
            }
    }

    /** الحقل الغائب أو الخاطئ يأخذ القيمة الافتراضية، ولا يُقبل إلا رابط https. */
    private fun parse(get: (String) -> Any?): Values {
        val d = Values()
        fun flag(key: String, fallback: Boolean) = get(key) as? Boolean ?: fallback
        fun string(key: String, fallback: String) = (get(key) as? String)?.trim() ?: fallback
        fun link(key: String, fallback: String) =
            string(key, fallback).takeIf { it.startsWith("https://") } ?: fallback
        return Values(
            flag("ads_enabled", d.adsEnabled),
            ((get("cooldown_seconds") as? Number)?.toLong() ?: d.cooldownSeconds).coerceIn(10L, 3600L),
            flag("direct_link_enabled", d.directLinkEnabled),
            link("banner_link", d.bannerLink),
            link("interstitial_link", d.cardLink),
            flag("unity_enabled", d.unityEnabled),
            flag("unity_test_mode", d.unityTestMode),
            string("unity_game_id", d.unityGameId),
            string("unity_interstitial_id", d.unityInterstitialId),
            string("unity_banner_id", d.unityBannerId)
        )
    }

    private fun toJson(v: Values) = JSONObject()
        .put("ads_enabled", v.adsEnabled)
        .put("cooldown_seconds", v.cooldownSeconds)
        .put("direct_link_enabled", v.directLinkEnabled)
        .put("banner_link", v.bannerLink)
        .put("interstitial_link", v.cardLink)
        .put("unity_enabled", v.unityEnabled)
        .put("unity_test_mode", v.unityTestMode)
        .put("unity_game_id", v.unityGameId)
        .put("unity_interstitial_id", v.unityInterstitialId)
        .put("unity_banner_id", v.unityBannerId)
        .toString()
}
