package com.aku.launcher

import org.json.JSONObject

// Tahu bila kereta diparkir, dari GPS sahaja. Tiada kebergantungan Android supaya mudah diuji.
class PengesanParkir(private val tunggu: Long = 240_000L) {
    class Titik(val lat: Double, val lon: Double)

    private var diam: Titik? = null         // tempat mula berhenti
    private var diamSejak = 0L
    private var dahGerak = false            // mesti memandu dulu sebelum boleh dikira parkir
    private var akhir: Titik? = null
    private var masaAkhir = 0L

    // Pulangkan tempat parkir bila kereta sudah diam cukup lama; sekali sahaja bagi setiap perjalanan
    fun lokasi(ms: Long, lat: Double, lon: Double, lajuKmj: Float, tepat: Float): Titik? {
        if (tepat > 60) return null
        val t = Titik(lat, lon)
        akhir = t
        masaAkhir = ms
        val d = diam
        if (lajuKmj > 8 || d == null || Geo.jarak(d.lat, d.lon, lat, lon) > 45) {
            if (lajuKmj > 8) dahGerak = true
            diam = t
            diamSejak = ms
            return null
        }
        return if (ms - diamSejak >= tunggu) parkir() else null
    }

    // Kunci dimatikan (skrin atau kuasa terputus): tak perlu tunggu
    fun kunciMati(ms: Long): Titik? {
        val d = diam ?: return null
        // baru sahaja laju: skrin dimatikan semasa memandu, bukan parkir
        return if (ms - diamSejak < 1500 && ms - masaAkhir < 3000) null else { diam = akhir ?: d; parkir() }
    }

    private fun parkir(): Titik? {
        if (!dahGerak) return null
        dahGerak = false
        return diam
    }
}

// Tempat parkir terakhir yang disimpan
class RekodParkir(val lat: Double, val lon: Double, val dekat: String, val masa: Long) {
    fun json() = JSONObject().put("y", lat).put("x", lon).put("d", dekat).put("t", masa).toString()

    fun pautan() = String.format(java.util.Locale.US, "https://maps.google.com/?q=%.6f,%.6f", lat, lon)
    fun mesej(waktu: String) = "Kereta parking di sini${if (dekat.isBlank()) "" else " (dekat $dekat)"}, $waktu\n${pautan()}"

    companion object {
        fun dari(s: String?): RekodParkir? = runCatching { JSONObject(s!!).let { RekodParkir(it.getDouble("y"), it.getDouble("x"), it.optString("d"), it.getLong("t")) } }.getOrNull()

        // 012-345 6789 -> 60123456789
        fun nombor(s: String): String? {
            val d = s.filter { it.isDigit() }
            val n = if (d.startsWith("00")) d.drop(2) else if (d.startsWith("0")) "6$d" else d
            return n.takeIf { it.length in 10..15 }
        }
    }
}
