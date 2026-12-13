package com.aku.launcher

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.Toast
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// Skrin gaya "widget merah": bateri, jam flip, navigasi, muzik,
// waktu solat, meter laju dan bar app di tepi kanan.
class Papan(private val act: Activity) : View(act), LocationListener {

    // ===== Diisi oleh MainActivity =====
    var solat: Array<String> = Array(6) { "--:--" }
    var seterusnya = -1
    var minit = 0
    var zon: String? = null
    var ikon: Array<Drawable?> = arrayOfNulls<Drawable>(6)
    var bilaZon: () -> Unit = {}
    var bilaSlot: (Int, Boolean) -> Unit = { _, _ -> }
    var bilaTukar: () -> Unit = {}

    // ===== Bateri =====
    private var bateri = -1
    private var mengecas = false
    // Player kereta biasanya tiada bateri sebenar (sentiasa 100% dan dicas).
    // Jika begitu, widget ini tunjuk penggunaan RAM.
    private var tiadaBateri = false
    private val pengurusAktiviti = act.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val infoMemori = ActivityManager.MemoryInfo()
    private var ramGuna = -1
    private var ramJumlahGb = 0f
    private var masaRam = 0L
    private val penerimaBateri = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, i: Intent) = bacaBateri(i)
    }

    // ===== GPS =====
    private val gps = act.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var laju = 0f
    private var lajuTampil = 0f
    private var masaGps = 0L
    private var dahMinta = false
    private var lat = 3.1390
    private var lon = 101.6869
    private var adaLokasi = false
    private var arah = 0f
    private var arahTampil = 0f
    private val peta = PetaOsm(act) { postInvalidate() }

    // ===== Media =====
    private val komponen = ComponentName(act, PendengarMedia::class.java)
    private val pengurus = act.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private var pengawal: MediaController? = null
    private var dengarAktif = false
    private val panggilBalik = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = invalidate()
        override fun onMetadataChanged(metadata: MediaMetadata?) = invalidate()
        override fun onSessionDestroyed() {
            post { pilihPengawal(runCatching { pengurus.getActiveSessions(komponen) }.getOrNull()) }
        }
    }
    private val dengarSesi = MediaSessionManager.OnActiveSessionsChangedListener { senarai ->
        post { pilihPengawal(senarai) }
    }

    // ===== Alat lukis =====
    private val cat = Paint()
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val lt = Path()
    private val kot = RectF()
    private val sumber = Rect()
    private val tfSedang: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val tfTebal: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    private val tfNipis: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)

    // ===== Ukuran =====
    private var ww = 0f
    private var hh = 0f
    private var ss = 1f
    private var jejari = 0f
    private var sedia = false
    private var latar: Shader? = null
    private var silau: Shader? = null
    private val kotak = Array(W_BILANGAN) { RectF() }
    private val isiPanel = arrayOfNulls<Shader>(W_BILANGAN)
    private val sisi = RectF()
    private val slot = Array(6) { RectF() }
    private val butMedia = Array(3) { RectF() }

    // ===== Jam flip =====
    private val kal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kuala_Lumpur"))
    private var jamTeks = ""
    private var minTeks = ""
    private var jamLama = ""
    private var minLama = ""
    private var flipJam = 0L
    private var flipMin = 0L
    private var ampm = ""
    private var tarikhTeks = ""
    private var jamKecil = ""

    // ===== Animasi =====
    private var masaLukis = 0L
    private val tik = Runnable { invalidate() }

    // ===== Sentuhan =====
    private val tolak = ViewConfiguration.get(act).scaledTouchSlop.toFloat()
    private var sasaran = -1
    private var ditekan = -1
    private var panjang = false
    private var sentuhX = 0f
    private var sentuhY = 0f
    private val tahanKerja = Runnable {
        val s = sasaran
        if (s in 0..5 || s == T_JAM) {
            panjang = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            ditekan = -1
            invalidate()
            if (s == T_JAM) bilaTukar() else bilaSlot(s, true)
        }
    }

    companion object {
        // widget
        const val W_BATERI = 0
        const val W_JALAN = 1
        const val W_JAM = 2
        const val W_MEDIA = 3
        const val W_SOLAT = 4
        const val W_LAJU = 5
        const val W_BILANGAN = 6

        // sasaran sentuhan (0..5 = slot app)
        const val T_ZON = 10
        const val T_MEDIA = 11
        const val T_PREV = 12
        const val T_MAIN = 13
        const val T_NEXT = 14
        const val T_JALAN = 15
        const val T_JAM = 16
        const val T_BATERI = 17

        private const val FLIP_MS = 600L
        private const val MERAH = 0xFF2D2D
        private const val MERAH_GELAP = 0xB3101A

        private val NAMA_SOLAT = arrayOf("Subuh", "Syuruk", "Zohor", "Asar", "Maghrib", "Isyak")
        private val HARI = arrayOf("Ahad", "Isnin", "Selasa", "Rabu", "Khamis", "Jumaat", "Sabtu")
        private val BULAN = arrayOf(
            "Januari", "Februari", "Mac", "April", "Mei", "Jun",
            "Julai", "Ogos", "September", "Oktober", "November", "Disember"
        )
        private val NAMA_SLOT = arrayOf("Waze", "Maps", "Muzik", "Radio", "Bluetooth", "Semua")
    }

    // =====================================================================
    //  Kitaran hidup
    // =====================================================================

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        act.registerReceiver(penerimaBateri, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { bacaBateri(it) }
    }

    override fun onDetachedFromWindow() {
        runCatching { act.unregisterReceiver(penerimaBateri) }
        removeCallbacks(tik)
        removeCallbacks(tahanKerja)
        peta.tutup()
        henti()
        super.onDetachedFromWindow()
    }

    override fun onWindowFocusChanged(fokus: Boolean) {
        super.onWindowFocusChanged(fokus)
        if (fokus) {
            mulaGps()
            mulaMedia()
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) henti()
    }

    private fun henti() {
        gps.removeUpdates(this)
        if (dengarAktif) {
            runCatching { pengurus.removeOnActiveSessionsChangedListener(dengarSesi) }
            dengarAktif = false
        }
        pengawal?.unregisterCallback(panggilBalik)
        pengawal = null
    }

    private fun bacaBateri(i: Intent) {
        val aras = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val skala = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        bateri = if (aras >= 0 && skala > 0) aras * 100 / skala else -1
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        mengecas = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        val ada = i.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)
        val palam = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        tiadaBateri = !ada || bateri < 0 || (palam && bateri >= 100)
        invalidate()
    }

    // ===== GPS =====

    private fun mulaGps() {
        if (act.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            if (!dahMinta) {
                dahMinta = true
                act.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1)
            }
            return
        }
        runCatching { gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, this) }
        if (!adaLokasi) {
            val akhir = runCatching { gps.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
                ?: runCatching { gps.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
            if (akhir != null) {
                lat = akhir.latitude
                lon = akhir.longitude
                adaLokasi = true
                invalidate()
            }
        }
    }

    override fun onLocationChanged(location: Location) {
        val v = location.speed * 3.6f
        laju = if (location.hasSpeed() && v > 3f) v else 0f
        lat = location.latitude
        lon = location.longitude
        adaLokasi = true
        if (location.hasBearing() && laju > 5f) arah = location.bearing
        masaGps = SystemClock.uptimeMillis()
        invalidate()
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    // ===== Media =====

    private fun adaAkses(): Boolean {
        val s = Settings.Secure.getString(act.contentResolver, "enabled_notification_listeners") ?: return false
        return s.contains(act.packageName)
    }

    private fun mulaMedia() {
        if (!adaAkses()) return
        runCatching {
            if (!dengarAktif) {
                pengurus.addOnActiveSessionsChangedListener(dengarSesi, komponen)
                dengarAktif = true
            }
            pilihPengawal(pengurus.getActiveSessions(komponen))
        }
    }

    private fun pilihPengawal(senarai: List<MediaController>?) {
        val pilih = senarai?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: senarai?.firstOrNull()
        if (pilih?.sessionToken != pengawal?.sessionToken) {
            pengawal?.unregisterCallback(panggilBalik)
            pengawal = pilih
            pilih?.registerCallback(panggilBalik)
        }
        invalidate()
    }

    private fun sedangMain(): Boolean {
        val st = pengawal?.playbackState?.state ?: return false
        return st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
    }

    private fun bukaAppMedia() {
        val pakej = pengawal?.packageName
        val niat = pakej?.let { act.packageManager.getLaunchIntentForPackage(it) }
        if (niat != null) runCatching { act.startActivity(niat) } else bilaSlot(2, false)
    }

    // =====================================================================
    //  Sentuhan
    // =====================================================================

    private fun sasaranDi(x: Float, y: Float): Int {
        for (i in 0 until 6) if (slot[i].contains(x, y)) return i
        if (pengawal != null) {
            if (butMedia[0].contains(x, y)) return T_PREV
            if (butMedia[1].contains(x, y)) return T_MAIN
            if (butMedia[2].contains(x, y)) return T_NEXT
        }
        return when {
            kotak[W_MEDIA].contains(x, y) -> T_MEDIA
            kotak[W_SOLAT].contains(x, y) -> T_ZON
            kotak[W_JALAN].contains(x, y) -> T_JALAN
            kotak[W_JAM].contains(x, y) -> T_JAM
            kotak[W_BATERI].contains(x, y) -> T_BATERI
            else -> -1
        }
    }

    private fun mintaAkses() {
        val ok = runCatching {
            act.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        }.isSuccess
        if (ok) {
            Toast.makeText(act, "Hidupkan \"Launcher Aku (lagu)\"", Toast.LENGTH_LONG).show()
        } else {
            runCatching { act.startActivity(Intent(Settings.ACTION_SETTINGS)) }
            Toast.makeText(
                act, "Cari \"Akses notifikasi\" dalam Tetapan, kemudian hidupkan \"Launcher Aku (lagu)\"",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun batal() {
        removeCallbacks(tahanKerja)
        sasaran = -1
        ditekan = -1
        invalidate()
    }

    private fun tindak(s: Int) {
        val tc = pengawal?.transportControls
        when (s) {
            in 0..5 -> bilaSlot(s, false)
            T_ZON -> bilaZon()
            T_JALAN -> bilaSlot(0, false)
            T_PREV -> tc?.skipToPrevious()
            T_NEXT -> tc?.skipToNext()
            T_MAIN -> if (sedangMain()) tc?.pause() else tc?.play()
            T_MEDIA -> if (adaAkses()) bukaAppMedia() else mintaAkses()
            T_JAM -> runCatching { act.startActivity(Intent("android.intent.action.SHOW_ALARMS")) }
            T_BATERI -> runCatching {
                act.startActivity(Intent(if (tiadaBateri) Settings.ACTION_SETTINGS else Intent.ACTION_POWER_USAGE_SUMMARY))
            }
        }
        invalidate()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!sedia) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sasaran = sasaranDi(e.x, e.y)
                panjang = false
                sentuhX = e.x
                sentuhY = e.y
                ditekan = sasaran
                if (sasaran in 0..5 || sasaran == T_JAM) {
                    postDelayed(tahanKerja, ViewConfiguration.getLongPressTimeout().toLong())
                }
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (sasaran >= 0 && (abs(e.x - sentuhX) > tolak || abs(e.y - sentuhY) > tolak)) batal()
            }
            MotionEvent.ACTION_UP -> {
                val s = sasaran
                val lama = panjang
                batal()
                if (s >= 0 && !lama) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    tindak(s)
                }
            }
            MotionEvent.ACTION_CANCEL -> batal()
        }
        return true
    }

    // =====================================================================
    //  Alat bantu lukisan
    // =====================================================================

    private fun rgb(hex: Int, a: Float = 1f): Int {
        val al = (a * 255f + 0.5f).toInt()
        return Color.argb(max(0, min(255, al)), (hex shr 16) and 255, (hex shr 8) and 255, hex and 255)
    }

    private fun isi(w: Int): Paint {
        cat.reset()
        cat.isAntiAlias = true
        cat.color = w
        return cat
    }

    private fun isiG(s: Shader): Paint {
        cat.reset()
        cat.isAntiAlias = true
        cat.shader = s
        return cat
    }

    private fun gar(w: Int, lebar: Float, bulat: Boolean = true): Paint {
        cat.reset()
        cat.isAntiAlias = true
        cat.style = Paint.Style.STROKE
        cat.strokeWidth = lebar
        cat.color = w
        cat.strokeJoin = Paint.Join.ROUND
        if (bulat) cat.strokeCap = Paint.Cap.ROUND
        return cat
    }

    private fun lin(x0: Float, y0: Float, x1: Float, y1: Float, vararg st: Pair<Float, Int>): Shader =
        LinearGradient(
            x0, y0, x1, y1,
            IntArray(st.size) { st[it].second }, FloatArray(st.size) { st[it].first },
            Shader.TileMode.CLAMP
        )

    private fun rad(cx: Float, cy: Float, r: Float, vararg st: Pair<Float, Int>): Shader =
        RadialGradient(
            cx, cy, r,
            IntArray(st.size) { st[it].second }, FloatArray(st.size) { st[it].first },
            Shader.TileMode.CLAMP
        )

    // y = tengah teks
    private fun tulis(
        c: Canvas, s: String, x: Float, y: Float, saiz: Float, warna: Int,
        tf: Typeface = tfSedang, jajar: Paint.Align = Paint.Align.LEFT
    ) {
        tp.textSize = saiz
        tp.color = warna
        tp.typeface = tf
        tp.textAlign = jajar
        c.drawText(s, x, y - (tp.ascent() + tp.descent()) / 2f, tp)
    }

    private fun lebarTeks(s: String, saiz: Float, tf: Typeface): Float {
        tp.textSize = saiz
        tp.typeface = tf
        return tp.measureText(s)
    }

    private fun potong(s: String, lebar: Float, saiz: Float, tf: Typeface): String {
        if (lebarTeks(s, saiz, tf) <= lebar) return s
        val n = tp.breakText(s, true, max(0f, lebar - tp.measureText("…")), null)
        return s.substring(0, max(0, n)).trimEnd() + "…"
    }

    private fun dua(n: Int): String = if (n < 10) "0$n" else n.toString()

    private fun panel(c: Canvas, w: Int) {
        val k = kotak[w]
        isiPanel[w]?.let { c.drawRoundRect(k, jejari, jejari, isiG(it)) }
        c.drawRoundRect(k, jejari, jejari, gar(rgb(0xFF6B6B, 0.14f), 1.2f * ss))
    }

    private fun label(c: Canvas, w: Int, teks: String) {
        val k = kotak[w]
        val x = k.left + 16f * ss
        val y = k.top + 18f * ss
        c.drawCircle(x + 4f * ss, y, 4f * ss, isi(rgb(MERAH)))
        tulis(c, teks, x + 14f * ss, y, 13f * ss, rgb(0xFFFFFF, 0.6f))
    }

    private fun sorot(c: Canvas, k: RectF, r: Float, t: Int) {
        if (ditekan == t) c.drawRoundRect(k, r, r, isi(rgb(0xFFFFFF, 0.08f)))
    }

    // =====================================================================
    //  Ukuran
    // =====================================================================

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        ww = w.toFloat()
        hh = h.toFloat()
        if (w < 8 || h < 8) return
        ss = min(hh / 600f, ww / 1000f)
        jejari = 22f * ss

        val p = 14f * ss
        val g = 12f * ss
        val sbw = max(64f * ss, ww * 0.075f)
        sisi.set(ww - p - sbw, p, ww - p, hh - p)

        val x0 = p
        val x1 = sisi.left - g
        val lebar = x1 - x0 - 2f * g
        val ca = lebar * 0.24f
        val cb = lebar * 0.44f
        val ax = x0
        val bx = ax + ca + g
        val cx = bx + cb + g
        val atasH = (hh - 2f * p - g) * 0.44f
        val y1 = p + atasH
        val y2 = y1 + g
        val y3 = hh - p

        kotak[W_BATERI].set(ax, p, ax + ca, y1)
        kotak[W_JALAN].set(ax, y2, ax + ca, y3)
        kotak[W_JAM].set(bx, p, bx + cb, y1)
        kotak[W_MEDIA].set(bx, y2, bx + cb, y3)
        kotak[W_SOLAT].set(cx, p, x1, y1)
        kotak[W_LAJU].set(cx, y2, x1, y3)

        for (i in 0 until W_BILANGAN) {
            val k = kotak[i]
            isiPanel[i] = lin(
                k.left, k.top, k.right * 0.3f + k.left * 0.7f, k.bottom,
                0f to rgb(0x4A0D12, 0.88f), 1f to rgb(0x1A0406, 0.92f)
            )
        }

        latar = rad(ww * 0.45f, -hh * 0.1f, ww * 0.95f, 0f to rgb(0x8A1018), 0.55f to rgb(0x3A060A), 1f to rgb(0x0E0204))
        silau = rad(ww * 0.95f, hh * 1.05f, ww * 0.45f, 0f to rgb(0xC0141E, 0.35f), 1f to rgb(0xC0141E, 0f))

        // slot app dalam bar sisi
        val atas = sisi.top + sisi.height() * 0.2f
        val bawah = sisi.bottom - 8f * ss
        val langkah = (bawah - atas) / 6f
        val isz = min(sisi.width() * 0.62f, langkah * 0.8f)
        for (i in 0 until 6) {
            val cy = atas + langkah * (i + 0.5f)
            slot[i].set(sisi.centerX() - isz / 2f, cy - isz / 2f, sisi.centerX() + isz / 2f, cy + isz / 2f)
        }

        // butang media
        val m = kotak[W_MEDIA]
        val bs = min(m.height() * 0.2f, m.width() * 0.12f)
        val by = m.bottom - 18f * ss - bs / 2f
        var bxm = m.left + 18f * ss + bs / 2f
        for (i in 0 until 3) {
            val s = if (i == 1) bs * 1.15f else bs * 0.85f
            butMedia[i].set(bxm - s / 2f, by - s / 2f, bxm + s / 2f, by + s / 2f)
            bxm += bs * 1.25f
        }
        sedia = true
    }

    // =====================================================================
    //  Lukis
    // =====================================================================

    private fun kemaskiniJam() {
        kal.timeInMillis = System.currentTimeMillis()
        val j = kal.get(Calendar.HOUR).let { if (it == 0) 12 else it }.toString()
        val m = dua(kal.get(Calendar.MINUTE))
        val kini = SystemClock.uptimeMillis()
        if (j != jamTeks) {
            jamLama = if (jamTeks.isEmpty()) j else jamTeks
            jamTeks = j
            flipJam = if (jamLama == j) 0L else kini
        }
        if (m != minTeks) {
            minLama = if (minTeks.isEmpty()) m else minTeks
            minTeks = m
            flipMin = if (minLama == m) 0L else kini
        }
        ampm = if (kal.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
        jamKecil = "$jamTeks:$minTeks"
        tarikhTeks = HARI[kal.get(Calendar.DAY_OF_WEEK) - 1] + ", " +
            kal.get(Calendar.DAY_OF_MONTH) + " " + BULAN[kal.get(Calendar.MONTH)]
    }

    override fun onDraw(c: Canvas) {
        if (!sedia) return
        val kini = SystemClock.uptimeMillis()
        val dt = min(kini - masaLukis, 50L) / 1000f
        masaLukis = kini
        if (kini - masaGps > 4000L) laju = 0f
        lajuTampil += (laju - lajuTampil) * min(1f, dt * 5f)
        var beza = (arah - arahTampil + 540f) % 360f - 180f
        if (abs(beza) < 0.2f) beza = 0f
        arahTampil = (arahTampil + beza * min(1f, dt * 4f) + 360f) % 360f
        kemaskiniJam()

        latar?.let { c.drawRect(0f, 0f, ww, hh, isiG(it)) }
        silau?.let { c.drawRect(0f, 0f, ww, hh, isiG(it)) }

        lukisBateri(c)
        lukisJalan(c)
        lukisJam(c, kini)
        lukisMedia(c)
        lukisSolat(c)
        lukisLaju(c)
        lukisSisi(c)

        val flip = kini - flipJam < FLIP_MS || kini - flipMin < FLIP_MS
        val aktif = flip || abs(lajuTampil - laju) > 0.3f || abs((arah - arahTampil + 540f) % 360f - 180f) > 0.5f
        removeCallbacks(tik)
        postDelayed(tik, if (aktif) 33L else 1000L - System.currentTimeMillis() % 1000L)
    }

    // ----- RAM (untuk player tanpa bateri) -----
    private fun lukisRam(c: Canvas) {
        val kini = SystemClock.uptimeMillis()
        if (ramGuna < 0 || kini - masaRam > 3000L) {
            masaRam = kini
            runCatching {
                pengurusAktiviti.getMemoryInfo(infoMemori)
                if (infoMemori.totalMem > 0L) {
                    ramGuna = ((infoMemori.totalMem - infoMemori.availMem) * 100L / infoMemori.totalMem).toInt()
                    ramJumlahGb = infoMemori.totalMem / 1_073_741_824f
                }
            }
        }
        val k = kotak[W_BATERI]
        panel(c, W_BATERI)
        sorot(c, k, jejari, T_BATERI)
        label(c, W_BATERI, "Memori")
        val pd = 18f * ss
        val kh = k.height()
        val saiz = min(kh * 0.3f, k.width() * 0.3f)
        tulis(c, if (ramGuna < 0) "--%" else "$ramGuna%", k.left + pd, k.top + kh * 0.38f, saiz, rgb(0xFFFFFF), tfTebal)
        val gb = if (ramJumlahGb > 0f) String.format(java.util.Locale.US, " / %.1f GB", ramJumlahGb) else ""
        tulis(c, "RAM DIGUNA$gb", k.left + pd, k.top + kh * 0.58f, 11f * ss, rgb(0xFFFFFF, 0.55f))
        val by = k.top + kh * 0.84f
        val bh = max(6f * ss, kh * 0.05f)
        val bl = k.left + pd
        val br = k.right - pd
        val sk = 10f * ss
        tulis(c, "0", bl, by - bh - sk, sk, rgb(0xFFFFFF, 0.45f))
        tulis(c, "50", (bl + br) / 2f, by - bh - sk, sk, rgb(0xFFFFFF, 0.45f), jajar = Paint.Align.CENTER)
        tulis(c, "100", br, by - bh - sk, sk, rgb(0xFFFFFF, 0.45f), jajar = Paint.Align.RIGHT)
        kot.set(bl, by - bh / 2f, br, by + bh / 2f)
        c.drawRoundRect(kot, bh / 2f, bh / 2f, isi(rgb(0xFFFFFF, 0.1f)))
        val f = max(0, ramGuna) / 100f
        val warna = when {
            ramGuna < 70 -> 0x22C55E
            ramGuna < 85 -> 0xF59E0B
            else -> 0xEF4444
        }
        if (f > 0f) {
            kot.set(bl, by - bh / 2f, bl + (br - bl) * f, by + bh / 2f)
            c.drawRoundRect(kot, bh / 2f, bh / 2f, isi(rgb(warna)))
            c.drawCircle(kot.right, by, bh * 0.9f, isi(rgb(warna)))
        }
    }

    // ----- Bateri -----
    private fun lukisBateri(c: Canvas) {
        if (tiadaBateri) {
            lukisRam(c)
            return
        }
        val k = kotak[W_BATERI]
        panel(c, W_BATERI)
        sorot(c, k, jejari, T_BATERI)
        label(c, W_BATERI, "Bateri")
        val pd = 18f * ss
        val kh = k.height()
        val teks = if (bateri < 0) "--%" else "$bateri%"
        val saiz = min(kh * 0.3f, k.width() * 0.3f)
        tulis(c, teks, k.left + pd, k.top + kh * 0.38f, saiz, rgb(0xFFFFFF), tfTebal)
        tulis(
            c, if (mengecas) "SEDANG CAS" else "GUNA BATERI", k.left + pd, k.top + kh * 0.58f,
            11f * ss, rgb(0xFFFFFF, 0.55f), tfSedang
        )

        val by = k.top + kh * 0.84f
        val bh = max(6f * ss, kh * 0.05f)
        val bl = k.left + pd
        val br = k.right - pd
        val sk = 10f * ss
        tulis(c, "0", bl, by - bh - sk, sk, rgb(0xFFFFFF, 0.45f))
        tulis(c, "50", (bl + br) / 2f, by - bh - sk, sk, rgb(0xFFFFFF, 0.45f), jajar = Paint.Align.CENTER)
        tulis(c, "100", br, by - bh - sk, sk, rgb(0xFFFFFF, 0.45f), jajar = Paint.Align.RIGHT)
        kot.set(bl, by - bh / 2f, br, by + bh / 2f)
        c.drawRoundRect(kot, bh / 2f, bh / 2f, isi(rgb(0xFFFFFF, 0.1f)))
        val f = max(0, bateri) / 100f
        val warna = when {
            mengecas || bateri > 30 -> 0x22C55E
            bateri > 15 -> 0xF59E0B
            else -> 0xEF4444
        }
        if (f > 0f) {
            kot.set(bl, by - bh / 2f, bl + (br - bl) * f, by + bh / 2f)
            c.drawRoundRect(kot, bh / 2f, bh / 2f, isi(rgb(warna)))
            c.drawCircle(kot.right, by, bh * 0.9f, isi(rgb(warna)))
        }
    }

    // ----- Peta OpenStreetMap -----
    private fun lukisJalan(c: Canvas) {
        val k = kotak[W_JALAN]
        panel(c, W_JALAN)
        c.save()
        lt.rewind()
        lt.addRoundRect(k, jejari, jejari, Path.Direction.CW)
        c.clipPath(lt)
        c.drawRect(k, isi(rgb(0x120406)))

        // titik kedudukan di bawah sedikit supaya nampak lebih banyak jalan di depan
        val px = k.centerX()
        val py = k.top + k.height() * 0.64f
        val zum = if (lajuTampil > 80f) 15 else 16
        val skala = max(1f, ss)
        c.save()
        c.rotate(-arahTampil, px, py)
        c.scale(skala, skala, px, py)
        val j = peta.jejariUntuk(k.width(), k.height(), px - k.left, py - k.top) / skala
        peta.lukis(c, lat, lon, zum, px, py, j)
        c.restore()

        // gelapkan atas dan bawah supaya tulisan jelas
        c.drawRect(k.left, k.top, k.right, k.top + 46f * ss, isiG(lin(0f, k.top, 0f, k.top + 46f * ss, 0f to rgb(0x14030A, 0.85f), 1f to rgb(0x14030A, 0f))))
        c.drawRect(k.left, k.bottom - 52f * ss, k.right, k.bottom, isiG(lin(0f, k.bottom - 52f * ss, 0f, k.bottom, 0f to rgb(0x14030A, 0f), 1f to rgb(0x14030A, 0.85f))))

        if (!peta.adaTile) {
            tulis(c, "Memuat peta…", k.centerX(), k.top + k.height() * 0.4f, 12f * ss, rgb(0xFFFFFF, 0.45f), jajar = Paint.Align.CENTER)
        }

        // penanda lokasi: anak panah navigasi
        val a = 15f * ss
        c.drawCircle(px, py, a * 2.2f, isi(rgb(MERAH, if (adaLokasi) 0.18f else 0.08f)))
        if (adaLokasi) {
            lt.rewind()
            lt.moveTo(px, py - a * 1.1f)
            lt.lineTo(px + a * 0.8f, py + a * 0.85f)
            lt.lineTo(px, py + a * 0.4f)
            lt.lineTo(px - a * 0.8f, py + a * 0.85f)
            lt.close()
            c.drawPath(lt, isi(rgb(MERAH)))
            c.drawPath(lt, gar(rgb(0xFFFFFF), 2.2f * ss))
        } else {
            c.drawCircle(px, py, a * 0.45f, isi(rgb(0xFFFFFF, 0.5f)))
        }
        c.restore()

        sorot(c, k, jejari, T_JALAN)
        label(c, W_JALAN, if (adaLokasi) "Peta" else "Peta · mencari GPS")
        tulis(c, "© OpenStreetMap © CARTO", k.left + 14f * ss, k.bottom - 14f * ss, 9f * ss, rgb(0xFFFFFF, 0.55f))
        val lj = Math.round(lajuTampil).toString()
        val sz = 26f * ss
        val lw = lebarTeks(" km/j", 12f * ss, tfSedang)
        tulis(c, " km/j", k.right - 16f * ss - lw, k.bottom - 22f * ss, 12f * ss, rgb(0xFFFFFF, 0.6f))
        tulis(c, lj, k.right - 16f * ss - lw, k.bottom - 24f * ss, sz, rgb(0xFFFFFF), tfTebal, Paint.Align.RIGHT)
    }

    // ----- Jam flip -----
    private fun kad(c: Canvas, k: RectF, teks: String, warna: Int, atasSahaja: Boolean?, sy: Float) {
        // atasSahaja: true = separuh atas, false = separuh bawah, null = penuh
        val mid = k.centerY()
        c.save()
        when (atasSahaja) {
            true -> c.clipRect(k.left - 2f, k.top - 2f, k.right + 2f, mid)
            false -> c.clipRect(k.left - 2f, mid, k.right + 2f, k.bottom + 2f)
            null -> {}
        }
        if (sy != 1f) c.scale(1f, sy, k.centerX(), mid)
        val r = k.width() * 0.12f
        c.drawRoundRect(k, r, r, isiG(lin(0f, k.top, 0f, k.bottom, 0f to rgb(0x3A0D10), 0.5f to rgb(0x2A080B), 1f to rgb(0x1E0507))))
        c.drawRoundRect(k, r, r, gar(rgb(0xFFFFFF, 0.07f), 1.2f * ss))
        tulis(c, teks, k.centerX(), mid + k.height() * 0.02f, k.height() * 0.74f, warna, tfSedang, Paint.Align.CENTER)
        c.restore()
    }

    private fun flip(c: Canvas, k: RectF, baru: String, lama: String, mula: Long, kini: Long, warna: Int) {
        val t = (kini - mula).toFloat() / FLIP_MS
        if (mula == 0L || t >= 1f) {
            kad(c, k, baru, warna, null, 1f)
        } else {
            kad(c, k, baru, warna, true, 1f)
            kad(c, k, lama, warna, false, 1f)
            if (t < 0.5f) kad(c, k, lama, warna, true, 1f - t * 2f)
            else kad(c, k, baru, warna, false, t * 2f - 1f)
        }
        val mid = k.centerY()
        c.drawLine(k.left, mid, k.right, mid, gar(rgb(0x000000, 0.55f), 2f * ss, false))
    }

    private fun lukisJam(c: Canvas, kini: Long) {
        val k = kotak[W_JAM]
        panel(c, W_JAM)
        sorot(c, k, jejari, T_JAM)
        label(c, W_JAM, "Jam")
        val kh = k.height()
        val ch = min(kh * 0.5f, k.width() * 0.3f)
        val cw = ch * 0.92f
        val g = ch * 0.08f
        val apw = lebarTeks("AM", ch * 0.2f, tfSedang)
        val jumlah = cw * 2f + g + g * 2f + apw
        var x = k.centerX() - jumlah / 2f
        val y = k.top + kh * 0.14f
        kot.set(x, y, x + cw, y + ch)
        flip(c, RectF(kot), jamTeks, jamLama, flipJam, kini, rgb(0xFFFFFF))
        x += cw + g
        kot.set(x, y, x + cw, y + ch)
        flip(c, RectF(kot), minTeks, minLama, flipMin, kini, rgb(MERAH))
        x += cw + g * 2f
        tulis(c, ampm, x, y + ch * 0.55f, ch * 0.2f, rgb(0xFFFFFF, 0.9f))
        tulis(c, tarikhTeks, k.centerX(), k.top + kh * 0.85f, min(kh * 0.1f, 24f * ss), rgb(0xFFFFFF, 0.92f), tfSedang, Paint.Align.CENTER)
    }

    // ----- Muzik -----
    private fun glifMedia(c: Canvas, jenis: Int, k: RectF, warna: Int) {
        val cx = k.centerX()
        val cy = k.centerY()
        val s = k.width() * 0.22f
        val p = isi(warna)
        when (jenis) {
            0, 2 -> {
                val a = if (jenis == 0) -1f else 1f
                lt.rewind()
                lt.moveTo(cx - a * s * 0.7f, cy - s)
                lt.lineTo(cx + a * s * 0.6f, cy)
                lt.lineTo(cx - a * s * 0.7f, cy + s)
                lt.close()
                c.drawPath(lt, p)
                c.drawRoundRect(
                    if (a > 0) cx + s * 0.6f else cx - s * 0.85f, cy - s,
                    if (a > 0) cx + s * 0.85f else cx - s * 0.6f, cy + s, s * 0.1f, s * 0.1f, p
                )
            }
            3 -> {
                c.drawRoundRect(cx - s * 0.75f, cy - s, cx - s * 0.2f, cy + s, s * 0.12f, s * 0.12f, p)
                c.drawRoundRect(cx + s * 0.2f, cy - s, cx + s * 0.75f, cy + s, s * 0.12f, s * 0.12f, p)
            }
            else -> {
                lt.rewind()
                lt.moveTo(cx - s * 0.6f, cy - s)
                lt.lineTo(cx + s * 0.95f, cy)
                lt.lineTo(cx - s * 0.6f, cy + s)
                lt.close()
                c.drawPath(lt, p)
            }
        }
    }

    private fun lukisNota(c: Canvas, cx: Float, cy: Float, s: Float, warna: Int) {
        val p = isi(warna)
        c.drawOval(cx - s * 0.55f, cy + s * 0.35f, cx - s * 0.05f, cy + s * 0.72f, p)
        c.drawOval(cx + s * 0.35f, cy + s * 0.2f, cx + s * 0.85f, cy + s * 0.57f, p)
        c.drawRect(cx - s * 0.14f, cy - s * 0.6f, cx - s * 0.05f, cy + s * 0.55f, p)
        c.drawRect(cx + s * 0.76f, cy - s * 0.75f, cx + s * 0.85f, cy + s * 0.4f, p)
        lt.rewind()
        lt.moveTo(cx - s * 0.14f, cy - s * 0.6f)
        lt.lineTo(cx + s * 0.85f, cy - s * 0.75f)
        lt.lineTo(cx + s * 0.85f, cy - s * 0.5f)
        lt.lineTo(cx - s * 0.14f, cy - s * 0.35f)
        lt.close()
        c.drawPath(lt, p)
    }

    private fun lukisMedia(c: Canvas) {
        val k = kotak[W_MEDIA]
        panel(c, W_MEDIA)
        val mc = pengawal
        val meta = mc?.metadata
        val seni: Bitmap? = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        c.save()
        lt.rewind()
        lt.addRoundRect(k, jejari, jejari, Path.Direction.CW)
        c.clipPath(lt)
        if (seni != null && !seni.isRecycled && seni.width > 0 && seni.height > 0) {
            // potong tengah supaya penuh
            val nk = k.width() / k.height()
            val nb = seni.width.toFloat() / seni.height
            if (nb > nk) {
                val lw = (seni.height * nk).toInt()
                val x0 = (seni.width - lw) / 2
                sumber.set(x0, 0, x0 + lw, seni.height)
            } else {
                val lh = (seni.width / nk).toInt()
                val y0 = (seni.height - lh) / 2
                sumber.set(0, y0, seni.width, y0 + lh)
            }
            c.drawBitmap(seni, sumber, k, gp)
            c.drawRect(k, isiG(lin(k.left, 0f, k.right, 0f, 0f to rgb(0x14030A, 0.92f), 0.55f to rgb(0x14030A, 0.55f), 1f to rgb(0x14030A, 0.1f))))
            c.drawRect(k, isiG(lin(0f, k.top, 0f, k.bottom, 0.45f to rgb(0x000000, 0f), 1f to rgb(0x000000, 0.65f))))
        } else {
            lukisNota(c, k.right - k.width() * 0.2f, k.centerY() - k.height() * 0.05f, k.height() * 0.32f, rgb(MERAH, 0.25f))
        }
        c.restore()
        if (ditekan == T_MEDIA) c.drawRoundRect(k, jejari, jejari, isi(rgb(0xFFFFFF, 0.06f)))

        val pd = 18f * ss
        val lebarTks = k.width() * 0.62f
        val kh = k.height()
        val akses = adaAkses()
        val app = mc?.packageName?.let { pk ->
            runCatching { act.packageManager.getApplicationLabel(act.packageManager.getApplicationInfo(pk, 0)).toString() }.getOrNull()
        }
        label(c, W_MEDIA, if (app != null) "Muzik · $app" else "Muzik")

        val tajuk: String
        val artis: String
        when {
            !akses -> {
                tajuk = "Paparkan lagu di sini"
                artis = "Tekan untuk beri akses notifikasi"
            }
            mc == null -> {
                tajuk = "Tiada lagu dimainkan"
                artis = "Tekan untuk buka app muzik"
            }
            else -> {
                tajuk = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                    ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: "Tanpa tajuk"
                artis = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                    ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
            }
        }
        val st = min(kh * 0.12f, 30f * ss)
        tulis(c, potong(tajuk, lebarTks, st, tfTebal), k.left + pd, k.top + kh * 0.3f, st, rgb(0xFFFFFF), tfTebal)
        tulis(c, potong(artis, lebarTks, st * 0.55f, tfSedang), k.left + pd, k.top + kh * 0.3f + st * 1.05f, st * 0.55f, rgb(0xFFFFFF, 0.7f))

        if (mc == null) return

        // bar kemajuan
        val ps = mc.playbackState
        val tempoh = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        if (ps != null && tempoh > 0L) {
            var kedudukan = ps.position
            if (ps.state == PlaybackState.STATE_PLAYING && ps.lastPositionUpdateTime > 0L) {
                kedudukan += ((SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime) * ps.playbackSpeed).toLong()
            }
            val f = (kedudukan.toFloat() / tempoh).coerceIn(0f, 1f)
            val py = butMedia[0].top - 14f * ss
            val pl = k.left + pd
            val pr = k.right - pd
            c.drawLine(pl, py, pr, py, gar(rgb(0xFFFFFF, 0.18f), 3f * ss))
            c.drawLine(pl, py, pl + (pr - pl) * f, py, gar(rgb(MERAH), 3f * ss))
            c.drawCircle(pl + (pr - pl) * f, py, 5f * ss, isi(rgb(0xFFFFFF)))
            val sisa = max(0L, tempoh - kedudukan) / 1000L
            tulis(c, "-${sisa / 60}:${dua((sisa % 60).toInt())}", pr, py - 12f * ss, 11f * ss, rgb(0xFFFFFF, 0.6f), jajar = Paint.Align.RIGHT)
        }

        // butang
        val main = sedangMain()
        for (i in 0 until 3) {
            val b = butMedia[i]
            val t = T_PREV + i
            if (i == 1) {
                c.drawCircle(b.centerX(), b.centerY(), b.width() / 2f, isiG(lin(0f, b.top, 0f, b.bottom, 0f to rgb(MERAH), 1f to rgb(MERAH_GELAP))))
                if (ditekan == t) c.drawCircle(b.centerX(), b.centerY(), b.width() / 2f, isi(rgb(0xFFFFFF, 0.2f)))
                glifMedia(c, if (main) 3 else 1, b, rgb(0xFFFFFF))
            } else {
                c.drawCircle(b.centerX(), b.centerY(), b.width() / 2f, isi(rgb(0xFFFFFF, if (ditekan == t) 0.22f else 0.1f)))
                glifMedia(c, if (i == 0) 0 else 2, b, rgb(0xFFFFFF, 0.9f))
            }
        }
    }

    // ----- Waktu solat -----
    private fun lukisSolat(c: Canvas) {
        val k = kotak[W_SOLAT]
        panel(c, W_SOLAT)
        sorot(c, k, jejari, T_ZON)
        label(c, W_SOLAT, "Waktu Solat")
        tulis(
            c, if (zon != null) "Zon $zon" else "Pilih zon ›", k.right - 16f * ss, k.top + 18f * ss,
            12f * ss, rgb(if (zon != null) 0xFFFFFF else MERAH, 0.75f), jajar = Paint.Align.RIGHT
        )
        val pd = 12f * ss
        val atas = k.top + 38f * ss
        val bawah = k.bottom - pd
        val lw = (k.width() - pd * 3f) / 2f
        val lh = (bawah - atas - pd * 2f) / 3f
        for (i in 0 until 6) {
            val col = i / 3
            val row = i % 3
            val x = k.left + pd + col * (lw + pd)
            val y = atas + row * (lh + pd)
            kot.set(x, y, x + lw, y + lh)
            val hi = i == seterusnya
            val r = min(lh * 0.3f, 12f * ss)
            if (hi) {
                c.drawRoundRect(kot, r, r, isiG(lin(0f, kot.top, 0f, kot.bottom, 0f to rgb(MERAH), 1f to rgb(MERAH_GELAP))))
            } else {
                c.drawRoundRect(kot, r, r, isi(rgb(0x000000, 0.22f)))
            }
            val sz = min(lh * 0.36f, lw * 0.14f)
            tulis(c, NAMA_SOLAT[i], x + 10f * ss, kot.centerY() - (if (hi) sz * 0.45f else 0f), sz * 0.66f, rgb(0xFFFFFF, if (hi) 0.95f else 0.6f))
            tulis(c, solat.getOrElse(i) { "--:--" }, kot.right - 10f * ss, kot.centerY() - (if (hi) sz * 0.45f else 0f), sz, rgb(0xFFFFFF), tfTebal, Paint.Align.RIGHT)
            if (hi) {
                val m = when {
                    minit < 0 -> "esok"
                    minit < 60 -> "dalam $minit min"
                    else -> "dalam ${minit / 60}j ${minit % 60}m"
                }
                tulis(c, m, x + 10f * ss, kot.centerY() + sz * 0.55f, sz * 0.58f, rgb(0xFFFFFF, 0.9f))
            }
        }
    }

    // ----- Meter laju -----
    private fun lukisLaju(c: Canvas) {
        val k = kotak[W_LAJU]
        panel(c, W_LAJU)
        label(c, W_LAJU, "Laju")
        val r = min(k.width(), k.height()) * 0.36f
        val cx = k.centerX()
        val cy = k.centerY() + k.height() * 0.06f
        kot.set(cx - r, cy - r, cx + r, cy + r)
        val tebal = r * 0.13f
        c.drawArc(kot, 135f, 270f, false, gar(rgb(0xFFFFFF, 0.1f), tebal))
        // tanda
        for (i in 0..20) {
            val sudut = Math.toRadians((135.0 + i * 13.5))
            val besar = i % 5 == 0
            val r0 = r - tebal * (if (besar) 1.6f else 1.2f)
            val r1 = r - tebal * 0.9f
            val cs = Math.cos(sudut).toFloat()
            val sn = Math.sin(sudut).toFloat()
            c.drawLine(cx + cs * r0, cy + sn * r0, cx + cs * r1, cy + sn * r1, gar(rgb(0xFFFFFF, if (besar) 0.45f else 0.18f), (if (besar) 2f else 1.2f) * ss))
        }
        val f = (lajuTampil / 200f).coerceIn(0f, 1f)
        if (f > 0.002f) {
            val sg = SweepGradient(cx, cy, intArrayOf(rgb(MERAH_GELAP), rgb(MERAH), rgb(0xFF8A8A)), floatArrayOf(0f, 0.5f, 0.75f))
            c.save()
            c.rotate(135f, cx, cy)
            c.drawArc(kot, 0f, 270f * f, false, gar(rgb(0xFFFFFF), tebal).also { it.shader = sg })
            c.restore()
        }
        tulis(c, Math.round(lajuTampil).toString(), cx, cy - r * 0.05f, r * 0.62f, rgb(0xFFFFFF), tfTebal, Paint.Align.CENTER)
        tulis(c, "km/j", cx, cy + r * 0.42f, r * 0.18f, rgb(0xFFFFFF, 0.6f), tfSedang, Paint.Align.CENTER)
        tulis(c, "0", cx - r * 0.55f, cy + r * 0.82f, r * 0.13f, rgb(0xFFFFFF, 0.4f), tfNipis, Paint.Align.CENTER)
        tulis(c, "200", cx + r * 0.55f, cy + r * 0.82f, r * 0.13f, rgb(0xFFFFFF, 0.4f), tfNipis, Paint.Align.CENTER)
    }

    // ----- Bar sisi -----
    private fun lukisSisi(c: Canvas) {
        val k = sisi
        val r = k.width() * 0.35f
        c.drawRoundRect(k, r, r, isi(rgb(0x14030A, 0.75f)))
        c.drawRoundRect(k, r, r, gar(rgb(0xFF6B6B, 0.14f), 1.2f * ss))
        val cx = k.centerX()
        tulis(c, jamKecil, cx, k.top + k.height() * 0.06f, k.width() * 0.26f, rgb(0xFFFFFF), tfTebal, Paint.Align.CENTER)
        // ikon bateri kecil (player tanpa bateri: tak perlu)
        if (!tiadaBateri) lukisIkonBateri(c, k, cx)
        lukisSlot(c)
    }

    private fun lukisIkonBateri(c: Canvas, k: RectF, cx: Float) {
        val bw = k.width() * 0.34f
        val bh = bw * 0.48f
        val by = k.top + k.height() * 0.12f
        kot.set(cx - bw / 2f, by - bh / 2f, cx + bw / 2f, by + bh / 2f)
        c.drawRoundRect(kot, bh * 0.25f, bh * 0.25f, gar(rgb(0xFFFFFF, 0.7f), 1.4f * ss))
        c.drawRect(kot.right, by - bh * 0.2f, kot.right + 2.5f * ss, by + bh * 0.2f, isi(rgb(0xFFFFFF, 0.7f)))
        val f = max(0, bateri) / 100f
        if (f > 0f) {
            val i = 2.5f * ss
            c.drawRoundRect(kot.left + i, kot.top + i, kot.left + i + (kot.width() - 2 * i) * f, kot.bottom - i, 1.5f * ss, 1.5f * ss,
                isi(rgb(if (mengecas || bateri > 15) 0x22C55E else 0xEF4444)))
        }
    }

    private fun lukisSlot(c: Canvas) {
        for (i in 0 until 6) {
            val s = slot[i]
            if (i == 5) {
                c.drawCircle(s.centerX(), s.centerY(), s.width() / 2f, isi(rgb(MERAH, 0.12f)))
                c.drawCircle(s.centerX(), s.centerY(), s.width() / 2f, gar(rgb(MERAH), 1.8f * ss))
                val g = s.width() * 0.11f
                val p = isi(rgb(MERAH))
                for (a in 0 until 2) for (b in 0 until 2) {
                    val x0 = s.centerX() - g * 1.1f + a * g * 1.2f
                    val y0 = s.centerY() - g * 1.1f + b * g * 1.2f
                    c.drawRoundRect(x0, y0, x0 + g, y0 + g, g * 0.25f, g * 0.25f, p)
                }
            } else {
                val d = ikon.getOrNull(i)
                if (d != null) {
                    d.setBounds(Math.round(s.left), Math.round(s.top), Math.round(s.right), Math.round(s.bottom))
                    d.draw(c)
                } else {
                    val rr = s.width() * 0.26f
                    c.drawRoundRect(s, rr, rr, isiG(lin(0f, s.top, 0f, s.bottom, 0f to rgb(0x5A1218), 1f to rgb(0x2A070A))))
                    c.drawRoundRect(s, rr, rr, gar(rgb(MERAH, 0.5f), 1.2f * ss))
                    tulis(c, NAMA_SLOT[i].substring(0, 1), s.centerX(), s.centerY(), s.width() * 0.45f, rgb(0xFFFFFF), tfTebal, Paint.Align.CENTER)
                }
            }
            if (ditekan == i) {
                kot.set(s.left - 5f * ss, s.top - 5f * ss, s.right + 5f * ss, s.bottom + 5f * ss)
                c.drawRoundRect(kot, s.width() * 0.3f, s.width() * 0.3f, isi(rgb(0xFFFFFF, 0.15f)))
            }
        }
    }
}
