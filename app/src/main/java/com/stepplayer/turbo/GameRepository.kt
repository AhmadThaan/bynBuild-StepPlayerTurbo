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
        "com.tencent.ig" to R.string.ed_global,
        "com.pubg.krmobile" to R.string.ed_kr,
        "com.vng.pubgmobile" to R.string.ed_vn,
        "com.rekoo.pubgm" to R.string.ed_tw,
        "com.pubg.imobile" to R.string.ed_in,
        "com.tencent.iglite" to R.string.ed_lite,
        "com.tencent.tmgp.pubgmhd" to R.string.ed_cn,
        "com.dts.freefireth" to R.string.ed_ff,
        "com.dts.freefiremax" to R.string.ed_ffmax
    )

    /** رقم نص النسخة إن كانت اللعبة من ألعاب الباتل رويال، وإلا null. */
    fun editionFor(packageName: String, label: String): Int? {
        val name = label.lowercase().filter { it.isLetterOrDigit() }
        return when {
            ("pubg" in name || "ببجي" in name) && ("flash" in name || "فلاش" in name) -> R.string.ed_flash
            packageName == "com.netease.newspike" || "bloodstrike" in name -> R.string.ed_blood
            else -> battleRoyale[packageName]
        }
    }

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
                val label = app.loadLabel(pm).toString()
                AppEntry(app.packageName, label, pm.getApplicationIcon(app), isGame(app, label))
            }
            .sortedBy { it.label.lowercase() }
    }

    @Suppress("DEPRECATION")
    private fun isGame(app: ApplicationInfo, label: String): Boolean =
        app.category == ApplicationInfo.CATEGORY_GAME ||
            app.flags and ApplicationInfo.FLAG_IS_GAME != 0 ||
            editionFor(app.packageName, label) != null

    fun launchIntent(context: Context, packageName: String): Intent? {
        val pm: PackageManager = context.packageManager
        return pm.getLaunchIntentForPackage(packageName)
    }
}
