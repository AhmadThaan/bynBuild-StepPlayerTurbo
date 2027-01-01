package com.stepplayer.turbo

import android.app.Application

/** تهيئة الإعلانات انتقلت إلى MainActivity. */
class TurboApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Sfx.init(this)
        PushService.createChannel(this)
        PushService.subscribe()
    }
}
