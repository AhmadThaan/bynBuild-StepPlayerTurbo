package com.stepplayer.turbo

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.text.SpannableString
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View
import com.stepplayer.turbo.databinding.PageLabBinding
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

/** أدوات المختبر. الدخول مباشر، والإعلان البيني بعد انتهاء الأداة فقط. */
class LabController(private val context: Context, private val ui: PageLabBinding) : SensorEventListener {

    private val prefs = Prefs.get(context)
    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyro: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val times = mutableListOf<Long>()
    private var streak = 0
    private var lastSound = 0L
    /** true أثناء إعلان ما بعد الأداة حتى تبقى النتيجة ظاهرة بعد إغلاقه. */
    private var keepResults = false

    private val offset = FloatArray(3) { prefs.getFloat("gyroOffset$it", 0f) }
    private val angle = FloatArray(2)
    private var lastStamp = 0L
    private var lastText = 0L
    private val window = mutableListOf<FloatArray>()
    private var windowStart = 0L
    private var calibration: MutableList<FloatArray>? = null
    private var calibrationStart = 0L

    init {
        val tabs = listOf(ui.tabReaction, ui.tabCps, ui.tabMulti)
        val panels = listOf(ui.panelReaction, ui.panelCps, ui.panelMulti)
        fun select(index: Int) {
            stopGames()
            tabs.forEachIndexed { i, tab -> tab.isSelected = i == index }
            panels.forEachIndexed { i, panel -> panel.visibility = if (i == index) View.VISIBLE else View.GONE }
        }
        tabs.forEachIndexed { i, tab -> tab.setOnClickListener { select(i) } }
        setupReaction()
        setupCps()
        setupMulti()
        ui.labSound.isChecked = prefs.getBoolean("labSound", true)
        ui.labSound.setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("labSound", checked).apply() }
        ui.calibrate.setOnClickListener {
            if (gyro == null) return@setOnClickListener
            calibration = mutableListOf()
            calibrationStart = SystemClock.elapsedRealtime()
            ui.gyroDrift.setText(R.string.gyro_calibrating)
        }
        ui.calibrate.isEnabled = gyro != null
        ui.calibrate.alpha = if (gyro != null) 1f else 0.4f
        ui.gyroStatus.text = if (gyro == null) context.getString(R.string.gyro_none)
        else context.getString(R.string.gyro_waiting, gyro.name)
        ui.gyroStatus.setTextColor(if (gyro == null) Palette.RED else Palette.GOLD)
        axes(null)
        select(0)
    }

    /** مهلة قصيرة ليرى المستخدم نتيجته ولا يضغط الإعلان بالخطأ، ثم الإعلان إن بقي في الصفحة. */
    private fun adAfterTool(stillFinished: () -> Boolean = { true }) {
        ui.root.postDelayed({
            if (ui.root.isShown && stillFinished()) {
                keepResults = true
                Ads.tap(context) { keepResults = false }
            }
        }, 1200)
    }

    /** اهتزاز خفيف مع كل لمسة، وصوت نقرة إن كان مفعلاً. */
    private fun feedback() {
        val now = SystemClock.elapsedRealtime()
        if (ui.labSound.isChecked && now - lastSound >= 80) {
            lastSound = now
            Fx.click(context)
        } else {
            Fx.tick(context)
        }
    }

    private fun showStreak(value: Int) {
        streak = value
        ui.streak.text = context.getString(R.string.lab_streak, value.toString())
    }

    private fun setupReaction() {
        showBest()
        showStreak(0)
        ui.startReaction.setOnClickListener {
            times.clear()
            ui.reactionResult.text = ""
            ui.speedBar.progress = 0
            showStreak(0)
            ui.startReaction.visibility = View.GONE
            ui.reactionPad.message = context.getString(R.string.lab_wait)
            ui.reactionPad.next()
        }
        ui.reactionPad.onTouched = { feedback() }
        ui.reactionPad.onEarly = {
            showStreak(0)
            ui.reactionPad.message = context.getString(R.string.lab_early)
            ui.reactionPad.next()
        }
        ui.reactionPad.onMiss = { showStreak(0) }
        ui.reactionPad.onHit = { time ->
            times.add(time)
            val best = prefs.getLong("bestReaction", 0L)
            if (best == 0L || time < best) prefs.edit().putLong("bestReaction", time).apply()
            showBest()
            showStreak(if (time <= 500) streak + 1 else 0)
            val color = if (time <= 350) 0xFF00F0FF.toInt() else if (time <= 500) 0xFFFF8C00.toInt() else 0xFFFF2E63.toInt()
            ui.speedBar.progressTintList = ColorStateList.valueOf(color)
            ui.speedBar.progress = (1000L - time).coerceIn(50L, 1000L).toInt()
            ui.reactionResult.setTextColor(color)
            ui.reactionResult.text = context.getString(R.string.lab_current, time.toString(), times.size.toString())
            if (times.size < ROUNDS) {
                ui.reactionPad.next()
            } else {
                val average = times.average().toInt()
                val rank = context.getString(
                    if (average <= 350) R.string.rank_super else if (average <= 500) R.string.rank_pro else R.string.rank_mid
                )
                ui.reactionPad.message = context.getString(R.string.lab_average, average.toString()) + "\n" + rank
                ui.startReaction.setText(R.string.lab_again)
                ui.startReaction.visibility = View.VISIBLE
                Fx.success(context)
                adAfterTool { times.size == ROUNDS }
            }
        }
    }

    private fun showBest() {
        val best = prefs.getLong("bestReaction", 0L)
        ui.reactionBest.text = context.getString(R.string.lab_best, if (best == 0L) "—" else "$best ms")
    }

    private fun setupCps() {
        fun best() {
            val value = prefs.getFloat("bestCps", 0f)
            ui.cpsBest.text = context.getString(R.string.lab_best, if (value == 0f) "—" else "$value CPS")
        }
        best()
        ui.cpsPad.onTouched = { feedback() }
        ui.cpsPad.idle = context.getString(R.string.cps_start)
        ui.cpsPad.progress = { taps, left ->
            context.getString(R.string.cps_running, taps.toString(), "%.1f".format(Locale.US, left / 1000f))
        }
        ui.cpsPad.onFinish = { taps ->
            val cps = taps / 5f
            if (cps > prefs.getFloat("bestCps", 0f)) prefs.edit().putFloat("bestCps", cps).apply()
            best()
            ui.cpsPad.message = context.getString(R.string.cps_result, "$cps", taps.toString())
            Fx.success(context)
            adAfterTool()
        }
    }

    private fun setupMulti() {
        val features = context.packageManager
        val system = context.getString(
            when {
                features.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN_MULTITOUCH_JAZZHAND) -> R.string.multi_five
                features.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN_MULTITOUCH_DISTINCT) -> R.string.multi_two
                else -> R.string.multi_basic
            }
        )
        fun show(now: Int) {
            val max = maxOf(now, prefs.getInt("maxFingers", 0))
            prefs.edit().putInt("maxFingers", max).apply()
            ui.multiInfo.text = context.getString(R.string.multi_info, now.toString(), max.toString(), system)
        }
        show(0)
        ui.multiPad.message = context.getString(R.string.multi_hint)
        ui.multiPad.onTouched = { feedback() }
        ui.multiPad.onCount = { show(it) }
    }

    private fun stopGames() {
        ui.reactionPad.stop()
        ui.reactionPad.message = context.getString(R.string.lab_press_start)
        ui.startReaction.setText(R.string.lab_start)
        ui.startReaction.visibility = View.VISIBLE
        ui.cpsPad.reset()
        ui.multiPad.reset()
    }

    fun start() {
        lastStamp = 0L
        window.clear()
        gyro?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() {
        sensors.unregisterListener(this)
        calibration = null
        if (!keepResults) stopGames()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSensorChanged(event: SensorEvent) {
        val raw = floatArrayOf(event.values[0], event.values[1], event.values[2])
        val value = FloatArray(3) { raw[it] - offset[it] }
        val now = SystemClock.elapsedRealtime()

        calibration?.let { samples ->
            samples.add(raw)
            if (now - calibrationStart >= 1500) finishCalibration(samples)
        }

        // الزاوية = تكامل السرعة الزاوية مع الزمن
        if (lastStamp != 0L) {
            val seconds = (event.timestamp - lastStamp) / 1e9f
            angle[0] = (angle[0] + value[1] * seconds).coerceIn(-RANGE, RANGE)
            angle[1] = (angle[1] + value[0] * seconds).coerceIn(-RANGE, RANGE)
        }
        lastStamp = event.timestamp
        ui.radar.move(angle[0] / RANGE, angle[1] / RANGE)

        if (now - lastText >= 100) {
            lastText = now
            axes(value)
            ui.gyroStatus.text = context.getString(R.string.gyro_active, event.sensor.name)
            ui.gyroStatus.setTextColor(Palette.OK)
        }
        checkDrift(value, now)
    }

    /** يُقاس الانحراف فقط عندما يكون الهاتف ثابتاً لثانية كاملة. */
    private fun checkDrift(value: FloatArray, now: Long) {
        if (calibration != null) return
        if (window.isEmpty()) windowStart = now
        window.add(value)
        if (now - windowStart < 1000) return
        if (steady(window)) {
            val mean = mean(window)
            val size = sqrt(mean[0] * mean[0] + mean[1] * mean[1] + mean[2] * mean[2])
            ui.gyroDrift.text = if (size > 0.01f) {
                context.getString(R.string.gyro_drift, "%.3f".format(Locale.US, size))
            } else context.getString(R.string.gyro_stable)
        } else {
            ui.gyroDrift.setText(R.string.gyro_moving)
        }
        window.clear()
    }

    private fun finishCalibration(samples: List<FloatArray>) {
        calibration = null
        window.clear()
        if (!steady(samples)) {
            ui.gyroDrift.setText(R.string.gyro_cal_failed)
            return
        }
        val mean = mean(samples)
        val edit = prefs.edit()
        for (i in 0..2) {
            offset[i] = mean[i]
            edit.putFloat("gyroOffset$i", mean[i])
        }
        edit.apply()
        angle.fill(0f)
        ui.gyroDrift.setText(R.string.gyro_calibrated)
        Fx.success(context)
        adAfterTool()
    }

    private fun mean(samples: List<FloatArray>) =
        FloatArray(3) { axis -> samples.sumOf { it[axis].toDouble() }.toFloat() / samples.size }

    private fun steady(samples: List<FloatArray>): Boolean {
        if (samples.size < 5) return false
        val mean = mean(samples)
        return samples.all { s -> (0..2).all { abs(s[it] - mean[it]) < 0.05f } }
    }

    /** عداد رقمي: اسم المحور ثم القراءة بخط كبير ثم الوحدة. */
    private fun axes(value: FloatArray?) {
        listOf(ui.axisX, ui.axisY, ui.axisZ).forEachIndexed { i, view ->
            val number = value?.let { "%+.3f".format(Locale.US, it[i]) } ?: "—"
            val text = SpannableString("${"XYZ"[i]}\n$number\nrad/s")
            text.setSpan(RelativeSizeSpan(1.5f), 2, 2 + number.length, 0)
            text.setSpan(StyleSpan(Typeface.BOLD), 0, 2 + number.length, 0)
            view.text = text
        }
    }

    private companion object {
        const val ROUNDS = 5
        const val RANGE = 0.6f
    }
}
