package com.stepplayer.turbo

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

/**
 * إعدادات المؤشر (اللون والشكل والحجم والموقع). تُستخدم نفسها في التطبيق وفي اللوحة العائمة،
 * وتحفظ كل تغيير فوراً فيتحدث المؤشر على الشاشة لحظياً.
 */
class CrossControls @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    LinearLayout(context, attrs) {

    /** يغلف اختيار اللون والشكل. التطبيق يمرره للإعلان البيني، واللوحة العائمة تنفذ مباشرة. */
    var tap: (() -> Unit) -> Unit = { it() }

    private val dp = resources.displayMetrics.density
    private val repeater = Handler(Looper.getMainLooper())
    private val swatches = mutableListOf<Pair<Int, View>>()
    private val shapes = mutableListOf<Pair<FrameLayout, CrosshairView>>()
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key.startsWith("cross") || key == "moveStep") refresh()
    }

    private lateinit var positionBlock: View
    private lateinit var positionText: TextView
    private lateinit var stepText: TextView

    /** اللوحة العائمة تثبّت أزرار الموقع خارج منطقة التمرير حتى لا تختفي. */
    fun detachPosition(): View {
        removeView(positionBlock)
        return positionBlock
    }

    /** دوائر أصغر لتظهر الألوان السبعة في صف واحد داخل اللوحة العائمة (220dp). */
    fun compactColors() {
        swatches.forEach { (_, swatch) ->
            swatch.layoutParams = LayoutParams(px(22), px(22)).apply { setMargins(px(2), px(5), px(2), px(5)) }
        }
    }

    init {
        orientation = VERTICAL
        View.inflate(context, R.layout.view_cross, this)
        positionBlock = findViewById(R.id.positionBlock)
        positionText = findViewById(R.id.positionText)
        stepText = findViewById(R.id.step)
        buildColors()
        buildShapes()

        val size = findViewById<SeekBar>(R.id.size)
        size.min = 12
        size.max = 80
        size.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) Prefs.setCrossSize(context, progress)
            }

            override fun onStartTrackingTouch(bar: SeekBar) = Unit
            override fun onStopTrackingTouch(bar: SeekBar) = Unit
        })

        holdToMove(R.id.left, -1, 0)
        holdToMove(R.id.right, 1, 0)
        holdToMove(R.id.up, 0, -1)
        holdToMove(R.id.down, 0, 1)
        findViewById<View>(R.id.step).setOnClickListener {
            Prefs.setMoveStep(context, if (Prefs.moveStep(context) == 1) 2 else 1)
        }
        findViewById<View>(R.id.center).setOnClickListener { Prefs.setCrossOffset(context, 0, 0) }
        refresh()
    }

    private fun px(value: Int) = (value * dp).toInt()

    private fun buildColors() {
        val row = findViewById<LinearLayout>(R.id.colors)
        listOf(
            Palette.RED to R.string.color_red,
            Palette.OK to R.string.color_green,
            Palette.CYAN to R.string.color_cyan,
            0xFFFFFF00.toInt() to R.string.color_yellow,
            0xFFFF00FF.toInt() to R.string.color_pink,
            0xFFFF6D00.toInt() to R.string.color_orange,
            0xFFFFFFFF.toInt() to R.string.color_white
        ).forEach { (color, name) ->
            val swatch = View(context)
            swatch.contentDescription = context.getString(name)
            swatch.setOnClickListener { tap { Prefs.setCrossColor(context, color) } }
            row.addView(swatch, LayoutParams(px(34), px(34)).apply { setMargins(px(3), px(4), px(3), px(4)) })
            swatches.add(color to swatch)
        }
    }

    private fun buildShapes() {
        val row = findViewById<LinearLayout>(R.id.shapes)
        listOf(
            R.string.shape_cross_dot, R.string.shape_dot, R.string.shape_cross,
            R.string.shape_circle, R.string.shape_chevron
        ).forEachIndexed { index, name ->
            val holder = FrameLayout(context)
            holder.contentDescription = context.getString(name)
            val preview = CrosshairView(context)
            preview.shape = index
            holder.addView(preview, FrameLayout.LayoutParams(px(28), px(28), Gravity.CENTER))
            holder.setOnClickListener { tap { Prefs.setCrossShape(context, index) } }
            row.addView(holder, LayoutParams(0, px(42), 1f).apply { setMargins(px(2), px(4), px(2), px(4)) })
            shapes.add(holder to preview)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun holdToMove(id: Int, x: Int, y: Int) {
        val button = findViewById<View>(id)
        val move = {
            val step = Prefs.moveStep(context)
            Prefs.setCrossOffset(context, Prefs.crossX(context) + x * step, Prefs.crossY(context) + y * step)
        }
        val repeat = object : Runnable {
            override fun run() {
                move()
                repeater.postDelayed(this, 50)
            }
        }
        button.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    // منع التمرير من قطع الضغط المطوّل
                    view.parent.requestDisallowInterceptTouchEvent(true)
                    view.isPressed = true
                    move()
                    repeater.postDelayed(repeat, 400)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    repeater.removeCallbacks(repeat)
                }
            }
            true
        }
        // لقارئ الشاشة
        button.setOnClickListener { move() }
    }

    private fun refresh() {
        val color = Prefs.crossColor(context)
        swatches.forEach { (value, swatch) ->
            swatch.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(value)
                setStroke(px(if (value == color) 3 else 1), if (value == color) 0xFFFF9A00.toInt() else 0xFF000000.toInt())
            }
            swatch.isSelected = value == color
            swatch.scaleX = if (value == color) 1.12f else 1f
            swatch.scaleY = swatch.scaleX
        }
        val selected = Prefs.crossShape(context)
        shapes.forEachIndexed { index, (holder, preview) ->
            holder.background = GradientDrawable().apply {
                cornerRadius = 8 * dp
                setColor(if (index == selected) 0x33FF9A00 else 0x22FFFFFF)
                if (index == selected) setStroke(px(2), 0xFFFF9A00.toInt())
            }
            holder.isSelected = index == selected
            preview.color = color
            preview.invalidate()
        }
        findViewById<SeekBar>(R.id.size).progress = Prefs.crossSize(context)
        findViewById<TextView>(R.id.sizeText).text =
            context.getString(R.string.size, Prefs.crossSize(context).toString())
        positionText.text = context.getString(
            R.string.cross_position, Prefs.crossX(context).toString(), Prefs.crossY(context).toString()
        )
        stepText.text = "${Prefs.moveStep(context)}px"
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Prefs.get(context).registerOnSharedPreferenceChangeListener(listener)
        refresh()
    }

    override fun onDetachedFromWindow() {
        repeater.removeCallbacksAndMessages(null)
        Prefs.get(context).unregisterOnSharedPreferenceChangeListener(listener)
        super.onDetachedFromWindow()
    }
}
