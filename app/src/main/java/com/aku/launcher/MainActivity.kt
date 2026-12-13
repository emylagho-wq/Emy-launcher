package com.aku.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Outline
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.FrameLayout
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
    private var kereta: Kereta? = null
    private var adegan: Adegan3D? = null
    private var papan: Papan? = null
    private val tetapan by lazy { Tetapan(this) }
    private var bekasVideo: FrameLayout? = null
    private var webVideo: WebView? = null
    var kotakVideoSemasa: RectF? = null
        private set

    // Nama butang dan pakej asal. Kosong = pilih sendiri.
    // Urutan sama dengan dok: Waze, Maps, Muzik, Radio, Bluetooth. (Semua App ialah butang ke-6.)
    private val butang = listOf(
        "Waze" to "com.waze",
        "Maps" to "com.google.android.apps.maps",
        "Muzik" to "",
        "Radio" to "",
        "Bluetooth" to ""
    )

    private val kunciSolat = listOf("fajr", "syuruk", "dhuhr", "asr", "maghrib", "isha")
    private var sedangMuat = false

    private val pemasa = Handler(Looper.getMainLooper())
    private val kemaskini = object : Runnable {
        override fun run() {
            paparSolat()
            pemasa.postDelayed(this, 30_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN)
        penuhSkrin()
        tetapan.pakaiBahasa()
        Ekualiser.mula(this)
        pasangSkrin()
    }

    override fun onResume() {
        super.onResume()
        adegan?.onResume()
        penuhSkrin()
        tetapan.pakaiBahasa()
        val gaya = simpanan.getString("gaya", "merah")
        if ((gaya == "3d") != (kereta != null)) pasangSkrin()
        papan?.muatTetapan()
        webVideo?.onResume()
        muatIkon()
        pemasa.post(kemaskini)
    }

    override fun onPause() {
        pemasa.removeCallbacks(kemaskini)
        adegan?.onPause()
        webVideo?.onPause()
        super.onPause()
    }

    // ===== Gaya skrin: "merah" (widget) atau "3d" (kereta 3D) =====

    private fun pasangSkrin() {
        val gaya = simpanan.getString("gaya", "merah")
        val skrin = FrameLayout(this)
        tutupVideo()
        kereta = null
        adegan = null
        papan = null
        if (gaya == "3d") {
            val a = Adegan3D(this)
            val k = Kereta(this)
            k.adegan = a
            k.bilaZon = { pilihZon() }
            k.bilaSlot = { i, lama -> ketikSlot(i, lama) }
            k.bilaTukar = { tukarGaya() }
            skrin.addView(a, FrameLayout.LayoutParams(-1, -1))
            skrin.addView(k, FrameLayout.LayoutParams(-1, -1))
            adegan = a
            kereta = k
        } else {
            val p = Papan(this)
            skrin.addView(p, FrameLayout.LayoutParams(-1, -1))
            papan = p
        }
        setContentView(skrin)
        penuhSkrin()
        muatIkon()
        paparSolat(false)
    }

    private fun tukarGaya() {
        val baru = if (simpanan.getString("gaya", "merah") == "3d") "merah" else "3d"
        AlertDialog.Builder(this)
            .setTitle(tr("Tukar gaya skrin?", "Change screen style?"))
            .setMessage(if (baru == "3d") tr("Tukar ke gaya kereta 3D.", "Switch to the 3D car style.") else tr("Tukar ke gaya widget.", "Switch to the widget style."))
            .setPositiveButton(tr("Tukar", "Switch")) { _, _ ->
                simpanan.edit().putString("gaya", baru).apply()
                adegan?.onPause()
                pasangSkrin()
                adegan?.onResume()
            }
            .setNegativeButton(tr("Batal", "Cancel"), null)
            .show()
    }

    // ===== Dok app =====

    fun ketikSlot(i: Int, lama: Boolean) {
        if (i == 5) {
            if (lama) runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            else LaciApp(this, tr("Semua app", "All apps"), true) { buka(it) }.tunjuk()
            return
        }
        val nama = butang[i].first
        val asal = butang[i].second
        if (lama) pilihApp { simpan(nama, it) } else bukaButang(nama, asal)
    }

    private fun muatIkon() {
        val senarai = arrayOfNulls<Drawable>(6)
        for (i in butang.indices) {
            val pakej = simpanan.getString(butang[i].first, butang[i].second) ?: butang[i].second
            if (pakej.isNotEmpty() && packageManager.getLaunchIntentForPackage(pakej) != null) {
                senarai[i] = runCatching { packageManager.getApplicationIcon(pakej) }.getOrNull()
            }
        }
        kereta?.let { it.ikon = senarai; it.invalidate() }
        papan?.let { it.ikon = senarai; it.invalidate() }
    }

    private fun bukaButang(nama: String, asal: String) {
        val pakej = simpanan.getString(nama, asal) ?: asal
        if (!buka(pakej)) pilihApp { simpan(nama, it) }
    }

    private fun buka(pakej: String): Boolean {
        val niat = packageManager.getLaunchIntentForPackage(pakej) ?: return false
        return runCatching { startActivity(niat) }.isSuccess
    }

    private fun simpan(nama: String, pakej: String) {
        simpanan.edit().putString(nama, pakej).apply()
        Toast.makeText(this, tr("$nama disimpan. Tekan lagi untuk buka.", "$nama saved. Tap again to open."), Toast.LENGTH_SHORT).show()
        muatIkon()
    }

    private fun pilihApp(bila: (String) -> Unit) {
        LaciApp(this, tr("Pilih app", "Choose app"), false, bila).tunjuk()
    }

    // ===== Dipanggil oleh Papan =====

    fun bukaTetapan(bahagian: String?) {
        val niat = Intent(this, TetapanActivity::class.java)
        if (bahagian != null) niat.putExtra(TetapanActivity.BAHAGIAN, bahagian)
        startActivity(niat)
    }

    fun bukaEq() = Ekualiser.dialog(this)

    // ===== Skrin penuh: sorok bar status dan bar navigasi =====

    private fun penuhSkrin() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) penuhSkrin()
    }

    fun tetapkanWarnaSistem() = penuhSkrin()

    // Peta: buka Google Maps (Waze kadang-kadang tergantung pada player)
    fun bukaPeta() {
        if (!buka("com.google.android.apps.maps")) ketikSlot(1, false)
    }

    fun mintaAksesMuzik() {
        val ok = runCatching {
            startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        }.isSuccess
        if (ok) {
            Toast.makeText(this, tr("Hidupkan \"Launcher Aku (lagu)\"", "Turn on \"Launcher Aku (lagu)\""), Toast.LENGTH_LONG).show()
        } else {
            runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            Toast.makeText(
                this, tr("Cari \"Akses notifikasi\" dalam Tetapan, kemudian hidupkan \"Launcher Aku (lagu)\"",
                    "Find \"Notification access\" in Settings, then turn on \"Launcher Aku (lagu)\""),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun pilihAppRadio() {
        LaciApp(this, tr("Pilih app radio", "Choose radio app"), false) {
            tetapan.appRadio = it
            papan?.muatTetapan()
        }.tunjuk()
    }

    fun pilihWidget(petak: Int) {
        val jenis = JenisWidget.values()
        AlertDialog.Builder(this)
            .setTitle(tr("Pilih widget", "Choose widget"))
            .setItems(jenis.map { it.nama }.toTypedArray()) { _, i -> papan?.tetapkanPetak(petak, jenis[i]) }
            .show()
    }

    fun setSemulaTrip() {
        AlertDialog.Builder(this)
            .setTitle(tr("Set semula perjalanan?", "Reset trip?"))
            .setMessage(tr("Jarak, masa pandu, purata dan laju maksimum akan dikosongkan. Odometer tidak berubah.",
                "Distance, drive time, average and top speed will be cleared. The odometer is not changed."))
            .setPositiveButton(tr("Set semula", "Reset")) { _, _ -> papan?.setSemulaTripSekarang() }
            .setNegativeButton(tr("Batal", "Cancel"), null)
            .show()
    }

    fun pilihWidgetBaru() {
        val jenis = JenisWidget.values()
        AlertDialog.Builder(this)
            .setTitle(tr("Tambah widget", "Add widget"))
            .setItems(jenis.map { it.nama }.toTypedArray()) { _, i -> papan?.tambahWidget(jenis[i]) }
            .show()
    }

    fun ubahHad() {
        val p = Palet(tetapan.aksen, tetapan.gelap)
        fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()
        var had = tetapan.had
        val nilai = TextView(this).apply {
            text = had.toString()
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
            setTextColor(p.teks)
            minWidth = dp(110f)
        }
        fun butang(s: String, d: Int) = TextView(this).apply {
            text = s
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            setTextColor(p.teks)
            background = GradientDrawable().apply { setColor(p.trek); cornerRadius = dp(28f).toFloat() }
            setOnClickListener {
                had = (had + d).coerceIn(20, 250)
                nilai.text = had.toString()
            }
        }
        val baris = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16f), dp(20f), dp(16f), dp(8f))
            addView(butang("−", -10), LinearLayout.LayoutParams(dp(56f), dp(56f)))
            addView(nilai)
            addView(butang("+", 10), LinearLayout.LayoutParams(dp(56f), dp(56f)))
        }
        AlertDialog.Builder(this)
            .setTitle(tr("Had laju (km/j)", "Speed limit (km/h)"))
            .setView(baris)
            .setPositiveButton(tr("Simpan", "Save")) { _, _ ->
                tetapan.had = had
                tetapan.hadAktif = true
                papan?.muatTetapan()
            }
            .setNeutralButton(if (tetapan.hadAktif) tr("Matikan amaran", "Turn off warning") else tr("Batal", "Cancel")) { _, _ ->
                if (tetapan.hadAktif) {
                    tetapan.hadAktif = false
                    papan?.muatTetapan()
                }
            }
            .show()
    }

    // ===== YouTube dalam widget muzik =====

    @SuppressLint("SetJavaScriptEnabled")
    fun aturVideo(k: RectF?) {
        kotakVideoSemasa = k?.let { RectF(it) }
        val akar = papan?.parent as? FrameLayout ?: return
        if (k == null) {
            tutupPenuhVideo()
            bekasVideo?.visibility = View.GONE
            webVideo?.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){v.pause()})", null)
            return
        }
        var bekas = bekasVideo
        if (bekas == null) {
            val r = 22f * minOf(akar.height / 600f, akar.width / 1000f)
            bekas = FrameLayout(this).apply {
                setBackgroundColor(Color.BLACK)
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, r)
                }
                clipToOutline = true
            }
            val w = WebView(this).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                webChromeClient = object : WebChromeClient() {
                    override fun onShowCustomView(v: View, cb: CustomViewCallback) {
                        tutupPenuhVideo()
                        val akarP = papan?.parent as? FrameLayout ?: return cb.onCustomViewHidden()
                        v.setBackgroundColor(Color.BLACK)
                        akarP.addView(v, FrameLayout.LayoutParams(-1, -1))
                        videoPenuh = v
                        videoPenuhCb = cb
                        penuhSkrin()
                    }

                    override fun onHideCustomView() = tutupPenuhVideo()
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                        val s = req.url.scheme ?: return true
                        return s != "http" && s != "https"
                    }
                }
                loadUrl("https://m.youtube.com")
            }
            bekas.addView(w, FrameLayout.LayoutParams(-1, -1))
            bekas.addView(TextView(this).apply {
                text = "✕"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0xB0000000.toInt())
                }
                setOnClickListener { papan?.video = false }
            }, FrameLayout.LayoutParams(
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 36f, resources.displayMetrics).toInt(),
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 36f, resources.displayMetrics).toInt(),
                Gravity.TOP or Gravity.END
            ).apply { setMargins(0, 8, 8, 0) })
            akar.addView(bekas)
            bekasVideo = bekas
            webVideo = w
        }
        bekas.layoutParams = FrameLayout.LayoutParams(k.width().toInt(), k.height().toInt()).apply {
            leftMargin = k.left.toInt()
            topMargin = k.top.toInt()
        }
        bekas.visibility = View.VISIBLE
    }

    private var videoPenuh: View? = null
    private var videoPenuhCb: WebChromeClient.CustomViewCallback? = null

    private fun tutupPenuhVideo() {
        val v = videoPenuh ?: return
        videoPenuh = null
        (v.parent as? FrameLayout)?.removeView(v)
        val cb = videoPenuhCb
        videoPenuhCb = null
        runCatching { cb?.onCustomViewHidden() }
        penuhSkrin()
    }

    fun tutupVideo() {
        tutupPenuhVideo()
        kotakVideoSemasa = null
        val b = bekasVideo ?: return
        (b.parent as? FrameLayout)?.removeView(b)
        webVideo?.let {
            it.stopLoading()
            it.loadUrl("about:blank")
            it.destroy()
        }
        webVideo = null
        bekasVideo = null
    }

    // ===== Waktu solat =====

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
        var masa = Array(6) { "--:--" }
        var seterusnya = -1
        var minit = 0
        var siang = kini.get(Calendar.HOUR_OF_DAY) in 7..18
        if (data != null) {
            val format = SimpleDateFormat("HH:mm", Locale.US)
            format.timeZone = zonMasa
            masa = Array(6) { format.format(Date(data.getLong(kunciSolat[it]) * 1000L)) }
            val idx = kunciSolat.indexOfFirst { data.getLong(it) * 1000L > sekarang }
            if (idx >= 0) {
                seterusnya = idx
                minit = ((data.getLong(kunciSolat[idx]) * 1000L - sekarang + 59_999L) / 60_000L).toInt()
            } else {
                seterusnya = 0
                minit = -1
            }
            siang = sekarang >= data.getLong("syuruk") * 1000L && sekarang < data.getLong("maghrib") * 1000L
        }
        kereta?.let {
            it.zon = zon
            it.solat = masa
            it.seterusnya = seterusnya
            it.minit = minit
            it.siang = siang
            it.invalidate()
        }
        papan?.let {
            it.zon = zon
            it.solat = masa
            it.seterusnya = seterusnya
            it.minit = minit
            it.invalidate()
        }
        if (bolehMuat && zon != null && data == null) muatJadual(zon, tahun, bulan)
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

    fun pilihZon() {
        Toast.makeText(this, tr("Memuat senarai zon...", "Loading zones..."), Toast.LENGTH_SHORT).show()
        thread {
            val hasil = runCatching {
                val a = JSONArray(baca("zones"))
                (0 until a.length()).map { a.getJSONObject(it) }.map {
                    val kod = it.getString("jakimCode")
                    kod to "$kod  ${it.getString("negeri")}: ${it.getString("daerah")}"
                }
            }.getOrNull()
            runOnUiThread {
                if (hasil == null) {
                    Toast.makeText(this, tr("Senarai zon tak dapat. Semak internet.", "Couldn't load zones. Check internet."), Toast.LENGTH_LONG).show()
                } else {
                    AlertDialog.Builder(this)
                        .setTitle(tr("Pilih zon", "Choose zone"))
                        .setItems(hasil.map { it.second }.toTypedArray()) { _, i ->
                            simpanan.edit().putString("zon", hasil[i].first).apply()
                            paparSolat()
                        }
                        .show()
                }
            }
        }
    }

    // Ini skrin Home, jadi butang back tak buat apa-apa
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (videoPenuh != null) {
            tutupPenuhVideo()
            return
        }
        val w = webVideo
        if (w != null && bekasVideo?.visibility == View.VISIBLE && w.canGoBack()) w.goBack()
    }
}
