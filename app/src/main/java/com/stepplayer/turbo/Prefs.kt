package com.stepplayer.turbo

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    fun get(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("turbo", Context.MODE_PRIVATE)

    fun turboMax(context: Context) = get(context).getBoolean("turboMax", true)
    fun setTurboMax(context: Context, value: Boolean) = get(context).edit().putBoolean("turboMax", value).apply()

    fun muted(context: Context) = get(context).getBoolean("muted", false)
    fun setMuted(context: Context, value: Boolean) = get(context).edit().putBoolean("muted", value).apply()

    fun crossColor(context: Context) = get(context).getInt("crossColor", 0xFFFF1E56.toInt())
    fun setCrossColor(context: Context, value: Int) = get(context).edit().putInt("crossColor", value).apply()

    /** حجم المؤشر بوحدة dp */
    fun crossSize(context: Context) = get(context).getInt("crossSize", 28)
    fun setCrossSize(context: Context, value: Int) = get(context).edit().putInt("crossSize", value).apply()

    fun crossShape(context: Context) = get(context).getInt("crossShape", 0)
    fun setCrossShape(context: Context, value: Int) = get(context).edit().putInt("crossShape", value).apply()

    /** إزاحة المؤشر عن منتصف الشاشة بالبكسل */
    fun crossX(context: Context) = get(context).getInt("crossX", 0)
    fun crossY(context: Context) = get(context).getInt("crossY", 0)
    fun setCrossOffset(context: Context, x: Int, y: Int) =
        get(context).edit().putInt("crossX", x).putInt("crossY", y).apply()

    fun moveStep(context: Context) = get(context).getInt("moveStep", 1)
    fun setMoveStep(context: Context, value: Int) = get(context).edit().putInt("moveStep", value).apply()
}

/** ألوان الإضاءة حسب وضع الأداء. */
object Palette {
    const val RED = 0xFFFF1E56.toInt()
    const val GOLD = 0xFFFF9A00.toInt()
    const val CYAN = 0xFF00E5FF.toInt()
    const val OK = 0xFF2BFF9A.toInt()

    fun primary(context: Context) = if (Prefs.turboMax(context)) RED else CYAN
    fun secondary(context: Context) = GOLD
}
