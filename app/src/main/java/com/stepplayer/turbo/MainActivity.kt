package com.stepplayer.turbo

import android.os.Bundle
import android.view.View
import android.view.animation.OvershootInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.stepplayer.turbo.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // أندرويد 15 يفرض العرض من الحافة إلى الحافة
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(top = bars.top)
            binding.bottomNav.updatePadding(bottom = bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        binding.logoButton.setOnClickListener { pulseTurbo() }
        binding.bottomNav.setOnItemSelectedListener {
            pulseTurbo()
            true
        }
    }

    /** استدعِ هذه الدالة من أي زر تيربو ليتوهج الشعار. */
    fun pulseTurbo() {
        binding.topGlow.animate().cancel()
        binding.topLogo.animate().cancel()

        binding.topGlow.alpha = 1f
        binding.topGlow.scaleX = 1.4f
        binding.topGlow.scaleY = 1.4f
        binding.topGlow.animate().alpha(0.3f).scaleX(1f).scaleY(1f).setDuration(700).start()

        val logo: View = binding.topLogo
        logo.scaleX = 0.8f
        logo.scaleY = 0.8f
        logo.animate().scaleX(1f).scaleY(1f)
            .setInterpolator(OvershootInterpolator(3f)).setDuration(450).start()
    }
}
