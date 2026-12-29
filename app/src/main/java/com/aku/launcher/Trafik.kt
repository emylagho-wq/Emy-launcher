package com.aku.launcher

import android.content.Context
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.zip.GZIPOutputStream

// Satu bahagian jem pada laluan, dalam meter dari mula laluan. tahap: 1 sikit, 2 sederhana, 3 teruk, 4 tutup
class Jem(val dari: Double, val ke: Double, val lambat: Double, val tahap: Int, val tutup: Boolean) {
    val berat get() = tutup || tahap == 3 || tahap == 2 && lambat >= 60 || lambat >= 120
}

// Laluan semasa dengan trafik terkini, dan jalan lain kalau ada yang lebih baik
class Semakan(val kini: Laluan, val lain: Laluan?)

// Trafik langsung dan laluan ikut jem (TomTom Routing API). Guna kunci percuma milik pengguna sendiri.
// Panggil dari utas latar sahaja.
class Trafik(private val kunci: String, private val asas: String = ASAS) {
    class Ralat(m: String) : Exception(m)

    // Yang pertama paling laju
    fun laluan(lat: Double, lon: Double, arah: Float?, ke: Tempat, lain: Int = 0): List<Laluan> {
        val a = if (arah != null) "&vehicleHeading=${((arah.toInt() % 360) + 360) % 360}" else ""
        return baca(minta(lat, lon, ke.lat, ke.lon, "&maxAlternatives=$lain$a"), ke)
    }

    // Hantar baki laluan sekarang; TomTom pulangkan masa terkini, dan jalan yang lebih laju kalau berbaloi
    fun semak(lat: DoubleArray, lon: DoubleArray, tuju: Tempat): Semakan {
        val b = StringBuilder(lat.size * 46).append("{\"supportingPoints\":[")
        for (i in lat.indices) b.append(if (i > 0) "," else "").append("{\"latitude\":").append(n(lat[i])).append(",\"longitude\":").append(n(lon[i])).append('}')
        // jalan lain hanya boleh bermula seminit di hadapan, supaya sempat ditukar
        val r = baca(minta(lat[0], lon[0], lat.last(), lon.last(), "&maxAlternatives=1&alternativeType=betterRoute&minDeviationTime=60", b.append("]}").toString()), tuju)
        return Semakan(r[0], r.getOrNull(1))
    }

    fun uji() { laluan(3.1390, 101.6869, null, Tempat("", "", 3.1579, 101.7116)) }

    private fun n(v: Double) = String.format(Locale.US, "%.6f", v)

    private fun baca(j: JSONObject, tuju: Tempat): List<Laluan> {
        val r = j.getJSONArray("routes")
        // jalan lain yang rosak dibuang; laluan pertama mesti elok
        return (0 until r.length()).mapNotNull { i -> if (i == 0) laluan(r.getJSONObject(0), tuju) else runCatching { laluan(r.getJSONObject(i), tuju) }.getOrNull() }
    }

    private fun minta(a1: Double, o1: Double, a2: Double, o2: Double, tambah: String, badan: String? = null): JSONObject {
        val u = "$asas/routing/1/calculateRoute/${n(a1)},${n(o1)}:${n(a2)},${n(o2)}/json?key=$kunci&traffic=true&sectionType=traffic&sectionType=lanes&instructionsType=coded$tambah"
        var kod = 0
        val teks = try {
            val c = URL(u).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000
                c.readTimeout = 20_000
                if (badan != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.setRequestProperty("Content-Encoding", "gzip")
                    GZIPOutputStream(c.outputStream).use { it.write(badan.toByteArray()) }
                }
                kod = c.responseCode
                (if (kod < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            } finally {
                c.disconnect()
            }
        } catch (e: java.io.IOException) {
            throw Ralat("Tiada internet")       // mesej asal mengandungi kunci
        }
        if (kod == 200) return JSONObject(teks)
        throw Ralat(
            when (kod) {
                401, 403 -> "Kunci TomTom salah atau belum aktif"
                429 -> "Had percuma TomTom dah habis"
                else -> "TomTom tak dapat kira laluan ($kod)"
            }
        )
    }

    companion object {
        const val ASAS = "https://api.tomtom.com"

        // Emulator ujian sahaja: pelayan olok-olok. Pada skrin sebenar sentiasa TomTom.
        fun sifat(n: String): String? = if (Build.HARDWARE !in listOf("ranchu", "goldfish")) null
            else runCatching { Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, n) as String }.getOrNull()?.ifBlank { null }
        val ujian: String? by lazy { sifat("debug.trafik") }

        fun kunci(ctx: Context): String? = ctx.simpan().getString("tt_kunci", null)
        fun buka(ctx: Context): Trafik? = kunci(ctx)?.let { Trafik(it, ujian ?: ASAS) }
        fun petak(kunci: String) = "${ujian ?: ASAS}/traffic/map/4/tile/flow/relative/{z}/{x}/{y}.pbf?key=$kunci&roadTypes=[0,1,2,3,4,5,6]"

        // Kunci dalam teks yang ditampal
        fun cariKunci(s: String): String? = Regex("(?<![A-Za-z0-9_-])(?=[A-Za-z]*[0-9])[A-Za-z0-9]{28,90}(?![A-Za-z0-9_-])").find(s)?.value

        fun laluan(r: JSONObject, tuju: Tempat): Laluan {
            val la = ArrayList<Double>()
            val lo = ArrayList<Double>()
            val meter = ArrayList<Double>()     // jarak bagi setiap titik asal, termasuk yang berulang
            var kum = 0.0
            val kaki = r.getJSONArray("legs")
            for (k in 0 until kaki.length()) {
                val p = kaki.getJSONObject(k).getJSONArray("points")
                for (i in 0 until p.length()) {
                    val a = p.getJSONObject(i).getDouble("latitude")
                    val o = p.getJSONObject(i).getDouble("longitude")
                    val d = if (la.isEmpty()) 0.0 else Geo.jarak(la.last(), lo.last(), a, o)
                    if (la.isEmpty() || d >= 0.05) {
                        kum += d
                        la.add(a)
                        lo.add(o)
                    }
                    meter.add(kum)
                }
            }
            if (la.size == 1) {
                la.add(la[0] + 1e-6)
                lo.add(lo[0])
            }
            val s = r.getJSONObject("summary")
            val masa = s.getDouble("travelTimeInSeconds")
            return Laluan(
                la.toDoubleArray(), lo.toDoubleArray(), langkah(r.getJSONObject("guidance").getJSONArray("instructions"), meter, r, kum, masa, lorong(r.optJSONArray("sections"), meter)), masa, tuju,
                jem(r.optJSONArray("sections"), meter), s.optDouble("trafficDelayInSeconds", 0.0), true, s.optString("planningReason") == "Blockage",
                s.optDouble("deviationDistance", 0.0)
            )
        }

        private fun jem(a: JSONArray?, meter: List<Double>): List<Jem> = (0 until (a?.length() ?: 0)).map { a!!.getJSONObject(it) }.filter { it.optString("sectionType") == "TRAFFIC" }.map {
            val tutup = it.optString("simpleCategory") == "ROAD_CLOSURE"
            Jem(meter[it.getInt("startPointIndex").coerceIn(meter.indices)], meter[it.getInt("endPointIndex").coerceIn(meter.indices)], it.optDouble("delayInSeconds", 0.0),
                if (tutup) 4 else it.optInt("magnitudeOfDelay").let { m -> if (m == 4) 1 else m }, tutup)
        }.filter { it.ke > it.dari }.sortedBy { it.dari }

        // Bahagian yang ada maklumat lorong: [dari, ke, lorong]
        private fun lorong(a: JSONArray?, meter: List<Double>) = (0 until (a?.length() ?: 0)).map { a!!.getJSONObject(it) }.filter { it.optString("sectionType").startsWith("LANE") && it.has("lanes") }.map {
            val l = it.getJSONArray("lanes")
            Triple(meter[it.getInt("startPointIndex").coerceIn(meter.indices)], meter[it.getInt("endPointIndex").coerceIn(meter.indices)], (0 until l.length()).map { i ->
                val x = l.getJSONObject(i)
                val ikut = x.optString("follow")
                Lorong(arahLorong(ikut.ifBlank { x.optJSONArray("directions")?.optString(0).orEmpty() }), ikut.isNotBlank())
            })
        }

        private fun arahLorong(s: String) = when (s) {
            "LEFT_U_TURN", "RIGHT_U_TURN", "U_TURN" -> "uturn"
            "" -> "straight"
            else -> s.lowercase().replace('_', ' ')
        }

        private fun langkah(a: JSONArray, meter: List<Double>, r: JSONObject, hujung: Double, masa: Double, lorong: List<Triple<Double, Double, List<Lorong>>>): List<Langkah> {
            val h = ArrayList<Langkah>()
            val titik = ArrayList<JSONObject>()
            r.getJSONArray("legs").let { k -> for (i in 0 until k.length()) k.getJSONObject(i).getJSONArray("points").let { p -> for (q in 0 until p.length()) titik.add(p.getJSONObject(q)) } }
            for (i in 0 until a.length()) {
                val j = a.getJSONObject(i)
                val (jenis, arah) = manuver(j.optString("maneuver"), j.optInt("turnAngleInDecimalDegrees")) ?: continue
                // arahan boleh berada di antara dua titik garis
                val x = j.getInt("pointIndex").coerceIn(meter.indices)
                val p = j.getJSONObject("point")
                val m = meter[x] + Geo.jarak(titik[x].getDouble("latitude"), titik[x].getDouble("longitude"), p.getDouble("latitude"), p.getDouble("longitude"))
                val nombor = j.optJSONArray("roadNumbers")?.optString(0).orEmpty()
                val nama = j.optString("street").ifBlank { nombor }.ifBlank { j.optString("signpostText") }
                h.add(Langkah(if (jenis == "arrive") hujung else m.coerceAtMost(hujung), j.getDouble("travelTimeInSeconds"), jenis, arah, nama, j.optInt("roundaboutExitNumber"),
                    lorong.lastOrNull { m > it.first && m - it.second < 60 }?.third.orEmpty()))
            }
            if (h.firstOrNull()?.jenis != "depart") h.add(0, Langkah(0.0, 0.0, "depart", "", "", 0))
            if (h.last().jenis != "arrive") h.add(Langkah(hujung, masa, "arrive", "", "", 0))
            return h
        }

        // Kod TomTom -> istilah OSRM yang dipakai oleh Arahan. null = tak perlu disebut
        fun manuver(m: String, sudut: Int): Pair<String, String>? {
            val s = if (sudut < 0) "slight left" else if (sudut > 0) "slight right" else "straight"
            return when (m) {
                "DEPART" -> "depart" to ""
                "ARRIVE", "ARRIVE_LEFT", "ARRIVE_RIGHT" -> "arrive" to ""
                "KEEP_LEFT", "BEAR_LEFT" -> "fork" to "slight left"
                "KEEP_RIGHT", "BEAR_RIGHT" -> "fork" to "slight right"
                "TURN_LEFT" -> "turn" to "left"
                "TURN_RIGHT" -> "turn" to "right"
                "SHARP_LEFT" -> "turn" to "sharp left"
                "SHARP_RIGHT" -> "turn" to "sharp right"
                "MAKE_UTURN", "TRY_MAKE_UTURN" -> "turn" to "uturn"
                "MOTORWAY_EXIT_LEFT" -> "off ramp" to "slight left"
                "MOTORWAY_EXIT_RIGHT" -> "off ramp" to "slight right"
                "TAKE_EXIT" -> "off ramp" to if (sudut > 0) "slight right" else "slight left"      // pandu sebelah kiri
                "ENTER_MOTORWAY", "ENTER_FREEWAY", "ENTER_HIGHWAY", "ENTRANCE_RAMP", "SWITCH_PARALLEL_ROAD", "SWITCH_MAIN_ROAD" -> "fork" to s
                "ROUNDABOUT_CROSS", "ROUNDABOUT_LEFT", "ROUNDABOUT_RIGHT", "ROUNDABOUT_BACK" -> "roundabout" to ""
                "STRAIGHT" -> "continue" to "straight"
                else -> null
            }
        }
    }
}
