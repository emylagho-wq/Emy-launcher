package com.aku.launcher

import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import kotlin.concurrent.thread

// Bot Telegram milik pengguna sendiri: mesej terus dari player ke Telegram, tanpa server lain.
// Jangan sekali-kali log atau papar URL: token ada di dalamnya.
class Telegram(private val token: String, private val asas: String = "https://api.telegram.org") {
    class Ralat(m: String) : Exception(m)

    private fun panggil(kaedah: String, vararg p: Pair<String, String>): JSONObject {
        val badan = p.joinToString("&") { "${it.first}=${URLEncoder.encode(it.second, "UTF-8")}" }.toByteArray()
        val j = try {
            val c = URL("$asas/bot$token/$kaedah").openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000
                c.readTimeout = 15_000
                c.doOutput = true
                c.outputStream.use { it.write(badan) }
                val s = if (c.responseCode < 400) c.inputStream else c.errorStream
                JSONObject(s.bufferedReader().use { it.readText() })
            } finally {
                c.disconnect()
            }
        } catch (e: Exception) {
            throw Ralat("Tak dapat hubungi Telegram. Semak internet player.")
        }
        if (!j.optBoolean("ok")) throw Ralat(
            when (j.optInt("error_code")) {
                401, 404 -> "Token salah. Salin semula dari BotFather."
                403 -> "Bot disekat. Buka bot dalam Telegram dan tekan Start."
                else -> "Telegram: " + j.optString("description").take(80)
            }
        )
        return j
    }

    fun namaBot(): String = panggil("getMe").getJSONObject("result").getString("username")

    // Hanya orang yang menekan pautan kita (ada kod rahsia) boleh jadi penerima
    fun cariPenerima(kod: String): Long? {
        val r = panggil("getUpdates", "allowed_updates" to "[\"message\"]").getJSONArray("result")
        for (i in r.length() - 1 downTo 0) {
            val m = r.getJSONObject(i).optJSONObject("message") ?: continue
            val chat = m.optJSONObject("chat") ?: continue
            if (m.optString("text") == "/start $kod" && chat.optString("type") == "private") return chat.getLong("id")
        }
        return null
    }

    fun teks(chat: Long, t: String) { panggil("sendMessage", "chat_id" to "$chat", "text" to t) }

    // Kad peta yang boleh ditekan
    fun parkir(chat: Long, r: RekodParkir, waktu: String) {
        val butang = "{\"inline_keyboard\":[[{\"text\":\"Buka dalam Maps\",\"url\":\"${r.pautan()}\"}]]}"
        panggil("sendVenue", "chat_id" to "$chat", "latitude" to "${r.lat}", "longitude" to "${r.lon}", "title" to "Kereta parking di sini",
            "address" to waktu + if (r.dekat.isBlank()) "" else ", dekat ${r.dekat}", "reply_markup" to butang)
    }

    companion object {
        // Pengguna boleh tampal seluruh mesej BotFather
        fun token(s: String): String? = Regex("(?<![0-9])[0-9]{6,14}:[A-Za-z0-9_-]{30,60}").find(s)?.value

        fun kodRawak(): String = SecureRandom().let { r -> (1..20).map { "abcdefghijkmnpqrstuvwxyz23456789"[r.nextInt(32)] }.joinToString("") }

        // Alamat player dalam wifi atau hotspot
        fun alamat(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("ap")) 0 else 1 }
                .flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()
    }
}

// Laman kecil dalam player supaya token boleh ditampal dari phone. Hidup hanya semasa tetingkap persediaan dibuka,
// dan hanya untuk orang yang mengimbas QR (laluan rahsia).
open class LamanTelegram(private val kod: String, alamat: InetAddress? = null, private val terima: (String) -> String) {
    private val pintu = ServerSocket(0, 8, alamat)
    val port get() = pintu.localPort

    init {
        thread(isDaemon = true) {
            while (!pintu.isClosed) {
                val s = runCatching { pintu.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { s.use { layan(it) } } }
            }
        }
    }

    fun tutup() { runCatching { pintu.close() } }

    private fun baris(i: InputStream): String {
        val b = StringBuilder()
        while (b.length < 4000) {
            val c = i.read()
            if (c < 0 || c == 10) break
            if (c != 13) b.append(c.toChar())
        }
        return b.toString()
    }

    private fun layan(s: Socket) {
        s.soTimeout = 10_000
        val i = s.getInputStream().buffered()
        val minta = baris(i).split(' ')
        var panjang = 0
        for (n in 0 until 60) {
            val b = baris(i)
            if (b.isEmpty()) break
            if (b.startsWith("content-length:", true)) panjang = b.substringAfter(':').trim().toIntOrNull() ?: 0
        }
        if (minta.getOrNull(1) != "/$kod") return jawab(s, "404 Not Found", "")
        if (minta[0] != "POST") return jawab(s, "200 OK", borang(""))
        val d = ByteArray(panjang.coerceIn(0, 8000))
        var n = 0
        while (n < d.size) { val r = i.read(d, n, d.size - n); if (r < 0) break; n += r }
        jawab(s, "200 OK", tampal(URLDecoder.decode(String(d, 0, n).substringAfter("t=", ""), "UTF-8")))
    }

    // Teks yang ditampal dari phone -> laman balasan
    protected open fun tampal(teks: String): String {
        val t = Telegram.token(teks)
        return if (t == null) borang("Token tak jumpa. Salin mesej BotFather yang ada nombor panjang.") else try {
            val nama = terima(t)
            "<h2>Token betul</h2><p>Satu langkah lagi: tekan butang ni, lepas tu tekan <b>START</b> dalam Telegram.</p><a class=b href=\"https://t.me/$nama?start=$kod\">Buka bot aku</a>"
        } catch (e: Telegram.Ralat) {
            borang(e.message!!)
        }
    }

    protected open fun borang(ralat: String) = """${if (ralat.isEmpty()) "" else "<p class=r>$ralat</p>"}
<h2>1. Buat bot</h2><p>Buka BotFather, tekan Start, dan hantar <b>/newbot</b>. Bagi apa-apa nama. Nama kedua mesti habis dengan <b>bot</b>, contohnya <b>jazzku123_bot</b>.</p>
<a class=b href="https://t.me/BotFather">Buka BotFather</a>
<h2>2. Tampal di sini</h2><p>BotFather akan balas mesej yang ada token. Salin seluruh mesej tu dan tampal.</p>
<form method=post><textarea name=t rows=5 autocomplete=off autocapitalize=off spellcheck=false></textarea><button class=b>Hantar ke player</button></form>
<p class=k>Jangan bagi token ni pada orang lain.</p>"""

    private fun jawab(s: Socket, status: String, isi: String) {
        val b = ("<!doctype html><html lang=ms><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><meta name=referrer content=no-referrer><title>Zulhel Launcher</title>" +
            "<style>body{font:17px -apple-system,sans-serif;background:#0b0e13;color:#eef;margin:0;padding:22px;max-width:520px}h2{font-size:21px;margin:26px 0 6px}p{line-height:1.45;color:#b9c2d0}b{color:#fff}" +
            "textarea{width:100%;box-sizing:border-box;font-size:16px;border-radius:10px;border:1px solid #384252;background:#161c26;color:#fff;padding:12px}" +
            ".b{display:block;width:100%;box-sizing:border-box;text-align:center;background:#1e78f0;color:#fff;text-decoration:none;border:0;border-radius:10px;padding:15px;font-size:17px;font-weight:600;margin:12px 0}.r{color:#ffb4a8}.k{font-size:14px}</style>$isi").toByteArray()
        val o = s.getOutputStream()
        o.write("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${b.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray())
        o.write(b)
        o.flush()
    }
}

// Laman yang sama untuk kunci trafik TomTom
class LamanTrafik(kod: String, alamat: InetAddress? = null, private val terima: (String) -> Unit) : LamanTelegram(kod, alamat, { "" }) {
    override fun tampal(teks: String): String {
        val k = Trafik.cariKunci(teks) ?: return borang("Kunci tak jumpa. Salin kunci panjang dari laman TomTom.")
        return try {
            terima(k)
            "<h2>Siap!</h2><p>Trafik dah hidup pada skrin kereta. Boleh tutup laman ni.</p>"
        } catch (e: Trafik.Ralat) {
            borang(e.message!!)
        }
    }

    override fun borang(ralat: String) = """${if (ralat.isEmpty()) "" else "<p class=r>$ralat</p>"}
<h2>1. Buat akaun percuma</h2><p>Daftar di laman TomTom Developer. Tak perlu kad kredit.</p>
<a class=b href="https://developer.tomtom.com/" target=_blank>Buka TomTom</a>
<h2>2. Salin kunci</h2><p>Lepas log masuk, buka bahagian <b>API Keys</b> dan salin kunci panjang di situ. Kalau belum ada, tekan butang untuk buat yang baru.</p>
<h2>3. Tampal di sini</h2>
<form method=post><textarea name=t rows=3 autocomplete=off autocapitalize=off spellcheck=false></textarea><button class=b>Hantar ke player</button></form>
<p class=k>Jangan bagi kunci ni pada orang lain.</p>"""
}
