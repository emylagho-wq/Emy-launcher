package com.aku.launcher

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

// Lekatkan kedudukan GPS pada jalan bila tiada navigasi. Tiada kebergantungan Android.
object Jejak {
    class Hasil(val lat: Double, val lon: Double, val arah: Double, val jauh: Double)

    // jalan: setiap garis = [lon, lat, lon, lat, ...]. arah null kalau tak diketahui.
    // dulu = kedudukan lekat sebelum ini: jalan yang sama diutamakan supaya kereta tak melompat ke jalan sebelah.
    fun lekat(lat: Double, lon: Double, arah: Double?, jalan: List<DoubleArray>, had: Double, dulu: Hasil? = null): Hasil? {
        val kx = Geo.METER * cos(lat * PI / 180)
        var baik: Hasil? = null
        var skor = Double.MAX_VALUE
        for (g in jalan) {
            val pilih = dulu?.let { d -> jarakGaris(g, d.lat, d.lon) < 4 } ?: false
            for (i in 0 until g.size / 2 - 1) {
                val x1 = (g[i * 2] - lon) * kx
                val y1 = (g[i * 2 + 1] - lat) * Geo.METER
                val dx = (g[i * 2 + 2] - g[i * 2]) * kx
                val dy = (g[i * 2 + 3] - g[i * 2 + 1]) * Geo.METER
                val p2 = dx * dx + dy * dy
                if (p2 < 1e-6) continue
                val t = (-(x1 * dx + y1 * dy) / p2).coerceIn(0.0, 1.0)
                val d = hypot(x1 + dx * t, y1 + dy * t)
                if (d > had) continue
                var r = Geo.arah(g[i * 2 + 1], g[i * 2], g[i * 2 + 3], g[i * 2 + 2])
                var s = d
                if (arah != null) {
                    if (abs(Geo.beza(arah, r)) > 90) r = (r + 180) % 360
                    val b = abs(Geo.beza(arah, r))
                    if (b > 50) continue       // jalan melintang
                    s += b * 0.25
                }
                if (pilih) s -= 6
                if (s < skor) {
                    skor = s
                    baik = Hasil((lat * Geo.METER + y1 + dy * t) / Geo.METER, lon + (x1 + dx * t) / kx, r, d)
                }
            }
        }
        return baik
    }

    private fun jarakGaris(g: DoubleArray, lat: Double, lon: Double): Double {
        val kx = Geo.METER * cos(lat * PI / 180)
        var j = Double.MAX_VALUE
        for (i in 0 until g.size / 2 - 1) {
            val x1 = (g[i * 2] - lon) * kx
            val y1 = (g[i * 2 + 1] - lat) * Geo.METER
            val dx = (g[i * 2 + 2] - g[i * 2]) * kx
            val dy = (g[i * 2 + 3] - g[i * 2 + 1]) * Geo.METER
            val t = (-(x1 * dx + y1 * dy) / max(1e-9, dx * dx + dy * dy)).coerceIn(0.0, 1.0)
            j = min(j, hypot(x1 + dx * t, y1 + dy * t))
        }
        return j
    }
}
