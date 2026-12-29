package com.aku.bmw

import org.json.JSONObject
import kotlin.math.abs

// Logik tulen untuk elektronik BMW: tiada Android di sini supaya semuanya boleh diuji.
// Baca sahaja. App ini tak pernah menghantar arahan menulis, memadam kod ralat atau mengaktifkan komponen.

// ===== Jawapan adapter ELM327 =====

object Elm {
    private fun baris(jawab: String) = jawab.split('\r', '\n').map { it.replace(" ", "").uppercase().removePrefix("SEARCHING...") }.filter { it.isNotEmpty() }

    // Bait data selepas kepala, contoh "410C" + 2 bait. Boleh ada beberapa ECU: ambil yang pertama lengkap.
    fun bait(jawab: String, kepala: String, bilangan: Int): IntArray? {
        for (b in baris(jawab)) {
            if (!b.startsWith(kepala) || b.length < kepala.length + bilangan * 2) continue
            val r = IntArray(bilangan) { b.substring(kepala.length + it * 2, kepala.length + it * 2 + 2).toIntOrNull(16) ?: return@IntArray -1 }
            if (r.none { it < 0 }) return r
        }
        return null
    }

    // PID yang disokong: 0100, 0120, 0140... setiap satu memberi peta 32 bit. Semua ECU digabungkan.
    fun disokong(jawab: String, asas: Int): Set<Int> {
        val kepala = "41%02X".format(asas)
        val s = HashSet<Int>()
        for (b in baris(jawab)) {
            if (!b.startsWith(kepala) || b.length < 12) continue
            val peta = b.substring(4, 12).toLongOrNull(16) ?: continue
            for (i in 0 until 32) if (peta shr (31 - i) and 1L == 1L) s.add(asas + i + 1)
        }
        return s
    }

    fun volt(jawab: String): Float? = Regex("([0-9]{1,2}\\.[0-9]+)V").find(jawab.replace(" ", "").uppercase())?.groupValues?.get(1)?.toFloatOrNull()
}

// Bacaan OBD standard yang dikira daripada bait
enum class Pid(val kod: Int, val nama: String, val unit: String, val bait: Int, val kira: (IntArray) -> Double) {
    RPM(0x0C, "Engine Speed", "rpm", 2, { (it[0] * 256 + it[1]) / 4.0 }),
    PENYEJUK(0x05, "Coolant", "°C", 1, { it[0] - 40.0 }),
    MINYAK_ENJIN(0x5C, "Engine Oil", "°C", 1, { it[0] - 40.0 }),
    MAP(0x0B, "Manifold Pressure", "kPa", 1, { it[0].toDouble() }),
    BARO(0x33, "Air Pressure", "kPa", 1, { it[0].toDouble() }),
    BEBAN(0x04, "Engine Load", "%", 1, { it[0] * 100 / 255.0 }),
    PENDIKIT(0x11, "Throttle", "%", 1, { it[0] * 100 / 255.0 }),
    MASUK(0x0F, "Intake Air", "°C", 1, { it[0] - 40.0 }),
    MINYAK(0x2F, "Fuel Level", "%", 1, { it[0] * 100 / 255.0 }),
    LUAR(0x46, "Outside", "°C", 1, { it[0] - 40.0 })
}

// ===== Modul BMW (F-series, juga E-series yang guna D-CAN) =====
// Alat penguji ialah 6F1. Bait pertama ialah alamat modul; modul menjawab pada 600 + alamatnya.

class Modul(val alamat: Int, val kod: String, val nama: String)

object Bmw {
    val MODUL = listOf(
        Modul(0x10, "ZGW", "Gateway"), Modul(0x12, "DME", "Enjin"), Modul(0x18, "EGS", "Gearbox"), Modul(0x40, "FEM / BDC", "Elektronik badan"),
        Modul(0x29, "DSC", "Brek dan kawalan kestabilan"), Modul(0x01, "ACSM", "Beg udara"), Modul(0x60, "KOMBI", "Meter"), Modul(0x63, "HU", "iDrive"),
        Modul(0x30, "EPS", "Stereng elektrik"), Modul(0x1C, "ICM", "Casis"), Modul(0x2A, "EMF", "Brek tangan elektrik"), Modul(0x78, "IHKA", "Aircond"),
        Modul(0x72, "REM", "Elektronik belakang"), Modul(0x5E, "GWS", "Tombol gear"), Modul(0x17, "EKPS", "Pam minyak"), Modul(0x67, "ZBE", "Tombol iDrive"),
        Modul(0x37, "AMP", "Amplifier"), Modul(0x36, "TEL", "Telefon / COMBOX"), Modul(0x56, "FZD", "Lampu bumbung dan penggera"), Modul(0x5D, "KAFAS", "Kamera depan"),
        Modul(0x06, "TRSVC", "Kamera keliling"), Modul(0x6D, "SMFA", "Tempat duduk pemandu"), Modul(0x6E, "SMBF", "Tempat duduk penumpang"), Modul(0x71, "AHM", "Treler"), Modul(0x19, "VTG", "xDrive")
    )

    // Arahan ELM327 sebelum bercakap dengan satu modul
    fun sedia(alamat: Int) = listOf("ATCRA6%02X".format(alamat), "ATFCSH6F1", "ATFCSD%02X300000".format(alamat), "ATFCSM1")

    // Satu bingkai tunggal: alamat, panjang, data
    fun soalan(alamat: Int, vararg data: Int): String {
        require(data.size in 1..6)
        return (listOf(alamat, data.size) + data.toList()).joinToString("") { "%02X".format(it) }
    }

    // Cantum bingkai CAN (ISO-TP, alamat lanjutan) menjadi mesej UDS penuh. Mesej tak lengkap dibuang.
    fun cantum(jawab: String, alamat: Int): List<IntArray> {
        val siap = ArrayList<IntArray>()
        var kumpul = ArrayList<Int>()
        var panjang = 0
        var turutan = 0
        for (mentah in jawab.split('\r', '\n')) {
            val b = mentah.replace(" ", "").uppercase()
            if (b.length < 7 || b.length % 2 == 0 || !b.all { it in '0'..'9' || it in 'A'..'F' }) continue
            if (b.substring(0, 3).toInt(16) != 0x600 + alamat) continue
            val d = IntArray((b.length - 3) / 2) { b.substring(3 + it * 2, 5 + it * 2).toInt(16) }
            if (d[0] != 0xF1) continue
            val n = d[1] and 0x0F
            when (d[1] shr 4) {
                0 -> if (n in 1..d.size - 2) siap.add(d.copyOfRange(2, 2 + n))
                1 -> if (d.size > 3) {
                    panjang = n * 256 + d[2]
                    kumpul = ArrayList(d.drop(3))
                    turutan = 1
                }
                2 -> if (panjang > 0) {
                    if (n != turutan) { panjang = 0; continue }
                    turutan = (turutan + 1) and 0x0F
                    kumpul.addAll(d.drop(2))
                }
            }
            if (panjang > 0 && kumpul.size >= panjang) {
                siap.add(kumpul.take(panjang).toIntArray())
                panjang = 0
            }
        }
        return siap
    }

    // Modul wujud kalau ia menjawab apa-apa, walaupun jawapannya "tak disokong"
    fun wujud(m: List<IntArray>) = m.any { it.isNotEmpty() && (it[0] == 0x7E || it[0] == 0x7F) }

    class Ralat(val kod: String, val status: Int) { val aktif get() = status and 0x01 != 0 }

    // Jawapan 19 02: 59 02 topeng, kemudian 3 bait kod + 1 bait status. null = modul tak menjawab soalan ini.
    fun ralat(m: List<IntArray>): List<Ralat>? {
        val j = m.firstOrNull { it.size >= 3 && it[0] == 0x59 && it[1] == 0x02 } ?: return null
        return (3..j.size - 4 step 4).map { i -> Ralat("%02X%02X%02X".format(j[i], j[i + 1], j[i + 2]), j[i + 3]) }.filter { it.kod != "000000" }
    }

    fun vin(m: List<IntArray>): String? {
        val j = m.firstOrNull { it.size >= 20 && it[0] == 0x62 && it[1] == 0xF1 && it[2] == 0x90 } ?: return null
        return String(CharArray(17) { j[3 + it].toChar() }).takeIf { s -> s.all { it in '0'..'9' || it in 'A'..'Z' } }
    }
}

// ===== Isyarat daripada kotak CAN skrin Android =====
// Setiap jenama skrin memberi nombor yang berbeza, tanpa dokumen. Jadi app menunjukkan nombor mentah
// dan pengguna mengajar maksudnya sekali: "nilai ini ialah suhu enjin, sekarang 92".

enum class Guna(val nama: String, val unit: String, val suis: Boolean = false, val had: Double = 1.0) {
    RPM("Engine Speed", "rpm", had = 80.0), PENYEJUK("Coolant", "°C"), MINYAK_ENJIN("Engine Oil", "°C"), MINYAK("Fuel Level", "L", had = 1.0),
    LUAR("Outside", "°C"), VOLT("Battery", "V", had = 0.2),
    PINTU_DKN("Pintu depan kanan", "", true), PINTU_DKR("Pintu depan kiri", "", true), PINTU_BKN("Pintu belakang kanan", "", true),
    PINTU_BKR("Pintu belakang kiri", "", true), BUT("But", "", true), BONET("Bonet", "", true), UNDUR("Reverse Gear", "", true);

    val pintu get() = suis && this != UNDUR
}

// Nombor: mentah * gandaan + tambah. Suis: asal ialah nilai semasa tertutup.
data class Ajar(val kunci: String, val gandaan: Double, val tambah: Double, val asal: Double) {
    fun nilai(mentah: Double) = mentah * gandaan + tambah
    fun terbuka(mentah: Double) = mentah != asal

    companion object {
        // skala yang biasa digunakan oleh kotak CAN
        private val BIASA = listOf(1.0 to 0.0, 1.0 to -40.0, 0.1 to 0.0, 0.5 to -40.0, 0.01 to 0.0, 0.25 to 0.0, 0.5 to 0.0, 10.0 to 0.0, 100 / 255.0 to 0.0, 0.1 to -40.0, 0.75 to -48.0)

        // Semua isyarat yang boleh bermaksud nilai yang pengguna nampak di meter sekarang.
        // lama = calon daripada cubaan sebelum ini dengan nilai lain: hanya yang masih sepadan dikekalkan.
        fun calon(kini: Map<String, Double>, sebenar: Double, had: Double, lama: List<Ajar>? = null): List<Ajar> {
            if (lama != null) return lama.filter { a -> kini[a.kunci]?.let { abs(a.nilai(it) - sebenar) <= had } == true }
            // ofset hanya untuk suhu: bagi RPM ia tak dapat dibezakan daripada nilai sebenar
            val skala = if (had >= 20) BIASA.filter { it.second == 0.0 } else BIASA
            return kini.filter { it.value != 0.0 }.flatMap { (k, m) -> skala.filter { (g, t) -> abs(m * g + t - sebenar) <= had }.map { (g, t) -> Ajar(k, g, t, m) } }
        }

        // tutup, buka, tutup semula: isyarat pintu ialah yang berubah dan kemudian pulang ke nilai asal
        fun suis(tutup: Map<String, Double>, buka: Map<String, Double>, semula: Map<String, Double>) =
            // mesej yang hanya muncul semasa dibuka belum ada dalam tutup: nilai selepas ditutup semula ialah asalnya
            buka.filter { (k, v) -> semula[k] != null && semula[k] != v && (tutup[k] ?: semula[k]) == semula[k] }.map { (k, _) -> Ajar(k, 1.0, 0.0, semula.getValue(k)) }

        fun simpan(m: Map<Guna, Ajar>) = JSONObject().apply {
            for ((g, a) in m) put(g.name, JSONObject().put("k", a.kunci).put("g", a.gandaan).put("t", a.tambah).put("a", a.asal))
        }.toString()

        fun baca(s: String?): Map<Guna, Ajar> = runCatching {
            val j = JSONObject(s ?: return emptyMap())
            Guna.entries.filter { j.has(it.name) }.associateWith { g -> j.getJSONObject(g.name).let { Ajar(it.getString("k"), it.getDouble("g"), it.getDouble("t"), it.getDouble("a")) } }
        }.getOrDefault(emptyMap())
    }
}

// Bila kamera undur dibuka dan ditutup. Gear lalu R sekejap semasa P ke D, jadi tutup ditangguh sedikit.
class Undur {
    enum class Buat { BUKA, TUTUP }
    private var dalam = false
    private var keluar = 0L

    fun semak(undur: Boolean?, kini: Long): Buat? {
        if (undur == true) {
            keluar = 0L
            if (dalam) return null
            dalam = true
            return Buat.BUKA
        }
        if (!dalam) return null
        if (keluar == 0L) keluar = kini
        if (kini - keluar < TANGGUH) return null
        dalam = false
        keluar = 0L
        return Buat.TUTUP
    }

    companion object { const val TANGGUH = 2500L }
}

// Kotak CAN Luzheng untuk BMW, dibaca pada 328i F30 2015 (29 Dis 2026). Bingkai: 2E jenis panjang data jumlah.
// 35: [3,4] laju, [7,8] RPM, [9] suhu luar x2 + 80, [10-12] odometer, [13,14] minyak dalam liter
// 24: [3] pintu, satu bit setiap satu. 36: tarikh dan jam.
// Bit 3 dan 6 bergerak bila but dan pintu pemandu dibuka; pintu lain ikut susunan biasa kotak CAN skrin FlyAudio.
object Luzheng {
    val PETA = mapOf(
        Guna.RPM to Ajar("fly.35[7]B", 1.0, 0.0, 0.0), Guna.MINYAK to Ajar("fly.35[13]B", 1.0, 0.0, 0.0), Guna.LUAR to Ajar("fly.35[9]", 0.5, -40.0, 0.0),
        Guna.PINTU_DKR to Ajar("fly.24[3]#7", 1.0, 0.0, 0.0), Guna.PINTU_DKN to Ajar("fly.24[3]#6", 1.0, 0.0, 0.0),
        Guna.PINTU_BKR to Ajar("fly.24[3]#5", 1.0, 0.0, 0.0), Guna.PINTU_BKN to Ajar("fly.24[3]#4", 1.0, 0.0, 0.0), Guna.BUT to Ajar("fly.24[3]#3", 1.0, 0.0, 0.0)
    )
    // Pintu dan but sentiasa ikut peta: ajaran lama boleh tersimpan pada bait yang sentiasa berubah, lalu pintu nampak terbuka tertutup
    fun gabung(ajar: Map<Guna, Ajar>) = PETA + ajar.filter { (g, _) -> !(g.pintu && g in PETA) }

    fun odometer(k: KumpulanIsyarat): Int? = (10..12).fold(0) { a, i -> (a shl 8) or (k.ambil("fly.35[$i]")?.nilai?.toInt() ?: return null) }.takeIf { it > 0 }
}

class Isyarat(val kunci: String, val nilai: Double, val ubah: Int, val masa: Long)

// Semua isyarat yang pernah diterima. Selamat digunakan dari banyak utas.
class KumpulanIsyarat(private val had: Int = 3000) {
    private val peta = LinkedHashMap<String, Isyarat>()
    private val mentah = LinkedHashMap<String, IntArray>()
    private val riwayat = ArrayDeque<Pair<Long, String>>()       // perubahan bingkai pintu, untuk laporan

    // Mesej mentah kotak CAN. Setiap bait jadi satu isyarat: awalan.jenis[kedudukan]
    @Synchronized fun bingkai(awalan: String, b: IntArray, masa: Long) {
        if (b.size < 4 || mentah.size >= 200) return
        val (jenis, mula) = when {
            b[0] == 0x5A && b[1] == 0xA5 -> hex(b[3]) to 4
            b[0] == 0x2E -> hex(b[1]) to 3
            else -> "x" + hex(b[0]) + hex(b[1]) to 2
        }
        if (jenis == "24" && mentah["$awalan.$jenis"]?.contentEquals(b) != true) {
            if (riwayat.size >= 24) riwayat.removeFirst()
            riwayat.addLast(masa to b.drop(mula).dropLast(1).joinToString(" ") { hex(it) })
        }
        mentah["$awalan.$jenis"] = b
        for (i in mula until b.size - if (berjumlah(b)) 1 else 0) letak("$awalan.$jenis[$i]", b[i].toDouble(), masa)
    }

    private fun hex(v: Int) = "%02x".format(v)

    // bait akhir ialah jumlah semak, bukan data
    private fun berjumlah(b: IntArray): Boolean {
        val c = b.last()
        return (1..2).any { m -> var j = 0; for (i in m until b.size - 1) j += b[i]; (j and 0xFF) == c || ((j - 1) and 0xFF) == c || (j.inv() and 0xFF) == c }
    }

    @get:Synchronized val luzheng get() = mentah["fly.35"]?.let { it[0] == 0x2E && it[2] == 0x0D && it.size == 17 } == true

    // Untuk laporan. Teks panjang (mungkin VIN) disembunyikan.
    @Synchronized fun senaraiBingkai(): List<String> = mentah.map { (k, b) ->
        val teks = b.map { it in 0x30..0x39 || it in 0x41..0x5A }
        val sorok = BooleanArray(b.size)
        var a = 0
        while (a < b.size) { var z = a; while (z < b.size && teks[z]) z++; if (z - a >= 7) sorok.fill(true, a, z); a = maxOf(z, a + 1) }
        val ubah = b.indices.filter { (peta["$k[$it]"]?.ubah ?: 0) > 0 }
        "$k: " + b.indices.joinToString(" ") { if (sorok[it]) "**" else hex(b[it]) } + if (ubah.isEmpty()) "" else "  (${ubah.joinToString(",")})"
    }

    @Synchronized fun letak(kunci: String, nilai: Double, masa: Long) {
        val a = peta[kunci]
        if (a == null && peta.size >= had) return
        peta[kunci] = Isyarat(kunci, nilai, if (a == null) 0 else if (a.nilai != nilai) a.ubah + 1 else a.ubah, if (a == null || a.nilai != nilai) masa else a.masa)
    }

    // Akhiran selepas bait bingkai: #n = bit ke-n, B = dua bait (besar dahulu), L = dua bait (kecil dahulu)
    @Synchronized fun ambil(kunci: String): Isyarat? {
        val a = kunci.lastIndexOf(']')
        if (a < 0 || a == kunci.length - 1) return peta[kunci]
        val s = peta[kunci.substring(0, a + 1)] ?: return null
        val v = s.nilai.toInt()
        val n = when (kunci[a + 1]) {
            '#' -> (v shr (kunci.substring(a + 2).toIntOrNull() ?: return null)) and 1
            else -> {
                val m = kunci.lastIndexOf('[', a)
                val w = peta["${kunci.substring(0, m)}[${(kunci.substring(m + 1, a).toIntOrNull() ?: return null) + 1}]"]?.nilai?.toInt() ?: return null
                if (kunci[a + 1] == 'B') (v shl 8) or w else (w shl 8) or v
            }
        }
        return Isyarat(kunci, n.toDouble(), s.ubah, s.masa)
    }

    private fun bait() = mentah.keys.flatMap { k -> peta.keys.filter { it.startsWith("$k[") } }

    // Untuk mengajar nombor: juga pasangan bait, sebab RPM tak muat dalam satu
    @Synchronized fun gambarNombor(): Map<String, Double> = gambar() + bait().flatMap { k -> listOf("${k}B", "${k}L") }.mapNotNull { k -> ambil(k)?.let { k to it.nilai } }.filter { it.second >= 256 }

    // Untuk mengajar pintu: satu bait memegang semua pintu, jadi setiap bit diasingkan
    @Synchronized fun gambarSuis(): Map<String, Double> {
        val b = bait()
        // bait RPM dan jam sentiasa berubah: bitnya boleh kebetulan nampak seperti pintu
        val ubah = if (luzheng) b.filter { it.startsWith("fly.35[") || it.startsWith("fly.36[") }.toSet() else emptySet()
        return gambar() - b.toSet() + (b - ubah).flatMap { k -> (0..7).map { "$k#$it" } }.mapNotNull { k -> ambil(k)?.let { k to it.nilai } }
    }
    @Synchronized fun gambar(): Map<String, Double> = peta.mapValues { it.value.nilai }
    @Synchronized fun kosongkan() { peta.clear(); mentah.clear(); riwayat.clear() }

    @Synchronized fun riwayatPintu(kini: Long) = riwayat.joinToString("; ") { (t, s) -> "-${"%.1f".format(java.util.Locale.US, (kini - t) / 1000.0)}s $s" }
    @get:Synchronized val bilangan get() = peta.size

    // Yang baru berubah di atas: buka pintu, dan isyarat pintu terus naik ke atas
    @Synchronized fun senarai() = peta.values.sortedByDescending { it.masa }

    // Pecahkan apa-apa nilai (nombor, teks bernombor, senarai) kepada isyarat tunggal
    fun pecah(kunci: String, v: Any?, masa: Long) {
        when (v) {
            is Boolean -> letak(kunci, if (v) 1.0 else 0.0, masa)
            is Byte -> letak(kunci, (v.toInt() and 0xFF).toDouble(), masa)
            is Number -> v.toDouble().let { if (it.isFinite()) letak(kunci, it, masa) }
            is String -> v.trim().toDoubleOrNull()?.let { if (it.isFinite()) letak(kunci, it, masa) }
            is ByteArray -> v.forEachIndexed { i, x -> pecah("$kunci[$i]", x, masa) }
            is IntArray -> v.forEachIndexed { i, x -> pecah("$kunci[$i]", x, masa) }
            is FloatArray -> v.forEachIndexed { i, x -> pecah("$kunci[$i]", x, masa) }
            is LongArray -> v.forEachIndexed { i, x -> pecah("$kunci[$i]", x, masa) }
            is Array<*> -> v.forEachIndexed { i, x -> pecah("$kunci[$i]", x, masa) }
            is Collection<*> -> v.forEachIndexed { i, x -> pecah("$kunci[$i]", x, masa) }
        }
    }
}

// ===== Jenama skrin Android =====

object Jenama {
    // awalan pakej sistem -> nama yang dikenali
    private val SENARAI = listOf(
        "com.flyaudio." to "FlyAudio", "com.syu." to "FYT", "com.microntek." to "Microntek (MTC)", "com.nwd." to "NWD", "com.szchoiceway." to "Choiceway (ZXW)",
        "com.ts." to "TopWay (TS)", "com.hzbhd." to "Hzbhd", "com.xygala." to "XinYing", "com.autochips." to "AutoChips", "com.yfve." to "YFVE", "com.zjinnova." to "ZJInnova"
    )

    fun kenal(pakej: Collection<String>): List<Pair<String, List<String>>> =
        SENARAI.mapNotNull { (a, n) -> pakej.filter { it.startsWith(a) }.sorted().takeIf { it.isNotEmpty() }?.let { n to it } }.sortedByDescending { it.second.size }

    // bukan app Android, Google atau pembuat cip
    fun kilang(p: String) = p != "android" && listOf("com.android.", "com.google.", "android.", "com.mediatek.", "com.qualcomm.", "com.qti.", "org.chromium.").none { p.startsWith(it) }

    // pakej lain yang mungkin berkaitan CAN, untuk laporan
    fun berkaitan(pakej: Collection<String>) = pakej.filter { Regex("canbus|\\.can\\.|carinfo|mcu|bmw|idrive|vehicle").containsMatchIn(it.lowercase()) }.sorted()
}
