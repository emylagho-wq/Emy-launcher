package com.aku.bmw

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import kotlin.math.roundToInt

// Menu ala X50: senarai di kanan, tetapan di tengah, BMW 3D di kiri (dilukis oleh Adegan3D di belakang).
@SuppressLint("ViewConstructor")
class Kawalan(private val act: MainActivity) : FrameLayout(act) {

    enum class Menu(val nama: String, val ikon: Int, val pandang: Pandangan) {
        PUSAT("Control Centre", R.drawable.ic_laras, Pandangan.KAWALAN),
        KENDERAAN("Vehicle Control", R.drawable.ic_kereta, Pandangan.KENDERAAN),
        ELEKTRONIK("BMW Electronics", R.drawable.ic_cip, Pandangan.KENDERAAN),
        MEMANDU("Driving", R.drawable.ic_stereng, Pandangan.MEMANDU),
        LAMPU("Lighting", R.drawable.ic_lampu, Pandangan.LAMPU),
        ADAS("ADAS", R.drawable.ic_adas, Pandangan.MEMANDU),
        VR("VR", R.drawable.ic_mik, Pandangan.KENDERAAN),
        RUPA("Appearance", R.drawable.ic_rupa, Pandangan.RUPA),
        SOLAT("Prayer Times", R.drawable.ic_masjid, Pandangan.KENDERAAN),
        SISTEM("System", R.drawable.ic_gear, Pandangan.KENDERAAN),
        TRIP("Trip Computer", R.drawable.ic_masa, Pandangan.TRIP)
    }

    var menu = Menu.PUSAT
        private set
    private val isi = FrameLayout(act)
    private val tajuk = HashMap<Menu, Pair<LinearLayout, View>>()
    // gelapkan belakang tulisan bila menu dibuka atas latar jalan
    private val teduh = View(act).apply {
        background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0x000B0E13, 0xE00B0E13.toInt(), 0xF00B0E13.toInt()))
    }
    private var segarTrip: (() -> Unit)? = null
    private val s get() = act.simpan()

    init {
        val kanan = act.baris(true)
        kanan.ruang(0, 8)
        for (m in Menu.entries) {
            val b = act.baris()
            b.background = tekanan(null)
            b.addView(act.ikon(m.ikon, 26), lp(26, 26, kiri = 22))
            b.addView(act.teks(m.nama, 18), lp(0, MUAT, 1f, kiri = 18))
            val garis = View(act).apply { background = bentuk(Rupa.aksen, 2) }
            b.addView(garis, lp(4, 44))
            b.setOnClickListener { buka(m) }
            tajuk[m] = b to garis
            kanan.addView(b, lp(PENUH, 66))
        }
        addView(teduh, fp(960, PENUH, Gravity.END))
        addView(isi, fp(PENUH, PENUH, kanan = LEBAR_MENU))
        addView(ScrollView(act).apply { isVerticalScrollBarEnabled = false; addView(kanan) }, fp(LEBAR_MENU, PENUH, Gravity.END, atas = 52))
    }

    fun buka(m: Menu) {
        menu = m
        act.pandang(m.pandang)
        teduh.visibility = if (m.pandang.senja > 0f) View.VISIBLE else View.GONE
        for ((k, v) in tajuk) {
            val c = if (k == m) terang(Rupa.aksen) else Rupa.PUTIH
            (v.first.getChildAt(0) as android.widget.ImageView).setColorFilter(c)
            (v.first.getChildAt(1) as TextView).setTextColor(c)
            v.second.background = bentuk(Rupa.aksen, 2)
            v.second.visibility = if (k == m) View.VISIBLE else View.INVISIBLE
        }
        segarTrip = null
        isi.removeAllViews()
        when (m) {
            Menu.PUSAT -> pusat()
            Menu.TRIP -> trip()
            else -> lajur {
                when (m) {
                    Menu.KENDERAAN -> kenderaan()
                    Menu.ELEKTRONIK -> { val h = HalamanElektronik(act, this@Kawalan); h.bina(this); segarTrip = { h.kemas() } }
                    Menu.MEMANDU -> memandu()
                    Menu.LAMPU -> lampu()
                    Menu.ADAS -> adas()
                    Menu.VR -> vr()
                    Menu.RUPA -> rupa()
                    Menu.SOLAT -> solat()
                    else -> sistem()
                }
            }
        }
    }

    fun segar() = segarTrip?.invoke()
    fun ulang() = buka(menu)

    private fun terang(c: Int) = Color.rgb(((Color.red(c) + 60).coerceAtMost(255)), (Color.green(c) + 50).coerceAtMost(255), (Color.blue(c) + 30).coerceAtMost(255))

    // ===== Alat bina =====

    // Lajur tetapan di sebelah kanan kereta
    private fun lajur(kerja: LinearLayout.() -> Unit) {
        val l = act.baris(true)
        l.ruang(0, 12, 30, 24)
        l.kerja()
        isi.addView(ScrollView(act).apply {
            isVerticalScrollBarEnabled = false
            addView(l)
        }, fp(560, PENUH, Gravity.END, atas = 50))
    }

    fun LinearLayout.bahagian(t: String) = addView(act.teks(t, 14, Rupa.PUDAR), lp(PENUH, MUAT, atas = 14, bawah = 6))

    fun LinearLayout.nota(t: String) = addView(act.teks(t, 13, Rupa.PUDAR, baris = 4), lp(PENUH, MUAT, atas = 6, bawah = 8))

    fun LinearLayout.barisSet(t: String, sub: String?, hujung: View, bila: (() -> Unit)? = null) {
        val b = act.baris()
        b.minimumHeight = 64.px
        val k = act.baris(true)
        k.addView(act.teks(t, 18, tebal = true))
        if (sub != null) k.addView(act.teks(sub, 13, Rupa.PUDAR, baris = 3), lp(MUAT, MUAT, atas = 5))
        b.addView(k, lp(0, MUAT, 1f, atas = 8, bawah = 8, kanan = 20))
        b.addView(hujung)
        if (bila != null) {
            b.background = tekanan(null)
            b.setOnClickListener { bila() }
        }
        addView(b, lp(PENUH, MUAT))
    }

    fun LinearLayout.suis(t: String, sub: String?, kunci: String, asal: Boolean, bila: (Boolean) -> Unit = {}) {
        val v = Suis(act, act.tetapan(kunci, asal)) {
            s.edit().putBoolean(kunci, it).apply()
            bila(it)
        }
        barisSet(t, sub, v) { v.tukar() }
    }

    fun LinearLayout.pergi(t: String, sub: String?, bila: () -> Unit) = barisSet(t, sub, act.ikon(R.drawable.ic_kanan, 26, Rupa.PUDAR), bila)

    private fun jubin(ikon: Int, nama: String, hidup: Boolean, bila: () -> Unit, lintang: Boolean = false) = act.baris(!lintang, Gravity.CENTER).apply {
        background = tekanan(bentuk(if (hidup) Rupa.aksen else Rupa.JUBIN, 6))
        addView(act.ikon(ikon, if (lintang) 22 else 28))
        addView(act.teks(nama, if (lintang) 17 else 14, baris = 2).apply { gravity = Gravity.CENTER }, if (lintang) lp(MUAT, MUAT, kiri = 12) else lp(MUAT, MUAT, atas = 8))
        setOnClickListener { bila() }
    }

    private fun LinearLayout.warna(senarai: List<Pair<String, Int>>, kini: Int, bila: (Int) -> Unit) {
        val b = act.baris()
        for ((n, c) in senarai) b.addView(FrameLayout(act).apply {
            contentDescription = n
            if (c == kini) background = bentuk(0, 28, Rupa.PUTIH)
            addView(View(act).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c); setStroke(1, 0x55FFFFFF) } }, fp(38, 38, Gravity.CENTER))
            setOnClickListener { bila(c); ulang() }
        }, lp(52, 52, kanan = 8))
        addView(b, lp(PENUH, 60))
    }

    // ===== Halaman =====

    private fun pusat() {
        isi.addView(act.baris().apply {
            background = tekanan(null)
            ruang(24, 0)
            addView(act.teks("Sound", 18, tebal = true), lp(0, MUAT, 1f))
            addView(act.ikon(R.drawable.ic_kanan, 26, Rupa.PUDAR))
            setOnClickListener { act.tetapanAndroid(Settings.ACTION_SOUND_SETTINGS) }
        }, fp(340, 54, Gravity.START, kiri = 20, atas = 62))
        val b = act.baris()
        val ambien = act.tetapan("ambien", true)
        for (v in listOf(
            jubin(R.drawable.ic_bluetooth, "Bluetooth", false, { act.tetapanAndroid(Settings.ACTION_BLUETOOTH_SETTINGS) }),
            jubin(R.drawable.ic_wifi, "Wi-Fi", false, { act.tetapanAndroid(Settings.ACTION_WIFI_SETTINGS) }),
            jubin(R.drawable.ic_masa, "Trip\nComputer", false, { buka(Menu.TRIP) }),
            jubin(R.drawable.ic_skrin, "Screen Off", false, { act.skrinGelap() }),
            jubin(R.drawable.ic_ambien, "Ambient\nLight", ambien, {
                s.edit().putBoolean("ambien", !ambien).apply()
                act.segarRupa()
                ulang()
            })
        )) b.addView(v, lp(104, 92, kanan = 12))
        isi.addView(b, fp(MUAT, MUAT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, bawah = 20))
    }

    private fun LinearLayout.kenderaan() {
        suis("Auto Open Maps", "Buka peta bila kereta mula bergerak", "auto_peta", false)
        suis("Speed Compensated Volume", "Kuatkan bunyi sedikit bila laju di lebuh raya", "vol_laju", false)
        suis("Keep Screen On", "Skrin tak padam sendiri", "skrin_hidup", true) { act.segarRupa() }
        pergi("BMW Electronics", "Data CAN dari skrin, OBD dan modul BMW") { buka(Menu.ELEKTRONIK) }
    }

    private fun LinearLayout.memandu() {
        addView(act.teks("Drive Mode", 18, tebal = true), lp(PENUH, MUAT, atas = 6, bawah = 12))
        val kini = s.getInt("mod", 3)
        for (r in 0..1) {
            val b = act.baris()
            for (c in 0..1) {
                val i = r * 2 + c
                val (n, k) = listOf("Sport" to R.drawable.ic_bendera, "Comfort" to R.drawable.ic_selesa, "ECO" to R.drawable.ic_daun, "Adaptive" to R.drawable.ic_cip)[i]
                b.addView(jubin(k, n, i == kini, {
                    s.edit().putInt("mod", i).apply()
                    act.segarRupa()
                    ulang()
                }, true), lp(0, 56, 1f, kiri = if (c == 1) 10 else 0))
            }
            addView(b, lp(PENUH, MUAT, bawah = 10))
        }
        nota("Menukar warna paparan sahaja. Mod Sport/Comfort sebenar BMW tak berubah.")
        suis("Drive Mode Linkage", "Ambient light ikut drive mode", "mod_ambien", true) { act.segarRupa(); ulang() }
        bahagian("Driving Assistance")
        suis("Speed Alert", "Bunyi bila melebihi ${act.hadLaju} km/h", "amaran_laju", true)
        pergi("Trip Computer", "Jarak, masa, laju dan data enjin") { buka(Menu.TRIP) }
        bahagian("Traffic")
        val tt = Trafik.kunci(act) != null
        if (tt) {
            suis("Show Traffic On Map", "Jalan jem diwarnakan kuning, oren dan merah", "trafik_peta", true) { act.peta?.trafikPeta() }
            suis("Auto Switch To Faster Route", "Tukar jalan sendiri tanpa tanya bila ada jalan lebih laju", "trafik_auto", false)
        }
        pergi(if (tt) "Change TomTom Key" else "Connect Traffic", if (tt) "Trafik hidup. Laluan disemak setiap 3 minit" else "Sekali sahaja, percuma: scan QR dengan phone") { sediaTrafik() }
        if (tt) pergi("Disconnect Traffic", "Padam kunci dari player ini") {
            s.edit().remove("tt_kunci").apply()
            act.peta?.trafikPeta()
            ulang()
        }
        bahagian("Navigation")
        suis("Light Map By Day", "Peta cerah waktu siang, gelap waktu malam", "peta_siang", true) { act.peta?.warnaPeta() }
        suis("Big Junction View", "Tunjuk simpang besar bila dah dekat nak belok", "simpang_besar", true)
        suis("Toll, R&R And Camera Alerts", "Suara bagitahu tol, R&R dan kamera AES di depan", "amaran_jalan", true)
        bahagian("Last Parking")
        suis("Save Last Parking", "Simpan bila kunci dimatikan, atau selepas berhenti 4 minit", "parkir", true) { act.aturServis(); ulang() }
        val r = act.parkirAkhir()
        pergi("Show Last Parking", r?.let { act.waktu(it.masa) + if (it.dekat.isBlank()) "" else "  ·  dekat ${it.dekat}" } ?: "Belum ada rekod") { act.bukaParkir() }
        pergi("Park Here Now", "Simpan dan hantar lokasi sekarang, tanpa tunggu kunci dimatikan") { act.parkirSini() }
        val sambung = s.getLong("tg_chat", 0L) != 0L
        suis("Send To Telegram", "Hantar lokasi ke phone kau secara automatik", "parkir_tg", false) { hidup -> if (hidup && s.getLong("tg_chat", 0L) == 0L) sediaTelegram() }
        pergi(if (sambung) "Reconnect Telegram" else "Connect Telegram", if (sambung) "Bersambung ke @${s.getString("tg_bot", "")}" else "Sekali sahaja: scan QR dengan phone") { sediaTelegram() }
        if (sambung) {
            pergi("Send Test", s.getString("tg_status", null) ?: "Hantar lokasi sekarang untuk cuba") { ujiTelegram() }
            pergi("Disconnect Telegram", "Padam bot dari player ini") {
                s.edit().remove("tg_token").remove("tg_chat").remove("tg_bot").remove("tg_status").putBoolean("parkir_tg", false).apply()
                ulang()
            }
        }
        nota("Lokasi dihantar terus dari player ke bot Telegram kau sendiri. Player perlu ada internet semasa kunci dimatikan.")
    }

    private fun qr(t: String): android.graphics.Bitmap {
        val m = com.google.zxing.qrcode.QRCodeWriter().encode(t, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0)
        val w = m.width
        val b = android.graphics.Bitmap.createBitmap(IntArray(w * m.height) { if (m[it % w, it / w]) Color.BLACK else Color.WHITE }, w, m.height, android.graphics.Bitmap.Config.ARGB_8888)
        return android.graphics.Bitmap.createScaledBitmap(b, w * 8, m.height * 8, false)
    }

    fun sediaTrafik() {
        val alamat = Telegram.alamat() ?: return Toast.makeText(act, "Sambung player ke hotspot phone kau dulu", Toast.LENGTH_LONG).show()
        val kod = Telegram.kodRawak()
        var d: android.app.AlertDialog? = null
        val laman = LamanTrafik(kod) { k ->
            Trafik(k, Trafik.ujian ?: Trafik.ASAS).uji()
            s.edit().putString("tt_kunci", k).commit()
            act.runOnUiThread {
                d?.dismiss()
                act.peta?.trafikPeta()
                Toast.makeText(act, "Trafik dah hidup", Toast.LENGTH_LONG).show()
                if (menu == Menu.MEMANDU) ulang()
            }
        }
        val b = act.baris()
        b.ruang(24, 14)
        b.addView(android.widget.ImageView(act).apply { setImageBitmap(qr("http://$alamat:${laman.port}/$kod")) }, lp(250, 250))
        b.addView(act.teks("1. Player mesti guna hotspot phone kau, atau wifi yang sama.\n\n2. Scan QR ni dengan kamera phone, dan ikut langkah di situ.\n\n3. Jangan tutup tetingkap ni sampai siap.", 17, 0xFF30343C.toInt(), baris = 12), lp(0, MUAT, 1f, kiri = 22))
        d = android.app.AlertDialog.Builder(act, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert).setView(b).setNegativeButton("Close", null).setCancelable(false).create()
        d.setOnDismissListener { laman.tutup() }
        d.show()
    }

    // Phone membuka laman kecil dalam player, menampal token, kemudian menekan Start pada bot
    private fun sediaTelegram() {
        val alamat = Telegram.alamat() ?: return Toast.makeText(act, "Sambung player ke hotspot phone kau dulu", Toast.LENGTH_LONG).show()
        val kod = Telegram.kodRawak()
        val status = act.teks("Menunggu phone…", 17, 0xFF1E5FC0.toInt(), true, 3)
        var buka = true
        var token: String? = null
        var bot = ""
        val laman = LamanTelegram(kod) { t ->
            bot = Telegram(t).namaBot()
            token = t
            act.runOnUiThread { status.text = "Token betul. Sekarang tekan START dalam bot @$bot." }
            bot
        }
        val b = act.baris()
        b.ruang(24, 14)
        b.addView(android.widget.ImageView(act).apply { setImageBitmap(qr("http://$alamat:${laman.port}/$kod")) }, lp(250, 250))
        val k = act.baris(true)
        k.addView(act.teks("1. Player mesti guna hotspot phone kau, atau wifi yang sama.\n\n2. Scan QR ni dengan kamera phone, dan ikut langkah di situ.\n\n3. Jangan tutup tetingkap ni sampai siap.", 17, 0xFF30343C.toInt(), baris = 12), lp(PENUH, MUAT))
        k.addView(status, lp(PENUH, MUAT, atas = 18))
        b.addView(k, lp(0, MUAT, 1f, kiri = 22))
        val d = android.app.AlertDialog.Builder(act, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert).setView(b).setNegativeButton("Close", null).setCancelable(false).create()
        d.setOnDismissListener { buka = false; laman.tutup() }
        d.show()
        kotlin.concurrent.thread(isDaemon = true) {
            while (buka) {
                Thread.sleep(2500)
                val t = token ?: continue
                val chat = runCatching { Telegram(t).cariPenerima(kod) }.getOrNull() ?: continue
                if (!buka) break
                s.edit().putString("tg_token", t).putLong("tg_chat", chat).putString("tg_bot", bot).remove("tg_status").putBoolean("parkir_tg", true).commit()
                runCatching { Telegram(t).teks(chat, "BMW Launcher dah bersambung. Bila kau parking, lokasi kereta akan sampai di sini.") }
                act.runOnUiThread {
                    if (d.isShowing) d.dismiss()
                    Toast.makeText(act, "Telegram dah bersambung", Toast.LENGTH_LONG).show()
                    if (menu == Menu.MEMANDU) ulang()
                }
                break
            }
        }
    }

    private fun ujiTelegram() {
        val l = act.penderia.terakhir()
        Toast.makeText(act, "Menghantar…", Toast.LENGTH_SHORT).show()
        kotlin.concurrent.thread {
            val e = act.hantarParkir(act.parkirAkhir() ?: RekodParkir(l.latitude, l.longitude, "", System.currentTimeMillis()), 1)
            act.runOnUiThread {
                Toast.makeText(act, e ?: "Dihantar. Semak Telegram kau.", Toast.LENGTH_LONG).show()
                if (menu == Menu.MEMANDU) ulang()
            }
        }
    }

    private fun LinearLayout.lampu() {
        suis("Ambient Light", "Cahaya di bawah kereta pada paparan", "ambien", true) { act.segarRupa() }
        val pilih = s.getInt("aksen", BIRU)
        addView(act.teks("Colour", 18, tebal = true), lp(PENUH, MUAT, atas = 12, bawah = 8))
        warna(listOf("Blue" to BIRU, "Cyan" to 0xFF0891B2.toInt(), "Green" to HIJAU, "Orange" to 0xFFE06A10.toInt(), "Red" to MERAH, "Purple" to 0xFF7C3AED.toInt()), pilih) {
            s.edit().putInt("aksen", it).putBoolean("mod_ambien", false).apply()
            act.segarRupa()
        }
        suis("Auto Headlights on Display", "Lampu BMW 3D menyala selepas Maghrib", "lampu_auto", true) { act.segarRupa() }
        bahagian("Screen")
        val bar = SeekBar(act).apply {
            max = 100
            progress = (act.cerah * 100).roundToInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(b: SeekBar?, p: Int, u: Boolean) { if (u) act.setCerah(p / 100f) }
                override fun onStartTrackingTouch(b: SeekBar?) {}
                override fun onStopTrackingTouch(b: SeekBar?) {}
            })
        }
        barisSet("Brightness", null, bar.apply { layoutParams = lp(280, 48) })
        suis("Dim at Night", "Malapkan skrin sedikit waktu malam", "malap_malam", true) { act.segarRupa() }
    }

    private fun LinearLayout.adas() {
        suis("Speed Alert", "Bunyi amaran bila melebihi had", "amaran_laju", true)
        val had = act.teks("${act.hadLaju} km/h", 18, tebal = true).apply { gravity = Gravity.CENTER }
        val b = act.baris()
        fun ubah(d: Int) {
            act.hadLaju = (act.hadLaju + d).coerceIn(30, 160)
            had.text = "${act.hadLaju} km/h"
        }
        b.addView(act.ikon(R.drawable.ic_kiri, 26, Rupa.PUTIH, 9) { ubah(-10) })
        b.addView(had, lp(100, MUAT))
        b.addView(act.ikon(R.drawable.ic_kanan, 26, Rupa.PUTIH, 9) { ubah(10) })
        barisSet("Alert Speed", null, b)
        suis("Rest Reminder", "Ingatkan berehat selepas 2 jam memandu", "rehat", true)
        nota("Radar dan kamera asal BMW terus berfungsi seperti biasa. App ini tak boleh membacanya, jadi amaran di sini guna GPS sahaja.")
    }

    private fun LinearLayout.vr() {
        suis("Voice Guidance", "Arahan suara semasa navigasi", "suara_nav", true)
        suis("Player Voice Engine", "Sebut nama jalan guna suara player. Kalau tiada, suara app digunakan", "suara_player", false)
        pergi("Test Voice", "In 300 meters, turn right") {
            if (act.suara.senyap) Toast.makeText(act, "Volume media 0. Kuatkan dulu", Toast.LENGTH_SHORT).show()
            act.suara.cakap(listOf("m300", "belok_kanan"), "In 300 meters, turn right")
        }
        pergi("Voice Command", "Tekan, kemudian cakap") { act.arahanSuara() }
        bahagian("Contoh")
        nota("“Navigate to KLCC”   “Pergi ke Mid Valley”\n“Balik rumah”   “Petrol berdekatan”\n“Main lagu”   “Lagu seterusnya”   “Buka YouTube”")
    }

    private fun LinearLayout.rupa() {
        addView(act.teks("BMW Colour", 18, tebal = true), lp(PENUH, MUAT, atas = 6, bawah = 8))
        warna(CAT, s.getInt("cat", CAT[0].second)) {
            s.edit().putInt("cat", it).apply()
            act.segarRupa()
        }
        bahagian("Home Wallpaper")
        val gambar = s.getString("dinding", null) != null
        val latar = if (gambar) null else s.getString("latar", null) ?: Suasana.AUTO
        val semua = Suasana.entries.map { it.name to it.nama } + (Suasana.AUTO to "Auto")
        val ikon = listOf(R.drawable.ic_c_separa, R.drawable.ic_c_cerah, R.drawable.ic_ambien, R.drawable.ic_c_malam, R.drawable.ic_masa)
        val pilihan = semua.mapIndexed { i, (k, n) -> jubin(ikon[i], n, latar == k, { act.pilihSuasana(k); ulang() }, true) } +
            jubin(R.drawable.ic_gambar, "My Picture", gambar, { act.pilihDinding() }, true)
        for (r in pilihan.chunked(3)) {
            val b = act.baris()
            r.forEachIndexed { i, v -> b.addView(v, lp(0, 56, 1f, kiri = if (i == 0) 0 else 10)) }
            addView(b, lp(PENUH, MUAT, atas = 8))
        }
        if (gambar) suis("Show BMW On Picture", "Letak kereta 3D di depan gambar", "dinding_kereta", true) { act.segarLatar() }
        nota("Auto: tukar sendiri ikut waktu.\nMy Picture: pilih gambar sendiri dari player.")
    }

    private fun LinearLayout.solat() {
        val o = act.solat
        pergi("Zone", o.zon ?: "Tekan untuk pilih zon") { o.pilihZon() }
        for (i in 0..5) {
            val hi = i == o.seterusnya
            val b = act.baris()
            if (hi) b.background = bentuk(Rupa.aksen, 6)
            b.ruang(16, 0)
            b.addView(act.teks(Solat.NAMA[i], 19, tebal = hi), lp(0, MUAT, 1f))
            if (hi) b.addView(act.teks(o.info, 14, 0xDDFFFFFF.toInt()), lp(MUAT, MUAT, kanan = 18))
            b.addView(act.teks(o.masa[i], 21, tebal = true))
            addView(b, lp(PENUH, 58))
        }
    }

    private fun LinearLayout.sistem() {
        pergi("Song Info Access", if (act.media.izin) "On" else "Beri izin supaya tajuk lagu dipaparkan") { act.tetapanAndroid("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS") }
        pergi("Default Launcher", "Jadikan ini skrin Home") { act.tetapanAndroid(Settings.ACTION_HOME_SETTINGS) }
        pergi("Shortcut Apps", "Tukar app untuk Phone, Music, Radio dan Phone Link") { act.ubahSlot() }
        pergi("Display", null) { act.tetapanAndroid(Settings.ACTION_DISPLAY_SETTINGS) }
        pergi("Location", null) { act.tetapanAndroid(Settings.ACTION_LOCATION_SOURCE_SETTINGS) }
        pergi("Android Settings", null) { act.startActivity(Intent(Settings.ACTION_SETTINGS)) }
        nota("BMW Launcher ${act.packageManager.getPackageInfo(act.packageName, 0).versionName}  ·  Data peta © OpenStreetMap contributors, tempat © Overture Maps Foundation, Foursquare")
        nota("Graphics: ${act.prestasi()}")
    }

    private fun trip() {
        val p = act.penderia
        val nilai = ArrayList<Pair<TextView, () -> String>>()
        val l = act.baris(true)
        fun kotak(b: LinearLayout, nama: String, f: () -> String) {
            val k = act.baris(true)
            k.background = bentuk(0xB0141A23.toInt(), 8)
            k.ruang(18, 16)
            val v = act.teks(f(), 27, tebal = true)
            k.addView(v)
            k.addView(act.teks(nama, 14, Rupa.PUDAR), lp(MUAT, MUAT, atas = 8))
            nilai.add(v to f)
            b.addView(k, lp(0, MUAT, 1f, kiri = if (b.childCount == 0) 0 else 12))
        }
        val senarai = listOf<Pair<String, () -> String>>(
            "Speed" to { "${p.laju.roundToInt()} km/h" },
            "Engine Speed" to { if (p.rpm >= 0) "${p.rpm} rpm" else "--" },
            "Trip" to { String.format(java.util.Locale.US, "%.1f km", p.jarakTrip / 1000) },
            "Driving Time" to { "${p.masaTrip / 3_600_000} h ${p.masaTrip / 60_000 % 60} min" },
            "Average Speed" to { if (p.masaTrip > 10_000) "${(p.jarakTrip * 3600 / p.masaTrip).roundToInt()} km/h" else "--" },
            "Fuel Level" to { p.teksMinyak ?: "--" },
            "Coolant" to { p.penyejuk?.let { "$it °C" } ?: "--" },
            "Engine Oil" to { p.minyakEnjin?.let { "$it °C" } ?: "--" },
            "Turbo Boost" to { p.turbo?.let { String.format(java.util.Locale.US, "%.2f bar", it) } ?: "--" },
            "Battery" to { p.volt ?: "--" },
            "Outside" to { p.luar?.let { "$it °C" } ?: "--" }
        )
        for (r in senarai.chunked(2)) {
            val b = act.baris()
            for ((n, f) in r) kotak(b, n, f)
            l.addView(b, lp(PENUH, MUAT, bawah = 12))
        }
        l.addView(act.teks("Reset trip", 17, tebal = true).apply {
            gravity = Gravity.CENTER
            background = tekanan(bentuk(Rupa.JUBIN, 8))
            setOnClickListener { p.resetTrip(); segar() }
        }, lp(PENUH, 50))
        isi.addView(ScrollView(act).apply { isVerticalScrollBarEnabled = false; addView(l) }, fp(520, PENUH, Gravity.END, atas = 62, kanan = 30))
        segarTrip = { for ((v, f) in nilai) v.text = f() }
    }

    companion object {
        const val LEBAR_MENU = 250
        const val BIRU = 0xFF0A5CFF.toInt()
        const val MERAH = 0xFFD91F2C.toInt()
        const val HIJAU = 0xFF12A150.toInt()
        val CAT = listOf(
            "Alpine White" to 0xFFE6E8EC.toInt(), "Silverstone" to 0xFF9EA6B0.toInt(), "Mineral Grey" to 0xFF50565E.toInt(), "Black Sapphire" to 0xFF101319.toInt(),
            "Yas Marina Blue" to 0xFF2A6FBE.toInt(), "Sakhir Orange" to 0xFFCC5C14.toInt(), "Austin Yellow" to 0xFFD9A90C.toInt(), "Melbourne Red" to 0xFFA3141C.toInt()
        )
    }
}
