package com.aku.launcher

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

// Tol (T), R&R (R) dan kamera AES (K)
class Perkara(val jenis: Char, val lat: Double, val lon: Double, val ada: String, val nama: String) {
    val kemudahan get() = listOfNotNull("petrol".takeIf { 'p' in ada }, "food".takeIf { 'm' in ada }, "surau".takeIf { 's' in ada }).joinToString(", ")
}

class DiLaluan(val apa: Perkara, val di: Double) {
    var kod = ""                    // tol sahaja, diisi oleh Tol.isi
    var harga: Double? = null       // RM, null kalau tak diketahui
    var masuk = false               // plaza masuk: bayar di plaza keluar
}

// Seluruh Malaysia, terus dalam app (assets/jalan.txt, data OpenStreetMap). Dibuat oleh tools/jalan/jalan.py.
class Jalan(teks: String, private val tol: Tol? = null) {
    val semua: List<Perkara> = teks.lineSequence().map { it.split('\t') }.filter { it.size == 5 }.map { Perkara(it[0][0], it[1].toDouble(), it[2].toDouble(), it[3], it[4]) }.toList()

    // Satu plaza ada satu titik bagi setiap lorong: ambil satu sahaja
    val ringkas: List<Perkara> by lazy {
        val h = ArrayList<Perkara>()
        for (p in semua) if (h.none { it.jenis == p.jenis && abs(it.lat - p.lat) < 0.002 && Geo.jarak(it.lat, it.lon, p.lat, p.lon) < if (p.jenis == 'T') 200 else 40 }) h.add(p)
        h
    }

    fun dekat(jenis: Char, a: Double, o: Double, n: Int = 15) = ringkas.filter { it.jenis == jenis }.sortedBy { Geo.jarak(a, o, it.lat, it.lon) }.take(n)

    fun isi(l: Laluan, dariMasuk: String? = null) {
        val h = padaLaluan(l)
        tol?.isi(h, dariMasuk)
        l.perkara = h
    }

    fun padaLaluan(l: Laluan): List<DiLaluan> {
        val a1 = l.lat.min() - 0.003; val a2 = l.lat.max() + 0.003
        val o1 = l.lon.min() - 0.003; val o2 = l.lon.max() + 0.003
        val h = ArrayList<DiLaluan>()
        for (p in semua) {
            if (p.lat < a1 || p.lat > a2 || p.lon < o1 || p.lon > o2) continue
            val (jauh, di, kiri) = hampir(l, p) ?: continue
            // R&R hanya boleh dimasuki dari sebelah kiri jalan. Tol dan kamera mesti betul-betul pada laluan.
            if (if (p.jenis == 'R') jauh < 20 || kiri > 0 && jauh < 200 else jauh < 16) h.add(DiLaluan(p, di))
        }
        h.sortBy { it.di }
        val r = ArrayList<DiLaluan>()
        for (x in h) if (r.none { it.apa.jenis == x.apa.jenis && x.di - it.di < if (x.apa.jenis == 'K') 150 else 500 }) r.add(x)
        return r
    }

    // [jarak, meter pada laluan, 1 kalau di kiri]
    private fun hampir(l: Laluan, p: Perkara): Triple<Double, Double, Int>? {
        val kx = Geo.METER * cos(p.lat * PI / 180)
        var baik = 200.0
        var hasil: Triple<Double, Double, Int>? = null
        for (i in 0 until l.lat.size - 1) {
            val x = (l.lon[i] - p.lon) * kx
            val y = (l.lat[i] - p.lat) * Geo.METER
            val had = baik + l.kum[i + 1] - l.kum[i]
            if (abs(x) > had || abs(y) > had) continue
            val dx = (l.lon[i + 1] - l.lon[i]) * kx
            val dy = (l.lat[i + 1] - l.lat[i]) * Geo.METER
            val t = (-(x * dx + y * dy) / maxOf(1e-9, dx * dx + dy * dy)).coerceIn(0.0, 1.0)
            val d = hypot(x + dx * t, y + dy * t)
            if (d < baik) {
                baik = d
                hasil = Triple(d, l.kum[i] + (l.kum[i + 1] - l.kum[i]) * t, if (-dx * y + dy * x > 0) 1 else -1)
            }
        }
        return hasil
    }

    fun geojson(): String {
        val f = JSONArray()
        for (p in ringkas) f.put(JSONObject().put("type", "Feature")
            .put("properties", JSONObject().put("i", "j-${p.jenis}").put("nama", if (p.jenis == 'K') p.ada.let { if (it.isBlank()) "" else "$it km/h" } else p.nama).put("t", if (p.jenis == 'K') 1 else 0))
            .put("geometry", JSONObject().put("type", "Point").put("coordinates", JSONArray(listOf(p.lon, p.lat)))))
        return JSONObject().put("type", "FeatureCollection").put("features", f).toString()
    }
}
