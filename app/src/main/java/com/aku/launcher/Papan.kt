package com.aku.launcher

import android.Manifest
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.ToneGenerator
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
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Skrin utama gaya widget. Widget dalam grid berhalaman (boleh tambah, buang, pindah, ubah saiz),
// bar app di kanan, dan tema/bahasa/fon ikut Tetapan.
class Papan(private val act: MainActivity) : View(act), LocationListener {

    // ===== Diisi oleh MainActivity =====
    var solat: Array<String> = Array(6) { "--:--" }
    var seterusnya = -1
    var minit = 0
    var zon: String? = null
    var ikon: Array<Drawable?> = arrayOfNulls<Drawable>(6)

    // ===== Tetapan =====
    private val tetapan = Tetapan(act)
    private var p = Palet(Tema.warna(0), true)
    private var item: MutableList<ItemWidget> = ArrayList()
    private var hal = 0               // halaman widget semasa
    private var geser = 0f            // animasi tukar halaman
    private val bilHal: Int get() = max(1, (item.maxOfOrNull { it.hal } ?: 0) + 1)
    private fun adaDiHal(j: JenisWidget) = item.any { it.hal == hal && it.jenis == j }
    private var tfSedang: Typeface = Typeface.DEFAULT
    private var tfTebal: Typeface = Typeface.DEFAULT_BOLD
    private var jamAnalog = false
    private var namaKereta = ""
    private var model = ""
    private var plat = ""
    private var mod = 1
    private var gayaMeterTetap = -1
    private val gayaMeter: Int get() = if (gayaMeterTetap >= 0) gayaMeterTetap else mod
    private var had = 110
    private var hadAktif = true
    private var bunyi = true
    private var appRadio = ""
    private var servis: List<Servis> = emptyList()
    private var wallpaper: Bitmap? = null
    private var wallpaperVersi = -1
    private var logo: Bitmap? = null        // logo asal, atau topeng ALPHA_8 jika satu warna
    private var logoKunci = ""

    // ===== Bateri / RAM =====
    private var bateri = -1
    private var mengecas = false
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
    private var lokasiAkhir: Location? = null
    private var odoBelumSimpan = 0f
    // komputer perjalanan
    private var tripMeter = 0L
    private var tripMs = 0L
    private var tripMaks = 0f
    private var masaGpsLalu = 0L
    private val peta = PetaOsm(act) { postInvalidate() }

    // ===== Amaran had laju =====
    private var nada: ToneGenerator? = null
    private var masaBunyi = 0L

    // ===== Media =====
    private val komponen = ComponentName(act, PendengarMedia::class.java)
    private val pengurus = act.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private var muzik: MediaController? = null
    private var radio: MediaController? = null
    private var dengarAktif = false
    private var akses = false
    private var masaAkses = 0L
    private val panggilBalik = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = invalidate()
        override fun onMetadataChanged(metadata: MediaMetadata?) = invalidate()
        override fun onSessionDestroyed() {
            post { pilihSesi(runCatching { pengurus.getActiveSessions(komponen) }.getOrNull()) }
        }
    }
    private val dengarSesi = MediaSessionManager.OnActiveSessionsChangedListener { senarai ->
        post { pilihSesi(senarai) }
    }

    // ===== YouTube dalam widget muzik =====
    var video = false
        set(v) {
            field = v
            if (!v) act.tutupVideo()
            invalidate()
        }
    private val kotakVideo = RectF()
    private var videoDitunjuk = false

    // ===== Alat lukis =====
    private val cat = Paint()
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val lt = Path()
    private val kot = RectF()
    private val sumber = Rect()

    // ===== Ukuran =====
    private var ww = 0f
    private var hh = 0f
    private var ss = 1f
    private var jejari = 0f
    private var sedia = false
    private val kotak = ArrayList<RectF>()   // kotak skrin untuk setiap item
    private val kawasan = RectF()            // kawasan grid widget
    private var cw = 1f                      // lebar satu petak grid (termasuk jarak)
    private var ch = 1f                      // tinggi satu petak grid (termasuk jarak)
    private var jarak = 0f
    private val sisi = RectF()
    private val slot = Array(6) { RectF() }
    private val butTetapan = RectF()

    // ===== Jam =====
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
    private class Zon(val k: RectF, val tindak: () -> Unit, val lama: (() -> Unit)? = null, val petak: Int = -1)

    private val sentuhan = ArrayList<Zon>()
    private val tolak = ViewConfiguration.get(act).scaledTouchSlop.toFloat()
    private var ditekan: Zon? = null
    private var panjang = false
    private var sentuhX = 0f
    private var sentuhY = 0f
    private var ubah = false          // mod susun widget
    private var seret = -1            // petak yang sedang diseret
    private var seretX = 0f
    private var seretY = 0f
    private var bergerak = false
    private var saiz = -1             // item yang sedang diubah saiz
    private var leret = false         // sentuhan di ruang kosong (leret halaman)
    private val tahanKosong = Runnable {
        if (ubah) return@Runnable
        panjang = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        ubah = true
        invalidate()
    }
    private val tahanKerja = Runnable {
        val z = ditekan ?: return@Runnable
        if (ubah) return@Runnable
        if (z.petak >= 0) {
            // tekan lama widget: masuk mod susun dan terus boleh seret
            panjang = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            ubah = true
            seret = z.petak
            bergerak = false
            invalidate()
        } else if (z.lama != null) {
            panjang = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            ditekan = null
            invalidate()
            z.lama.invoke()
        }
    }

    companion object {
        private const val FLIP_MS = 600L
        private const val HIJAU = 0x22C55E
        private const val KUNING = 0xF59E0B
        private const val MERAH = 0xEF4444

        private val SOLAT_MS = arrayOf("Subuh", "Syuruk", "Zohor", "Asar", "Maghrib", "Isyak")
        private val SOLAT_EN = arrayOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha")
        private val HARI_MS = arrayOf("Ahad", "Isnin", "Selasa", "Rabu", "Khamis", "Jumaat", "Sabtu")
        private val HARI_EN = arrayOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
        private val BULAN_MS = arrayOf(
            "Januari", "Februari", "Mac", "April", "Mei", "Jun",
            "Julai", "Ogos", "September", "Oktober", "November", "Disember"
        )
        private val BULAN_EN = arrayOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )

        // pakej app radio yang biasa ada pada player kereta
        private val RADIO_BIASA = listOf("radio", "fmradio", ".fm", "tuner")
    }

    init {
        muatTetapan()
    }

    // =====================================================================
    //  Tetapan
    // =====================================================================

    fun muatTetapan() {
        tetapan.pakaiBahasa()
        p = Palet(tetapan.aksen, tetapan.gelap)
        item = tetapan.susunan
        hal = hal.coerceIn(0, bilHal - 1)
        tfSedang = Tema.fon(tetapan.fon, false)
        tfTebal = Tema.fon(tetapan.fon, true)
        jamAnalog = tetapan.jamAnalog
        namaKereta = tetapan.namaKereta
        model = tetapan.model
        plat = tetapan.plat
        mod = tetapan.mod
        gayaMeterTetap = tetapan.gayaMeter
        if (tripMeter == 0L && tripMs == 0L) {
            tripMeter = tetapan.tripMeter
            tripMs = tetapan.tripMs
            tripMaks = tetapan.tripMaks
        }
        had = tetapan.had
        hadAktif = tetapan.hadAktif
        bunyi = tetapan.bunyi
        servis = tetapan.servis
        appRadio = tetapan.appRadio.ifEmpty { cariAppRadio() ?: "" }
        peta.tetapkan(p.gelap, p.aksen)
        if (item.none { it.jenis == JenisWidget.MUZIK } && video) video = false
        val v = tetapan.wallpaperVersi
        if (v != wallpaperVersi) {
            wallpaperVersi = v
            wallpaper = null
            if (v > 0) {
                val f = File(act.filesDir, "wallpaper.jpg")
                if (f.exists()) wallpaper = runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull()
            }
        }
        val lk = "${tetapan.logoVersi}/${tetapan.logoWarna}"
        if (lk != logoKunci) {
            logoKunci = lk
            logo = null
            if (tetapan.logoVersi > 0) {
                val f = File(act.filesDir, "logo.png")
                val asal = if (f.exists()) runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull() else null
                logo = if (asal != null && tetapan.logoWarna) runCatching { topengLogo(asal) }.getOrNull() ?: asal else asal
            }
        }
        masaAkses = 0L
        if (sedia) pilihSesi(runCatching { pengurus.getActiveSessions(komponen) }.getOrNull())
        invalidate()
    }

    private fun cariAppRadio(): String? {
        val pm = act.packageManager
        val cari = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return runCatching {
            pm.queryIntentActivities(cari, 0).map { it.activityInfo.packageName }
                .firstOrNull { pk -> RADIO_BIASA.any { pk.lowercase(Locale.US).contains(it) } }
        }.getOrNull()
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
        nada?.release()
        nada = null
        simpanOdo()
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
        if (visibility != VISIBLE) {
            henti()
            simpanOdo()
        }
    }

    private fun henti() {
        gps.removeUpdates(this)
        if (dengarAktif) {
            runCatching { pengurus.removeOnActiveSessionsChangedListener(dengarSesi) }
            dengarAktif = false
        }
        muzik?.unregisterCallback(panggilBalik)
        radio?.unregisterCallback(panggilBalik)
        muzik = null
        radio = null
    }

    private fun bacaBateri(i: Intent) {
        val aras = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val skala = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        bateri = if (aras >= 0 && skala > 0) aras * 100 / skala else -1
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        mengecas = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        val ada = i.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)
        val palam = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        // player kereta biasanya tiada bateri sebenar (sentiasa 100% dan dicas)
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
        masaGps = SystemClock.uptimeMillis()
        if (laju > 3f && masaGpsLalu > 0L) tripMs += min(5000L, masaGps - masaGpsLalu)
        masaGpsLalu = masaGps
        if (laju > tripMaks && location.hasAccuracy() && location.accuracy < 30f) tripMaks = laju
        lat = location.latitude
        lon = location.longitude
        adaLokasi = true
        if (location.hasBearing() && laju > 5f) arah = location.bearing

        // odometer anggaran dari GPS
        val akhir = lokasiAkhir
        if (location.hasAccuracy() && location.accuracy < 30f) {
            if (akhir != null && laju > 3f) {
                val d = akhir.distanceTo(location)
                if (d < 300f) {
                    odoBelumSimpan += d
                    tripMeter += d.toLong()
                }
                if (odoBelumSimpan > 200f) simpanOdo()
            }
            lokasiAkhir = location
        }
        invalidate()
    }

    private fun simpanOdo() {
        tetapan.tripMeter = tripMeter
        tetapan.tripMs = tripMs
        tetapan.tripMaks = tripMaks
        if (odoBelumSimpan < 1f) return
        tetapan.odoMeter = tetapan.odoMeter + odoBelumSimpan.toLong()
        odoBelumSimpan = 0f
    }

    private val odoKm: Long get() = (tetapan.odoMeter + odoBelumSimpan.toLong()) / 1000L

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    // ===== Media =====

    private fun adaAkses(): Boolean {
        val kini = SystemClock.uptimeMillis()
        if (masaAkses == 0L || kini - masaAkses > 3000L) {
            masaAkses = kini
            val s = Settings.Secure.getString(act.contentResolver, "enabled_notification_listeners")
            akses = s?.contains(act.packageName) == true
        }
        return akses
    }

    private fun mulaMedia() {
        masaAkses = 0L
        if (!adaAkses()) return
        runCatching {
            if (!dengarAktif) {
                pengurus.addOnActiveSessionsChangedListener(dengarSesi, komponen)
                dengarAktif = true
            }
            pilihSesi(pengurus.getActiveSessions(komponen))
        }
    }

    private fun main(mc: MediaController?): Boolean {
        val st = mc?.playbackState?.state ?: return false
        return st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
    }

    private fun pilihSesi(senarai: List<MediaController>?) {
        val bukanRadio = senarai?.filter { it.packageName != appRadio }.orEmpty()
        val m = bukanRadio.firstOrNull { main(it) } ?: bukanRadio.firstOrNull()
        val r = senarai?.firstOrNull { appRadio.isNotEmpty() && it.packageName == appRadio }
        if (m?.sessionToken != muzik?.sessionToken) {
            muzik?.unregisterCallback(panggilBalik)
            muzik = m
            m?.registerCallback(panggilBalik)
        }
        if (r?.sessionToken != radio?.sessionToken) {
            radio?.unregisterCallback(panggilBalik)
            radio = r
            r?.registerCallback(panggilBalik)
        }
        invalidate()
    }

    private fun namaApp(pk: String?): String? = pk?.let {
        runCatching { act.packageManager.getApplicationLabel(act.packageManager.getApplicationInfo(it, 0)).toString() }.getOrNull()
    }

    private fun buka(pk: String?): Boolean {
        val niat = pk?.let { act.packageManager.getLaunchIntentForPackage(it) } ?: return false
        return runCatching { act.startActivity(niat) }.isSuccess
    }

    // =====================================================================
    //  Sentuhan
    // =====================================================================

    private fun tambahZon(k: RectF, tindak: () -> Unit, lama: (() -> Unit)? = null, petak: Int = -1) {
        sentuhan.add(Zon(RectF(k), tindak, lama, petak))
    }

    private fun zonDi(x: Float, y: Float): Zon? {
        for (i in sentuhan.indices.reversed()) if (sentuhan[i].k.contains(x, y)) return sentuhan[i]
        return null
    }

    private fun petakDi(x: Float, y: Float): Int {
        for (i in item.indices.reversed()) if (item[i].hal == hal && kotak.getOrNull(i)?.contains(x, y) == true) return i
        return -1
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!sedia) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sentuhX = e.x
                sentuhY = e.y
                panjang = false
                bergerak = false
                leret = false
                ditekan = zonDi(e.x, e.y)
                if (ubah) {
                    // dalam mod susun: butang mod susun, pemegang saiz, badan widget
                    val z = ditekan
                    if (z == null || !zonUbah.contains(z)) {
                        ditekan = null
                        val ps = pemegangDi(e.x, e.y)
                        val pt = if (ps >= 0) -1 else petakDi(e.x, e.y)
                        when {
                            ps >= 0 -> saiz = ps
                            pt >= 0 -> seret = pt
                            else -> leret = true
                        }
                    }
                } else {
                    if (ditekan != null) postDelayed(tahanKerja, ViewConfiguration.getLongPressTimeout().toLong())
                    else if (kawasan.contains(e.x, e.y)) postDelayed(tahanKosong, ViewConfiguration.getLongPressTimeout().toLong())
                    leret = kawasan.contains(e.x, e.y)
                }
                seretX = e.x
                seretY = e.y
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(e.x - sentuhX) > tolak || abs(e.y - sentuhY) > tolak) {
                    if (!bergerak) {
                        bergerak = true
                        removeCallbacks(tahanKosong)
                        if (!ubah && ditekan != null) {
                            removeCallbacks(tahanKerja)
                            ditekan = null
                        }
                    }
                }
                if (seret >= 0 || saiz >= 0) {
                    seretX = e.x
                    seretY = e.y
                    if (saiz >= 0) ubahSaiz(e.x, e.y)
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(tahanKerja)
                removeCallbacks(tahanKosong)
                val z = ditekan
                ditekan = null
                if (saiz >= 0) {
                    saiz = -1
                    simpanSusunan()
                } else if (seret >= 0) {
                    val dari = seret
                    seret = -1
                    if (bergerak) letak(dari, e.x, e.y)
                    else if (!panjang) act.pilihWidget(dari)
                } else if (z != null && !panjang && !bergerak) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    z.tindak()
                } else if (leret && bergerak && !panjang) {
                    val dx = e.x - sentuhX
                    val dy = e.y - sentuhY
                    if (abs(dx) > 60f * ss && abs(dx) > abs(dy) * 1.3f) tukarHal(if (dx < 0) 1 else -1)
                }
                leret = false
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(tahanKerja)
                removeCallbacks(tahanKosong)
                ditekan = null
                seret = -1
                if (saiz >= 0) {
                    saiz = -1
                    simpanSusunan()
                }
                leret = false
                invalidate()
            }
        }
        return true
    }

    // ----- Susunan widget -----
    private fun simpanSusunan() {
        tetapan.susunan = item
    }

    private fun tukarHal(d: Int) {
        // dalam mod susun boleh pergi ke satu halaman kosong baru
        val maks = if (ubah) bilHal else bilHal - 1
        val n = (hal + d).coerceIn(0, maks)
        if (n == hal) return
        hal = n
        geser = d * kawasan.width() * 0.5f
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        invalidate()
    }

    // buang halaman kosong (dipanggil bila keluar mod susun)
    private fun padatHalaman() {
        val ada = item.map { it.hal }.distinct().sorted()
        val peta = ada.withIndex().associate { (i, h) -> h to i }
        item.forEach { it.hal = peta[it.hal] ?: 0 }
        hal = (peta[hal] ?: hal).coerceIn(0, bilHal - 1)
        simpanSusunan()
    }

    private fun bebas(c: ItemWidget, abai: ItemWidget?) = c.muat() && item.none { it !== abai && it.bertindih(c) }

    private fun letak(dari: Int, x: Float, y: Float) {
        val a = item.getOrNull(dari) ?: return
        val ke = petakDi(x, y)
        if (ke >= 0 && ke != dari) {
            // jatuh atas widget lain: tukar tempat dan saiz jika kedua-duanya muat
            val b = item[ke]
            if (b.w >= ItemWidget.minW(a.jenis) && b.h >= ItemWidget.minH(a.jenis) &&
                a.w >= ItemWidget.minW(b.jenis) && a.h >= ItemWidget.minH(b.jenis)
            ) {
                val t = a.salin()
                a.x = b.x; a.y = b.y; a.w = b.w; a.h = b.h
                b.x = t.x; b.y = t.y; b.w = t.w; b.h = t.h
                simpanSusunan()
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                return
            }
        }
        val k = kotak.getOrNull(dari) ?: return
        val nx = Math.round((k.left + x - sentuhX - kawasan.left) / cw).coerceIn(0, ItemWidget.LAJUR - a.w)
        val ny = Math.round((k.top + y - sentuhY - kawasan.top) / ch).coerceIn(0, ItemWidget.BARIS - a.h)
        val c = a.salin().also { it.x = nx; it.y = ny }
        if (bebas(c, a)) {
            a.x = nx
            a.y = ny
            simpanSusunan()
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    private fun ubahSaiz(x: Float, y: Float) {
        val a = item.getOrNull(saiz) ?: return
        val kiri = kawasan.left + a.x * cw
        val atas = kawasan.top + a.y * ch
        val nw = Math.round((x - kiri + jarak) / cw).coerceIn(ItemWidget.minW(a.jenis), ItemWidget.LAJUR - a.x)
        val nh = Math.round((y - atas + jarak) / ch).coerceIn(ItemWidget.minH(a.jenis), ItemWidget.BARIS - a.y)
        if (nw == a.w && nh == a.h) return
        for ((w, h) in listOf(nw to nh, nw to a.h, a.w to nh)) {
            val c = a.salin().also { it.w = w; it.h = h }
            if (bebas(c, a)) {
                if (w != a.w || h != a.h) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                a.w = w
                a.h = h
                return
            }
        }
    }

    // cari tempat kosong untuk widget baru: halaman semasa dulu, kemudian halaman lain, kemudian halaman baru
    fun tambahWidget(j: JenisWidget) {
        val saizCuba = listOf(
            ItemWidget.asalW(j) to ItemWidget.asalH(j),
            ItemWidget.minW(j) to ItemWidget.asalH(j),
            ItemWidget.asalW(j) to ItemWidget.minH(j),
            ItemWidget.minW(j) to ItemWidget.minH(j)
        ).distinct()
        val halCuba = listOf(hal) + (0 until bilHal).filter { it != hal } + bilHal
        for (h in halCuba) for ((w, t) in saizCuba) {
            for (y in 0..ItemWidget.BARIS - t) for (x in 0..ItemWidget.LAJUR - w) {
                val c = ItemWidget(j, h, x, y, w, t)
                if (bebas(c, null)) {
                    item.add(c)
                    if (h != hal) {
                        geser = (if (h > hal) 1 else -1) * kawasan.width() * 0.5f
                        hal = h
                    }
                    ubah = true
                    simpanSusunan()
                    invalidate()
                    return
                }
            }
        }
    }

    private fun buangWidget(i: Int) {
        if (i !in item.indices) return
        item.removeAt(i)
        simpanSusunan()
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        invalidate()
    }

    fun tetapkanPetak(i: Int, j: JenisWidget) {
        val a = item.getOrNull(i) ?: return
        a.jenis = j
        // besarkan jika terlalu kecil untuk jenis baru (jika ada ruang)
        val w = max(a.w, ItemWidget.minW(j))
        val h = max(a.h, ItemWidget.minH(j))
        if (w != a.w || h != a.h) {
            val c = a.salin().also { it.w = w; it.h = h; it.x = min(it.x, ItemWidget.LAJUR - w); it.y = min(it.y, ItemWidget.BARIS - h) }
            if (bebas(c, a)) { a.x = c.x; a.y = c.y; a.w = w; a.h = h }
        }
        simpanSusunan()
        invalidate()
    }

    private fun susunKotak() {
        while (kotak.size < item.size) kotak.add(RectF())
        for (i in item.indices) {
            val a = item[i]
            kotak[i].set(
                kawasan.left + a.x * cw, kawasan.top + a.y * ch,
                kawasan.left + (a.x + a.w) * cw - jarak, kawasan.top + (a.y + a.h) * ch - jarak
            )
        }
    }

    // pemegang ubah saiz (bucu kanan bawah) dalam mod susun
    private fun pemegangDi(x: Float, y: Float): Int {
        val rj = 28f * ss
        for (i in item.indices.reversed()) {
            if (item[i].hal != hal) continue
            val k = kotak.getOrNull(i) ?: continue
            val dx = x - (k.right - 4f * ss)
            val dy = y - (k.bottom - 4f * ss)
            if (dx * dx + dy * dy < rj * rj) return i
        }
        return -1
    }

    private val zonUbah = ArrayList<Zon>()

    // =====================================================================
    //  Alat bantu lukisan
    // =====================================================================

    private fun rgb(hex: Int, a: Float = 1f): Int = Palet.alpha(hex, a)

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
            cx, cy, max(1f, r),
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

    // saiz teks terbesar (<= maks) yang muat dalam lebar
    private fun muat(s: String, lebar: Float, maks: Float, tf: Typeface): Float {
        val w = lebarTeks(s, maks, tf)
        return if (w <= lebar || w <= 0f) maks else maks * lebar / w
    }

    private fun dua(n: Int): String = if (n < 10) "0$n" else n.toString()

    private fun panel(c: Canvas, k: RectF) {
        c.drawRoundRect(k, jejari, jejari, isiG(lin(k.left, k.top, k.left + k.width() * 0.3f, k.bottom, 0f to p.panel1, 1f to p.panel2)))
        c.drawRoundRect(k, jejari, jejari, gar(p.garisPanel, 1.2f * ss))
    }

    private fun label(c: Canvas, k: RectF, teks: String, warna: Int = p.teks2) {
        val x = k.left + 16f * ss
        val y = k.top + 18f * ss
        c.drawCircle(x + 4f * ss, y, 4f * ss, isi(rgb(p.aksen)))
        tulis(c, potong(teks, k.width() - 40f * ss, 13f * ss, tfSedang), x + 14f * ss, y, 13f * ss, warna)
    }

    private fun sorot(c: Canvas, k: RectF, r: Float) {
        val z = ditekan ?: return
        if (z.k.left == k.left && z.k.top == k.top && z.k.right == k.right && z.k.bottom == k.bottom) {
            c.drawRoundRect(k, r, r, isi(p.sorot))
        }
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

        val pd = 14f * ss
        val g = 12f * ss
        val sbw = max(64f * ss, ww * 0.075f)
        sisi.set(ww - pd - sbw, pd, ww - pd, hh - pd)

        kawasan.set(pd, pd, sisi.left - g, hh - pd)
        jarak = g
        cw = (kawasan.width() + g) / ItemWidget.LAJUR
        ch = (kawasan.height() + g) / ItemWidget.BARIS

        // bar sisi: jam, butang tetapan, 5 app, semua app
        val bs = min(sisi.width() * 0.5f, 40f * ss)
        val bty = sisi.top + sisi.height() * 0.15f
        butTetapan.set(sisi.centerX() - bs / 2f, bty - bs / 2f, sisi.centerX() + bs / 2f, bty + bs / 2f)
        val atas = sisi.top + sisi.height() * 0.22f
        val bawah = sisi.bottom - 8f * ss
        val langkah = (bawah - atas) / 6f
        val isz = min(sisi.width() * 0.66f, langkah * 0.8f)
        for (i in 0 until 6) {
            val cy = atas + langkah * (i + 0.5f)
            slot[i].set(sisi.centerX() - isz / 2f, cy - isz / 2f, sisi.centerX() + isz / 2f, cy + isz / 2f)
        }
        sedia = true
        pilihSesi(runCatching { pengurus.getActiveSessions(komponen) }.getOrNull())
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
        val hari = if (Bahasa.en) HARI_EN else HARI_MS
        val bulan = if (Bahasa.en) BULAN_EN else BULAN_MS
        tarikhTeks = hari[kal.get(Calendar.DAY_OF_WEEK) - 1] + ", " +
            kal.get(Calendar.DAY_OF_MONTH) + " " + bulan[kal.get(Calendar.MONTH)]
    }

    private val lebihHad: Boolean get() = hadAktif && laju > had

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
        bunyiAmaran(kini)

        sentuhan.clear()
        zonUbah.clear()
        lukisLatar(c)

        if (!ubah && hal >= bilHal) hal = bilHal - 1
        geser *= 1f - min(1f, dt * 12f)
        if (abs(geser) < 1f) geser = 0f
        susunKotak()
        var adaVideo = false
        c.save()
        if (geser != 0f) {
            c.clipRect(0f, 0f, sisi.left - jarak * 0.5f, hh)
            c.translate(geser, 0f)
        }
        val adaWidget = item.any { it.hal == hal }
        for (i in item.indices) {
            if (item[i].hal != hal) continue
            if (i == seret && bergerak) {
                // tempat kosong bila widget sedang diseret
                c.drawRoundRect(kotak[i], jejari, jejari, gar(rgb(p.aksen, 0.6f), 2f * ss).also {
                    it.pathEffect = DashPathEffect(floatArrayOf(10f * ss, 8f * ss), 0f)
                })
                continue
            }
            if (lukisWidget(c, i, kotak[i], geser == 0f)) adaVideo = true
        }
        if (!adaWidget) {
            val t = if (ubah) tr("Halaman kosong · Tekan \"+ Tambah\" untuk letak widget", "Empty page · Tap \"+ Add\" to place a widget")
            else tr("Tekan lama untuk tambah widget", "Long-press to add widgets")
            tulis(c, t, kawasan.centerX(), kawasan.centerY(), 16f * ss, p.teks2, tfSedang, Paint.Align.CENTER)
        }
        c.restore()
        lukisTitikHal(c)
        lukisSisi(c)
        if (ubah) lukisModUbah(c)
        if (seret >= 0 && bergerak) {
            val k = kotak[seret]
            c.save()
            c.translate(seretX - sentuhX, seretY - sentuhY)
            c.scale(1.04f, 1.04f, k.centerX(), k.centerY())
            c.drawRoundRect(k.left + 6f * ss, k.top + 10f * ss, k.right + 6f * ss, k.bottom + 10f * ss, jejari, jejari, isi(rgb(0x000000, 0.3f)))
            lukisWidget(c, seret, k, false)
            c.restore()
        }

        // tunjuk / sorok video YouTube
        val bolehVideo = adaVideo && !ubah && seret < 0 && geser == 0f && lajuTampil < 8f
        if (bolehVideo != videoDitunjuk || (bolehVideo && kotakVideo != act.kotakVideoSemasa)) {
            videoDitunjuk = bolehVideo
            act.aturVideo(if (bolehVideo) RectF(kotakVideo) else null)
        }

        val flip = !jamAnalog && (kini - flipJam < FLIP_MS || kini - flipMin < FLIP_MS)
        val gerak = abs(lajuTampil - laju) > 0.3f || abs((arah - arahTampil + 540f) % 360f - 180f) > 0.5f
        val tunda = when {
            geser != 0f -> 16L
            flip || gerak || lebihHad -> 33L
            main(muzik) && adaDiHal(JenisWidget.MUZIK) -> 120L
            else -> 1000L - System.currentTimeMillis() % 1000L
        }
        removeCallbacks(tik)
        postDelayed(tik, tunda)
    }

    private fun bunyiAmaran(kini: Long) {
        if (!lebihHad || !bunyi) return
        if (kini - masaBunyi < 3500L) return
        masaBunyi = kini
        runCatching {
            if (nada == null) nada = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
            nada?.startTone(ToneGenerator.TONE_PROP_BEEP2, 350)
        }
    }

    private fun lukisLatar(c: Canvas) {
        val wp = wallpaper
        if (wp != null && !wp.isRecycled) {
            val nk = ww / hh
            val nb = wp.width.toFloat() / wp.height
            if (nb > nk) {
                val lw = (wp.height * nk).toInt()
                val x0 = (wp.width - lw) / 2
                sumber.set(x0, 0, x0 + lw, wp.height)
            } else {
                val lh = (wp.width / nk).toInt()
                val y0 = (wp.height - lh) / 2
                sumber.set(0, y0, wp.width, y0 + lh)
            }
            kot.set(0f, 0f, ww, hh)
            c.drawBitmap(wp, sumber, kot, gp)
            c.drawRect(kot, isi(if (p.gelap) rgb(0x000000, 0.35f) else rgb(0xFFFFFF, 0.25f)))
        } else {
            c.drawRect(0f, 0f, ww, hh, isiG(rad(ww * 0.45f, -hh * 0.1f, ww * 0.95f, 0f to p.latar1, 0.55f to p.latar2, 1f to p.latar3)))
            c.drawRect(0f, 0f, ww, hh, isiG(rad(ww * 0.95f, hh * 1.05f, ww * 0.45f, 0f to rgb(p.aksen, if (p.gelap) 0.25f else 0.12f), 1f to rgb(p.aksen, 0f))))
        }
    }

    // pulangkan true jika widget ini ialah video YouTube yang sedang dibuka
    private fun lukisWidget(c: Canvas, i: Int, k: RectF, aktif: Boolean): Boolean {
        val jenis = item.getOrNull(i)?.jenis ?: JenisWidget.JAM
        panel(c, k)
        var vid = false
        if (aktif) tambahZon(k, { ketikWidget(jenis) }, null, i)
        when (jenis) {
            JenisWidget.KERETA -> lukisKereta(c, k, aktif)
            JenisWidget.JAM -> if (jamAnalog) lukisJamAnalog(c, k) else lukisJam(c, k)
            JenisWidget.SOLAT -> lukisSolat(c, k)
            JenisWidget.PETA -> lukisPeta(c, k, aktif)
            JenisWidget.MUZIK -> vid = lukisMuzik(c, k, aktif)
            JenisWidget.RADIO -> lukisRadio(c, k, aktif)
            JenisWidget.SERVIS -> lukisServis(c, k)
            JenisWidget.SISTEM -> lukisSistem(c, k)
            JenisWidget.METER -> lukisMeterWidget(c, k, aktif)
        }
        if (aktif) sorot(c, k, jejari)
        return vid
    }

    private fun ketikWidget(j: JenisWidget) {
        when (j) {
            JenisWidget.KERETA -> act.bukaTetapan("kereta")
            JenisWidget.JAM -> runCatching { act.startActivity(Intent("android.intent.action.SHOW_ALARMS")) }
            JenisWidget.SOLAT -> act.pilihZon()
            JenisWidget.PETA -> act.bukaPeta()
            JenisWidget.MUZIK -> when {
                !adaAkses() -> act.mintaAksesMuzik()
                !buka(muzik?.packageName) -> act.ketikSlot(2, false)
            }
            JenisWidget.RADIO -> when {
                appRadio.isEmpty() -> act.pilihAppRadio()
                !buka(appRadio) -> act.pilihAppRadio()
            }
            JenisWidget.SERVIS -> act.bukaTetapan("servis")
            JenisWidget.METER -> act.ubahHad()
            JenisWidget.SISTEM -> runCatching {
                act.startActivity(Intent(if (tiadaBateri) Settings.ACTION_SETTINGS else Intent.ACTION_POWER_USAGE_SUMMARY))
            }
        }
    }

    // ----- Mod susun widget -----
    private fun lukisModUbah(c: Canvas) {
        // titik grid sebagai panduan
        val tp = isi(rgb(p.teks, 0.18f))
        for (gy in 0..ItemWidget.BARIS) for (gx in 0..ItemWidget.LAJUR) {
            c.drawCircle(kawasan.left + gx * cw - jarak / 2f, kawasan.top + gy * ch - jarak / 2f, 1.6f * ss, tp)
        }
        for (i in item.indices) {
            if (item[i].hal != hal) continue
            if (i == seret && bergerak) continue
            val k = kotak[i]
            val sasar = seret >= 0 && bergerak && k.contains(seretX, seretY) && i != seret
            val aktifSaiz = i == saiz
            c.drawRoundRect(k, jejari, jejari, gar(rgb(p.aksen, if (sasar || aktifSaiz) 1f else 0.7f), (if (sasar || aktifSaiz) 3f else 1.8f) * ss).also {
                if (!sasar && !aktifSaiz) it.pathEffect = DashPathEffect(floatArrayOf(10f * ss, 8f * ss), 0f)
            })
            if (sasar) c.drawRoundRect(k, jejari, jejari, isi(rgb(p.aksen, 0.15f)))
            // butang buang (kanan atas)
            val br = 13f * ss
            val bx = k.right - 4f * ss
            val by = k.top + 4f * ss
            c.drawCircle(bx, by, br, isi(rgb(0xE11D2A)))
            c.drawCircle(bx, by, br, gar(rgb(0xFFFFFF, 0.9f), 1.5f * ss))
            val xs = br * 0.38f
            val gp2 = gar(rgb(0xFFFFFF), 2.2f * ss)
            c.drawLine(bx - xs, by - xs, bx + xs, by + xs, gp2)
            c.drawLine(bx - xs, by + xs, bx + xs, by - xs, gp2)
            kot.set(bx - br * 1.6f, by - br * 1.6f, bx + br * 1.6f, by + br * 1.6f)
            val zb = Zon(RectF(kot), { buangWidget(i) })
            sentuhan.add(zb)
            zonUbah.add(zb)
            // pemegang ubah saiz (kanan bawah)
            val hx = k.right - 4f * ss
            val hy = k.bottom - 4f * ss
            val hr = 14f * ss
            c.drawCircle(hx, hy, hr, isi(rgb(p.aksen)))
            c.drawCircle(hx, hy, hr, gar(rgb(0xFFFFFF, 0.9f), 1.5f * ss))
            val gs = gar(rgb(0xFFFFFF), 2f * ss)
            val a = hr * 0.42f
            c.drawLine(hx - a, hy + a, hx + a, hy - a, gs)
            c.drawLine(hx + a, hy - a, hx + a - a * 0.9f, hy - a, gs)
            c.drawLine(hx + a, hy - a, hx + a, hy - a + a * 0.9f, gs)
            c.drawLine(hx - a, hy + a, hx - a + a * 0.9f, hy + a, gs)
            c.drawLine(hx - a, hy + a, hx - a, hy + a - a * 0.9f, gs)
            if (aktifSaiz) {
                val t = "${item[i].w} × ${item[i].h}"
                tulis(c, t, k.centerX(), k.centerY(), 22f * ss, p.teks, tfTebal, Paint.Align.CENTER)
            }
        }
        // jalur arahan + butang Tambah + Siap
        val teks = tr("Seret pindah · Tarik bucu bawah untuk ubah saiz · Tekan tukar · Leret halaman", "Drag to move · Pull bottom corner to resize · Tap to change · Swipe pages")
        val sz = 12f * ss
        val h = 40f * ss
        val tw = lebarTeks(tr("+ Tambah", "+ Add"), 14f * ss, tfTebal) + 36f * ss
        val sw = lebarTeks(tr("Siap", "Done"), 14f * ss, tfTebal) + 36f * ss
        val ruang = kawasan.width() - tw - sw - 20f * ss
        var bw = lebarTeks(teks, sz, tfSedang) + 36f * ss
        val tampil = if (bw > ruang) "" else teks
        if (tampil.isEmpty()) bw = 0f
        val jumlah = bw + (if (bw > 0f) 10f * ss else 0f) + tw + 10f * ss + sw
        var x = kawasan.centerX() - jumlah / 2f
        val y = hh - 14f * ss - h - 8f * ss
        if (bw > 0f) {
            kot.set(x, y, x + bw, y + h)
            c.drawRoundRect(kot, h / 2f, h / 2f, isi(rgb(0x000000, 0.78f)))
            tulis(c, tampil, kot.centerX(), kot.centerY(), sz, rgb(0xFFFFFF), jajar = Paint.Align.CENTER)
            x += bw + 10f * ss
        }
        kot.set(x, y, x + tw, y + h)
        c.drawRoundRect(kot, h / 2f, h / 2f, isi(rgb(0x000000, 0.78f)))
        c.drawRoundRect(kot, h / 2f, h / 2f, gar(rgb(p.aksen), 2f * ss))
        tulis(c, tr("+ Tambah", "+ Add"), kot.centerX(), kot.centerY(), 14f * ss, rgb(0xFFFFFF), tfTebal, Paint.Align.CENTER)
        val zt = Zon(RectF(kot), { act.pilihWidgetBaru() })
        sentuhan.add(zt)
        zonUbah.add(zt)
        x += tw + 10f * ss
        kot.set(x, y, x + sw, y + h)
        c.drawRoundRect(kot, h / 2f, h / 2f, isi(rgb(p.aksen)))
        tulis(c, tr("Siap", "Done"), kot.centerX(), kot.centerY(), 14f * ss, rgb(0xFFFFFF), tfTebal, Paint.Align.CENTER)
        val z = Zon(RectF(kot), { ubah = false; padatHalaman(); invalidate() })
        sentuhan.add(z)
        zonUbah.add(z)
    }

    // titik halaman di bawah grid
    private fun lukisTitikHal(c: Canvas) {
        val n = if (ubah) max(bilHal, hal + 1) else bilHal
        if (n <= 1) return
        val r = 3.5f * ss
        val gap = 14f * ss
        val y = hh - 6f * ss
        var x = kawasan.centerX() - (n - 1) * gap / 2f
        for (i in 0 until n) {
            c.drawCircle(x, y, if (i == hal) r * 1.3f else r, isi(if (i == hal) rgb(p.aksen) else rgb(p.teks, 0.35f)))
            x += gap
        }
    }

    // ----- Kereta -----
    // Jadikan logo satu warna: buang latar (lutsinar / putih / gelap) dan potong ruang kosong.
    // Hasilnya bitmap ALPHA_8 yang dilukis dengan warna cat.
    private fun topengLogo(b: Bitmap): Bitmap {
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        val lutsinar = px.count { (it ushr 24) < 200 } > px.size / 20
        // kecerahan purata di tepi gambar = warna latar
        var jum = 0f
        var n = 0
        for (x in 0 until w) for (y in intArrayOf(0, h - 1)) { jum += terang(px[y * w + x]); n++ }
        for (y in 0 until h) for (x in intArrayOf(0, w - 1)) { jum += terang(px[y * w + x]); n++ }
        val latarCerah = jum / n > 0.5f
        val a = ByteArray(w * h)
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (i in px.indices) {
            val pp = px[i]
            val al = (pp ushr 24) / 255f
            val l = terang(pp)
            var v = if (lutsinar) al else if (latarCerah) (1f - l) else l
            // tegaskan tepi supaya tak kabur
            v = ((v - 0.12f) / 0.6f).coerceIn(0f, 1f)
            if (lutsinar) v = min(v, al)
            val nilai = (v * 255f).toInt()
            a[i] = nilai.toByte()
            if (nilai > 40) {
                val x = i % w; val y = i / w
                if (x < x0) x0 = x; if (x > x1) x1 = x
                if (y < y0) y0 = y; if (y > y1) y1 = y
            }
        }
        if (x1 < x0 || y1 < y0) return b
        val m = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        m.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(a))
        return Bitmap.createBitmap(m, x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }

    private fun terang(c: Int): Float =
        (0.299f * ((c shr 16) and 255) + 0.587f * ((c shr 8) and 255) + 0.114f * (c and 255)) / 255f

    private fun lukisKereta(c: Canvas, k: RectF, aktif: Boolean) {
        label(c, k, JenisWidget.KERETA.nama)
        val pd = 16f * ss
        val w = k.width() - 2f * pd
        val kh = k.height()
        // logo kereta di kanan atas
        var ruangLogo = 0f
        val lg = logo
        if (lg != null && !lg.isRecycled) {
            val lh = min(kh * 0.24f, 58f * ss)
            var lw = lh * lg.width / lg.height
            var lhh = lh
            val maksW = k.width() * 0.38f
            if (lw > maksW) { lhh = lh * maksW / lw; lw = maksW }
            kot.set(k.right - pd - lw, k.top + 14f * ss + (lh - lhh) / 2f, k.right - pd, k.top + 14f * ss + (lh - lhh) / 2f + lhh)
            val cat = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            if (lg.config == Bitmap.Config.ALPHA_8) cat.color = p.teks
            sumber.set(0, 0, lg.width, lg.height)
            c.drawBitmap(lg, sumber, kot, cat)
            ruangLogo = lw + 10f * ss
        }
        val nama = namaKereta.ifEmpty { tr("Kereta saya", "My car") }
        val sn = muat(nama, w - ruangLogo, min(kh * 0.13f, 30f * ss), tfTebal)
        var y = k.top + 34f * ss + sn * 0.6f
        tulis(c, nama, k.left + pd, y, sn, p.teks, tfTebal)
        y += sn * 0.65f + 10f * ss
        val mt = model.ifEmpty { tr("Tekan untuk isi maklumat kereta", "Tap to add car details") }
        tulis(c, potong(mt, w - ruangLogo, 12f * ss, tfSedang), k.left + pd, y, 12f * ss, p.teks2)
        y += 14f * ss

        // plat kenderaan (hitam, tulisan putih)
        if (plat.isNotEmpty()) {
            val pt = plat.uppercase(Locale.US)
            val ps = muat(pt, w - 20f * ss, min(kh * 0.1f, 20f * ss), tfTebal)
            val pw = lebarTeks(pt, ps, tfTebal) + 20f * ss
            val ph = ps * 1.7f
            kot.set(k.left + pd, y, k.left + pd + pw, y + ph)
            c.drawRoundRect(kot, 5f * ss, 5f * ss, isi(rgb(0x0B0B0D)))
            c.drawRoundRect(kot, 5f * ss, 5f * ss, gar(rgb(0xFFFFFF, 0.85f), 1.5f * ss))
            tulis(c, pt, kot.centerX(), kot.centerY(), ps, rgb(0xFFFFFF), tfTebal, Paint.Align.CENTER)
            y += ph + 8f * ss
        }

        // amaran servis yang paling hampir
        val kini = System.currentTimeMillis()
        val odo = odoKm
        val paling = servis.filter { it.ditetapkan }.maxByOrNull { it.guna(odo, kini) }
        val pillH = min(kh * 0.15f, 30f * ss)
        val pillY = k.bottom - pd - pillH
        val ay = (y + pillY) / 2f
        if (ay - y > 6f * ss) {
            if (paling != null && paling.guna(odo, kini) >= 0.85f) {
                val lewat = paling.guna(odo, kini) >= 1f
                val wn = if (lewat) MERAH else KUNING
                c.drawCircle(k.left + pd + 4f * ss, ay, 4f * ss, isi(rgb(wn)))
                tulis(c, potong(paling.nama + ": " + paling.teksBaki(odo, kini), w - 14f * ss, 11f * ss, tfSedang), k.left + pd + 14f * ss, ay, 11f * ss, rgb(wn))
            } else {
                c.drawCircle(k.left + pd + 4f * ss, ay, 4f * ss, isi(rgb(HIJAU)))
                tulis(c, potong(tr("Servis OK", "Service OK") + " · " + "%,d km".format(Locale.US, odo), w - 14f * ss, 11f * ss, tfSedang), k.left + pd + 14f * ss, ay, 11f * ss, p.teks2)
            }
        }

        // butang mod pemanduan
        val g = 6f * ss
        val pw = (w - 2f * g) / 3f
        for (m in 0 until 3) {
            val x = k.left + pd + m * (pw + g)
            kot.set(x, pillY, x + pw, pillY + pillH)
            val wm = Tetapan.WARNA_MOD[m]
            if (m == mod) {
                c.drawRoundRect(kot, pillH / 2f, pillH / 2f, isi(rgb(wm)))
            } else {
                c.drawRoundRect(kot, pillH / 2f, pillH / 2f, isi(p.trek))
            }
            val nm = Tetapan.NAMA_MOD[m]
            val sz = muat(nm, pw - 8f * ss, 11f * ss, tfTebal)
            tulis(c, nm, kot.centerX(), kot.centerY(), sz, if (m == mod) rgb(0xFFFFFF) else p.teks2, tfTebal, Paint.Align.CENTER)
            if (aktif) {
                tambahZon(kot, { tukarMod(m) })
                sorot(c, kot, pillH / 2f)
            }
        }
    }

    // ----- Jam flip -----
    private fun kad(c: Canvas, k: RectF, teks: String, warna: Int, atasSahaja: Boolean?, sy: Float) {
        val mid = k.centerY()
        c.save()
        when (atasSahaja) {
            true -> c.clipRect(k.left - 2f, k.top - 2f, k.right + 2f, mid)
            false -> c.clipRect(k.left - 2f, mid, k.right + 2f, k.bottom + 2f)
            null -> {}
        }
        if (sy != 1f) c.scale(1f, sy, k.centerX(), mid)
        val r = k.width() * 0.12f
        c.drawRoundRect(k, r, r, isiG(lin(0f, k.top, 0f, k.bottom, 0f to p.kad1, 0.5f to p.kad2, 1f to p.kad3)))
        c.drawRoundRect(k, r, r, gar(p.garisPanel, 1.2f * ss))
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
        c.drawLine(k.left, k.centerY(), k.right, k.centerY(), gar(p.bayang, 2f * ss, false))
    }

    private fun lukisJam(c: Canvas, k: RectF) {
        label(c, k, JenisWidget.JAM.nama)
        val kini = SystemClock.uptimeMillis()
        val kh = k.height()
        // ruang: label di atas, tarikh di bawah, digit di tengah
        val sz = muat(tarikhTeks, k.width() - 32f * ss, min(kh * 0.1f, 24f * ss), tfSedang)
        val atas = k.top + 30f * ss
        val bawah = k.bottom - sz * 1.6f - 10f * ss
        val ch = max(10f, min(min(kh * 0.5f, bawah - atas), k.width() * 0.3f))
        val cw = ch * 0.92f
        val g = ch * 0.08f
        val apw = lebarTeks("AM", ch * 0.2f, tfSedang)
        val jumlah = cw * 2f + g + g * 2f + apw
        var x = k.centerX() - jumlah / 2f
        val y = atas + (bawah - atas - ch) / 2f
        flip(c, RectF(x, y, x + cw, y + ch), jamTeks, jamLama, flipJam, kini, p.teks)
        x += cw + g
        flip(c, RectF(x, y, x + cw, y + ch), minTeks, minLama, flipMin, kini, rgb(p.aksen))
        x += cw + g * 2f
        tulis(c, ampm, x, y + ch * 0.55f, ch * 0.2f, p.teks2)
        tulis(c, tarikhTeks, k.centerX(), k.bottom - sz * 0.8f - 8f * ss, sz, p.teks, tfSedang, Paint.Align.CENTER)
    }

    // ----- Jam analog -----
    private fun lukisJamAnalog(c: Canvas, k: RectF) {
        label(c, k, JenisWidget.JAM.nama)
        val lebar = k.width() > k.height() * 1.3f
        val r = if (lebar) min(k.height() * 0.4f, k.width() * 0.26f) else min(k.width(), k.height() * 0.8f) * 0.36f
        val cx = if (lebar) k.left + k.width() * 0.32f else k.centerX()
        val cy = if (lebar) k.centerY() + 6f * ss else k.top + k.height() * 0.46f
        c.drawCircle(cx, cy, r, isiG(rad(cx, cy - r * 0.3f, r * 1.3f, 0f to p.kad1, 1f to p.kad3)))
        c.drawCircle(cx, cy, r, gar(p.garisPanel, 1.5f * ss))
        for (i in 0 until 60) {
            val a = Math.toRadians(i * 6.0).toFloat()
            val besar = i % 5 == 0
            val r0 = r * (if (besar) 0.84f else 0.9f)
            val r1 = r * 0.95f
            c.drawLine(cx + sin(a) * r0, cy - cos(a) * r0, cx + sin(a) * r1, cy - cos(a) * r1,
                gar(if (besar) p.teks2 else p.teks3, (if (besar) 2.2f else 1f) * ss))
        }
        for ((n, i) in listOf("12" to 0, "3" to 3, "6" to 6, "9" to 9)) {
            val a = Math.toRadians(i * 30.0).toFloat()
            tulis(c, n, cx + sin(a) * r * 0.68f, cy - cos(a) * r * 0.68f, r * 0.16f, p.teks2, tfTebal, Paint.Align.CENTER)
        }
        val ms = System.currentTimeMillis()
        kal.timeInMillis = ms
        val jam = kal.get(Calendar.HOUR) + kal.get(Calendar.MINUTE) / 60f
        val minit = kal.get(Calendar.MINUTE) + kal.get(Calendar.SECOND) / 60f
        val saat = kal.get(Calendar.SECOND).toFloat()
        fun jarum(sudut: Float, panjangR: Float, tebal: Float, warna: Int, ekor: Float = 0.12f) {
            val a = Math.toRadians(sudut.toDouble()).toFloat()
            c.drawLine(cx - sin(a) * r * ekor, cy + cos(a) * r * ekor, cx + sin(a) * r * panjangR, cy - cos(a) * r * panjangR, gar(warna, tebal))
        }
        jarum(jam * 30f, 0.5f, 6f * ss, p.teks)
        jarum(minit * 6f, 0.74f, 4f * ss, p.teks)
        jarum(saat * 6f, 0.82f, 1.8f * ss, rgb(p.aksen), 0.2f)
        c.drawCircle(cx, cy, 5f * ss, isi(rgb(p.aksen)))
        c.drawCircle(cx, cy, 2f * ss, isi(p.kad1))

        if (lebar) {
            val tx = k.left + k.width() * 0.62f
            val tw = k.right - 16f * ss - tx
            val dj = "$jamKecil $ampm"
            tulis(c, dj, tx, k.centerY() - 14f * ss, muat(dj, tw, 34f * ss, tfTebal), p.teks, tfTebal)
            tulis(c, potong(tarikhTeks, tw, 14f * ss, tfSedang), tx, k.centerY() + 20f * ss, 14f * ss, p.teks2)
        } else {
            val sz = muat(tarikhTeks, k.width() - 24f * ss, 13f * ss, tfSedang)
            tulis(c, tarikhTeks, k.centerX(), k.bottom - 18f * ss, sz, p.teks2, tfSedang, Paint.Align.CENTER)
        }
    }

    // ----- Waktu solat (minimalis) -----
    private fun lukisSolat(c: Canvas, k: RectF) {
        label(c, k, JenisWidget.SOLAT.nama)
        val nama = if (Bahasa.en) SOLAT_EN else SOLAT_MS
        val pd = 16f * ss
        tulis(
            c, zon ?: tr("Pilih zon ›", "Choose zone ›"), k.right - pd, k.top + 18f * ss, 11f * ss,
            if (zon != null) p.teks3 else rgb(p.aksen), jajar = Paint.Align.RIGHT
        )
        val kh = k.height()
        val i = seterusnya
        // waktu seterusnya, besar
        val yA = k.top + kh * 0.3f
        if (i >= 0) {
            tulis(c, tr("Seterusnya · ", "Next · ") + nama[i], k.left + pd, yA, 12f * ss, p.teks2)
            val sz = min(kh * 0.22f, 52f * ss)
            tulis(c, solat.getOrElse(i) { "--:--" }, k.left + pd - 2f * ss, yA + sz * 0.78f, sz, p.teks, tfTebal)
            val m = when {
                minit < 0 -> tr("esok", "tomorrow")
                minit < 60 -> tr("dalam $minit min", "in $minit min")
                else -> tr("dalam ${minit / 60}j ${minit % 60}m", "in ${minit / 60}h ${minit % 60}m")
            }
            tulis(c, m, k.left + pd, yA + sz * 1.48f, 12f * ss, rgb(p.aksen), tfTebal)
        } else {
            tulis(c, if (zon == null) tr("Tekan untuk pilih zon", "Tap to choose zone") else tr("Memuat…", "Loading…"),
                k.left + pd, yA + 20f * ss, 14f * ss, p.teks2)
        }
        // baris kecil 6 waktu
        val by = k.bottom - pd - 14f * ss
        val cw = (k.width() - 2f * pd) / 6f
        c.drawLine(k.left + pd, by - 24f * ss, k.right - pd, by - 24f * ss, gar(p.trek, 1f * ss))
        for (j in 0 until 6) {
            val x = k.left + pd + cw * (j + 0.5f)
            val hi = j == i
            val sn = muat(nama[j], cw - 4f * ss, 10f * ss, tfSedang)
            tulis(c, nama[j], x, by - 9f * ss, sn, if (hi) rgb(p.aksen) else p.teks3, tfSedang, Paint.Align.CENTER)
            val st = muat("00:00", cw - 4f * ss, 12f * ss, tfTebal)
            tulis(c, solat.getOrElse(j) { "--:--" }, x, by + 7f * ss, st, if (hi) p.teks else p.teks2, tfTebal, Paint.Align.CENTER)
            if (hi) c.drawCircle(x, by - 24f * ss, 3f * ss, isi(rgb(p.aksen)))
        }
    }

    // ----- Peta + meter laju bertindih -----
    private fun lukisPeta(c: Canvas, k: RectF, aktif: Boolean) {
        c.save()
        lt.rewind()
        lt.addRoundRect(k, jejari, jejari, Path.Direction.CW)
        c.clipPath(lt)
        c.drawRect(k, isi(if (p.gelap) rgb(0x0E0E10) else rgb(0xEDEDED)))

        val px = k.centerX()
        val py = k.top + k.height() * 0.58f
        val zum = if (lajuTampil > 80f) 15 else 16
        val skala = max(1f, ss)
        c.save()
        c.rotate(-arahTampil, px, py)
        c.scale(skala, skala, px, py)
        val j = peta.jejariUntuk(k.width(), k.height(), px - k.left, py - k.top) / skala
        peta.lukis(c, lat, lon, zum, px, py, j)
        c.restore()

        val bayang = if (p.gelap) 0x0A0A0C else 0xFFFFFF
        c.drawRect(k.left, k.top, k.right, k.top + 46f * ss, isiG(lin(0f, k.top, 0f, k.top + 46f * ss, 0f to rgb(bayang, 0.85f), 1f to rgb(bayang, 0f))))
        val bb = k.height() * 0.4f
        c.drawRect(k.left, k.bottom - bb, k.right, k.bottom, isiG(lin(0f, k.bottom - bb, 0f, k.bottom, 0f to rgb(bayang, 0f), 1f to rgb(bayang, 0.8f))))

        if (!peta.adaTile) {
            tulis(c, tr("Memuat peta…", "Loading map…"), k.centerX(), k.top + k.height() * 0.3f, 12f * ss, p.teks3, jajar = Paint.Align.CENTER)
        }

        // penanda lokasi
        val a = 13f * ss
        c.drawCircle(px, py, a * 2.2f, isi(rgb(p.aksen, if (adaLokasi) 0.2f else 0.08f)))
        if (adaLokasi) {
            lt.rewind()
            lt.moveTo(px, py - a * 1.1f)
            lt.lineTo(px + a * 0.8f, py + a * 0.85f)
            lt.lineTo(px, py + a * 0.4f)
            lt.lineTo(px - a * 0.8f, py + a * 0.85f)
            lt.close()
            c.drawPath(lt, isi(rgb(p.aksen)))
            c.drawPath(lt, gar(rgb(0xFFFFFF), 2f * ss))
        } else {
            c.drawCircle(px, py, a * 0.45f, isi(p.teks3))
        }
        c.restore()

        label(c, k, if (adaLokasi) JenisWidget.PETA.nama else tr("Peta · mencari GPS", "Map · finding GPS"))

        // lencana mod pemanduan (tekan untuk tukar mod)
        val nm = Tetapan.NAMA_MOD[mod]
        val wm = Tetapan.WARNA_MOD[mod]
        val lw = lebarTeks(nm, 10f * ss, tfTebal) + 16f * ss
        kot.set(k.right - 12f * ss - lw, k.top + 9f * ss, k.right - 12f * ss, k.top + 29f * ss)
        c.drawRoundRect(kot, 10f * ss, 10f * ss, isi(rgb(wm)))
        tulis(c, nm, kot.centerX(), kot.centerY(), 10f * ss, rgb(0xFFFFFF), tfTebal, Paint.Align.CENTER)
        if (aktif) {
            kot.inset(-8f * ss, -8f * ss)
            tambahZon(kot, { tukarMod((mod + 1) % 3) })
        }

        // meter laju bertindih (kiri bawah), gaya ikut mod
        val u = min(k.width(), k.height())
        val r = max(30f * ss, min(u * 0.2f, 64f * ss))
        val mx = k.left + 14f * ss + r
        val my = k.bottom - 24f * ss - r
        c.save()
        lt.rewind()
        lt.addRoundRect(k, jejari, jejari, Path.Direction.CW)
        c.clipPath(lt)
        lukisMeter(c, mx, my, r, true)
        c.restore()

        // papan had laju
        if (hadAktif) {
            val hr = r * 0.5f
            val hx = mx + r + 8f * ss + hr
            val hy = my + r - hr
            c.drawCircle(hx, hy, hr, isi(rgb(0xFFFFFF)))
            c.drawCircle(hx, hy, hr - hr * 0.1f, gar(rgb(0xE11D2A), hr * 0.2f))
            val ht = had.toString()
            tulis(c, ht, hx, hy, muat(ht, hr * 1.1f, hr * 0.8f, tfTebal), rgb(0x111111), tfTebal, Paint.Align.CENTER)
            if (aktif) {
                kot.set(hx - hr, hy - hr, hx + hr, hy + hr)
                tambahZon(kot, { act.ubahHad() })
            }
        }
        tulis(c, "© OpenStreetMap", k.right - 10f * ss, k.bottom - 10f * ss, 8f * ss, p.teks3, jajar = Paint.Align.RIGHT)
    }

    private fun tukarMod(m: Int) {
        mod = m
        tetapan.mod = m
        muatTetapan()
        act.tetapkanWarnaSistem()
    }

    // =====================================================================
    //  Meter laju: Eco, Comfort, Performance, Klasik, Digital
    // =====================================================================

    private fun lukisMeter(c: Canvas, cx: Float, cy: Float, r: Float, kecil: Boolean) {
        when (gayaMeter) {
            0 -> meterEco(c, cx, cy, r)
            1 -> meterComfort(c, cx, cy, r, kecil)
            2 -> meterPerformance(c, cx, cy, r, kecil)
            3 -> meterKlasik(c, cx, cy, r, kecil)
            else -> meterDigital(c, cx, cy, r, kecil)
        }
    }

    private fun teksLaju(): String = Math.round(lajuTampil).toString()

    private fun denyutHad(): Float =
        if (lebihHad) 0.5f + 0.5f * sin(SystemClock.uptimeMillis() / 120f) else 0f

    // ----- Eco: ringkas -----
    private fun meterEco(c: Canvas, cx: Float, cy: Float, r: Float) {
        val lebih = lebihHad
        val d = denyutHad()
        c.drawCircle(cx, cy, r, isi(if (lebih) rgb(MERAH, 0.75f + 0.25f * d) else if (p.gelap) rgb(0x0B0B0D, 0.88f) else rgb(0xFFFFFF, 0.94f)))
        kot.set(cx - r + 5f * ss, cy - r + 5f * ss, cx + r - 5f * ss, cy + r - 5f * ss)
        val tebal = r * 0.09f
        c.drawArc(kot, 135f, 270f, false, gar(p.trek, tebal))
        val f = (lajuTampil / 200f).coerceIn(0f, 1f)
        if (f > 0.003f) c.drawArc(kot, 135f, 270f * f, false, gar(if (lebih) rgb(0xFFFFFF) else rgb(p.aksen), tebal))
        val lj = teksLaju()
        val wt = if (lebih) rgb(0xFFFFFF) else p.teks
        tulis(c, lj, cx, cy - r * 0.08f, muat(lj, r * 1.3f, r * 0.6f, tfTebal), wt, tfTebal, Paint.Align.CENTER)
        // daun kecil + ECO
        val dy = cy + r * 0.42f
        val ds = r * 0.12f
        lt.rewind()
        lt.moveTo(cx - r * 0.3f, dy + ds * 0.6f)
        lt.quadTo(cx - r * 0.3f, dy - ds, cx - r * 0.3f + ds * 1.6f, dy - ds)
        lt.quadTo(cx - r * 0.3f + ds * 1.6f, dy + ds * 0.6f, cx - r * 0.3f, dy + ds * 0.6f)
        c.drawPath(lt, isi(if (lebih) rgb(0xFFFFFF) else rgb(p.aksen)))
        tulis(c, tr("km/j", "km/h"), cx + r * 0.08f, dy, r * 0.17f, if (lebih) rgb(0xFFFFFF, 0.85f) else p.teks2, tfSedang, Paint.Align.CENTER)
    }

    // ----- Comfort: lembut dan elegan -----
    private fun meterComfort(c: Canvas, cx: Float, cy: Float, r: Float, kecil: Boolean) {
        val lebih = lebihHad
        val d = denyutHad()
        val biru = p.aksen
        // muka dengan cahaya lembut
        c.drawCircle(cx, cy, r * 1.08f, isiG(rad(cx, cy, r * 1.08f, 0.8f to rgb(biru, 0.25f), 1f to rgb(biru, 0f))))
        c.drawCircle(cx, cy, r, isiG(rad(cx, cy - r * 0.4f, r * 1.4f,
            0f to (if (p.gelap) Palet.campur(biru, 0x0A0F1E, 0.78f) else Palet.campur(biru, 0xFFFFFF, 0.88f)),
            1f to (if (p.gelap) rgb(0x05070D) else rgb(0xEEF3FB)))))
        if (lebih) c.drawCircle(cx, cy, r, isi(rgb(MERAH, 0.45f + 0.35f * d)))
        c.drawCircle(cx, cy, r - 1f * ss, gar(rgb(biru, 0.5f), 1.2f * ss))
        val ra = r * 0.84f
        kot.set(cx - ra, cy - ra, cx + ra, cy + ra)
        val tebal = r * 0.06f
        c.drawArc(kot, 135f, 270f, false, gar(p.trek, tebal))
        // tanda
        for (i in 0..20) {
            val a = Math.toRadians(135.0 + i * 13.5)
            val besar = i % 5 == 0
            val r0 = ra - tebal * (if (besar) 2.6f else 1.8f)
            val r1 = ra - tebal * 1.1f
            val cs = cos(a).toFloat()
            val sn = sin(a).toFloat()
            c.drawLine(cx + cs * r0, cy + sn * r0, cx + cs * r1, cy + sn * r1,
                gar(if (besar) p.teks2 else p.teks3, (if (besar) 1.8f else 1f) * ss))
            if (besar && !kecil) {
                val rn = ra - tebal * 4.3f
                tulis(c, (i * 10).toString(), cx + cs * rn, cy + sn * rn, r * 0.09f, p.teks3, tfSedang, Paint.Align.CENTER)
            }
        }
        val f = (lajuTampil / 200f).coerceIn(0f, 1f)
        if (f > 0.003f) {
            val sg = android.graphics.SweepGradient(cx, cy, intArrayOf(rgb(Palet.campur(biru, 0xFFFFFF, 0.55f)), rgb(biru), rgb(Palet.campur(biru, 0xFFFFFF, 0.3f))), floatArrayOf(0f, 0.5f, 0.75f))
            c.save()
            c.rotate(135f, cx, cy)
            c.drawArc(kot, 0f, 270f * f, false, gar(rgb(biru, 0.25f), tebal * 3.2f))
            c.drawArc(kot, 0f, 270f * f, false, gar(rgb(0xFFFFFF), tebal).also { it.shader = sg })
            c.restore()
            val a = Math.toRadians(135.0 + 270.0 * f)
            val ex = cx + cos(a).toFloat() * ra
            val ey = cy + sin(a).toFloat() * ra
            c.drawCircle(ex, ey, tebal * 1.6f, isi(rgb(biru, 0.35f)))
            c.drawCircle(ex, ey, tebal * 0.9f, isi(rgb(0xFFFFFF)))
        }
        val lj = teksLaju()
        val tfNipis = Typeface.create("sans-serif-light", Typeface.NORMAL)
        val wt = if (lebih) rgb(0xFFFFFF) else p.teks
        tulis(c, lj, cx, cy - r * 0.04f, muat(lj, r * 1.1f, r * 0.58f, tfNipis), wt, tfNipis, Paint.Align.CENTER)
        tulis(c, tr("km/j", "km/h"), cx, cy + r * 0.36f, r * 0.15f, if (lebih) rgb(0xFFFFFF, 0.85f) else p.teks2, tfSedang, Paint.Align.CENTER)
        if (!kecil) tulis(c, "COMFORT", cx, cy + r * 0.62f, r * 0.1f, rgb(biru), tfTebal, Paint.Align.CENTER)
    }

    // ----- Performance: gaya kluster sukan (tanpa kesan api) -----
    private fun meterPerformance(c: Canvas, cx: Float, cy: Float, r: Float, kecil: Boolean) {
        val lebih = lebihHad
        val d = denyutHad()
        val f = (lajuTampil / 240f).coerceIn(0f, 1f)
        val aks = p.aksen
        // muka gelap dengan bezel nipis
        c.drawCircle(cx, cy, r, isiG(rad(cx, cy - r * 0.2f, r * 1.2f, 0f to rgb(0x1B1D22), 0.75f to rgb(0x0C0D10), 1f to rgb(0x050506))))
        if (lebih) c.drawCircle(cx, cy, r, isi(rgb(MERAH, 0.3f + 0.3f * d)))
        c.drawCircle(cx, cy, r, gar(rgb(0x3A3D45), 2.2f * ss))
        c.drawCircle(cx, cy, r - 3.5f * ss, gar(rgb(0x000000, 0.8f), 1.5f * ss))
        val ra = r * 0.86f
        kot.set(cx - ra, cy - ra, cx + ra, cy + ra)
        // zon merah 200-240
        c.drawArc(kot, 135f + 270f * (200f / 240f), 270f * (40f / 240f), false, gar(rgb(0xE11D2A, 0.85f), r * 0.05f, false))
        // tanda setiap 10, nombor setiap 40
        for (i in 0..24) {
            val a = Math.toRadians(135.0 + i * 11.25)
            val besar = i % 4 == 0
            val cs = cos(a).toFloat()
            val sn = sin(a).toFloat()
            val r0 = ra - r * (if (besar) 0.13f else 0.07f)
            val merah = i >= 20
            c.drawLine(cx + cs * r0, cy + sn * r0, cx + cs * ra, cy + sn * ra,
                gar(if (merah) rgb(0xFF3B3B) else if (besar) rgb(0xFFFFFF) else rgb(0xFFFFFF, 0.45f), (if (besar) 2.4f else 1.2f) * ss, false))
            if (besar && !kecil) {
                val rn = ra - r * 0.25f
                tp.textSkewX = -0.15f
                tulis(c, (i * 10).toString(), cx + cs * rn, cy + sn * rn, r * 0.1f, if (merah) rgb(0xFF5A5A) else rgb(0xFFFFFF, 0.85f), tfTebal, Paint.Align.CENTER)
                tp.textSkewX = 0f
            }
        }
        // jalur laju dalam
        val rb = ra - r * 0.36f
        val kb = RectF(cx - rb, cy - rb, cx + rb, cy + rb)
        c.drawArc(kb, 135f, 270f, false, gar(rgb(0xFFFFFF, 0.06f), r * 0.045f, false))
        if (f > 0.003f) {
            val sg = android.graphics.SweepGradient(cx, cy, intArrayOf(rgb(Palet.campur(aks, 0x000000, 0.35f)), rgb(aks), rgb(Palet.campur(aks, 0xFFFFFF, 0.35f))), floatArrayOf(0f, 0.6f, 0.75f))
            c.save()
            c.rotate(135f, cx, cy)
            c.drawArc(kb, 0f, 270f * f, false, gar(rgb(0xFFFFFF), r * 0.045f, false).also { it.shader = sg })
            c.restore()
        }
        // jarum tajam
        val aj = Math.toRadians(135.0 + 270.0 * f)
        val cs = cos(aj).toFloat()
        val sn = sin(aj).toFloat()
        lt.rewind()
        val rp = r * 0.03f
        lt.moveTo(cx + cs * ra * 1.0f, cy + sn * ra * 1.0f)
        lt.lineTo(cx + cs * r * 0.5f - sn * rp, cy + sn * r * 0.5f + cs * rp)
        lt.lineTo(cx + cs * r * 0.5f + sn * rp, cy + sn * r * 0.5f - cs * rp)
        lt.close()
        c.drawPath(lt, isi(rgb(0xFF2D2D)))
        // hab tengah dengan bacaan digital
        val rh = r * 0.46f
        c.drawCircle(cx, cy, rh, isiG(rad(cx, cy - rh * 0.3f, rh * 1.2f, 0f to rgb(0x22252B), 1f to rgb(0x08090B))))
        c.drawCircle(cx, cy, rh, gar(rgb(aks, 0.7f), 1.4f * ss))
        val lj = teksLaju()
        tp.textSkewX = -0.12f
        tulis(c, lj, cx, cy - rh * 0.08f, muat(lj, rh * 1.5f, rh * 0.75f, tfTebal), rgb(0xFFFFFF), tfTebal, Paint.Align.CENTER)
        tp.textSkewX = 0f
        tulis(c, tr("km/j", "km/h"), cx, cy + rh * 0.5f, rh * 0.2f, rgb(0xFFFFFF, 0.6f), tfSedang, Paint.Align.CENTER)
        if (!kecil) {
            tp.textSkewX = -0.15f
            tulis(c, "PERFORMANCE", cx, cy + r * 0.72f, r * 0.085f, rgb(aks), tfTebal, Paint.Align.CENTER)
            tp.textSkewX = 0f
        }
    }

    // ----- Klasik: dail analog berbingkai krom -----
    private fun meterKlasik(c: Canvas, cx: Float, cy: Float, r: Float, kecil: Boolean) {
        val lebih = lebihHad
        val d = denyutHad()
        val f = (lajuTampil / 220f).coerceIn(0f, 1f)
        // bingkai krom
        c.drawCircle(cx, cy, r, isiG(lin(0f, cy - r, 0f, cy + r, 0f to rgb(0xE8E9EC), 0.45f to rgb(0x8A8D94), 0.55f to rgb(0x5B5E66), 1f to rgb(0xC9CBD0))))
        val rm = r * 0.92f
        val mukaGelap = p.gelap
        c.drawCircle(cx, cy, rm, isiG(rad(cx, cy - rm * 0.3f, rm * 1.3f,
            0f to (if (mukaGelap) rgb(0x202226) else rgb(0xFBF8F0)), 1f to (if (mukaGelap) rgb(0x08090A) else rgb(0xE6E1D3)))))
        if (lebih) c.drawCircle(cx, cy, rm, isi(rgb(MERAH, 0.25f + 0.3f * d)))
        val tulisan = if (mukaGelap) rgb(0xF2F2F2) else rgb(0x1A1A1A)
        val ra = rm * 0.92f
        for (i in 0..44) {
            val a = Math.toRadians(135.0 + i * 6.0)
            val besar = i % 4 == 0
            val sederhana = i % 2 == 0
            val cs = cos(a).toFloat()
            val sn = sin(a).toFloat()
            val r0 = ra - rm * (if (besar) 0.12f else if (sederhana) 0.08f else 0.05f)
            c.drawLine(cx + cs * r0, cy + sn * r0, cx + cs * ra, cy + sn * ra, gar(tulisan, (if (besar) 2.2f else 1f) * ss, false))
            if (besar && !kecil) {
                val rn = ra - rm * 0.24f
                tulis(c, (i * 5).toString(), cx + cs * rn, cy + sn * rn, rm * 0.105f, tulisan, Typeface.SERIF, Paint.Align.CENTER)
            }
        }
        if (!kecil) {
            tulis(c, tr("km/j", "km/h"), cx, cy - rm * 0.32f, rm * 0.09f, if (mukaGelap) rgb(0xFFFFFF, 0.6f) else rgb(0x000000, 0.55f), Typeface.SERIF, Paint.Align.CENTER)
            // tetingkap odometer
            val od = "%06d".format(Locale.US, odoKm % 1_000_000L)
            val ow = rm * 0.62f
            val oh = rm * 0.17f
            kot.set(cx - ow / 2f, cy + rm * 0.38f, cx + ow / 2f, cy + rm * 0.38f + oh)
            c.drawRoundRect(kot, oh * 0.15f, oh * 0.15f, isi(rgb(0x000000)))
            tulis(c, od, kot.centerX(), kot.centerY(), oh * 0.72f, rgb(0xFFFFFF), Typeface.MONOSPACE, Paint.Align.CENTER)
            // bacaan digital kecil
            tulis(c, teksLaju(), cx, cy + rm * 0.2f, rm * 0.16f, rgb(p.aksen), tfTebal, Paint.Align.CENTER)
        } else {
            tulis(c, teksLaju(), cx, cy + rm * 0.42f, rm * 0.3f, rgb(p.aksen), tfTebal, Paint.Align.CENTER)
        }
        // jarum oren
        val aj = Math.toRadians(135.0 + 270.0 * f)
        val cs = cos(aj).toFloat()
        val sn = sin(aj).toFloat()
        c.drawLine(cx - cs * rm * 0.15f + 1.5f * ss, cy - sn * rm * 0.15f + 2.5f * ss, cx + cs * ra * 0.95f + 1.5f * ss, cy + sn * ra * 0.95f + 2.5f * ss, gar(rgb(0x000000, 0.3f), 3.2f * ss))
        c.drawLine(cx - cs * rm * 0.15f, cy - sn * rm * 0.15f, cx + cs * ra * 0.95f, cy + sn * ra * 0.95f, gar(rgb(0xFF6A00), 3f * ss))
        c.drawCircle(cx, cy, rm * 0.08f, isiG(lin(0f, cy - rm * 0.08f, 0f, cy + rm * 0.08f, 0f to rgb(0xEDEDED), 1f to rgb(0x6B6E75))))
        // kilauan kaca
        c.drawArc(RectF(cx - rm * 0.85f, cy - rm * 0.9f, cx + rm * 0.85f, cy + rm * 0.3f), 200f, 140f, false, gar(rgb(0xFFFFFF, 0.06f), rm * 0.12f))
    }

    // ----- Digital: nombor besar dengan bar segmen -----
    private fun meterDigital(c: Canvas, cx: Float, cy: Float, r: Float, kecil: Boolean) {
        val lebih = lebihHad
        val d = denyutHad()
        val aks = p.aksen
        val w = r * 2f
        val h = r * 1.5f
        kot.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
        val bucu = r * 0.18f
        c.drawRoundRect(kot, bucu, bucu, isi(if (p.gelap) rgb(0x07080A, 0.92f) else rgb(0xFFFFFF, 0.95f)))
        if (lebih) c.drawRoundRect(kot, bucu, bucu, isi(rgb(MERAH, 0.35f + 0.35f * d)))
        c.drawRoundRect(kot, bucu, bucu, gar(rgb(aks, 0.45f), 1.4f * ss))
        val kiri = kot.left
        val atas = kot.top
        // nombor besar
        val lj = teksLaju()
        val tfNipis = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        val sz = muat("888", w * 0.78f, h * 0.5f, tfNipis)
        val wt = if (lebih) rgb(0xFFFFFF) else p.teks
        tulis(c, lj, cx, atas + h * 0.4f, sz, wt, tfNipis, Paint.Align.CENTER)
        tulis(c, tr("KM/J", "KM/H"), cx, atas + h * 0.66f, h * 0.085f, if (lebih) rgb(0xFFFFFF, 0.85f) else p.teks2, tfTebal, Paint.Align.CENTER)
        // bar segmen
        val n = 20
        val pd = w * 0.1f
        val gap = w * 0.012f
        val bw = (w - 2f * pd - gap * (n - 1)) / n
        val by = atas + h * 0.8f
        val bh = h * 0.07f
        val f = (lajuTampil / 200f).coerceIn(0f, 1f)
        for (i in 0 until n) {
            val nyala = (i + 0.5f) / n <= f
            val x = kiri + pd + i * (bw + gap)
            val warna = when {
                !nyala -> p.trek
                hadAktif && (i + 1f) / n * 200f > had -> rgb(MERAH)
                else -> rgb(aks, 0.5f + 0.5f * (i + 1f) / n)
            }
            c.drawRoundRect(x, by, x + bw, by + bh, bh * 0.3f, bh * 0.3f, isi(warna))
        }
        if (!kecil) {
            tulis(c, "0", kiri + pd, by + bh + h * 0.07f, h * 0.06f, p.teks3, tfSedang, Paint.Align.LEFT)
            tulis(c, "200", kot.right - pd, by + bh + h * 0.07f, h * 0.06f, p.teks3, tfSedang, Paint.Align.RIGHT)
        }
    }

    // ----- Widget meter laju penuh -----
    private fun lukisMeterWidget(c: Canvas, k: RectF, aktif: Boolean) {
        label(c, k, JenisWidget.METER.nama)
        // nama reka bentuk (tekan untuk tukar)
        val nm = Tetapan.GAYA_METER[gayaMeter].uppercase(Locale.US) + "  ›"
        val nw = lebarTeks(nm, 11f * ss, tfTebal) + 18f * ss
        kot.set(k.right - 12f * ss - nw, k.top + 8f * ss, k.right - 12f * ss, k.top + 30f * ss)
        c.drawRoundRect(kot, kot.height() / 2f, kot.height() / 2f, isi(rgb(p.aksen, 0.15f)))
        tulis(c, nm, kot.centerX(), kot.centerY(), 11f * ss, rgb(p.aksen), tfTebal, Paint.Align.CENTER)
        if (aktif) {
            kot.inset(-6f * ss, -8f * ss)
            tambahZon(kot, {
                val n = (gayaMeter + 1) % Tetapan.GAYA_METER.size
                tetapan.gayaMeter = n
                gayaMeterTetap = n
                invalidate()
            })
        }
        // jalur radio kecil di bawah (jika widget Radio tiada di skrin)
        val adaRadio = !adaDiHal(JenisWidget.RADIO) && k.height() > 200f * ss
        val jh = if (adaRadio) min(56f * ss, k.height() * 0.22f) else 0f
        val km = RectF(k.left, k.top, k.right, k.bottom - jh)
        // widget lebar: meter lebih besar di tengah, panel maklumat di kiri dan kanan
        val lebar = km.width() > km.height() * 1.8f && km.width() > 420f * ss
        val r = if (lebar) (km.height() - 40f * ss) * 0.47f else min(km.width(), km.height() - 30f * ss) * 0.4f
        val mcx = km.centerX()
        val mcy = km.centerY() + 12f * ss
        c.save()
        lt.rewind()
        lt.addRoundRect(k, jejari, jejari, Path.Direction.CW)
        c.clipPath(lt)
        lukisMeter(c, mcx, mcy, r, false)
        c.restore()
        if (lebar) lukisPanelTrip(c, km, mcx, mcy, r, aktif)
        if (adaRadio) lukisRadioMini(c, RectF(k.left + 10f * ss, k.bottom - jh, k.right - 10f * ss, k.bottom - 10f * ss), aktif)
        if (hadAktif) {
            val hr = min(r * 0.3f, 26f * ss)
            val hx = if (lebar) mcx + r * 0.82f + hr * 0.6f else km.right - 14f * ss - hr
            val hy = if (lebar) mcy + r * 0.78f - hr * 0.2f else km.bottom - (if (adaRadio) 4f else 14f) * ss - hr
            c.drawCircle(hx, hy, hr, isi(rgb(0xFFFFFF)))
            c.drawCircle(hx, hy, hr - hr * 0.1f, gar(rgb(0xE11D2A), hr * 0.2f))
            tulis(c, had.toString(), hx, hy, muat(had.toString(), hr * 1.1f, hr * 0.8f, tfTebal), rgb(0x111111), tfTebal, Paint.Align.CENTER)
            if (aktif) {
                kot.set(hx - hr, hy - hr, hx + hr, hy + hr)
                tambahZon(kot, { act.ubahHad() })
            }
        }
    }

    private fun teksMasa(ms: Long): String {
        val min = ms / 60_000L
        return if (min >= 60) tr("${min / 60}j ${min % 60}m", "${min / 60}h ${min % 60}m") else "$min min"
    }

    private fun arahKompas(d: Float): String {
        val ms = arrayOf("U", "TL", "T", "TG", "S", "BD", "B", "BL")
        val en = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val i = Math.round(((d % 360f) + 360f) % 360f / 45f) % 8
        return if (Bahasa.en) en[i] else ms[i]
    }

    // panel komputer perjalanan di kiri dan kanan meter (widget lebar)
    private fun lukisPanelTrip(c: Canvas, km: RectF, cx: Float, cy: Float, r: Float, aktif: Boolean) {
        val tepi = 24f * ss
        val kiri = RectF(km.left + tepi, km.top + 44f * ss, cx - r - 30f * ss, km.bottom - 10f * ss)
        val kanan = RectF(cx + r + 30f * ss, km.top + 44f * ss, km.right - tepi, km.bottom - 10f * ss)
        if (kiri.width() < 80f * ss) return
        val purata = if (tripMs > 60_000L) tripMeter / 1000f / (tripMs / 3_600_000f) else 0f
        val km1 = String.format(Locale.US, "%.1f", tripMeter / 1000f)
        val dataKiri = listOf(
            Triple(tr("PERJALANAN", "TRIP"), km1, "km"),
            Triple(tr("MASA PANDU", "DRIVE TIME"), teksMasa(tripMs), ""),
            Triple(tr("PURATA", "AVERAGE"), Math.round(purata).toString(), tr("km/j", "km/h"))
        )
        val dataKanan = listOf(
            Triple(tr("ARAH", "HEADING"), arahKompas(arahTampil), "${Math.round(arahTampil) % 360}°"),
            Triple(tr("LAJU MAKS", "TOP SPEED"), Math.round(tripMaks).toString(), tr("km/j", "km/h")),
            Triple("ODOMETER", "%,d".format(Locale.US, odoKm), "km")
        )
        val baris = if (kiri.height() > 190f * ss) 3 else 2
        fun lukisLajur(b: RectF, data: List<Triple<String, String, String>>, kanan: Boolean) {
            val tinggi = b.height() / baris
            val jajar = if (kanan) Paint.Align.RIGHT else Paint.Align.LEFT
            val x = if (kanan) b.right else b.left
            for (i in 0 until baris) {
                val (lbl, nilai, unit) = data[i]
                val y0 = b.top + tinggi * i
                tulis(c, lbl, x, y0 + 10f * ss, 10.5f * ss, p.teks3, tfTebal, jajar)
                val sz = min(tinggi * 0.42f, 30f * ss)
                val uw = if (unit.isEmpty()) 0f else lebarTeks(unit, sz * 0.45f, tfSedang) + 5f * ss
                val nsz = muat(nilai, b.width() - uw, sz, tfTebal)
                val ny = y0 + 14f * ss + nsz * 0.75f
                val nw = lebarTeks(nilai, nsz, tfTebal)
                if (kanan) {
                    tulis(c, unit, x, ny + nsz * 0.12f, sz * 0.45f, p.teks2, tfSedang, Paint.Align.RIGHT)
                    tulis(c, nilai, x - uw, ny, nsz, p.teks, tfTebal, Paint.Align.RIGHT)
                } else {
                    tulis(c, nilai, x, ny, nsz, p.teks, tfTebal, Paint.Align.LEFT)
                    tulis(c, unit, x + nw + 5f * ss, ny + nsz * 0.12f, sz * 0.45f, p.teks2, tfSedang, Paint.Align.LEFT)
                }
                if (i < baris - 1) {
                    val gy = y0 + tinggi - 4f * ss
                    c.drawLine(b.left, gy, b.right, gy, gar(p.garisPanel, 1f * ss))
                }
            }
        }
        lukisLajur(kiri, dataKiri, false)
        if (kanan.width() >= 80f * ss) lukisLajur(kanan, dataKanan, true)
        // kompas kecil sebelah label ARAH
        if (kanan.width() >= 80f * ss) {
            val kr = 9f * ss
            val kx = kanan.right - lebarTeks(dataKanan[0].first, 10.5f * ss, tfTebal) - kr - 8f * ss
            val ky = kanan.top + 10f * ss
            c.drawCircle(kx, ky, kr, gar(p.teks3, 1.2f * ss))
            val a = Math.toRadians((arahTampil - 90f).toDouble())
            c.drawLine(kx, ky, kx + cos(a).toFloat() * kr * 0.85f, ky + sin(a).toFloat() * kr * 0.85f, gar(rgb(p.aksen), 2f * ss))
        }
        if (aktif) {
            tambahZon(kiri, { act.setSemulaTrip() })
        }
    }

    fun setSemulaTripSekarang() {
        tripMeter = 0L
        tripMs = 0L
        tripMaks = 0f
        simpanOdo()
        invalidate()
    }

    private fun lukisRadioMini(c: Canvas, k: RectF, aktif: Boolean) {
        val rr = k.height() / 2f
        c.drawRoundRect(k, rr, rr, isi(rgb(0x000000, if (p.gelap) 0.35f else 0.08f)))
        c.drawRoundRect(k, rr, rr, gar(rgb(p.aksen, 0.35f), 1f * ss))
        val mc = radio
        val sedang = main(mc)
        // butang main/jeda bulat di kanan
        val bs = k.height() - 10f * ss
        val bk = RectF(k.right - 5f * ss - bs, k.centerY() - bs / 2f, k.right - 5f * ss, k.centerY() + bs / 2f)
        // ikon / bar eq di kiri
        val ix = k.left + rr
        if (sedang) barEq(c, RectF(ix - 9f * ss, k.centerY() - 8f * ss, ix + 9f * ss, k.centerY() + 8f * ss), rgb(p.aksen), true)
        else lukisIkonRadio(c, ix, k.centerY(), min(rr * 0.42f, 11f * ss), rgb(p.aksen))
        val tx = k.left + rr * 2f
        val lebar = bk.left - 8f * ss - tx
        val meta = mc?.metadata
        val stesen = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: if (appRadio.isEmpty()) tr("Pilih app radio", "Choose radio app") else (namaApp(appRadio) ?: "Radio")
        val sub = if (mc == null) "Radio" else meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: "Radio"
        val sz = min(15f * ss, k.height() * 0.32f)
        tulis(c, potong(stesen, lebar, sz, tfTebal), tx, k.centerY() - sz * 0.45f, sz, p.teks, tfTebal)
        tulis(c, potong(sub, lebar, sz * 0.72f, tfSedang), tx, k.centerY() + sz * 0.6f, sz * 0.72f, p.teks2)
        c.drawCircle(bk.centerX(), bk.centerY(), bs / 2f, isiG(lin(0f, bk.top, 0f, bk.bottom, 0f to rgb(p.aksen), 1f to p.aksenGelap)))
        val g = RectF(bk); g.inset(bs * 0.08f, bs * 0.08f)
        glifMedia(c, if (sedang) 3 else 1, g, rgb(0xFFFFFF))
        if (aktif) {
            tambahZon(k, {
                when {
                    appRadio.isEmpty() -> act.pilihAppRadio()
                    !buka(appRadio) -> act.pilihAppRadio()
                }
            })
            tambahZon(bk, {
                val tc = mc?.transportControls
                when {
                    tc == null && appRadio.isEmpty() -> act.pilihAppRadio()
                    tc == null -> buka(appRadio)
                    main(mc) -> tc.pause()
                    else -> tc.play()
                }
            })
        }
    }

    // ----- Muzik -----
    private fun glifMedia(c: Canvas, jenis: Int, k: RectF, warna: Int) {
        val cx = k.centerX()
        val cy = k.centerY()
        val s = k.width() * 0.22f
        val pt = isi(warna)
        when (jenis) {
            0, 2 -> {
                val a = if (jenis == 0) -1f else 1f
                lt.rewind()
                lt.moveTo(cx - a * s * 0.7f, cy - s)
                lt.lineTo(cx + a * s * 0.6f, cy)
                lt.lineTo(cx - a * s * 0.7f, cy + s)
                lt.close()
                c.drawPath(lt, pt)
                c.drawRoundRect(
                    if (a > 0) cx + s * 0.6f else cx - s * 0.85f, cy - s,
                    if (a > 0) cx + s * 0.85f else cx - s * 0.6f, cy + s, s * 0.1f, s * 0.1f, pt
                )
            }
            3 -> {
                c.drawRoundRect(cx - s * 0.75f, cy - s, cx - s * 0.2f, cy + s, s * 0.12f, s * 0.12f, pt)
                c.drawRoundRect(cx + s * 0.2f, cy - s, cx + s * 0.75f, cy + s, s * 0.12f, s * 0.12f, pt)
            }
            else -> {
                lt.rewind()
                lt.moveTo(cx - s * 0.6f, cy - s)
                lt.lineTo(cx + s * 0.95f, cy)
                lt.lineTo(cx - s * 0.6f, cy + s)
                lt.close()
                c.drawPath(lt, pt)
            }
        }
    }

    private fun lukisNota(c: Canvas, cx: Float, cy: Float, s: Float, warna: Int) {
        val pt = isi(warna)
        c.drawOval(cx - s * 0.55f, cy + s * 0.35f, cx - s * 0.05f, cy + s * 0.72f, pt)
        c.drawOval(cx + s * 0.35f, cy + s * 0.2f, cx + s * 0.85f, cy + s * 0.57f, pt)
        c.drawRect(cx - s * 0.14f, cy - s * 0.6f, cx - s * 0.05f, cy + s * 0.55f, pt)
        c.drawRect(cx + s * 0.76f, cy - s * 0.75f, cx + s * 0.85f, cy + s * 0.4f, pt)
        lt.rewind()
        lt.moveTo(cx - s * 0.14f, cy - s * 0.6f)
        lt.lineTo(cx + s * 0.85f, cy - s * 0.75f)
        lt.lineTo(cx + s * 0.85f, cy - s * 0.5f)
        lt.lineTo(cx - s * 0.14f, cy - s * 0.35f)
        lt.close()
        c.drawPath(lt, pt)
    }

    private fun lukisSeni(c: Canvas, k: RectF, seni: Bitmap) {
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
        c.drawRect(k, isiG(lin(k.left, 0f, k.right, 0f, 0f to rgb(0x0A0A0C, 0.92f), 0.55f to rgb(0x0A0A0C, 0.55f), 1f to rgb(0x0A0A0C, 0.1f))))
        c.drawRect(k, isiG(lin(0f, k.top, 0f, k.bottom, 0.45f to rgb(0x000000, 0f), 1f to rgb(0x000000, 0.65f))))
    }

    // bar ekualiser kecil (bergerak bila lagu dimainkan)
    private fun barEq(c: Canvas, k: RectF, warna: Int, gerak: Boolean) {
        val n = 4
        val g = k.width() / (n * 2f - 1f)
        val t = SystemClock.uptimeMillis() / 1000f
        for (i in 0 until n) {
            val f = if (gerak) 0.3f + 0.7f * abs(sin(t * (3.1f + i * 1.7f) + i * 1.3f)) else 0.25f + 0.1f * i
            val x = k.left + i * g * 2f
            c.drawRoundRect(x, k.bottom - k.height() * f, x + g, k.bottom, g / 2f, g / 2f, isi(warna))
        }
    }

    private fun butangMedia(c: Canvas, k: RectF, mc: MediaController, aktif: Boolean, terang: Boolean) {
        val bs = min(k.height() * 0.2f, min(k.width() * 0.14f, 52f * ss))
        val by = k.bottom - 16f * ss - bs / 2f
        var bx = k.left + 16f * ss + bs / 2f
        val sedang = main(mc)
        val tc = mc.transportControls
        for (i in 0 until 3) {
            val s = if (i == 1) bs * 1.15f else bs * 0.85f
            kot.set(bx - s / 2f, by - s / 2f, bx + s / 2f, by + s / 2f)
            if (i == 1) {
                c.drawCircle(kot.centerX(), kot.centerY(), s / 2f, isiG(lin(0f, kot.top, 0f, kot.bottom, 0f to rgb(p.aksen), 1f to p.aksenGelap)))
                glifMedia(c, if (sedang) 3 else 1, kot, rgb(0xFFFFFF))
            } else {
                c.drawCircle(kot.centerX(), kot.centerY(), s / 2f, isi(if (terang) rgb(0xFFFFFF, 0.14f) else p.trek))
                glifMedia(c, if (i == 0) 0 else 2, kot, if (terang) rgb(0xFFFFFF) else p.teks)
            }
            if (aktif) {
                val tindak: () -> Unit = when (i) {
                    0 -> { { tc.skipToPrevious() } }
                    1 -> { { if (main(mc)) tc.pause() else tc.play() } }
                    else -> { { tc.skipToNext() } }
                }
                tambahZon(kot, tindak)
                if (ditekan?.k == kot) c.drawCircle(kot.centerX(), kot.centerY(), s / 2f, isi(rgb(0xFFFFFF, 0.2f)))
            }
            bx += bs * 1.3f
        }
    }

    private fun lukisMuzik(c: Canvas, k: RectF, aktif: Boolean): Boolean {
        val pd = 16f * ss

        // mod video YouTube
        if (video) {
            kotakVideo.set(k)
            if (lajuTampil >= 8f) {
                label(c, k, "YouTube")
                tulis(c, tr("Video dijeda semasa kereta bergerak", "Video paused while driving"), k.centerX(), k.centerY() - 10f * ss,
                    muat(tr("Video dijeda semasa kereta bergerak", "Video paused while driving"), k.width() - 2 * pd, 15f * ss, tfTebal), p.teks, tfTebal, Paint.Align.CENTER)
                tulis(c, tr("Berhenti untuk sambung menonton", "Stop the car to keep watching"), k.centerX(), k.centerY() + 14f * ss, 12f * ss, p.teks2, jajar = Paint.Align.CENTER)
            } else if (!aktif || ubah) {
                label(c, k, "YouTube")
                lukisLogoYt(c, k.centerX(), k.centerY(), min(k.width(), k.height()) * 0.25f)
            }
            if (aktif) {
                kot.set(k.right - 40f * ss, k.top + 6f * ss, k.right - 8f * ss, k.top + 38f * ss)
                if (lajuTampil >= 8f || ubah) {
                    c.drawCircle(kot.centerX(), kot.centerY(), 14f * ss, isi(p.trek))
                    tulis(c, "✕", kot.centerX(), kot.centerY(), 14f * ss, p.teks, tfTebal, Paint.Align.CENTER)
                    tambahZon(kot, { video = false })
                }
            }
            return true
        }

        val mc = muzik
        val meta = mc?.metadata
        val seni: Bitmap? = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val adaSeni = seni != null && !seni.isRecycled && seni.width > 0 && seni.height > 0

        c.save()
        lt.rewind()
        lt.addRoundRect(k, jejari, jejari, Path.Direction.CW)
        c.clipPath(lt)
        if (adaSeni) lukisSeni(c, k, seni!!)
        else lukisNota(c, k.right - k.width() * 0.2f, k.centerY() - k.height() * 0.05f, k.height() * 0.32f, rgb(p.aksen, 0.18f))
        c.restore()

        val t1 = if (adaSeni) rgb(0xFFFFFF) else p.teks
        val t2 = if (adaSeni) rgb(0xFFFFFF, 0.7f) else p.teks2
        val app = namaApp(mc?.packageName)
        label(c, k, if (app != null) JenisWidget.MUZIK.nama + " · " + app else JenisWidget.MUZIK.nama, t2)

        // butang kecil: equalizer dan YouTube
        val bh = 26f * ss
        kot.set(k.right - pd - bh, k.top + 8f * ss, k.right - pd, k.top + 8f * ss + bh)
        c.drawRoundRect(kot, bh * 0.3f, bh * 0.3f, isi(if (adaSeni) rgb(0xFFFFFF, 0.14f) else p.trek))
        val ke = RectF(kot.left + bh * 0.25f, kot.top + bh * 0.25f, kot.right - bh * 0.25f, kot.bottom - bh * 0.25f)
        barEq(c, ke, rgb(p.aksen), main(mc))
        if (aktif) tambahZon(kot, { act.bukaEq() })
        val yw = bh * 1.5f
        kot.set(k.right - pd - bh - 8f * ss - yw, k.top + 8f * ss, k.right - pd - bh - 8f * ss, k.top + 8f * ss + bh)
        c.drawRoundRect(kot, bh * 0.3f, bh * 0.3f, isi(rgb(0xFF0033)))
        lt.rewind()
        lt.moveTo(kot.centerX() - bh * 0.16f, kot.centerY() - bh * 0.22f)
        lt.lineTo(kot.centerX() + bh * 0.22f, kot.centerY())
        lt.lineTo(kot.centerX() - bh * 0.16f, kot.centerY() + bh * 0.22f)
        lt.close()
        c.drawPath(lt, isi(rgb(0xFFFFFF)))
        if (aktif) tambahZon(kot, { video = true })

        val lebarTks = k.width() * 0.66f
        val kh = k.height()
        val tajuk: String
        val artis: String
        when {
            !adaAkses() -> {
                tajuk = tr("Paparkan lagu di sini", "Show your music here")
                artis = tr("Tekan untuk beri akses notifikasi", "Tap to allow notification access")
            }
            mc == null -> {
                tajuk = tr("Tiada lagu dimainkan", "Nothing playing")
                artis = tr("Tekan untuk buka app muzik", "Tap to open a music app")
            }
            else -> {
                tajuk = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                    ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: tr("Tanpa tajuk", "Untitled")
                artis = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                    ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
            }
        }
        val st = min(kh * 0.12f, 30f * ss)
        tulis(c, potong(tajuk, lebarTks, st, tfTebal), k.left + pd, k.top + kh * 0.3f, st, t1, tfTebal)
        tulis(c, potong(artis, lebarTks, st * 0.55f, tfSedang), k.left + pd, k.top + kh * 0.3f + st * 1.05f, st * 0.55f, t2)

        if (mc == null) return false

        // bar kemajuan
        val ps = mc.playbackState
        val tempoh = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val bs = min(kh * 0.2f, min(k.width() * 0.14f, 52f * ss))
        if (ps != null && tempoh > 0L) {
            var kedudukan = ps.position
            if (ps.state == PlaybackState.STATE_PLAYING && ps.lastPositionUpdateTime > 0L) {
                kedudukan += ((SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime) * ps.playbackSpeed).toLong()
            }
            val f = (kedudukan.toFloat() / tempoh).coerceIn(0f, 1f)
            val py = k.bottom - 16f * ss - bs * 1.15f - 14f * ss
            val pl = k.left + pd
            val pr = k.right - pd
            c.drawLine(pl, py, pr, py, gar(if (adaSeni) rgb(0xFFFFFF, 0.18f) else p.trek, 3f * ss))
            c.drawLine(pl, py, pl + (pr - pl) * f, py, gar(rgb(p.aksen), 3f * ss))
            c.drawCircle(pl + (pr - pl) * f, py, 5f * ss, isi(t1))
            val sisa = max(0L, tempoh - kedudukan) / 1000L
            tulis(c, "-${sisa / 60}:${dua((sisa % 60).toInt())}", pr, py - 12f * ss, 11f * ss, t2, jajar = Paint.Align.RIGHT)
        }
        butangMedia(c, k, mc, aktif, adaSeni)
        return false
    }

    private fun lukisLogoYt(c: Canvas, cx: Float, cy: Float, s: Float) {
        kot.set(cx - s, cy - s * 0.7f, cx + s, cy + s * 0.7f)
        c.drawRoundRect(kot, s * 0.35f, s * 0.35f, isi(rgb(0xFF0033)))
        lt.rewind()
        lt.moveTo(cx - s * 0.3f, cy - s * 0.38f)
        lt.lineTo(cx + s * 0.42f, cy)
        lt.lineTo(cx - s * 0.3f, cy + s * 0.38f)
        lt.close()
        c.drawPath(lt, isi(rgb(0xFFFFFF)))
    }

    // ----- Radio -----
    private fun lukisIkonRadio(c: Canvas, cx: Float, cy: Float, s: Float, warna: Int) {
        kot.set(cx - s, cy - s * 0.55f, cx + s, cy + s * 0.75f)
        c.drawRoundRect(kot, s * 0.18f, s * 0.18f, gar(warna, s * 0.1f))
        c.drawLine(cx - s * 0.7f, cy - s * 0.55f, cx + s * 0.55f, cy - s * 1.05f, gar(warna, s * 0.1f))
        c.drawCircle(cx + s * 0.45f, cy + s * 0.1f, s * 0.32f, gar(warna, s * 0.1f))
        for (i in 0 until 3) {
            val y = cy - s * 0.15f + i * s * 0.25f
            c.drawLine(cx - s * 0.7f, y, cx - s * 0.1f, y, gar(warna, s * 0.08f))
        }
    }

    private fun lukisRadio(c: Canvas, k: RectF, aktif: Boolean) {
        val pd = 16f * ss
        val mc = radio
        val app = namaApp(appRadio)
        label(c, k, if (app != null) "Radio · $app" else "Radio")
        val u = min(k.width(), k.height())
        if (mc == null) {
            lukisIkonRadio(c, k.right - u * 0.3f, k.centerY(), u * 0.16f, rgb(p.aksen, 0.35f))
            val t = if (appRadio.isEmpty()) tr("Pilih app radio", "Choose radio app") else "FM / AM"
            val s = if (appRadio.isEmpty()) tr("Tekan untuk pilih", "Tap to choose")
            else if (!adaAkses()) tr("Tekan untuk buka radio", "Tap to open radio") else tr("Tekan untuk buka radio", "Tap to open radio")
            tulis(c, t, k.left + pd, k.top + k.height() * 0.42f, min(k.height() * 0.14f, 28f * ss), p.teks, tfTebal)
            tulis(c, potong(s, k.width() * 0.6f, 12f * ss, tfSedang), k.left + pd, k.top + k.height() * 0.42f + 26f * ss, 12f * ss, p.teks2)
            return
        }
        val meta = mc.metadata
        val stesen = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: "Radio"
        val lagi = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        lukisIkonRadio(c, k.right - u * 0.25f, k.top + k.height() * 0.42f, u * 0.12f, rgb(p.aksen, 0.4f))
        val lebarT = k.width() * 0.62f
        val sz = muat(stesen, lebarT, min(k.height() * 0.16f, 34f * ss), tfTebal)
        tulis(c, stesen, k.left + pd, k.top + k.height() * 0.34f, sz, p.teks, tfTebal)
        tulis(c, potong(lagi, lebarT, 12f * ss, tfSedang), k.left + pd, k.top + k.height() * 0.34f + sz * 0.6f + 12f * ss, 12f * ss, p.teks2)
        if (main(mc)) barEq(c, RectF(k.right - pd - 22f * ss, k.top + 8f * ss, k.right - pd, k.top + 26f * ss), rgb(p.aksen), true)
        butangMedia(c, k, mc, aktif, false)
    }

    // ----- Penyelenggaraan -----
    private fun lukisServis(c: Canvas, k: RectF) {
        label(c, k, JenisWidget.SERVIS.nama)
        val pd = 16f * ss
        tulis(c, "%,d km".format(Locale.US, odoKm), k.right - pd, k.top + 18f * ss, 11f * ss, p.teks3, jajar = Paint.Align.RIGHT)
        val kini = System.currentTimeMillis()
        val odo = odoKm
        val senarai = servis.sortedByDescending { if (it.ditetapkan) it.guna(odo, kini) else -1f }
        val baris = 40f * ss
        val muatN = max(1, ((k.height() - 44f * ss) / baris).toInt())
        var y = k.top + 40f * ss
        for (s in senarai.take(muatN)) {
            val f = if (s.ditetapkan) s.guna(odo, kini) else 0f
            val wn = when {
                !s.ditetapkan -> p.teks3
                f >= 1f -> rgb(MERAH)
                f >= 0.85f -> rgb(KUNING)
                else -> rgb(HIJAU)
            }
            val baki = s.teksBaki(odo, kini)
            val bw = lebarTeks(baki, 11f * ss, tfSedang)
            tulis(c, potong(s.nama, k.width() - 2 * pd - bw - 8f * ss, 13f * ss, tfSedang), k.left + pd, y + 8f * ss, 13f * ss, p.teks)
            tulis(c, baki, k.right - pd, y + 8f * ss, 11f * ss, wn, jajar = Paint.Align.RIGHT)
            val by = y + 24f * ss
            c.drawLine(k.left + pd, by, k.right - pd, by, gar(p.trek, 4f * ss))
            if (s.ditetapkan) c.drawLine(k.left + pd, by, k.left + pd + (k.width() - 2 * pd) * f.coerceIn(0.02f, 1f), by, gar(wn, 4f * ss))
            y += baris
        }
    }

    // ----- Bateri / RAM -----
    private fun lukisSistem(c: Canvas, k: RectF) {
        val pd = 18f * ss
        val kh = k.height()
        val nilai: Int
        val warnaBar: Int
        if (tiadaBateri) {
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
            label(c, k, tr("Memori", "Memory"))
            nilai = ramGuna
            val gb = if (ramJumlahGb > 0f) String.format(Locale.US, " / %.1f GB", ramJumlahGb) else ""
            tulis(c, tr("RAM DIGUNA", "RAM USED") + gb, k.left + pd, k.top + kh * 0.58f, 11f * ss, p.teks2)
            warnaBar = when {
                ramGuna < 70 -> HIJAU
                ramGuna < 85 -> KUNING
                else -> MERAH
            }
        } else {
            label(c, k, tr("Bateri", "Battery"))
            nilai = bateri
            tulis(c, if (mengecas) tr("SEDANG CAS", "CHARGING") else tr("GUNA BATERI", "ON BATTERY"), k.left + pd, k.top + kh * 0.58f, 11f * ss, p.teks2)
            warnaBar = when {
                mengecas || bateri > 30 -> HIJAU
                bateri > 15 -> KUNING
                else -> MERAH
            }
        }
        val teks = if (nilai < 0) "--%" else "$nilai%"
        tulis(c, teks, k.left + pd, k.top + kh * 0.38f, min(kh * 0.3f, k.width() * 0.28f), p.teks, tfTebal)
        val by = k.top + kh * 0.84f
        val bh = max(6f * ss, kh * 0.05f)
        val bl = k.left + pd
        val br = k.right - pd
        val sk = 10f * ss
        tulis(c, "0", bl, by - bh - sk, sk, p.teks3)
        tulis(c, "50", (bl + br) / 2f, by - bh - sk, sk, p.teks3, jajar = Paint.Align.CENTER)
        tulis(c, "100", br, by - bh - sk, sk, p.teks3, jajar = Paint.Align.RIGHT)
        kot.set(bl, by - bh / 2f, br, by + bh / 2f)
        c.drawRoundRect(kot, bh / 2f, bh / 2f, isi(p.trek))
        val f = max(0, nilai) / 100f
        if (f > 0f) {
            kot.set(bl, by - bh / 2f, bl + (br - bl) * f, by + bh / 2f)
            c.drawRoundRect(kot, bh / 2f, bh / 2f, isi(rgb(warnaBar)))
            c.drawCircle(kot.right, by, bh * 0.9f, isi(rgb(warnaBar)))
        }
    }

    // ----- Bar sisi -----
    private fun glif(c: Canvas, t: Int, x: Float, y: Float, s: Float, warna: Int) {
        when (t) {
            0 -> {
                lt.rewind()
                lt.moveTo(x, y - 0.42f * s)
                lt.lineTo(x + 0.3f * s, y + 0.36f * s)
                lt.lineTo(x, y + 0.17f * s)
                lt.lineTo(x - 0.3f * s, y + 0.36f * s)
                lt.close()
                c.drawPath(lt, isi(warna))
            }
            1 -> {
                lt.rewind()
                lt.moveTo(x, y + 0.44f * s)
                lt.cubicTo(x - 0.38f * s, y + 0.02f * s, x - 0.32f * s, y - 0.42f * s, x, y - 0.42f * s)
                lt.cubicTo(x + 0.32f * s, y - 0.42f * s, x + 0.38f * s, y + 0.02f * s, x, y + 0.44f * s)
                lt.close()
                c.drawPath(lt, isi(warna))
                c.drawCircle(x, y - 0.14f * s, 0.12f * s, isi(rgb(0x000000, 0.35f)))
            }
            2 -> lukisNota(c, x - 0.15f * s, y, 0.5f * s, warna)
            3 -> {
                val oy = y + 0.3f * s
                c.drawCircle(x, oy, 0.07f * s, isi(warna))
                for (jr in floatArrayOf(0.2f, 0.36f, 0.52f)) {
                    kot.set(x - jr * s, oy - jr * s, x + jr * s, oy + jr * s)
                    c.drawArc(kot, 225f, 90f, false, gar(warna, 0.07f * s, true))
                }
            }
            4 -> {
                lt.rewind()
                lt.moveTo(x - 0.2f * s, y - 0.2f * s)
                lt.lineTo(x + 0.2f * s, y + 0.2f * s)
                lt.lineTo(x, y + 0.4f * s)
                lt.lineTo(x, y - 0.4f * s)
                lt.lineTo(x + 0.2f * s, y - 0.2f * s)
                lt.lineTo(x - 0.2f * s, y + 0.2f * s)
                c.drawPath(lt, gar(warna, 0.075f * s, true))
            }
            else -> {
                val g = s * 0.14f
                for (a in 0 until 3) for (b in 0 until 3) {
                    val gx = x - g * 1.6f + a * g * 1.1f
                    val gy = y - g * 1.6f + b * g * 1.1f
                    c.drawRoundRect(gx, gy, gx + g * 0.85f, gy + g * 0.85f, g * 0.3f, g * 0.3f, isi(warna))
                }
            }
        }
    }

    private fun lukisGear(c: Canvas, cx: Float, cy: Float, r: Float, warna: Int) {
        for (i in 0 until 8) {
            c.save()
            c.rotate(i * 45f, cx, cy)
            c.drawRoundRect(cx - r * 0.17f, cy - r, cx + r * 0.17f, cy - r * 0.6f, r * 0.06f, r * 0.06f, isi(warna))
            c.restore()
        }
        c.drawCircle(cx, cy, r * 0.72f, isi(warna))
        c.drawCircle(cx, cy, r * 0.3f, isi(p.sisi or (0xFF shl 24)))
    }

    private fun lukisSisi(c: Canvas) {
        val k = sisi
        val r = k.width() * 0.35f
        c.drawRoundRect(k, r, r, isi(p.sisi))
        c.drawRoundRect(k, r, r, gar(p.garisPanel, 1.2f * ss))
        val cx = k.centerX()
        tulis(c, jamKecil, cx, k.top + k.height() * 0.05f, muat("12:00", k.width() * 0.8f, k.width() * 0.26f, tfTebal), p.teks, tfTebal, Paint.Align.CENTER)
        if (!tiadaBateri) {
            val bw = k.width() * 0.3f
            val bh = bw * 0.48f
            val by = k.top + k.height() * 0.09f
            kot.set(cx - bw / 2f, by - bh / 2f, cx + bw / 2f, by + bh / 2f)
            c.drawRoundRect(kot, bh * 0.25f, bh * 0.25f, gar(p.teks2, 1.4f * ss))
            val f = max(0, bateri) / 100f
            if (f > 0f) {
                val i = 2.5f * ss
                c.drawRoundRect(kot.left + i, kot.top + i, kot.left + i + (kot.width() - 2 * i) * f, kot.bottom - i, 1.5f * ss, 1.5f * ss,
                    isi(rgb(if (mengecas || bateri > 15) HIJAU else MERAH)))
            }
        }
        // butang tetapan
        lukisGear(c, butTetapan.centerX(), butTetapan.centerY(), butTetapan.width() * 0.36f, p.teks2)
        tambahZon(butTetapan, { act.bukaTetapan(null) })
        sorot(c, butTetapan, butTetapan.width() / 2f)

        for (i in 0 until 6) {
            val s = slot[i]
            val rr = s.width() * 0.3f
            if (i == 5) {
                c.drawRoundRect(s, rr, rr, isiG(lin(0f, s.top, 0f, s.bottom, 0f to rgb(p.aksen), 1f to p.aksenGelap)))
                glif(c, 5, s.centerX(), s.centerY(), s.width(), rgb(0xFFFFFF))
            } else {
                val d = ikon.getOrNull(i)
                // bekas ikon (squircle) supaya semua ikon nampak seragam
                c.drawRoundRect(s.left, s.top + 2f * ss, s.right, s.bottom + 2f * ss, rr, rr, isi(p.bayang))
                c.drawRoundRect(s, rr, rr, isiG(lin(0f, s.top, 0f, s.bottom, 0f to p.kad1, 1f to p.kad3)))
                c.drawRoundRect(s, rr, rr, gar(p.garisPanel, 1.2f * ss))
                if (d != null) {
                    val m = s.width() * 0.13f
                    d.setBounds(Math.round(s.left + m), Math.round(s.top + m), Math.round(s.right - m), Math.round(s.bottom - m))
                    d.draw(c)
                } else {
                    glif(c, i, s.centerX(), s.centerY(), s.width() * 0.85f, rgb(p.aksen))
                }
            }
            tambahZon(s, { act.ketikSlot(i, false) }, { act.ketikSlot(i, true) })
            if (ditekan?.k == s) {
                kot.set(s.left - 4f * ss, s.top - 4f * ss, s.right + 4f * ss, s.bottom + 4f * ss)
                c.drawRoundRect(kot, rr * 1.1f, rr * 1.1f, isi(p.sorot))
            }
        }
    }

    // untuk ujian/pratonton
    internal fun pasangUntukUjian(l: Double, g: Double, kelajuan: Float, a: Float) {
        lat = l
        lon = g
        adaLokasi = true
        laju = kelajuan
        lajuTampil = kelajuan
        masaGps = SystemClock.uptimeMillis()
        arah = a
        arahTampil = a
    }
}
