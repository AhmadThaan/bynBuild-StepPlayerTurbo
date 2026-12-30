package com.stepplayer.turbo

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator

/** مؤثرات Cyber/Esports مولّدة برمجياً عبر AudioTrack مع اهتزاز. */
object Fx {
    private val handler = Handler(Looper.getMainLooper())
    private val cache = mutableMapOf<String, ShortArray>()

    /** اهتزاز خفيف دون صوت لخطوات التحسين. */
    fun tick(context: Context) = vibrate(context, 12)

    /** اهتزاز أقوى عند اكتمال شحن التيربو. */
    fun lock(context: Context) = vibrate(context, 90)

    fun click(context: Context) = play(context, "click", 12, SfxSynth::click)
    fun nav(context: Context) = play(context, "nav", 18, SfxSynth::nav)
    fun startup(context: Context) = play(context, "startup", 60, SfxSynth::startup)
    fun charge(context: Context) = play(context, "charge", 90, SfxSynth::charge)
    fun turbo(context: Context) = play(context, "turbo", 140, SfxSynth::turbo)
    fun cool(context: Context) = play(context, "cool", 60, SfxSynth::cool)
    fun success(context: Context) = play(context, "success", 30, SfxSynth::success)

    private fun play(context: Context, key: String, vibrateMs: Long, make: () -> ShortArray) {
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
                        .setSampleRate(SfxSynth.RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
            track.write(samples, 0, samples.size)
            track.play()
            handler.postDelayed({ track.release() }, samples.size * 1000L / SfxSynth.RATE + 250L)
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
