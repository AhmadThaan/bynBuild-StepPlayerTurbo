package com.stepplayer.turbo

import android.app.NotificationManager
import android.content.ContentResolver
import android.content.Context
import android.provider.Settings

/** تغييرات النظام الحقيقية، مع حفظ القيم السابقة لاستعادتها. */
object SystemModes {

    private fun notifications(context: Context) =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun hasDndAccess(context: Context) = notifications(context).isNotificationPolicyAccessGranted

    fun dndOn(context: Context) {
        if (!hasDndAccess(context)) return
        val prefs = Prefs.get(context)
        if (!prefs.contains("oldFilter")) {
            prefs.edit().putInt("oldFilter", notifications(context).currentInterruptionFilter).apply()
        }
        notifications(context).setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
    }

    fun dndRestore(context: Context) {
        val prefs = Prefs.get(context)
        if (!prefs.contains("oldFilter") || !hasDndAccess(context)) return
        val old = prefs.getInt("oldFilter", NotificationManager.INTERRUPTION_FILTER_ALL)
        if (old != NotificationManager.INTERRUPTION_FILTER_UNKNOWN) {
            notifications(context).setInterruptionFilter(old)
        }
        prefs.edit().remove("oldFilter").apply()
    }

    /** يحتاج صلاحية "تعديل إعدادات النظام". يخفض السطوع إلى النصف مرة واحدة. */
    fun dimScreen(context: Context): Boolean {
        if (!Settings.System.canWrite(context)) return false
        val resolver = context.contentResolver
        val prefs = Prefs.get(context)
        if (prefs.contains("oldBright")) return true
        val current = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        val mode = Settings.System.getInt(
            resolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
        prefs.edit().putInt("oldBright", current).putInt("oldMode", mode).apply()
        Settings.System.putInt(
            resolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, (current / 2).coerceAtLeast(10))
        return true
    }

    fun restoreScreen(context: Context): Boolean {
        val prefs = Prefs.get(context)
        if (!prefs.contains("oldBright") || !Settings.System.canWrite(context)) return false
        val resolver = context.contentResolver
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, prefs.getInt("oldBright", 128))
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, prefs.getInt("oldMode", 1))
        prefs.edit().remove("oldBright").remove("oldMode").apply()
        return true
    }

    fun setSaver(context: Context, enabled: Boolean) {
        val prefs = Prefs.get(context)
        if (enabled) {
            prefs.edit().putBoolean("saver", true)
                .putBoolean("oldSync", ContentResolver.getMasterSyncAutomatically()).apply()
            ContentResolver.setMasterSyncAutomatically(false)
            dimScreen(context)
        } else {
            ContentResolver.setMasterSyncAutomatically(prefs.getBoolean("oldSync", true))
            prefs.edit().putBoolean("saver", false).apply()
            restoreScreen(context)
        }
    }
}
