package com.stepplayer.turbo

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import kotlin.math.min
import kotlin.math.sin

/** الأساس المشترك: الرسم المتحرك ما دامت الشاشة ظاهرة، واللمس على الزر و ✕ فقط. */
abstract class AdView(context: Context) : View(context) {
    protected val dp = resources.displayMetrics.density
    protected val art = AdArt(dp)
    protected val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    protected val cta = RectF()
    protected val close = RectF()
    private var pressed: RectF? = null

    var onOpen: () -> Unit = {}
    var onClose: () -> Unit = {}

    protected open val canClose get() = true

    /** يطلب إطاراً جديداً؛ قوالب الفيديو 60 إطاراً والبقية 30. لا شيء حين تختفي الشاشة. */
    protected fun animateNext(video: Boolean) {
        if (windowVisibility != VISIBLE || !isShown) return
        if (video) postInvalidateOnAnimation() else postInvalidateDelayed(33)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) invalidate()
    }

    protected fun line(
        canvas: Canvas, value: String, x: Float, y: Float, size: Float, color: Int,
        align: Paint.Align, room: Float, bold: Boolean = true, glow: Int = 0
    ) {
        text.textSize = size * dp
        text.color = color
        text.textAlign = align
        text.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        // يصغر الخط قليلاً قبل اللجوء إلى قص النص
        while (text.textSize > 9.5f * dp && text.measureText(value) > room) text.textSize -= 0.5f * dp
        val fitted = TextUtils.ellipsize(value, text, room, TextUtils.TruncateAt.END).toString()
        if (glow != 0) text.setShadowLayer(8 * dp, 0f, 0f, glow)
        canvas.drawText(fitted, x, y, text)
        text.clearShadowLayer()
    }

    /** نص متعدد الأسطر في المنتصف؛ يعيد ارتفاعه. */
    protected fun block(
        canvas: Canvas, value: String, left: Float, top: Float, width: Int, size: Float,
        color: Int, arabic: Boolean, bold: Boolean, glow: Int = 0
    ): Float {
        text.textSize = size * dp
        text.color = color
        text.textAlign = Paint.Align.LEFT
        text.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val layout = StaticLayout.Builder.obtain(value, 0, value.length, text, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(if (arabic) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        canvas.save()
        canvas.translate(left, top)
        if (glow != 0) text.setShadowLayer(14 * dp, 0f, 0f, glow)
        layout.draw(canvas)
        text.clearShadowLayer()
        canvas.restore()
        return layout.height.toFloat()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val target = when {
            canClose && close.contains(event.x, event.y) -> close
            cta.contains(event.x, event.y) -> cta
            else -> null
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> pressed = target
            MotionEvent.ACTION_UP -> {
                if (target != null && target === pressed) {
                    if (target === close) onClose() else onOpen()
                }
                pressed = null
            }
            MotionEvent.ACTION_CANCEL -> pressed = null
        }
        return true
    }
}

/** البانر السفلي الدائم (56dp): الأيقونة في بداية السطر، والزر في نهايته، دون إغلاق. */
class PromoBannerView(context: Context) : AdView(context) {
    private var creative = AdCreative.next(context, "banner")
    private val frame = RectF()

    fun change() {
        creative = AdCreative.next(context, "banner")
        contentDescription = "${creative.label}. ${creative.title}"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val time = SystemClock.uptimeMillis()
        val w = width.toFloat()
        val h = height.toFloat()
        val rtl = creative.arabic
        frame.set(4 * dp, 3 * dp, w - 4 * dp, h - 3 * dp)
        val iconX = if (rtl) w - 34 * dp else 34 * dp
        art.frame(canvas, frame, 9 * dp, creative, time, iconX, h / 2, false)

        if (creative.video) art.energy(canvas, iconX, h / 2, 17 * dp, creative, time)
        art.icon(canvas, creative.icon, iconX, h / 2, 18 * dp, creative, time)

        val buttonWidth = min(120 * dp, w * 0.31f)
        val pulse = if (creative.video) 0f else (sin(time / 260.0).toFloat() + 1f) * dp
        val left = if (rtl) 14 * dp else w - 14 * dp - buttonWidth
        cta.set(left - pulse, 10 * dp - pulse, left + buttonWidth + pulse, h - 10 * dp + pulse)
        art.button(canvas, cta, creative, time)
        line(canvas, creative.button, cta.centerX(), cta.centerY() + 4 * dp, 12.5f, creative.palette.onButton, Paint.Align.CENTER, buttonWidth - 8 * dp)

        val start = if (rtl) w - 60 * dp else 60 * dp
        val room = if (rtl) start - cta.right - 10 * dp else cta.left - start - 10 * dp
        val align = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
        line(canvas, creative.title, start, 21 * dp, 13f, -1, align, room, glow = creative.palette.main)
        line(canvas, creative.subtitle, start, 35 * dp, 10f, 0xFFC9C3D6.toInt(), align, room, false)
        line(canvas, creative.label, start, 48 * dp, 8.5f, creative.palette.main, align, room)
        animateNext(creative.video)
    }
}

/** البطاقة البينية: عداد تنازلي من 5 ثم ✕. */
class PromoCardView(context: Context) : AdView(context) {
    private val waitSeconds = 5
    private val creative = AdCreative.next(context, "card")
    private val card = RectF()
    private val ring = RectF()
    private val begun = SystemClock.uptimeMillis()

    public override val canClose get() = SystemClock.uptimeMillis() - begun >= waitSeconds * 1000L

    init {
        setBackgroundColor(0xD9050308.toInt())
        contentDescription = "${creative.label}. ${creative.title}"
    }

    override fun onDraw(canvas: Canvas) {
        val time = SystemClock.uptimeMillis()
        val cardWidth = min(width * 0.86f, 360 * dp)
        val cardHeight = min(cardWidth * 1.5f, height * 0.86f)
        val cx = width / 2f
        card.set(cx - cardWidth / 2, (height - cardHeight) / 2, cx + cardWidth / 2, (height + cardHeight) / 2)
        val rtl = creative.arabic
        val artY = card.top + cardHeight * 0.27f
        val size = min(cardWidth * 0.22f, cardHeight * 0.14f)
        art.frame(canvas, card, 18 * dp, creative, time, cx, artY, true)
        art.treasures(canvas, cx, artY, size, creative, time)
        if (creative.video) art.energy(canvas, cx, artY, size * 1.25f, creative, time)
        art.icon(canvas, creative.icon, cx, artY, size, creative, time)

        // العداد أو ✕ في بداية البطاقة، ووسم الإعلان في نهايتها
        val cornerX = if (rtl) card.left + 34 * dp else card.right - 34 * dp
        val cornerY = card.top + 34 * dp
        close.set(cornerX - 24 * dp, cornerY - 24 * dp, cornerX + 24 * dp, cornerY + 24 * dp)
        val paint = art.paint
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f * dp
        paint.color = 0x44FFFFFF
        canvas.drawCircle(cornerX, cornerY, 16 * dp, paint)
        val left = waitSeconds * 1000L - (time - begun)
        if (left > 0) {
            paint.color = creative.palette.main
            ring.set(cornerX - 16 * dp, cornerY - 16 * dp, cornerX + 16 * dp, cornerY + 16 * dp)
            canvas.drawArc(ring, -90f, 360f * left / (waitSeconds * 1000f), false, paint)
            line(canvas, ((left + 999) / 1000).toString(), cornerX, cornerY + 5 * dp, 15f, -1, Paint.Align.CENTER, 30 * dp)
        } else {
            line(canvas, "✕", cornerX, cornerY + 6 * dp, 17f, -1, Paint.Align.CENTER, 30 * dp)
        }
        val labelX = if (rtl) card.right - 24 * dp else card.left + 24 * dp
        text.textSize = 11 * dp
        text.typeface = Typeface.DEFAULT_BOLD
        val labelWidth = min(text.measureText(creative.label), cardWidth * 0.5f)
        val labelLeft = if (rtl) labelX - labelWidth else labelX
        ring.set(labelLeft - 10 * dp, cornerY - 11 * dp, labelLeft + labelWidth + 10 * dp, cornerY + 11 * dp)
        art.pill(canvas, ring, creative.palette.main)
        line(canvas, creative.label, labelX, cornerY + 4 * dp, 11f, creative.palette.main, if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT, cardWidth * 0.5f)

        val textLeft = card.left + 22 * dp
        val textWidth = (cardWidth - 44 * dp).toInt()
        var y = card.top + cardHeight * 0.47f
        y += block(canvas, creative.title, textLeft, y, textWidth, 25f, -1, rtl, true, creative.palette.main) + 8 * dp
        block(canvas, creative.subtitle, textLeft, y, textWidth, 13.5f, 0xFFC9C3D6.toInt(), rtl, false)

        val pulse = if (creative.video) 0f else (sin(time / 260.0).toFloat() + 1f) * 1.5f * dp
        val buttonTop = card.bottom - 100 * dp
        cta.set(card.left + 24 * dp - pulse, buttonTop - pulse, card.right - 24 * dp + pulse, buttonTop + 58 * dp + pulse)
        art.button(canvas, cta, creative, time)
        line(canvas, creative.button, cx, cta.centerY() + 6 * dp, 19f, creative.palette.onButton, Paint.Align.CENTER, cta.width() - 80 * dp)
        art.chevrons(canvas, if (rtl) cta.left + 30 * dp else cta.right - 30 * dp, cta.centerY(), rtl, creative.palette.onButton, time)
        line(canvas, creative.hint, cx, card.bottom - 17 * dp, 10.5f, 0xFF9B93AD.toInt(), Paint.Align.CENTER, cardWidth - 30 * dp, false)
        // العداد يحتاج تحديثاً مستمراً
        animateNext(creative.video)
    }
}
