package com.stepplayer.turbo

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import com.stepplayer.turbo.databinding.PageNetworkBinding
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.math.abs

class NetworkController(
    private val context: MainActivity,
    private val ui: PageNetworkBinding,
    private val onAction: () -> Unit
) {
    private data class Server(val name: String, val host: String, val port: Int)

    private val servers = listOf(
        Server(context.getString(R.string.srv_pubg), "www.pubgmobile.com", 443),
        Server("Free Fire (Garena)", "ff.garena.com", 443),
        Server("Cloudflare 1.1.1.1", "1.1.1.1", 443),
        Server("Google DNS 8.8.8.8", "8.8.8.8", 53),
        Server(context.getString(R.string.srv_custom), "", 443)
    )

    private val main = Handler(Looper.getMainLooper())
    private val pingExecutor = Executors.newSingleThreadExecutor()
    private val taskExecutor = Executors.newSingleThreadExecutor()
    private val samples = mutableListOf<Long>()
    private var attempts = 0
    private var failures = 0
    private var running = false
    private var session = 0
    private var fastestHost = ""
    private var next: Runnable? = null

    init {
        ui.server.background = CutDrawable(context, "outline")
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
            if (running) {
                stopPing()
                Ads.tap(context) {}
            } else {
                Ads.tool(context) { startPing() }
            }
        }
        ui.speedButton.setOnClickListener {
            Events.speedTest(context)
            Ads.tap(context) {
                onAction()
                testSpeed()
            }
        }
        ui.dnsButton.setOnClickListener { Ads.tap(context) { onAction(); testDns() } }
        ui.dnsApply.setOnClickListener { Ads.tap(context) { applyDns() } }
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
        ui.graph.clear()
        ui.radar.setBlip(context.getString(R.string.server), null)
        ui.quality.text = ""
        ui.pingStats.text = ""
    }

    private fun startPing() {
        val (host, port) = target() ?: run {
            ui.quality.setText(R.string.bad_host)
            return
        }
        reset()
        running = true
        session++
        // اللوحة العائمة تقيس نفس الخادم المختار
        Prefs.get(context).edit().putString("pingHost", host).putInt("pingPort", port).apply()
        ui.pingButton.setText(R.string.ping_stop)
        measure(host, port, session)
    }

    fun stopPing() {
        running = false
        session++
        next?.let { main.removeCallbacks(it) }
        ui.pingButton.setText(R.string.ping_start)
    }

    private fun measure(host: String, port: Int, id: Int) {
        if (pingExecutor.isShutdown) return
        pingExecutor.execute {
            val result = NetworkTester.ping(host, port)
            main.post {
                if (id != session) return@post
                show(result)
                val again = Runnable { if (id == session) measure(host, port, id) }
                next = again
                main.postDelayed(again, 1000)
            }
        }
    }

    private fun show(result: Long?) {
        attempts++
        ui.graph.add(result)
        ui.radar.setBlip(context.getString(R.string.server), result)
        if (result == null) {
            failures++
            ui.quality.setText(R.string.failed)
            ui.quality.setTextColor(Palette.RED)
        } else {
            samples.add(result)
            if (samples.size > 60) samples.removeAt(0)
            val (label, color) = when {
                result <= 60 -> context.getString(R.string.q_great) to Palette.OK
                result <= 120 -> context.getString(R.string.q_mid) to Palette.GOLD
                else -> context.getString(R.string.q_bad) to Palette.RED
            }
            ui.quality.text = "$result ms · $label"
            ui.quality.setTextColor(color)
        }
        val loss = failures * 100 / attempts
        ui.pingStats.text = if (samples.isEmpty()) context.getString(R.string.loss, loss.toString()) else {
            val jitter = if (samples.size < 2) 0.0 else
                samples.zipWithNext { a, b -> abs(a - b).toDouble() }.average()
            context.getString(
                R.string.stats, samples.minOrNull().toString(), samples.average().toInt().toString(),
                jitter.toInt().toString(), loss.toString()
            )
        }
    }

    private fun testDns() {
        if (taskExecutor.isShutdown) return
        ui.dnsButton.isEnabled = false
        ui.dnsResult.setText(R.string.dns_testing)
        taskExecutor.execute {
            val cloudflare = NetworkTester.dnsLatency("1.1.1.1")
            val google = NetworkTester.dnsLatency("8.8.8.8")
            main.post {
                ui.dnsButton.isEnabled = true
                ui.radar.setBlip("Cloudflare", cloudflare)
                ui.radar.setBlip("Google", google)
                val first = cloudflare?.let { "$it ms" } ?: context.getString(R.string.no_reply)
                val second = google?.let { "$it ms" } ?: context.getString(R.string.no_reply)
                val lines = "Cloudflare 1.1.1.1: $first\nGoogle 8.8.8.8: $second"
                if (cloudflare == null && google == null) {
                    ui.dnsResult.text = "$lines\n" + context.getString(R.string.dns_failed)
                    ui.dnsApply.visibility = View.GONE
                    return@post
                }
                val useCloudflare = google == null || (cloudflare != null && cloudflare <= google)
                fastestHost = if (useCloudflare) "one.one.one.one" else "dns.google"
                ui.dnsResult.text = "$lines\n" + context.getString(
                    R.string.dns_result, if (useCloudflare) "Cloudflare" else "Google", fastestHost
                )
                ui.dnsApply.visibility = View.VISIBLE
                Fx.success(context)
            }
        }
    }

    private fun applyDns() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("dns", fastestHost))
        Toast.makeText(context, context.getString(R.string.dns_copied, fastestHost), Toast.LENGTH_LONG).show()
        try {
            context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun testSpeed() {
        if (taskExecutor.isShutdown) return
        ui.speedButton.isEnabled = false
        ui.speedButton.alpha = 0.5f
        ui.speedStatus.setText(R.string.speed_loading)
        ui.speedometer.setSpeed(null)
        taskExecutor.execute {
            val outcome = try {
                NetworkTester.downloadSpeed { live -> main.post { ui.speedometer.setSpeed(live) } }
            } catch (_: IOException) {
                null
            }
            main.post {
                ui.speedometer.setSpeed(outcome)
                ui.speedStatus.text = context.getString(if (outcome != null) R.string.speed_done else R.string.speed_failed)
                ui.speedButton.isEnabled = true
                ui.speedButton.alpha = 1f
                if (outcome != null) Fx.success(context)
            }
        }
    }

    fun release() {
        stopPing()
        pingExecutor.shutdownNow()
        taskExecutor.shutdownNow()
    }
}
