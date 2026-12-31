package com.stepplayer.turbo

import android.content.Context
import android.text.Html
import android.util.Log
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * إعدادات الإعلانات من صفحة بلوجر مع تخزين محلي.
 * الأولوية: ما جُلب الآن، ثم المحفوظ سابقاً، ثم القيم المزروعة في الكود.
 */
object AdConfig {
    private const val PAGE = "https://www.steply.click/p/app-config.html"
    private const val DEFAULT_BANNER = "https://asiafilm.org/4/4b79521f12499718152ef363ef120301"
    private const val DEFAULT_CARD = "https://full-measure.org/4/3affc250f72ff9db781e19eaf92b5d52"
    private const val DEFAULT_COOLDOWN = 40
    private const val KEY = "adConfig"

    data class Values(
        val bannerLink: String = DEFAULT_BANNER,
        val cardLink: String = DEFAULT_CARD,
        val cooldownMs: Long = DEFAULT_COOLDOWN * 1000L,
        val arabicTitle: String = "",
        val englishTitle: String = ""
    )

    @Volatile var current = Values()
        private set

    private var loaded = false

    /** يقرأ المحفوظ فوراً ثم يجلب الصفحة في خيط خلفي دون تأخير التشغيل. */
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val prefs = Prefs.get(context.applicationContext)
        prefs.getString(KEY, null)?.let { saved -> parse(saved)?.let { current = it } }
        thread(name = "ad-config") {
            val json = fetch()?.let(::extract) ?: return@thread
            parse(json)?.let {
                current = it
                prefs.edit().putString(KEY, json).apply()
            }
        }
    }

    private fun fetch(): String? = try {
        val connection = URL(PAGE).openConnection() as HttpURLConnection
        connection.connectTimeout = 6000
        connection.readTimeout = 6000
        connection.useCaches = false
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) null
            else connection.inputStream.bufferedReader().use { reader ->
                val buffer = CharArray(8192)
                val page = StringBuilder()
                while (page.length < 1_000_000) {
                    val read = reader.read(buffer)
                    if (read < 0) break
                    page.append(buffer, 0, read)
                }
                page.toString()
            }
        } finally {
            connection.disconnect()
        }
    } catch (error: IOException) {
        Log.w("AdConfig", "fetch failed", error)
        null
    }

    /** نص JSON داخل العنصر step-ad-config، أو حول "banner_link" إن لم يوجد العنصر. */
    private fun extract(page: String): String? {
        val element = Regex("id\\s*=\\s*[\"']step-ad-config[\"'][^>]*>").find(page)
        val region = if (element != null) {
            page.substring(element.range.last + 1)
        } else {
            val key = page.indexOf("banner_link")
            if (key < 0) return null
            page.substring(page.lastIndexOf('{', key).coerceAtLeast(0))
        }
        val open = region.indexOf('{')
        if (open < 0) return null
        val close = region.indexOf('}', open)
        if (close < 0) return null
        // محرر بلوجر قد يحوّل علامات التنصيص إلى رموز HTML أو علامات منحنية
        return Html.fromHtml(region.substring(open, close + 1), Html.FROM_HTML_MODE_LEGACY).toString()
            .replace('\u00a0', ' ').replace('\u201c', '"').replace('\u201d', '"')
    }

    private fun parse(json: String): Values? = try {
        val data = JSONObject(json)
        val seconds = data.optInt("cooldown_seconds", data.optInt("cooldown", DEFAULT_COOLDOWN))
        Values(
            link(data.optString("banner_link"), DEFAULT_BANNER),
            link(data.optString("interstitial_link"), DEFAULT_CARD),
            seconds.coerceIn(10, 3600) * 1000L,
            data.optString("custom_ar_title").trim(),
            data.optString("custom_en_title").trim()
        )
    } catch (_: JSONException) {
        null
    }

    /** لا يُقبل إلا رابط https. */
    private fun link(value: String, fallback: String) =
        value.trim().takeIf { it.startsWith("https://") } ?: fallback
}
