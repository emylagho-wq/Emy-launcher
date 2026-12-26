package com.aku.launcher

import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object Geo {
    const val METER = 111_320.0
    fun jarak(a1: Double, o1: Double, a2: Double, o2: Double) = hypot((a2 - a1) * METER, (o2 - o1) * METER * cos(a1 * PI / 180))
    fun arah(a1: Double, o1: Double, a2: Double, o2: Double): Double =
        (atan2((o2 - o1) * cos(a1 * PI / 180), a2 - a1) * 180 / PI + 360) % 360

    fun beza(a: Double, b: Double): Double = ((b - a) % 360 + 540) % 360 - 180

    fun teks(m: Double): String = when {
        m < 10 -> "0 m"
        m < 1000 -> "${(m / 10).roundToInt() * 10} m"
        m < 10_000 -> String.format(java.util.Locale.US, "%.1f km", m / 1000)
        else -> "${(m / 1000).roundToInt()} km"
    }

    fun masa(saat: Double): String {
        val m = max(1, (saat / 60).roundToInt())
        return if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"
    }
}

// Satu manuver. mula = jarak dari permulaan laluan (meter)
class Langkah(val mula: Double, val masaMula: Double, val jenis: String, val arah: String, val nama: String, val keluar: Int)

class Laluan(val lat: DoubleArray, val lon: DoubleArray, val langkah: List<Langkah>, val masa: Double, val tuju: Tempat) {
    val kum: DoubleArray = DoubleArray(lat.size)
    val jarak: Double get() = kum[kum.size - 1]

    init {
        for (i in 1 until kum.size) kum[i] = kum[i - 1] + Geo.jarak(lat[i - 1], lon[i - 1], lat[i], lon[i])
    }

    companion object {
        fun dariOsrm(j: JSONObject, tuju: Tempat): Laluan {
            val r = j.getJSONArray("routes").getJSONObject(0)
            val s = r.getJSONArray("legs").getJSONObject(0).getJSONArray("steps")
            val la = ArrayList<Double>()
            val lo = ArrayList<Double>()
            val lg = ArrayList<Langkah>()
            var kum = 0.0
            var masa = 0.0
            for (i in 0 until s.length()) {
                val st = s.getJSONObject(i)
                val m = st.getJSONObject("maneuver")
                val g = st.getJSONObject("geometry").getJSONArray("coordinates")
                val nama = st.optString("name").ifBlank { st.optString("ref") }.ifBlank { st.optString("destinations") }
                lg.add(Langkah(kum, masa, m.getString("type"), m.optString("modifier"), nama, m.optInt("exit")))
                for (k in 0 until g.length()) {
                    val o = g.getJSONArray(k).getDouble(0)
                    val a = g.getJSONArray(k).getDouble(1)
                    if (la.isNotEmpty()) {
                        val d = Geo.jarak(la.last(), lo.last(), a, o)
                        if (d < 0.05) continue
                        kum += d
                    }
                    la.add(a)
                    lo.add(o)
                }
                masa += st.getDouble("duration")
            }
            if (la.size == 1) {
                la.add(la[0] + 1e-6)
                lo.add(lo[0])
            }
            return Laluan(la.toDoubleArray(), lo.toDoubleArray(), lg, masa, tuju)
        }
    }
}

// Otak navigasi: letak kereta pada laluan, kira manuver seterusnya, dan tahu bila tersesat.
// Tiada kebergantungan Android supaya mudah diuji.
class Navigasi(val laluan: Laluan) {
    var di = 0.0            // meter dari mula
        private set
    var lat = laluan.lat[0]
        private set
    var lon = laluan.lon[0]
        private set
    var arahJalan = 0.0
        private set
    var luar = 0.0          // jarak kereta dari laluan
        private set
    var sesat = false
        private set
    var sampai = false
        private set
    private var kiraSesat = 0
    private var seg = 0
    private val dahSebut = HashSet<Int>()

    private val iSeterus: Int
        get() = laluan.langkah.indexOfFirst { it.jenis != "depart" && it.mula > di + 1 }.let { if (it < 0) laluan.langkah.size - 1 else it }
    val seterusnya: Langkah get() = laluan.langkah[iSeterus]
    val kemudian: Langkah? get() = laluan.langkah.getOrNull(iSeterus + 1)
    val keSeterusnya get() = max(0.0, seterusnya.mula - di)
    val bakiJarak get() = max(0.0, laluan.jarak - di)
    val bakiMasa: Double
        get() {
            val i = iSeterus
            val b = laluan.langkah[i]
            val a = laluan.langkah[max(0, i - 1)]
            val t = if (b.mula > a.mula) (di - a.mula) / (b.mula - a.mula) else 0.0
            return max(0.0, laluan.masa - (a.masaMula + (b.masaMula - a.masaMula) * t))
        }

    fun kemas(a: Double, o: Double, arah: Float?, ketepatan: Float) {
        val dekat = cari(a, o, arah, di - 60, di + 900)
        val hasil = if (dekat == null || dekat[0] > 60) cari(a, o, arah, 0.0, laluan.jarak) ?: dekat else dekat
        if (hasil == null) return
        val had = max(45.0, min(ketepatan.toDouble() * 1.5, 90.0))
        luar = hasil[0]
        if (luar > had) {
            kiraSesat++
        } else {
            kiraSesat = 0
            seg = hasil[2].toInt()
            di = laluan.kum[seg] + (laluan.kum[seg + 1] - laluan.kum[seg]) * hasil[1]
            lat = laluan.lat[seg] + (laluan.lat[seg + 1] - laluan.lat[seg]) * hasil[1]
            lon = laluan.lon[seg] + (laluan.lon[seg + 1] - laluan.lon[seg]) * hasil[1]
            arahJalan = Geo.arah(laluan.lat[seg], laluan.lon[seg], laluan.lat[seg + 1], laluan.lon[seg + 1])
        }
        sesat = kiraSesat >= 3
        if (bakiJarak < 25 || Geo.jarak(a, o, laluan.tuju.lat, laluan.tuju.lon) < 25) sampai = true
    }

    // [jarak, t, segmen] paling hampir; arah bertentangan dikenakan penalti
    private fun cari(a: Double, o: Double, arah: Float?, dari: Double, ke: Double): DoubleArray? {
        val kx = Geo.METER * cos(a * PI / 180)
        var baik: DoubleArray? = null
        var skor = Double.MAX_VALUE
        for (i in 0 until laluan.lat.size - 1) {
            if (laluan.kum[i + 1] < dari || laluan.kum[i] > ke) continue
            val x1 = (laluan.lon[i] - o) * kx
            val y1 = (laluan.lat[i] - a) * Geo.METER
            val dx = (laluan.lon[i + 1] - laluan.lon[i]) * kx
            val dy = (laluan.lat[i + 1] - laluan.lat[i]) * Geo.METER
            val t = (-(x1 * dx + y1 * dy) / max(1e-9, dx * dx + dy * dy)).coerceIn(0.0, 1.0)
            val d = hypot(x1 + dx * t, y1 + dy * t)
            var s = d
            if (arah != null) {
                val b = abs(Geo.beza(arah.toDouble(), Geo.arah(laluan.lat[i], laluan.lon[i], laluan.lat[i + 1], laluan.lon[i + 1])))
                if (b > 100) s += 40
            }
            if (s < skor) {
                skor = s
                baik = doubleArrayOf(if (s > d) s else d, t, i.toDouble())
            }
        }
        return baik
    }

    // Laluan yang belum dilalui, untuk dilukis
    fun baki(): Pair<DoubleArray, DoubleArray> {
        val n = laluan.lat.size - seg
        return DoubleArray(n) { if (it == 0) lat else laluan.lat[seg + it] } to DoubleArray(n) { if (it == 0) lon else laluan.lon[seg + it] }
    }

    // Bahagian yang sudah dilalui, bermula dari titik 'dari'
    fun lepas(dari: Int): Pair<DoubleArray, DoubleArray> {
        val d = dari.coerceIn(0, seg)
        val n = seg - d + 2
        return DoubleArray(n) { if (it == n - 1) lat else laluan.lat[d + it] } to DoubleArray(n) { if (it == n - 1) lon else laluan.lon[d + it] }
    }

    // Titik laluan kira-kira 'm' meter di belakang kereta
    fun titikBelakang(m: Double): Int {
        var i = seg
        while (i > 0 && di - laluan.kum[i] < m) i--
        return i
    }

    // Arahan suara bila cukup dekat; null kalau belum masanya
    fun sebut(lajuKmj: Float): Sebutan? {
        val i = iSeterus
        val l = laluan.langkah[i]
        val d = keSeterusnya
        val had = if (lajuKmj > 70) intArrayOf(2000, 600, 200) else intArrayOf(800, 300, 70)
        for (k in 2 downTo 0) {
            if (d > had[k]) continue
            if (!dahSebut.add(i * 3 + k)) return null
            for (q in 0 until k) dahSebut.add(i * 3 + q)
            val dekat = k == 2
            return Sebutan(
                (if (dekat) emptyList() else listOf(klipJarak(d))) + Arahan.klip(l),
                (if (dekat) "" else jarakSebut(d, true)) + Arahan.ayat(l, true),
                (if (dekat) "" else jarakSebut(d, false)) + Arahan.ayat(l, false)
            )
        }
        return null
    }

    // m50..m950 setiap 50 m, k10..k20 setiap 100 m
    private fun klipJarak(d: Double) =
        if (d >= 950) "k${(d / 100).roundToInt().coerceIn(10, 20)}" else "m${(d / 50).roundToInt().coerceIn(1, 19) * 50}"

    private fun jarakSebut(d: Double, melayu: Boolean): String {
        val km = d >= 950
        val n = if (km) String.format(java.util.Locale.US, "%.1f", d / 1000).removeSuffix(".0") else "${(d / 50).roundToInt().coerceAtLeast(1) * 50}"
        val u = if (km) (if (melayu) "kilometer" else "kilometres") else (if (melayu) "meter" else "metres")
        return if (melayu) "Dalam $n $u, " else "In $n $u, "
    }
}

// Satu arahan: klip suara dalam app, dan ayat penuh untuk enjin suara player
class Sebutan(val klip: List<String>, val ms: String, val en: String)

object Arahan {
    fun klip(l: Langkah): String {
        val kiri = l.arah.endsWith("left")
        val sisi = if (kiri) "kiri" else "kanan"
        return when {
            l.jenis == "arrive" -> "tiba"
            l.jenis.startsWith("round") || l.jenis == "rotary" -> if (l.keluar in 1..8) "bulatan${l.keluar}" else "bulatan"
            l.arah == "uturn" -> "pusing"
            !kiri && !l.arah.endsWith("right") -> "terus"
            l.jenis == "off ramp" -> "susur_$sisi"
            l.jenis == "fork" || l.jenis == "merge" || l.arah.startsWith("slight") -> "ikut_$sisi"
            else -> "belok_$sisi"
        }
    }

    fun ikon(l: Langkah): Int = when {
        l.jenis == "arrive" -> R.drawable.ic_bendera
        l.jenis == "roundabout" || l.jenis == "rotary" || l.jenis == "roundabout turn" -> R.drawable.ic_m_bulatan
        l.arah == "uturn" -> R.drawable.ic_m_upusing
        l.arah == "slight left" -> R.drawable.ic_m_skiri
        l.arah == "slight right" -> R.drawable.ic_m_skanan
        l.arah.endsWith("left") -> R.drawable.ic_m_kiri
        l.arah.endsWith("right") -> R.drawable.ic_m_kanan
        l.jenis == "fork" -> R.drawable.ic_m_simpang
        l.jenis == "merge" -> R.drawable.ic_m_gabung
        else -> R.drawable.ic_m_terus
    }

    // Teks pendek pada kad
    fun jalan(l: Langkah): String = when {
        l.jenis == "arrive" -> "Destination"
        l.jenis.startsWith("round") || l.jenis == "rotary" -> (if (l.keluar > 0) "Exit ${l.keluar}" else "Roundabout") + if (l.nama.isNotBlank()) " · ${l.nama}" else ""
        l.nama.isNotBlank() -> l.nama
        else -> "Local road"
    }

    fun ayat(l: Langkah, melayu: Boolean): String {
        val ke = if (l.nama.isBlank()) "" else if (melayu) " ke ${l.nama}" else " onto ${l.nama}"
        val kiri = l.arah.endsWith("left")
        val sisi = if (melayu) (if (kiri) "kiri" else "kanan") else (if (kiri) "left" else "right")
        val terus = !kiri && !l.arah.endsWith("right")
        return if (melayu) when {
            l.jenis == "arrive" -> "anda akan sampai ke destinasi"
            l.jenis.startsWith("round") || l.jenis == "rotary" -> if (l.keluar > 0) "di bulatan, ambil simpang ke ${bilangan(l.keluar)}$ke" else "masuk bulatan"
            l.arah == "uturn" -> "buat pusingan U"
            terus -> "jalan terus$ke"
            l.jenis == "off ramp" -> "ambil susur keluar di sebelah $sisi$ke"
            l.jenis == "fork" || l.jenis == "merge" || l.arah.startsWith("slight") -> "ikut $sisi$ke"
            else -> "belok $sisi$ke"
        } else when {
            l.jenis == "arrive" -> "you will arrive at your destination"
            l.jenis.startsWith("round") || l.jenis == "rotary" -> if (l.keluar > 0) "at the roundabout, take exit ${l.keluar}$ke" else "enter the roundabout"
            l.arah == "uturn" -> "make a U turn"
            terus -> "continue straight$ke"
            l.jenis == "off ramp" -> "take the exit on the $sisi$ke"
            l.jenis == "fork" || l.jenis == "merge" || l.arah.startsWith("slight") -> "keep $sisi$ke"
            else -> "turn $sisi$ke"
        }
    }

    private fun bilangan(n: Int) = listOf("satu", "dua", "tiga", "empat", "lima", "enam", "tujuh", "lapan").getOrElse(n - 1) { "$n" }
}
