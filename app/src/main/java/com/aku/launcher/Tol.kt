package com.aku.launcher

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Harga tol kelas 1 (assets/tol.txt, dibuat oleh tools/jalan/tol.py daripada laman rasmi lebuh raya)
class Tol(teks: String) {
    private val kod = HashMap<String, String>()         // "lat,lon" -> harga plaza terbuka, atau SISTEM/PLAZA
    private val harga = HashMap<String, Double>()       // "SISTEM/A/B" -> harga

    init {
        for (l in teks.lineSequence()) {
            val s = l.split('\t')
            if (s[0] == "P" && s.size == 4) kod[kunci(s[1].toDouble(), s[2].toDouble())] = s[3]
            if (s[0] == "F" && s.size == 3) for (x in s[2].split(';')) harga["${s[1]}/${x.substringBefore('=')}"] = x.substringAfter('=').toDouble()
        }
    }

    private fun kunci(a: Double, o: Double) = "${Math.round(a * 1e5)},${Math.round(o * 1e5)}"
    fun kod(p: Perkara) = kod[kunci(p.lat, p.lon)] ?: ""

    fun antara(a: String, b: String): Double? {
        val (s, x) = a.split('/', limit = 2)
        val (t, y) = b.split('/', limit = 2)
        return if (s != t) null else harga["$s/$x/$y"] ?: harga["$s/$y/$x"]
    }

    // Isi harga bagi setiap tol pada laluan. dariMasuk = plaza masuk yang sudah dilalui sebelum laluan ini dikira.
    fun isi(h: List<DiLaluan>, dariMasuk: String? = null) {
        var masuk = dariMasuk
        var di: DiLaluan? = null
        for (x in h) {
            if (x.apa.jenis != 'T') continue
            x.kod = kod(x.apa)
            x.harga = null
            x.masuk = false
            if ('/' !in x.kod) {
                x.harga = x.kod.toDoubleOrNull()
                masuk = null
                continue
            }
            val m = masuk
            if (m != null && m.substringBefore('/') == x.kod.substringBefore('/')) {
                x.harga = antara(m, x.kod)
                if (x.harga != null) di?.masuk = true
                masuk = null
                di = null
            } else {
                masuk = x.kod
                di = x
            }
        }
    }

    companion object {
        fun rm(h: Double) = "RM " + String.format(java.util.Locale.US, "%.2f", h)
        fun jumlah(h: List<DiLaluan>): Double = h.sumOf { it.harga ?: 0.0 }

        // Plaza tol 3D sebagai poligon GeoJSON untuk lapisan fill-extrusion. Semua ukuran meter x skala;
        // x ke kanan arah perjalanan, y ke hadapan. Kereta melalui lorong tengah.
        fun plaza(lat: Double, lon: Double, arah: Double, skala: Double, buka: Boolean): String {
            val f = JSONArray()
            val c = cos(arah * PI / 180)
            val s = sin(arah * PI / 180)
            fun kotak(x1: Double, x2: Double, y1: Double, y2: Double, bawah: Double, atas: Double, warna: String, bumbung: Int = 0) {
                val t = JSONArray()
                for ((x, y) in listOf(x1 to y1, x2 to y1, x2 to y2, x1 to y2, x1 to y1)) {
                    val timur = (x * c + y * s) * skala
                    val utara = (y * c - x * s) * skala
                    t.put(JSONArray(listOf(lon + timur / (Geo.METER * cos(lat * PI / 180)), lat + utara / Geo.METER)))
                }
                f.put(JSONObject().put("type", "Feature").put("properties", JSONObject().put("w", warna).put("b", bawah * skala).put("t", atas * skala).put("bumbung", bumbung))
                    .put("geometry", JSONObject().put("type", "Polygon").put("coordinates", JSONArray().put(t))))
            }
            val l = 4.4                                    // lebar satu lorong dengan pulau
            val pulau = listOf(-2.5, -1.5, -0.5, 0.5, 1.5, 2.5).map { it * l }
            for (x in pulau) {
                kotak(x - 0.55, x + 0.55, -7.0, 7.0, 0.0, 0.25, "#b9bec8")
                kotak(x - 0.65, x + 0.65, -8.4, -7.0, 0.0, 1.0, "#f2b705")          // penghadang kuning
                kotak(x - 0.5, x + 0.5, -1.6, 1.4, 0.25, 1.2, "#e8ebf0")           // pondok
                kotak(x - 0.5, x + 0.5, -1.6, 1.4, 1.2, 2.1, "#27506e")
                kotak(x - 0.55, x + 0.55, -1.7, 1.5, 2.1, 2.35, "#f4f6f9")
                kotak(x - 0.16, x + 0.16, -3.6, -3.28, 0.25, 5.4, "#8f97a6")       // tiang
                kotak(x - 0.16, x + 0.16, 3.28, 3.6, 0.25, 5.4, "#8f97a6")
            }
            val h = 2.5 * l + 1.4
            // bumbung melengkung, lut sinar
            for (i in 0 until 7) {
                val y = -4.9 + i * 1.4
                val t = 5.4 + 0.5 * (1 - ((y + 0.7) / 4.9).let { it * it })
                kotak(-h, h, y, y + 1.4, t, t + 0.16, "#c3cbe0", 1)
            }
            // papan lampu setiap lorong: hijau
            for (i in -2..2) kotak(i * l - 0.9, i * l + 0.9, -5.1, -4.95, 4.85, 5.35, if (i == 0) "#27d17f" else "#1c8f63")
            // palang: merah putih; naik bila kereta dah dekat
            for (i in -2..2) {
                val x = (i + 0.5) * l - 0.6
                kotak(x - 0.15, x + 0.15, 1.9, 2.2, 0.25, 1.15, "#f2b705")
                for (k in 0 until 6) {
                    val w = if (k % 2 == 0) "#e0322d" else "#ffffff"
                    if (i == 0 && buka) kotak(x - 0.1, x + 0.1, 1.95, 2.15, 1.15 + k * 0.5, 1.65 + k * 0.5, w)
                    else kotak(x - (k + 1) * 0.5, x - k * 0.5, 1.95, 2.15, 0.95, 1.15, w)
                }
            }
            return JSONObject().put("type", "FeatureCollection").put("features", f).toString()
        }

        // Anak panah putih pada laluan di simpang: garis dan mata panah [lon,lat...]
        fun mataPanah(lat: Double, lon: Double, arah: Double, m: Double): String {
            val c = cos(arah * PI / 180)
            val s = sin(arah * PI / 180)
            val t = JSONArray()
            for ((x, y) in listOf(0.0 to m, 0.62 * m to -0.35 * m, -0.62 * m to -0.35 * m, 0.0 to m))
                t.put(JSONArray(listOf(lon + (x * c + y * s) / (Geo.METER * cos(lat * PI / 180)), lat + (y * c - x * s) / Geo.METER)))
            return JSONObject().put("type", "Feature").put("properties", JSONObject()).put("geometry", JSONObject().put("type", "Polygon").put("coordinates", JSONArray().put(t))).toString()
        }
    }
}
