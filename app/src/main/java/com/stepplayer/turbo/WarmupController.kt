package com.stepplayer.turbo

import android.app.AlertDialog
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import android.widget.Toast
import com.stepplayer.turbo.databinding.ViewWarmupBinding

/** صالة التسخين. لا إعلان عند الدخول أو أثناء الجولة، بل بعد إنهائها. */
class WarmupController(private val context: Context, private val ui: ViewWarmupBinding) {

    private var arena: Dialog? = null
    private var code: String? = null
    private val hasGyro = (context.getSystemService(Context.SENSOR_SERVICE) as SensorManager)
        .getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null

    init {
        ui.daily.setOnClickListener { workout(null) }
        ui.drillFlick.setOnClickListener { practice(Drill.FLICK) }
        ui.drillTrack.setOnClickListener { practice(Drill.TRACK) }
        ui.drillRecoil.setOnClickListener { practice(Drill.RECOIL) }
        ui.drillGyro.setOnClickListener { practice(Drill.GYRO) }
        ui.newChallenge.setOnClickListener { Ads.challenge(context) { showCode(Warmup.newCode()) } }
        ui.joinChallenge.setOnClickListener {
            val typed = ui.codeInput.text.toString().trim().uppercase(java.util.Locale.ROOT)
            if (Warmup.seed(typed) == null) toast(R.string.bad_code)
            else Ads.challenge(context) { workout(typed) }
        }
        ui.shareLast.setOnClickListener {
            val score = Prefs.get(context).getInt("wuLast", -1)
            if (score < 0) toast(R.string.play_first) else ShareCard.share(context, score, null)
        }
        ui.gyroNote.visibility = if (hasGyro) android.view.View.GONE else android.view.View.VISIBLE
        refresh()
    }

    fun refresh() {
        val xp = Warmup.xp(context)
        val next = Warmup.nextRankAt(context)
        ui.rank.text = Warmup.rankName(context)
        ui.xp.text = if (next == null) context.getString(R.string.xp_max, xp.toString())
        else context.getString(R.string.xp_next, xp.toString(), next.toString())
        ui.streakDays.text = context.getString(R.string.share_streak, Warmup.streak(context).toString())
        val history = Warmup.history(context)
        val today = history[Warmup.today()]
        val yesterday = history[Warmup.today() - 1]
        ui.compare.text = when {
            today == null -> context.getString(R.string.no_today)
            yesterday == null -> context.getString(R.string.today_score, today.toString())
            else -> context.getString(R.string.vs_yesterday, today.toString(), "%+d".format(java.util.Locale.US, today - yesterday))
        }
        ui.weakText.text = Warmup.weakness(context)
        ui.history.invalidate()
        ui.weakMap.invalidate()
    }

    private fun practice(drill: Drill) {
        if (drill == Drill.GYRO && !hasGyro) {
            AlertDialog.Builder(context).setMessage(R.string.no_gyro_drill).setPositiveButton(R.string.ok, null).show()
            return
        }
        open(listOf(drill), 20_000L, Warmup.seed(Warmup.newCode()) ?: 1L, daily = false, challenge = null)
    }

    /** 60 ثانية: أربعة تمارين × 15. بدون جيروسكوب: ثلاثة × 20 في التمرين اليومي. */
    private fun workout(challenge: String?) {
        val drills = Drill.values().filter { it != Drill.GYRO || hasGyro }
        val each = if (challenge == null) 60_000L / drills.size else 15_000L
        val seed = Warmup.seed(challenge ?: Warmup.newCode()) ?: 1L
        open(drills, each, seed, daily = challenge == null, challenge = challenge)
    }

    private fun open(drills: List<Drill>, each: Long, seed: Long, daily: Boolean, challenge: String?) {
        if (arena != null) return
        code = challenge
        val dialog = Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val view = ArenaView(context, drills, each, seed, {
            // خروج من الصالة قبل إنهاء الجولة
            dialog.dismiss()
            Ads.tool(context) {}
        }) { scores, zones, average ->
            // خارج دورة الرسم
            ui.root.post {
                dialog.dismiss()
                result(scores, zones, average, daily, drills.size > 1)
            }
        }
        dialog.setContentView(view)
        dialog.setOnDismissListener { arena = null }
        arena = dialog
        dialog.show()
    }

    private fun result(scores: Map<Drill, Int>, zones: List<Pair<Int, Long>>, average: Int?, daily: Boolean, full: Boolean) {
        val score = scores.values.average().toInt()
        Warmup.addZones(context, zones)
        Warmup.record(context, if (full) score else score / 4, if (daily) score else null)
        Prefs.get(context).edit().putInt("wuLast", score).apply()
        Fx.success(context)
        refresh()

        val lines = mutableListOf<String>()
        scores.forEach { (drill, value) -> lines.add("${context.getString(drill.title)}: $value") }
        if (average != null) lines.add(context.getString(R.string.avg_reaction, average.toString()))
        lines.add(context.getString(R.string.share_rank, Warmup.rankName(context)))
        lines.add("")
        lines.add(Warmup.weakness(context))
        val shared = code
        // مهلة قصيرة حتى لا تقع لمسات الجولة على الإعلان، ثم تظهر النتيجة بعده
        ui.root.postDelayed({
            Ads.tool(context) {
                AlertDialog.Builder(context)
                    .setTitle(context.getString(R.string.result_title, score.toString()))
                    .setMessage(lines.joinToString("\n"))
                    .setPositiveButton(R.string.share_result) { _, _ -> ShareCard.share(context, score, shared) }
                    .setNegativeButton(R.string.ok, null)
                    .show()
            }
        }, 800)
    }

    /** يعرض الرمز الجديد: ابدأ به، أو انسخه وأرسله للصديق. */
    private fun showCode(newCode: String) {
        ui.codeInput.setText(newCode)
        AlertDialog.Builder(context)
            .setTitle(context.getString(R.string.share_code, newCode))
            .setMessage(R.string.challenge_explain)
            .setPositiveButton(R.string.send_code) { _, _ -> send(newCode) }
            .setNegativeButton(R.string.copy_code) { _, _ ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("code", newCode))
            }
            .setNeutralButton(R.string.play_now) { _, _ -> workout(newCode) }
            .show()
    }

    private fun send(newCode: String) {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, context.getString(R.string.challenge_message, newCode))
        try {
            context.startActivity(Intent.createChooser(intent, context.getString(R.string.send_code)))
        } catch (_: ActivityNotFoundException) {
            toast(R.string.share_failed)
        }
    }

    /** مغادرة الصفحة تلغي الجولة دون احتسابها. */
    fun stop() {
        arena?.dismiss()
    }

    private fun toast(text: Int) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}
