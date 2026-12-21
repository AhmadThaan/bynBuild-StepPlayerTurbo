package com.stepplayer.turbo

import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

object NetworkTester {

    /** زمن فتح اتصال TCP بالملي ثانية (دون زمن DNS)، أو null عند الفشل. */
    fun ping(host: String, port: Int, timeoutMs: Int = 2000): Long? = try {
        val address = InetAddress.getByName(host)
        Socket().use { socket ->
            val start = System.nanoTime()
            socket.connect(InetSocketAddress(address, port), timeoutMs)
            (System.nanoTime() - start) / 1_000_000
        }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    /** يحمّل حتى 10MB ولمدة 8 ثوانٍ كحد أقصى. يعيد Mbps الفعلية أو يرمي IOException. */
    fun downloadSpeed(onProgress: (Double) -> Unit): Double {
        val connection = URL("https://speed.cloudflare.com/__down?bytes=10000000")
            .openConnection() as HttpURLConnection
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        connection.useCaches = false
        connection.setRequestProperty("User-Agent", "StepPlayerTurbo")
        connection.setRequestProperty("Accept-Encoding", "identity")
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("HTTP ${connection.responseCode}")
            }
            connection.inputStream.use { input ->
                val buffer = ByteArray(32 * 1024)
                var total = 0L
                val start = System.nanoTime()
                var lastUpdate = start
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    val now = System.nanoTime()
                    if (now - lastUpdate > 250_000_000L) {
                        lastUpdate = now
                        onProgress(mbps(total, now - start))
                    }
                    if (now - start > 8_000_000_000L) break
                }
                if (total == 0L) throw IOException("no data")
                return mbps(total, System.nanoTime() - start)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun mbps(bytes: Long, nanos: Long): Double = bytes * 8.0 / (nanos / 1e9) / 1_000_000.0
}
