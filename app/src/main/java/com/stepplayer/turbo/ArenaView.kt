package com.stepplayer.turbo

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** ساحة التمرين بملء الشاشة. كل عشوائية تأتي من البذرة، فيتكرر التحدي نفسه لمن يملك الرمز. */
@SuppressLint("ViewConstructor")
class ArenaView(
    context: Context,
    private val drills: List<Drill>,
    private val duration: Long,
    private val seed: Long,
    private val onClose: () -> Unit,
    private val onDone: (Map<Drill, Int>, List<Pair<Int, Long>>, Int?) -> Unit
) : View(context), SensorEventListener {

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val prefs = Prefs.get(context)
    private val sound = prefs.getBoolean("labSound", true)

    private var index = 0
    private var random = java.util.Random(seed)
    private var phaseStart = 0L
    private var playing = false
    private var finished = false
    private var lastFrame = 0L
    private val scores = linkedMapOf<Drill, Int>()
    private val zones = mutableListOf<Pair<Int, Long>>()
    private val reactions = mutableListOf<Long>()
    private val ripples = mutableListOf<Triple<Float, Float, Long>>()

    // Flick
    private var targetX = 0f
    private var targetY = 0f
    private var shownAt = 0L
    private var nextAt = 0L
    private var hits = 0
    private var misses = 0

    // التتبع والارتداد والجيروسكوب
    private var inside = 0L
    private var total = 0L
    private val path = FloatArray(6)
    private var fingerX = -1f
    private var fingerY = -1f
    private var recoil = 0f
    private var recoilSpeed = 0f
    private var burst = -1L
    private var cursorX = 0f
    private var cursorY = 0f
    private var lastStamp = 0L
    private var dwell = 0L
    private var captures = 0

    private val drill get() = drills[index]
    private val headerHeight get() = 110 * dp

    init {
        keepScreenOn = true
        prepare()
    }

    private fun prepare() {
        random = java.util.Random(seed * 31 + drill.ordinal)
        phaseStart = SystemClock.elapsedRealtime()
        playing = false
        shownAt = 0L
        nextAt = 0L
        hits = 0
        misses = 0
        inside = 0L
        total = 0L
        for (i in path.indices) path[i] = random.nextFloat()
        fingerX = -1f
        recoil = 0f
        burst = -1L
        dwell = 0L
        captures = 0
        lastStamp = 0L
        cursorX = width / 2f
        cursorY = height / 2f
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        phaseStart = SystemClock.elapsedRealtime()
        if (Drill.GYRO in drills) {
            sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
                ?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        }
    }

    override fun onDetachedFromWindow() {
        sensors.unregisterListener(this)
        super.onDetachedFromWindow()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSensorChanged(event: SensorEvent) {
        val last = lastStamp
        lastStamp = event.timestamp
        if (!playing || drill != Drill.GYRO || last == 0L) return
        val seconds = (event.timestamp - last) / 1e9f
        val gain = width * 1.3f
        cursorX = (cursorX + (event.values[1] - prefs.getFloat("gyroOffset1", 0f)) * seconds * gain).coerceIn(0f, width.toFloat())
        cursorY = (cursorY + (event.values[0] - prefs.getFloat("gyroOffset0", 0f)) * seconds * gain).coerceIn(headerHeight, height.toFloat())
    }

    private fun feedback(x: Float, y: Float) {
        ripples.add(Triple(x, y, SystemClock.elapsedRealtime()))
        if (sound) Fx.click(context) else Fx.tick(context)
    }

    private fun placeTarget() {
        val edge = 48 * dp
        targetX = edge + random.nextFloat() * (width - 2 * edge)
        targetY = headerHeight + edge + random.nextFloat() * (height - headerHeight - 2 * edge)
    }

    /** يصغر الهدف مع كل إصابة. */
    private fun flickRadius() = maxOf(18 * dp, 40 * dp - hits * 1.4f * dp)

    private fun zone(x: Float, y: Float): Int {
        val column = (x / width * 3).toInt().coerceIn(0, 2)
        val row = ((y - headerHeight) / (height - headerHeight) * 3).toInt().coerceIn(0, 2)
        return row * 3 + column
    }

    private fun update(now: Long, delta: Long) {
        if (!playing) {
            if (now - phaseStart < INTRO) return
            playing = true
            phaseStart = now
            cursorX = width / 2f
            cursorY = (height + headerHeight) / 2f
            if (drill == Drill.GYRO) placeTarget()
            return
        }
        if (now - phaseStart >= duration) {
            finishDrill()
            return
        }
        val seconds = (now - phaseStart) / 1000f
        when (drill) {
            Drill.FLICK -> {
                if (shownAt == 0L && now >= nextAt) {
                    placeTarget()
                    shownAt = now
                } else if (shownAt != 0L && now - shownAt > LIFE) {
                    misses++
                    zones.add(zone(targetX, targetY) to LIFE)
                    shownAt = 0L
                    nextAt = now + 300
                }
            }
            Drill.TRACK -> {
                val speed = 0.9f + seconds / 20f
                val w = width / 2f - 50 * dp
                val h = (height - headerHeight) / 2f - 60 * dp
                targetX = width / 2f + w * sin(seconds * speed * (0.8f + path[0]) + path[1] * 6.28f)
                targetY = (height + headerHeight) / 2f + h * sin(seconds * speed * (0.6f + path[2]) + path[3] * 6.28f)
                total += delta
                if (fingerX >= 0 && hypot(fingerX - targetX, fingerY - targetY) <= 44 * dp) inside += delta
            }
            Drill.RECOIL -> {
                targetX = width / 2f
                targetY = height * 0.45f
                // رشقة 2.5 ثانية ثم استراحة يعود فيها المؤشر
                val cycle = (now - phaseStart) % (SPRAY + REST)
                val number = (now - phaseStart) / (SPRAY + REST)
                if (number != burst) {
                    burst = number
                    recoil = 0f
                    recoilSpeed = (110 + random.nextInt(70)) * dp
                }
                if (cycle < SPRAY) {
                    recoil = (recoil - recoilSpeed * delta / 1000f).coerceAtLeast(headerHeight - targetY)
                    total += delta
                    if (fingerX >= 0 && kotlin.math.abs(recoil) <= 34 * dp) inside += delta
                } else {
                    recoil = 0f
                }
            }
            Drill.GYRO -> {
                if (hypot(cursorX - targetX, cursorY - targetY) <= 34 * dp) {
                    dwell += delta
                    if (dwell >= 350) {
                        dwell = 0
                        captures++
                        feedback(targetX, targetY)
                        placeTarget()
                    }
                } else {
                    dwell = 0
                }
            }
        }
    }

    private fun finishDrill() {
        scores[drill] = when (drill) {
            Drill.FLICK -> {
                if (hits == 0) 0 else {
                    val accuracy = hits.toFloat() / (hits + misses)
                    val average = reactions.average().toFloat()
                    val speed = ((900 - average) / 600).coerceIn(0f, 1f)
                    (1000 * accuracy * (0.4f + 0.6f * speed)).toInt()
                }
            }
            Drill.TRACK, Drill.RECOIL -> if (total == 0L) 0 else (inside * 1000 / total).toInt()
            Drill.GYRO -> min(1000, (captures * 1000 * 2000L / duration).toInt())
        }
        if (index < drills.lastIndex) {
            index++
            prepare()
        } else {
            finished = true
            onDone(scores, zones, if (reactions.isEmpty()) null else reactions.average().toInt())
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val down = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN
        if (action == MotionEvent.ACTION_DOWN && event.x < 64 * dp && event.y < 80 * dp) {
            onClose()
            return true
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            fingerX = -1f
            return true
        }
        val oldY = fingerY
        val dragging = fingerX >= 0 && action == MotionEvent.ACTION_MOVE
        fingerX = event.x
        fingerY = event.y
        if (playing && drill == Drill.RECOIL && dragging) recoil += fingerY - oldY
        if (down) {
            val x = event.getX(event.actionIndex)
            val y = event.getY(event.actionIndex)
            feedback(x, y)
            if (playing && drill == Drill.FLICK && shownAt != 0L) {
                val now = SystemClock.elapsedRealtime()
                if (hypot(x - targetX, y - targetY) <= flickRadius() * 1.25f) {
                    val time = now - shownAt
                    reactions.add(time)
                    zones.add(zone(targetX, targetY) to time)
                    hits++
                    shownAt = 0L
                    nextAt = now + 250 + random.nextInt(350)
                } else {
                    misses++
                    zones.add(zone(targetX, targetY) to LIFE)
                }
            }
        }
        return true
    }

    private fun circle(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color and 0x00FFFFFF or (60 shl 24)
        canvas.drawCircle(x, y, radius * 1.4f, paint)
        paint.color = color
        canvas.drawCircle(x, y, radius, paint)
        paint.color = 0xFF0D0A16.toInt()
        canvas.drawCircle(x, y, radius * 0.65f, paint)
        paint.color = color
        canvas.drawCircle(x, y, radius * 0.28f, paint)
    }

    private fun aim(canvas: Canvas, x: Float, y: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f * dp
        paint.color = CYAN
        canvas.drawCircle(x, y, 12 * dp, paint)
        canvas.drawLine(x - 22 * dp, y, x + 22 * dp, y, paint)
        canvas.drawLine(x, y - 22 * dp, x, y + 22 * dp, paint)
    }

    private fun text(canvas: Canvas, value: String, y: Float, size: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = size * resources.displayMetrics.scaledDensity
        paint.color = color
        value.split("\n").forEachIndexed { i, line ->
            canvas.drawText(line, width / 2f, y + i * size * 1.6f * dp, paint)
        }
    }

    private fun arena(canvas: Canvas) {
        canvas.drawColor(0xFF0D0A16.toInt())
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp
        paint.color = 0x2200F0FF
        var x = 0f
        while (x < width) {
            canvas.drawLine(x, 0f, x, height.toFloat(), paint)
            x += 28 * dp
        }
        var y = 0f
        while (y < height) {
            canvas.drawLine(0f, y, width.toFloat(), y, paint)
            y += 28 * dp
        }
        paint.color = 0x33FF2E63
        for (i in 1..4) canvas.drawCircle(width / 2f, (height + headerHeight) / 2f, width * i / 8f, paint)
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.elapsedRealtime()
        val delta = if (lastFrame == 0L) 0L else min(now - lastFrame, 50L)
        lastFrame = now
        if (!finished) update(now, delta)
        arena(canvas)
        if (finished) return

        if (playing) {
            when (drill) {
                Drill.FLICK -> if (shownAt != 0L) circle(canvas, targetX, targetY, flickRadius(), PINK)
                Drill.TRACK -> {
                    val on = fingerX >= 0 && hypot(fingerX - targetX, fingerY - targetY) <= 44 * dp
                    circle(canvas, targetX, targetY, 36 * dp, if (on) CYAN else PINK)
                }
                Drill.RECOIL -> {
                    circle(canvas, targetX, targetY, 34 * dp, if (kotlin.math.abs(recoil) <= 34 * dp) ORANGE else PINK)
                    aim(canvas, targetX, targetY + recoil)
                }
                Drill.GYRO -> {
                    circle(canvas, targetX, targetY, 34 * dp, ORANGE)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 4 * dp
                    paint.color = CYAN
                    canvas.drawArc(
                        targetX - 42 * dp, targetY - 42 * dp, targetX + 42 * dp, targetY + 42 * dp,
                        -90f, 360f * dwell / 350, false, paint
                    )
                    aim(canvas, cursorX, cursorY)
                }
            }
        } else {
            val left = ((INTRO - (now - phaseStart)) / 1000 + 1).coerceIn(1, 3)
            text(canvas, context.getString(drill.title), height * 0.38f, 24f, ORANGE)
            text(canvas, context.getString(drill.hint), height * 0.45f, 14f, 0xFFFFF4F6.toInt())
            text(canvas, "$left", height * 0.6f, 56f, CYAN)
        }

        ripples.removeAll { now - it.third > 400 }
        for ((x, y, start) in ripples) {
            val t = (now - start) / 400f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3 * dp
            paint.color = CYAN and 0x00FFFFFF or (((1 - t) * 255).toInt() shl 24)
            canvas.drawCircle(x, y, 10 * dp + 50 * dp * t, paint)
        }

        val remaining = if (playing) (duration - (now - phaseStart) + 999) / 1000 else duration / 1000
        text(canvas, "${context.getString(drill.title)}  ${index + 1}/${drills.size}", 48 * dp, 14f, 0xFFFFF4F6.toInt())
        text(canvas, "$remaining", 84 * dp, 26f, CYAN)
        paint.textSize = 22 * resources.displayMetrics.scaledDensity
        paint.textAlign = Paint.Align.LEFT
        paint.color = PINK
        canvas.drawText("✕", 20 * dp, 56 * dp, paint)
        postInvalidateOnAnimation()
    }

    private companion object {
        const val PINK = 0xFFFF2E63.toInt()
        const val ORANGE = 0xFFFF8C00.toInt()
        const val CYAN = 0xFF00F0FF.toInt()
        const val INTRO = 3000L
        const val LIFE = 1500L
        const val SPRAY = 2500L
        const val REST = 900L
    }
}
