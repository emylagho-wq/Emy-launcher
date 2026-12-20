package com.emy.tv

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.Manifest
import android.content.ContentUris
import android.os.Build
import android.provider.MediaStore
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.widget.FrameLayout
import android.widget.Toast
import kotlin.concurrent.thread
import kotlin.math.min

class MainActivity : Activity() {

    private lateinit var skrin: Skrin
    private lateinit var sesiMedia: SesiMedia
    private val pref by lazy { getSharedPreferences("emy", Context.MODE_PRIVATE) }
    private val utama = Handler(Looper.getMainLooper())
    private var perluMuat = true
    private var semuaApp: List<App> = emptyList()
    private var giliranMuat = 0

    // App kegemaran untuk Dok kali pertama (jika terpasang)
    private val dokAsal = listOf(
        "com.google.android.youtube.tv",
        "com.netflix.ninja",
        "com.disney.disneyplus",
        "com.amazon.amazonvideo.livingroom",
        "com.spotify.tv.android",
        "com.google.android.youtube.tvmusic",
        "com.android.vending",
    )

    private val penerima = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            perluMuat = true
            muatApps()
        }
    }

    private var dibuka = false
    private var pemain: MediaPlayer? = null
    private var kuatMuzik = 0f

    private val masaRehat = Runnable { mulaRehat() }

    private val pudar = object : Runnable {
        override fun run() {
            val p = pemain
            if (p == null) { if (skrin.rehatAktif()) utama.postDelayed(this, 120); return }
            kuatMuzik = (kuatMuzik + 0.04f).coerceAtMost(0.55f)
            if (sedia) runCatching { p.setVolume(kuatMuzik, kuatMuzik) }
            if (kuatMuzik < 0.55f) utama.postDelayed(this, 120)
        }
    }

    private val jam = object : Runnable {
        override fun run() {
            skrin.kemasJam()
            utama.postDelayed(this, 10_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Huruf.muat(this)
        Huruf.tetapkan(pref.getInt("font", if (pref.getBoolean("pixel", true)) 1 else 0))
        B.en = pref.getBoolean("en", false)
        skrin = Skrin(this)
        skrin.setFont()
        skrin.animIkon = pref.getBoolean("anim", true)
        skrin.setTema(pref.getInt("tema", 0))
        // Cuaca terakhir yang disimpan (dikemas kini dari internet setiap 30 minit)
        if (pref.contains("cuacaKod")) skrin.setCuaca(pref.getInt("cuacaKod", 0), pref.getFloat("cuacaSuhu", 0f))
        skrin.setCuacaManual(pref.getInt("cuacaManual", -1))
        skrin.setMasaManual(pref.getInt("masaManual", -1))
        sesiMedia = SesiMedia(this) { skrin.setMedia(it) }
        val akar = FrameLayout(this)
        akar.setBackgroundColor(Color.BLACK)
        // Lapisan langit 3D (GPU) di belakang, untuk tema Cuaca
        langitGL = runCatching { LangitGL(this) }.getOrNull()?.also {
            it.visibility = android.view.View.GONE
            akar.addView(it, FrameLayout.LayoutParams(-1, -1))
        }
        akar.addView(skrin, FrameLayout.LayoutParams(-1, -1))
        setContentView(akar)
        skrin.requestFocus()

        if (pref.getInt("tema", 0) == Skrin.TEMA_PANGGUNG) muatLatarPanggung() else tukarWallpaper(pref.getInt("wall", 0))

        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        registerReceiver(penerima, f)
    }

    override fun onResume() {
        super.onResume()
        aturLangitGL()
        sesiMedia.mula()
        aturJagaSkrin()
        JadualAzan.atur(this)
        skrin.requestFocus()
        skrin.mulaMasuk()
        if (perluMuat) muatApps()
        utama.removeCallbacks(jam)
        utama.post(jam)
        utama.removeCallbacks(masaCuaca)
        utama.post(masaCuaca)
        dibuka = true
        aktiviti()
    }

    override fun onPause() {
        dibuka = false
        langitGL?.henti()
        utama.removeCallbacks(masaCuaca)
        utama.removeCallbacks(masaRehat)
        skrin.setRehat(false)
        hentiMuzik()
        utama.removeCallbacks(jam)
        super.onPause()
    }

    override fun onStop() {
        // Radio berhenti hanya bila app lain betul-betul dibuka (onStop), bukan bila butang Home
        // ditekan semasa di Emy TV (itu cuma onPause seketika), supaya bunyi tak bertindih.
        hentiRadio()
        super.onStop()
    }

    override fun onDestroy() {
        hentiMuzik()
        hentiRadio()
        runCatching { unregisterReceiver(penerima) }
        sesiMedia.henti()
        super.onDestroy()
    }

    // Butang Home ditekan semasa sudah di launcher
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("rehat", false)) { mulaRehat(); return }
        if (skrin.rehatAktif()) hentiRehat()
        skrin.keHome()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Ini skrin Home: butang Back tak keluar.
    }

    // ================= App =================

    fun muatApps() {
        perluMuat = false
        val giliran = ++giliranMuat
        thread {
            val senarai = runCatching { cariApps() }.getOrDefault(emptyList())
            runOnUiThread {
                if (giliran != giliranMuat) return@runOnUiThread
                semuaApp = senarai
                skrin.setApps(senarai, susunDok(senarai))
            }
        }
    }

    private fun cariApps(): List<App> {
        val pm = packageManager
        val jumpa = LinkedHashMap<String, ResolveInfo>()
        for (kat in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val niat = Intent(Intent.ACTION_MAIN).addCategory(kat)
            for (ri in pm.queryIntentActivities(niat, 0)) {
                val p = ri.activityInfo.packageName
                if (p != packageName && p !in jumpa) jumpa[p] = ri
            }
        }
        return jumpa.values.mapNotNull { ri ->
            runCatching {
                val label = ri.loadLabel(pm).toString()
                val (ikon, penuh) = Ikon.bina(ambilIkon(pm, ri))
                App(ri.activityInfo.packageName, label, ikon, penuh, bannerApp(pm, ri))
            }.getOrNull()
        }.sortedBy { it.label.lowercase() }
    }

    // Banner TV asli app (gambar lebar 16:9 yang dibekalkan oleh app Android TV), untuk tema Panggung
    private fun bannerApp(pm: PackageManager, ri: ResolveInfo): Bitmap? = runCatching {
        val d = ri.activityInfo.loadBanner(pm) ?: ri.activityInfo.applicationInfo.loadBanner(pm) ?: return null
        val b = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, 320, 180)
        d.draw(android.graphics.Canvas(b))
        b
    }.getOrNull()

    private fun ambilIkon(pm: PackageManager, ri: ResolveInfo): Drawable {
        val ai = ri.activityInfo
        val id = ai.iconResource
        if (id != 0) {
            runCatching {
                val res = pm.getResourcesForApplication(ai.applicationInfo)
                res.getDrawableForDensity(id, DisplayMetrics.DENSITY_XXXHIGH, null)
            }.getOrNull()?.let { return it }
        }
        return ri.loadIcon(pm)
    }

    private fun susunDok(semua: List<App>): List<App> {
        val ikut = semua.associateBy { it.pakej }
        val simpan = pref.getString("dok", null)
        val pakej = if (simpan != null) {
            simpan.split(",").filter { it.isNotBlank() }
        } else {
            val pilih = dokAsal.filter { it in ikut }.toMutableList()
            for (a in semua) {
                if (pilih.size >= 5) break
                if (a.pakej !in pilih) pilih.add(a.pakej)
            }
            pilih.take(7)
        }
        return pakej.mapNotNull { ikut[it] }
    }

    private fun simpanDok(senarai: List<String>) {
        pref.edit().putString("dok", senarai.joinToString(",")).apply()
        skrin.setApps(semuaApp, susunDok(semuaApp))
    }

    private fun senaraiDok(): MutableList<String> = susunDok(semuaApp).map { it.pakej }.toMutableList()

    fun togolDok(a: App) {
        val d = senaraiDok()
        // Dalam tema Neon, dok dipaparkan sebagai 6 app kegemaran
        val neon = pref.getInt("tema", 0) == Skrin.TEMA_NEON
        val maks = if (neon) Skrin.KEGEMARAN else 8
        val nama = if (neon) B.t("Kegemaran", "Favourites") else B.t("Dok", "Dock")
        if (a.pakej in d) {
            d.remove(a.pakej)
            toast(B.t("${a.label} dibuang dari $nama", "${a.label} removed from $nama"))
        } else {
            if (d.size >= maks) {
                toast(B.t("$nama penuh (maksimum $maks). Buang satu dahulu.", "$nama is full (max $maks). Remove one first."))
                return
            }
            d.add(a.pakej)
            toast(B.t("${a.label} ditambah ke $nama", "${a.label} added to $nama"))
        }
        simpanDok(d)
    }

    fun gerakDok(a: App, arah: Int) {
        val d = senaraiDok()
        val i = d.indexOf(a.pakej)
        val j = i + arah
        if (i < 0 || j !in d.indices) return
        d[i] = d[j]
        d[j] = a.pakej
        simpanDok(d)
    }

    fun buka(a: App) {
        val pm = packageManager
        val niat = pm.getLeanbackLaunchIntentForPackage(a.pakej) ?: pm.getLaunchIntentForPackage(a.pakej)
        if (niat == null) { toast(B.t("Tak dapat buka ${a.label}", "Can't open ${a.label}")); return }
        // Ingat app terakhir untuk butang "Sambung" dalam tema Neon
        pref.edit().putString("akhir", a.pakej).apply()
        runCatching { startActivity(niat.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { toast(B.t("Tak dapat buka ${a.label}", "Can't open ${a.label}")) }
    }

    fun info(a: App) {
        runCatching {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.pakej, null)))
        }.onFailure { toast(B.t("Tetapan app tak tersedia", "App settings unavailable")) }
    }

    fun nyahpasang(a: App) {
        runCatching {
            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pakej}")))
        }.onFailure { toast(B.t("Tak dapat nyahpasang", "Can't uninstall")) }
    }

    fun tetapan(aksi: String) {
        PenjagaHome.jeda(120_000)
        runCatching { startActivity(Intent(aksi)) }
            .onFailure {
                if (aksi == Settings.ACTION_HOME_SETTINGS) toast(B.t("TV ini tak benarkan tukar launcher dari Tetapan. Lihat README.", "This TV doesn't allow changing the launcher from Settings. See README."))
                else runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            }
    }

    // ================= Screensaver & muzik =================

    fun minitRehat(): Int = pref.getInt("rehat", 3)
    fun muzikHidup(): Boolean = pref.getBoolean("muzik", true)

    /** Dipanggil setiap kali butang remote ditekan: mula semula kiraan masa senyap. */
    fun aktiviti() {
        utama.removeCallbacks(masaRehat)
        val m = minitRehat()
        if (dibuka && m > 0 && !skrin.rehatAktif()) utama.postDelayed(masaRehat, m * 60_000L)
    }

    fun mulaRehat() {
        utama.removeCallbacks(masaRehat)
        val radioJalan = pemainRadio != null
        skrin.setRehat(true, radioJalan || modMuzik() != 0, gambarSaya() && adaIzin(izinGambar()))
        when {
            radioJalan -> {} // radio yang sedang dimainkan diteruskan
            modMuzik() == 3 -> stesenTerakhir()?.let { radioDariRehat = true; mainRadio(it) } ?: mainMuzik()
            else -> mainMuzik()
        }
    }

    fun hentiRehat() {
        skrin.setRehat(false)
        hentiMuzik()
        if (radioDariRehat) hentiRadio()
        aktiviti()
    }

    // ----- Radio internet -----

    private var pemainRadio: MediaPlayer? = null
    private var radioKini: Radio.Stesen? = null
    private var radioDariRehat = false
    private var senaraiRadio: List<Radio.Stesen>? = null
    private var memuatRadio = false

    /** Senarai stesen, atau null jika sedang dimuat. */
    fun stesenRadio(siap: () -> Unit): List<Radio.Stesen>? {
        senaraiRadio?.let { return it }
        val simpan = Radio.dariJson(pref.getString("radioSenarai", null))
        if (simpan.isNotEmpty()) senaraiRadio = simpan
        if (!memuatRadio) {
            memuatRadio = true
            thread {
                val baru = Radio.cari()
                runOnUiThread {
                    memuatRadio = false
                    if (baru.isNotEmpty()) {
                        senaraiRadio = baru
                        pref.edit().putString("radioSenarai", Radio.keJson(baru)).apply()
                    } else if (senaraiRadio == null) {
                        senaraiRadio = emptyList()
                        toast(B.t("Tak dapat muat senarai radio. Semak sambungan internet.",
                            "Couldn't load radio stations. Check the internet connection."))
                    }
                    siap()
                }
            }
        }
        return senaraiRadio
    }

    fun radioSemasa(): Radio.Stesen? = radioKini

    private fun stesenTerakhir(): Radio.Stesen? =
        runCatching { Radio.Stesen.dari(org.json.JSONObject(pref.getString("radioAkhir", null) ?: return null)) }.getOrNull()

    fun mainRadio(st: Radio.Stesen) {
        hentiRadio()
        hentiMuzik()
        radioKini = st
        pref.edit().putString("radioAkhir", st.json().toString()).apply()
        skrin.setRadio(st.nama, true)
        thread { Radio.klik(st) }
        val mp = MediaPlayer()
        pemainRadio = mp
        runCatching {
            mp.setAudioAttributes(audio())
            mp.setDataSource(st.url)
            mp.setOnPreparedListener { if (pemainRadio === it) { it.setVolume(0.8f, 0.8f); it.start(); skrin.setRadio(st.nama, false) } }
            mp.setOnErrorListener { p, apa, extra ->
                android.util.Log.w("EmyRadio", "Ralat main ${st.nama}: $apa/$extra")
                if (pemainRadio === p) {
                    hentiRadio()
                    toast(B.t("${st.nama} tak dapat dimainkan sekarang", "${st.nama} can't be played right now"))
                }
                true
            }
            mp.prepareAsync()
        }.onFailure {
            hentiRadio()
            toast(B.t("${st.nama} tak dapat dimainkan sekarang", "${st.nama} can't be played right now"))
        }
    }

    fun hentiRadio() {
        pemainRadio?.let { runCatching { it.stop() }; runCatching { it.release() } }
        pemainRadio = null
        radioKini = null
        radioDariRehat = false
        if (::skrin.isInitialized) skrin.setRadio(null, false)
    }

    fun tukarMinitRehat(m: Int) {
        pref.edit().putInt("rehat", m).apply()
        aktiviti()
        toast(if (m <= 0) B.t("Screensaver dimatikan", "Screensaver off")
        else B.t("Screensaver selepas $m minit", "Screensaver after $m min"))
    }

    fun togolAnim() {
        val baru = !pref.getBoolean("anim", true)
        pref.edit().putBoolean("anim", baru).apply()
        skrin.animIkon = baru
        skrin.invalidate()
    }

    fun tukarFont(i: Int) {
        pref.edit().putInt("font", i).apply()
        Huruf.tetapkan(i)
        skrin.setFont()
    }

    fun tukarBahasa(en: Boolean) {
        pref.edit().putBoolean("en", en).apply()
        B.en = en
        skrin.setFont()
        skrin.kemasJam()
    }

    // ----- Muzik: 0 = mati, 1 = chiptune terbina, 2 = lagu pengguna (folder Music / pendrive) -----

    private class Lagu(val uri: Uri, val nama: String)

    private var senaraiLagu: List<Lagu> = emptyList()
    private var noLagu = 0
    private var gagalLagu = 0
    private var laguKini: String? = null
    private var sedia = false

    // ----- Gambar screensaver: pemandangan terbina atau gambar pengguna -----

    fun gambarSaya(): Boolean = pref.getBoolean("gambarSaya", false)

    fun tukarGambar(saya: Boolean) {
        pref.edit().putBoolean("gambarSaya", saya).apply()
        if (!saya) { toast(B.t("Pemandangan Emy", "Emy scenery")); return }
        if (adaIzin(izinGambar())) laporGambar() else requestPermissions(arrayOf(izinGambar()), 8)
    }

    private fun izinGambar() =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE

    private fun adaIzin(izin: String) = checkSelfPermission(izin) == PackageManager.PERMISSION_GRANTED

    private fun laporGambar() {
        thread {
            val n = runCatching { Galeri.cariGambar(this).size }.getOrDefault(0)
            runOnUiThread {
                toast(if (n == 0) B.t("Tiada gambar dijumpai dalam folder Pictures atau pendrive. Pemandangan Emy akan digunakan.",
                    "No pictures found in the Pictures folder or USB drive. Emy scenery will be used.")
                else B.t("$n gambar dijumpai", "$n pictures found"))
            }
        }
    }

    /** Versi "penuh" ada penjaga butang Home; versi "ringan" tiada. */
    fun adaPenjaga(): Boolean = runCatching {
        packageManager.getServiceInfo(android.content.ComponentName(this, PenjagaHome::class.java), 0); true
    }.getOrDefault(false)

    fun matikanHome() {
        val ok = PenjagaHome.matikan()
        toast(if (ok) B.t("Butang Home kembali ke skrin utama asal TV", "Home button goes back to the TV's original home screen")
        else B.t("Tak dapat matikan dari sini. Buka Tetapan TV → Kebolehcapaian → Emy TV: butang Home",
            "Couldn't turn off here. Open TV Settings → Accessibility → Emy TV: Home button"))
        if (!ok) { PenjagaHome.jeda(120_000); runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    }

    // Buka Tetapan TV supaya pengguna boleh hidupkan PenjagaHome di bahagian Kebolehcapaian.
    // (Jalan pintas terus ke halaman Accessibility tak berfungsi pada sesetengah Mi TV.)
    fun aturHome() {
        PenjagaHome.jeda(180_000)
        runCatching { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { toast(B.t("Tak dapat buka Tetapan TV", "Couldn't open TV Settings")) }
    }

    // ----- Cuaca sebenar (Open-Meteo, percuma tanpa kunci API) -----

    private val masaCuaca = object : Runnable {
        override fun run() {
            if (pref.getInt("tema", 0) == Skrin.TEMA_CUACA) muatCuaca()
            utama.postDelayed(this, 30 * 60_000L)
        }
    }

    fun muatCuaca() {
        val lok = Solat.LOKASI[lokasiSolat().coerceIn(0, Solat.LOKASI.size - 1)]
        thread {
            runCatching {
                val alamat = "https://api.open-meteo.com/v1/forecast?latitude=${lok.lat}&longitude=${lok.lng}" +
                    "&current=temperature_2m,weather_code&timezone=auto"
                val s = java.net.URL(alamat).openConnection() as java.net.HttpURLConnection
                s.connectTimeout = 8000
                s.readTimeout = 10000
                s.setRequestProperty("User-Agent", "EmyTV/2 (Android TV launcher)")
                val teks = try { s.inputStream.bufferedReader().use { it.readText() } } finally { s.disconnect() }
                val kini = org.json.JSONObject(teks).getJSONObject("current")
                kini.getInt("weather_code") to kini.getDouble("temperature_2m").toFloat()
            }.onSuccess { (kod, suhu) ->
                pref.edit().putInt("cuacaKod", kod).putFloat("cuacaSuhu", suhu).putLong("cuacaMasa", System.currentTimeMillis()).apply()
                runOnUiThread { skrin.setCuaca(kod, suhu) }
            }.onFailure { android.util.Log.w("EmyCuaca", "Gagal muat cuaca: $it") }
        }
    }

    fun tukarMasaManual(i: Int) {
        pref.edit().putInt("masaManual", i).apply()
        skrin.setMasaManual(i)
    }

    fun tukarCuacaManual(i: Int) {
        pref.edit().putInt("cuacaManual", i).apply()
        skrin.setCuacaManual(i)
        if (i < 0) muatCuaca()
    }

    /** Jenis sambungan semasa: "Wi‑Fi", "Ethernet", atau null jika tiada. */
    fun jenisRangkaian(): String? = runCatching {
        val cm = getSystemService(android.net.ConnectivityManager::class.java)
        val cap = cm.getNetworkCapabilities(cm.activeNetwork) ?: return null
        when {
            cap.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            cap.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi‑Fi"
            else -> B.t("Disambung", "Connected")
        }
    }.getOrNull()

    // ----- Langit 3D (GPU) untuk tema Cuaca -----

    private var langitGL: LangitGL? = null

    private fun aturLangitGL() {
        val gl = langitGL ?: return
        val aktif = pref.getInt("tema", 0) == Skrin.TEMA_CUACA
        gl.visibility = if (aktif) android.view.View.VISIBLE else android.view.View.GONE
        if (aktif) gl.mula() else gl.henti()
    }

    /** Langit 3D sedang digunakan (dan shader berjaya dibina). */
    fun langitAktif(): Boolean {
        val gl = langitGL ?: return false
        return gl.visibility == android.view.View.VISIBLE && !gl.gagal
    }

    fun kemasLangit(k: Langit.Keadaan, m: Langit.Masa, anim: Boolean) {
        langitGL?.let { it.anim = anim; it.setLangit(k, m) }
    }

    fun pakejTerakhir(): String? = pref.getString("akhir", null)

    fun tukarTema(t: Int) {
        val lama = pref.getInt("tema", 0)
        if (t == lama) return
        val e = pref.edit().putInt("tema", t)
        // Simpan wallpaper tema Kaca putih sebelum bertukar ke tema lain
        if (lama == 0) e.putInt("wallSebelum", wallpaperSemasa())
        e.apply()
        when (t) {
            Skrin.TEMA_NEON -> tukarWallpaper(Wallpaper.NEON)
            Skrin.TEMA_PANGGUNG -> muatLatarPanggung()
            Skrin.TEMA_CUACA -> { tukarWallpaper(Wallpaper.NEON); muatCuaca() } // langit dilukis sendiri
            Skrin.TEMA_SOROTAN -> tukarWallpaper(Wallpaper.NEON) // latar dilukis ikut app yang dipilih
            else -> tukarWallpaper(pref.getInt("wallSebelum", 0).takeIf { it != Wallpaper.NEON } ?: 0)
        }
        skrin.setTema(t)
        aturLangitGL()
    }

    // ----- Tema Panggung: pemandangan besar sebagai latar -----

    fun latarPanggung(): Int = pref.getInt("latarPanggung", 6)

    fun muatLatarPanggung() {
        val i = latarPanggung()
        thread {
            val asal = Pemandangan.buat(i)
            val b = Bitmap.createScaledBitmap(asal, LEBAR.toInt(), TINGGI.toInt(), true)
            val k = Kabur.buat(b)
            runOnUiThread { skrin.setWallpaper(b, k, false) }
        }
    }

    fun tukarLatarPanggung() {
        val i = (latarPanggung() + 1) % Pemandangan.BILANGAN
        pref.edit().putInt("latarPanggung", i).apply()
        muatLatarPanggung()
        toast(Pemandangan.nama(i))
    }

    // ----- Azan -----

    fun azanMod(): Int = JadualAzan.mod(this)

    fun tukarAzanMod(m: Int) {
        pref.edit().putInt("azanMod", m).apply()
        JadualAzan.atur(this)
        val s = JadualAzan.seterusnya(this)
        toast(when {
            m == 0 -> B.t("Azan dimatikan", "Adhan off")
            s != null -> B.t("Azan seterusnya: ", "Next adhan: ") + Solat.nama(s.second) + " " +
                java.text.SimpleDateFormat("HH:mm", B.locale).apply { timeZone = Solat.ZON }.format(java.util.Date(s.first))
            else -> B.t("Azan dihidupkan", "Adhan on")
        })
    }

    fun cubaAzan(solat: Int) {
        startActivity(Intent(this, AzanActivity::class.java).putExtra("solat", solat).putExtra("mod", "azan"))
    }

    fun bolehBacaLagu(): Boolean {
        if (adaIzinLagu()) return true
        requestPermissions(arrayOf(izinLagu()), 9)
        return false
    }

    fun failAzan(semua: Boolean): List<Pair<Uri, String>> = JadualAzan.senaraiFail(this, semua)

    fun namaFailAzan(): String? {
        val u = pref.getString("azanUri", null)
        if (u != null) return pref.getString("azanNama", null) ?: B.t("Fail pilihan", "Chosen file")
        return JadualAzan.senaraiFail(this).firstOrNull()?.second?.let { B.t("Auto: ", "Auto: ") + it }
    }

    fun pilihFailAzan(uri: Uri?, nama: String?) {
        val e = pref.edit()
        if (uri == null) e.remove("azanUri").remove("azanNama") else e.putString("azanUri", uri.toString()).putString("azanNama", nama)
        e.apply()
        toast(if (uri == null) B.t("Suara azan: cari sendiri fail bernama azan", "Adhan sound: auto-find files named azan") else B.t("Suara azan: ", "Adhan sound: ") + nama)
    }

    // ----- TV tutup sendiri -----
    // Skrin dibiarkan hidup semasa Emy TV dibuka. Jika kebenaran WRITE_SECURE_SETTINGS diberi
    // (sekali sahaja melalui komputer, lihat README), tetapan tidur TV juga dimatikan sepenuhnya.

    fun jagaSkrin(): Boolean = pref.getBoolean("jagaSkrin", true)

    fun bolehTulisSistem() = checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED

    private fun aturJagaSkrin() {
        val w = window ?: return
        if (jagaSkrin()) {
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (bolehTulisSistem()) matikanTidurSistem()
        } else w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun matikanTidurSistem() {
        val cr = contentResolver
        val e = pref.edit()
        // Simpan nilai asal sekali supaya boleh dipulihkan
        if (!pref.contains("asalAttentive")) {
            e.putString("asalAttentive", Settings.Secure.getString(cr, "attentive_timeout") ?: "")
            e.putString("asalSleep", Settings.Secure.getString(cr, "sleep_timeout") ?: "")
            e.putString("asalSkrin", Settings.System.getString(cr, Settings.System.SCREEN_OFF_TIMEOUT) ?: "")
            e.apply()
        }
        runCatching { Settings.Secure.putString(cr, "attentive_timeout", "-1") }
        runCatching { Settings.Secure.putString(cr, "sleep_timeout", "-1") }
        runCatching { Settings.System.putString(cr, Settings.System.SCREEN_OFF_TIMEOUT, Int.MAX_VALUE.toString()) }
    }

    private fun pulihkanTidurSistem() {
        if (!bolehTulisSistem() || !pref.contains("asalAttentive")) return
        val cr = contentResolver
        fun letak(jadual: Int, nama: String, kunci: String) {
            val v = pref.getString(kunci, "") ?: ""
            runCatching {
                when (jadual) {
                    0 -> Settings.Secure.putString(cr, nama, v.ifEmpty { null })
                    else -> if (v.isNotEmpty()) Settings.System.putString(cr, nama, v)
                }
            }
        }
        letak(0, "attentive_timeout", "asalAttentive")
        letak(0, "sleep_timeout", "asalSleep")
        letak(1, Settings.System.SCREEN_OFF_TIMEOUT, "asalSkrin")
        pref.edit().remove("asalAttentive").remove("asalSleep").remove("asalSkrin").apply()
    }

    fun tukarJagaSkrin(hidup: Boolean) {
        pref.edit().putBoolean("jagaSkrin", hidup).apply()
        if (!hidup) pulihkanTidurSistem()
        aturJagaSkrin()
        toast(when {
            !hidup -> B.t("TV ikut tetapan tidur asal", "TV follows its own sleep settings")
            bolehTulisSistem() -> B.t("TV tak akan tutup sendiri lagi", "The TV won't turn itself off anymore")
            else -> B.t("Skrin kekal hidup semasa Emy TV dibuka. Untuk app lain, tukar juga dalam Tetapan TV.",
                "Screen stays on while Emy TV is open. For other apps, also change it in TV Settings.")
        })
    }

    // ----- Media app lain (Spotify, YouTube Music...) -----

    fun mediaKawal(i: Int) = sesiMedia.kawal(i)

    fun mediaDibenarkan() = sesiMedia.dibenarkan()

    fun aksesMedia() {
        if (sesiMedia.dibenarkan()) { sesiMedia.mula(); toast(B.t("Akses muzik app lain sudah dihidupkan", "Other apps' music access is already on")); return }
        toast(B.t("Hidupkan Emy TV dalam senarai Akses pemberitahuan", "Turn on Emy TV in the Notification access list"))
        PenjagaHome.jeda(120_000)
        runCatching { startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) }
            .onFailure {
                runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) }
                toast(B.t("TV ini sembunyikan tetapan itu. Lihat README untuk cara guna komputer.", "This TV hides that setting. See README for the computer method."))
            }
    }

    fun bukaPakej(p: String?) {
        if (p == null) return
        val pm = packageManager
        val niat = pm.getLeanbackLaunchIntentForPackage(p) ?: pm.getLaunchIntentForPackage(p)
        if (niat == null) { toast(B.t("App tak dijumpai", "App not found")); return }
        runCatching { startActivity(niat.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun bukaKedai() = bukaPakej("com.android.vending")

    /** "1.1 GB RAM · 22.6 GB storan bebas" */
    fun infoStoran(): String = runCatching {
        val am = getSystemService(android.app.ActivityManager::class.java)
        val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val st = android.os.StatFs(filesDir.path)
        val g = 1024.0 * 1024 * 1024
        B.t("%.1f GB RAM · %.1f GB storan bebas", "%.1f GB RAM · %.1f GB storage free").format(mi.availMem / g, st.availableBytes / g)
    }.getOrDefault("")

    /** Peranti bunyi yang disambung: (nama, sedang digunakan). */
    fun perantiAudio(): List<Pair<String, Boolean>> = runCatching {
        val am = getSystemService(android.media.AudioManager::class.java)
        val d = am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)
        val bt = d.filter { it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
        val usb = d.filter { it.type == android.media.AudioDeviceInfo.TYPE_USB_HEADSET || it.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET }
        val luar = (bt + usb).distinctBy { it.productName.toString() }
        val l = ArrayList<Pair<String, Boolean>>()
        l.add(B.t("Speaker TV", "TV speakers") to luar.isEmpty())
        for (x in luar) l.add(x.productName.toString() to true)
        l
    }.getOrDefault(listOf(B.t("Speaker TV", "TV speakers") to true))

    // ----- Kawalan radio (widget "Sedang dimainkan") -----

    fun radioLangkau(arah: Int) {
        val senarai = senaraiRadio ?: Radio.dariJson(pref.getString("radioSenarai", null))
        if (senarai.isEmpty()) return
        val i = senarai.indexOfFirst { it.url == radioKini?.url }
        mainRadio(senarai[((if (i < 0) 0 else i + arah) % senarai.size + senarai.size) % senarai.size])
    }

    fun togolRadio() {
        if (pemainRadio != null) hentiRadio() else stesenTerakhir()?.let { mainRadio(it) }
    }

    fun versi(): String = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "?"

    fun modMuzik(): Int = pref.getInt("modMuzik", if (pref.getBoolean("muzik", true)) 1 else 0)

    fun laguSemasa(): String? = radioKini?.let { "Radio: ${it.nama}" } ?: laguKini

    fun tukarModMuzik(m: Int) {
        pref.edit().putInt("modMuzik", m).apply()
        when (m) {
            0 -> toast(B.t("Muzik screensaver dimatikan", "Screensaver music off"))
            1 -> toast("Chiptune Emy")
            3 -> toast(B.t("Radio: stesen terakhir yang dimainkan", "Radio: last played station"))
            else -> if (adaIzinLagu()) laporLagu() else requestPermissions(arrayOf(izinLagu()), 7)
        }
    }

    override fun onRequestPermissionsResult(kod: Int, izin: Array<out String>, hasil: IntArray) {
        super.onRequestPermissionsResult(kod, izin, hasil)
        val dapat = hasil.firstOrNull() == PackageManager.PERMISSION_GRANTED
        if (kod == 9) {
            if (dapat) skrin.bukaSuaraAzan()
            else toast(B.t("Tanpa kebenaran, azan dipaparkan tanpa suara", "Without permission, the adhan is shown without sound"))
            return
        }
        if (kod == 8) {
            if (dapat) laporGambar()
            else toast(B.t("Tanpa kebenaran, Pemandangan Emy akan digunakan", "Without permission, Emy scenery will be used"))
            return
        }
        if (kod != 7) return
        if (dapat) laporLagu()
        else toast(B.t("Tanpa kebenaran, Chiptune Emy akan dimainkan", "Without permission, Chiptune Emy will play"))
    }

    private fun izinLagu() =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    private fun adaIzinLagu() = checkSelfPermission(izinLagu()) == PackageManager.PERMISSION_GRANTED

    private fun laporLagu() {
        thread {
            val n = runCatching { cariLagu().size }.getOrDefault(0)
            runOnUiThread {
                toast(if (n == 0) B.t("Tiada lagu dijumpai dalam folder Music atau pendrive. Chiptune Emy akan dimainkan.",
                    "No songs found in the Music folder or USB drive. Chiptune Emy will play.")
                else B.t("$n lagu dijumpai. Akan dimainkan secara rawak.", "$n songs found. They will play in shuffle."))
            }
        }
    }

    // Cari semua lagu dalam storan TV dan pendrive (USB) melalui MediaStore
    private fun cariLagu(): List<Lagu> {
        val hasil = ArrayList<Lagu>()
        val jilid: Collection<String> =
            if (Build.VERSION.SDK_INT >= 29) MediaStore.getExternalVolumeNames(this) else listOf("external")
        val kolum = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST)
        for (v in jilid) {
            val asas = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(v)
            else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            runCatching {
                contentResolver.query(asas, kolum, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null)?.use { k ->
                    while (k.moveToNext()) {
                        val id = k.getLong(0)
                        val tajuk = k.getString(1) ?: continue
                        val artis = k.getString(2)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        hasil.add(Lagu(ContentUris.withAppendedId(asas, id), if (artis != null) "$tajuk — $artis" else tajuk))
                    }
                }
            }
        }
        return hasil
    }

    private fun audio() = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private fun mainMuzik() {
        if (pemain != null) return
        val mod = modMuzik()
        if (mod == 0) return
        kuatMuzik = 0f
        if (mod == 2 && adaIzinLagu()) {
            thread {
                val s = runCatching { cariLagu() }.getOrDefault(emptyList()).shuffled()
                runOnUiThread {
                    if (!skrin.rehatAktif() || pemain != null) return@runOnUiThread
                    senaraiLagu = s
                    noLagu = 0
                    gagalLagu = 0
                    if (s.isNotEmpty()) mainLagu() else mainChiptune()
                }
            }
        } else mainChiptune()
        utama.removeCallbacks(pudar)
        utama.post(pudar)
    }

    private fun mainChiptune() {
        sedia = false
        pemain = runCatching { MediaPlayer.create(this, R.raw.emy_muzik, audio(), 0) }.getOrNull()?.apply {
            isLooping = true
            setVolume(kuatMuzik, kuatMuzik)
            start()
        }
        sedia = pemain != null
        laguKini = if (pemain != null) "Chiptune Emy" else null
    }

    private fun mainLagu() {
        val l = senaraiLagu[noLagu % senaraiLagu.size]
        sedia = false
        laguKini = l.nama
        val mp = MediaPlayer()
        pemain = mp
        runCatching {
            mp.setAudioAttributes(audio())
            mp.setDataSource(this, l.uri)
            mp.setOnPreparedListener {
                if (pemain !== it) return@setOnPreparedListener
                sedia = true
                gagalLagu = 0
                it.setVolume(kuatMuzik, kuatMuzik)
                it.start()
            }
            mp.setOnCompletionListener { if (pemain === it) laguSeterusnya() }
            mp.setOnErrorListener { p, _, _ -> if (pemain === p) { gagalLagu++; laguSeterusnya() }; true }
            mp.prepareAsync()
        }.onFailure { gagalLagu++; utama.post { if (pemain === mp) laguSeterusnya() } }
    }

    private fun laguSeterusnya() {
        pemain?.let { runCatching { it.release() } }
        pemain = null
        sedia = false
        if (!skrin.rehatAktif()) return
        // Jika semua lagu gagal dimainkan, guna chiptune
        if (gagalLagu >= senaraiLagu.size) { mainChiptune(); return }
        noLagu = (noLagu + 1) % senaraiLagu.size
        mainLagu()
    }

    private fun hentiMuzik() {
        utama.removeCallbacks(pudar)
        pemain?.let { runCatching { it.stop() }; runCatching { it.release() } }
        pemain = null
        sedia = false
        laguKini = null
    }

    // ================= Waktu solat =================

    fun lokasiSolat(): Int = pref.getInt("solat", Solat.ASAL)

    fun tukarLokasiSolat(i: Int) {
        pref.edit().putInt("solat", i).apply()
        skrin.kemasSolat()
        JadualAzan.atur(this)
        toast(B.t("Waktu solat: ", "Prayer times: ") + Solat.LOKASI[i].nama)
        muatCuaca()
    }

    // ================= Wallpaper =================

    fun wallpaperSemasa(): Int = pref.getInt("wall", 0)

    fun tukarWallpaper(i: Int) {
        pref.edit().putInt("wall", i).apply()
        thread {
            val w = Wallpaper.buat(i)
            val k = Kabur.buat(w)
            val cerah = Wallpaper.SENARAI[i.coerceIn(0, Wallpaper.SENARAI.size - 1)].cerah
            runOnUiThread { skrin.setWallpaper(w, k, cerah) }
        }
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
}

// Tukar ikon app jadi gaya iOS: squircle penuh, atau ikon "jernih" atas kaca.
object Ikon {
    private const val SAIZ = 224

    fun bina(d: Drawable): Pair<Bitmap, Boolean> {
        val s = SAIZ
        if (d is AdaptiveIconDrawable) {
            val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val p = s / 4
            d.background?.let { it.setBounds(-p, -p, s + p, s + p); it.draw(c) }
            d.foreground?.let { it.setBounds(-p, -p, s + p, s + p); it.draw(c) }
            return topeng(b) to true
        }
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        lukisMuat(d, Canvas(b), s, 1f)
        if (penuh(b)) {
            // Ikon segi empat: besarkan sedikit supaya bucu bulatnya hilang, kemudian potong squircle
            b.eraseColor(Color.TRANSPARENT)
            lukisMuat(d, Canvas(b), s, 1.06f)
            return topeng(b) to true
        }
        b.eraseColor(Color.TRANSPARENT)
        lukisMuat(d, Canvas(b), s, 0.66f)
        return b to false
    }

    private fun lukisMuat(d: Drawable, c: Canvas, s: Int, skala: Float) {
        val iw = if (d.intrinsicWidth > 0) d.intrinsicWidth.toFloat() else s.toFloat()
        val ih = if (d.intrinsicHeight > 0) d.intrinsicHeight.toFloat() else s.toFloat()
        val k = min(s / iw, s / ih) * skala
        val w = iw * k
        val h = ih * k
        val l = ((s - w) / 2).toInt()
        val t = ((s - h) / 2).toInt()
        d.setBounds(l, t, l + w.toInt(), t + h.toInt())
        d.draw(c)
    }

    private fun penuh(b: Bitmap): Boolean {
        val s = b.width
        val a = (s * 0.08f).toInt()
        val z = s - 1 - a
        val m = s / 2
        val titik = listOf(a to a, z to a, a to z, z to z, m to 3, m to s - 4, 3 to m, s - 4 to m)
        return titik.all { (x, y) -> Color.alpha(b.getPixel(x, y)) > 200 }
    }

    private fun topeng(src: Bitmap): Bitmap {
        val s = src.width
        val out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        p.shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val laluan = Bentuk.squircleBaru(RectF(0f, 0f, s.toFloat(), s.toFloat()))
        Canvas(out).drawPath(laluan, p)
        src.recycle()
        return out
    }
}
