package com.stepplayer.turbo

import android.content.Context
import android.os.Build

/** ملف الجهاز حسب الرام الكلية وإصدار أندرويد، ويحدد شدة التنظيف. */
object DeviceProfile {
    /** passes = عدد مرات إرسال طلب الإيقاف. */
    enum class Tier(val passes: Int, val label: Int) {
        LIGHT(2, R.string.profile_light), BALANCED(1, R.string.profile_balanced), STABLE(1, R.string.profile_stable)
    }

    fun tier(totalMb: Long): Tier = when {
        // الرام التي يعلنها النظام أقل من المكتوبة على العلبة
        totalMb <= 4608 -> Tier.LIGHT
        totalMb >= 7168 -> Tier.STABLE
        else -> Tier.BALANCED
    }

    fun line(context: Context): String {
        val total = SystemStats.ram(context).totalMb
        val gigabytes = Math.round(total / 1024f).toString()
        return context.getString(
            R.string.profile_line, gigabytes, Build.VERSION.RELEASE, context.getString(tier(total).label)
        )
    }
}
