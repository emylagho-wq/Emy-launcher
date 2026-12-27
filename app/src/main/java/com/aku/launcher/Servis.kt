package com.aku.launcher

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

class Tempat(val nama: String, val alamat: String, val lat: Double, val lon: Double) {
    fun json(): JSONObject = JSONObject().put("n", nama).put("a", alamat).put("y", lat).put("x", lon)

    companion object {
        fun dari(s: String?): Tempat? = runCatching {
            val j = JSONObject(s!!)
            Tempat(j.getString("n"), j.getString("a"), j.getDouble("y"), j.getDouble("x"))
        }.getOrNull()
    }
}

class Cuaca(val suhu: Int, val kod: Int, val siang: Boolean, val maks: Int, val min: Int)

// Semua panggilan internet. Percuma dan tanpa kunci; data peta dari OpenStreetMap.
// Panggil dari utas latar sahaja.
object Servis {
    private const val EJEN = "CarLauncher/3.0 (Android)"

    private fun minta(url: String, badan: String? = null): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", EJEN)
            if (badan != null) {
                c.doOutput = true
                c.outputStream.use { it.write(badan.toByteArray()) }
            }
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun kod(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun n(v: Double, digit: Int = 6) = String.format(Locale.US, "%.${digit}f", v)
    private fun JSONObject.s(k: String) = optString(k).ifBlank { null }

    // ===== Carian tempat (Photon, sandaran Nominatim) =====

    fun cari(q: String, lat: Double, lon: Double): List<Tempat> = runCatching { photon(q, lat, lon) }.getOrElse { nominatim(q, lat, lon) }

    private fun photon(q: String, lat: Double, lon: Double): List<Tempat> {
        val a = JSONObject(minta("https://photon.komoot.io/api?limit=12&zoom=14&location_bias_scale=0.1&lat=${n(lat, 3)}&lon=${n(lon, 3)}&q=${kod(q)}")).getJSONArray("features")
        return (0 until a.length()).mapNotNull { i ->
            val f = a.getJSONObject(i)
            val p = f.getJSONObject("properties")
            val g = f.getJSONObject("geometry").getJSONArray("coordinates")
            val jalan = listOfNotNull(p.s("housenumber"), p.s("street")).joinToString(" ").ifBlank { null }
            val nama = p.s("name") ?: jalan ?: return@mapNotNull null
            Tempat(nama, listOfNotNull(jalan.takeIf { it != nama }, p.s("district"), p.s("city"), p.s("state")).filter { it != nama }.distinct().joinToString(", "), g.getDouble(1), g.getDouble(0))
        }.distinctBy { it.nama + it.alamat }
    }

    private fun nominatim(q: String, lat: Double, lon: Double): List<Tempat> {
        val kotak = "${n(lon - 1, 2)},${n(lat + 1, 2)},${n(lon + 1, 2)},${n(lat - 1, 2)}"
        val a = JSONArray(minta("https://nominatim.openstreetmap.org/search?format=jsonv2&limit=10&countrycodes=my,sg,bn,th,id&viewbox=$kotak&q=${kod(q)}"))
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            val penuh = it.getString("display_name")
            Tempat(it.s("name") ?: penuh.substringBefore(","), penuh.substringAfter(", ", ""), it.getDouble("lat"), it.getDouble("lon"))
        }
    }

    // Nama kawasan semasa untuk kad di skrin utama
    fun kawasan(lat: Double, lon: Double): String? {
        val a = JSONObject(minta("https://photon.komoot.io/reverse?lat=${n(lat, 3)}&lon=${n(lon, 3)}")).getJSONArray("features")
        val p = a.optJSONObject(0)?.getJSONObject("properties") ?: return null
        return p.s("district") ?: p.s("locality") ?: p.s("city") ?: p.s("county") ?: p.s("state")
    }

    // ===== Tempat berdekatan (Overpass) =====

    fun berdekatan(tapis: String, namaAsal: String, lat: Double, lon: Double, jejari: Int): List<Tempat> {
        val q = "[out:json][timeout:15];nwr(around:$jejari,${n(lat, 4)},${n(lon, 4)})$tapis;out center 60;"
        val teks = runCatching { minta("https://overpass-api.de/api/interpreter", "data=" + kod(q)) }
            .getOrElse { minta("https://overpass.kumi.systems/api/interpreter", "data=" + kod(q)) }
        val a = JSONObject(teks).getJSONArray("elements")
        return (0 until a.length()).mapNotNull { i ->
            val e = a.getJSONObject(i)
            val t = e.optJSONObject("tags") ?: JSONObject()
            val o = if (e.has("lat")) e else e.optJSONObject("center") ?: return@mapNotNull null
            Tempat(t.s("name") ?: t.s("brand") ?: t.s("operator") ?: namaAsal, t.s("addr:street") ?: "", o.getDouble("lat"), o.getDouble("lon"))
        }.sortedBy { Geo.jarak(lat, lon, it.lat, it.lon) }.take(20)
    }

    // ===== Laluan memandu (OSRM) =====

    fun laluan(lat1: Double, lon1: Double, arah: Float?, ke: Tempat): Laluan {
        val b = if (arah != null) "&bearings=${((arah.toInt() % 360) + 360) % 360},60;&continue_straight=true" else ""
        val ekor = "/driving/${n(lon1)},${n(lat1)};${n(ke.lon)},${n(ke.lat)}?overview=false&steps=true&geometries=geojson$b"
        var ralat: Throwable? = null
        for (pelayan in listOf("https://routing.openstreetmap.de/routed-car/route/v1", "https://router.project-osrm.org/route/v1")) {
            try {
                return Laluan.dariOsrm(JSONObject(minta(pelayan + ekor)), ke)
            } catch (e: Exception) {
                ralat = e
            }
        }
        throw ralat!!
    }

    // ===== Cuaca (Open-Meteo) =====

    fun cuaca(lat: Double, lon: Double): Cuaca {
        val j = JSONObject(minta("https://api.open-meteo.com/v1/forecast?latitude=${n(lat, 2)}&longitude=${n(lon, 2)}&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"))
        val k = j.getJSONObject("current")
        val h = j.getJSONObject("daily")
        fun bulat(v: Double) = Math.round(v).toInt()
        return Cuaca(
            bulat(k.getDouble("temperature_2m")), k.getInt("weather_code"), k.getInt("is_day") == 1,
            bulat(h.getJSONArray("temperature_2m_max").getDouble(0)), bulat(h.getJSONArray("temperature_2m_min").getDouble(0))
        )
    }

    // ===== WhatsApp melalui CallMeBot (percuma, hanya ke nombor yang sudah memberi izin kepada bot) =====

    // null = berjaya, selain itu sebab gagal
    fun whatsapp(nombor: String, kunci: String, teks: String): String? =
        ralatWhatsApp(minta("https://api.callmebot.com/whatsapp.php?phone=$nombor&text=${kod(teks)}&apikey=${kod(kunci)}"))

    // Jawapan mengulang mesej kita dahulu (berakhir dengan pautan peta), kemudian barulah keputusannya
    fun ralatWhatsApp(jawapan: String): String? {
        val j = jawapan.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim().split(Regex("maps\\.google\\S*")).last().trim()
        return when {
            Regex("api ?key", RegexOption.IGNORE_CASE).containsMatchIn(j) && Regex("invalid|not valid|wrong|incorrect", RegexOption.IGNORE_CASE).containsMatchIn(j) -> "API key atau nombor salah"
            Regex("invalid|error|not (?:found|registered|allowed|valid)|paused|disabled", RegexOption.IGNORE_CASE).containsMatchIn(j) -> j.take(100)
            else -> null
        }
    }

    fun solat(laluan: String) = minta("https://api.waktusolat.app/$laluan")
}
