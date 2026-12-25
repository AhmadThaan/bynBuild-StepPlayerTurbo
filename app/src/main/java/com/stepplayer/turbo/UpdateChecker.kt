package com.stepplayer.turbo

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** يفحص أحدث إصدار في GitHub Releases مرة عند تشغيل التطبيق. */
object UpdateChecker {
    private const val URL_LATEST =
        "https://api.github.com/repos/AhmadThaan/bynBuild-StepPlayerTurbo/releases/latest"
    private val VERSION = Regex("""v?(\d+(\.\d+)*)""", RegexOption.IGNORE_CASE)

    private data class Release(val version: String, val notes: String, val apk: String)

    private var checked = false

    fun check(activity: Activity) {
        if (checked) return
        checked = true
        Thread {
            val release = fetch() ?: return@Thread
            if (!isNewer(release.version, BuildConfig.VERSION_NAME)) return@Thread
            activity.runOnUiThread {
                // إذا أُعيد إنشاء الشاشة أثناء الفحص نعيده لاحقاً
                if (activity.isFinishing || activity.isDestroyed) checked = false
                else show(activity, release)
            }
        }.start()
    }

    private fun fetch(): Release? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(URL_LATEST).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "StepPlayerTurbo")
            }
            if (connection.responseCode != 200) return null
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val tag = VERSION.matchEntire(json.getString("tag_name").trim()) ?: return null
            val assets = json.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.getString("name").endsWith(".apk", ignoreCase = true) }
                ?.getString("browser_download_url") ?: return null
            val notes = if (json.isNull("body")) "" else json.optString("body")
            Release(tag.groupValues[1], notes, apk)
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    /** مقارنة رقمية لكل جزء: 1.10 أحدث من 1.9. */
    private fun isNewer(remote: String, local: String): Boolean {
        val a = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val b = local.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun show(activity: Activity, release: Release) {
        AlertDialog.Builder(activity)
            .setTitle(activity.getString(R.string.update_title, release.version))
            .setMessage(release.notes)
            .setPositiveButton(R.string.update_now) { _, _ ->
                try {
                    activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.apk)))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(activity, R.string.no_link_app, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.update_later, null)
            .show()
    }
}
