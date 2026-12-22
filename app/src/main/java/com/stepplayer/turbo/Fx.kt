package com.stepplayer.turbo

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** مؤثرات صوتية مولّدة برمجياً عبر AudioTrack مع اهتزاز. */
object Fx {
    private const val RATE = 22050
    private val handler = Handler(Looper.getMainLooper())
    private val cache = mutableMapOf<String, ShortArray>()

    fun click(context: Context) = play(context, "click", 70, 12) { tone(70, 1500.0, 900.0, 0.0) }
    fun nav(context: Context) = play(context, "nav", 130, 18) { tone(130, 500.0, 1300.0, 0.0) }
    fun startup(context: Context) = play(context, "startup", 700, 60) { tone(700, 120.0, 1400.0, 0.15) }
    fun turbo(context: Context) = play(context, "turbo", 900, 120) { tone(900, 90.0, 1900.0, 0.35) }
    fun cool(context: Context) = play(context, "cool", 900, 40) { tone(900, 2400.0, 500.0, 0.25) }
    fun success(context: Context) = play(context, "success", 260, 30) {
        tone(110, 880.0, 880.0, 0.0) + tone(150, 1320.0, 1320.0, 0.0)
    }

    /** صوت انزلاقي من تردد إلى آخر مع نسبة ضجيج. */
    private fun tone(ms: Int, from: Double, to: Double, noise: Double): ShortArray {
        val count = RATE * ms / 1000
        val random = Random(ms)
        var phase = 0.0
        return ShortArray(count) { i ->
            val t = i.toDouble() / count
            phase += 2 * PI * (from + (to - from) * t) / RATE
            val envelope = min(1.0, min(i / 200.0, (count - i) / 900.0))
            val wave = sin(phase) * 0.7 + sin(phase * 2) * 0.2
            val mixed = wave * (1 - noise) + (random.nextDouble() * 2 - 1) * noise
            (mixed * envelope * 9000).toInt().toShort()
        }
    }

    private fun play(context: Context, key: String, ms: Int, vibrateMs: Long, make: () -> ShortArray) {
        vibrate(context, vibrateMs)
        if (Prefs.muted(context)) return
        val samples = cache.getOrPut(key, make)
        try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
            track.write(samples, 0, samples.size)
            track.play()
            handler.postDelayed({ track.release() }, ms + 200L)
        } catch (_: IllegalStateException) {
        } catch (_: UnsupportedOperationException) {
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrate(context: Context, ms: Long) {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}
