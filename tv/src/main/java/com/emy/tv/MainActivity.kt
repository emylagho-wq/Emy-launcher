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
            val p = pemain ?: return
            kuatMuzik = (kuatMuzik + 0.04f).coerceAtMost(0.55f)
            runCatching { p.setVolume(kuatMuzik, kuatMuzik) }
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
        Huruf.pixel = pref.getBoolean("pixel", true)
        skrin = Skrin(this)
        skrin.setFont(Huruf.pixel)
        skrin.animIkon = pref.getBoolean("anim", true)
        val akar = FrameLayout(this)
        akar.setBackgroundColor(Color.BLACK)
        akar.addView(skrin, FrameLayout.LayoutParams(-1, -1))
        setContentView(akar)
        skrin.requestFocus()

        tukarWallpaper(pref.getInt("wall", 0))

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
        skrin.requestFocus()
        skrin.mulaMasuk()
        if (perluMuat) muatApps()
        utama.removeCallbacks(jam)
        utama.post(jam)
        dibuka = true
        aktiviti()
    }

    override fun onPause() {
        dibuka = false
        utama.removeCallbacks(masaRehat)
        skrin.setRehat(false)
        hentiMuzik()
        utama.removeCallbacks(jam)
        super.onPause()
    }

    override fun onDestroy() {
        hentiMuzik()
        runCatching { unregisterReceiver(penerima) }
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
                App(ri.activityInfo.packageName, label, ikon, penuh)
            }.getOrNull()
        }.sortedBy { it.label.lowercase() }
    }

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
        if (a.pakej in d) {
            d.remove(a.pakej)
            toast("${a.label} dibuang dari Dok")
        } else {
            if (d.size >= 8) { toast("Dok penuh (maksimum 8)"); return }
            d.add(a.pakej)
            toast("${a.label} ditambah ke Dok")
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
        if (niat == null) { toast("Tak dapat buka ${a.label}"); return }
        runCatching { startActivity(niat.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { toast("Tak dapat buka ${a.label}") }
    }

    fun info(a: App) {
        runCatching {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.pakej, null)))
        }.onFailure { toast("Tetapan app tak tersedia") }
    }

    fun nyahpasang(a: App) {
        runCatching {
            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pakej}")))
        }.onFailure { toast("Tak dapat nyahpasang") }
    }

    fun tetapan(aksi: String) {
        runCatching { startActivity(Intent(aksi)) }
            .onFailure {
                if (aksi == Settings.ACTION_HOME_SETTINGS) toast("TV ini tak benarkan tukar launcher dari Tetapan. Lihat README.")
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
        val muzik = muzikHidup()
        skrin.setRehat(true, muzik)
        if (muzik) mainMuzik()
    }

    fun hentiRehat() {
        skrin.setRehat(false)
        hentiMuzik()
        aktiviti()
    }

    fun tukarMinitRehat(m: Int) {
        pref.edit().putInt("rehat", m).apply()
        aktiviti()
        toast(if (m <= 0) "Screensaver dimatikan" else "Screensaver selepas $m minit")
    }

    fun togolMuzik() {
        val baru = !muzikHidup()
        pref.edit().putBoolean("muzik", baru).apply()
        toast(if (baru) "Muzik screensaver dihidupkan" else "Muzik screensaver dimatikan")
    }

    fun togolAnim() {
        val baru = !pref.getBoolean("anim", true)
        pref.edit().putBoolean("anim", baru).apply()
        skrin.animIkon = baru
        skrin.invalidate()
    }

    fun togolFont() {
        val baru = !Huruf.pixel
        pref.edit().putBoolean("pixel", baru).apply()
        skrin.setFont(baru)
    }

    private fun mainMuzik() {
        if (pemain != null) return
        pemain = runCatching {
            MediaPlayer.create(this, R.raw.emy_muzik,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(), 0)
        }.getOrNull()?.apply {
            isLooping = true
            setVolume(0f, 0f)
            start()
        }
        kuatMuzik = 0f
        utama.removeCallbacks(pudar)
        utama.post(pudar)
    }

    private fun hentiMuzik() {
        utama.removeCallbacks(pudar)
        pemain?.let { runCatching { it.stop() }; it.release() }
        pemain = null
    }

    // ================= Waktu solat =================

    fun lokasiSolat(): Int = pref.getInt("solat", 0)

    fun tukarLokasiSolat(i: Int) {
        pref.edit().putInt("solat", i).apply()
        skrin.kemasSolat()
        toast("Waktu solat: ${Solat.LOKASI[i].nama}")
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
