package com.stepplayer.turbo

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.stepplayer.turbo.databinding.ActivitySplashBinding

class SplashActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())

    private val openMain = Runnable {
        startActivity(Intent(this, MainActivity::class.java))
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.background = CyberGridDrawable(this)
        binding.logo.scaleX = 0.5f
        binding.logo.scaleY = 0.5f
        binding.logo.animate().scaleX(1f).scaleY(1f).setDuration(900).start()
        if (savedInstanceState == null) Fx.startup(this)
    }

    override fun onStart() {
        super.onStart()
        handler.postDelayed(openMain, 2000)
    }

    override fun onStop() {
        handler.removeCallbacks(openMain)
        super.onStop()
    }
}
