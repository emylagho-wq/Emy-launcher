package com.aku.launcher

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

class TelegramTest {
    private val token = "1234567890:AAabcdefghijklmnopqrstuvwxyz_-12345"
    private val diterima = ArrayList<Pair<String, String>>()
    private var kemas = "[]"

    // Telegram olok-olok
    private val pura = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/") { x ->
            val badan = URLDecoder.decode(String(x.requestBody.readBytes()), "UTF-8")
            val laluan = x.requestURI.path
            diterima.add(laluan.substringAfterLast('/') to badan)
            val (kod, j) = when {
                !laluan.startsWith("/bot$token/") -> 401 to """{"ok":false,"error_code":401,"description":"Unauthorized"}"""
                laluan.endsWith("getMe") -> 200 to """{"ok":true,"result":{"id":1,"username":"jazzku_bot"}}"""
                laluan.endsWith("getUpdates") -> 200 to """{"ok":true,"result":$kemas}"""
                badan.contains("chat_id=9") -> 403 to """{"ok":false,"error_code":403,"description":"Forbidden: bot was blocked by the user"}"""
                else -> 200 to """{"ok":true,"result":{}}"""
            }
            x.sendResponseHeaders(kod, j.length.toLong())
            x.responseBody.use { it.write(j.toByteArray()) }
        }
        start()
    }
    private val asas = "http://127.0.0.1:${pura.address.port}"

    @After fun tutup() = pura.stop(0)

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
