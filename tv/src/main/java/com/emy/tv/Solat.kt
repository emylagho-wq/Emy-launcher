package com.emy.tv

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

// Waktu solat dikira terus dalam TV (tak perlu internet).
// Parameter ikut kaedah JAKIM: Subuh 20°, Isyak 18°, Asar mazhab Syafie, serta ihtiyati.
object Solat {
    class Lokasi(val nama: String, val lat: Double, val lng: Double)

    val LOKASI = listOf(
        Lokasi("Kuala Lumpur", 3.1390, 101.6869),
        Lokasi("Shah Alam", 3.0733, 101.5185),
        Lokasi("Johor Bahru", 1.4927, 103.7414),
        Lokasi("Melaka", 2.1896, 102.2501),
        Lokasi("Seremban", 2.7297, 101.9381),
        Lokasi("Ipoh", 4.5975, 101.0901),
        Lokasi("George Town", 5.4141, 100.3288),
        Lokasi("Alor Setar", 6.1248, 100.3678),
        Lokasi("Kota Bharu", 6.1254, 102.2381),
        Lokasi("Kuala Terengganu", 5.3296, 103.1370),
        Lokasi("Kuantan", 3.8077, 103.3260),
        Lokasi("Kota Kinabalu", 5.9804, 116.0735),
        Lokasi("Kuching", 1.5533, 110.3592),
        Lokasi("Simpang Renggam", 1.8270, 103.3080),
        Lokasi("Kluang", 2.0251, 103.3328),
    )

    // Semua lokasi dalam Malaysia (UTC+8). Waktu solat sentiasa ikut zon ini,
    // walaupun zon waktu TV ditetapkan lain.
    val ZON: TimeZone = TimeZone.getTimeZone("Asia/Kuala_Lumpur")

    fun kalendar(): Calendar = Calendar.getInstance(ZON)

    // Lokasi asal untuk pemasangan baru (Simpang Renggam)
    const val ASAL = 13

    private val NAMA_MS = listOf("Subuh", "Syuruk", "Zohor", "Asar", "Maghrib", "Isyak")
    private val NAMA_EN = listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha")
    fun nama(i: Int) = if (B.en) NAMA_EN[i] else NAMA_MS[i]

    // Minit ihtiyati (berjaga-jaga) yang ditambah selepas kiraan astronomi
    private val IHTIYATI = doubleArrayOf(2.0, -2.0, 2.0, 2.0, 2.0, 2.0)

    /** Waktu hari ini dalam minit sejak tengah malam, waktu Malaysia. */
    fun kira(lok: Lokasi, tarikh: Calendar = kalendar()): IntArray {
        val y = tarikh.get(Calendar.YEAR)
        val m = tarikh.get(Calendar.MONTH) + 1
        val d = tarikh.get(Calendar.DAY_OF_MONTH)
        val zon = ZON.getOffset(tarikh.timeInMillis) / 3_600_000.0
        val jd = julian(y, m, d) - lok.lng / (15 * 24)
        val lat = lok.lat

        // Tekaan awal (jam), kemudian satu ulangan untuk ketepatan
        var t = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0)
        repeat(2) {
            val f = t.map { it / 24 }
            t = doubleArrayOf(
                masaSudut(jd, 20.0, f[0], lat, true),
                masaSudut(jd, 0.833, f[1], lat, true),
                tengahHari(jd, f[2]),
                masaAsar(jd, 1.0, f[3], lat),
                masaSudut(jd, 0.833, f[4], lat, false),
                masaSudut(jd, 18.0, f[5], lat, false),
            )
        }
        return IntArray(6) { i ->
            val jam = t[i] + zon - lok.lng / 15
            val minit = jam * 60 + IHTIYATI[i]
            (((minit.toInt()) % 1440) + 1440) % 1440
        }
    }

    fun format(minit: Int): String = "%02d:%02d".format(minit / 60, minit % 60)

    // ===== Astronomi (berdasarkan algoritma PrayTimes) =====

    private fun julian(y0: Int, m0: Int, d: Int): Double {
        var y = y0
        var m = m0
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    private fun rad(x: Double) = Math.toRadians(x)
    private fun deg(x: Double) = Math.toDegrees(x)
    private fun pusing(a: Double, b: Double) = a - b * floor(a / b)

    // Kembalikan (deklinasi, persamaan masa)
    private fun matahari(jd: Double): Pair<Double, Double> {
        val dd = jd - 2451545.0
        val g = pusing(357.529 + 0.98560028 * dd, 360.0)
        val q = pusing(280.459 + 0.98564736 * dd, 360.0)
        val l = pusing(q + 1.915 * sin(rad(g)) + 0.020 * sin(rad(2 * g)), 360.0)
        val e = 23.439 - 0.00000036 * dd
        val ra = pusing(deg(atan2(cos(rad(e)) * sin(rad(l)), cos(rad(l)))) / 15, 24.0)
        val dekl = deg(asin(sin(rad(e)) * sin(rad(l))))
        val eqt = q / 15 - ra
        return dekl to eqt
    }

    private fun tengahHari(jd: Double, t: Double): Double {
        val eqt = matahari(jd + t).second
        return pusing(12 - eqt, 24.0)
    }

    private fun masaSudut(jd: Double, sudut: Double, t: Double, lat: Double, sebelum: Boolean): Double {
        val dekl = matahari(jd + t).first
        val noon = tengahHari(jd, t)
        val x = (-sin(rad(sudut)) - sin(rad(dekl)) * sin(rad(lat))) / (cos(rad(dekl)) * cos(rad(lat)))
        val beza = deg(acos(x.coerceIn(-1.0, 1.0))) / 15
        return noon + if (sebelum) -beza else beza
    }

    private fun masaAsar(jd: Double, faktor: Double, t: Double, lat: Double): Double {
        val dekl = matahari(jd + t).first
        val sudut = -deg(atan(1 / (faktor + tan(rad(abs(lat - dekl))))))
        return masaSudut(jd, sudut, t, lat, false)
    }
}
