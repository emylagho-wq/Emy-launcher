package com.aku.launcher

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private val simpanan by lazy { getSharedPreferences("butang", MODE_PRIVATE) }
    private val zonMasa = TimeZone.getTimeZone("Asia/Kuala_Lumpur")

    private lateinit var akar: FrameLayout
    private lateinit var papan: PapanUtama
    private lateinit var adegan: Adegan3D
    private lateinit var panel: FrameLayout
    private lateinit var teater: Teater
    private lateinit var kunciPandu: TextView
    private lateinit var penderia: Penderia
    private lateinit var media: Media
    private var pelayar: Pelayar? = null
    private var laci: Laci? = null
    private var tiraiLaci: View? = null
    private var video: View? = null
    private var anim: ValueAnimator? = null
    private var besar = false
    private var memandu = false
    private var u = 1f

    // Nama slot dok (kunci simpanan) dan pakej asal. Kosong = pilih sendiri.
    private val slot = listOf(
        "Telefon" to "",
        "Waze" to "com.waze",
        "Kamera" to "",
        "Bluetooth" to "",
        "Muzik" to "com.spotify.music"
    )

    private val kunciSolat = listOf("fajr", "syuruk", "dhuhr", "asr", "maghrib", "isha")
    private val namaSolat = listOf("Subuh", "Syuruk", "Zohor", "Asar", "Maghrib", "Isyak")
    private var masaSolat = Array(6) { "--:--" }
    private var siang = true
    private var sedangMuat = false

    private val pemasa = Handler(Looper.getMainLooper())
    private val kemaskini = object : Runnable {
        override fun run() {
            paparSolat()
            paparStatus()
            // segar semula tepat bila minit bertukar
            pemasa.postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L + 50L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN)
        penuh()

        papan = PapanUtama(this)
        adegan = Adegan3D(this)
        penderia = Penderia(this) { paparKereta() }
        media = Media(this) { paparMedia() }
        adegan.bilaTitik = { t -> runOnUiThread { papan.setTitik(t) } }
        papan.bila = { t, lama -> tekan(t, lama) }
        papan.seret = { adegan.seret(it) }
        papan.profil = simpanan.getString("profil", null) ?: "Easy Entry"

        teater = Teater(this)
        teater.bila = { bukaSaluran(it) }
        kunciPandu = TextView(this).apply {
            text = "Theater hanya boleh digunakan semasa kereta berhenti"
            gravity = Gravity.CENTER
            isClickable = true
            visibility = View.GONE
        }
        panel = FrameLayout(this).apply {
            visibility = View.GONE
            isClickable = true
            addView(teater, FrameLayout.LayoutParams(-1, -1))
            addView(kunciPandu, FrameLayout.LayoutParams(-1, -1))
        }

        akar = FrameLayout(this)
        akar.addView(adegan, FrameLayout.LayoutParams(-1, -1))
        akar.addView(papan, FrameLayout.LayoutParams(-1, -1))
        akar.addView(panel, FrameLayout.LayoutParams(-1, -1))
        akar.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) akar.post { susun() }
        }
        setContentView(akar)
        segarTema()
    }

    override fun onResume() {
        super.onResume()
        penuh()
        adegan.onResume()
        muatIkon()
        penderia.mula()
        media.mula()
        if (panel.visibility == View.VISIBLE && !memandu) pelayar?.sambung()
        pemasa.post(kemaskini)
    }

    override fun onPause() {
        pemasa.removeCallbacks(kemaskini)
        penderia.henti()
        media.henti()
        pelayar?.rehat()
        adegan.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        pelayar?.musnah()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(kod: Int, izin: Array<out String>, hasil: IntArray) {
        super.onRequestPermissionsResult(kod, izin, hasil)
        if (hasil.firstOrNull() == PackageManager.PERMISSION_GRANTED) penderia.mula()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        // butang Home ditekan semasa sudah di sini
        tutupLaci()
        setBesar(false)
        tutupPanel()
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

    // ===== Susun atur =====

    private fun susun() {
        if (akar.width < 8) return
        u = Tema.unit(akar.width, akar.height)
        kunciPandu.setTextSize(TypedValue.COMPLEX_UNIT_PX, 22f * u)
        panel.layoutParams = FrameLayout.LayoutParams(-1, -1).apply {
            if (!besar) {
                leftMargin = (akar.width * PapanUtama.PANEL).toInt()
                topMargin = (PapanUtama.BAR * u).toInt()
                bottomMargin = (PapanUtama.DOK * u).toInt()
            }
        }
    }

    private fun setBesar(v: Boolean) {
        if (besar == v) return
        besar = v
        susun()
    }

    private fun gerak(ke: Float) {
        anim?.cancel()
        if (ke > 0f) panel.visibility = View.VISIBLE
        anim = ValueAnimator.ofFloat(papan.belah, ke).apply {
            duration = 420
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener {
                val t = it.animatedValue as Float
                papan.belah = t
                adegan.belah(t)
                panel.translationX = (1f - t) * akar.width * (1f - PapanUtama.PANEL)
                if (t == 0f && ke == 0f) panel.visibility = View.GONE
            }
            start()
        }
    }

    private fun bukaTeater() {
        setBesar(false)
        pelayar?.let { it.rehat(); it.visibility = View.GONE }
        teater.visibility = View.VISIBLE
        papan.terakhir = Ikon.TEATER
        bukaPanel()
    }

    private fun bukaPelayar(url: String? = null) {
        var p = pelayar
        if (p == null) {
            p = runCatching { Pelayar(this, u) }.getOrNull()
            if (p == null) {
                Toast.makeText(this, "Android System WebView tiada dalam player ini", Toast.LENGTH_LONG).show()
                return
            }
            p.bilaBesar = { setBesar(!besar) }
            p.bilaVideo = { tukarVideo(it) }
            panel.addView(p, 1, FrameLayout.LayoutParams(-1, -1))
            pelayar = p
            if (url == null) p.mula()
        }
        p.visibility = View.VISIBLE
        if (!memandu) p.sambung()
        teater.visibility = View.GONE
        if (url != null) p.pergi(url)
        papan.terakhir = Ikon.WEB
        bukaPanel()
    }

    private fun bukaPanel() {
        tutupLaci()
        papan.panelBuka = true
        if (papan.belah < 1f) gerak(1f)
        papan.invalidate()
    }

    private fun tutupPanel() {
        if (!papan.panelBuka) return
        setBesar(false)
        papan.panelBuka = false
        pelayar?.rehat()
        gerak(0f)
    }

    private fun tukarVideo(v: View?) {
        video?.let { akar.removeView(it) }
        video = v
        if (v != null) {
            v.setBackgroundColor(Color.BLACK)
            akar.addView(v, FrameLayout.LayoutParams(-1, -1))
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun bukaSaluran(s: Saluran) {
        if (s.pakej.none { buka(it) }) bukaPelayar(s.url)
    }

    // ===== Sentuhan =====

    private fun tekan(t: PapanUtama.Tekan, lama: Boolean) {
        when (t) {
            PapanUtama.Tekan.KUNCI, PapanUtama.Tekan.LAJU -> {}
            PapanUtama.Tekan.PROFIL -> tanya("Nama profil", papan.profil) {
                simpanan.edit().putString("profil", it).apply()
                papan.profil = it.ifBlank { "Easy Entry" }
                papan.invalidate()
            }
            PapanUtama.Tekan.REKOD -> ketikSlot(2, lama)
            PapanUtama.Tekan.WIFI -> tetapan(Settings.ACTION_WIFI_SETTINGS)
            PapanUtama.Tekan.SOLAT -> senaraiSolat()
            PapanUtama.Tekan.MEDIA -> when {
                !media.izin -> mintaMedia()
                media.pakej?.let { buka(it) } == true -> {}
                else -> ketikSlot(4, false)
            }
            PapanUtama.Tekan.LEPAS -> media.lepas()
            PapanUtama.Tekan.MAIN -> { media.mainJeda(); pemasa.postDelayed({ paparMedia() }, 400) }
            PapanUtama.Tekan.DEPAN -> media.depan()
            PapanUtama.Tekan.LARAS -> tetapan(Settings.ACTION_SOUND_SETTINGS)
            PapanUtama.Tekan.CARI -> ketikSlot(4, lama)
            PapanUtama.Tekan.NAVIGASI -> ketikSlot(1, lama)
            PapanUtama.Tekan.RUMAH -> keTempat("rumah", "Alamat rumah", lama)
            PapanUtama.Tekan.KERJA -> keTempat("kerja", "Alamat tempat kerja", lama)
            PapanUtama.Tekan.KERETA -> when {
                lama -> menu()
                laci != null || papan.panelBuka -> { tutupLaci(); tutupPanel() }
                else -> menu()
            }
            PapanUtama.Tekan.SEMUA -> if (lama) tetapan(Settings.ACTION_SETTINGS) else if (laci != null) tutupLaci() else bukaLaci()
            PapanUtama.Tekan.TERAKHIR -> when {
                papan.panelBuka && laci == null -> tutupPanel()
                papan.terakhir == Ikon.WEB -> bukaPelayar()
                else -> bukaTeater()
            }
            PapanUtama.Tekan.VOL_TURUN -> { media.volume(-1); paparMedia() }
            PapanUtama.Tekan.VOL_NAIK -> { media.volume(1); paparMedia() }
            PapanUtama.Tekan.SENYAP -> { media.volume(android.media.AudioManager.ADJUST_TOGGLE_MUTE); pemasa.postDelayed({ paparMedia() }, 200) }
            else -> ketikSlot(t.ordinal - PapanUtama.Tekan.SLOT0.ordinal, lama)
        }
    }

    private fun tetapan(aksi: String) {
        if (runCatching { startActivity(Intent(aksi)) }.isFailure) runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun tanya(tajuk: String, asal: String, bila: (String) -> Unit) {
        val e = EditText(this)
        e.setSingleLine()
        e.setText(asal)
        AlertDialog.Builder(this).setTitle(tajuk).setView(e)
            .setPositiveButton("Simpan") { _, _ -> bila(e.text.toString().trim()) }
            .setNegativeButton("Batal", null).show()
    }

    private fun mintaMedia() {
        AlertDialog.Builder(this)
            .setTitle("Paparkan lagu semasa")
            .setMessage("Android perlukan izin \"Notification access\" untuk Launcher Aku supaya tajuk dan gambar lagu boleh dipaparkan. Hidupkan sekarang?")
            .setPositiveButton("Buka tetapan") { _, _ -> tetapan("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS") }
            .setNegativeButton("Buka app muzik") { _, _ -> ketikSlot(4, false) }
            .show()
    }

    private fun keTempat(kunci: String, tajuk: String, ubah: Boolean) {
        val a = simpanan.getString(kunci, "").orEmpty()
        if (ubah || a.isEmpty()) {
            tanya(tajuk, a) { simpanan.edit().putString(kunci, it).apply() }
            return
        }
        val niat = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(a)))
        val nav = simpanan.getString("Waze", "com.waze")
        if (runCatching { startActivity(Intent(niat).setPackage(nav)) }.isFailure &&
            runCatching { startActivity(niat) }.isFailure
        ) Toast.makeText(this, "Tiada app navigasi", Toast.LENGTH_SHORT).show()
    }

    private fun menu() {
        val mod = simpanan.getString("tema", "auto")
        val pilihan = arrayOf(
            "Waktu solat", "Zon solat", "Sambung adapter OBD",
            "Paparan: " + when (mod) { "siang" -> "sentiasa cerah"; "malam" -> "sentiasa gelap"; else -> "ikut matahari" },
            "Nama profil", "Tetapan Android"
        )
        AlertDialog.Builder(this).setTitle("Kereta").setItems(pilihan) { _, i ->
            when (i) {
                0 -> senaraiSolat()
                1 -> pilihZon()
                2 -> penderia.pilihObd()
                3 -> {
                    simpanan.edit().putString("tema", when (mod) { "auto" -> "siang"; "siang" -> "malam"; else -> "auto" }).apply()
                    segarTema()
                }
                4 -> tekan(PapanUtama.Tekan.PROFIL, false)
                5 -> tetapan(Settings.ACTION_SETTINGS)
            }
        }.show()
    }

    // ===== Dok dan laci app =====

    private fun ketikSlot(i: Int, lama: Boolean) {
        val (nama, asal) = slot[i]
        if (lama) {
            pilihApp { simpan(nama, it) }
            return
        }
        if (buka(simpanan.getString(nama, asal) ?: asal)) return
        when (nama) {
            "Telefon" -> if (runCatching { startActivity(Intent(Intent.ACTION_DIAL)) }.isFailure) pilihApp { simpan(nama, it) }
            "Bluetooth" -> tetapan(Settings.ACTION_BLUETOOTH_SETTINGS)
            else -> pilihApp { simpan(nama, it) }
        }
    }

    private fun muatIkon() {
        for ((i, s) in slot.withIndex()) {
            val pakej = simpanan.getString(s.first, s.second) ?: s.second
            papan.slot[i] = if (pakej.isEmpty() || packageManager.getLaunchIntentForPackage(pakej) == null) null
            else runCatching { packageManager.getApplicationIcon(pakej) }.getOrNull()
        }
        papan.invalidate()
    }

    private fun buka(pakej: String): Boolean {
        if (pakej.isEmpty()) return false
        val niat = packageManager.getLaunchIntentForPackage(pakej) ?: return false
        return runCatching { startActivity(niat) }.isSuccess
    }

    private fun simpan(nama: String, pakej: String) {
        simpanan.edit().putString(nama, pakej).apply()
        Toast.makeText(this, "Disimpan di butang $nama", Toast.LENGTH_SHORT).show()
        muatIkon()
    }

    private fun senaraiApp(): List<AppLaci> {
        val cari = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(cari, 0)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { r -> AppLaci(r.loadLabel(packageManager).toString(), r.activityInfo.packageName) { r.loadIcon(packageManager) } }
            .sortedBy { it.nama.lowercase() }
    }

    private fun pilihApp(bila: (String) -> Unit) {
        val apps = senaraiApp()
        AlertDialog.Builder(this)
            .setTitle("Pilih app")
            .setItems(apps.map { it.nama }.toTypedArray()) { _, i -> bila(apps[i].pakej) }
            .show()
    }

    private fun bukaLaci() {
        if (akar.width < 8) return
        val tirai = View(this)
        tirai.setOnClickListener { tutupLaci() }
        val bawah = (PapanUtama.DOK * u).toInt()
        akar.addView(tirai, FrameLayout.LayoutParams(-1, -1).apply { bottomMargin = bawah })

        val l = Laci(this, u)
        l.pantas(
            listOf(
                Triple(Ikon.WIFI, "Wi-Fi") { tetapan(Settings.ACTION_WIFI_SETTINGS) },
                Triple(Ikon.BLUETOOTH, "Bluetooth") { tetapan(Settings.ACTION_BLUETOOTH_SETTINGS) },
                Triple(Ikon.CERAH, "Display") { tetapan(Settings.ACTION_DISPLAY_SETTINGS) },
                Triple(Ikon.SUARA, "Sound") { tetapan(Settings.ACTION_SOUND_SETTINGS) },
                Triple(Ikon.PIN, "Location") { tetapan(Settings.ACTION_LOCATION_SOURCE_SETTINGS) },
                Triple(Ikon.GEAR, "Settings") { tetapan(Settings.ACTION_SETTINGS) }
            )
        )
        l.apps = listOf(
            AppLaci("Theater", ":teater") { IkonLukis(Ikon.TEATER, 0xFFE4E5E7.toInt()) },
            AppLaci("Browser", ":web") { IkonLukis(Ikon.WEB, Color.WHITE) },
            AppLaci("Solat", ":solat") { IkonLukis(Ikon.SOLAT, Color.WHITE, 0xFF0E9F6E.toInt()) }
        ) + senaraiApp()
        l.bilaApp = {
            when (it.pakej) {
                ":teater" -> bukaTeater()
                ":web" -> bukaPelayar()
                ":solat" -> { tutupLaci(); senaraiSolat() }
                else -> { tutupLaci(); buka(it.pakej) }
            }
        }
        l.bilaLama = { a ->
            if (!a.pakej.startsWith(":")) AlertDialog.Builder(this).setTitle("Letak ${a.nama} di butang")
                .setItems(slot.map { it.first }.toTypedArray()) { _, i -> simpan(slot[i].first, a.pakej) }.show()
        }
        val lebar = minOf((640f * u).toInt(), akar.width - (40f * u).toInt())
        val tinggi = minOf((490f * u).toInt(), akar.height - bawah - (20f * u).toInt())
        akar.addView(l, FrameLayout.LayoutParams(lebar, tinggi, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = bawah + (8f * u).toInt()
        })
        l.translationY = 40f * u
        l.alpha = 0f
        l.animate().translationY(0f).alpha(1f).setDuration(180).start()
        laci = l
        tiraiLaci = tirai
        papan.laciBuka = true
        papan.invalidate()
    }

    private fun tutupLaci() {
        laci?.let { akar.removeView(it) }
        tiraiLaci?.let { akar.removeView(it) }
        laci = null
        tiraiLaci = null
        papan.laciBuka = false
        papan.invalidate()
    }

    // ===== Paparan langsung =====

    private fun segarTema() {
        Tema.malam = when (simpanan.getString("tema", "auto")) { "siang" -> false; "malam" -> true; else -> !siang }
        panel.setBackgroundColor(Tema.latar)
        kunciPandu.setBackgroundColor(Tema.latar)
        kunciPandu.setTextColor(Tema.pudar)
        teater.invalidate()
        pelayar?.segar()
        paparKereta()
    }

    private fun paparKereta() {
        val v = penderia.laju
        papan.laju = Math.round(v)
        papan.rpm = penderia.rpm
        papan.suhu = penderia.suhu
        adegan.kemaskini(v, Tema.malam, penderia.brek)
        val pandu = if (memandu) v > 1f else v > 8f
        if (pandu != memandu) {
            memandu = pandu
            kunciPandu.visibility = if (pandu) View.VISIBLE else View.GONE
            if (pandu) {
                if (video != null) pelayar?.undur()
                setBesar(false)
                pelayar?.rehat()
            } else if (papan.panelBuka && papan.terakhir == Ikon.WEB) pelayar?.sambung()
        }
        papan.invalidate()
    }

    private fun paparMedia() {
        papan.lagu = media.tajuk ?: if (media.izin) "Tiada lagu dimainkan" else "Tekan untuk papar lagu"
        papan.artis = if (media.tajuk == null) "" else media.artis ?: " "
        papan.gambar = media.gambar
        papan.main = media.main
        papan.senyap = media.senyap
        papan.invalidate()
    }

    private fun paparStatus() {
        papan.jam = SimpleDateFormat("h:mm a", Locale.US).apply { timeZone = zonMasa }.format(Date()).lowercase()
        val b = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val ada = b != null && b.getBooleanExtra(BatteryManager.EXTRA_PRESENT, false)
        papan.bateri = if (ada) b!!.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / maxOf(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100)) else -1
        papan.mengecas = ada && b!!.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        @Suppress("DEPRECATION")
        papan.wifi = runCatching { (getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager).activeNetworkInfo?.isConnected == true }.getOrDefault(false)
        paparMedia()
    }

    // ===== Waktu solat =====

    private fun dua12(t: Long): String = SimpleDateFormat("h:mm a", Locale.US).apply { timeZone = zonMasa }.format(Date(t)).lowercase()

    private fun paparSolat(bolehMuat: Boolean = true) {
        val zon = simpanan.getString("zon", null)
        val kini = Calendar.getInstance(zonMasa)
        val tahun = kini.get(Calendar.YEAR)
        val bulan = kini.get(Calendar.MONTH) + 1
        val tarikh = kini.get(Calendar.DAY_OF_MONTH)

        val data: JSONObject? = runCatching {
            val j = JSONObject(simpanan.getString("jadual", "") ?: "")
            require(j.getString("zone") == zon && j.getInt("year") == tahun && j.getInt("month_number") == bulan)
            val senarai = j.getJSONArray("prayers")
            (0 until senarai.length()).map { senarai.getJSONObject(it) }.first { it.getInt("day") == tarikh }
        }.getOrNull()

        val sekarang = System.currentTimeMillis()
        papan.zon = if (zon != null) "Zon $zon" else ""
        if (data == null) {
            masaSolat = Array(6) { "--:--" }
            papan.solatTajuk = "Waktu solat"
            papan.solatInfo = if (zon == null) "Tekan untuk pilih zon" else "Menunggu internet"
            siang = kini.get(Calendar.HOUR_OF_DAY) in 7..18
        } else {
            val ms = kunciSolat.map { data.getLong(it) * 1000L }
            masaSolat = Array(6) { dua12(ms[it]) }
            val i = ms.indexOfFirst { it > sekarang }
            if (i >= 0) {
                val m = ((ms[i] - sekarang + 59_999L) / 60_000L).toInt()
                papan.solatTajuk = "${namaSolat[i]} ${masaSolat[i]}"
                papan.solatInfo = if (m < 60) "dalam $m min" else "dalam ${m / 60} j ${m % 60} min"
            } else {
                papan.solatTajuk = "Subuh esok"
                papan.solatInfo = "Isyak ${masaSolat[5]}"
            }
            siang = sekarang >= ms[1] && sekarang < ms[4]
        }
        segarTema()
        if (bolehMuat && zon != null && data == null) muatJadual(zon, tahun, bulan)
    }

    private fun senaraiSolat() {
        val zon = simpanan.getString("zon", null)
        if (zon == null) {
            pilihZon()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Waktu solat hari ini  ·  $zon")
            .setMessage(namaSolat.indices.joinToString("\n") { "${namaSolat[it]}:  ${masaSolat[it]}" })
            .setPositiveButton("Tutup", null)
            .setNeutralButton("Tukar zon") { _, _ -> pilihZon() }
            .show()
    }

    private fun baca(laluan: String): String {
        val c = URL("https://api.waktusolat.app/$laluan").openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    private fun muatJadual(zon: String, tahun: Int, bulan: Int) {
        if (sedangMuat) return
        sedangMuat = true
        thread {
            val teks = runCatching { baca("v2/solat/$zon?year=$tahun&month=$bulan") }.getOrNull()
            runOnUiThread {
                sedangMuat = false
                if (teks != null) {
                    simpanan.edit().putString("jadual", teks).apply()
                    paparSolat(false)
                }
            }
        }
    }

    private fun pilihZon() {
        Toast.makeText(this, "Memuat senarai zon...", Toast.LENGTH_SHORT).show()
        thread {
            val hasil = runCatching {
                val a = JSONArray(baca("zones"))
                (0 until a.length()).map { a.getJSONObject(it) }.map {
                    val kod = it.getString("jakimCode")
                    kod to "$kod  ${it.getString("negeri")}: ${it.getString("daerah")}"
                }
            }.getOrNull()
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                if (hasil == null) {
                    Toast.makeText(this, "Senarai zon tak dapat. Semak internet.", Toast.LENGTH_LONG).show()
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("Pilih zon")
                        .setItems(hasil.map { it.second }.toTypedArray()) { _, i ->
                            simpanan.edit().putString("zon", hasil[i].first).apply()
                            paparSolat()
                        }
                        .show()
                }
            }
        }
    }

    // Ini skrin Home: butang back hanya tutup apa yang terbuka
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val p = pelayar
        when {
            laci != null -> tutupLaci()
            papan.panelBuka && p != null && p.visibility == View.VISIBLE && p.undur() -> {}
            besar -> setBesar(false)
            papan.panelBuka -> tutupPanel()
        }
    }
}
