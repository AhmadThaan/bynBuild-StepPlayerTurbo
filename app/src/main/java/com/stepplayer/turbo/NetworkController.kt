package com.stepplayer.turbo

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import com.stepplayer.turbo.databinding.PageNetworkBinding
import java.io.IOException
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

class NetworkController(
    private val context: Context,
    private val ui: PageNetworkBinding,
    private val onAction: () -> Unit
) {
    private data class Server(val name: String, val host: String, val port: Int)

    private val servers = listOf(
        Server("PUBG Mobile (الموقع الرسمي)", "www.pubgmobile.com", 443),
        Server("Free Fire (Garena)", "ff.garena.com", 443),
        Server("Cloudflare 1.1.1.1", "1.1.1.1", 443),
        Server("Google DNS 8.8.8.8", "8.8.8.8", 53),
        Server("عنوان مخصص", "", 443)
    )

    private val main = Handler(Looper.getMainLooper())
    private val pingExecutor = Executors.newSingleThreadExecutor()
    private val speedExecutor = Executors.newSingleThreadExecutor()
    private val samples = mutableListOf<Long>()
    private var attempts = 0
    private var failures = 0
    private var running = false
    private var session = 0

    init {
        ui.server.adapter = ArrayAdapter(
            context, android.R.layout.simple_spinner_dropdown_item, servers.map { it.name }
        )
        ui.server.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                ui.customHost.visibility = if (servers[position].host.isEmpty()) View.VISIBLE else View.GONE
                stopPing()
                reset()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        ui.pingButton.setOnClickListener {
            onAction()
            if (running) stopPing() else startPing()
        }
        ui.speedButton.setOnClickListener { onAction(); testSpeed() }
        stopPing()
        reset()
    }

    private fun target(): Pair<String, Int>? {
        val server = servers[ui.server.selectedItemPosition.coerceAtLeast(0)]
        if (server.host.isNotEmpty()) return server.host to server.port
        val text = ui.customHost.text.toString().trim()
        if (text.isEmpty()) return null
        val parts = text.split(":")
        val port = parts.getOrNull(1)?.toIntOrNull() ?: 443
        return if (port in 1..65535) parts[0] to port else null
    }

    private fun reset() {
        samples.clear()
        attempts = 0
        failures = 0
        ui.pingGauge.update(0f, "—", "ms", context.getColor(R.color.neon_blue))
        ui.quality.text = ""
        ui.pingStats.text = ""
    }

    private fun startPing() {
        val (host, port) = target() ?: run {
            ui.quality.text = "أدخل عنواناً صحيحاً"
            return
        }
        reset()
        running = true
        session++
        ui.pingButton.text = "إيقاف القياس"
        measure(host, port, session)
    }

    fun stopPing() {
        running = false
        session++
        main.removeCallbacksAndMessages(PING_TOKEN)
        ui.pingButton.text = "بدء قياس البنق"
    }

    private fun measure(host: String, port: Int, id: Int) {
        pingExecutor.execute {
            val result = NetworkTester.ping(host, port)
            main.post {
                if (id != session) return@post
                show(result)
                main.postAtTime(
                    { if (id == session) measure(host, port, id) },
                    PING_TOKEN, android.os.SystemClock.uptimeMillis() + 1000
                )
            }
        }
    }

    private fun show(result: Long?) {
        attempts++
        if (result == null) {
            failures++
            ui.pingGauge.update(0f, "—", "ms", context.getColor(R.color.danger))
            ui.quality.text = "فشل الاتصال"
            ui.quality.setTextColor(context.getColor(R.color.danger))
        } else {
            samples.add(result)
            if (samples.size > 30) samples.removeAt(0)
            val (label, colorRes) = when {
                result <= 60 -> "ممتاز" to R.color.neon_green
                result <= 120 -> "متوسط" to R.color.warning
                else -> "ضعيف" to R.color.danger
            }
            val color = context.getColor(colorRes)
            ui.pingGauge.update(result / 300f, "$result", "ms", color)
            ui.quality.text = label
            ui.quality.setTextColor(color)
        }
        val loss = failures * 100 / attempts
        ui.pingStats.text = if (samples.isEmpty()) "الفشل $loss%" else {
            val jitter = if (samples.size < 2) 0.0 else
                samples.zipWithNext { a, b -> abs(a - b).toDouble() }.average()
            "الأدنى ${samples.minOrNull()} · المتوسط ${samples.average().toInt()} · " +
                "التذبذب ${jitter.toInt()} ms · الفشل $loss%"
        }
    }

    private fun testSpeed() {
        if (!ui.speedButton.isEnabled) return
        ui.speedButton.isEnabled = false
        ui.speedButton.alpha = 0.5f
        ui.speedStatus.text = "جارٍ التحميل..."
        ui.speed.text = "— Mbps"
        speedExecutor.execute {
            val outcome = try {
                NetworkTester.downloadSpeed { live -> main.post { showSpeed(live) } }
            } catch (_: IOException) {
                null
            }
            main.post {
                if (outcome != null) {
                    showSpeed(outcome)
                    ui.speedStatus.text = "اكتمل الفحص"
                } else {
                    ui.speed.text = "— Mbps"
                    ui.speedStatus.text = "تعذر الفحص، تأكد من الإنترنت"
                }
                ui.speedButton.isEnabled = true
                ui.speedButton.alpha = 1f
            }
        }
    }

    private fun showSpeed(value: Double) {
        ui.speed.text = "%.2f Mbps".format(Locale.US, value)
    }

    fun release() {
        stopPing()
        pingExecutor.shutdownNow()
        speedExecutor.shutdownNow()
    }

    private companion object {
        val PING_TOKEN = Any()
    }
}
