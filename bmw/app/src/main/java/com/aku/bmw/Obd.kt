package com.aku.bmw

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.os.SystemClock
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

// Adapter ELM327 Bluetooth pada port OBD: bacaan enjin, dan imbasan semua modul BMW. Baca sahaja.
class Obd(private val berubah: () -> Unit) {
    class Jumpa(val modul: Modul, val ralat: List<Bmw.Ralat>?)      // ralat null = modul ada, tetapi kod tak dapat dibaca

    @Volatile var status = "Belum pilih adapter"
        private set
    @Volatile var sambung = false
        private set
    @Volatile var volt: Float? = null
        private set
    @Volatile var vin: String? = null
        private set
    @Volatile var hasil: List<Jumpa>? = null        // imbasan terakhir
        private set
    @Volatile var kemajuan: String? = null          // sedang mengimbas
        private set

    private val data = ConcurrentHashMap<Pid, Double>()
    @Volatile private var soket: BluetoothSocket? = null
    @Volatile private var larian = 0                 // nombor larian: utas lama berhenti sendiri bila bertukar
    @Volatile private var mintaImbas = false
    private var alamat: String? = null
    private var utas: Thread? = null

    fun nilai(p: Pid): Double? = data[p]

    fun mula(baru: String?) {
        if (baru == null) { status = "Belum pilih adapter"; return }
        if (utas?.isAlive == true && alamat == baru) return
        henti()
        val bt = BluetoothAdapter.getDefaultAdapter()
        if (bt == null) { status = "Player ini tiada Bluetooth yang boleh digunakan app"; return }
        alamat = baru
        val no = ++larian
        utas = thread(isDaemon = true) {
            var cuba = 0
            while (larian == no && cuba < 10) {
                val lama = SystemClock.uptimeMillis()
                try {
                    status = "Menyambung…"
                    kerja(bt, baru, no)
                } catch (e: Exception) {
                    if (larian == no) status = "Tak dapat disambung. Semak adapter dan kunci kereta"
                }
                if (larian != no) break
                bersih()
                // terputus selepas lama elok: kira semula. Jangan kerap sangat, nanti lagu Bluetooth tersekat.
                cuba = if (SystemClock.uptimeMillis() - lama > 60_000L) 1 else cuba + 1
                try { Thread.sleep(30_000L) } catch (e: InterruptedException) { break }
            }
        }
    }

    fun henti() {
        larian++
        alamat = null
        utas?.interrupt()
        utas = null
        val s = soket
        soket = null
        runCatching { s?.close() }
        status = "Tidak disambung"
        bersih()
    }

    private fun bersih() {
        sambung = false
        volt = null
        kemajuan = null
        mintaImbas = false
        data.clear()
        berubah()
    }

    fun imbas(): Boolean {
        if (!sambung || kemajuan != null) return false
        kemajuan = "Menyediakan…"
        mintaImbas = true
        return true
    }

    private fun kerja(bt: BluetoothAdapter, alamat: String, no: Int) {
        val s = buka(bt, alamat)
        try {
            soket = s
            if (larian != no) return
            val elm = Talian(s)
            var sokong = sedia(elm)
            var kira = 0
            while (larian == no) {
                if (mintaImbas) {
                    mintaImbas = false
                    try { imbasModul(elm, no) } finally { kemajuan = null }
                    sokong = sedia(elm)
                }
                baca(elm, Pid.RPM)
                // satu bacaan lain setiap pusingan supaya rpm kekal laju
                val lain = sokong.filter { it != Pid.RPM }
                if (lain.isNotEmpty()) baca(elm, lain[kira % lain.size])
                if (kira++ % 20 == 0) volt = Elm.volt(elm.hantar("ATRV"))
                berubah()
                Thread.sleep(250)
            }
        } finally {
            runCatching { s.close() }
        }
    }

    private fun buka(bt: BluetoothAdapter, alamat: String): BluetoothSocket {
        val alat = bt.getRemoteDevice(alamat)
        val a = alat.createRfcommSocketToServiceRecord(SPP)
        try {
            soket = a
            a.connect()
            return a
        } catch (e: IOException) {
            runCatching { a.close() }
        }
        // sesetengah klon hanya menerima sambungan tanpa pengesahan
        val b = alat.createInsecureRfcommSocketToServiceRecord(SPP)
        soket = b
        try { b.connect() } catch (e: IOException) { runCatching { b.close() }; throw e }
        return b
    }

    // Mod OBD biasa. Pulangkan bacaan yang enjin ini benar-benar sokong.
    private fun sedia(elm: Talian): List<Pid> {
        for (a in listOf("ATZ", "ATE0", "ATL0", "ATH0", "ATSP0")) elm.hantar(a)
        val ada = HashSet<Int>()
        for (asas in listOf(0x00, 0x20, 0x40)) {
            if (asas != 0 && asas !in ada) break
            ada += Elm.disokong(elm.hantar("01%02X".format(asas), 9000L), asas)
        }
        sambung = true
        status = if (ada.isEmpty()) "Adapter bersambung, kereta belum menjawab. Hidupkan enjin" else "Bersambung"
        berubah()
        return Pid.entries.filter { ada.isEmpty() || it.kod in ada }
    }

    private fun baca(elm: Talian, p: Pid) {
        val v = Elm.bait(elm.hantar("01%02X".format(p.kod)), "41%02X".format(p.kod), p.bait)?.let(p.kira)
        if (v == null) data.remove(p) else {
            data[p] = v
            if (status != "Bersambung") status = "Bersambung"
        }
    }

    // Tanya setiap modul sama ada ia wujud, kemudian baca (bukan padam) kod ralatnya
    private fun imbasModul(elm: Talian, no: Int) {
        val jumpa = ArrayList<Jumpa>()
        hasil = null
        for (a in listOf("ATSP6", "ATE0", "ATL0", "ATH1", "ATCAF0", "ATSH6F1", "ATST40")) elm.hantar(a)
        Bmw.MODUL.forEachIndexed { i, m ->
            if (larian != no) return
            kemajuan = "${m.kod}  ·  ${i + 1}/${Bmw.MODUL.size}  ·  ${jumpa.size} dijumpai"
            berubah()
            fun tanya(vararg d: Int) = Bmw.cantum(elm.hantar(Bmw.soalan(m.alamat, *d)), m.alamat)
            for (a in Bmw.sedia(m.alamat)) elm.hantar(a)
            if (Bmw.wujud(tanya(0x3E, 0x00)) || Bmw.wujud(tanya(0x3E, 0x00))) {
                jumpa.add(Jumpa(m, Bmw.ralat(tanya(0x19, 0x02, 0x0C))))
                if (m.kod == "ZGW") vin = Bmw.vin(tanya(0x22, 0xF1, 0x90)) ?: vin
            }
        }
        hasil = jumpa
    }

    // Satu arahan, satu jawapan (berakhir dengan '>'), dengan had masa supaya adapter yang tersangkut tak menahan utas
    private class Talian(private val s: BluetoothSocket) {
        fun hantar(arahan: String, had: Long = 5000L): String {
            val masuk = s.inputStream
            while (masuk.available() > 0) masuk.read()
            s.outputStream.write("$arahan\r".toByteArray())
            val b = StringBuilder()
            val tamat = SystemClock.uptimeMillis() + had
            while (true) {
                if (masuk.available() == 0) {
                    if (SystemClock.uptimeMillis() > tamat) throw IOException("adapter tak menjawab")
                    Thread.sleep(5)
                    continue
                }
                val c = masuk.read()
                if (c < 0) throw IOException("terputus")
                if (c == '>'.code) return b.toString()
                if (c != 0) b.append(c.toChar())
            }
        }
    }

    private companion object {
        val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
