package com.aku.launcher

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.concurrent.thread

class TelegramTest {
    private val token = "1234567890:AAabcdefghijklmnopqrstuvwxyz_-12345"
    private val diterima = ArrayList<Pair<String, String>>()
    private var kemas = "[]"

    // Telegram olok-olok
    private val pura = ServerSocket(0, 8, InetAddress.getLoopbackAddress())
    private val asas = "http://127.0.0.1:${pura.localPort}"

    init {
        thread(isDaemon = true) { while (!pura.isClosed) runCatching { pura.accept().use { balas(it) } } }
    }

    private fun balas(s: Socket) {
        val i = s.getInputStream().buffered()
        fun baris(): String { val b = StringBuilder(); while (true) { val c = i.read(); if (c < 0 || c == 10) return b.toString().trim(); b.append(c.toChar()) } }
        val laluan = baris().split(' ')[1]
        var n = 0
        while (true) { val b = baris(); if (b.isEmpty()) break; if (b.startsWith("content-length:", true)) n = b.substringAfter(':').trim().toInt() }
        val badan = URLDecoder.decode(String(ByteArray(n) { i.read().toByte() }), "UTF-8")
        diterima.add(laluan.substringAfterLast('/') to badan)
        val (kod, j) = when {
            !laluan.startsWith("/bot$token/") -> 401 to """{"ok":false,"error_code":401,"description":"Unauthorized"}"""
            laluan.endsWith("getMe") -> 200 to """{"ok":true,"result":{"id":1,"username":"jazzku_bot"}}"""
            laluan.endsWith("getUpdates") -> 200 to """{"ok":true,"result":$kemas}"""
            badan.contains("chat_id=9") -> 403 to """{"ok":false,"error_code":403,"description":"Forbidden: bot was blocked by the user"}"""
            else -> 200 to """{"ok":true,"result":{}}"""
        }
        s.getOutputStream().apply { write("HTTP/1.1 $kod X\r\nContent-Length: ${j.length}\r\nConnection: close\r\n\r\n$j".toByteArray()); flush() }
    }

    @After fun tutup() = pura.close()

    private fun ralat(f: () -> Unit): String = try { f(); fail(); "" } catch (e: Telegram.Ralat) { e.message!! }

    @Test fun tokenDariMesejPenuh() {
        assertEquals(token, Telegram.token("Done! Use this token to access the HTTP API:\n$token\nKeep your token secure"))
        assertNull(Telegram.token("hai 12345"))
    }

    @Test fun hanyaPemegangKodJadiPenerima() {
        val t = Telegram(token, asas)
        kemas = """[{"message":{"text":"/start abc","chat":{"id":55,"type":"private"}}},{"message":{"text":"/start","chat":{"id":66,"type":"private"}}},{"message":{"text":"/start abc","chat":{"id":-7,"type":"group"}}},{"edited_message":{}}]"""
        assertEquals(55L, t.cariPenerima("abc"))
        assertNull(t.cariPenerima("lain"))
    }

    @Test fun hantarDanRalat() {
        Telegram(token, asas).parkir(55, RekodParkir(1.83, 103.31, "KFC & Kedai", 0), "8:00 PM")
        val (k, b) = diterima.last()
        assertEquals("sendVenue", k)
        assertTrue(b, b.contains("latitude=1.83") && b.contains("dekat KFC & Kedai") && b.contains("https://maps.google.com/?q=1.830000,103.310000"))
        assertTrue(ralat { Telegram(token, asas).teks(9, "x") }.contains("Start"))
        assertTrue(ralat { Telegram("1:salah", asas).namaBot() }.contains("Token salah"))
        val putus = ralat { Telegram(token, "http://127.0.0.1:1").namaBot() }
        assertTrue(putus, putus.contains("internet") && !putus.contains(token))
    }

    private fun buka(l: LamanTelegram, laluan: String, badan: String? = null): Pair<Int, String> {
        val c = URL("http://127.0.0.1:${l.port}/$laluan").openConnection() as HttpURLConnection
        if (badan != null) { c.doOutput = true; c.outputStream.use { it.write(badan.toByteArray()) } }
        return c.responseCode to (if (c.responseCode < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
    }

    @Test fun lamanPhone() {
        val l = LamanTelegram("rahsia", InetAddress.getLoopbackAddress()) { Telegram(it, asas).namaBot() }
        assertEquals(404, buka(l, "").first)
        assertEquals(404, buka(l, "salah", "t=$token").first)
        assertTrue(buka(l, "rahsia").second.contains("BotFather"))
        assertTrue(buka(l, "rahsia", "t=hai").second.contains("Token tak jumpa"))
        assertTrue(buka(l, "rahsia", "t=" + URLEncoder.encode("Use this token:\n$token\nok", "UTF-8")).second.contains("https://t.me/jazzku_bot?start=rahsia"))
        assertTrue(buka(l, "rahsia", "t=" + URLEncoder.encode(token.replace("AAa", "BBb"), "UTF-8")).second.contains("Token salah"))
        l.tutup()
    }
}
