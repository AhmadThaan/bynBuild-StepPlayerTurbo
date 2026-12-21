package com.stepplayer.turbo

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.appcompat.app.AppCompatActivity
import com.stepplayer.turbo.databinding.ActivitySplashBinding

class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private val handler = Handler(Looper.getMainLooper())
    private val animators = mutableListOf<ValueAnimator>()

    private val openMain = Runnable {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        animators += ValueAnimator.ofFloat(0f, 1f).apply {
            duration = DURATION
            interpolator = DecelerateInterpolator()
            addUpdateListener { binding.ring.progress = it.animatedValue as Float }
        }
        animators += pulse(binding.logo, 1f, 1.07f)
        animators += pulse(binding.glow, 0.85f, 1.15f)
        animators.forEach { it.start() }
    }

    private fun pulse(view: View, from: Float, to: Float) =
        ObjectAnimator.ofPropertyValuesHolder(
            view,
            PropertyValuesHolder.ofFloat(View.SCALE_X, from, to),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, from, to)
        ).apply {
            duration = 500
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }

    override fun onStart() {
        super.onStart()
        handler.postDelayed(openMain, DURATION)
    }

    override fun onStop() {
        handler.removeCallbacks(openMain)
        super.onStop()
    }

    override fun onDestroy() {
        animators.forEach { it.cancel() }
        super.onDestroy()
    }

    private companion object {
        const val DURATION = 2000L
    }
}
