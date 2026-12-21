package com.stepplayer.turbo

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

data class AppEntry(val packageName: String, val label: String, val icon: Drawable, val isGame: Boolean)

object GameRepository {

    /** نسخ ببجي وفري فاير المعروفة. تظهر البطاقة فقط إذا كانت النسخة مثبتة. */
    val battleRoyale = linkedMapOf(
        "com.tencent.ig" to "PUBG Mobile · العالمية",
        "com.pubg.krmobile" to "PUBG Mobile · الكورية",
        "com.vng.pubgmobile" to "PUBG Mobile · الفيتنامية",
        "com.rekoo.pubgm" to "PUBG Mobile · التايوانية",
        "com.pubg.imobile" to "BGMI · الهندية",
        "com.tencent.iglite" to "PUBG Mobile Lite",
        "com.tencent.tmgp.pubgmhd" to "Game for Peace · الصينية",
        "com.dts.freefireth" to "Free Fire",
        "com.dts.freefiremax" to "Free Fire MAX"
    )

    private const val PREFS = "games"
    private const val MANUAL = "manual"

    fun manual(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(MANUAL, emptySet()).orEmpty()

    fun saveManual(context: Context, packages: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(MANUAL, packages).apply()
    }

    /** كل التطبيقات القابلة للتشغيل. يُستدعى من خيط خلفي. */
    fun launchableApps(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val activities = pm.queryIntentActivities(intent, 0)
        return activities
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != context.packageName }
            .map {
                val app = it.activityInfo.applicationInfo
                AppEntry(app.packageName, app.loadLabel(pm).toString(), app.loadIcon(pm), isGame(app))
            }
            .sortedBy { it.label.lowercase() }
    }

    @Suppress("DEPRECATION")
    private fun isGame(app: ApplicationInfo): Boolean =
        app.category == ApplicationInfo.CATEGORY_GAME ||
            app.flags and ApplicationInfo.FLAG_IS_GAME != 0 ||
            app.packageName in battleRoyale

    fun launchIntent(context: Context, packageName: String): Intent? {
        val pm: PackageManager = context.packageManager
        return pm.getLaunchIntentForPackage(packageName)
    }
}
