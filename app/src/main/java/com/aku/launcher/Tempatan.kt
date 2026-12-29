package com.aku.launcher

import android.content.Context
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.zip.Inflater
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln

// Urutan mesti sama dengan JENIS dalam tools/tempat/tempat.py
enum class Jenis(val nama: String, val ikon: String, vararg kata: String) {
    LAIN("Place", "p-lain"),
    MINYAK("Petrol", "p-minyak", "petrol", "minyak", "stesen minyak", "gas station", "pam minyak"),
    MASJID("Mosque", "p-masjid", "masjid", "surau", "mosque"),
    MAKAN("Food", "p-makan", "makan", "food", "restoran", "restaurant", "kedai makan", "makanan", "gerai", "mamak"),
    KOPI("Cafe", "p-kopi", "kopi", "cafe", "kafe", "coffee", "kopitiam", "kedai kopi"),
    RUNCIT("Grocery", "p-kedai", "kedai runcit", "runcit", "grocery", "supermarket", "pasaraya", "pasar raya", "pasar", "market", "mini market", "mart", "mall", "kedai", "shop", "shops", "store"),
    KEDAI("Shop", "p-kedai", "kedai", "shop", "shops", "store"),
    KERETA("Car service", "p-lain", "bengkel", "workshop", "tayar", "tyre", "bengkel kereta", "kedai tayar", "car service"),
    PARKIR("Parking", "p-parkir", "parking", "parkir"),
    EV("EV charging", "p-ev", "ev", "ev charging", "charging"),
    KLINIK("Clinic", "p-hospital", "klinik", "clinic", "hospital", "doktor", "doctor", "klinik gigi"),
    FARMASI("Pharmacy", "p-hospital", "farmasi", "pharmacy", "kedai ubat"),
    BANK("Bank", "p-bank", "bank", "atm"),
    HOTEL("Hotel", "p-hotel", "hotel", "homestay", "resort"),
    SEKOLAH("School", "p-sekolah", "sekolah", "school"),
    KERAJAAN("Office", "p-lain"),
    CANTIK("Beauty", "p-lain", "salon", "gunting rambut", "kedai gunting", "barber", "spa"),
    IBADAT("Worship", "p-lain"),
    SUKAN("Leisure", "p-lain", "gym", "taman"),
    KENDERAAN("Transport", "p-lain"),
    DOBI("Laundry", "p-lain", "dobi", "laundry"),
    KERJA("Business", "p-lain");

    val kata = kata.map { Tempatan.ringkas(it) }
}

class Titik(val nama: String, val kawasan: String, val lat: Double, val lon: Double, val jenis: Jenis, val yakin: Float, val jenama: Boolean = false)

// Hampir sejuta tempat di Malaysia, Singapura dan Brunei, terus dalam app (assets/tempat.dat). Tak perlu internet.
// Panggil dari utas latar sahaja. baca(mula, saiz) memulangkan bait fail.
class Tempatan(private val baca: (Long, Int) -> ByteArray) {

    private class Petak(val teks: String, val cari: String, val n: Int, val data: ByteBuffer, val kawasan: List<String>, mulaNama: Int, val kawasanCari: List<String>) {
        // permulaan setiap nama dalam teks
        val baris: IntArray by lazy(LazyThreadSafetyMode.NONE) {
            var m = mulaNama
            IntArray(n) { val a = m; m = teks.indexOf('\n', m) + 1; a }
        }
    }

    private val kunci: IntArray
    private val mula: IntArray
    private val saiz: IntArray
    private val simpanan = object : LinkedHashMap<Int, Petak>(16, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Int, Petak>) = size > 12
    }

    init {
        val k = ByteBuffer.wrap(baca(0, 8)).order(ByteOrder.LITTLE_ENDIAN)
        require(k.int == 0x31504D54) { "tempat.dat" }
        val n = k.int
        val b = ByteBuffer.wrap(baca(8, n * 12)).order(ByteOrder.LITTLE_ENDIAN)
        kunci = IntArray(n)
        mula = IntArray(n)
        saiz = IntArray(n)
        for (i in 0 until n) {
            kunci[i] = b.int
            mula[i] = b.int
            saiz[i] = b.int
        }
    }

    @Synchronized
    private fun petak(i: Int, simpan: Boolean): Petak = simpanan[i] ?: run {
        val f = Inflater(true)
        f.setInput(baca(mula[i].toLong(), saiz[i]) + 0)
        var d = ByteArray(saiz[i] * 4)
        var n = 0
        while (!f.finished()) {
            if (n == d.size) d = d.copyOf(n * 2)
            val r = f.inflate(d, n, d.size - n)
            if (r == 0 && (f.needsInput() || f.needsDictionary())) break
            n += r
        }
        f.end()
        val b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN)
        val bil = b.short.toInt() and 0xFFFF
        val p = 2 + bil * 7
        val teks = String(d, p + 1, n - p - 1, Charsets.UTF_8)
        val nk = d[p].toInt() and 0xFF
        val kw = ArrayList<String>(nk)
        var m = 0
        repeat(nk) { val h = teks.indexOf('\n', m); kw.add(teks.substring(m, h)); m = h + 1 }
        Petak(teks, ringkas(teks.substring(m)), bil, b, kw, m, kw.map { ringkas(it) }).also { if (simpan) simpanan[i] = it }
    }

    private fun lat(i: Int, p: Petak, j: Int) = LAT + (kunci[i] / 4096 + (p.data.getShort(2 + j * 7).toInt() and 0xFFFF) / 65535.0) * SISI
    private fun lon(i: Int, p: Petak, j: Int) = LON + (kunci[i] % 4096 + (p.data.getShort(4 + j * 7).toInt() and 0xFFFF) / 65535.0) * SISI
    private fun jenis(p: Petak, j: Int) = Jenis.entries.getOrElse(p.data.get(6 + j * 7).toInt()) { Jenis.LAIN }
    private fun yakin(p: Petak, j: Int) = (p.data.get(7 + j * 7).toInt() and 0x7F) / 100f
    private fun jenama(p: Petak, j: Int) = p.data.get(7 + j * 7) < 0        // bit atas: kedai rangkaian (KK Mart, ZUS...)
    private fun kawasan(p: Petak, j: Int) = p.data.get(8 + j * 7).toInt() and 0xFF

    private fun titik(i: Int, p: Petak, j: Int): Titik {
        val m = p.baris[j]
        return Titik(p.teks.substring(m, if (j + 1 < p.n) p.baris[j + 1] - 1 else p.teks.length), p.kawasan.getOrElse(kawasan(p, j)) { "" }, lat(i, p, j), lon(i, p, j), jenis(p, j), yakin(p, j), jenama(p, j))
    }

    // Jarak dari titik ke tepi petak terdekat (km)
    private fun jauhPetak(i: Int, la: Double, lo: Double): Double {
        val a = LAT + kunci[i] / 4096 * SISI
        val o = LON + kunci[i] % 4096 * SISI
        val dy = maxOf(a - la, la - a - SISI, 0.0)
        val dx = maxOf(o - lo, lo - o - SISI, 0.0)
        return hypot(dy, dx) * 111.32
    }

    fun ada(la: Double, lo: Double): Boolean = kunci.indices.any { jauhPetak(it, la, lo) < 1.0 }

    private fun dalam(la: Double, lo: Double, km: Double) = kunci.indices.filter { jauhPetak(it, la, lo) <= km }

    // Tempat untuk dilukis di peta: yang paling dipercayai dan dekat dahulu
    fun sekitar(la: Double, lo: Double, km: Double, had: Int): List<Titik> {
        class S(val i: Int, val p: Petak, val j: Int, val s: Double)
        val h = ArrayList<S>()
        for (i in dalam(la, lo, km)) {
            val p = petak(i, true)
            for (j in 0 until p.n) {
                val y = yakin(p, j)
                if (!jenama(p, j) && (y < 0.5f || jenis(p, j) == Jenis.KERJA || jenis(p, j) == Jenis.LAIN)) continue
                val d = Geo.jarak(la, lo, lat(i, p, j), lon(i, p, j)) / 1000
                if (d <= km) h.add(S(i, p, j, d * 0.5 - y - if (jenama(p, j)) 2.0 else 0.0))
            }
        }
        h.sortBy { it.s }
        return h.take(had).map { titik(it.i, it.p, it.j) }
    }

    // Jenis tertentu, paling dekat dahulu. Jejari dibesarkan sampai cukup.
    fun berdekatan(j: Set<Jenis>, la: Double, lo: Double): List<Titik> {
        for (km in doubleArrayOf(3.0, 10.0, 30.0)) {
            val h = ArrayList<Titik>()
            for (i in dalam(la, lo, km)) {
                val p = petak(i, true)
                for (k in 0 until p.n) if (jenis(p, k) in j && (yakin(p, k) >= 0.35f || jenama(p, k)) && Geo.jarak(la, lo, lat(i, p, k), lon(i, p, k)) <= km * 1000) h.add(titik(i, p, k))
            }
            if (h.size >= 5 || km == 30.0) return h.sortedBy { Geo.jarak(la, lo, it.lat, it.lon) }.take(30)
        }
        return emptyList()
    }

    // Carian nama atau jenis. Bermula dari petak paling dekat dan berhenti bila sudah cukup, atau bila batal().
    fun cari(q: String, la: Double, lo: Double, batal: () -> Boolean = { false }): List<Pair<Titik, Double>> {
        val s = Soalan(q)
        if (s.kosong) return emptyList()
        val susun = kunci.indices.map { it to jauhPetak(it, la, lo) }.sortedBy { it.second }
        val h = ArrayList<Pair<Titik, Double>>()
        val had = System.nanoTime() + 2_500_000_000L      // player perlahan: yang jauh diserah kepada carian internet
        for ((i, km) in susun) {
            if (batal()) return emptyList()
            if (km > 25 && System.nanoTime() > had) break
            if (h.size >= 25 && km > 12 || h.size >= 8 && km > 60) break
            val p = petak(i, km < 6)
            var m = 0
            for (j in 0 until p.n) {
                val e = p.cari.indexOf('\n', m).let { if (it < 0) p.cari.length else it }
                val n = s.nilai(p.cari, m, e, jenis(p, j)) { p.kawasanCari.getOrElse(kawasan(p, j)) { "" } }
                if (n != null) {
                    val d = Geo.jarak(la, lo, lat(i, p, j), lon(i, p, j)) / 1000
                    h.add(titik(i, p, j) to ln(1 + d) + n - yakin(p, j) * 0.4 - if (jenama(p, j)) 0.15 else 0.0)
                }
                m = e + 1
            }
        }
        return h.sortedBy { it.second }.take(25)
    }

    // Soalan yang sudah dipecahkan. nilai(): 0 = tepat, lebih besar = kurang tepat, null = tak padan
    class Soalan(q: String) {
        private val penuh = ringkas(q).split(' ').filter { it.isNotEmpty() && it !in ABAI }.joinToString(" ")
        private val kata = penuh.split(' ').filter { it.isNotEmpty() }
        private val jenisKata = kata.map { k -> Jenis.entries.filter { k in it.kata }.toSet() }
        private val jenisPenuh = Jenis.entries.filter { penuh in it.kata }.toSet()
        val umum get() = jenisPenuh.isNotEmpty()     // "kedai", "klinik", "kedai makan"
        val kosong get() = kata.isEmpty()

        fun nilai(t: String, a: Int, b: Int, j: Jenis, kawasan: () -> String): Double? {
            if (umum && j in jenisPenuh) return 0.0
            var teruk = 0.0
            var dalamNama = 0
            for ((i, k) in kata.withIndex()) {
                val m = t.indexOf(k, a).let { if (it < 0 || it + k.length > b) -1 else it }
                if (m >= 0) {
                    dalamNama++
                    teruk += if (m == a || t[m - 1] == ' ') 0.0 else if (k.length < 4) return null else 0.8
                } else if (j in jenisKata[i]) teruk += 0.5
                else if (k.length > 2 && kawasan().contains(k)) teruk += 0.2
                else return null
            }
            if (umum) return teruk
            if (dalamNama == 0) return 1.0 + teruk
            val awal = t.startsWith(penuh, a) && a + penuh.length <= b
            return teruk + if (awal && a + penuh.length == b) 0.0 else if (awal) 0.4 else 0.8
        }

        fun nilai(nama: String): Double? = ringkas(nama).let { nilai(it, 0, it.length, Jenis.LAIN) { "" } }
    }

    companion object {
        private const val LAT = 0.8
        private const val LON = 99.5
        private const val SISI = 0.05
        private val ABAI = setOf("dekat", "terdekat", "berdekatan", "near", "nearby", "nearest", "me", "sini", "di", "the", "cari", "ke")

        // Huruf kecil, huruf berganda jadi satu (Renggam = Rengam), tanda baca dibuang. Baris baru kekal.
        fun ringkas(s: String): String {
            val b = StringBuilder(s.length)
            var akhir = '\n'
            var vokal = false       // "KLCC" bukan "KLC": huruf berganda digabung hanya selepas ada vokal
            for (c0 in s) {
                val c = when {
                    c0 == '\n' -> c0
                    c0 == '\'' || c0 == '’' || c0 == '.' -> continue
                    c0.isLetterOrDigit() -> c0.lowercaseChar()
                    else -> ' '
                }
                if (c == ' ' && (akhir == ' ' || akhir == '\n') || c == akhir && vokal && c.isLetter()) continue
                if (c == '\n' && akhir == ' ') b.setLength(b.length - 1)
                b.append(c)
                akhir = c
                vokal = if (c.isLetterOrDigit()) vokal || c in "aeiou" else false
            }
            if (akhir == ' ') b.setLength(b.length - 1)
            return b.toString()
        }

        // Gabung hasil dalam app dengan hasil internet (alamat, jalan, bandar, tempat terkenal)
        fun gabung(q: String, sini: List<Pair<Titik, Double>>, net: List<Tempat>, la: Double, lo: Double): List<Tempat> {
            val s = Soalan(q)
            val h = sini.map { (t, k) -> tempat(t) to k }.toMutableList()
            net.forEachIndexed { i, t ->
                if (h.any { Geo.jarak(it.first.lat, it.first.lon, t.lat, t.lon) < 200 && ringkas(it.first.nama) == ringkas(t.nama) }) return@forEachIndexed
                val km = Geo.jarak(la, lo, t.lat, t.lon) / 1000
                if (km > 2200) return@forEachIndexed        // tak boleh dipandu ke sana: selalunya salah ejaan
                val n = s.nilai(t.nama) ?: 1.6
                // tempat terkenal yang memang dicari namanya (KLCC, Johor Bahru) tak ditolak ke bawah walaupun jauh
                val k = if (i == 0 && !s.umum && n < 1.0) minOf(ln(1 + km) + n, 0.6 + n) else ln(1 + km) + n + 0.2 + i * 0.05
                h.add(t to k)
            }
            return h.sortedBy { it.second }.map { it.first }.distinctBy { ringkas(it.nama) + floor(it.lat * 500) + floor(it.lon * 500) }.take(25)
        }

        fun tempat(t: Titik) = Tempat(t.nama, listOf(t.jenis.nama, t.kawasan).filter { it.isNotBlank() }.joinToString("  ·  "), t.lat, t.lon)

        @Volatile private var satu: Tempatan? = null

        // mesti disimpan: kalau dikutip GC, fail tertutup dan carian gagal
        private var pemegang: android.content.res.AssetFileDescriptor? = null
        private var aliran: FileInputStream? = null

        @Synchronized
        fun buka(ctx: Context): Tempatan? = satu ?: runCatching {
            pemegang = ctx.applicationContext.assets.openFd("tempat.dat")
            val f = pemegang!!
            val asal = f.startOffset
            val s: FileChannel = FileInputStream(f.fileDescriptor).also { aliran = it }.channel
            Tempatan { m, n ->
                val b = ByteBuffer.allocate(n)
                while (b.hasRemaining()) if (s.read(b, asal + m + b.position()) < 0) throw java.io.EOFException("tempat.dat")
                b.array()
            }
        }.onFailure { android.util.Log.e("Peta", "tempat.dat", it) }.getOrNull()?.also { satu = it }
    }
}
