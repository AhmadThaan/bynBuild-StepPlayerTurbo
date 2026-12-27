package com.stepplayer.turbo

import android.app.Application

class TurboApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Ads.init(this)
    }
}
