package com.stepplayer.turbo

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics

/** أحداث Firebase Analytics المخصصة. */
object Events {
    /** زر "تشغيل بتيربو". */
    fun launchTurbo(context: Context, game: String) = log(context, "launch_turbo", "game_package", game)

    /** زر "مؤشر التصويب العائم": من التطبيق أو من اللوحة العائمة. */
    fun crosshair(context: Context, source: String) = log(context, "crosshair_click", "source", source)

    /** زر "بدء فحص السرعة". */
    fun speedTest(context: Context) = log(context, "speed_test_click", null, null)

    private fun log(context: Context, name: String, key: String?, value: String?) {
        val params = Bundle()
        if (key != null) params.putString(key, value)
        FirebaseAnalytics.getInstance(context.applicationContext).logEvent(name, params)
    }
}
