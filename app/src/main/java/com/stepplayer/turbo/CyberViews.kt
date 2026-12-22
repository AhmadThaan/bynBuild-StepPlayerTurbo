package com.stepplayer.turbo

import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatTextView

class CyberCard @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    LinearLayout(context, attrs) {
    init {
        val dp = resources.displayMetrics.density
        val padding = intArrayOf(paddingLeft, paddingTop, paddingRight, paddingBottom)
        background = CutDrawable(context, "card")
        setPadding(padding[0], padding[1], padding[2], padding[3])
        elevation = 10 * dp
        if (Build.VERSION.SDK_INT >= 28) {
            outlineAmbientShadowColor = Palette.primary(context)
            outlineSpotShadowColor = Palette.primary(context)
        }
    }
}

/** زر مشطوف مع ارتداد زنبركي وصوت واهتزاز. النوع من android:tag */
class CyberButton @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    AppCompatTextView(context, attrs) {
    init {
        val kind = tag as? String ?: "primary"
        background = CutDrawable(context, kind)
        isClickable = true
        isFocusable = true
        if (kind == "chip") {
            setTextColor(
                ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_selected), intArrayOf()),
                    intArrayOf(0xFF0A0610.toInt(), 0xFF9D93B5.toInt())
                )
            )
        } else {
            setTextColor(if (kind == "primary") 0xFF0A0610.toInt() else 0xFFFFF4F6.toInt())
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isEnabled) springTouch(this, event)
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        Fx.click(context)
        return super.performClick()
    }
}

fun springTouch(view: View, event: MotionEvent) {
    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN ->
            view.animate().scaleX(0.93f).scaleY(0.93f).setDuration(80).setInterpolator(null).start()
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
            view.animate().scaleX(1f).scaleY(1f).setDuration(350)
                .setInterpolator(OvershootInterpolator(4f)).start()
    }
}

/** دخول متتابع للبطاقات. */
fun staggerIn(group: ViewGroup) {
    val offset = 40 * group.resources.displayMetrics.density
    for (i in 0 until group.childCount) {
        val child = group.getChildAt(i)
        child.alpha = 0f
        child.translationY = offset
        child.animate().alpha(1f).translationY(0f).setStartDelay(i * 70L)
            .setDuration(380).setInterpolator(DecelerateInterpolator()).start()
    }
}
