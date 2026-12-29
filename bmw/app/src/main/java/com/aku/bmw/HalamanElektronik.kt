package com.aku.bmw

import android.app.AlertDialog
import android.content.Intent
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import kotlin.concurrent.thread
import kotlin.math.roundToInt

// Halaman BMW Electronics: apa yang dikesan, dari sumber mana, dan mengajar isyarat skrin Android.
class HalamanElektronik(private val act: MainActivity, private val k: Kawalan) {
    private val p get() = act.penderia
    private val kepala get() = p.kepala
    private val obd get() = p.obd
    private val segar = ArrayList<() -> Unit>()
    private var kunciBina = ""

    fun kemas() {
        // bina semula hanya bila susunan berubah, supaya butang tak hilang semasa ditekan
        if (kunci() != kunciBina) k.ulang() else segar.forEach { it() }
    }

    private fun kunci() = "${obd.hasil?.hashCode()} ${obd.sambung} ${kepala.dikenal.keys} ${obd.kemajuan != null}"

    private fun hidup(f: () -> String) = act.teks(f(), 17, tebal = true, baris = 2).also { v -> v.gravity = Gravity.END; segar.add { f().let { t -> if (v.text != t) v.text = t } } }

    private fun LinearLayout.bacaan(nama: String, f: () -> String) {
        val b = act.baris()
        b.addView(act.teks(nama, 16, Rupa.PUDAR), lp(0, MUAT, 1f))
        b.addView(hidup(f))
        addView(b, lp(PENUH, 34))
    }

    fun bina(l: LinearLayout) = with(l) {
        segar.clear()
        kunciBina = kunci()
        with(k) {
            bahagian("Android Screen (No Adapter)")
            barisSet("Car Data From Screen", jenama(), Suis(act, act.tetapan("kepala_unit", true)) {
                act.simpan().edit().putBoolean("kepala_unit", it).apply()
                p.segarSumber()
            })
            bacaan("Status") { if (kepala.isyarat.bilangan > 0) "Menerima data" else kepala.status }
            bacaan("Signals") { "${kepala.isyarat.bilangan}" }
            pergi("Teach A Signal", "Ajar app isyarat pintu, but, suhu dan lain-lain") { pilihGuna() }
            pergi("View Signals", "Nombor mentah, yang baru berubah di atas") { lihatIsyarat() }
            pergi("Send Report", "Hantar jenama skrin dan isyarat supaya boleh disokong terus") { hantarLaporan() }
            bahagian("Reverse Camera")
            nota("Cuba ini dulu: app Car asal > Car Settings > OEM reverse camera trigger. Kalau kamera masih tak keluar sendiri, guna tetapan di bawah.")
            suis("Open Camera In Reverse", "Buka app kamera bila masuk gear R, dan balik bila keluar R", "undur_auto", true) { act.aturServis() }
            pergi("Camera App", act.namaKamera() ?: "Belum dipilih. Pilih app iDrive") { act.ubahSlot("Kamera") { k.ulang() } }
            pergi("Reverse Gear Signal", if (Guna.UNDUR in kepala.dikenal) "Sudah diajar" else "Belum diajar. Tekan untuk mula") { if (kepala.isyarat.bilangan == 0) pilihGuna() else if (Guna.UNDUR in kepala.ajar) semula(Guna.UNDUR) else ajar(Guna.UNDUR) }
            if (!act.bolehTindih()) pergi("Allow Over Other Apps", "Perlu supaya kamera boleh keluar semasa kau guna Waze atau app lain") { act.mintaTindih() }
            bahagian("OBD Adapter")
            suis("Connect Automatically", "Adapter ELM327 Bluetooth pada port OBD", "obd_auto", true) { p.segarSumber() }
            pergi("Choose Adapter", null) { p.pilihObd() }
            bacaan("Status") { obd.status }
            if (obd.kemajuan != null) bacaan("Scanning") { obd.kemajuan ?: "Siap" }
            else pergi("Scan BMW Modules", "Senaraikan semua modul dan kod ralatnya. Baca sahaja") { mulaImbas() }
            obd.hasil?.let { hasil(it) }
            bahagian("Live Data")
            bacaan("Engine Speed") { if (p.rpm >= 0) "${p.rpm} rpm" else "--" }
            bacaan("Coolant") { p.penyejuk?.let { "$it °C" } ?: "--" }
            bacaan("Engine Oil") { p.minyakEnjin?.let { "$it °C" } ?: "--" }
            bacaan("Turbo Boost") { p.turbo?.let { String.format(java.util.Locale.US, "%.2f bar", it) } ?: "--" }
            bacaan("Fuel Level") { p.teksMinyak ?: "--" }
            bacaan("Battery") { p.volt ?: "--" }
            bacaan("Outside") { p.luar?.let { "$it °C" } ?: "--" }
            for (x in listOf(Pid.BEBAN, Pid.PENDIKIT, Pid.MASUK)) if (obd.nilai(x) != null) bacaan(x.nama) { obd.nilai(x)?.let { "${it.roundToInt()} ${x.unit}" } ?: "--" }
            if (kepala.odometer != null) bacaan("Odometer") { kepala.odometer?.let { "%,d km".format(java.util.Locale.US, it) } ?: "--" }
            for (g in Guna.entries.filter { it.suis && it in kepala.dikenal }) bacaan(g.nama) { when (kepala.terbuka(g)) { true -> if (g.pintu) "Terbuka" else "On"; false -> if (g.pintu) "Tertutup" else "Off"; null -> "--" } }
            suis("Door Open Alert", "Bunyi bila bergerak dengan pintu terbuka. Ajar isyarat pintu dulu", "amaran_pintu", true)
            nota("App ini membaca sahaja. Ia tak boleh mengunci pintu, menukar tetapan kereta atau memadam kod ralat.")
        }
    }

    private fun jenama() = kepala.jenama.let { j -> if (j.isEmpty()) "Jenama skrin tak dikenali. Hantar laporan" else "Dikesan: " + j.joinToString { it.first } }

    // ===== Imbasan modul =====

    private fun mulaImbas() {
        when {
            p.laju > 3f -> pesan("Berhentikan kereta dulu")
            !obd.imbas() -> pesan("Adapter OBD belum bersambung")
            else -> k.ulang()
        }
    }

    private fun LinearLayout.hasil(h: List<Obd.Jumpa>) = with(k) {
        val kod = h.sumOf { it.ralat?.size ?: 0 }
        if (h.isEmpty()) nota("Tiada modul menjawab. Hidupkan enjin dan cuba lagi. Banyak adapter klon murah tak menyokong arahan BMW.")
        else nota("${h.size} modul dijumpai, $kod kod disimpan." + (obd.vin?.let { "\nVIN: $it" } ?: ""))
        for (j in h) {
            val r = j.ralat
            pergi(j.modul.kod, j.modul.nama + "  ·  " + when { r == null -> "Kod tak dapat dibaca"; r.isEmpty() -> "Tiada kod"; else -> "${r.size} kod" }) {
                if (r.isNullOrEmpty()) return@pergi pesan(if (r == null) "Modul ini wujud, tetapi adapter tak dapat membaca kodnya" else "Tiada kod ralat")
                AlertDialog.Builder(act).setTitle("${j.modul.kod}: ${j.modul.nama}")
                    .setMessage(r.joinToString("\n") { it.kod + if (it.aktif) "   sedang berlaku" else "   disimpan" } + "\n\nCari kod ini bersama \"BMW ${j.modul.kod}\" untuk maksudnya.")
                    .setPositiveButton("Close", null).show()
            }
        }
    }

    // ===== Isyarat =====

    private fun lihatIsyarat() {
        val t = act.teks("", 16, 0xFF30343C.toInt(), baris = 200)
        t.ruang(24, 14)
        val d = AlertDialog.Builder(act, TEMA).setTitle("CAN Signals").setView(android.widget.ScrollView(act).apply { addView(t) }).setNegativeButton("Close", null).create()
        val ulang = object : Runnable {
            override fun run() {
                val s = kepala.isyarat.senarai()
                val baru = if (s.isEmpty()) "Belum ada isyarat.\n\n${kepala.status}" else s.take(120).joinToString("\n") { "${it.kunci}  =  ${nombor(it.nilai)}" + if (it.ubah > 0) "   (berubah ${it.ubah} kali)" else "" }
                if (t.text.toString() != baru) t.text = baru
                if (d.isShowing) t.postDelayed(this, 700)
            }
        }
        d.show()
        t.post(ulang)
    }

    private fun nombor(v: Double) = if (v % 1.0 == 0.0) "${v.toLong()}" else String.format(java.util.Locale.US, "%.2f", v)

    private fun pilihGuna() {
        if (kepala.isyarat.bilangan == 0) {
            AlertDialog.Builder(act, TEMA).setTitle("Belum ada isyarat").setMessage("${kepala.status}\n\nSkrin ini belum berkongsi data kereta dengan app. Hantar laporan supaya jenama ini boleh disokong, atau guna adapter OBD.")
                .setPositiveButton("Try Again") { _, _ -> kepala.cubaSemula(); k.ulang() }.setNegativeButton("Close", null).show()
            return
        }
        // pintu yang dah dikenali automatik tak perlu diajar
        val g = Guna.entries.filter { !(it.pintu && kepala.isyarat.luzheng && it in Luzheng.PETA) }
        AlertDialog.Builder(act, TEMA).setTitle("Ajar isyarat apa?")
            .setItems(g.map { it.nama + if (it in kepala.dikenal) "  ✓" else "" }.toTypedArray()) { _, i -> if (g[i] in kepala.ajar) semula(g[i]) else ajar(g[i]) }.show()
    }

    private fun semula(g: Guna) = AlertDialog.Builder(act, TEMA).setTitle(g.nama)
        .setItems(arrayOf("Ajar semula", "Padam")) { _, i -> kepala.simpanAjar(g, null); kepala.calon.remove(g); if (i == 0) ajar(g) else k.ulang() }.show()

    private fun ajar(g: Guna) = if (g.suis) ajarSuis(g) else ajarNombor(g)

    private fun langkah(t: String, m: String, next: () -> Unit) = AlertDialog.Builder(act, TEMA).setTitle(t).setMessage(m).setCancelable(false)
        .setPositiveButton("Next") { _, _ -> next() }.setNegativeButton("Cancel", null).show()

    private fun ajarSuis(g: Guna) {
        val n = g.nama.lowercase()
        if (g == Guna.UNDUR) return langkahUndur()
        langkah(g.nama, "1/3. Tutup semua pintu dan but. Kemudian tekan Next.") {
            val a = kepala.isyarat.gambarSuis()
            langkah(g.nama, "2/3. Sekarang buka $n sahaja, tunggu 2 saat, kemudian tekan Next.") {
                val b = kepala.isyarat.gambarSuis()
                langkah(g.nama, "3/3. Tutup $n semula, tunggu 2 saat, kemudian tekan Next.") { pilihCalon(g, Ajar.suis(a, b, kepala.isyarat.gambarSuis())) }
            }
        }
    }

    // Kalau lebih satu isyarat bergerak bersama gear R, ulang sekali dan ambil yang sepadan dua-dua kali
    private fun langkahUndur(lepas: List<Ajar>? = null) {
        val g = Guna.UNDUR
        val mula = if (lepas == null) "Pastikan belakang kereta kosong. Enjin hidup, pijak brek, gear P." else "Ada ${lepas.size} isyarat yang sepadan. Kita ulang sekali lagi untuk pastikan. Pijak brek, gear P."
        langkah(g.nama, "1/3. $mula Kemudian tekan Next.") {
            val a = kepala.isyarat.gambarSuis()
            langkah(g.nama, "2/3. Terus pijak brek dan masuk gear R. Tunggu 3 saat, kemudian tekan Next.") {
                val b = kepala.isyarat.gambarSuis()
                langkah(g.nama, "3/3. Terus pijak brek dan balik ke gear P. Tunggu 3 saat, kemudian tekan Next.") {
                    val c = Ajar.suis(a, b, kepala.isyarat.gambarSuis()).filter { x -> lepas == null || lepas.any { it.kunci == x.kunci } }
                    if (lepas == null && c.size > 1) langkahUndur(c) else pilihCalon(g, c)
                }
            }
        }
    }

    private fun ajarNombor(g: Guna) {
        val e = EditText(act).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED; hint = g.unit }
        val lama = kepala.calon[g]
        AlertDialog.Builder(act, TEMA).setTitle(g.nama).setView(e)
            .setMessage(if (lama == null) "Tulis nilai yang meter, iDrive atau app Car Info skrin tunjuk sekarang." else "Tinggal ${lama.size} calon. Tulis nilai baru yang ditunjuk sekarang.")
            .setPositiveButton("Next") { _, _ ->
                val v = e.text.toString().toDoubleOrNull() ?: return@setPositiveButton
                val c = Ajar.calon(kepala.isyarat.gambarNombor(), v, g.had, lama)
                if (c.size <= 1) { kepala.calon.remove(g); pilihCalon(g, c) } else {
                    kepala.calon[g] = c
                    AlertDialog.Builder(act, TEMA).setTitle("${c.size} isyarat sepadan").setMessage("Tunggu sehingga ${g.nama} berubah, kemudian ajar sekali lagi. App akan buang yang tak sepadan.")
                        .setPositiveButton("OK", null).setNeutralButton("Pilih sekarang") { _, _ -> kepala.calon.remove(g); pilihCalon(g, c) }.show()
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun pilihCalon(g: Guna, c: List<Ajar>) {
        fun guna(a: Ajar) { kepala.simpanAjar(g, a); pesan("${g.nama} disimpan"); k.ulang() }
        when (c.size) {
            0 -> pesan("Tiada isyarat yang sepadan. Mungkin skrin ini tak berkongsi ${g.nama}")
            1 -> guna(c[0])
            else -> AlertDialog.Builder(act, TEMA).setTitle("Pilih isyarat ${g.nama}")
                .setItems(c.take(60).map { "${it.kunci}  =  ${nombor(it.asal)}" + if (g.suis) "" else "  →  ${nombor(it.nilai(it.asal))} ${g.unit}" }.toTypedArray()) { _, i -> guna(c[i]) }.show()
        }
    }

    // ===== Laporan =====

    private fun hantarLaporan() {
        val t = kepala.laporan(obd)
        val s = act.simpan()
        val token = s.getString("tg_token", null)
        val chat = s.getLong("tg_chat", 0L)
        val v = act.teks(t, 18, 0xFF20242C.toInt(), baris = 600).apply { ruang(24, 14) }
        val d = AlertDialog.Builder(act, TEMA).setTitle("Report").setView(android.widget.ScrollView(act).apply { addView(v) }).setNegativeButton("Close", null)
            .setNeutralButton("Share") { _, _ ->
                if (runCatching { act.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Hantar laporan")) }.isFailure) pesan("Tiada app untuk berkongsi")
            }
        if (token != null && chat != 0L) d.setPositiveButton("Send To Telegram") { _, _ ->
            thread {
                val ok = runCatching { for (b in t.chunked(3500)) Telegram(token).teks(chat, b) }.isSuccess
                act.runOnUiThread { pesan(if (ok) "Dihantar ke Telegram kau" else "Tak dapat dihantar. Semak internet") }
            }
        }
        d.show()
    }

    private fun pesan(t: String) = Toast.makeText(act, t, Toast.LENGTH_LONG).show()

    private companion object { const val TEMA = android.R.style.Theme_DeviceDefault_Light_Dialog_Alert }
}
