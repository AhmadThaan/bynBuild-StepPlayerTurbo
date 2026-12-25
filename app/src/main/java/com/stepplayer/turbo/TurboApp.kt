package com.stepplayer.turbo

import android.app.Application
import com.wortise.ads.AdSettings
import com.wortise.ads.WortiseSdk

class TurboApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // وضع الاختبار يُضبط من gradle.properties (ADS_TEST)
        AdSettings.testEnabled = BuildConfig.ADS_TEST
        WortiseSdk.initialize(this, Ads.APP_ID)
    }
}
