package com.stepplayer.turbo

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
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

    /** زمن اتصال TCP إلى 1.1.1.1 منفذ 53، مع بديلين إن حجبته الشبكة. */
    fun gamePing(): Long? =
        ping("1.1.1.1", 53, 1200) ?: ping("1.1.1.1", 443, 1200) ?: ping("8.8.8.8", 53, 1200)

    /** وسيط زمن 5 استعلامات DNS حقيقية عبر UDP، أو null إذا لم يرد الخادم. */
    fun dnsLatency(server: String): Long? {
        val times = mutableListOf<Long>()
        repeat(5) { attempt ->
            try {
                DatagramSocket().use { socket ->
                    socket.soTimeout = 1500
                    val query = dnsQuery(attempt + 1)
                    val address = InetAddress.getByName(server)
                    val start = System.nanoTime()
                    socket.send(DatagramPacket(query, query.size, address, 53))
                    val reply = DatagramPacket(ByteArray(512), 512)
                    socket.receive(reply)
                    if (reply.length > 12 && reply.data[1] == query[1]) {
                        times.add((System.nanoTime() - start) / 1_000_000)
                    }
                }
            } catch (_: IOException) {
            }
        }
        return times.sorted().getOrNull(times.size / 2)
    }

    private fun dnsQuery(id: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0, id.toByte(), 1, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        for (part in listOf("www", "google", "com")) {
            out.write(part.length)
            out.write(part.toByteArray())
        }
        out.write(byteArrayOf(0, 0, 1, 0, 1))
        return out.toByteArray()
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
