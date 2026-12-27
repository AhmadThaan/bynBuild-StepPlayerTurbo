package com.stepplayer.turbo

import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.SeekBar
import android.widget.Toast
import com.stepplayer.turbo.databinding.ItemSensRowBinding
import com.stepplayer.turbo.databinding.ViewSensitivityBinding
import java.util.Locale

class SensitivityController(
    private val context: Context,
    private val ui: ViewSensitivityBinding,
    private val onAction: () -> Unit
) {
    private val data = SensitivityData(context)
    private var isPubg = true
    private var phone = data.phones.first()
    private var hz = phone.nativeHz
    private var category = 0
    private val overrides = mutableMapOf<String, Int>()
    private val shownValues = mutableMapOf<String, Int>()
    private var speech: TextToSpeech? = null
    private var speechReady = false

    private val catChips = listOf(ui.cat0, ui.cat1, ui.cat2, ui.cat3)
    private val hzChips = mapOf(60 to ui.hz60, 90 to ui.hz90, 120 to ui.hz120, 144 to ui.hz144)

    init {
        ui.phoneSpinner.background = CutDrawable(context, "outline")
        ui.chipPubg.setOnClickListener { Ads.tap(context) { isPubg = true; render(); say(context.getString(R.string.say_pubg)) } }
        ui.chipFf.setOnClickListener { Ads.tap(context) { isPubg = false; render(); say(context.getString(R.string.say_ff)) } }
        hzChips.forEach { (value, chip) ->
            chip.setOnClickListener { Ads.tap(context) { hz = value; render(); say(context.getString(R.string.say_hz, value.toString())) } }
        }
        catChips.forEachIndexed { i, chip ->
            chip.text = data.categories[i].label
            chip.setOnClickListener { Ads.tap(context) { category = i; render(); say(data.categories[i].label) } }
        }

        ui.phoneSpinner.adapter = ArrayAdapter(
            context, android.R.layout.simple_spinner_dropdown_item,
            data.phones.map { if (it.id == "other") context.getString(R.string.other_phone) else "${it.name} (${it.nativeHz}Hz)" }
        )
        ui.phoneSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val selected = data.phones[position]
                if (selected.id == phone.id) return
                phone = selected
                hz = selected.nativeHz
                overrides.clear()
                render()
                say(selected.name)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        ui.customPhone.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = refreshPreview()
        })

        ui.btnDetect.setOnClickListener { Ads.tap(context) { detectHz() } }
        ui.btnReset.setOnClickListener {
            Ads.tap(context) {
                val prefix = if (isPubg) "pubg-" else "ff-"
                overrides.keys.removeAll { it.startsWith(prefix) }
                render()
                onAction()
            }
        }
        ui.btnCopy.setOnClickListener {
            val activity = context as? MainActivity ?: return@setOnClickListener
            Ads.withReward(activity) { copy() }
        }
        ui.btnPreview.setOnClickListener {
            Ads.tap(context) {
                ui.preview.visibility = if (ui.preview.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                refreshPreview()
            }
        }
        ui.tts.setOnCheckedChangeListener { _, checked ->
            if (checked && speech == null) {
                speech = TextToSpeech(context) { status ->
                    speechReady = status == TextToSpeech.SUCCESS &&
                        (speech?.setLanguage(Locale(Lang.code(context))) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= 0
                    if (speechReady) say(context.getString(R.string.tts_on))
                    else toast(context.getString(R.string.tts_missing))
                }
            } else if (!checked) {
                speech?.stop()
            }
        }
        render()
    }

    fun release() {
        speech?.shutdown()
        speech = null
    }

    private fun say(text: String) {
        if (ui.tts.isChecked && speechReady) speech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "stp")
    }

    private fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    /** أعلى معدل تحديث تدعمه الشاشة فعلياً حسب النظام. */
    private fun detectHz() {
        val rate = SystemStats.maxRefreshRate(context)
        hz = SensitivityCalculator.snapHz(rate)
        render()
        toast(context.getString(R.string.hz_detected, Math.round(rate).toString(), hz.toString()))
        onAction()
    }

    private fun factor() = data.multipliers.getValue(hz).factor

    private fun pubgValue(cat: SensitivityData.Category, scope: SensitivityData.Scope): Int =
        overrides["pubg-${cat.key}-${scope.key}"] ?: SensitivityCalculator.compute(
            phone.pubg.getJSONObject(cat.key).getInt(scope.key), factor(), 1, cat.max
        )

    private fun ffValue(scope: SensitivityData.Scope): Int =
        overrides["ff-${scope.key}"] ?: SensitivityCalculator.compute(
            phone.freeFire.getInt(scope.key), factor(), 0, scope.max
        )

    private fun render() {
        val multiplier = data.multipliers.getValue(hz)
        ui.chipPubg.isSelected = isPubg
        ui.chipFf.isSelected = !isPubg
        hzChips.forEach { (value, chip) -> chip.isSelected = value == hz }
        catChips.forEachIndexed { i, chip -> chip.isSelected = i == category }
        ui.customPhone.visibility = if (phone.id == "other") View.VISIBLE else View.GONE
        ui.phoneMeta.text = context.getString(R.string.default_hz, phone.brand, phone.screenSpec, phone.nativeHz.toString())
        ui.formula.text = context.getString(
            R.string.factor_line, "%.2f".format(Locale.US, multiplier.factor), multiplier.label, multiplier.note
        )

        val cat = data.categories[category]
        ui.categoryBar.visibility = if (isPubg) View.VISIBLE else View.GONE
        ui.catDesc.text = if (isPubg) cat.desc
        else context.getString(R.string.ff_desc)

        ui.rows.removeAllViews()
        if (isPubg) {
            data.pubgScopes.forEach { scope ->
                addRow(
                    "pubg-${cat.key}-${scope.key}", scope,
                    phone.pubg.getJSONObject(cat.key).getInt(scope.key), pubgValue(cat, scope), "%", 1, cat.max
                )
            }
        } else {
            data.ffScopes.forEach { scope ->
                addRow(
                    "ff-${scope.key}", scope,
                    phone.freeFire.getInt(scope.key), ffValue(scope), "", 0, scope.max
                )
            }
        }
        refreshPreview()
    }

    private fun addRow(
        key: String, scope: SensitivityData.Scope, base: Int, value: Int,
        suffix: String, min: Int, max: Int
    ) {
        val row = ItemSensRowBinding.inflate(LayoutInflater.from(context), ui.rows, true)
        row.name.text = scope.label
        fun meta() {
            val edited = if (key in overrides) context.getString(R.string.edited) else ""
            row.meta.text = context.getString(R.string.base_meta, scope.hint, "$base$suffix", edited)
        }
        meta()

        // عداد متحرك من القيمة السابقة إلى الجديدة
        val from = shownValues[key] ?: min
        shownValues[key] = value
        ValueAnimator.ofInt(from, value).apply {
            duration = 450
            addUpdateListener { row.value.text = "${it.animatedValue}$suffix" }
            start()
        }.also { animator -> row.value.tag = animator }

        row.seek.min = min
        row.seek.max = max
        row.seek.progress = value

        fun apply(next: Int) {
            (row.value.tag as? ValueAnimator)?.cancel()
            val clamped = next.coerceIn(min, max)
            overrides[key] = clamped
            shownValues[key] = clamped
            row.value.text = "$clamped$suffix"
            if (row.seek.progress != clamped) row.seek.progress = clamped
            meta()
            refreshPreview()
        }
        row.minus.setOnClickListener { apply((overrides[key] ?: value) - 1) }
        row.plus.setOnClickListener { apply((overrides[key] ?: value) + 1) }
        row.seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) apply(progress)
            }

            override fun onStartTrackingTouch(bar: SeekBar) = Unit
            override fun onStopTrackingTouch(bar: SeekBar) = say("${scope.label} ${bar.progress}")
        })
    }

    private fun buildText(): String {
        val name = if (phone.id == "other") {
            ui.customPhone.text.toString().trim().ifEmpty { context.getString(R.string.custom_phone) }
        } else phone.name
        val game = if (isPubg) "PUBG Mobile" else "Free Fire"
        val lines = mutableListOf(
            context.getString(R.string.copy_header, game),
            context.getString(R.string.copy_device, name, hz.toString(), "%.2f".format(Locale.US, factor())),
            "─".repeat(20)
        )
        if (isPubg) {
            data.categories.forEach { cat ->
                lines += "▸ ${cat.label}:"
                data.pubgScopes.forEach { lines += "  • ${it.label}: ${pubgValue(cat, it)}%" }
                lines += ""
            }
        } else {
            lines += context.getString(R.string.copy_ff)
            data.ffScopes.forEach { lines += "  • ${it.label}: ${ffValue(it)}" }
            lines += ""
        }
        lines += context.getString(R.string.copy_warning)
        return lines.joinToString("\n")
    }

    private fun refreshPreview() {
        if (ui.preview.visibility == View.VISIBLE) ui.preview.text = buildText()
    }

    private fun copy() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("sensitivity", buildText()))
        toast(context.getString(R.string.copied))
        say(context.getString(R.string.copied))
        onAction()
    }
}
