package com.stepplayer.turbo

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool

/** مؤثرات SoundPool من res/raw. تحترم زر الكتم ولا توقف صوت التطبيقات الأخرى. */
object Sfx {
    enum class Sound(val res: Int) {
        TURBO_CHARGE(R.raw.sfx_turbo_charge), TURBO_LOCK(R.raw.sfx_turbo_lock),
        RADAR_PING(R.raw.sfx_radar_ping), RADAR_TICK(R.raw.sfx_radar_tick),
        CRYO_COOL(R.raw.sfx_cryo_cool), SWITCH_HEAVY(R.raw.sfx_switch), SWITCH_SOFT(R.raw.sfx_switch_soft)
    }

    private var pool: SoundPool? = null
    private val ids = mutableMapOf<Sound, Int>()
    private val streams = mutableListOf<Int>()

    /** يحمّل الأصوات مرة واحدة عند تشغيل التطبيق حتى تكون فورية. */
    fun init(context: Context) {
        if (pool != null) return
        val created = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        Sound.values().forEach { ids[it] = created.load(context.applicationContext, it.res, 1) }
        pool = created
    }

    fun play(context: Context, sound: Sound) {
        if (Prefs.muted(context)) return
        init(context)
        val stream = pool?.play(ids[sound] ?: return, 1f, 1f, 1, 0, 1f) ?: 0
        if (stream != 0) streams.add(stream)
    }

    /** يوقف الأصوات الطويلة عند إغلاق شاشة التحسين. */
    fun stopAll() {
        streams.forEach { pool?.stop(it) }
        streams.clear()
    }
}
