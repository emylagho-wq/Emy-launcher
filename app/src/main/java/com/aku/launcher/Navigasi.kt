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
class Langkah(val mula: Double, val masaMula: Double, val jenis: String, val arah: String, val nama: String, val keluar: Int, val lorong: List<Lorong> = emptyList())

// Satu lorong sebelum simpang, dari kiri ke kanan. ikut = lorong yang patut diambil
class Lorong(val arah: String, val ikut: Boolean)

// trafik = masa sudah mengambil kira jem; lambat = saat yang hilang kerana jem; cabang = meter sebelum berpisah dari laluan asal
class Laluan(
    val lat: DoubleArray, val lon: DoubleArray, val langkah: List<Langkah>, val masa: Double, val tuju: Tempat,
    val jem: List<Jem> = emptyList(), val lambat: Double = 0.0, val trafik: Boolean = false, val tersekat: Boolean = false, val cabang: Double = 0.0
) {
    // Tol, R&R dan kamera sepanjang laluan; diisi oleh Jalan.isi
    @Volatile var perkara: List<DiLaluan> = emptyList()

    // Jalan yang paling panjang dilalui, untuk membezakan pilihan
    val melalui: String by lazy {
        langkah.zipWithNext().filter { it.first.nama.isNotBlank() }.groupBy({ it.first.nama }, { it.second.mula - it.first.mula }).maxByOrNull { it.value.sum() }?.key ?: ""
    }

    // Garis laluan antara dua jarak
    fun potong(dari: Double, ke: Double): Pair<DoubleArray, DoubleArray> {
        val a = titik(dari)
        val z = titik(ke)
        val i = kum.indices.filter { kum[it] > dari && kum[it] < ke }
        val la = DoubleArray(i.size + 2) { if (it == 0) a[0] else if (it == i.size + 1) z[0] else lat[i[it - 1]] }
        return la to DoubleArray(i.size + 2) { if (it == 0) a[1] else if (it == i.size + 1) z[1] else lon[i[it - 1]] }
    }

    val kum: DoubleArray = DoubleArray(lat.size)
    val jarak: Double get() = kum[kum.size - 1]

    // [lat, lon, arah] pada 'd' meter dari mula. Arah dilicinkan supaya kereta tak tersentak di setiap bucu.
    fun pada(d: Double): DoubleArray {
        val a = titik(d)
        val b = titik(d - 5)
        val c = titik(d + 9)
        return doubleArrayOf(a[0], a[1], if (Geo.jarak(b[0], b[1], c[0], c[1]) < 0.5) 0.0 else Geo.arah(b[0], b[1], c[0], c[1]))
    }

    private fun titik(d0: Double): DoubleArray {
        val d = d0.coerceIn(0.0, jarak)
        var i = kum.binarySearch(d).let { if (it < 0) -it - 2 else it }.coerceIn(0, kum.size - 2)
        while (i > 0 && kum[i + 1] <= kum[i]) i--
        val t = if (kum[i + 1] > kum[i]) (d - kum[i]) / (kum[i + 1] - kum[i]) else 0.0
        return doubleArrayOf(lat[i] + (lat[i + 1] - lat[i]) * t, lon[i] + (lon[i + 1] - lon[i]) * t)
    }

    init {
        for (i in 1 until kum.size) kum[i] = kum[i - 1] + Geo.jarak(lat[i - 1], lon[i - 1], lat[i], lon[i])
    }

    companion object {
        private fun lorong(st: JSONObject): List<Lorong> {
            val a = st.optJSONArray("intersections")?.optJSONObject(0)?.optJSONArray("lanes") ?: return emptyList()
            val arah = st.getJSONObject("maneuver").optString("modifier")
            return (0 until a.length()).map { a.getJSONObject(it) }.map { x ->
                val i = x.optJSONArray("indications").let { k -> (0 until (k?.length() ?: 0)).map { q -> k!!.getString(q) } }
                Lorong(if (arah in i) arah else i.firstOrNull { it != "none" } ?: "straight", x.optBoolean("valid"))
            }
        }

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
                lg.add(Langkah(kum, masa, m.getString("type"), m.optString("modifier"), nama, m.optInt("exit"), lorong(st)))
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

    private val iSeterus: Int get() = indeks(di)
    private fun indeks(d: Double) = laluan.langkah.indexOfFirst { it.jenis != "depart" && it.mula > d + 1 }.let { if (it < 0) laluan.langkah.size - 1 else it }
    val seterusnya: Langkah get() = laluan.langkah[iSeterus]
    val kemudian: Langkah? get() = laluan.langkah.getOrNull(iSeterus + 1)
    val keSeterusnya get() = max(0.0, seterusnya.mula - di)
    val bakiJarak get() = max(0.0, laluan.jarak - di)
    val bakiMasa: Double get() = asasMasa(di) * skala

    private fun asasMasa(d: Double): Double {
        val i = indeks(d)
        val b = laluan.langkah[i]
        val a = laluan.langkah[max(0, i - 1)]
        val t = if (b.mula > a.mula) (d - a.mula) / (b.mula - a.mula) else 0.0
        return max(0.0, laluan.masa - (a.masaMula + (b.masaMula - a.masaMula) * t))
    }

    // ===== Trafik =====

    var jem = laluan.jem
        private set
    private var skala = 1.0
    private val dahJem = ArrayList<Double>()

    // Trafik terkini bagi baki laluan yang bermula pada 'dari' meter
    fun kemasTrafik(baru: Laluan, dari: Double) {
        jem = baru.jem.map { Jem(it.dari + dari, it.ke + dari, it.lambat, it.tahap, it.tutup) }
        val a = asasMasa(dari)
        if (a > 1) skala = (baru.masa / a).coerceIn(0.2, 20.0)
    }

    val bakiLambat get() = jem.filter { it.ke > di }.sumOf { it.lambat * (it.ke - max(it.dari, di)) / (it.ke - it.dari) }

    // Jem seterusnya yang patut diberitahu
    fun jemDepan(jauh: Double = 20_000.0) = jem.firstOrNull { it.berat && it.ke > di + 100 && it.dari - di < jauh }

    // Amaran suara sekali bagi setiap jem, 2.5 km sebelum sampai
    fun sebutJem(): Sebutan? {
        val j = jemDepan(2500.0) ?: return null
        if (keSeterusnya < 400) return null         // jangan ganggu arahan belok
        if (dahJem.any { abs(it - j.ke) < 1500 }) return null
        dahJem.add(j.ke)
        val d = j.dari - di
        val depan = d > 150
        val klip = (if (depan) listOf(klipJarak(d)) else emptyList()) + if (j.tutup) "tutup" else "jem"
        val lambat = if (!j.tutup && j.lambat >= 60) ", about ${(j.lambat / 60).roundToInt()} minutes delay" else ""
        return Sebutan(klip, ((if (depan) jarakSebut(d) else "") + (if (j.tutup) "the road is closed" else "heavy traffic") + lambat).replaceFirstChar { it.uppercase() })
    }

    // ===== Tol, R&R dan kamera =====

    private val dahPerkara = HashSet<DiLaluan>()

    fun perkaraDepan(jenis: Char, jauh: Double) = laluan.perkara.firstOrNull { it.apa.jenis == jenis && it.di > di + 15 && it.di - di < jauh }

    // Plaza masuk lebuh raya yang sudah dilalui, supaya harga tol kekal betul bila laluan dikira semula
    fun tolMasuk(dulu: String?): String? {
        val x = laluan.perkara.lastOrNull { it.apa.jenis == 'T' && it.di < di } ?: return dulu
        return if (x.masuk) x.kod else null
    }

    // Sekali bagi setiap satu: tol dan R&R 2 km sebelum, kamera 500 m sebelum
    fun sebutPerkara(): Sebutan? {
        if (keSeterusnya < 350) return null         // jangan ganggu arahan belok
        for ((j, had) in listOf('K' to 500.0, 'T' to 2000.0, 'R' to 2000.0)) {
            val x = perkaraDepan(j, had) ?: continue
            if (!dahPerkara.add(x)) continue
            val d = x.di - di
            if (d < 80) continue
            return Sebutan(listOf(klipJarak(d), when (j) { 'K' -> "kamera"; 'T' -> "tol"; else -> "rnr" }),
                jarakSebut(d) + when (j) { 'K' -> "speed camera ahead"; 'T' -> "toll plaza"; else -> "rest area" })
        }
        return null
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
            val lorong = if (k == 1) Arahan.lorong(l) else null
            return Sebutan(
                (if (dekat) emptyList() else listOf(klipJarak(d))) + Arahan.klip(l) + listOfNotNull(lorong?.klip),
                ((if (dekat) "" else jarakSebut(d)) + Arahan.ayat(l) + if (lorong == null) "" else ". ${lorong.teks}").replaceFirstChar { it.uppercase() }
            )
        }
        return null
    }

    // m50..m950 setiap 50 m, k10..k20 setiap 100 m
    private fun klipJarak(d: Double) =
        if (d >= 950) "k${(d / 100).roundToInt().coerceIn(10, 20)}" else "m${(d / 50).roundToInt().coerceIn(1, 19) * 50}"

    private fun jarakSebut(d: Double) =
        if (d >= 950) String.format(java.util.Locale.US, "%.1f", d / 1000).removeSuffix(".0").let { "In $it kilometer${if (it == "1") "" else "s"}, " }
        else "In ${(d / 50).roundToInt().coerceAtLeast(1) * 50} meters, "
}

// Satu arahan: klip suara dalam app, dan ayat penuh untuk enjin suara player
class Sebutan(val klip: List<String>, val ayat: String)

// Lorong yang patut diambil. anggar = tiada data lorong, dikira daripada arah belok sahaja
class PanduLorong(val teks: String, val klip: String?, val anggar: Boolean)

object Arahan {
    fun lorong(l: Langkah): PanduLorong? {
        val n = l.lorong.size
        val i = l.lorong.indices.filter { l.lorong[it].ikut }
        if (n >= 2 && i.isNotEmpty()) {
            if (i.size == n) return null
            val k = i.size
            val rapat = i.last() - i.first() == k - 1
            return when {
                rapat && i.first() == 0 -> PanduLorong(if (k == 1) "Use the left lane" else "Use the left $k lanes", if (k == 1) "lorong_kiri" else if (k == 2) "lorong_kiri2" else null, false)
                rapat && i.last() == n - 1 -> PanduLorong(if (k == 1) "Use the right lane" else "Use the right $k lanes", if (k == 1) "lorong_kanan" else if (k == 2) "lorong_kanan2" else null, false)
                else -> PanduLorong(if (k == 1) "Use the middle lane" else "Use the middle lanes", "lorong_tengah", false)
            }
        }
        if (l.jenis == "merge" || l.jenis == "arrive" || l.jenis == "depart") return null
        val k = klip(l)
        // Pandu sebelah kiri: keluar pertama bulatan dari kiri, keluar ketiga dan seterusnya dari kanan
        val kiri = k.endsWith("_kiri") || k == "bulatan1"
        val kanan = k.endsWith("_kanan") || k == "pusing" || k.startsWith("bulatan") && l.keluar >= 3
        return if (kiri) PanduLorong("Keep to the left lane", "lorong_kiri", true) else if (kanan) PanduLorong("Keep to the right lane", "lorong_kanan", true) else null
    }

    // Simpang yang berbaloi ditunjukkan besar, dan jarak mula menunjukkannya
    fun simpang(l: Langkah) = l.jenis != "arrive" && l.jenis != "depart" && klip(l) != "terus"
    fun jarakSimpang(lajuKmj: Float) = if (lajuKmj > 70) 900.0 else if (lajuKmj > 45) 450.0 else 280.0

    fun ikonArah(a: String): Int = ikon(Langkah(0.0, 0.0, "turn", a, "", 0))

    // Waktu sampai, dibundarkan kepada 5 minit
    fun waktu(jam: Int, minit: Int): Sebutan {
        val m = ((jam * 60 + minit + 2) / 5 * 5) % 1440
        val j = (m / 60 + 11) % 12 + 1
        val petang = m >= 720
        return Sebutan(listOfNotNull("anggar", "j$j", if (m % 60 == 0) null else "t%02d".format(m % 60), if (petang) "pm" else "am"),
            "You should arrive around $j${if (m % 60 == 0) "" else ":%02d".format(m % 60)} ${if (petang) "PM" else "AM"}")
    }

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
        l.arah == "straight" || l.arah.isBlank() -> "Local road"
        else -> ayat(l).replaceFirstChar { it.uppercase() }
    }

    fun ayat(l: Langkah): String {
        val ke = if (l.nama.isBlank()) "" else " onto ${l.nama}"
        val kiri = l.arah.endsWith("left")
        val sisi = if (kiri) "left" else "right"
        return when {
            l.jenis == "arrive" -> "you will arrive at your destination"
            l.jenis.startsWith("round") || l.jenis == "rotary" ->
                if (l.keluar > 0) "at the roundabout, take the ${KE.getOrElse(l.keluar - 1) { "${l.keluar}th" }} exit$ke" else "enter the roundabout"
            l.arah == "uturn" -> "make a U-turn"
            !kiri && !l.arah.endsWith("right") -> "continue straight$ke"
            l.jenis == "off ramp" -> "take the exit on the $sisi$ke"
            l.jenis == "fork" || l.jenis == "merge" || l.arah.startsWith("slight") -> "keep $sisi$ke"
            else -> "turn $sisi$ke"
        }
    }

    private val KE = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth")
}
