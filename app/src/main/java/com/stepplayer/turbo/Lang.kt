package com.stepplayer.turbo

import android.content.Context
import android.content.res.Configuration
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import java.util.Locale

/** لغة التطبيق المحفوظة (العربية افتراضياً) مع اتجاه التصميم المناسب. */
object Lang {
    private fun prefs(context: Context) = context.getSharedPreferences("turbo", Context.MODE_PRIVATE)

    fun code(context: Context): String = prefs(context).getString("lang", "ar") ?: "ar"

    fun toggle(context: Context) {
        prefs(context).edit().putString("lang", if (code(context) == "ar") "en" else "ar").apply()
    }

    /** يُستدعى من attachBaseContext في كل شاشة وخدمة. */
    fun wrap(base: Context): Context {
        val locale = Locale(code(base))
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    /** نص زر التبديل "AR | EN" مع تلوين اللغة الحالية. */
    fun label(context: Context): CharSequence {
        val text = SpannableString("AR|EN")
        val start = if (code(context) == "ar") 0 else 3
        text.setSpan(ForegroundColorSpan(Palette.GOLD), start, start + 2, 0)
        return text
    }
}
