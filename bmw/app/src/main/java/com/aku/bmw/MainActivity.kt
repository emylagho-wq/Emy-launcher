package com.aku.bmw

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.speech.RecognizerIntent
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.roundToInt

class MainActivity : Activity() {

    enum class Halaman { UTAMA, KAWALAN, PETA, SOLAT }

    lateinit var penderia: Penderia
        private set
    lateinit var media: Media
        private set
    lateinit var solat: Solat
        private set
    lateinit var suara: Suara
        private set
    var peta: Peta? = null
        private set
    var cuaca: Cuaca? = null
        private set
    var namaKawasan: String? = null
        private set
    var cerah = 0.8f
        private set
    var hadLaju: Int
        get() = simpan().getInt("had", 110)
        set(v) = simpan().edit().putInt("had", v).apply()

    private lateinit var akar: FrameLayout
    private lateinit var adegan: Adegan3D
    private lateinit var dinding: ImageView
    private lateinit var badan: FrameLayout
    private lateinit var utama: Utama
    private lateinit var kawalan: Kawalan
    private lateinit var jam: TextView
    private lateinit var petua: TextView
    private lateinit var isyarat: ImageView
    private lateinit var gps: ImageView
    private lateinit var tLaju: TextView
    private lateinit var tVol: TextView
    private lateinit var tCerah: TextView
    private val dok = HashMap<Halaman, ImageView>()
    private var laci: View? = null
    private var gelap: View? = null
    private var kini = Halaman.UTAMA
    private var siap = false
    private var hidup = false

    private val audio by lazy { getSystemService(AUDIO_SERVICE) as AudioManager }
    private val pemasa = Handler(Looper.getMainLooper())
    private var iPetua = 0
    private var cuacaPada = -10_000_000L
    private var cuacaDi: Location? = null
    private var sedangCuaca = false
    private var amaranPada = 0L
    private var amaranPintu = 0L
    private var panduSejak = 0L
    private var berhentiSejak = 0L
    private var dahAutoPeta = false
    private var volTambah = 0
    private var cariGeo: String? = null

    private val detik = object : Runnable {
        override fun run() {
            jam.text = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getDefault() }.format(Date())
            iPetua = (iPetua + 1) % PETUA.size
            petua.text = PETUA[iPetua]
            solat.kemas()
            segarLatar()
            muatCuaca(false)
            status()
            pemasa.postDelayed(this, 15_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        penuh()
        cerah = simpan().getFloat("cerah", 0.8f)
        penderia = Penderia(this) { if (siap) paparKereta() }
        penderia.bilaLokasi = { l ->
            peta?.lokasi(l)
            jagaParkir(l)
            if (siap) paparKereta()
        }
        media = Media(this) { if (siap) utama.kemas() }
        solat = Solat(this) { if (siap) { segarLampu(); utama.kemas(); peta?.warnaPeta(); if (kini == Halaman.SOLAT || kawalan.menu == Kawalan.Menu.SOLAT) kawalan.ulang() } }
        suara = Suara(this)
        akar = FrameLayout(this)
        akar.setBackgroundColor(0xFF0E131A.toInt())
        adegan = Adegan3D(this)
        akar.addView(adegan, FrameLayout.LayoutParams(PENUH, PENUH))
        akar.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l > 8 && (r - l != or - ol || b - t != ob - ot)) akar.post { bina() }
        }
        setContentView(akar)
        val f = android.content.IntentFilter()
        for (a in KUNCI_MATI) f.addAction(a)
        f.addAction(Intent.ACTION_SCREEN_ON)
        f.addAction(Intent.ACTION_POWER_CONNECTED)
        registerReceiver(kunciMati, f)
        niat(intent)
    }

    // Bina (atau bina semula) semua paparan bila saiz skrin diketahui
    private fun bina() {
        val w = akar.width
        val h = akar.height
        if (w < h || w < 8) return
        Rupa.kira(w, h)
        peta?.let { it.musnah(); peta = null }
        while (akar.childCount > 1) akar.removeViewAt(1)
        laci = null
        gelap = null

        dinding = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; visibility = View.GONE }
        akar.addView(dinding, fp(PENUH, PENUH, bawah = DOK))
        badan = FrameLayout(this)
        badan.setOnTouchListener(seretKereta())
        akar.addView(badan, fp(PENUH, PENUH, bawah = DOK))
        utama = Utama(this)
        badan.addView(utama, fp(PENUH, PENUH))
        kawalan = Kawalan(this)
        badan.addView(kawalan, fp(PENUH, PENUH))
        binaStatus()
        binaDok()
        siap = true
        muatDinding()
        segarRupa()
        halaman(kini)
        if (hidup) mulaPenderia()
        cariGeo?.let { q -> cariGeo = null; halaman(Halaman.PETA); peta?.pergi(q) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun seretKereta() = object : View.OnTouchListener {
        private var x = 0f
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) x = e.x
            if (e.actionMasked == MotionEvent.ACTION_MOVE) {
                adegan.seret(e.x - x)
                x = e.x
            }
            return true
        }
    }

    private fun binaStatus() {
        val b = FrameLayout(this)
        val kiri = baris()
        kiri.addView(ikon(R.drawable.ic_orang, 22, 0xFFC9CED8.toInt(), 8) { halaman(Halaman.KAWALAN, Kawalan.Menu.SISTEM) })
        isyarat = ikon(R.drawable.ic_isyarat, 18, 0xFFC9CED8.toInt(), 8) { tetapanAndroid(Settings.ACTION_WIFI_SETTINGS) }
        gps = ikon(R.drawable.ic_gps, 18, 0xFFC9CED8.toInt(), 8) { tetapanAndroid(Settings.ACTION_LOCATION_SOURCE_SETTINGS) }
        kiri.addView(isyarat)
        kiri.addView(gps)
        b.addView(kiri, fp(MUAT, PENUH, Gravity.START, kiri = 14))
        val t = baris(graviti = Gravity.CENTER)
        t.background = tekanan(null)
        t.ruang(16, 0)
        t.addView(View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF19D3F0.toInt(), 0xFF0B45D8.toInt())).apply { shape = GradientDrawable.OVAL }
        }, lp(22, 22))
        petua = teks(PETUA[0], 15, 0xFFC9CED8.toInt())
        t.addView(petua, lp(MUAT, MUAT, kiri = 10))
        t.setOnClickListener { arahanSuara() }
        b.addView(t, fp(MUAT, PENUH, Gravity.CENTER_HORIZONTAL))
        val kanan = baris()
        kanan.addView(ikon(R.drawable.ic_loceng, 20, 0xFFC9CED8.toInt(), 8) { bukaNotis() })
        jam = teks("--:--", 19, tebal = true)
        kanan.addView(jam, lp(MUAT, MUAT, kiri = 8))
        b.addView(kanan, fp(MUAT, PENUH, Gravity.END, kanan = 24))
        akar.addView(b, fp(PENUH, 50, Gravity.TOP))
    }

    private fun binaDok() {
        val d = baris()
        d.setBackgroundColor(Rupa.DOK)
        d.isClickable = true
        d.ruang(14, 0)
        fun tambah(v: View, berat: Float) = d.addView(FrameLayout(this).apply { addView(v, fp(MUAT, MUAT, Gravity.CENTER)) }, lp(0, PENUH, berat))
        fun butang(res: Int, bila: () -> Unit, lama: (() -> Unit)? = null) = ikon(res, 27, Rupa.PUTIH, 14) { bila() }.apply {
            if (lama != null) setOnLongClickListener { lama(); true }
        }
        fun langkah(res: Int, t: TextView, ubah: (Int) -> Unit) = baris().apply {
            addView(ikon(R.drawable.ic_kiri, 24, Rupa.PUTIH, 12) { ubah(-1) })
            addView(ikon(res, 21, 0xFFC9CED8.toInt()))
            t.gravity = Gravity.CENTER
            addView(t, lp(42, MUAT))
            addView(ikon(R.drawable.ic_kanan, 24, Rupa.PUTIH, 12) { ubah(1) })
        }
        tambah(butang(R.drawable.ic_telefon, { slot("Phone", "") }, { ubahSlot("Phone") }), 1f)
        dok[Halaman.PETA] = butang(R.drawable.ic_nav, { halaman(Halaman.PETA) }).also { tambah(it, 1f) }
        tambah(butang(R.drawable.ic_muzik, { bukaMuzik() }, { ubahSlot("Music") }), 1f)
        tVol = teks("", 20, tebal = true)
        tambah(langkah(R.drawable.ic_suara, tVol) { volume(it) }, 2.3f)
        val l = baris(true, Gravity.CENTER)
        tLaju = teks("0", 27, tebal = true)
        tLaju.gravity = Gravity.CENTER
        l.addView(tLaju, lp(100, MUAT))
        l.addView(teks("km/h", 12, Rupa.PUDAR), lp(MUAT, MUAT, atas = 3))
        l.setOnClickListener { halaman(Halaman.KAWALAN, Kawalan.Menu.TRIP) }
        tambah(l, 1.5f)
        tCerah = teks("", 20, tebal = true)
        tambah(langkah(R.drawable.ic_cerah, tCerah) { setCerah(((cerah * 10).roundToInt() + it) / 10f) }, 2.3f)
        dok[Halaman.KAWALAN] = butang(R.drawable.ic_gear, { halaman(Halaman.KAWALAN, if (kini == Halaman.UTAMA) Kawalan.Menu.PUSAT else null) }).also { tambah(it, 1f) }
        tambah(butang(R.drawable.ic_grid, { if (laci == null) bukaLaci() else tutupLaci() }), 1f)
        dok[Halaman.UTAMA] = butang(R.drawable.ic_home, { halaman(Halaman.UTAMA) }).also { tambah(it, 1f) }
        akar.addView(d, fp(PENUH, DOK, Gravity.BOTTOM))
    }

    // ===== Halaman =====

    fun halaman(h: Halaman, menu: Kawalan.Menu? = null) {
        if (!siap) return
        tutupLaci()
        val papar = if (h == Halaman.SOLAT) Halaman.KAWALAN else h
        kini = papar
        utama.visibility = if (papar == Halaman.UTAMA) View.VISIBLE else View.GONE
        kawalan.visibility = if (papar == Halaman.KAWALAN) View.VISIBLE else View.GONE
        if (papar == Halaman.PETA) {
            val p = peta ?: runCatching { Peta(this, penderia, suara) }.onFailure { Log.e("Peta", "enjin peta", it) }.getOrNull()?.also {
                peta = it
                it.bilaNav = {
                    if (kini == Halaman.UTAMA) utama.kemas()
                    aturServis()
                }
                badan.addView(it, 0, fp(PENUH, PENUH))
            }
            if (p == null) {
                Toast.makeText(this, "Player ini tak menyokong enjin peta (perlu OpenGL ES 3.0)", Toast.LENGTH_LONG).show()
                return halaman(Halaman.UTAMA)
            }
            adegan.visibility = View.GONE
            p.tunjuk()
        } else {
            peta?.sorok()
            adegan.visibility = View.VISIBLE
        }
        segarLatar()
        when (papar) {
            Halaman.UTAMA -> { pandang(Pandangan.UTAMA); utama.kemas() }
            Halaman.KAWALAN -> kawalan.buka(if (h == Halaman.SOLAT) Kawalan.Menu.SOLAT else menu ?: kawalan.menu)
            else -> {}
        }
        for ((k, v) in dok) v.setColorFilter(if (k == papar) 0xFF4C8DFF.toInt() else Rupa.PUTIH)
    }

    fun pandang(p: Pandangan) = adegan.pandang(p)

    fun prestasi() = adegan.maklumat() + "  ·  Maps " + simpan().getInt("peta_fps", 0).let { if (it > 0) "$it fps" else "- fps" } + simpan().getInt("peta_ringan", 0).let { if (it > 0) " (light $it)" else "" }

    // ===== Rupa =====

    fun segarRupa() {
        val s = simpan()
        val ikut = tetapan("mod_ambien", true)
        Rupa.aksen = if (ikut) warnaMod(s.getInt("mod", 3)) else s.getInt("aksen", Kawalan.BIRU)
        adegan.rupa(s.getInt("cat", Kawalan.CAT[0].second), Rupa.aksen, tetapan("ambien", true))
        if (tetapan("skrin_hidup", true)) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        segarLatar()
        segarLampu()
        setCerah(cerah)
        volume(0)
    }

    // Adaptive: biru, bertukar hijau bila jimat dan merah bila laju
    private fun warnaMod(m: Int) = when (m) {
        0 -> Kawalan.MERAH
        1 -> Kawalan.BIRU
        2 -> Kawalan.HIJAU
        else -> if (penderia.laju > 100f) Kawalan.MERAH else if (penderia.laju in 50f..85f) Kawalan.HIJAU else Kawalan.BIRU
    }

    private fun segarLampu() {
        adegan.kemaskini(penderia.laju, penderia.brek, !solat.siang && tetapan("lampu_auto", true))
        terapCerah()
    }

    fun setCerah(v: Float) {
        cerah = v.coerceIn(0.05f, 1f)
        simpan().edit().putFloat("cerah", cerah).apply()
        tCerah.text = "${(cerah * 10).roundToInt()}"
        terapCerah()
    }

    private fun terapCerah() {
        val malam = !solat.siang && tetapan("malap_malam", true)
        val a = window.attributes
        val baru = (cerah * if (malam) 0.55f else 1f).coerceAtLeast(0.02f)
        if (a.screenBrightness != baru) {
            a.screenBrightness = baru
            window.attributes = a
        }
    }

    fun skrinGelap() {
        val v = View(this)
        v.setBackgroundColor(Color.BLACK)
        v.setOnClickListener { akar.removeView(v); gelap = null; terapCerah() }
        akar.addView(v, FrameLayout.LayoutParams(PENUH, PENUH))
        gelap = v
        window.attributes = window.attributes.apply { screenBrightness = 0.01f }
        Toast.makeText(this, "Sentuh skrin untuk hidupkan semula", Toast.LENGTH_SHORT).show()
    }

    private fun failDinding() = File(filesDir, "dinding.jpg")

    private var gambarLatar: Bitmap? = null
    private var gambarCerah = false

    private fun muatDinding() {
        gambarLatar = if (simpan().getString("dinding", null) == null) null
        else BitmapFactory.decodeFile(failDinding().path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 })
        // cahaya pada kereta ikut gambar cerah atau gelap
        gambarCerah = gambarLatar?.let { g ->
            val k = Bitmap.createScaledBitmap(g, 16, 16, true)
            var j = 0
            for (y in 0 until 16) for (x in 0 until 16) k.getPixel(x, y).let { j += Color.red(it) * 3 + Color.green(it) * 6 + Color.blue(it) }
            j / 2560 > 95
        } ?: false
        segarLatar()
    }

    fun segarLatar() {
        val g = gambarLatar
        val kereta = tetapan("dinding_kereta", true)
        dinding.setImageBitmap(if (kereta) null else g)
        dinding.visibility = if (kini == Halaman.UTAMA && g != null && !kereta) View.VISIBLE else View.GONE
        adegan.latar(
            when { g == null -> Suasana.pilih(simpan().getString("latar", null)); gambarCerah -> Suasana.SIANG; else -> Suasana.MALAM },
            if (kereta) g else null
        )
    }

    fun pilihSuasana(kunci: String) {
        simpan().edit().putString("latar", kunci).apply()
        buangDinding()
    }

    fun pilihDinding() {
        val i = Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
        if (runCatching { startActivityForResult(Intent.createChooser(i, "Pilih gambar"), KOD_GAMBAR) }.isFailure)
            Toast.makeText(this, "Tiada app gambar dalam player", Toast.LENGTH_SHORT).show()
    }

    fun buangDinding() {
        simpan().edit().remove("dinding").apply()
        failDinding().delete()
        muatDinding()
    }

    private fun simpanDinding(u: Uri) = thread {
        val ok = runCatching {
            // kecilkan supaya tak makan memori
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(u).use { BitmapFactory.decodeStream(it, null, o) }
            o.inSampleSize = 1
            while (o.outWidth / (o.inSampleSize * 2) >= akar.width.coerceAtLeast(1024) || max(o.outWidth, o.outHeight) / o.inSampleSize > 2048) o.inSampleSize *= 2
            o.inJustDecodeBounds = false
            val b = contentResolver.openInputStream(u).use { BitmapFactory.decodeStream(it, null, o) }!!
            failDinding().outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        }.isSuccess
        runOnUiThread {
            if (ok) {
                simpan().edit().putString("dinding", "ya").apply()
                muatDinding()
                halaman(Halaman.UTAMA)
            } else Toast.makeText(this, "Gambar tak dapat dibuka", Toast.LENGTH_SHORT).show()
        }
    }

    // ===== Data langsung =====

    private fun paparKereta() {
        semakUndur()
        penderia.kepala.let { k -> adegan.pintu(PINTU_3D.map { k.terbuka(it) == true }) }
        val v = penderia.laju
        "${v.roundToInt()}".let { if (tLaju.text.toString() != it) tLaju.text = it }
        val s = simpan()
        if (tetapan("mod_ambien", true) && s.getInt("mod", 3) == 3 && warnaMod(3) != Rupa.aksen) {
            Rupa.aksen = warnaMod(3)
            adegan.rupa(s.getInt("cat", Kawalan.CAT[0].second), Rupa.aksen, tetapan("ambien", true))
        }
        segarLampu()
        kawalan.segar()
        gps.setColorFilter(if (penderia.adaGps) 0xFF35D07F.toInt() else 0xFF6B7380.toInt())

        val kiniMs = SystemClock.uptimeMillis()
        // amaran laju
        val lebih = v > hadLaju + 2 && tetapan("amaran_laju", true)
        (if (lebih) 0xFFFF5A52.toInt() else Rupa.PUTIH).let { if (tLaju.currentTextColor != it) tLaju.setTextColor(it) }
        if (lebih && kiniMs - amaranPada > 12_000L) {
            amaranPada = kiniMs
            bunyi()
        }
        // pintu yang diajar dalam BMW Electronics
        if (v > 8f && kiniMs - amaranPintu > 15_000L && tetapan("amaran_pintu", true)) penderia.kepala.pintuTerbuka.takeIf { it.isNotEmpty() }?.let { t ->
            amaranPintu = kiniMs
            bunyi()
            Toast.makeText(this, t.joinToString { it.nama } + " terbuka", Toast.LENGTH_LONG).show()
        }
        // rehat selepas 2 jam; berhenti 15 minit dikira rehat
        if (v > 5f) {
            if (panduSejak == 0L || berhentiSejak > 0L && kiniMs - berhentiSejak > 900_000L) panduSejak = kiniMs
            berhentiSejak = 0L
            if (kiniMs - panduSejak > 7_200_000L && tetapan("rehat", true)) {
                panduSejak = kiniMs
                bunyi()
                Toast.makeText(this, "Dah 2 jam memandu. Berehat sekejap.", Toast.LENGTH_LONG).show()
            }
        } else if (berhentiSejak == 0L) berhentiSejak = kiniMs
        if (v > 10f && !dahAutoPeta && tetapan("auto_peta", false)) {
            dahAutoPeta = true
            if (kini == Halaman.UTAMA) halaman(Halaman.PETA)
        }
        // volume ikut laju, dengan jurang supaya tak berubah-ubah
        val sasar = if (!tetapan("vol_laju", false)) 0 else if (v > 100f) 2 else if (v > 70f) 1 else if (v < 60f) 0 else volTambah
        if (sasar != volTambah && !(sasar == 1 && volTambah == 2 && v > 90f)) {
            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, (audio.getStreamVolume(AudioManager.STREAM_MUSIC) + sasar - volTambah).coerceAtLeast(0), 0) }
            volTambah = sasar
            volume(0)
        }
    }

    private fun bunyi() = runCatching {
        val t = ToneGenerator(AudioManager.STREAM_MUSIC, 90)
        t.startTone(ToneGenerator.TONE_PROP_BEEP2, 350)
        pemasa.postDelayed({ t.release() }, 600)
    }

    private fun volume(arah: Int) {
        if (arah != 0) runCatching { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, arah, 0) }
        tVol.text = "${audio.getStreamVolume(AudioManager.STREAM_MUSIC)}"
    }

    @Suppress("DEPRECATION")
    private fun status() {
        val ada = runCatching { (getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager).activeNetworkInfo?.isConnected == true }.getOrDefault(false)
        isyarat.setImageResource(if (ada) R.drawable.ic_isyarat else R.drawable.ic_tiada_net)
        gps.setColorFilter(if (penderia.adaGps) 0xFF35D07F.toInt() else 0xFF6B7380.toInt())
        volume(0)
        utama.kemas()
    }

    fun muatCuaca(paksa: Boolean) {
        val l = penderia.lokasi ?: return
        val kiniMs = SystemClock.uptimeMillis()
        val d = cuacaDi
        val pindah = d == null || d.distanceTo(l) > 3000f
        if (sedangCuaca || !paksa && !pindah && kiniMs - cuacaPada < 1_800_000L) return
        sedangCuaca = true
        thread {
            val c = runCatching { Servis.cuaca(l.latitude, l.longitude) }.getOrNull()
            val k = if (pindah || namaKawasan == null) runCatching { Servis.kawasan(l.latitude, l.longitude) }.getOrNull() else namaKawasan
            runOnUiThread {
                sedangCuaca = false
                if (c != null) {
                    cuaca = c
                    cuacaPada = kiniMs
                    cuacaDi = l
                }
                if (k != null) namaKawasan = k
                if (siap) utama.kemas()
            }
        }
    }

    // ===== App =====

    fun tetapanAndroid(aksi: String) {
        if (runCatching { startActivity(Intent(aksi)) }.isFailure) runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    @SuppressLint("WrongConstant", "PrivateApi")
    private fun bukaNotis() {
        runCatching { Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(getSystemService("statusbar")) }
    }

    private fun buka(pakej: String?): Boolean {
        if (pakej.isNullOrEmpty()) return false
        val i = packageManager.getLaunchIntentForPackage(pakej) ?: return false
        return runCatching { startActivity(i) }.isSuccess.also { if (it) appAkhir = pakej }
    }

    // ===== Kamera undur =====

    private val undur = Undur()
    private var appAkhir: String? = null            // app terakhir yang dibuka dari launcher
    private var sebelumKamera: String? = null

    // Yang dipilih, atau app bernama iDrive
    private fun appKamera(): String? = simpan().getString("app_Kamera", null) ?: kameraDijumpai
    private val kameraDijumpai: String? by lazy { senaraiApp().firstOrNull { it.nama.lowercase().replace(" ", "").let { n -> "idrive" in n } }?.pakej }

    fun namaKamera(): String? = appKamera()?.let { p -> runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(p, 0)).toString() }.getOrNull() }
    fun bolehTindih() = android.os.Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(this)
    fun mintaTindih() {
        if (runCatching { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }.isFailure)
            Toast.makeText(this, "Skrin ini tak ada halaman kebenaran itu", Toast.LENGTH_LONG).show()
    }

    private fun kameraHidup() = tetapan("undur_auto", true) && penderia.kepala.dikenal.containsKey(Guna.UNDUR)
    private fun perluLatar() = tetapan("parkir", true) || kameraHidup()

    private fun semakUndur() {
        if (!kameraHidup()) return
        when (undur.semak(penderia.kepala.terbuka(Guna.UNDUR), SystemClock.uptimeMillis())) {
            Undur.Buat.BUKA -> {
                val p = appKamera() ?: return
                sebelumKamera = if (hidup) packageName else appAkhir ?: packageName
                packageManager.getLaunchIntentForPackage(p)?.let { runCatching { startActivity(it) } }
            }
            Undur.Buat.TUTUP -> {
                val p = sebelumKamera ?: return
                sebelumKamera = null
                if (p == appKamera()) return
                val i = if (p == packageName) Intent(this, MainActivity::class.java).putExtra("kekal", true) else packageManager.getLaunchIntentForPackage(p)
                i?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { runCatching { startActivity(it) } }
            }
            null -> {}
        }
        if (penderia.kepala.terbuka(Guna.UNDUR) == false && sebelumKamera != null) {
            pemasa.removeCallbacks(tutupKamera)
            pemasa.postDelayed(tutupKamera, Undur.TANGGUH + 100)
        }
    }
    private val tutupKamera = Runnable { semakUndur() }

    // Buka app yang disimpan untuk satu butang; kalau belum ada, minta pilih
    fun slot(nama: String, asal: String) {
        if (buka(simpan().getString("app_$nama", asal))) return
        if (nama == "Phone" && runCatching { startActivity(Intent(Intent.ACTION_DIAL)) }.isSuccess) return
        ubahSlot(nama)
    }

    fun bukaMuzik() {
        if (!buka(simpan().getString("app_Music", null)) && !buka(media.pakej)) ubahSlot("Music")
    }

    fun ubahSlot(nama: String, bila: () -> Unit = {}) {
        val a = senaraiApp()
        AlertDialog.Builder(this).setTitle("Pilih app untuk $nama")
            .setItems(a.map { it.nama }.toTypedArray()) { _, i ->
                simpan().edit().putString("app_$nama", a[i].pakej).apply()
                Toast.makeText(this, "$nama: ${a[i].nama}", Toast.LENGTH_SHORT).show()
                bila()
            }.show()
    }

    fun ubahSlot() {
        val n = arrayOf("Phone", "Music", "Radio", "CarPlay", "Android Auto")
        AlertDialog.Builder(this).setTitle("Butang mana?").setItems(n) { _, i -> ubahSlot(n[i]) }.show()
    }

    private class App(val nama: String, val pakej: String, val info: android.content.pm.ResolveInfo)

    private fun senaraiApp(): List<App> =
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { App(it.loadLabel(packageManager).toString(), it.activityInfo.packageName, it) }
            .sortedBy { it.nama.lowercase() }

    private fun bukaLaci() {
        val lajur = (akar.width / 150.px).coerceIn(5, 12)
        val g = GridLayout(this).apply { columnCount = lajur }
        val lebar = (akar.width - 80.px) / lajur
        val apps = senaraiApp()
        val gambar = ArrayList<ImageView>()
        for (a in apps) {
            val k = baris(true, Gravity.CENTER)
            k.background = tekanan(null)
            val v = ImageView(this)
            gambar.add(v)
            k.addView(v, lp(62, 62))
            k.addView(teks(a.nama, 15).apply { gravity = Gravity.CENTER }, lp(PENUH, MUAT, atas = 10, kiri = 6, kanan = 6))
            k.setOnClickListener { tutupLaci(); buka(a.pakej) }
            k.setOnLongClickListener {
                AlertDialog.Builder(this).setTitle(a.nama).setItems(arrayOf("App info", "Uninstall")) { _, i ->
                    val u = Uri.parse("package:${a.pakej}")
                    runCatching { startActivity(Intent(if (i == 0) Settings.ACTION_APPLICATION_DETAILS_SETTINGS else Intent.ACTION_DELETE, u)) }
                }.show()
                true
            }
            g.addView(k, GridLayout.LayoutParams().apply { width = lebar; height = 136.px })
        }
        thread { apps.forEachIndexed { i, a -> runCatching { a.info.loadIcon(packageManager) }.getOrNull()?.let { d -> runOnUiThread { gambar[i].setImageDrawable(d) } } } }
        val f = FrameLayout(this)
        f.setBackgroundColor(0xF20B0F16.toInt())
        f.isClickable = true
        f.addView(ScrollView(this).apply { clipToPadding = false; ruang(40, 64, 40, 20); addView(g) }, fp(PENUH, PENUH))
        akar.addView(f, akar.indexOfChild(badan) + 1, fp(PENUH, PENUH, bawah = DOK))
        laci = f
    }

    private fun tutupLaci() {
        laci?.let { akar.removeView(it) }
        laci = null
    }

    // ===== Navigasi =====

    fun keTempat(kunci: String) {
        halaman(Halaman.PETA)
        val t = Tempat.dari(simpan().getString(kunci, null))
        if (t != null) peta?.pratonton(t) else {
            Toast.makeText(this, "Cari tempat, kemudian tekan ${if (kunci == "rumah") "Set Home" else "Set Work"}", Toast.LENGTH_LONG).show()
            peta?.bukaCari()
        }
    }

    fun cariTempat() {
        halaman(Halaman.PETA)
        peta?.bukaCari()
    }

    // ===== Suara =====

    fun arahanSuara() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ms-MY")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Navigate to KLCC / Balik rumah / Main lagu")
        if (runCatching { startActivityForResult(i, KOD_SUARA) }.isFailure)
            Toast.makeText(this, "Player ini tiada pengecam suara (perlu app Google)", Toast.LENGTH_LONG).show()
    }

    private fun faham(asal: String) {
        val t = asal.lowercase().trim()
        fun ada(vararg k: String) = k.any { t.contains(it) }
        val tujuan = Regex("^(?:tolong )?(?:navigate|navigasi|pergi|bawa(?: aku| saya)?|go|drive|jalan)(?: ke| to)? (.+)$").find(t)?.groupValues?.get(1)
        when {
            ada("rumah", "navigate home", "go home") && !ada("rumah sakit") -> keTempat("rumah")
            ada("pejabat", "tempat kerja", "office", "to work") -> keTempat("kerja")
            ada("petrol", "minyak", "fuel") -> { halaman(Halaman.PETA); peta?.dekatNama("Petrol") }
            ada("masjid", "surau") && tujuan == null -> { halaman(Halaman.PETA); peta?.dekatNama("Masjid") }
            ada("simpan parking", "parking sini", "parkir sini", "save parking") -> parkirSini()
            ada("last parking", "parking tadi", "mana kereta", "parking mana", "mana parking") -> bukaParkir()
            ada("parking", "parkir") -> { halaman(Halaman.PETA); peta?.dekatNama("Parking") }
            tujuan != null -> { halaman(Halaman.PETA); peta?.pergi(tujuan) }
            ada("seterusnya", "next") -> media.depan()
            ada("sebelum", "previous") -> media.lepas()
            ada("radio") -> slot("Radio", "")
            ada("berhenti", "pause", "stop") -> if (media.main) media.mainJeda()
            ada("lagu", "muzik", "music", "play") -> if (!media.main) media.mainJeda()
            t.startsWith("buka ") || t.startsWith("open ") -> {
                val n = t.substringAfter(' ')
                if (senaraiApp().firstOrNull { it.nama.lowercase().contains(n) }?.let { buka(it.pakej) } != true) Toast.makeText(this, "App \"$n\" tiada", Toast.LENGTH_SHORT).show()
            }
            else -> Toast.makeText(this, "Tak faham: \"$asal\"", Toast.LENGTH_LONG).show()
        }
    }

    // ===== Kitar hayat =====

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(kod: Int, hasil: Int, data: Intent?) {
        super.onActivityResult(kod, hasil, data)
        if (hasil != RESULT_OK) return
        if (kod == KOD_GAMBAR) data?.data?.let { simpanDinding(it) }
        if (kod == KOD_SUARA) data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { faham(it) }
    }

    // App lain boleh hantar alamat terus ke peta ini melalui pautan geo:
    private fun niat(i: Intent?) {
        val u = i?.data ?: return
        if (u.scheme != "geo") return
        val s = u.schemeSpecificPart
        val q = Regex("[?&]q=([^&]+)").find(s)?.groupValues?.get(1)?.replace('+', ' ')
        val titik = Regex("^(-?[0-9.]+),(-?[0-9.]+)").find(q ?: s)
        val a = titik?.groupValues?.get(1)?.toDoubleOrNull()
        val o = titik?.groupValues?.get(2)?.toDoubleOrNull()
        if (a != null && o != null && (a != 0.0 || o != 0.0)) {
            val nama = Regex("\\((.+)\\)").find(q ?: "")?.groupValues?.get(1) ?: "Shared location"
            simpan().edit().putString("geo", Tempat(nama, "", a, o).json().toString()).apply()
            if (siap) bukaGeo()
        } else if (q != null) {
            if (siap) { halaman(Halaman.PETA); peta?.pergi(q) } else cariGeo = q
        }
    }

    private fun bukaGeo() {
        val t = Tempat.dari(simpan().getString("geo", null)) ?: return
        simpan().edit().remove("geo").apply()
        halaman(Halaman.PETA)
        peta?.pratonton(t)
    }

    // ===== Last parking =====

    private val pengesan = PengesanParkir()
    private val kunciMati = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context, i: Intent) {
            if (!tetapan("parkir", true)) return
            if (i.action == Intent.ACTION_SCREEN_ON || i.action == Intent.ACTION_POWER_CONNECTED) return penderia.mula()
            val p = pengesan.kunciMati(SystemClock.elapsedRealtime()) ?: return
            simpanParkir(p.lat, p.lon)
            // dah parkir: hentikan GPS supaya player boleh tidur dan tak makan bateri kereta
            pemasa.postDelayed({ if (!hidup && peta?.nav == null) penderia.henti() }, 5000L)
        }
    }

    fun sediaTrafik() = kawalan.sediaTrafik()
    fun aturServis() = PanduServis.atur(this, peta?.nav, perluLatar() && checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)

    private fun jagaParkir(l: Location) {
        if (!tetapan("parkir", true)) return
        pengesan.lokasi(SystemClock.elapsedRealtime(), l.latitude, l.longitude, penderia.laju, if (l.hasAccuracy()) l.accuracy else 20f)?.let { simpanParkir(it.lat, it.lon) }
    }

    fun parkirAkhir() = RekodParkir.dari(simpan().getString("parkir_akhir", null))
    fun waktu(t: Long): String = SimpleDateFormat("d/M h:mm a", Locale.US).format(Date(t))

    fun simpanParkir(a: Double, o: Double) {
        val t = System.currentTimeMillis()
        // simpan dulu: kuasa mungkin terputus bila-bila masa
        simpan().edit().putString("parkir_akhir", RekodParkir(a, o, "", t).json()).commit()
        val kunci = (getSystemService(POWER_SERVICE) as android.os.PowerManager).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "bmw:parkir")
        kunci.acquire(90_000L)
        thread {
            try {
                val dekat = runCatching { Tempatan.buka(this)?.sekitar(a, o, 0.15, 40)?.minByOrNull { Geo.jarak(a, o, it.lat, it.lon) }?.nama }.getOrNull() ?: ""
                val r = RekodParkir(a, o, dekat, t)
                simpan().edit().putString("parkir_akhir", r.json()).commit()
                runOnUiThread {
                    peta?.parkir()
                    Toast.makeText(this, "Tempat parking disimpan", Toast.LENGTH_SHORT).show()
                }
                if (tetapan("parkir_tg", false)) hantarParkir(r, 4)
            } finally {
                runCatching { kunci.release() }
            }
        }
    }

    // Utas latar sahaja. Pulangkan null kalau berjaya.
    fun hantarParkir(r: RekodParkir, cuba: Int): String? {
        val token = simpan().getString("tg_token", null) ?: return "Belum sambung ke Telegram"
        val chat = simpan().getLong("tg_chat", 0L).takeIf { it != 0L } ?: return "Belum sambung ke Telegram"
        var ralat: String? = null
        for (i in 0 until cuba) {
            ralat = runCatching { Telegram(token).parkir(chat, r, waktu(r.masa)) }.exceptionOrNull()?.let { (it as? Telegram.Ralat)?.message ?: "Tak dapat dihantar" }
            if (ralat == null) break
            if (i < cuba - 1) Thread.sleep(6000L * (i + 1))
        }
        simpan().edit().putString("tg_status", if (ralat == null) "Dihantar ${waktu(System.currentTimeMillis())}" else "Gagal: $ralat").commit()
        return ralat
    }

    // Simpan (dan hantar) sekarang, untuk player yang terus terputus kuasa bila kunci dimatikan
    fun parkirSini() = penderia.terakhir().let { simpanParkir(it.latitude, it.longitude) }

    fun bukaParkir() {
        val r = parkirAkhir() ?: return Toast.makeText(this, "Belum ada rekod parking", Toast.LENGTH_SHORT).show()
        halaman(Halaman.PETA)
        peta?.tunjukParkir(r)
    }

    private fun mulaPenderia() {
        penderia.mula()
        media.mula()
        pemasa.removeCallbacks(detik)
        pemasa.post(detik)
        paparKereta()
        aturServis()
        bukaGeo()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent?.data != null) niat(intent) else if (intent?.getBooleanExtra("kekal", false) != true) halaman(Halaman.UTAMA)
    }

    override fun onResume() {
        super.onResume()
        hidup = true
        penuh()
        adegan.onResume()
        if (siap) {
            if (kini == Halaman.PETA) peta?.tunjuk()
            mulaPenderia()
        }
    }

    override fun onPause() {
        hidup = false
        pemasa.removeCallbacks(detik)
        // semasa navigasi, GPS terus jalan supaya arahan suara tetap kedengaran di bawah app lain
        if (peta?.nav == null && !perluLatar()) penderia.henti()
        media.henti()
        adegan.onPause()
        peta?.sorok()
        super.onPause()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(kunciMati) }
        penderia.henti()
        PanduServis.atur(this, null)
        peta?.musnah()
        suara.tutup()
        super.onDestroy()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        peta?.ingatanRendah()
    }

    override fun onRequestPermissionsResult(kod: Int, izin: Array<out String>, hasil: IntArray) {
        super.onRequestPermissionsResult(kod, izin, hasil)
        if (hasil.firstOrNull() == PackageManager.PERMISSION_GRANTED) penderia.mula()
    }

    override fun onWindowFocusChanged(fokus: Boolean) {
        super.onWindowFocusChanged(fokus)
        if (fokus) penuh()
    }

    @Suppress("DEPRECATION")
    private fun penuh() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    // Ini skrin Home: butang back hanya tutup apa yang terbuka
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            gelap != null -> gelap?.performClick()
            laci != null -> tutupLaci()
            kini == Halaman.PETA && peta?.undur() == true -> {}
            else -> halaman(Halaman.UTAMA)
        }
    }

    private companion object {
        // skrin padam atau kuasa terputus = kunci dimatikan. Dua yang akhir digunakan oleh sesetengah player.
        val KUNCI_MATI = listOf(Intent.ACTION_SCREEN_OFF, Intent.ACTION_SHUTDOWN, Intent.ACTION_POWER_DISCONNECTED, "com.fyt.boot.ACCOFF", "com.microntek.accoff")
        const val DOK = 82
        const val KOD_GAMBAR = 21
        const val KOD_SUARA = 22
        val PETUA = listOf(
            "Tap and say \"Navigate to KLCC\"", "Tap and say \"Balik rumah\"", "Tap and say \"Petrol berdekatan\"",
            "Tap and say \"Main lagu\"", "Tap and say \"Buka YouTube\""
        )
    }
}
