package com.emy.tv

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Matrix
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class App(val pakej: String, val label: String, val ikon: Bitmap, val penuh: Boolean, val banner: Bitmap? = null) {
    val kunciGrid = "g$pakej"
    val kunciDok = "d$pakej"
    var pendek: String = label
}

class Pilihan(val teks: String, val tf: Typeface? = null, val buat: () -> Unit)

// Spring kecil untuk gerakan "cecair" yang melantun sedikit.
private class Pegas(var x: Float = 0f) {
    var v = 0f
    fun langkah(sasaran: Float, dt: Float, k: Float = 230f, d: Float = 24f): Boolean {
        var t = dt
        while (t > 0f) {
            val h = min(t, 1f / 240f)
            val a = k * (sasaran - x) - d * v
            v += a * h
            x += v * h
            t -= h
        }
        val siap = abs(sasaran - x) < 0.05f && abs(v) < 0.5f
        if (siap) { x = sasaran; v = 0f }
        return !siap
    }

    fun lompat(n: Float) { x = n; v = 0f }
}

class Skrin(private val act: MainActivity) : View(act) {

    companion object {
        const val KOL = 7
        const val BARIS = 2
        const val SEHALAMAN = KOL * BARIS
        const val GRID_X = 96f
        const val GRID_W = 1728f
        const val SEL_W = GRID_W / KOL
        const val IKON = 136f
        const val GRID_Y = 300f
        const val BARIS_H = 214f
        const val DOK_IKON = 116f
        const val DOK_JARAK = 34f
        const val DOK_PAD = 30f
        const val DOK_TENGAH = 930f
        const val DOK_H = 166f
        const val TITIK_Y = 752f
        const val FOKUS = 1.16f
        const val ATAS_Y = 150f
        const val ATAS_R = 46f
        const val M_IKON = 52f
        const val LOMPAT_MS = 900L
        const val TEMA_NEON = 1
        const val KEGEMARAN = 6
        const val KATA_MS = 30_000L
        const val TEMA_PANGGUNG = 2
        const val RAK_X0 = 110f
        const val RAK_Y = 826f
        const val BANNER_W = 300f
        const val BANNER_H = 169f
        const val BANNER_JARAK = 30f
        const val PANEL_X = 1124f
        const val PANEL_Y = 146f
        const val TILE_W = 309f
        const val TILE_H = 112f
        const val PANEL_N = 9
        const val MAIN_X = 110f
        const val MAIN_Y = 560f
        const val TEMA_CUACA = 3
        const val TEMA_SOROTAN = 4
        const val SOR_IK = 124f
        const val SOR_JARAK = 40f
        const val SOR_Y = 868f
        const val DOKC_X0 = 124f
        const val DOKC_Y = 897f
        const val PIL_W = 230f
        const val PIL_H = 96f
        const val PIL_JARAK = 20f
        const val PIL_X = 1440f
        const val OREN = 0xFFFF9F1C.toInt()
        const val BARIS_X0 = 110f
        const val BARIS_Y = 610f
        const val KAD_W = 220f
        const val KAD_H = 250f
        const val KAD_JARAK = 34f
        const val MENU_MAKS = 12
    }

    // ===== Data =====
    private var apps: List<App> = emptyList()
    private var dok: List<App> = emptyList()
    private var sudahMuat = false

    // ===== Wallpaper & kaca =====
    private val kaca = Kaca()
    private var wall: Bitmap? = null
    private var wallLama: Bitmap? = null
    private var tukarMula = 0L
    private var cerah = false

    // ===== Fokus =====
    private var zon = 2 // 0 = butang atas, 1 = grid app, 2 = dok
    private var fAtas = 1
    private var fGrid = 0
    private var fDok = 0
    private var halaman = 0
    private val halamanX = Pegas()
    private val lx = Pegas()
    private val ly = Pegas()
    private val lw = Pegas()
    private val lh = Pegas()
    private val lr = Pegas()
    private var lensaSedia = false
    private var adaFokus = false
    private val skala = HashMap<String, Float>()
    private var masuk = 1f
    private var masaLepas = 0L
    private var tekanMasa = 0L
    private var tekanLama = false

    // ===== Menu =====
    private var menu: List<Pilihan>? = null
    private var menuPapar: List<Pilihan>? = null
    private var menuTajuk = ""
    private var menuIdx = 0
    private var menuMula = 0 // item pertama yang kelihatan (menu boleh skrol)
    private var menuT = 0f
    private var menuAtas = false
    private val menuK = RectF()
    private val menuSel = Pegas()

    // ===== Jam =====
    private var teksMasa = ""
    private var teksTarikh = ""
    private var teksSalam = ""
    private var siang = true

    // ===== Waktu solat =====
    private var waktuSolat = IntArray(6)
    private var solatSeterus = 0
    private var teksBaki = ""
    private var namaLokasi = ""

    // ===== Alat lukis =====
    private var s = 1f
    private var ox = 0f
    private var oy = 0f
    private val path = Path()
    private val path2 = Path()
    private val k = RectF()
    private val k2 = RectF()
    private val pBmp = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val pTeks = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val pLabel = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val pGlif = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pBayang = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pIsi = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pGaris = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var tfNipis: Typeface = Huruf.nipis()
    private var tfSedang: Typeface = Huruf.sedang()
    private var tfBiasa: Typeface = Huruf.biasa()

    // ===== Animasi ikon & screensaver =====
    var animIkon = true
    private var masukMs = 0L
    private val rehat = Rehat(Galeri(act))
    private var perluHenti = false
    private var namaRadio: String? = null
    private var radioMemuat = false
    private var media: Media? = null
    private var besar = false // paparan "Sedang dimainkan" penuh
    private var teksRangkaian: String? = null
    private var jaringanMs = 0L

    // Butang atas dari kiri ke kanan: radio (2), wallpaper (0), tetapan (1).
    // Tema Neon tiada butang wallpaper (latarnya tetap).
    private val urutanAtas get() = when (tema) {
        TEMA_NEON -> intArrayOf(2, 1)
        TEMA_PANGGUNG -> intArrayOf(0, 1, 2, 3) // Kedai, Wi‑Fi, Pusat kawalan, Tetapan
        TEMA_CUACA -> intArrayOf(2, 0, 1) // media (radio), cuaca, tetapan
        TEMA_SOROTAN -> intArrayOf(1)
        else -> intArrayOf(2, 0, 1)
    }

    // ===== Tema Neon malam: satu baris kad app, ucapan besar, butang "Sambung" =====
    var tema = 0
        private set
    private var baris: List<App> = emptyList()
    private var fBaris = 0
    private val barisX = Pegas()
    private var barisSasar = 0f
    private val pillK = RectF()

    // ===== Animasi Neon: cahaya bernafas, titik cahaya berlari, latar bergerak =====
    private val cahaya = HashMap<String, Bitmap>()
    private val pCahaya = Paint(Paint.FILTER_BITMAP_FLAG)
    private val kCahaya = RectF()
    private val matGel = Matrix()
    private val pGel = Paint(Paint.ANTI_ALIAS_FLAG)
    private class Gelembung(val grad: RadialGradient, val r: Float, val sx: Float, val sy: Float, val fasa: Float)
    private val gelembung = listOf(
        Gelembung(RadialGradient(0f, 0f, 720f, intArrayOf(alfa(0xFF3D5AFE.toInt(), 0.30f), alfa(0xFF3D5AFE.toInt(), 0f)), null, Shader.TileMode.CLAMP), 720f, 0.050f, 0.037f, 0f),
        Gelembung(RadialGradient(0f, 0f, 620f, intArrayOf(alfa(0xFF8E44FF.toInt(), 0.20f), alfa(0xFF8E44FF.toInt(), 0f)), null, Shader.TileMode.CLAMP), 620f, 0.031f, 0.046f, 2.1f),
        Gelembung(RadialGradient(0f, 0f, 520f, intArrayOf(alfa(OREN, 0.11f), alfa(OREN, 0f)), null, Shader.TileMode.CLAMP), 520f, 0.041f, 0.029f, 4.2f),
    )

    /** Cahaya lembut (kabur) sekeliling segi empat bulat, dilukis sekali dan disimpan. */
    private fun bitmapCahaya(w: Float, h: Float, r: Float, warna: Int = OREN): Bitmap? {
        val kunci = "${w.toInt()}x${h.toInt()}x$warna"
        cahaya[kunci]?.let { return it }
        val pad = 70f
        val b = runCatching { Bitmap.createBitmap((w + pad * 2).toInt(), (h + pad * 2).toInt(), Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = warna; maskFilter = BlurMaskFilter(34f, BlurMaskFilter.Blur.NORMAL) }
        Canvas(b).drawRoundRect(pad, pad, pad + w, pad + h, r, r, p)
        cahaya[kunci] = b
        return b
    }

    private fun denyut(kini: Long): Float =
        if (animIkon) 0.62f + 0.38f * sin((kini % 600_000L) / 1000f * 2.6f) else 0.85f

    /** Cahaya oren bernafas di BELAKANG kad (lukis sebelum isi kad). */
    private fun lukisCahayaBelakang(c: Canvas, kotak: RectF, r: Float, kini: Long) {
        bitmapCahaya(kotak.width(), kotak.height(), r)?.let { b ->
            kCahaya.set(kotak.left - 70f, kotak.top - 70f, kotak.right + 70f, kotak.bottom + 70f)
            pCahaya.alpha = (255 * 0.9f * denyut(kini)).toInt()
            c.drawBitmap(b, null, kCahaya, pCahaya)
        }
    }

    /** Bingkai lampu neon oren (lukis selepas isi kad). */
    private fun lukisBingkaiLari(c: Canvas, kotak: RectF, r: Float, tebal: Float, kini: Long) {
        // Lampu neon: tiub oren terang dengan teras putih nipis (tiada jalur berlari)
        pGaris.color = OREN
        pGaris.strokeWidth = tebal + 1f
        c.drawRoundRect(kotak, r, r, pGaris)
        pGaris.color = alfa(0xFFFFE9C9.toInt(), 0.55f + 0.35f * denyut(kini))
        pGaris.strokeWidth = 1.6f
        c.drawRoundRect(kotak, r, r, pGaris)
    }

    /** Cahaya lembut biru, ungu dan oren yang bergerak perlahan di latar. */
    private fun lukisNeonGerak(c: Canvas) {
        if (!animIkon) return
        val t = (SystemClock.uptimeMillis() % 3_600_000L) / 1000f
        for (g in gelembung) {
            val x = LEBAR * (0.5f + 0.42f * sin(t * g.sx + g.fasa))
            val y = TINGGI * (0.5f + 0.38f * sin(t * g.sy + g.fasa * 1.7f))
            matGel.setTranslate(x, y)
            g.grad.setLocalMatrix(matGel)
            pGel.shader = g.grad
            c.drawCircle(x, y, g.r, pGel)
        }
    }

    // Laci "Semua app": grid penuh semua app dalam tema Neon (Back untuk kembali)
    private var laci = false
    /** Tema Neon dengan baris kegemaran (bukan laci). */
    private val modBaris get() = temaBaris && !laci
    /** Tema yang guna baris kegemaran + laci (Neon dan Panggung). */
    private val temaBaris get() = tema == TEMA_NEON || tema == TEMA_PANGGUNG || tema == TEMA_CUACA || tema == TEMA_SOROTAN

    // ===== Tema Cuaca: langit ikut cuaca sebenar & waktu, bar widget, dok =====
    private var kodCuaca: Int? = null
    private var suhu: Float? = null
    private var cuacaManual = -1
    private var barT = 0f
    private var rangkaian: String? = null
    private var rangkaianMs = 0L

    fun setCuaca(kod: Int, s: Float) { kodCuaca = kod; suhu = s; invalidate() }
    fun setCuacaManual(i: Int) { cuacaManual = i; invalidate() }
    private var masaManual = -1
    fun setMasaManual(i: Int) { masaManual = i; invalidate() }

    private fun keadaan(): Langit.Keadaan =
        if (cuacaManual in Langit.Keadaan.entries.indices) Langit.Keadaan.entries[cuacaManual] else Langit.keadaanDariKod(kodCuaca)

    /** Siang / senja / malam berdasarkan waktu Syuruk dan Maghrib hari ini. */
    private fun masaLangit(): Langit.Masa {
        if (masaManual in Langit.Masa.entries.indices) return Langit.Masa.entries[masaManual]
        val kal = Solat.kalendar()
        val kini = kal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + kal.get(java.util.Calendar.MINUTE)
        val syuruk = waktuSolat[1]
        val maghrib = waktuSolat[4]
        if (syuruk == 0 && maghrib == 0) return Langit.Masa.SIANG
        return when {
            kini in (syuruk - 40)..(syuruk + 40) -> Langit.Masa.SENJA
            kini in (maghrib - 50)..(maghrib + 25) -> Langit.Masa.SENJA
            kini > maghrib + 25 || kini < syuruk - 40 -> Langit.Masa.MALAM
            else -> Langit.Masa.SIANG
        }
    }

    // ===== Tema Panggung: pemandangan besar, rak banner, widget radio, pusat kawalan =====
    private var panel = false
    private var fPanel = 0
    private var fMain = 1
    private var zonSebelumPanel = 1
    private val pBanner = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val pathBanner = Path()
    private val kWall = RectF()

    private fun radioJalan() = namaRadio != null
    private var infoPanel = ""
    private var audioPanel: String? = null

    /** Apa yang sedang dimainkan: radio Emy didahulukan, kemudian app lain. */
    private fun mediaKini(): Media? {
        val n = namaRadio ?: return media
        return Media(n, if (radioMemuat) B.t("Menyambung…", "Connecting…") else B.t("Radio langsung", "Live radio"), "",
            null, 0xFFE0457B.toInt(), true, 0, 0, 0, 1f, "Radio Emy", null)
    }

    private fun adaMain() = mediaKini() != null

    private fun kawalMain(i: Int) {
        if (radioJalan()) when (i) { 0 -> act.radioLangkau(-1); 1 -> act.togolRadio(); else -> act.radioLangkau(1) }
        else act.mediaKawal(i)
    }

    private fun dengar() {
        val m = mediaKini() ?: return
        if (!besar) { besar = true; zon = 4; fMain = 1; invalidate(); return }
        if (m.pakej != null) act.bukaPakej(m.pakej) else menuRadio()
    }

    fun setMedia(m: Media?) {
        media = m
        if (!adaMain()) { besar = false; if (zon == 4) zon = 1 }
        invalidate()
    }

    private fun teksJaringan(): String {
        val kini = SystemClock.uptimeMillis()
        if (kini - jaringanMs > 5000) { jaringanMs = kini; teksRangkaian = act.jenisRangkaian() }
        return teksRangkaian ?: B.t("Tiada rangkaian", "No network")
    }

    private fun bukaPanel() {
        zonSebelumPanel = if (zon == 5) 1 else zon
        infoPanel = act.infoStoran()
        audioPanel = act.perantiAudio().lastOrNull { it.second }?.first
        panel = true
        zon = 5
        fPanel = 0
        invalidate()
    }

    private fun tutupPanel() {
        panel = false
        zon = 0
        invalidate()
    }
    /** Bilangan kad dalam baris: kegemaran + kad "Semua app". */
    private val bilKad get() = baris.size + 1

    private fun bukaLaci() {
        laci = true
        zon = 1
        fGrid = 0
        halaman = 0
        halamanX.lompat(0f)
        lensaSedia = false
        invalidate()
    }

    private fun tutupLaci() {
        laci = false
        zon = 1
        fBaris = baris.size // kembali ke kad "Semua app"
        lensaSedia = false
        invalidate()
    }

    fun setTema(t: Int) {
        tema = t
        if (t != 0 && zon == 2) zon = 1
        if (zon == 3 || zon == 4 || zon == 5) zon = 1
        laci = false
        panel = false
        besar = false
        if (t != 0) { fAtas = 1; zon = 1; fBaris = 0 }
        latarKotor = true
        lensaSedia = false
        invalidate()
    }

    private fun appTerakhir(): App? = act.pakejTerakhir()?.let { p -> apps.firstOrNull { it.pakej == p } }

    /** App yang sedang difokus (grid atau baris Neon). */
    private fun appFokus(): App? = if (modBaris) baris.getOrNull(fBaris) else apps.getOrNull(fGrid)

    fun setRadio(nama: String?, memuat: Boolean) {
        namaRadio = nama
        radioMemuat = memuat
        if (!adaMain()) { besar = false; if (zon == 4) zon = 1 }
        invalidate()
    }
    private var rehatT = 0f
    private var rehatSasar = 0f
    private var rehatMuzik = false
    private var telanUp = false
    private var kunciLepas: String? = null
    private var fokusMs = 0L

    // ===== Cache lukisan (supaya lancar di TV 4K) =====
    // Bahagian yang jarang berubah dilukis sekali ke bitmap, kemudian hanya disalin setiap bingkai.
    private var latar: Bitmap? = null
    private var latarKotor = true
    private var tandaLatar = ""
    private val cacheIkon = HashMap<String, Bitmap>()
    private val pCache = Paint(Paint.FILTER_BITMAP_FLAG)
    private val kCache = RectF()
    private val pathCache = Path()

    private fun kotorSemua() {
        latarKotor = true
        cacheIkon.clear()
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        pLabel.typeface = tfSedang
        pLabel.textSize = 24f
        pLabel.textAlign = Paint.Align.CENTER
        kemasJam()
    }

    // ================= API untuk MainActivity =================

    fun setWallpaper(w: Bitmap, kabur: Bitmap, cerah: Boolean) {
        val pertama = wall == null
        wallLama = wall
        wall = w
        kaca.tetapkan(kabur)
        kaca.cerah = cerah
        this.cerah = cerah
        kotorSemua()
        tukarMula = System.currentTimeMillis()
        if (pertama) mulaMasuk()
        invalidate()
    }

    fun setApps(a: List<App>, d: List<App>) {
        val pg = apps.getOrNull(fGrid)?.pakej
        val pd = dok.getOrNull(fDok)?.pakej
        apps = a
        dok = d
        sudahMuat = true
        val pb = baris.getOrNull(fBaris)?.pakej
        val dalamDok = d.map { it.pakej }.toSet()
        // 6 kegemaran: app dalam dok dahulu, dipenuhkan dengan app lain jika kurang
        baris = (d + a.filter { it.pakej !in dalamDok }).take(KEGEMARAN)
        fBaris = baris.indexOfFirst { it.pakej == pb }.takeIf { it >= 0 } ?: fBaris.coerceIn(0, baris.size)
        kotorSemua()
        for (app in a) app.pendek = TextUtils.ellipsize(app.label, pLabel, SEL_W - 24f, TextUtils.TruncateAt.END).toString()
        fGrid = a.indexOfFirst { it.pakej == pg }.takeIf { it >= 0 } ?: fGrid.coerceIn(0, max(0, a.size - 1))
        fDok = d.indexOfFirst { it.pakej == pd }.takeIf { it >= 0 } ?: fDok.coerceIn(0, max(0, d.size - 1))
        if (zon == 2 && dok.isEmpty()) zon = if (apps.isNotEmpty()) 1 else 0
        if (zon == 1 && apps.isEmpty()) zon = if (dok.isNotEmpty()) 2 else 0
        halaman = fGrid / SEHALAMAN
        invalidate()
    }

    fun setFont() {
        tfNipis = Huruf.nipis()
        tfSedang = Huruf.sedang()
        tfBiasa = Huruf.biasa()
        pLabel.typeface = tfSedang
        for (app in apps) app.pendek = TextUtils.ellipsize(app.label, pLabel, SEL_W - 24f, TextUtils.TruncateAt.END).toString()
        latarKotor = true
        invalidate()
    }

    fun setRehat(hidup: Boolean, muzik: Boolean = false, gambarSaya: Boolean = false) {
        if (hidup && rehatSasar < 1f) { rehat.mula(gambarSaya); tutupMenu() }
        if (!hidup && rehatSasar > 0f) perluHenti = true
        rehatSasar = if (hidup) 1f else 0f
        rehatMuzik = muzik
        masaLepas = 0L
        invalidate()
    }

    fun rehatAktif() = rehatSasar > 0f

    fun mulaMasuk() {
        masukMs = SystemClock.uptimeMillis()
        masuk = 0f
        masaLepas = 0L
        invalidate()
    }

    fun keHome() {
        tutupMenu()
        halaman = 0
        fGrid = 0
        fBaris = 0
        laci = false
        panel = false
        besar = false
        if (temaBaris) zon = 1
        else if (dok.isNotEmpty()) zon = 2 else if (apps.isNotEmpty()) zon = 1
        invalidate()
    }

    fun kemasJam() {
        val kini = Date()
        val f24 = DateFormat.is24HourFormat(context)
        teksMasa = SimpleDateFormat(if (f24) "HH:mm" else "h:mm", Locale.getDefault()).format(kini)
        teksTarikh = SimpleDateFormat("EEEE, d MMMM", B.locale).format(kini)
        val jam = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        teksSalam = when (jam) {
            in 5..11 -> B.t("Selamat pagi", "Good morning")
            in 12..13 -> B.t("Selamat tengah hari", "Good afternoon")
            in 14..18 -> B.t("Selamat petang", "Good evening")
            else -> B.t("Selamat malam", "Good night")
        }
        siang = jam in 7..18
        kiraSolat()
        semakLatar()
        invalidate()
    }

    private fun kiraSolat() {
        val lok = Solat.LOKASI[act.lokasiSolat().coerceIn(0, Solat.LOKASI.size - 1)]
        namaLokasi = lok.nama
        val kal = Solat.kalendar()
        waktuSolat = Solat.kira(lok, kal)
        val kini = kal.get(Calendar.HOUR_OF_DAY) * 60 + kal.get(Calendar.MINUTE)
        // Syuruk (indeks 1) bukan waktu solat, jadi tak dijadikan "seterusnya"
        val calon = listOf(0, 2, 3, 4, 5)
        val i = calon.firstOrNull { waktuSolat[it] > kini }
        solatSeterus = i ?: 0
        val baki = if (i != null) waktuSolat[i] - kini else waktuSolat[0] + 1440 - kini
        val j = baki / 60
        val m = baki % 60
        val nama = Solat.nama(solatSeterus)
        teksBaki = if (B.en) "$nama in " + (if (j > 0) "${j}h ${m}m" else "$m min")
        else "$nama dalam " + (if (j > 0) "${j}j ${m}m" else "$m minit")
    }

    private fun semakLatar() {
        val t = "$teksMasa|$teksTarikh|$teksSalam|$siang|$teksBaki|$namaLokasi|$solatSeterus|${B.en}|${Huruf.pilih}"
        if (t != tandaLatar) { tandaLatar = t; latarKotor = true }
    }

    fun kemasSolat() {
        kiraSolat()
        semakLatar()
        invalidate()
    }

    // ================= Kekunci remote =================

    private fun ok(kod: Int) = kod == KeyEvent.KEYCODE_DPAD_CENTER || kod == KeyEvent.KEYCODE_ENTER ||
        kod == KeyEvent.KEYCODE_NUMPAD_ENTER || kod == KeyEvent.KEYCODE_BUTTON_A

    override fun onKeyDown(kod: Int, e: KeyEvent): Boolean {
        act.aktiviti()
        if (rehatAktif()) {
            if (e.repeatCount == 0) act.hentiRehat()
            telanUp = true
            return true
        }
        if (ok(kod)) {
            if (e.repeatCount == 0) {
                e.startTracking()
                tekanLama = false
                tekanMasa = System.currentTimeMillis()
                invalidate()
            }
            return true
        }
        val m = menu
        if (m != null) {
            when (kod) {
                KeyEvent.KEYCODE_DPAD_UP -> { menuIdx = (menuIdx - 1).coerceAtLeast(0); skrolMenu(m.size) }
                KeyEvent.KEYCODE_DPAD_DOWN -> { menuIdx = (menuIdx + 1).coerceAtMost(m.size - 1); skrolMenu(m.size) }
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_MENU -> tutupMenu()
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {}
                else -> return super.onKeyDown(kod, e)
            }
            invalidate()
            return true
        }
        when (kod) {
            KeyEvent.KEYCODE_DPAD_LEFT -> gerak(-1, 0)
            KeyEvent.KEYCODE_DPAD_RIGHT -> gerak(1, 0)
            KeyEvent.KEYCODE_DPAD_UP -> gerak(0, -1)
            KeyEvent.KEYCODE_DPAD_DOWN -> gerak(0, 1)
            KeyEvent.KEYCODE_MENU -> bukaMenuFokus()
            KeyEvent.KEYCODE_BACK -> if (besar) { besar = false; invalidate() } else if (panel) tutupPanel() else if (laci) tutupLaci() else keHome()
            else -> return super.onKeyDown(kod, e)
        }
        return true
    }

    override fun onKeyLongPress(kod: Int, e: KeyEvent): Boolean {
        if (telanUp) return true
        if (ok(kod) && menu == null) {
            tekanLama = true
            bukaMenuFokus()
            return true
        }
        return super.onKeyLongPress(kod, e)
    }

    override fun onKeyUp(kod: Int, e: KeyEvent): Boolean {
        if (telanUp) { telanUp = false; tekanLama = false; return true }
        if (ok(kod)) {
            if (!tekanLama && !e.isCanceled) {
                if (menu != null) pilihMenu() else aktifkan()
            }
            tekanLama = false
            return true
        }
        return super.onKeyUp(kod, e)
    }

    // ================= Mouse / sentuhan =================

    private var tekanSentuh = 0L
    private var klikKanan = false

    private fun rekaX(x: Float) = (x - ox) / s
    private fun rekaY(y: Float) = (y - oy) / s

    private fun indeksFokus() = when (zon) { 0 -> fAtas; 1 -> if (modBaris) fBaris else fGrid; 3 -> 0; 4 -> fMain; 5 -> fPanel; else -> fDok }

    /** Item di bawah penunjuk: (zon, indeks), atau null. */
    private fun kenaPada(x: Float, y: Float): Pair<Int, Int>? {
        if (besar) {
            for (i in 0..3) { rectMain(i, k); k.inset(-8f, -8f); if (k.contains(x, y)) return 4 to i }
            return null
        }
        if (panel) {
            for (i in 0 until PANEL_N) { rectTile(i, k); if (k.contains(x, y)) return 5 to i }
            for (i in urutanAtas) { rectAtas(i, k); k.inset(-6f, -6f); if (k.contains(x, y)) return 0 to i }
            return null
        }
        if (tema == TEMA_CUACA && !laci) {
            if (barT > 0.5f) for (i in urutanAtas) { rectAtas(i, k); if (k.contains(x, y)) return 0 to i }
            else { k.set(PIL_X, 56f, LEBAR - 96f, 120f); if (k.contains(x, y)) return 0 to 1 }
            for (i in 0 until bilKad) { rectKad(i, k); if (k.contains(x, y)) return 1 to i }
            return null
        }
        if (tema == TEMA_SOROTAN && !laci) {
            rectAtas(1, k); k.inset(-8f, -8f); if (k.contains(x, y)) return 0 to 1
            for (i in 0 until bilKad) { rectKad(i, k); if (k.contains(x, y)) return 1 to i }
            if (x in SOR_KAD.left..SOR_KAD.right && y in SOR_KAD.top..SOR_KAD.bottom + 90f) return 1 to fBaris
            return null
        }
        if (tema == TEMA_PANGGUNG && !laci) {
            for (i in urutanAtas) { rectAtas(i, k); k.inset(-6f, -6f); if (k.contains(x, y)) return 0 to i }
            if (adaMain()) for (i in 0..3) { rectMain(i, k); k.inset(-6f, -6f); if (k.contains(x, y)) return 4 to i }
            for (i in 0 until bilKad) { rectKad(i, k); if (k.contains(x, y)) return 1 to i }
            return null
        }
        if (temaBaris && laci) {
            for (i in halaman * SEHALAMAN until min(apps.size, (halaman + 1) * SEHALAMAN)) {
                rectGrid(i, k); k.inset(-24f, -20f); k.bottom += 44f
                if (k.contains(x, y)) return 1 to i
            }
            return null
        }
        if (tema == TEMA_NEON) {
            for (i in urutanAtas) { rectAtas(i, k); k.inset(-8f, -8f); if (k.contains(x, y)) return 0 to i }
            if (appTerakhir() != null && pillK.contains(x, y)) return 3 to 0
            for (i in 0 until bilKad) { rectKad(i, k); if (k.contains(x, y)) return 1 to i }
            return null
        }
        for (i in 0..2) {
            rectAtas(i, k)
            if (k.contains(x, y)) return 0 to i
        }
        val n = apps.size
        for (i in halaman * SEHALAMAN until min(n, (halaman + 1) * SEHALAMAN)) {
            rectGrid(i, k)
            k.inset(-24f, -20f)
            k.bottom += 44f // termasuk nama app
            if (k.contains(x, y)) return 1 to i
        }
        for (i in dok.indices) {
            rectDok(i, k)
            k.inset(-16f, -16f)
            if (k.contains(x, y)) return 2 to i
        }
        return null
    }

    private fun menuPada(x: Float, y: Float): Int? {
        val m = menu ?: return null
        if (x < menuK.left || x > menuK.right) return null
        for (i in menuMula until min(m.size, menuMula + MENU_MAKS)) {
            if (y >= itemY(i) && y < itemY(i) + 70f) return i
        }
        return null
    }

    private fun fokusKe(z: Int, i: Int) {
        zon = z
        when (z) {
            0 -> fAtas = i
            3 -> {}
            4 -> fMain = i
            5 -> fPanel = i
            1 -> if (modBaris) fBaris = i else { fGrid = i; halaman = i / SEHALAMAN }
            else -> fDok = i
        }
        invalidate()
    }

    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        if (!e.isFromSource(InputDevice.SOURCE_CLASS_POINTER)) return super.onGenericMotionEvent(e)
        act.aktiviti()
        if (rehatAktif()) {
            act.hentiRehat()
            return true
        }
        val x = rekaX(e.x)
        val y = rekaY(e.y)
        when (e.actionMasked) {
            MotionEvent.ACTION_HOVER_MOVE -> {
                if (menu != null) {
                    menuPada(x, y)?.let { if (it != menuIdx) { menuIdx = it; invalidate() } }
                } else {
                    kenaPada(x, y)?.let { (z, i) -> if (z != zon || i != indeksFokus()) fokusKe(z, i) }
                }
                return true
            }
            MotionEvent.ACTION_SCROLL -> {
                val turun = e.getAxisValue(MotionEvent.AXIS_VSCROLL) < 0f
                val m = menu
                if (m != null) {
                    menuIdx = (menuIdx + if (turun) 1 else -1).coerceIn(0, m.size - 1)
                    skrolMenu(m.size)
                } else if (modBaris) {
                    zon = 1; fBaris = (fBaris + if (turun) 1 else -1).coerceIn(0, baris.size)
                } else if (apps.isNotEmpty()) {
                    val bilHal = ceil(apps.size / SEHALAMAN.toFloat()).toInt()
                    val baru = (halaman + if (turun) 1 else -1).coerceIn(0, bilHal - 1)
                    if (baru != halaman) {
                        halaman = baru
                        fGrid = min(baru * SEHALAMAN, apps.size - 1)
                        zon = 1
                    }
                }
                invalidate()
                return true
            }
        }
        return super.onGenericMotionEvent(e)
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        act.aktiviti()
        if (rehatAktif()) {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) act.hentiRehat()
            return true
        }
        val x = rekaX(e.x)
        val y = rekaY(e.y)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tekanSentuh = SystemClock.uptimeMillis()
                klikKanan = e.isButtonPressed(MotionEvent.BUTTON_SECONDARY)
                if (menu == null) kenaPada(x, y)?.let { (z, i) ->
                    fokusKe(z, i)
                    tekanMasa = SystemClock.uptimeMillis()
                }
            }
            MotionEvent.ACTION_UP -> {
                val lama = SystemClock.uptimeMillis() - tekanSentuh > 550
                if (menu != null) {
                    // Klik pada pilihan menu, atau di luar menu untuk tutup
                    if (x in menuK.left..menuK.right && y in menuK.top..menuK.bottom) {
                        menuPada(x, y)?.let { menuIdx = it; pilihMenu() }
                    } else tutupMenu()
                    return true
                }
                val kena = kenaPada(x, y) ?: return true
                fokusKe(kena.first, kena.second)
                // Klik kanan atau tekan lama = menu app; klik biasa = buka
                if (klikKanan || lama) bukaMenuFokus() else aktifkan()
            }
        }
        return true
    }

    private fun gerakPanel(dx: Int, dy: Int) {
        // Cari jubin terdekat ke arah yang ditekan
        rectTile(fPanel, k)
        val cx = k.centerX(); val cy = k.centerY()
        var terbaik = -1
        var skor = Float.MAX_VALUE
        for (i in 0 until PANEL_N) {
            if (i == fPanel) continue
            rectTile(i, k2)
            val ddx = k2.centerX() - cx
            val ddy = k2.centerY() - cy
            val utama = if (dx != 0) ddx * dx else ddy * dy
            if (utama <= 20f) continue
            val sisi = if (dx != 0) abs(ddy) else abs(ddx)
            val sk = utama + sisi * 2.2f
            if (sk < skor) { skor = sk; terbaik = i }
        }
        if (terbaik >= 0) fPanel = terbaik
        else if (dy < 0) { zon = 0; fAtas = 2 }
        invalidate()
    }

    private fun gerakNeon(dx: Int, dy: Int) {
        if (tema == TEMA_CUACA) {
            when (zon) {
                0 -> if (dx != 0) {
                    val u = urutanAtas
                    fAtas = u[((u.indexOf(fAtas).takeIf { it >= 0 } ?: 0) + dx).coerceIn(0, u.size - 1)]
                } else if (dy > 0) zon = 1
                else -> {
                    if (dx != 0) fBaris = (fBaris + dx).coerceIn(0, baris.size)
                    else if (dy < 0) zon = 0
                }
            }
            invalidate()
            return
        }
        if (tema == TEMA_SOROTAN) {
            when (zon) {
                0 -> if (dy > 0) zon = 1
                else -> if (dx != 0) fBaris = (fBaris + dx).coerceIn(0, baris.size) else if (dy < 0) zon = 0
            }
            invalidate()
            return
        }
        if (tema == TEMA_PANGGUNG) {
            // Panggung: butang atas ↔ widget "Sedang dimainkan" ↔ rak banner
            when (zon) {
                0 -> if (dx != 0) {
                    val u = urutanAtas
                    fAtas = u[((u.indexOf(fAtas).takeIf { it >= 0 } ?: 0) + dx).coerceIn(0, u.size - 1)]
                } else if (dy > 0) zon = if (panel) 5 else if (adaMain()) 4 else 1
                4 -> when {
                    dx != 0 -> fMain = (fMain + dx).coerceIn(0, 3)
                    besar -> {}
                    dy < 0 -> zon = 0
                    dy > 0 -> zon = 1
                }
                else -> {
                    if (dx != 0) fBaris = (fBaris + dx).coerceIn(0, baris.size)
                    else if (dy < 0) zon = if (adaMain()) 4 else 0
                }
            }
            invalidate()
            return
        }
        val ada = appTerakhir() != null
        when (zon) {
            0 -> {
                if (dx != 0) {
                    val u = urutanAtas
                    fAtas = u[((u.indexOf(fAtas).takeIf { it >= 0 } ?: 0) + dx).coerceIn(0, u.size - 1)]
                } else if (dy > 0) zon = if (ada) 3 else 1
            }
            3 -> {
                if (dy < 0) zon = 0
                else if (dy > 0) zon = 1
            }
            else -> {
                if (dx != 0) fBaris = (fBaris + dx).coerceIn(0, baris.size)
                else if (dy < 0) zon = if (ada) 3 else 0
            }
        }
        invalidate()
    }

    private fun gerak(dx: Int, dy: Int) {
        if (panel && zon == 5) { gerakPanel(dx, dy); return }
        if (modBaris) { gerakNeon(dx, dy); return }
        val n = apps.size
        when (zon) {
            0 -> {
                if (dx != 0) {
                    val pos = (urutanAtas.indexOf(fAtas) + dx).coerceIn(0, urutanAtas.size - 1)
                    fAtas = urutanAtas[pos]
                } else if (dy > 0) {
                    rectAtas(fAtas, k)
                    if (n > 0) { zon = 1; fGrid = terdekatGrid(k.centerX(), false) }
                    else if (dok.isNotEmpty()) { zon = 2; fDok = terdekatDok(k.centerX()) }
                }
            }
            1 -> {
                val p = fGrid / SEHALAMAN
                val l = fGrid % SEHALAMAN
                val r = l / KOL
                val col = l % KOL
                when {
                    dx > 0 -> {
                        if (col < KOL - 1 && fGrid + 1 < n) fGrid++
                        else if ((p + 1) * SEHALAMAN < n) fGrid = min((p + 1) * SEHALAMAN + r * KOL, n - 1)
                    }
                    dx < 0 -> {
                        if (col > 0) fGrid--
                        else if (p > 0) fGrid = (p - 1) * SEHALAMAN + r * KOL + KOL - 1
                    }
                    dy < 0 -> { if (r > 0) fGrid -= KOL else if (!laci) zon = 0 }
                    else -> {
                        if (r < BARIS - 1 && p * SEHALAMAN + KOL < n) fGrid = min(fGrid + KOL, n - 1)
                        else if (dok.isNotEmpty() && !laci) {
                            rectGrid(fGrid, k)
                            zon = 2
                            fDok = terdekatDok(k.centerX())
                        }
                    }
                }
                halaman = fGrid / SEHALAMAN
            }
            2 -> {
                if (dx != 0) {
                    fDok = (fDok + dx).coerceIn(0, max(0, dok.size - 1))
                } else if (dy < 0) {
                    rectDok(fDok, k)
                    if (n > 0) { zon = 1; fGrid = terdekatGrid(k.centerX(), true) } else zon = 0
                }
            }
        }
        invalidate()
    }

    private fun terdekatGrid(x: Float, bawah: Boolean): Int {
        val n = apps.size
        val p = halaman.coerceIn(0, max(0, (n - 1) / SEHALAMAN))
        val baris = if (bawah && p * SEHALAMAN + KOL < n) 1 else 0
        var terbaik = min(p * SEHALAMAN, n - 1)
        var jarak = Float.MAX_VALUE
        for (c in 0 until KOL) {
            val i = p * SEHALAMAN + baris * KOL + c
            if (i >= n) break
            val d = abs(GRID_X + c * SEL_W + SEL_W / 2 - x)
            if (d < jarak) { jarak = d; terbaik = i }
        }
        return terbaik
    }

    private fun terdekatDok(x: Float): Int {
        var terbaik = 0
        var jarak = Float.MAX_VALUE
        for (i in dok.indices) {
            rectDok(i, k2)
            val d = abs(k2.centerX() - x)
            if (d < jarak) { jarak = d; terbaik = i }
        }
        return terbaik
    }

    private fun aktifkan() {
        when (zon) {
            5 -> tindakanPanel(fPanel)
            4 -> if (fMain == 3) dengar() else kawalMain(fMain)
            0 -> if (tema == TEMA_PANGGUNG) when (fAtas) {
                0 -> { tutupPanel(); act.bukaKedai() }
                1 -> { tutupPanel(); act.tetapan(android.provider.Settings.ACTION_WIFI_SETTINGS) }
                2 -> if (panel) tutupPanel() else bukaPanel()
                else -> { tutupPanel(); menuTetapan() }
            }
            else if (tema == TEMA_CUACA) when (fAtas) {
                2 -> if (namaRadio != null) act.togolRadio() else menuRadio()
                0 -> menuCuaca()
                else -> menuTetapan()
            } else when (fAtas) { 0 -> menuWallpaper(); 1 -> menuTetapan(); else -> menuRadio() }
            3 -> appTerakhir()?.let { act.buka(it) }
            1 -> if (modBaris && fBaris >= baris.size) bukaLaci() else appFokus()?.let { act.buka(it) }
            2 -> dok.getOrNull(fDok)?.let { act.buka(it) }
        }
    }

    // ================= Menu =================

    private fun bukaMenuFokus() {
        when (zon) {
            0 -> if (tema == TEMA_CUACA && fAtas == 2) menuRadio() else aktifkan()
            3 -> aktifkan()
            1 -> {
                val a = appFokus() ?: return
                val dalamDok = dok.any { it.pakej == a.pakej }
                bukaMenu(a.label, listOf(
                    Pilihan(B.t("Buka", "Open")) { act.buka(a) },
                    Pilihan(if (tema == TEMA_NEON) {
                        if (dalamDok) B.t("Buang dari kegemaran", "Remove from favourites") else B.t("Tambah ke kegemaran", "Add to favourites")
                    } else {
                        if (dalamDok) B.t("Buang dari Dok", "Remove from Dock") else B.t("Tambah ke Dok", "Add to Dock")
                    }) { act.togolDok(a) },
                    Pilihan(B.t("Maklumat app", "App info")) { act.info(a) },
                    Pilihan(B.t("Nyahpasang", "Uninstall")) { act.nyahpasang(a) },
                ))
            }
            2 -> {
                val a = dok.getOrNull(fDok) ?: return
                val senarai = ArrayList<Pilihan>()
                senarai.add(Pilihan(B.t("Buka", "Open")) { act.buka(a) })
                if (fDok > 0) senarai.add(Pilihan(B.t("Gerak ke kiri", "Move left")) { act.gerakDok(a, -1); fDok-- })
                if (fDok < dok.size - 1) senarai.add(Pilihan(B.t("Gerak ke kanan", "Move right")) { act.gerakDok(a, 1); fDok++ })
                senarai.add(Pilihan(B.t("Buang dari Dok", "Remove from Dock")) { act.togolDok(a) })
                senarai.add(Pilihan(B.t("Maklumat app", "App info")) { act.info(a) })
                bukaMenu(a.label, senarai)
            }
        }
    }

    private fun menuWallpaper() {
        val semasa = act.wallpaperSemasa()
        val namaEn = listOf("White", "Aurora", "Sunset", "Ocean", "Night", "Forest", "Morning")
        bukaMenu("Wallpaper", Wallpaper.SENARAI.mapIndexed { i, g ->
            val n = if (B.en) namaEn.getOrElse(i) { g.nama } else g.nama
            Pilihan(if (i == semasa) "$n  ✓" else n) { act.tukarWallpaper(i) }
        }, semasa)
    }

    private fun menuTetapan() {
        val muzik = when (act.modMuzik()) {
            0 -> B.t("Mati", "Off")
            1 -> "Chiptune Emy"
            3 -> "Radio"
            else -> B.t("Lagu saya", "My songs")
        }
        val home = if (!act.adaPenjaga()) null else
            Pilihan(B.t("Butang Home → Emy TV: ", "Home button → Emy TV: ") +
                if (PenjagaHome.hidup(act)) B.t("Hidup", "On") else B.t("Mati", "Off")) { menuHome() }
        bukaMenu(B.t("Tetapan", "Settings") + " · Emy TV v" + act.versi(), listOfNotNull(
            Pilihan(B.t("Tetapan TV", "TV settings")) { act.tetapan(android.provider.Settings.ACTION_SETTINGS) },
            Pilihan(B.t("Wi-Fi & rangkaian", "Wi-Fi & network")) { act.tetapan(android.provider.Settings.ACTION_WIFI_SETTINGS) },
            Pilihan(B.t("Tema: ", "Theme: ") + when (tema) {
                TEMA_NEON -> B.t("Neon malam", "Neon night")
                TEMA_PANGGUNG -> B.t("Panggung", "Stage")
                TEMA_CUACA -> B.t("Cuaca", "Weather")
                TEMA_SOROTAN -> B.t("Sorotan", "Spotlight")
                else -> B.t("Kaca putih", "White glass")
            }) { menuTema() },
            Pilihan(B.t("Bahasa: Melayu", "Language: English")) { menuBahasa() },
            Pilihan("Font: ${Huruf.nama(Huruf.pilih)}") { menuFont() },
            Pilihan(B.t("Lokasi waktu solat", "Prayer times location")) { menuLokasiSolat() },
            Pilihan(B.t("Azan: ", "Adhan: ") + when (act.azanMod()) { 0 -> B.t("Mati", "Off"); 1 -> B.t("Subuh sahaja", "Fajr only"); else -> B.t("Semua 5 waktu", "All 5 prayers") }) { menuAzan() },
            Pilihan(B.t("Mula screensaver", "Start screensaver")) { act.mulaRehat() },
            Pilihan("Screensaver: ${teksMinit(act.minitRehat())}") { menuMasaRehat() },
            Pilihan(B.t("Muzik: ", "Music: ") + muzik) { menuMuzik() },
            Pilihan(B.t("Gambar: ", "Pictures: ") + if (act.gambarSaya()) B.t("Gambar saya", "My pictures") else B.t("Pemandangan Emy", "Emy scenery")) { menuGambar() },
            Pilihan(B.t("Animasi: ", "Animation: ") + if (animIkon) B.t("Hidup", "On") else B.t("Mati", "Off")) { act.togolAnim() },
            Pilihan(B.t("TV tutup sendiri: ", "TV auto power-off: ") + if (act.jagaSkrin()) B.t("Dimatikan", "Disabled") else B.t("Biasa (ikut TV)", "Normal (TV default)")) { menuTidur() },
            home,
            Pilihan(B.t("Muat semula senarai app", "Reload app list")) { act.muatApps() },
        ))
    }

    private fun menuCuaca() {
        val tanda = { pilih: Boolean, n: String -> if (pilih) "$n  ✓" else n }
        val senarai = ArrayList<Pilihan>()
        senarai.add(Pilihan(tanda(cuacaManual < 0, B.t("Cuaca: automatik (sebenar)", "Weather: automatic (real)"))) { act.tukarCuacaManual(-1) })
        Langit.Keadaan.entries.forEachIndexed { i, k ->
            senarai.add(Pilihan(tanda(cuacaManual == i, B.t("Cuaca: ", "Weather: ") + Langit.nama(k, Langit.Masa.SIANG))) { act.tukarCuacaManual(i) })
        }
        senarai.add(Pilihan(tanda(masaManual < 0, B.t("Waktu: automatik (waktu solat)", "Time: automatic (prayer times)"))) { act.tukarMasaManual(-1) })
        val namaMasa = listOf(B.t("siang", "day"), B.t("senja", "dusk"), B.t("malam", "night"))
        Langit.Masa.entries.forEachIndexed { i, _ ->
            senarai.add(Pilihan(tanda(masaManual == i, B.t("Waktu: ", "Time: ") + namaMasa[i])) { act.tukarMasaManual(i) })
        }
        bukaMenu(B.t("Langit", "Sky"), senarai, if (cuacaManual < 0) 0 else cuacaManual + 1)
    }

    private fun menuTema() {
        bukaMenu(B.t("Tema", "Theme"), listOf(
            B.t("Kaca putih (minimalis)", "White glass (minimal)"),
            B.t("Neon malam (baris kad)", "Neon night (card row)"),
            B.t("Panggung (pemandangan & banner)", "Stage (scenery & banners)"),
            B.t("Cuaca (langit ikut cuaca sebenar)", "Weather (sky follows real weather)"),
            B.t("Sorotan (dok & pratonton besar)", "Spotlight (dock & big preview)"),
        ).mapIndexed { i, n -> Pilihan(if (i == tema) "$n  ✓" else n) { act.tukarTema(i) } }, tema)
    }

    private fun menuAzan() {
        val m = act.azanMod()
        val nama = listOf(B.t("Mati", "Off"), B.t("Subuh sahaja", "Fajr only"), B.t("Semua 5 waktu", "All 5 prayers"))
        val l = ArrayList<Pilihan>()
        for (i in listOf(2, 1, 0)) l.add(Pilihan((if (m == i) "✓  " else "     ") + nama[i]) { act.tukarAzanMod(i) })
        l.add(Pilihan(B.t("Suara azan: ", "Adhan sound: ") + act.namaFailAzan()) { bukaSuaraAzan(false) })
        l.add(Pilihan(B.t("▶  Cuba azan Subuh sekarang", "▶  Try Fajr adhan now")) { act.cubaAzan(0) })
        l.add(Pilihan(B.t("▶  Cuba azan Zohor sekarang", "▶  Try Dhuhr adhan now")) { act.cubaAzan(2) })
        bukaMenu(B.t("Azan · TV bangun sendiri", "Adhan · TV wakes itself"), l, when (m) { 2 -> 0; 1 -> 1; else -> 2 })
    }

    fun bukaSuaraAzan(failSaya: Boolean = true) {
        val l = ArrayList<Pilihan>()
        l.add(Pilihan(B.t("Azan asal (Madinah · Subuh lain)", "Built-in (Madinah · separate Fajr)")) { act.pilihSuaraAzan("asal", null) })
        l.add(Pilihan(B.t("Senyap (tulisan sahaja)", "Silent (text only)")) { act.pilihSuaraAzan("senyap", null) })
        if (!failSaya) {
            l.add(Pilihan(B.t("Fail azan saya dalam TV…", "My own adhan file on the TV…")) { bukaSuaraAzan(true) })
        } else if (act.bolehBacaLagu()) {
            val calon = act.failAzan(false)
            val lain = act.failAzan(true).filter { a -> calon.none { it.first == a.first } }
            for ((u, n) in calon + lain) l.add(Pilihan("♪  $n") { act.pilihSuaraAzan(u.toString(), n) })
            if (calon.isEmpty() && lain.isEmpty()) l.add(Pilihan(B.t("Tiada fail audio di TV", "No audio files on the TV")) { })
        } else return
        bukaMenu(B.t("Suara azan", "Adhan sound"), l)
    }

    private fun menuTidur() {
        val boleh = act.bolehTulisSistem()
        val l = arrayListOf(
            Pilihan((if (act.jagaSkrin()) "✓  " else "     ") + B.t("Jangan biar TV tutup sendiri", "Don't let the TV turn itself off")) { act.tukarJagaSkrin(true) },
            Pilihan((if (!act.jagaSkrin()) "✓  " else "     ") + B.t("Biasa (ikut tetapan TV)", "Normal (TV settings)")) { act.tukarJagaSkrin(false) },
        )
        if (!boleh) {
            l.add(Pilihan(B.t("Buka Tetapan TV → Sistem → Kuasa & tenaga", "Open TV Settings → System → Power & energy")) { act.tetapan(android.provider.Settings.ACTION_SETTINGS) })
            l.add(Pilihan(B.t("(Untuk kunci penuh: lihat README, langkah komputer)", "(For full lock: see README, computer step)")) { })
        }
        bukaMenu(B.t("TV tutup sendiri", "TV auto power-off"), l, if (act.jagaSkrin()) 0 else 1)
    }

    private fun menuBahasa() {
        val semasa = if (B.en) 1 else 0
        bukaMenu("Bahasa / Language", listOf("Bahasa Melayu", "English").mapIndexed { i, n ->
            Pilihan(if (i == semasa) "$n  ✓" else n) { act.tukarBahasa(i == 1) }
        }, semasa)
    }

    private fun menuFont() {
        val semasa = Huruf.pilih
        bukaMenu("Font", Huruf.SENARAI.indices.map { i ->
            val n = Huruf.nama(i)
            Pilihan(if (i == semasa) "$n  ✓" else n, Huruf.ambil(i, 1)) { act.tukarFont(i) }
        }, semasa)
    }

    private fun menuRadio() {
        val senarai = act.stesenRadio {
            // Bila senarai siap dimuat, buka semula menu jika masih menunggu
            if (menu != null && menuTajuk == "Radio") menuRadio()
        }
        val kini = act.radioSemasa()
        val pilihan = ArrayList<Pilihan>()
        if (kini != null) pilihan.add(Pilihan(B.t("■  Hentikan radio", "■  Stop radio")) { act.hentiRadio() })
        if (senarai == null) {
            pilihan.add(Pilihan(B.t("Memuat senarai stesen…", "Loading stations…")) { })
        } else {
            for (st in senarai) {
                val n = if (kini?.url == st.url) "${st.nama}  ♪" else st.nama
                pilihan.add(Pilihan(n) { act.mainRadio(st) })
            }
            if (senarai.isEmpty()) pilihan.add(Pilihan(B.t("Tiada stesen. Semak internet.", "No stations. Check internet.")) { })
        }
        val mula = senarai?.indexOfFirst { it.url == kini?.url }?.takeIf { it >= 0 }?.plus(if (kini != null) 1 else 0) ?: 0
        bukaMenu("Radio", pilihan, mula)
    }

    private fun menuMuzik() {
        val semasa = act.modMuzik()
        val pilihan = listOf(
            B.t("Mati", "Off"),
            B.t("Chiptune Emy (terbina)", "Chiptune Emy (built-in)"),
            B.t("Lagu saya (folder Music / pendrive)", "My songs (Music folder / USB)"),
            B.t("Radio (stesen terakhir)", "Radio (last station)"),
        )
        bukaMenu(B.t("Muzik screensaver", "Screensaver music"), pilihan.mapIndexed { i, n ->
            Pilihan(if (i == semasa) "$n  ✓" else n) { act.tukarModMuzik(i) }
        }, semasa)
    }

    private fun menuHome() {
        if (!PenjagaHome.hidup(act)) {
            // Halaman Accessibility tak boleh dibuka terus pada semua TV, jadi tunjuk jalannya
            bukaMenu(B.t("Hidupkan butang Home → Emy TV", "Turn on Home button → Emy TV"), listOf(
                Pilihan(B.t("1. Pilih \"Buka Tetapan TV\" di bawah", "1. Choose \"Open TV Settings\" below")) { },
                Pilihan(B.t("2. Pilihan Peranti / Sistem", "2. Device Preferences / System")) { },
                Pilihan(B.t("3. Kebolehcapaian (Accessibility)", "3. Accessibility")) { },
                Pilihan(B.t("4. Emy TV: butang Home → Hidupkan", "4. Emy TV: Home button → Turn on")) { },
                Pilihan(B.t("Buka Tetapan TV", "Open TV Settings")) { act.aturHome() },
            ), 4)
            return
        }
        bukaMenu(B.t("Butang Home → Emy TV", "Home button → Emy TV"), listOf(
            Pilihan(B.t("Matikan", "Turn off")) { act.matikanHome() },
            Pilihan(B.t("Biarkan hidup", "Keep on")) { },
        ))
    }

    private fun menuGambar() {
        val semasa = if (act.gambarSaya()) 1 else 0
        bukaMenu(B.t("Gambar screensaver", "Screensaver pictures"), listOf(
            B.t("Pemandangan Emy (terbina)", "Emy scenery (built-in)"),
            B.t("Gambar saya (folder Pictures / pendrive)", "My pictures (Pictures folder / USB)"),
        ).mapIndexed { i, n -> Pilihan(if (i == semasa) "$n  ✓" else n) { act.tukarGambar(i == 1) } }, semasa)
    }

    private fun teksMinit(m: Int) = if (m <= 0) B.t("Mati", "Off") else B.t("selepas $m minit", "after $m min")

    private fun menuMasaRehat() {
        val pilihan = listOf(1, 3, 5, 10, 0)
        val semasa = act.minitRehat()
        bukaMenu("Screensaver", pilihan.map { m ->
            val t = if (m <= 0) B.t("Mati", "Off") else B.t("$m minit", "$m min")
            Pilihan(if (m == semasa) "$t  ✓" else t) { act.tukarMinitRehat(m) }
        }, pilihan.indexOf(semasa).coerceAtLeast(0))
    }

    private fun menuLokasiSolat() {
        val semasa = act.lokasiSolat()
        bukaMenu(B.t("Lokasi waktu solat", "Prayer times location"), Solat.LOKASI.mapIndexed { i, l ->
            Pilihan(if (i == semasa) "${l.nama}  ✓" else l.nama) { act.tukarLokasiSolat(i) }
        }, semasa)
    }

    private fun bukaMenu(tajuk: String, senarai: List<Pilihan>, mula: Int = 0) {
        if (!rectFokus(k2)) k2.set(LEBAR / 2 - 50, TINGGI / 2 - 50, LEBAR / 2 + 50, TINGGI / 2 + 50)
        menu = senarai
        menuPapar = senarai
        menuTajuk = tajuk
        menuIdx = mula.coerceIn(0, senarai.size - 1)
        pTeks.textSize = 30f
        var panjang = 0f
        for (p in senarai) {
            pTeks.typeface = p.tf ?: tfSedang
            panjang = max(panjang, pTeks.measureText(p.teks))
        }
        val lebar = (panjang + 90f).coerceIn(480f, 1100f)
        menuMula = 0
        skrolMenu(senarai.size)
        val tinggi = 64f + min(senarai.size, MENU_MAKS) * 70f + 14f
        val kiri = (k2.centerX() - lebar / 2).coerceIn(48f, LEBAR - 48f - lebar)
        menuAtas = k2.centerY() > TINGGI / 2
        val atas = if (menuAtas) k2.top - 28f - tinggi else k2.bottom + 28f
        menuK.set(kiri, atas.coerceIn(36f, TINGGI - 36f - tinggi), kiri + lebar, 0f)
        menuK.bottom = menuK.top + tinggi
        menuSel.lompat(itemY(menuIdx))
        invalidate()
    }

    private fun itemY(i: Int) = menuK.top + 64f + (i - menuMula) * 70f

    private fun skrolMenu(n: Int) {
        if (menuIdx < menuMula) menuMula = menuIdx
        if (menuIdx >= menuMula + MENU_MAKS) menuMula = menuIdx - MENU_MAKS + 1
        menuMula = menuMula.coerceIn(0, max(0, n - MENU_MAKS))
    }

    private fun tutupMenu() {
        menu = null
        invalidate()
    }

    private fun pilihMenu() {
        val p = menu?.getOrNull(menuIdx) ?: return
        tutupMenu()
        p.buat()
    }

    // ================= Susun atur =================

    private fun rectGrid(i: Int, out: RectF) {
        val p = i / SEHALAMAN
        val l = i % SEHALAMAN
        val r = l / KOL
        val c = l % KOL
        val x = GRID_X + c * SEL_W + (SEL_W - IKON) / 2 + p * LEBAR - halamanX.x
        val y = GRID_Y + r * BARIS_H
        out.set(x, y, x + IKON, y + IKON)
    }

    private fun lebarDok(): Float {
        val n = max(dok.size, 1)
        return n * DOK_IKON + (n - 1) * DOK_JARAK + DOK_PAD * 2
    }

    private fun rectDok(i: Int, out: RectF) {
        val kiri = (LEBAR - lebarDok()) / 2 + DOK_PAD + i * (DOK_IKON + DOK_JARAK)
        out.set(kiri, DOK_TENGAH - DOK_IKON / 2, kiri + DOK_IKON, DOK_TENGAH + DOK_IKON / 2)
    }

    private fun rectKad(i: Int, out: RectF) {
        if (tema == TEMA_CUACA) {
            val x = DOKC_X0 + i * (PIL_W + PIL_JARAK) - barisX.x
            out.set(x, DOKC_Y, x + if (i >= baris.size) PIL_W * 0.6f else PIL_W, DOKC_Y + PIL_H)
            return
        }
        if (tema == TEMA_SOROTAN) {
            val x = (LEBAR - SOR_IK) / 2f + i * (SOR_IK + SOR_JARAK) - barisX.x
            out.set(x, SOR_Y, x + SOR_IK, SOR_Y + SOR_IK)
            return
        }
        if (tema == TEMA_PANGGUNG) {
            val x = RAK_X0 + i * (BANNER_W + BANNER_JARAK) - barisX.x
            out.set(x, RAK_Y, x + BANNER_W, RAK_Y + BANNER_H)
            return
        }
        val x = BARIS_X0 + i * (KAD_W + KAD_JARAK) - barisX.x
        out.set(x, BARIS_Y, x + KAD_W, BARIS_Y + KAD_H)
    }

    // Pusat kawalan: 0 sedang dimainkan (tinggi), 1 Wi‑Fi, 2 Bunyi, 3 Screensaver, 4 Latar, 5–8 butang bulat
    private fun rectTile(i: Int, out: RectF) {
        val x0 = PANEL_X + 24f
        val x1 = x0 + TILE_W + 18f
        val y0 = PANEL_Y + 24f
        when (i) {
            0 -> out.set(x0, y0, x0 + TILE_W, y0 + TILE_H * 2 + 18f)
            1 -> out.set(x1, y0, x1 + TILE_W, y0 + TILE_H)
            2 -> out.set(x1, y0 + TILE_H + 18f, x1 + TILE_W, y0 + TILE_H * 2 + 18f)
            3 -> out.set(x0, y0 + TILE_H * 2 + 36f, x0 + TILE_W, y0 + TILE_H * 3 + 36f)
            4 -> out.set(x1, y0 + TILE_H * 2 + 36f, x1 + TILE_W, y0 + TILE_H * 3 + 36f)
            else -> {
                val lebar = TILE_W * 2 + 18f
                val cx = x0 + lebar * ((i - 5) + 0.5f) / 4f
                val cy = y0 + TILE_H * 3 + 54f + 42f
                out.set(cx - 42f, cy - 42f, cx + 42f, cy + 42f)
            }
        }
    }

    // Kawalan "Sedang dimainkan": 0 undur, 1 main/jeda, 2 seterusnya, 3 butang Dengar / Buka app
    private fun rectMain(i: Int, out: RectF) {
        if (besar) {
            if (i == 3) { out.set(1130f, 598f, 1380f, 678f); return }
            val cx = 830f + i * 104f
            out.set(cx - 40f, 638f - 40f, cx + 40f, 638f + 40f)
            return
        }
        if (i == 3) { out.set(MAIN_X + 466f, MAIN_Y + 6f, MAIN_X + 640f, MAIN_Y + 66f); return }
        val cx = MAIN_X + 250f + i * 76f
        out.set(cx - 30f, MAIN_Y + 36f - 30f, cx + 30f, MAIN_Y + 36f + 30f)
    }

    private fun rectPilAtas(i: Int, out: RectF) {
        when (i) {
            3 -> out.set(1746f, 60f, 1810f, 124f)
            2 -> out.set(1666f, 60f, 1730f, 124f)
            1 -> out.set(1440f, 60f, 1650f, 124f)
            else -> out.set(1276f, 60f, 1424f, 124f)
        }
    }

    private fun rectAtas(i: Int, out: RectF) {
        if (tema == TEMA_CUACA) {
            // Blok dalam bar widget: 2 media, 0 cuaca, 1 tetapan
            when (i) {
                2 -> out.set(660f, 76f, 1240f, 236f)
                0 -> out.set(1260f, 76f, 1560f, 236f)
                else -> out.set(1620f, 106f, 1720f, 206f)
            }
            return
        }
        if (tema == TEMA_PANGGUNG) { rectPilAtas(i, out); return }
        if (tema == TEMA_SOROTAN) { out.set(1786f, 176f, 1846f, 236f); return }
        if (tema != 0) {
            val cx = when (i) { 1 -> 1810f; else -> 1726f }
            out.set(cx - 32f, 92f - 32f, cx + 32f, 92f + 32f)
            return
        }
        val cx = when (i) { 1 -> 1778f; 0 -> 1654f; else -> 1530f }
        out.set(cx - ATAS_R, ATAS_Y - ATAS_R, cx + ATAS_R, ATAS_Y + ATAS_R)
    }

    private fun rectFokus(out: RectF): Boolean {
        if (modBaris) {
            when (zon) {
                5 -> rectTile(fPanel, out)
                4 -> rectMain(fMain, out)
                0 -> rectAtas(fAtas, out)
                3 -> if (appTerakhir() != null) out.set(pillK) else return false
                else -> rectKad(fBaris, out)
            }
            return true
        }
        when (zon) {
            0 -> rectAtas(fAtas, out)
            1 -> if (fGrid < apps.size) rectGrid(fGrid, out) else return false
            2 -> if (fDok < dok.size) rectDok(fDok, out) else return false
        }
        return true
    }

    private fun kunciFokus(): String? = if (modBaris) when (zon) {
        5 -> "p$fPanel"
        4 -> "m$fMain"
        0 -> "a$fAtas"
        3 -> "pill"
        else -> baris.getOrNull(fBaris)?.let { "n" + it.pakej } ?: "nsemua"
    } else when (zon) {
        0 -> "a$fAtas"
        1 -> apps.getOrNull(fGrid)?.kunciGrid
        else -> dok.getOrNull(fDok)?.kunciDok
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        s = min(w / LEBAR, h / TINGGI)
        ox = (w - LEBAR * s) / 2
        oy = (h - TINGGI * s) / 2
        latar = null
        kotorSemua()
    }

    // ================= Animasi =================

    private fun kemaskiniAnim(dt: Float): Boolean {
        var gerak = false
        val kini = System.currentTimeMillis()
        if (halamanX.langkah(halaman * LEBAR, dt, 150f, 24f)) gerak = true

        val tekan = kini - tekanMasa < 140
        if (tekan) gerak = true
        adaFokus = rectFokus(k2) && menu == null
        if (rectFokus(k2)) {
            val sk = if (zon == 0) 1.12f else FOKUS
            val pad = if (zon == 0) 10f else 16f
            val w = k2.width() * sk + pad * 2
            val h = k2.height() * sk + pad * 2
            val r = if (zon == 0) w / 2 else w * 0.27f
            if (!lensaSedia) {
                lx.lompat(k2.centerX()); ly.lompat(k2.centerY())
                lw.lompat(w); lh.lompat(h); lr.lompat(r)
                lensaSedia = true
            }
            val a = lx.langkah(k2.centerX(), dt)
            val b = ly.langkah(k2.centerY(), dt)
            val c = lw.langkah(w, dt)
            val d = lh.langkah(h, dt)
            val e = lr.langkah(r, dt)
            if (a || b || c || d || e) gerak = true
        }

        val kunci = if (menu == null) kunciFokus() else null
        if (kunci != kunciLepas) { kunciLepas = kunci; fokusMs = SystemClock.uptimeMillis() }
        if (animIkon && SystemClock.uptimeMillis() - fokusMs < LOMPAT_MS) gerak = true
        if (kunci != null && !skala.containsKey(kunci)) skala[kunci] = 1f
        val faktor = 1f - exp(-dt * 14f)
        val it = skala.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            val besar = when {
                e.key.startsWith("a") -> 1.12f
                e.key == "pill" -> 1.06f
                e.key.startsWith("p") || e.key.startsWith("m") -> 1.06f
                e.key.startsWith("n") -> if (tema == TEMA_SOROTAN) 1.3f else 1.12f
                else -> FOKUS
            }
            val sasar = if (e.key == kunci) besar * (if (tekan) 0.92f else 1f) else 1f
            val v = e.value + (sasar - e.value) * faktor
            if (abs(v - sasar) < 0.002f) {
                if (e.key != kunci) { it.remove(); continue }
                e.setValue(sasar)
            } else {
                e.setValue(v)
                gerak = true
            }
        }

        if (masuk < 1f) { masuk = min(1f, masuk + dt / 0.7f); gerak = true }
        // Baris Neon skrol supaya kad yang difokus sentiasa kelihatan
        if (modBaris && tema == TEMA_SOROTAN) {
            // Dok sentiasa berpusat pada ikon yang dipilih
            barisSasar = fBaris * (SOR_IK + SOR_JARAK)
            if (barisX.langkah(barisSasar, dt, 200f, 26f)) gerak = true
            if (ambienT < 1f) { ambienT = min(1f, ambienT + dt / 0.45f); gerak = true }
        } else if (modBaris) {
            val pg = tema == TEMA_PANGGUNG
            val cu = tema == TEMA_CUACA
            val kw = if (cu) PIL_W else if (pg) BANNER_W else KAD_W
            val xi = fBaris * (kw + if (cu) PIL_JARAK else if (pg) BANNER_JARAK else KAD_JARAK)
            val ruang = LEBAR - 2 * (if (cu) DOKC_X0 else if (pg) RAK_X0 else BARIS_X0)
            if (xi - barisSasar < 0f) barisSasar = xi
            if (xi - barisSasar + kw > ruang) barisSasar = xi + kw - ruang
            if (barisX.langkah(barisSasar, dt, 180f, 26f)) gerak = true
        }
        if (SystemClock.uptimeMillis() - masukMs < 1600L) gerak = true
        // Bar widget Cuaca mengembang bila fokus di atas, mengecil jadi pil bila tidak
        val sasarBar = if (tema == TEMA_CUACA && zon == 0) 1f else 0f
        if (abs(barT - sasarBar) > 0.002f) {
            barT += (sasarBar - barT) * (1f - exp(-dt * 9f))
            gerak = true
        } else barT = sasarBar
        if (abs(rehatT - rehatSasar) > 0.002f) {
            rehatT += (rehatSasar - rehatT) * (1f - exp(-dt * 5f))
            gerak = true
        } else {
            rehatT = rehatSasar
            // Bebaskan memori gambar selepas screensaver habis pudar
            if (rehatT == 0f && perluHenti) { rehat.galeri.henti(); perluHenti = false }
        }

        val sasarMenu = if (menu != null) 1f else 0f
        if (abs(menuT - sasarMenu) > 0.002f) {
            menuT += (sasarMenu - menuT) * (1f - exp(-dt * 16f))
            gerak = true
        } else {
            menuT = sasarMenu
            if (menu == null) menuPapar = null
        }
        if (menuPapar != null && menuSel.langkah(itemY(menuIdx), dt, 420f, 34f)) gerak = true

        if (wallLama != null) {
            if (kini - tukarMula > 700) wallLama = null else gerak = true
        }
        return gerak
    }

    // ================= Lukis =================

    override fun onDraw(c: Canvas) {
        val kini = System.nanoTime()
        val dt = if (masaLepas == 0L) 0.016f else ((kini - masaLepas) / 1e9f).coerceIn(0.001f, 0.05f)
        masaLepas = kini
        val gerak = kemaskiniAnim(dt)

        val penuh = rehatT >= 0.999f
        // Dalam tema Cuaca, langit 3D (GPU) dilukis di lapisan belakang: biarkan latar lutsinar
        val langit3D = tema == TEMA_CUACA && !penuh && act.langitAktif()
        if (!langit3D) c.drawColor(Color.BLACK)
        // Guna latar dari cache bila tiada peralihan wallpaper atau animasi masuk
        // Tema Neon tak guna cache kerana latarnya beranimasi
        val cache = !penuh && wallLama == null && wall != null && tema == 0
        if (cache) {
            if (latarKotor || latar == null) binaLatar()
            latar?.let { c.drawBitmap(it, 0f, 0f, null) }
        }
        c.save()
        c.translate(ox, oy)
        c.scale(s, s)
        c.clipRect(0f, 0f, LEBAR, TINGGI)

        if (!penuh && !cache) {
            when (tema) {
                TEMA_PANGGUNG -> lukisWallPanggung(c)
                TEMA_SOROTAN -> lukisAmbien(c)
                TEMA_CUACA -> if (langit3D) act.kemasLangit(keadaan(), masaLangit(), animIkon)
                    else Langit.lukis(c, keadaan(), masaLangit(), (SystemClock.uptimeMillis() % 3_600_000L) / 1000f, animIkon)
                else -> lukisWall(c)
            }
        }

        // Animasi masuk kini hanya pada ikon (melantun satu demi satu); lapisan
        // lutsinar skrin penuh dibuang kerana terlalu berat pada TV 4K.
        val lapis = false
        if (!penuh && tema == TEMA_CUACA && laci) {
            lukisLaci(c)
        } else if (!penuh && tema == TEMA_CUACA) {
            lukisCuaca(c)
        } else if (!penuh && tema == TEMA_SOROTAN && laci) {
            c.drawColor(hitam(0.45f))
            lukisLaci(c)
        } else if (!penuh && tema == TEMA_SOROTAN) {
            lukisSorotan(c)
        } else if (!penuh && tema == TEMA_PANGGUNG && laci) {
            lukisLaci(c)
        } else if (!penuh && tema == TEMA_PANGGUNG) {
            lukisPanggung(c)
        } else if (!penuh && tema == TEMA_NEON && laci) {
            lukisNeonGerak(c)
            lukisLaci(c)
        } else if (!penuh && tema == TEMA_NEON) {
            lukisNeonGerak(c)
            lukisNeonLatar(c)
            lukisNeon(c)
        } else if (!penuh) {
            if (!cache) {
                lukisWidget(c)
                lukisSolat(c)
                lukisDokLatar(c)
            }
            lukisAtas(c)
            lukisGrid(c)
            lukisTitik(c)
            lukisDok(c)
            lukisLensa(c)
            lukisFokus(c)
        }
        if (lapis) c.restore()

        if (!penuh) lukisMenu(c)
        if (rehatT > 0.01f) {
            val solat = "$teksBaki  ·  ${Solat.format(waktuSolat[solatSeterus])}"
            rehat.lukis(c, rehatT, wall, teksMasa, teksTarikh, solat, if (rehatMuzik) act.laguSemasa() else null)
        }
        c.restore()

        when {
            gerak -> postInvalidateOnAnimation()
            penuh -> postInvalidateDelayed(33)
            // Neon beranimasi berterusan pada 30 fps (dimatikan dengan Tetapan → Animasi)
            // Langit 3D beranimasi sendiri di GPU; skrin depan cukup dilukis semula sekali-sekala
            langit3D -> postInvalidateDelayed(1000)
            temaBaris && animIkon && rehatT < 0.01f -> postInvalidateDelayed(33)
            else -> masaLepas = 0L
        }
    }

    private fun binaLatar() {
        if (width <= 0 || height <= 0) return
        var b = latar
        if (b == null || b.width != width || b.height != height) {
            b = runCatching { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return
            latar = b
        }
        b.eraseColor(Color.BLACK)
        val c = Canvas(b)
        c.translate(ox, oy)
        c.scale(s, s)
        c.clipRect(0f, 0f, LEBAR, TINGGI)
        lukisWall(c)
        if (tema == TEMA_NEON) lukisNeonLatar(c)
        else {
            lukisWidget(c)
            lukisSolat(c)
            lukisDokLatar(c)
        }
        latarKotor = false
    }

    // ---------- Tema Neon malam ----------

    // Bahagian yang jarang berubah (dicache): logo, ucapan, jam, tarikh, waktu solat
    private fun lukisNeonLatar(c: Canvas) {
        val pth = Color.WHITE
        // Logo kecil Emy TV
        pGlif.style = Paint.Style.STROKE
        pGlif.strokeWidth = 4f
        pGlif.color = OREN
        c.drawRoundRect(BARIS_X0, 78f, BARIS_X0 + 40f, 106f, 6f, 6f, pGlif)
        c.drawLine(BARIS_X0 + 12f, 114f, BARIS_X0 + 28f, 114f, pGlif)
        pGlif.style = Paint.Style.FILL
        pTeks.setShadowLayer(0f, 0f, 0f, 0)
        pTeks.textAlign = Paint.Align.LEFT
        pTeks.typeface = tfSedang
        pTeks.textSize = 32f
        pTeks.color = 0xFF8FB4FF.toInt()
        c.drawText("Emy TV", BARIS_X0 + 56f, 105f, pTeks)

        // Ucapan besar: perkataan terakhir berwarna oren
        val tebal = Huruf.tebal()
        pTeks.typeface = tebal
        pTeks.textSize = 92f
        pTeks.color = pth
        c.drawText("$teksSalam.", BARIS_X0 - 4f, 290f, pTeks)
        val awal = B.t("Nak tonton ", "What's ")
        val akhir = B.t("apa?", "on?")
        c.drawText(awal, BARIS_X0 - 4f, 396f, pTeks)
        pTeks.color = OREN
        c.drawText(akhir, BARIS_X0 - 4f + pTeks.measureText(awal), 396f, pTeks)

        // Jam besar, tarikh dan waktu solat di kanan
        pTeks.textAlign = Paint.Align.RIGHT
        pTeks.typeface = tebal
        pTeks.color = pth
        muat(teksMasa, 150f, 620f)
        c.drawText(teksMasa, LEBAR - BARIS_X0, 330f, pTeks)
        pTeks.typeface = tfSedang
        pTeks.textSize = 26f
        pTeks.letterSpacing = 0.14f
        pTeks.color = 0xFF8FA6E0.toInt()
        c.drawText(teksTarikh.uppercase(B.locale), LEBAR - BARIS_X0, 382f, pTeks)
        pTeks.color = alfa(OREN, 0.9f)
        pTeks.textSize = 22f
        val solat = "${Solat.nama(solatSeterus)} ${Solat.format(waktuSolat[solatSeterus])}  ·  $teksBaki"
        c.drawText(solat.uppercase(B.locale), LEBAR - BARIS_X0, 424f, pTeks)
        pTeks.letterSpacing = 0f
        pTeks.textAlign = Paint.Align.LEFT
    }

    // Bahagian hidup: butang atas, butang Sambung, baris kad
    private fun lukisNeon(c: Canvas) {
        val pth = Color.WHITE
        // Butang atas (bulat kecil)
        for (i in urutanAtas) {
            rectAtas(i, k)
            val fokus = zon == 0 && fAtas == i && menu == null
            val sk = skala["a$i"] ?: 1f
            c.save()
            c.scale(sk, sk, k.centerX(), k.centerY())
            pIsi.color = if (fokus) alfa(OREN, 0.22f) else putih(0.08f)
            c.drawCircle(k.centerX(), k.centerY(), 32f, pIsi)
            pGaris.color = if (fokus) OREN else putih(0.2f)
            pGaris.strokeWidth = if (fokus) 3f else 2f
            c.drawCircle(k.centerX(), k.centerY(), 32f, pGaris)
            c.scale(0.62f, 0.62f, k.centerX(), k.centerY())
            if (i == 1) glifGear(c, k.centerX(), k.centerY(), pth) else glifRadio(c, k.centerX(), k.centerY(), pth)
            c.restore()
        }
        namaRadio?.let { nama ->
            rectAtas(2, k)
            pTeks.textAlign = Paint.Align.RIGHT
            pTeks.typeface = tfSedang
            pTeks.textSize = 22f
            pTeks.color = putih(0.85f)
            c.drawText(TextUtils.ellipsize(nama, pTeks, 380f, TextUtils.TruncateAt.END).toString(), k.left - 22f, 88f, pTeks)
            pTeks.typeface = tfBiasa
            pTeks.textSize = 18f
            pTeks.color = alfa(OREN, 0.85f)
            c.drawText(if (radioMemuat) B.t("Menyambung…", "Connecting…") else B.t("● Radio langsung", "● Live radio"), k.left - 22f, 114f, pTeks)
            pTeks.textAlign = Paint.Align.LEFT
        }

        // Butang "Sambung <app terakhir>"
        val akhir = appTerakhir()
        if (akhir != null) {
            pTeks.typeface = tfSedang
            pTeks.textSize = 30f
            val nama = TextUtils.ellipsize(akhir.label, pTeks, 420f, TextUtils.TruncateAt.END).toString()
            val w = max(pTeks.measureText(nama), 140f) + 140f
            pillK.set(BARIS_X0, 446f, BARIS_X0 + w, 524f)
            val fokus = zon == 3 && menu == null
            val sk = skala["pill"] ?: 1f
            c.save()
            c.scale(sk, sk, pillK.left, pillK.centerY())
            val kini = SystemClock.uptimeMillis()
            if (fokus) {
                lukisCahayaBelakang(c, pillK, 39f, kini)
                pIsi.color = 0xFF2A2A55.toInt()
                c.drawRoundRect(pillK, 39f, 39f, pIsi)
                lukisBingkaiLari(c, pillK, 39f, 3.5f, kini)
            } else {
                pIsi.color = 0x66101636
                c.drawRoundRect(pillK, 39f, 39f, pIsi)
                pGaris.color = OREN
                pGaris.strokeWidth = 3f
                c.drawRoundRect(pillK, 39f, 39f, pGaris)
            }
            val bx = pillK.left + 40f
            val by = pillK.centerY()
            pIsi.color = OREN
            c.drawCircle(bx, by, 22f, pIsi)
            path2.reset()
            path2.moveTo(bx - 6f, by - 10f); path2.lineTo(bx + 10f, by); path2.lineTo(bx - 6f, by + 10f); path2.close()
            pIsi.color = 0xFF101636.toInt()
            c.drawPath(path2, pIsi)
            pTeks.textSize = 16f
            pTeks.letterSpacing = 0.2f
            pTeks.color = 0xFF8FA6E0.toInt()
            c.drawText(B.t("SAMBUNG", "CONTINUE"), bx + 40f, by - 8f, pTeks)
            pTeks.letterSpacing = 0f
            pTeks.textSize = 30f
            pTeks.color = pth
            c.drawText(nama, bx + 40f, by + 26f, pTeks)
            c.restore()
        } else pillK.setEmpty()

        // Baris kad app (kad yang difokus dilukis paling atas)
        if (!sudahMuat) return
        val kini = SystemClock.uptimeMillis()
        var fokusI = -1
        for (i in 0 until bilKad) {
            rectKad(i, k)
            if (k.right < -40f || k.left > LEBAR + 40f) continue
            if (zon == 1 && i == fBaris && menu == null) { fokusI = i; continue }
            lukisKad(c, baris.getOrNull(i), i, k, false, kini)
        }
        if (fokusI >= 0) { rectKad(fokusI, k); lukisKad(c, baris.getOrNull(fokusI), fokusI, k, true, kini) }
        lukisKataKecil(c, kini)
    }

    // Kata-kata kecil di bawah baris kad, bertukar setiap 30 saat dengan pudar
    private val kataNeon = Kata.SENARAI.shuffled()

    private fun lukisKataKecil(c: Canvas, kini: Long) {
        val masa = System.currentTimeMillis()
        val q = kataNeon[((masa / KATA_MS) % kataNeon.size).toInt()]
        val dalam = (masa % KATA_MS).toFloat()
        val a = if (animIkon) minOf(1f, dalam / 1200f, (KATA_MS - dalam) / 1200f).coerceIn(0f, 1f) else 1f
        pTeks.textAlign = Paint.Align.LEFT
        pTeks.typeface = tfBiasa
        pTeks.textSize = 24f
        val sumber = "  —  ${q.sumber}"
        val ruang = LEBAR - 2 * BARIS_X0 - pTeks.measureText(sumber)
        val teks = TextUtils.ellipsize("“${q.teks}”", pTeks, ruang, TextUtils.TruncateAt.END).toString()
        pTeks.color = alfa(0xFFB8C6F0.toInt(), 0.85f * a)
        val y = BARIS_Y + KAD_H + 110f
        c.drawText(teks, BARIS_X0, y, pTeks)
        pTeks.color = alfa(OREN, 0.75f * a)
        c.drawText(sumber, BARIS_X0 + pTeks.measureText(teks), y, pTeks)
    }

    // Laci "Semua app": grid penuh atas latar Neon
    private fun lukisLaci(c: Canvas) {
        pTeks.setShadowLayer(0f, 0f, 0f, 0)
        pTeks.textAlign = Paint.Align.LEFT
        pTeks.typeface = Huruf.tebal()
        pTeks.textSize = 64f
        pTeks.color = Color.WHITE
        val tajuk = B.t("Semua ", "All ")
        c.drawText(tajuk, BARIS_X0, 170f, pTeks)
        pTeks.color = OREN
        c.drawText(B.t("app", "apps"), BARIS_X0 + pTeks.measureText(tajuk), 170f, pTeks)
        pTeks.textAlign = Paint.Align.RIGHT
        pTeks.typeface = tfBiasa
        pTeks.textSize = 22f
        pTeks.color = 0xFF8FA6E0.toInt()
        c.drawText(B.t("Tekan Back untuk kembali  ·  Tekan lama OK untuk tambah ke kegemaran",
            "Press Back to return  ·  Long-press OK to add to favourites"), LEBAR - BARIS_X0, 168f, pTeks)
        pTeks.textAlign = Paint.Align.LEFT
        lukisGrid(c)
        lukisTitik(c)
        lukisLensa(c)
        if (zon == 1 && menu == null) apps.getOrNull(fGrid)?.let { a ->
            rectGrid(fGrid, k2)
            lukisIkon(c, a, k2, skala[a.kunciGrid] ?: 1f, true, true)
        }
    }

    private fun lukisKad(c: Canvas, a: App?, i: Int, kotak: RectF, fokus: Boolean, kini: Long) {
        val sk = skala[if (a != null) "n" + a.pakej else "nsemua"] ?: 1f
        val f = if (animIkon && fokus) ((kini - fokusMs) / LOMPAT_MS.toFloat()).coerceIn(0f, 1f) else 1f
        val lompat = if (f < 1f) -sin(f * 3.1416f) * 16f * (1f - f * 0.5f) else 0f
        c.save()
        c.translate(0f, lompat)
        c.scale(sk, sk, kotak.centerX(), kotak.bottom)
        if (fokus) {
            lukisCahayaBelakang(c, kotak, 30f, kini)
            pIsi.color = 0xFF27306A.toInt()
            c.drawRoundRect(kotak, 30f, 30f, pIsi)
            lukisBingkaiLari(c, kotak, 30f, 4.5f, kini)
        } else {
            pIsi.color = putih(0.09f)
            c.drawRoundRect(kotak, 30f, 30f, pIsi)
            pGaris.color = putih(0.18f)
            pGaris.strokeWidth = 2f
            c.drawRoundRect(kotak, 30f, 30f, pGaris)
        }
        if (a == null) {
            // Kad "Semua app": empat petak bulat
            val cx = kotak.centerX()
            val cy = kotak.top + 103f
            pIsi.color = OREN
            for (dx in listOf(-28f, 28f)) for (dy in listOf(-28f, 28f)) {
                c.drawRoundRect(cx + dx - 22f, cy + dy - 22f, cx + dx + 22f, cy + dy + 22f, 12f, 12f, pIsi)
            }
            pTeks.textAlign = Paint.Align.CENTER
            pTeks.typeface = if (fokus) tfSedang else tfBiasa
            pTeks.textSize = 22f
            pTeks.color = putih(if (fokus) 1f else 0.75f)
            c.drawText(B.t("Semua app", "All apps"), cx, kotak.bottom - 26f, pTeks)
            pTeks.textAlign = Paint.Align.LEFT
            c.restore()
            return
        }
        // Nombor kecil di bucu
        pTeks.textAlign = Paint.Align.RIGHT
        pTeks.typeface = tfSedang
        pTeks.textSize = 20f
        pTeks.color = if (fokus) OREN else putih(0.45f)
        c.drawText("${i + 1}", kotak.right - 18f, kotak.top + 34f, pTeks)
        // Ikon dan nama
        val saiz = 118f
        k2.set(kotak.centerX() - saiz / 2, kotak.top + 44f, kotak.centerX() + saiz / 2, kotak.top + 44f + saiz)
        c.drawBitmap(a.ikon, null, k2, pBmp)
        pTeks.textAlign = Paint.Align.CENTER
        pTeks.typeface = if (fokus) tfSedang else tfBiasa
        pTeks.textSize = 22f
        pTeks.color = putih(if (fokus) 1f else 0.75f)
        c.drawText(TextUtils.ellipsize(a.label, pTeks, KAD_W - 28f, TextUtils.TruncateAt.END).toString(),
            kotak.centerX(), kotak.bottom - 26f, pTeks)
        pTeks.textAlign = Paint.Align.LEFT
        c.restore()
    }

    // ---------- Tema Cuaca ----------

    private fun lukisCuaca(c: Canvas) {
        val kini = SystemClock.uptimeMillis()
        val k0 = keadaan()
        val m0 = masaLangit()
        val pal = Langit.palet(k0, m0)
        // Semak jenis rangkaian sekali setiap 10 saat
        if (kini - rangkaianMs > 10_000L) { rangkaian = act.jenisRangkaian(); rangkaianMs = kini }

        // Pil kecil (bila bar tak dibuka)
        if (barT < 0.99f) {
            val a = 1f - barT
            k.set(PIL_X, 56f, LEBAR - 96f, 120f)
            pIsi.color = alfa(pal.kaca, 0.8f * a)
            c.drawRoundRect(k, 32f, 32f, pIsi)
            pTeks.textAlign = Paint.Align.LEFT
            pTeks.typeface = tfSedang
            pTeks.textSize = 30f
            pTeks.color = putih(a)
            c.drawText(teksMasa, k.left + 26f, k.centerY() + 11f, pTeks)
            val xs = k.left + 40f + pTeks.measureText(teksMasa)
            c.save(); c.translate(xs + 22f, k.centerY()); c.scale(0.55f, 0.55f)
            glifCuaca(c, k0, m0, 0f, 0f, putih(a)); c.restore()
            pTeks.textSize = 26f
            suhu?.let { c.drawText("${it.toInt()}°", xs + 52f, k.centerY() + 10f, pTeks) }
            c.save(); c.translate(k.right - 36f, k.centerY()); c.scale(0.5f, 0.5f)
            glifGear(c, 0f, 0f, putih(a)); c.restore()
        }

        // Bar widget besar (bila fokus di atas)
        if (barT > 0.01f) {
            val a = barT
            c.save()
            c.translate(0f, -30f * (1f - a))
            k.set(96f, 56f, LEBAR - 96f, 256f)
            pIsi.color = alfa(pal.kaca, 0.85f * a)
            c.drawRoundRect(k, 44f, 44f, pIsi)
            pGaris.color = putih(0.12f * a); pGaris.strokeWidth = 2f
            c.drawRoundRect(k, 44f, 44f, pGaris)

            // Jam bertindan
            pTeks.textAlign = Paint.Align.CENTER
            pTeks.typeface = tfBiasa
            pTeks.textSize = 20f
            pTeks.color = putih(0.75f * a)
            c.drawText(teksTarikh.uppercase(B.locale), 220f, 100f, pTeks)
            val bahagian = teksMasa.split(":")
            pTeks.typeface = Huruf.tebal()
            pTeks.textSize = 66f
            pTeks.color = putih(a)
            c.drawText(bahagian.getOrElse(0) { "" }.padStart(2, '0'), 220f, 168f, pTeks)
            c.drawText(bahagian.getOrElse(1) { "" }, 220f, 234f, pTeks)

            // Cip: rangkaian dan waktu solat
            cip(c, 340f, 76f, 640f, 148f, 0, rangkaian ?: B.t("Tiada sambungan", "No connection"), a, pal)
            cip(c, 340f, 164f, 640f, 236f, 1, "${Solat.nama(solatSeterus)} ${Solat.format(waktuSolat[solatSeterus])}", a, pal)

            // Blok media (radio)
            blok(c, 2, a, pal)
            pTeks.textAlign = Paint.Align.LEFT
            pTeks.typeface = tfSedang
            pTeks.textSize = 30f
            pTeks.color = putih(a)
            val tajuk = namaRadio ?: "Radio"
            c.drawText(TextUtils.ellipsize(tajuk, pTeks, 400f, TextUtils.TruncateAt.END).toString(), 694f, 132f, pTeks)
            pTeks.typeface = tfBiasa
            pTeks.textSize = 20f
            pTeks.color = putih(0.7f * a)
            c.drawText(if (namaRadio != null) B.t("Sedang dimainkan · OK untuk henti", "Playing · OK to stop")
                else B.t("OK untuk pilih stesen", "OK to choose a station"), 694f, 166f, pTeks)
            pIsi.color = putih(0.2f * a)
            c.drawRoundRect(694f, 196f, 1150f, 201f, 3f, 3f, pIsi)
            c.save(); c.translate(1190f, 156f); c.scale(0.9f, 0.9f)
            pIsi.color = putih(0.9f * a); c.drawCircle(0f, 0f, 30f, pIsi)
            if (namaRadio != null) glifMain(c, 1, 0f, 0f, pal.kaca or 0xFF000000.toInt())
            else glifMain(c, 2, 3f, 0f, pal.kaca or 0xFF000000.toInt())
            c.restore()

            // Blok cuaca
            blok(c, 0, a, pal)
            c.save(); c.translate(1320f, 140f)
            glifCuaca(c, k0, m0, 0f, 0f, putih(a)); c.restore()
            pTeks.textAlign = Paint.Align.LEFT
            pTeks.typeface = Huruf.tebal()
            pTeks.textSize = 54f
            pTeks.color = putih(a)
            c.drawText(suhu?.let { "${it.toInt()}°" } ?: "—", 1380f, 160f, pTeks)
            pTeks.typeface = tfBiasa
            pTeks.textSize = 20f
            pTeks.color = putih(0.75f * a)
            c.drawText(Langit.nama(k0, m0) + (if (cuacaManual >= 0) " ·  " + B.t("manual", "manual") else ""), 1290f, 204f, pTeks)
            c.drawText(namaLokasi, 1290f, 226f, pTeks)

            // Butang tetapan
            rectAtas(1, k)
            val fT = zon == 0 && fAtas == 1 && menu == null
            pIsi.color = if (fT) Color.WHITE else putih(0.14f * a)
            c.drawCircle(k.centerX(), k.centerY(), 50f, pIsi)
            if (fT) { pGaris.color = pal.aksen; pGaris.strokeWidth = 4f; c.drawCircle(k.centerX(), k.centerY(), 54f, pGaris) }
            glifGear(c, k.centerX(), k.centerY(), if (fT) 0xFF1C1C1E.toInt() else putih(a))
            c.restore()
        }

        // Dok kaca dengan pil app
        k.set(96f, DOKC_Y - 18f, LEBAR - 96f, DOKC_Y + PIL_H + 18f)
        pIsi.color = alfa(pal.kaca, 0.8f)
        c.drawRoundRect(k, 52f, 52f, pIsi)
        pGaris.color = putih(0.12f); pGaris.strokeWidth = 2f
        c.drawRoundRect(k, 52f, 52f, pGaris)
        var fokusI = -1
        for (i in 0 until bilKad) {
            rectKad(i, k)
            if (k.right < 96f || k.left > LEBAR - 96f) continue
            if (zon == 1 && i == fBaris && menu == null) { fokusI = i; continue }
            lukisPil(c, baris.getOrNull(i), k, false, pal, kini)
        }
        if (fokusI >= 0) { rectKad(fokusI, k); lukisPil(c, baris.getOrNull(fokusI), k, true, pal, kini) }
    }

    private fun cip(c: Canvas, l: Float, t: Float, r: Float, b: Float, jenis: Int, teks: String, a: Float, pal: Langit.Palet) {
        k2.set(l, t, r, b)
        pIsi.color = putih(0.1f * a)
        c.drawRoundRect(k2, 36f, 36f, pIsi)
        val cx = l + 36f
        val cy = (t + b) / 2
        pIsi.color = alfa(pal.aksen, 0.9f * a)
        c.drawCircle(cx, cy, 22f, pIsi)
        c.save(); c.translate(cx, cy); c.scale(0.5f, 0.5f)
        if (jenis == 0) glifWifi(c, 0f, -4f, 0xFF1C1C1E.toInt()) else glifBulan(c, 0f, 0f, 0xFF1C1C1E.toInt())
        c.restore()
        pTeks.textAlign = Paint.Align.LEFT
        pTeks.typeface = tfSedang
        pTeks.textSize = 22f
        pTeks.color = putih(a)
        c.drawText(TextUtils.ellipsize(teks, pTeks, r - l - 84f, TextUtils.TruncateAt.END).toString(), cx + 36f, cy + 8f, pTeks)
    }

    private fun blok(c: Canvas, i: Int, a: Float, pal: Langit.Palet) {
        rectAtas(i, k)
        val fokus = zon == 0 && fAtas == i && menu == null
        pIsi.color = putih((if (fokus) 0.22f else 0.08f) * a)
        c.drawRoundRect(k, 36f, 36f, pIsi)
        if (fokus) {
            pGaris.color = pal.aksen
            pGaris.strokeWidth = 4f
            c.drawRoundRect(k, 36f, 36f, pGaris)
        }
    }

    private fun lukisPil(c: Canvas, a: App?, kotak: RectF, fokus: Boolean, pal: Langit.Palet, kini: Long) {
        val sk = skala[if (a != null) "n" + a.pakej else "nsemua"] ?: 1f
        c.save()
        c.scale(sk * 0.95f + 0.05f, sk * 0.95f + 0.05f, kotak.centerX(), kotak.centerY())
        if (fokus) {
            bitmapCahaya(kotak.width(), kotak.height(), 34f, pal.aksen)?.let { b ->
                kCahaya.set(kotak.left - 70f, kotak.top - 70f, kotak.right + 70f, kotak.bottom + 70f)
                pCahaya.alpha = (255 * 0.7f * denyut(kini)).toInt()
                c.drawBitmap(b, null, kCahaya, pCahaya)
            }
        }
        pathBanner.reset()
        pathBanner.addRoundRect(kotak, 34f, 34f, Path.Direction.CW)
        pIsi.color = if (fokus) 0xFF2A2D3A.toInt() else putih(0.12f)
        c.drawPath(pathBanner, pIsi)
        val ban = a?.banner
        if (ban != null) {
            // Potong banner 16:9 ke bentuk pil (bahagian tengah)
            val tinggi = ban.width * kotak.height() / kotak.width()
            val atas = ((ban.height - tinggi) / 2).toInt().coerceAtLeast(0)
            k2.set(kotak)
            c.save(); c.clipPath(pathBanner)
            c.drawBitmap(ban, android.graphics.Rect(0, atas, ban.width, (atas + tinggi).toInt().coerceAtMost(ban.height)), k2, pBanner)
            c.restore()
        } else if (a != null) {
            k2.set(kotak.left + 18f, kotak.centerY() - 30f, kotak.left + 78f, kotak.centerY() + 30f)
            c.drawBitmap(a.ikon, null, k2, pBmp)
            pTeks.textAlign = Paint.Align.LEFT
            pTeks.typeface = tfSedang
            pTeks.textSize = 22f
            pTeks.color = Color.WHITE
            c.drawText(TextUtils.ellipsize(a.label, pTeks, kotak.width() - 104f, TextUtils.TruncateAt.END).toString(),
                kotak.left + 92f, kotak.centerY() + 8f, pTeks)
        } else {
            // Pil "+" = Semua app
            pGaris.color = Color.WHITE; pGaris.strokeWidth = 5f
            c.drawLine(kotak.centerX() - 18f, kotak.centerY(), kotak.centerX() + 18f, kotak.centerY(), pGaris)
            c.drawLine(kotak.centerX(), kotak.centerY() - 18f, kotak.centerX(), kotak.centerY() + 18f, pGaris)
        }
        if (fokus) {
            pGaris.color = pal.aksen
            pGaris.strokeWidth = 5f
            c.drawPath(pathBanner, pGaris)
            pTeks.textAlign = Paint.Align.CENTER
            pTeks.typeface = tfSedang
            pTeks.textSize = 22f
            pTeks.color = Color.WHITE
            pTeks.setShadowLayer(8f, 0f, 2f, hitam(0.5f))
            c.drawText(a?.label ?: B.t("Semua app", "All apps"), kotak.centerX(), kotak.top - 30f, pTeks)
            pTeks.setShadowLayer(0f, 0f, 0f, 0)
        }
        pTeks.textAlign = Paint.Align.LEFT
        c.restore()
    }

    private fun glifCuaca(c: Canvas, k: Langit.Keadaan, m: Langit.Masa, cx: Float, cy: Float, warna: Int) {
        pGlif.color = warna
        pGlif.style = Paint.Style.FILL
        val awan = k != Langit.Keadaan.CERAH
        if (!awan || k == Langit.Keadaan.BERAWAN) {
            if (m == Langit.Masa.MALAM) glifBulan(c, cx + (if (awan) -10f else 0f), cy - (if (awan) 10f else 0f), warna)
            else {
                val sx = cx + (if (awan) -12f else 0f)
                val sy = cy - (if (awan) 12f else 0f)
                c.drawCircle(sx, sy, 13f, pGlif)
                pGlif.strokeWidth = 4f
                pGlif.strokeCap = Paint.Cap.ROUND
                for (j in 0 until 8) {
                    val sud = j * Math.PI / 4
                    c.drawLine(sx + 19f * Math.cos(sud).toFloat(), sy + 19f * Math.sin(sud).toFloat(),
                        sx + 26f * Math.cos(sud).toFloat(), sy + 26f * Math.sin(sud).toFloat(), pGlif)
                }
            }
        }
        if (awan) {
            pGlif.color = warna
            c.drawCircle(cx - 10f, cy + 6f, 12f, pGlif)
            c.drawCircle(cx + 4f, cy, 16f, pGlif)
            c.drawCircle(cx + 18f, cy + 7f, 11f, pGlif)
            c.drawRoundRect(cx - 22f, cy + 4f, cx + 29f, cy + 18f, 7f, 7f, pGlif)
            if (k == Langit.Keadaan.HUJAN || k == Langit.Keadaan.RIBUT) {
                pGlif.strokeWidth = 3.5f
                pGlif.strokeCap = Paint.Cap.ROUND
                for (j in 0..2) c.drawLine(cx - 10f + j * 12f, cy + 24f, cx - 14f + j * 12f, cy + 34f, pGlif)
            }
            if (k == Langit.Keadaan.RIBUT) {
                path2.reset()
                path2.moveTo(cx + 4f, cy + 14f); path2.lineTo(cx - 4f, cy + 28f); path2.lineTo(cx + 3f, cy + 28f)
                path2.lineTo(cx - 3f, cy + 40f); path2.lineTo(cx + 10f, cy + 24f); path2.lineTo(cx + 3f, cy + 24f); path2.close()
                pGlif.color = 0xFFFFD60A.toInt()
                c.drawPath(path2, pGlif)
            }
        }
    }

    // ---------- Tema Panggung ----------

    // Pemandangan penuh skrin yang zum dan anjak perlahan
    private fun lukisWallPanggung(c: Canvas) {
        val w = wall ?: return
        val t = (SystemClock.uptimeMillis() % 3_600_000L) / 1000f
        val z = if (animIkon) 1.06f + 0.04f * sin(t / 19f) else 1.06f
        val dx = if (animIkon) 34f * sin(t / 27f) else 0f
        val ww = LEBAR * z
        val hh = TINGGI * z
        kWall.set((LEBAR - ww) / 2 + dx, (TINGGI - hh) / 2, (LEBAR + ww) / 2 + dx, (TINGGI + hh) / 2)
        pBmp.alpha = 255
        c.drawBitmap(w, null, kWall, pBmp)
        // Gelap di atas (jam) dan di bawah (rak) supaya tulisan jelas
        pIsi.shader = android.graphics.LinearGradient(0f, 0f, 0f, 260f, hitam(0.45f), hitam(0f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, LEBAR, 260f, pIsi)
        pIsi.shader = android.graphics.LinearGradient(0f, 480f, 0f, TINGGI, hitam(0f), hitam(0.55f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 480f, LEBAR, TINGGI, pIsi)
        pIsi.shader = null
    }

    // ===== Tema Sorotan: dok ikon di bawah, kad pratonton besar, latar ikut warna app =====
    private class Ambien(val kabur: Bitmap, val warna: Int)
    private val ambienCache = HashMap<String, Ambien>()
    private var ambienKini: Ambien? = null
    private var ambienLama: Ambien? = null
    private var ambienKunci: String? = null
    private var ambienT = 1f
    private val pAmbien = Paint(Paint.FILTER_BITMAP_FLAG)
    private val SOR_KAD = RectF(300f, 92f, 1620f, 712f)

    private fun ambienUntuk(a: App?): Ambien? {
        val kunci = a?.pakej ?: "#semua"
        ambienCache[kunci]?.let { return it }
        val sumber = a?.banner ?: a?.ikon ?: baris.firstOrNull { it.banner != null }?.banner ?: return null
        val asas = Bitmap.createScaledBitmap(sumber, 192, (192f * sumber.height / sumber.width).toInt().coerceAtLeast(8), true)
        val am = Ambien(runCatching { Kabur.buat(asas) }.getOrDefault(asas), SesiMedia.warnaUtama(a?.ikon ?: sumber))
        ambienCache[kunci] = am
        return am
    }

    private fun kemasAmbien() {
        val a = baris.getOrNull(fBaris)
        val kunci = a?.pakej ?: "#semua"
        if (kunci == ambienKunci) return
        ambienKunci = kunci
        ambienLama = ambienKini
        ambienKini = ambienUntuk(a)
        ambienT = 0f
    }

    private fun lukisSatuAmbien(c: Canvas, am: Ambien, alfa: Float) {
        // Gambar kabur memenuhi skrin, kemudian cahaya warna app dari bawah kiri & kanan
        val b = am.kabur
        val sk = max(LEBAR / b.width, TINGGI / b.height) * 1.15f
        val w = b.width * sk
        val h = b.height * sk
        kWall.set((LEBAR - w) / 2, (TINGGI - h) / 2, (LEBAR + w) / 2, (TINGGI + h) / 2)
        pAmbien.alpha = (alfa * 80).toInt()
        c.drawBitmap(b, null, kWall, pAmbien)
        pIsi.color = Color.WHITE
        pIsi.alpha = (alfa * 255).toInt()
        pIsi.shader = RadialGradient(0f, TINGGI, 1100f, intArrayOf(alfa(am.warna, 0.6f), alfa(am.warna, 0f)), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, LEBAR, TINGGI, pIsi)
        pIsi.shader = RadialGradient(LEBAR, TINGGI * 0.75f, 900f, intArrayOf(alfa(am.warna, 0.42f), alfa(am.warna, 0f)), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, LEBAR, TINGGI, pIsi)
        pIsi.shader = null
        pIsi.alpha = 255
    }

    private fun lukisAmbien(c: Canvas) {
        kemasAmbien()
        c.drawColor(0xFF050507.toInt())
        val t = ambienT
        ambienLama?.let { if (t < 1f) lukisSatuAmbien(c, it, 1f - t) }
        ambienKini?.let { lukisSatuAmbien(c, it, t) }
        // Gelapkan supaya kad dan dok menonjol
        pIsi.shader = android.graphics.LinearGradient(0f, 0f, 0f, TINGGI, intArrayOf(hitam(0.55f), hitam(0.35f), hitam(0.55f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, LEBAR, TINGGI, pIsi)
        pIsi.shader = null
    }

    private fun lukisSorotan(c: Canvas) {
        val kini = SystemClock.uptimeMillis()
        val a = baris.getOrNull(fBaris)
        // Jam & tarikh di atas kanan
        pTeks.textAlign = Paint.Align.RIGHT
        pTeks.setShadowLayer(10f, 0f, 2f, hitam(0.4f))
        pTeks.typeface = tfSedang
        pTeks.textSize = 46f
        pTeks.color = Color.WHITE
        c.drawText(teksMasa, 1846f, 132f, pTeks)
        pTeks.typeface = tfBiasa
        pTeks.textSize = 20f
        pTeks.color = putih(0.7f)
        c.drawText(teksTarikh, 1846f, 160f, pTeks)
        pTeks.setShadowLayer(0f, 0f, 0f, 0)
        // Butang tetapan kecil
        rectAtas(1, k)
        val fAt = zon == 0 && menu == null
        val sa = skala["a1"] ?: 1f
        c.save(); c.scale(sa, sa, k.centerX(), k.centerY())
        pIsi.color = if (fAt) Color.WHITE else putih(0.14f)
        c.drawCircle(k.centerX(), k.centerY(), 30f, pIsi)
        c.save(); c.scale(0.62f, 0.62f, k.centerX(), k.centerY())
        glifGear(c, k.centerX(), k.centerY(), if (fAt) 0xFF1C1C1E.toInt() else Color.WHITE)
        c.restore(); c.restore()

        lukisKadSorotan(c, a)
        lukisPilSorotan(c, a)
        lukisDokSorotan(c, kini)
    }

    private fun lukisKadSorotan(c: Canvas, a: App?) {
        val kad = SOR_KAD
        // Bayang & badan kad
        bitmapCahaya(kad.width(), kad.height(), 40f, 0xFF000000.toInt())?.let { b ->
            kCahaya.set(kad.left - 80f, kad.top - 40f, kad.right + 80f, kad.bottom + 110f)
            pCahaya.alpha = 170
            c.drawBitmap(b, null, kCahaya, pCahaya)
        }
        path.reset()
        path.addRoundRect(kad, 40f, 40f, Path.Direction.CW)
        c.save()
        c.clipPath(path)
        pIsi.color = 0xFF16171B.toInt()
        c.drawRect(kad, pIsi)
        val am = ambienKini
        if (am != null) {
            val b = am.kabur
            val sk = max(kad.width() / b.width, kad.height() / b.height)
            k.set(kad.centerX() - b.width * sk / 2, kad.centerY() - b.height * sk / 2, kad.centerX() + b.width * sk / 2, kad.centerY() + b.height * sk / 2)
            pAmbien.alpha = 110
            c.drawBitmap(b, null, k, pAmbien)
        }
        pIsi.shader = android.graphics.LinearGradient(0f, kad.top, 0f, kad.bottom, intArrayOf(hitam(0.25f), hitam(0.45f), hitam(0.8f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(kad, pIsi)
        pIsi.shader = null

        val m = mediaKini()
        if (a == null) lukisKadSemua(c, kad)
        else if (m != null && m.pakej == a.pakej) lukisKadMain(c, kad, m)
        else lukisKadApp(c, kad, a)
        c.restore()
        // Garis tepi kaca
        pGaris.color = putih(0.14f)
        pGaris.strokeWidth = 2f
        c.drawRoundRect(kad, 40f, 40f, pGaris)
    }

    private fun lukisKadApp(c: Canvas, kad: RectF, a: App) {
        val ban = a.banner
        val cx = kad.centerX()
        if (ban != null) {
            k.set(cx - 330f, kad.top + 64f, cx + 330f, kad.top + 64f + 371f)
            bitmapCahaya(k.width(), k.height(), 24f, 0xFF000000.toInt())?.let { b ->
                kCahaya.set(k.left - 60f, k.top - 30f, k.right + 60f, k.bottom + 80f)
                pCahaya.alpha = 160
                c.drawBitmap(b, null, kCahaya, pCahaya)
            }
            pathBanner.reset()
            pathBanner.addRoundRect(k, 24f, 24f, Path.Direction.CW)
            c.save(); c.clipPath(pathBanner)
            c.drawBitmap(ban, null, k, pBanner)
            c.restore()
            pGaris.color = putih(0.2f); pGaris.strokeWidth = 2f
            c.drawRoundRect(k, 24f, 24f, pGaris)
        } else {
            k.set(cx - 130f, kad.top + 90f, cx + 130f, kad.top + 350f)
            c.drawBitmap(a.ikon, null, k, pBmp)
        }
        pTeks.textAlign = Paint.Align.CENTER
        pTeks.setShadowLayer(12f, 0f, 2f, hitam(0.5f))
        pTeks.typeface = Huruf.tebal()
        pTeks.color = Color.WHITE
        muat(a.label, 54f, kad.width() - 120f)
        c.drawText(a.label, cx, kad.bottom - 96f, pTeks)
        pTeks.typeface = tfBiasa
        pTeks.textSize = 24f
        pTeks.color = putih(0.7f)
        c.drawText(B.t("Tekan OK untuk buka  ·  Tekan lama untuk pilihan", "Press OK to open  ·  Long-press for options"), cx, kad.bottom - 52f, pTeks)
        pTeks.setShadowLayer(0f, 0f, 0f, 0)
        pTeks.textAlign = Paint.Align.LEFT
    }

    private fun lukisKadMain(c: Canvas, kad: RectF, m: Media) {
        k.set(kad.left + 70f, kad.top + 70f, kad.left + 70f + 480f, kad.top + 550f)
        lukisSeni(c, m, k, 26f)
        val tx = kad.left + 620f
        pTeks.textAlign = Paint.Align.LEFT
        pTeks.typeface = tfSedang
        pTeks.textSize = 22f
        pTeks.letterSpacing = 0.12f
        pTeks.color = putih(0.7f)
        c.drawText(B.t("SEDANG DIMAINKAN", "NOW PLAYING") + (m.app?.let { " · " + it.uppercase() } ?: ""), tx, kad.top + 200f, pTeks)
        pTeks.letterSpacing = 0f
        pTeks.typeface = Huruf.tebal()
        pTeks.color = Color.WHITE
        muat(m.tajuk, 70f, kad.right - tx - 60f)
        c.drawText(TextUtils.ellipsize(m.tajuk, pTeks, kad.right - tx - 60f, TextUtils.TruncateAt.END).toString(), tx, kad.top + 290f, pTeks)
        pTeks.typeface = tfSedang
        pTeks.textSize = 34f
        pTeks.color = putih(0.85f)
        c.drawText(TextUtils.ellipsize(m.artis, pTeks, kad.right - tx - 60f, TextUtils.TruncateAt.END).toString(), tx, kad.top + 345f, pTeks)
        lukisKemajuan(c, m, tx, kad.right - 70f, kad.top + 440f)
        if (m.main && m.dur > 0) postInvalidateDelayed(1000)
    }

    private fun lukisKadSemua(c: Canvas, kad: RectF) {
        val x0 = kad.left + 64f
        pTeks.textAlign = Paint.Align.LEFT
        pTeks.typeface = Huruf.tebal()
        pTeks.textSize = 60f
        pTeks.color = Color.WHITE
        c.drawText(B.t("Semua app", "All apps"), x0, kad.top + 300f, pTeks)
        pTeks.typeface = tfBiasa
        pTeks.textSize = 24f
        pTeks.color = putih(0.7f)
        c.drawText(B.t("${apps.size} app dipasang di TV · OK untuk lihat", "${apps.size} apps installed on the TV · OK to view"), x0, kad.top + 344f, pTeks)
        val lain = apps.filter { a -> baris.none { it.pakej == a.pakej } }.sortedByDescending { it.banner != null }.take(5)
        val w = 220f
        val h = 124f
        for ((j, a) in lain.withIndex()) {
            k.set(x0 + j * (w + 22f), kad.top + 390f, x0 + j * (w + 22f) + w, kad.top + 390f + h)
            pathBanner.reset()
            pathBanner.addRoundRect(k, 16f, 16f, Path.Direction.CW)
            val ban = a.banner
            if (ban != null) {
                c.save(); c.clipPath(pathBanner); c.drawBitmap(ban, null, k, pBanner); c.restore()
            } else {
                pIsi.color = putih(0.1f); c.drawPath(pathBanner, pIsi)
                k2.set(k.centerX() - 38f, k.centerY() - 38f, k.centerX() + 38f, k.centerY() + 38f)
                c.drawBitmap(a.ikon, null, k2, pBmp)
            }
        }
    }

    // Pil di bawah kad: "Buka …" dan bilangan app / petunjuk
    private fun lukisPilSorotan(c: Canvas, a: App?) {
        val t1 = if (a != null) B.t("▶  Buka ", "▶  Open ") + a.label else B.t("Lihat semua app", "View all apps")
        val t2 = if (a != null) B.t("Kegemaran ${fBaris + 1} / ${baris.size}", "Favourite ${fBaris + 1} / ${baris.size}") else B.t("${apps.size} app", "${apps.size} apps")
        pTeks.typeface = tfSedang
        pTeks.textSize = 22f
        val w1 = min(pTeks.measureText(t1), 420f) + 48f
        val w2 = pTeks.measureText(t2) + 48f
        val y = SOR_KAD.bottom + 34f
        var x = LEBAR / 2 - (w1 + w2 + 16f) / 2
        k.set(x, y, x + w1, y + 48f)
        Bentuk.kapsul(path, k, 24f)
        pIsi.color = putih(0.92f); c.drawPath(path, pIsi)
        pTeks.textAlign = Paint.Align.CENTER
        pTeks.color = 0xFF1C1C1E.toInt()
        c.drawText(TextUtils.ellipsize(t1, pTeks, 420f, TextUtils.TruncateAt.END).toString(), k.centerX(), k.centerY() + 8f, pTeks)
        x += w1 + 16f
        k.set(x, y, x + w2, y + 48f)
        Bentuk.kapsul(path, k, 24f)
        pIsi.color = putih(0.14f); c.drawPath(path, pIsi)
        pTeks.color = putih(0.85f)
        c.drawText(t2, k.centerX(), k.centerY() + 8f, pTeks)
        pTeks.textAlign = Paint.Align.LEFT
    }

    private fun lukisDokSorotan(c: Canvas, kini: Long) {
        var fokusI = -1
        for (i in 0 until bilKad) {
            rectKad(i, k)
            if (k.right < -40f || k.left > LEBAR + 40f) continue
            if (zon == 1 && i == fBaris && menu == null) { fokusI = i; continue }
            // Ikon makin pudar ke tepi skrin
            val jarak = abs(k.centerX() - LEBAR / 2) / (LEBAR / 2)
            lukisIkonDok(c, baris.getOrNull(i), k, 1f, (1f - jarak * 0.55f).coerceIn(0.3f, 1f), false, kini)
        }
        if (fokusI >= 0) {
            rectKad(fokusI, k)
            val a = baris.getOrNull(fokusI)
            lukisIkonDok(c, a, k, skala[if (a != null) "n" + a.pakej else "nsemua"] ?: 1f, 1f, true, kini)
            pTeks.textAlign = Paint.Align.CENTER
            pTeks.typeface = tfSedang
            pTeks.textSize = 24f
            pTeks.color = Color.WHITE
            pTeks.setShadowLayer(8f, 0f, 2f, hitam(0.6f))
            c.drawText(a?.label ?: B.t("Semua app", "All apps"), k.centerX(), k.bottom + 62f, pTeks)
            pTeks.setShadowLayer(0f, 0f, 0f, 0)
            pTeks.textAlign = Paint.Align.LEFT
        }
    }

    private fun lukisIkonDok(c: Canvas, a: App?, kotak: RectF, sk: Float, alfaI: Float, fokus: Boolean, kini: Long) {
        val f = if (animIkon && fokus) ((kini - fokusMs) / LOMPAT_MS.toFloat()).coerceIn(0f, 1f) else 1f
        val lompat = if (fokus && f < 1f) -sin(f * 3.1416f) * 14f * (1f - f * 0.5f) else 0f
        c.save()
        c.translate(0f, lompat)
        c.scale(sk, sk, kotak.centerX(), kotak.bottom)
        if (fokus) {
            bitmapCahaya(kotak.width(), kotak.height(), 30f, 0xFF000000.toInt())?.let { b ->
                kCahaya.set(kotak.left - 40f, kotak.top - 20f, kotak.right + 40f, kotak.bottom + 50f)
                pCahaya.alpha = 140
                c.drawBitmap(b, null, kCahaya, pCahaya)
            }
        }
        pathBanner.reset()
        pathBanner.addRoundRect(kotak, 30f, 30f, Path.Direction.CW)
        if (a != null) {
            c.save(); c.clipPath(pathBanner)
            pIsi.color = alfa(Color.WHITE, 0.12f * alfaI); c.drawRect(kotak, pIsi)
            pBmp.alpha = (alfaI * 255).toInt()
            c.drawBitmap(a.ikon, null, kotak, pBmp)
            pBmp.alpha = 255
            c.restore()
        } else {
            pIsi.color = alfa(0xFF3A3B42.toInt(), alfaI); c.drawPath(pathBanner, pIsi)
            glifGrid(c, kotak.centerX(), kotak.centerY(), alfa(Color.WHITE, alfaI))
        }
        if (fokus) {
            pGaris.color = putih(0.9f); pGaris.strokeWidth = 3f
            c.drawRoundRect(kotak, 30f, 30f, pGaris)
        }
        c.restore()
    }

    private fun lukisPanggung(c: Canvas) {
        val kini = SystemClock.uptimeMillis()
        val pth = Color.WHITE
        val m = mediaKini()
        // Cahaya warna kulit album menyimbah latar (seperti lampu pentas)
        if (m != null) lukisSimbah(c, m)
        if (besar && m != null) { lukisBesar(c, m); lukisPilAtas(c); return }

        // Atas kiri: jam | tarikh, dan waktu solat seterusnya
        pTeks.setShadowLayer(12f, 0f, 2f, hitam(0.4f))
        pTeks.textAlign = Paint.Align.LEFT
        pTeks.typeface = tfSedang
        pTeks.textSize = 40f
        pTeks.color = pth
        c.drawText(teksMasa, RAK_X0, 104f, pTeks)
        var x = RAK_X0 + pTeks.measureText(teksMasa) + 18f
        pIsi.color = putih(0.7f)
        c.drawRect(x, 72f, x + 3f, 108f, pIsi)
        x += 21f
        pTeks.typeface = tfBiasa
        c.drawText(teksTarikh, x, 104f, pTeks)
        pTeks.textSize = 24f
        pTeks.color = putih(0.8f)
        c.drawText("${Solat.nama(solatSeterus)} ${Solat.format(waktuSolat[solatSeterus])}  ·  $teksBaki", RAK_X0, 148f, pTeks)
        pTeks.setShadowLayer(0f, 0f, 0f, 0)

        if (m != null) lukisSedangMain(c, m)
        lukisRak(c, kini)
        if (panel) lukisPanel(c)
        lukisPilAtas(c)
        if (m != null && m.main && m.dur > 0) postInvalidateDelayed(1000)
    }

    private val pSimbah = Paint(Paint.ANTI_ALIAS_FLAG)
    private var simbahWarna = 0
    private var simbahBesar = false

    private fun lukisSimbah(c: Canvas, m: Media) {
        if (simbahWarna != m.warna || simbahBesar != besar) {
            simbahWarna = m.warna
            simbahBesar = besar
            val cx = if (besar) 420f else 520f
            val cy = if (besar) 460f else 560f
            pSimbah.shader = RadialGradient(cx, cy, if (besar) 1500f else 1100f,
                intArrayOf(alfa(m.warna, if (besar) 0.85f else 0.62f), alfa(m.warna, if (besar) 0.45f else 0.22f), alfa(m.warna, 0f)),
                floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        }
        if (besar) c.drawColor(hitam(0.55f))
        c.drawRect(0f, 0f, LEBAR, TINGGI, pSimbah)
    }

    private val pSeni = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val pathSeni = Path()

    /** Kulit album (atau kulit radio berwarna jika tiada gambar). */
    private fun lukisSeni(c: Canvas, m: Media, kotak: RectF, r: Float) {
        bitmapCahaya(kotak.width(), kotak.height(), r, 0xFF000000.toInt())?.let { b ->
            kCahaya.set(kotak.left - 40f, kotak.top - 20f, kotak.right + 40f, kotak.bottom + 60f)
            pCahaya.alpha = 120
            c.drawBitmap(b, null, kCahaya, pCahaya)
        }
        pathSeni.reset()
        pathSeni.addRoundRect(kotak, r, r, Path.Direction.CW)
        val seni = m.seni
        if (seni != null) {
            c.save()
            c.clipPath(pathSeni)
            // Potong tengah supaya segi empat sama
            val sisi = min(seni.width, seni.height)
            val sx = (seni.width - sisi) / 2
            val sy = (seni.height - sisi) / 2
            kSrc.set(sx, sy, sx + sisi, sy + sisi)
            c.drawBitmap(seni, kSrc, kotak, pSeni)
            c.restore()
        } else {
            pIsi.color = Color.WHITE
            pIsi.shader = android.graphics.LinearGradient(kotak.left, kotak.top, kotak.right, kotak.bottom, 0xFFFF8A3D.toInt(), m.warna, Shader.TileMode.CLAMP)
            c.drawPath(pathSeni, pIsi)
            pIsi.shader = null
            val sk = kotak.width() / 115f
            c.save()
            c.scale(sk, sk, kotak.centerX(), kotak.centerY())
            glifRadio(c, kotak.centerX(), kotak.centerY(), Color.WHITE)
            c.restore()
        }
    }
    private val kSrc = android.graphics.Rect()

    private fun masaLagu(ms: Long): String {
        val d = (ms / 1000).toInt()
        return "%d:%02d".format(d / 60, d % 60)
    }

    // Widget "Sedang dimainkan": kulit album, tajuk, kawalan dan bar kemajuan
    private fun lukisSedangMain(c: Canvas, m: Media) {
        val pth = Color.WHITE
        k.set(MAIN_X, MAIN_Y - 150f, MAIN_X + 190f, MAIN_Y + 40f)
        lukisSeni(c, m, k, 22f)
        val tx = MAIN_X + 220f
        pTeks.textAlign = Paint.Align.LEFT
        pTeks.setShadowLayer(10f, 0f, 2f, hitam(0.4f))
        pTeks.typeface = Huruf.tebal()
        pTeks.color = pth
        muat(m.tajuk, 50f, 900f)
        c.drawText(TextUtils.ellipsize(m.tajuk, pTeks, 1000f, TextUtils.TruncateAt.END).toString(), tx, MAIN_Y - 96f, pTeks)
        pTeks.typeface = tfBiasa
        pTeks.textSize = 26f
        pTeks.color = putih(0.78f)
        c.drawText(TextUtils.ellipsize(m.artis, pTeks, 900f, TextUtils.TruncateAt.END).toString(), tx, MAIN_Y - 56f, pTeks)
        pTeks.setShadowLayer(0f, 0f, 0f, 0)
        lukisKawalan(c, m, B.t("Dengar", "Listen"))
        lukisKemajuan(c, m, MAIN_X, MAIN_X + 1000f, MAIN_Y + 128f)
    }

    private fun lukisKawalan(c: Canvas, m: Media, labelPil: String) {
        val pth = Color.WHITE
        for (i in 0..3) {
            rectMain(i, k)
            val fokus = zon == 4 && fMain == i && menu == null && !panel
            val sk = skala["m$i"] ?: 1f
            c.save()
            c.scale(sk, sk, k.centerX(), k.centerY())
            Bentuk.kapsul(path, k, k.height() / 2f)
            if (fokus) pIsi.color = pth else pIsi.color = if (i == 3) putih(0.16f) else hitam(0.28f)
            c.drawPath(path, pIsi)
            val warna = if (fokus) 0xFF1C1C1E.toInt() else pth
            if (i < 3) {
                val gi = if (i == 1 && !m.main) 3 else i
                val skg = k.height() / 60f
                c.save()
                c.scale(skg, skg, k.centerX(), k.centerY())
                glifMain(c, gi, k.centerX(), k.centerY(), warna)
                c.restore()
            } else {
                // Butang pil: ikon fon kepala + label
                val cy = k.centerY()
                glifFon(c, k.left + 38f, cy, warna)
                pTeks.textAlign = Paint.Align.LEFT
                pTeks.typeface = tfSedang
                pTeks.textSize = if (besar) 30f else 26f
                pTeks.color = warna
                c.drawText(labelPil, k.left + 66f, cy + pTeks.textSize * 0.36f, pTeks)
            }
            c.restore()
        }
    }

    private fun lukisKemajuan(c: Canvas, m: Media, x0: Float, x1: Float, y: Float) {
        pTeks.textSize = 20f
        pTeks.typeface = tfBiasa
        pTeks.color = putih(0.75f)
        if (m.dur <= 0) {
            pIsi.color = 0xFFFF453A.toInt()
            c.drawCircle(x0 + 6f, y - 7f, 6f, pIsi)
            pTeks.textAlign = Paint.Align.LEFT
            c.drawText(B.t("LANGSUNG", "LIVE"), x0 + 22f, y, pTeks)
            return
        }
        val pos = m.kedudukan()
        val f = (pos.toFloat() / m.dur).coerceIn(0f, 1f)
        pTeks.textAlign = Paint.Align.LEFT
        c.drawText(masaLagu(pos), x0, y - 14f, pTeks)
        pTeks.textAlign = Paint.Align.RIGHT
        c.drawText("-" + masaLagu(m.dur - pos), x1, y - 14f, pTeks)
        pIsi.color = putih(0.25f)
        c.drawRoundRect(x0, y, x1, y + 5f, 3f, 3f, pIsi)
        pIsi.color = putih(0.95f)
        c.drawRoundRect(x0, y, x0 + (x1 - x0) * f, y + 5f, 3f, 3f, pIsi)
        pTeks.textAlign = Paint.Align.LEFT
    }

    // Paparan penuh "Sedang dimainkan"
    private fun lukisBesar(c: Canvas, m: Media) {
        k.set(150f, 230f, 690f, 770f)
        lukisSeni(c, m, k, 30f)
        val tx = 790f
        pTeks.textAlign = Paint.Align.LEFT
        pTeks.setShadowLayer(14f, 0f, 2f, hitam(0.4f))
        pTeks.typeface = tfSedang
        pTeks.textSize = 24f
        pTeks.letterSpacing = 0.12f
        pTeks.color = putih(0.7f)
        c.drawText((B.t("SEDANG DIMAINKAN", "NOW PLAYING") + (m.app?.let { " · " + it.uppercase() } ?: "")), tx, 350f, pTeks)
        pTeks.letterSpacing = 0f
        pTeks.typeface = Huruf.tebal()
        pTeks.color = Color.WHITE
        muat(m.tajuk, 88f, 1000f)
        c.drawText(TextUtils.ellipsize(m.tajuk, pTeks, 1000f, TextUtils.TruncateAt.END).toString(), tx, 450f, pTeks)
        pTeks.typeface = tfSedang
        pTeks.textSize = 38f
        pTeks.color = putih(0.9f)
        c.drawText(TextUtils.ellipsize(m.artis, pTeks, 1000f, TextUtils.TruncateAt.END).toString(), tx, 510f, pTeks)
        if (m.album.isNotEmpty()) {
            pTeks.typeface = tfBiasa
            pTeks.textSize = 28f
            pTeks.color = putih(0.6f)
            c.drawText(TextUtils.ellipsize(m.album, pTeks, 1000f, TextUtils.TruncateAt.END).toString(), tx, 556f, pTeks)
        }
        pTeks.setShadowLayer(0f, 0f, 0f, 0)
        lukisKawalan(c, m, if (m.pakej != null) B.t("Buka app", "Open app") else B.t("Stesen", "Stations"))
        lukisKemajuan(c, m, tx, 1770f, 760f)
        if (m.main && m.dur > 0) postInvalidateDelayed(1000)
    }

    // Butang pil di atas kanan: Kedai, Wi‑Fi, Pusat kawalan, Tetapan
    private fun lukisPilAtas(c: Canvas) {
        for (i in 0..3) {
            rectPilAtas(i, k)
            val fokus = zon == 0 && fAtas == i && menu == null
            val aktif = i == 2 && panel
            val sk = skala["a$i"] ?: 1f
            c.save()
            c.scale(sk, sk, k.centerX(), k.centerY())
            Bentuk.kapsul(path, k, 32f)
            if (fokus || aktif) { pIsi.color = if (fokus) Color.WHITE else putih(0.85f); c.drawPath(path, pIsi) }
            else { kaca.lukis(c, path, k, 1.08f, 0.14f, 1f, 0.6f); pIsi.color = hitam(0.18f); c.drawPath(path, pIsi) }
            val warna = if (fokus || aktif) 0xFF1C1C1E.toInt() else Color.WHITE
            val cy = k.centerY()
            when (i) {
                0, 1 -> {
                    val ix = k.left + 34f
                    c.save()
                    c.scale(0.62f, 0.62f, ix, cy)
                    if (i == 0) glifBeg(c, ix, cy, warna) else glifWifi(c, ix, cy - 4f, warna)
                    c.restore()
                    pTeks.textAlign = Paint.Align.LEFT
                    pTeks.typeface = tfSedang
                    pTeks.textSize = 24f
                    pTeks.color = warna
                    val t = if (i == 0) B.t("Kedai", "Store") else teksJaringan()
                    c.drawText(TextUtils.ellipsize(t, pTeks, k.width() - 74f, TextUtils.TruncateAt.END).toString(), ix + 26f, cy + 9f, pTeks)
                }
                2 -> glifKawalan(c, k.centerX(), cy, warna)
                else -> { c.save(); c.scale(0.8f, 0.8f, k.centerX(), cy); glifGear(c, k.centerX(), cy, warna); c.restore() }
            }
            c.restore()
        }
    }

    private fun glifBeg(c: Canvas, cx: Float, cy: Float, warna: Int) {
        pGlif.color = warna
        pGlif.style = Paint.Style.FILL
        c.drawRoundRect(cx - 20f, cy - 8f, cx + 20f, cy + 24f, 6f, 6f, pGlif)
        pGlif.style = Paint.Style.STROKE
        pGlif.strokeWidth = 4.5f
        k2.set(cx - 11f, cy - 24f, cx + 11f, cy + 2f)
        c.drawArc(k2, 180f, 180f, false, pGlif)
        pGlif.style = Paint.Style.FILL
    }

    private fun glifFon(c: Canvas, cx: Float, cy: Float, warna: Int) {
        pGlif.color = warna
        pGlif.style = Paint.Style.STROKE
        pGlif.strokeWidth = 3.5f
        k2.set(cx - 14f, cy - 15f, cx + 14f, cy + 13f)
        c.drawArc(k2, 180f, 180f, false, pGlif)
        pGlif.style = Paint.Style.FILL
        c.drawRoundRect(cx - 16f, cy - 2f, cx - 8f, cy + 13f, 3f, 3f, pGlif)
        c.drawRoundRect(cx + 8f, cy - 2f, cx + 16f, cy + 13f, 3f, 3f, pGlif)
    }

    private fun glifNota(c: Canvas, cx: Float, cy: Float, warna: Int) {
        pGlif.color = warna
        pGlif.style = Paint.Style.FILL
        c.drawCircle(cx - 12f, cy + 14f, 8f, pGlif)
        c.drawCircle(cx + 14f, cy + 9f, 8f, pGlif)
        c.drawRect(cx - 6f, cy - 18f, cx - 2f, cy + 14f, pGlif)
        c.drawRect(cx + 20f, cy - 23f, cx + 24f, cy + 9f, pGlif)
        path2.reset()
        path2.moveTo(cx - 6f, cy - 18f); path2.lineTo(cx + 24f, cy - 25f); path2.lineTo(cx + 24f, cy - 16f); path2.lineTo(cx - 6f, cy - 9f); path2.close()
        c.drawPath(path2, pGlif)
    }

    private fun glifGrid(c: Canvas, cx: Float, cy: Float, warna: Int) {
        pGlif.color = warna
        pGlif.style = Paint.Style.FILL
        for (dx in listOf(-11f, 11f)) for (dy in listOf(-11f, 11f)) {
            c.drawRoundRect(cx + dx - 8f, cy + dy - 8f, cx + dx + 8f, cy + dy + 8f, 4f, 4f, pGlif)
        }
    }

    // Rak kaca dengan banner app
    private fun lukisRak(c: Canvas, kini: Long) {
        k.set(RAK_X0 - 40f, RAK_Y - 36f, LEBAR - RAK_X0 + 40f, RAK_Y + BANNER_H + 36f)
        Bentuk.kapsul(path, k, 46f)
        kaca.lukis(c, path, k, 1.04f, 0.1f, 1f, 0.5f)
        c.save()
        c.clipPath(path)
        var fokusI = -1
        for (i in 0 until bilKad) {
            rectKad(i, k)
            if (k.right < RAK_X0 - 60f || k.left > LEBAR) continue
            if (zon == 1 && i == fBaris && menu == null && !panel) { fokusI = i; continue }
            lukisBanner(c, baris.getOrNull(i), k, false, kini)
        }
        c.restore()
        // Banner yang dipilih dilukis di luar klip supaya boleh "terangkat"
        if (fokusI >= 0) { rectKad(fokusI, k); lukisBanner(c, baris.getOrNull(fokusI), k, true, kini) }
    }

    private fun lukisBanner(c: Canvas, a: App?, kotak: RectF, fokus: Boolean, kini: Long) {
        val sk = skala[if (a != null) "n" + a.pakej else "nsemua"] ?: 1f
        val f = if (animIkon && fokus) ((kini - fokusMs) / LOMPAT_MS.toFloat()).coerceIn(0f, 1f) else 1f
        val lompat = if (f < 1f) -sin(f * 3.1416f) * 12f * (1f - f * 0.5f) else -10f * (sk - 1f) / 0.12f
        c.save()
        c.translate(0f, if (fokus) lompat else 0f)
        c.scale(sk, sk, kotak.centerX(), kotak.centerY())
        if (fokus) {
            // Bayang lembut di bawah banner yang terangkat
            bitmapCahaya(kotak.width(), kotak.height(), 20f, 0xFF000000.toInt())?.let { b ->
                kCahaya.set(kotak.left - 70f, kotak.top - 50f, kotak.right + 70f, kotak.bottom + 90f)
                pCahaya.alpha = 150
                c.drawBitmap(b, null, kCahaya, pCahaya)
            }
        }
        pathBanner.reset()
        pathBanner.addRoundRect(kotak, 20f, 20f, Path.Direction.CW)
        val ban = a?.banner
        if (ban != null) {
            c.save()
            c.clipPath(pathBanner)
            c.drawBitmap(ban, null, kotak, pBanner)
            c.restore()
        } else {
            // Tiada banner asli: kad kaca dengan ikon dan nama
            kaca.lukis(c, pathBanner, kotak, 1.06f, 0.16f, 1f, 0f)
            if (a != null) {
                k2.set(kotak.left + 22f, kotak.centerY() - 46f, kotak.left + 114f, kotak.centerY() + 46f)
                c.drawBitmap(a.ikon, null, k2, pBmp)
                pTeks.textAlign = Paint.Align.LEFT
                pTeks.typeface = tfSedang
                pTeks.textSize = 26f
                pTeks.color = Color.WHITE
                c.drawText(TextUtils.ellipsize(a.label, pTeks, kotak.width() - 150f, TextUtils.TruncateAt.END).toString(),
                    kotak.left + 132f, kotak.centerY() + 9f, pTeks)
            } else {
                val cx = kotak.centerX() - 70f
                val cy = kotak.centerY()
                pIsi.color = Color.WHITE
                for (dx in listOf(-17f, 17f)) for (dy in listOf(-17f, 17f)) {
                    c.drawRoundRect(cx + dx - 13f, cy + dy - 13f, cx + dx + 13f, cy + dy + 13f, 7f, 7f, pIsi)
                }
                pTeks.textAlign = Paint.Align.LEFT
                pTeks.typeface = tfSedang
                pTeks.textSize = 28f
                pTeks.color = Color.WHITE
                c.drawText(B.t("Semua app", "All apps"), cx + 52f, cy + 10f, pTeks)
            }
        }
        if (fokus) {
            pGaris.color = putih(0.95f)
            pGaris.strokeWidth = 4f
            c.drawRoundRect(kotak, 20f, 20f, pGaris)
            pTeks.textAlign = Paint.Align.CENTER
            pTeks.typeface = tfSedang
            pTeks.textSize = 24f
            pTeks.color = Color.WHITE
            pTeks.setShadowLayer(8f, 0f, 2f, hitam(0.5f))
            c.drawText(a?.label ?: B.t("Semua app", "All apps"), kotak.centerX(), kotak.top - 22f, pTeks)
            pTeks.setShadowLayer(0f, 0f, 0f, 0)
        }
        pTeks.textAlign = Paint.Align.LEFT
        c.restore()
    }

    // Pusat kawalan: jubin kaca di bawah butang atas kanan
    private fun lukisPanel(c: Canvas) {
        c.drawColor(hitam(0.3f))
        val bawah = PANEL_Y + 24f + TILE_H * 3 + 54f + 84f + 66f
        k.set(PANEL_X, PANEL_Y, PANEL_X + TILE_W * 2 + 18f + 48f, bawah)
        Bentuk.kapsul(path, k, 44f)
        kaca.lukis(c, path, k, 1.05f, 0.16f, 1.2f, 1f)
        pIsi.color = hitam(0.45f)
        c.drawPath(path, pIsi)
        val m = mediaKini()
        val tajuk = listOf(
            "" to "",
            "Wi‑Fi" to teksJaringan(),
            B.t("Bunyi", "Audio") to (audioPanel ?: B.t("Speaker TV", "TV speakers")),
            "Screensaver" to B.t("Mula sekarang", "Start now"),
            B.t("Latar", "Wallpaper") to Pemandangan.nama(act.latarPanggung()),
        )
        for (i in 0 until PANEL_N) {
            rectTile(i, k)
            val fokus = zon == 5 && fPanel == i && menu == null
            val sk = skala["p$i"] ?: 1f
            c.save()
            c.scale(sk, sk, k.centerX(), k.centerY())
            val warna = if (fokus) 0xFF1C1C1E.toInt() else Color.WHITE
            if (i >= 5) {
                pIsi.color = if (fokus) Color.WHITE else putih(0.14f)
                c.drawCircle(k.centerX(), k.centerY(), 42f, pIsi)
                c.save()
                c.scale(0.8f, 0.8f, k.centerX(), k.centerY())
                when (i) {
                    5 -> glifGrid(c, k.centerX(), k.centerY(), warna)
                    6 -> glifRadio(c, k.centerX(), k.centerY(), warna)
                    7 -> glifNota(c, k.centerX(), k.centerY(), warna)
                    else -> glifGear(c, k.centerX(), k.centerY(), warna)
                }
                c.restore()
                c.restore()
                continue
            }
            Bentuk.kapsul(path2, k, if (i == 0) 30f else 34f)
            pIsi.color = if (fokus) Color.WHITE else putih(0.12f)
            c.drawPath(path2, pIsi)
            if (i == 0) {
                // Jubin sedang dimainkan
                k2.set(k.left + 22f, k.top + 22f, k.left + 122f, k.top + 122f)
                if (m != null) lukisSeni(c, m, RectF(k2), 14f)
                else { pIsi.color = if (fokus) hitam(0.08f) else putih(0.18f); c.drawRoundRect(k2, 14f, 14f, pIsi); glifNota(c, k2.centerX() - 4f, k2.centerY(), warna) }
                if (m != null) {
                    // Kawalan kecil di sebelah kulit album
                    for (j in 0..2) {
                        val gx = k.left + 160f + j * 46f
                        val gy = k.top + 72f
                        c.save(); c.scale(0.7f, 0.7f, gx, gy)
                        glifMain(c, if (j == 1 && !m.main) 3 else j, gx, gy, warna)
                        c.restore()
                    }
                }
                pTeks.textAlign = Paint.Align.LEFT
                pTeks.typeface = tfSedang
                pTeks.textSize = 28f
                pTeks.color = warna
                val t1 = m?.tajuk ?: B.t("Tiada muzik", "Nothing playing")
                val t2 = m?.artis ?: B.t("Tekan untuk radio", "Press for radio")
                c.drawText(TextUtils.ellipsize(t1, pTeks, TILE_W - 44f, TextUtils.TruncateAt.END).toString(), k.left + 22f, k.bottom - 60f, pTeks)
                pTeks.typeface = tfBiasa
                pTeks.textSize = 21f
                pTeks.color = alfa(warna, 0.65f)
                c.drawText(TextUtils.ellipsize(t2, pTeks, TILE_W - 44f, TextUtils.TruncateAt.END).toString(), k.left + 22f, k.bottom - 28f, pTeks)
                c.restore()
                continue
            }
            val ix = k.left + 52f
            val iy = k.centerY()
            pIsi.color = if (fokus || (i == 1 && teksRangkaian != null)) 0xFF0A84FF.toInt() else putih(0.18f)
            c.drawCircle(ix, iy, 30f, pIsi)
            c.save()
            c.scale(0.58f, 0.58f, ix, iy)
            glifTile(c, i, ix, iy, Color.WHITE)
            c.restore()
            pTeks.textAlign = Paint.Align.LEFT
            pTeks.typeface = tfSedang
            pTeks.textSize = 26f
            pTeks.color = warna
            c.drawText(tajuk[i].first, ix + 46f, iy - 4f, pTeks)
            pTeks.typeface = tfBiasa
            pTeks.textSize = 19f
            pTeks.color = alfa(warna, 0.65f)
            c.drawText(TextUtils.ellipsize(tajuk[i].second, pTeks, TILE_W - 120f, TextUtils.TruncateAt.END).toString(), ix + 46f, iy + 24f, pTeks)
            c.restore()
        }
        // Label butang bulat yang dipilih, dan maklumat storan
        pTeks.textAlign = Paint.Align.CENTER
        pTeks.typeface = tfBiasa
        pTeks.textSize = 19f
        pTeks.color = putih(0.6f)
        val lbl = if (zon == 5 && fPanel >= 5) listOf(B.t("Semua app", "All apps"), "Radio", B.t("Muzik app lain", "Other apps' music"), B.t("Tetapan", "Settings"))[fPanel - 5] else infoPanel
        c.drawText(lbl, PANEL_X + (TILE_W * 2 + 66f) / 2f, bawah - 30f, pTeks)
        pTeks.textAlign = Paint.Align.LEFT
    }

    private fun tindakanPanel(i: Int) {
        when (i) {
            0 -> if (adaMain()) kawalMain(1) else { tutupPanel(); menuRadio() }
            1 -> { tutupPanel(); act.tetapan(android.provider.Settings.ACTION_WIFI_SETTINGS) }
            2 -> menuBunyi()
            3 -> { tutupPanel(); act.mulaRehat() }
            4 -> act.tukarLatarPanggung()
            5 -> { tutupPanel(); bukaLaci() }
            6 -> { tutupPanel(); menuRadio() }
            7 -> { tutupPanel(); act.aksesMedia() }
            else -> { tutupPanel(); menuTetapan() }
        }
    }

    private fun menuBunyi() {
        val l = ArrayList<Pilihan>()
        for ((nama, guna) in act.perantiAudio()) l.add(Pilihan((if (guna) "✓  " else "     ") + nama) { act.tetapan(android.provider.Settings.ACTION_SOUND_SETTINGS) })
        l.add(Pilihan(B.t("+  Sambung fon kepala (Bluetooth)", "+  Pair headphones (Bluetooth)")) { act.tetapan(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS) })
        l.add(Pilihan(B.t("Tetapan bunyi", "Sound settings")) { act.tetapan(android.provider.Settings.ACTION_SOUND_SETTINGS) })
        bukaMenu(B.t("Bunyi dimainkan melalui", "Sound plays through"), l)
    }

    private fun glifTile(c: Canvas, i: Int, cx: Float, cy: Float, warna: Int) {
        when (i) {
            1 -> glifWifi(c, cx, cy, warna)
            2 -> glifBunyi(c, cx, cy, warna)
            3 -> glifBulan(c, cx, cy, warna)
            4 -> glifGambar(c, cx, cy, warna)
            else -> glifGear(c, cx, cy, warna)
        }
    }

    private fun glifWifi(c: Canvas, cx: Float, cy: Float, warna: Int) {
        pGlif.color = warna
        pGlif.style = Paint.Style.STROKE
        pGlif.strokeWidth = 5f
        pGlif.strokeCap = Paint.Cap.ROUND
        for ((j, r) in listOf(30f, 20f, 10f).withIndex()) {
            k2.set(cx - r, cy + 12f - r, cx + r, cy + 12f + r)
            if (j < 3) c.drawArc(k2, 225f, 90f, false, pGlif)
        }
        pGlif.style = Paint.Style.FILL
        c.drawCircle(cx, cy + 12f, 4.5f, pGlif)
    }

    private fun glifBunyi(c: Canvas, cx: Float, cy: Float, warna: Int) {
        pGlif.color = warna
        pGlif.style = Paint.Style.FILL
        path2.reset()
        path2.moveTo(cx - 22f, cy - 8f); path2.lineTo(cx - 12f, cy - 8f); path2.lineTo(cx + 2f, cy - 20f)
        path2.lineTo(cx + 2f, cy + 20f); path2.lineTo(cx - 12f, cy + 8f); path2.lineTo(cx - 22f, cy + 8f); path2.close()
        c.drawPath(path2, pGlif)
        pGlif.style = Paint.Style.STROKE
        pGlif.strokeWidth = 4.5f
        pGlif.strokeCap = Paint.Cap.ROUND
        k2.set(cx - 4f, cy - 12f, cx + 18f, cy + 12f); c.drawArc(k2, -50f, 100f, false, pGlif)
        k2.set(cx - 6f, cy - 22f, cx + 28f, cy + 22f); c.drawArc(k2, -50f, 100f, false, pGlif)
        pGlif.style = Paint.Style.FILL
    }

    private fun glifBulan(c: Canvas, cx: Float, cy: Float, warna: Int) {
        pGlif.color = warna
        pGlif.style = Paint.Style.FILL
        path2.reset()
        path2.addCircle(cx, cy, 22f, Path.Direction.CW)
        val potong = Path().apply { addCircle(cx + 12f, cy - 9f, 19f, Path.Direction.CW) }
        path2.op(potong, Path.Op.DIFFERENCE)
        c.drawPath(path2, pGlif)
    }

    private fun glifKawalan(c: Canvas, cx: Float, cy: Float, warna: Int) {
        // Dua suis togol
        pGlif.color = warna
        pGlif.style = Paint.Style.STROKE
        pGlif.strokeWidth = 3.5f
        c.drawRoundRect(cx - 18f, cy - 17f, cx + 18f, cy - 3f, 7f, 7f, pGlif)
        c.drawRoundRect(cx - 18f, cy + 3f, cx + 18f, cy + 17f, 7f, 7f, pGlif)
        pGlif.style = Paint.Style.FILL
        c.drawCircle(cx + 11f, cy - 10f, 5f, pGlif)
        c.drawCircle(cx - 11f, cy + 10f, 5f, pGlif)
    }

    private fun glifMain(c: Canvas, i: Int, cx: Float, cy: Float, warna: Int) {
        pGlif.color = warna
        pGlif.style = Paint.Style.FILL
        when (i) {
            0, 2 -> {
                val a = if (i == 0) -1f else 1f
                path2.reset()
                path2.moveTo(cx - 10f * a, cy - 12f); path2.lineTo(cx + 6f * a, cy); path2.lineTo(cx - 10f * a, cy + 12f); path2.close()
                c.drawPath(path2, pGlif)
                c.drawRect(min(cx + 8f * a, cx + 12f * a), cy - 12f, max(cx + 8f * a, cx + 12f * a), cy + 12f, pGlif)
            }
            3 -> {
                path2.reset()
                path2.moveTo(cx - 9f, cy - 14f); path2.lineTo(cx + 14f, cy); path2.lineTo(cx - 9f, cy + 14f); path2.close()
                c.drawPath(path2, pGlif)
            }
            else -> {
                // Henti radio (jeda)
                c.drawRoundRect(cx - 11f, cy - 13f, cx - 3f, cy + 13f, 2f, 2f, pGlif)
                c.drawRoundRect(cx + 3f, cy - 13f, cx + 11f, cy + 13f, 2f, 2f, pGlif)
            }
        }
    }

    private fun warnaTeks(a: Float = 1f): Int =
        if (cerah) Color.argb((255 * a).toInt(), 28, 28, 30) else putih(a)

    private fun lukisWall(c: Canvas) {
        val w = wall ?: return
        pBmp.alpha = 255
        c.drawBitmap(w, null, k.apply { set(0f, 0f, LEBAR, TINGGI) }, pBmp)
        val lama = wallLama
        if (lama != null) {
            val t = ((System.currentTimeMillis() - tukarMula) / 700f).coerceIn(0f, 1f)
            pBmp.alpha = (255 * (1f - t)).toInt()
            c.drawBitmap(lama, null, k, pBmp)
            pBmp.alpha = 255
        }
    }

    // Jam & waktu solat minimalis: tulisan sahaja, tiada kad atau gambar
    private fun lukisWidget(c: Canvas) {
        pTeks.textAlign = Paint.Align.LEFT
        pTeks.setShadowLayer(0f, 0f, 0f, 0)
        pTeks.typeface = tfNipis
        muat(teksMasa, 92f, 560f)
        pTeks.color = warnaTeks(1f)
        c.drawText(teksMasa, GRID_X + 4f, 142f, pTeks)

        pTeks.typeface = tfBiasa
        muat(teksTarikh, 26f, 700f)
        pTeks.color = warnaTeks(0.6f)
        c.drawText(teksTarikh, GRID_X + 8f, 184f, pTeks)
    }

    private fun lukisSolat(c: Canvas) {
        // Satu baris: waktu seterusnya lebih jelas, yang lain samar
        var x = GRID_X + 8f
        val y = 228f
        pTeks.textAlign = Paint.Align.LEFT
        for (i in 0 until 6) {
            val seterus = i == solatSeterus
            pTeks.typeface = if (seterus) tfSedang else tfBiasa
            muat(Solat.nama(i), 21f, 160f)
            pTeks.color = warnaTeks(if (seterus) 0.95f else 0.45f)
            c.drawText(Solat.nama(i), x, y, pTeks)
            x += pTeks.measureText(Solat.nama(i)) + 9f
            val w = Solat.format(waktuSolat[i])
            c.drawText(w, x, y, pTeks)
            x += pTeks.measureText(w) + 30f
        }
        pTeks.typeface = tfBiasa
        pTeks.color = warnaTeks(0.45f)
        muat(teksBaki, 21f, 360f)
        c.drawText("·  $teksBaki", x - 8f, y, pTeks)
    }

    // Set saiz teks, dikecilkan jika teks lebih lebar daripada ruang (font lebar macam Arked)
    private fun muat(teks: String, saiz: Float, ruang: Float) {
        pTeks.textSize = saiz
        val w = pTeks.measureText(teks)
        if (w > ruang) pTeks.textSize = saiz * ruang / w
    }

    private fun lukisAtas(c: Canvas) {
        for (i in 0..2) {
            if (zon == 0 && i == fAtas && menu == null) continue
            lukisButang(c, i, skala["a$i"] ?: 1f)
        }
        // Radio minimalis: nama stesen sebagai teks kecil di sebelah butang radio
        val nama = namaRadio ?: return
        rectAtas(2, k)
        pTeks.textAlign = Paint.Align.RIGHT
        pTeks.setShadowLayer(0f, 0f, 0f, 0)
        pTeks.typeface = tfSedang
        pTeks.textSize = 22f
        pTeks.color = warnaTeks(0.85f)
        val teks = TextUtils.ellipsize(nama, pTeks, 380f, TextUtils.TruncateAt.END).toString()
        c.drawText(teks, k.left - 26f, ATAS_Y - 4f, pTeks)
        pTeks.typeface = tfBiasa
        pTeks.textSize = 18f
        pTeks.color = warnaTeks(0.5f)
        c.drawText(if (radioMemuat) B.t("Menyambung…", "Connecting…") else B.t("● Radio langsung", "● Live radio"),
            k.left - 26f, ATAS_Y + 22f, pTeks)
        pTeks.textAlign = Paint.Align.LEFT
    }

    private fun lukisButang(c: Canvas, i: Int, sk: Float) {
        rectAtas(i, k)
        c.save()
        c.scale(sk, sk, k.centerX(), k.centerY())
        Bentuk.kapsul(path, k, ATAS_R)
        kaca.lukis(c, path, k, 1.1f, 0.1f, 1f, 0.8f)
        val warna = warnaTeks(0.95f)
        when (i) {
            0 -> glifGambar(c, k.centerX(), k.centerY(), warna)
            1 -> glifGear(c, k.centerX(), k.centerY(), warna)
            else -> glifRadio(c, k.centerX(), k.centerY(), warna)
        }
        c.restore()
    }

    private fun easeKeluar(p: Float): Float {
        val c1 = 1.70158f
        val q = p - 1f
        return 1f + (c1 + 1f) * q * q * q + c1 * q * q
    }

    private fun lukisIkon(c: Canvas, a: App, kotak: RectF, sk: Float, label: Boolean, fokus: Boolean, no: Int = 0) {
        val cx = kotak.centerX()
        val cy = kotak.centerY()
        val kini = SystemClock.uptimeMillis()
        // Muncul satu demi satu (melantun) bila skrin dibuka
        val p = ((kini - masukMs - no * 45L) / 460f).coerceIn(0f, 1f)
        val pop = if (p >= 1f) 1f else 0.4f + 0.6f * easeKeluar(p)
        // Animasi hanya bila ikon dipilih: melompat sekali dan bergoyang sedikit
        val f = if (animIkon && fokus) ((kini - fokusMs) / LOMPAT_MS.toFloat()).coerceIn(0f, 1f) else 1f
        val terapung = if (f < 1f) -sin(f * 3.1416f) * 22f * (1f - f * 0.5f) else 0f
        val goyang = if (f < 1f) sin(f * 3.1416f * 4f) * 7f * (1f - f) else 0f
        val bmp = if (fokus) null else cacheUntuk(a, kotak)
        val lapisan = p < 1f && bmp == null
        c.save()
        c.translate(0f, terapung)
        if (lapisan) c.saveLayerAlpha(kotak.left - 60f, kotak.top - 60f, kotak.right + 60f, kotak.bottom + 80f, (255 * p).toInt())
        c.save()
        c.scale(sk * pop, sk * pop, cx, cy)
        if (goyang != 0f) c.rotate(goyang, cx, cy)
        if (bmp != null) {
            kCache.set(kotak.left - M_IKON, kotak.top - M_IKON, kotak.right + M_IKON, kotak.bottom + M_IKON)
            pCache.alpha = (255 * p).toInt()
            c.drawBitmap(bmp, null, kCache, pCache)
        } else {
            Bentuk.squircle(path, kotak)
            lukisBadanIkon(c, a, path, kotak, fokus)
        }
        c.restore()

        if (label) {
            pLabel.color = warnaTeks((if (fokus) 1f else 0.86f) * (if (lapisan) 1f else p))
            pLabel.typeface = if (fokus) tfSedang else tfBiasa
            pLabel.setShadowLayer(6f, 0f, 2f, if (cerah) putih(0.5f) else hitam(0.5f))
            c.drawText(a.pendek, cx, cy + IKON / 2 * sk + 42f, pLabel)
            pLabel.typeface = tfSedang
        }
        if (lapisan) c.restore()
        c.restore()
    }

    private fun lukisBadanIkon(c: Canvas, a: App, laluan: Path, kotak: RectF, fokus: Boolean) {
        if (a.penuh) {
            pBayang.color = Color.BLACK
            pBayang.setShadowLayer(18f, 0f, 8f, hitam(0.3f))
            c.drawPath(laluan, pBayang)
        } else {
            kaca.lukis(c, laluan, kotak, 1.06f, 0.14f, 1f, 0.6f)
        }
        c.drawBitmap(a.ikon, null, kotak, pBmp)
        kaca.rim(c, laluan, kotak, if (fokus) 1.2f else 0.75f)
    }

    // Ikon (bayang + kaca + gambar + bingkai) dilukis sekali ke bitmap pada resolusi skrin sebenar.
    private fun cacheUntuk(a: App, kotak: RectF): Bitmap? {
        if (s <= 0f) return null
        val kunci = a.pakej + ":" + kotak.width().toInt()
        cacheIkon[kunci]?.let { return it }
        val saiz = ((kotak.width() + 2 * M_IKON) * s).toInt()
        if (saiz <= 0) return null
        val b = runCatching { Bitmap.createBitmap(saiz, saiz, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
        val c = Canvas(b)
        c.scale(s, s)
        c.translate(M_IKON - kotak.left, M_IKON - kotak.top)
        Bentuk.squircle(pathCache, kotak)
        lukisBadanIkon(c, a, pathCache, kotak, false)
        cacheIkon[kunci] = b
        return b
    }

    private fun lukisGrid(c: Canvas) {
        if (!sudahMuat) {
            pTeks.textAlign = Paint.Align.CENTER
            pTeks.typeface = tfSedang
            pTeks.textSize = 30f
            pTeks.color = warnaTeks(0.8f)
            c.drawText(B.t("Memuat aplikasi…", "Loading apps…"), LEBAR / 2, 470f, pTeks)
            return
        }
        if (apps.isEmpty()) return
        val p0 = floor(halamanX.x / LEBAR).toInt()
        val dari = max(0, p0 * SEHALAMAN)
        val ke = min(apps.size, (p0 + 2) * SEHALAMAN)
        for (i in dari until ke) {
            if (zon == 1 && i == fGrid && menu == null) continue
            rectGrid(i, k)
            if (k.right < -80f || k.left > LEBAR + 80f) continue
            val a = apps[i]
            lukisIkon(c, a, k, skala[a.kunciGrid] ?: 1f, true, false, i % SEHALAMAN)
        }
    }

    private fun lukisTitik(c: Canvas) {
        val n = ceil(apps.size / SEHALAMAN.toFloat()).toInt()
        if (n <= 1) return
        val w = n * 26f + 30f
        k.set(LEBAR / 2 - w / 2, TITIK_Y - 18f, LEBAR / 2 + w / 2, TITIK_Y + 18f)
        Bentuk.kapsul(path, k, 18f)
        kaca.lukis(c, path, k, 1.05f, 0.08f, 0.8f, 0.3f)
        val pos = halamanX.x / LEBAR
        for (i in 0 until n) {
            val dekat = 1f - min(1f, abs(i - pos))
            pIsi.color = warnaTeks(0.35f + 0.65f * dekat)
            c.drawCircle(k.left + 28f + i * 26f, TITIK_Y, 6f + 1.5f * dekat, pIsi)
        }
    }

    private fun lukisDokLatar(c: Canvas) {
        val kosong = dok.isEmpty()
        val w = if (kosong) 760f else lebarDok()
        k.set((LEBAR - w) / 2, DOK_TENGAH - DOK_H / 2, (LEBAR + w) / 2, DOK_TENGAH + DOK_H / 2)
        Bentuk.kapsul(path, k, 56f)
        kaca.lukis(c, path, k, 1.03f, 0.1f, 1f, 1f)
        if (kosong) {
            pTeks.textAlign = Paint.Align.CENTER
            pTeks.typeface = tfSedang
            pTeks.textSize = 26f
            pTeks.color = warnaTeks(0.8f)
            c.drawText(B.t("Tekan lama OK pada app untuk tambah ke Dok", "Long-press OK on an app to add it to the Dock"), LEBAR / 2, DOK_TENGAH + 9f, pTeks)
        }
    }

    private fun lukisDok(c: Canvas) {
        for (i in dok.indices) {
            if (zon == 2 && i == fDok && menu == null) continue
            rectDok(i, k)
            val a = dok[i]
            lukisIkon(c, a, k, skala[a.kunciDok] ?: 1f, false, false, SEHALAMAN + i)
        }
    }

    private fun lukisLensa(c: Canvas) {
        if (!lensaSedia || !adaFokus || modBaris) return
        val w = lw.x + min(abs(lx.v) * 0.035f, 60f)
        val h = lh.x + min(abs(ly.v) * 0.035f, 60f)
        k.set(lx.x - w / 2, ly.x - h / 2, lx.x + w / 2, ly.x + h / 2)
        val r = min(lr.x, min(w, h) / 2)
        Bentuk.kapsul(path, k, r)
        kaca.lukis(c, path, k, 1.22f, 0.16f, 1.4f, 1f)
    }

    private fun lukisFokus(c: Canvas) {
        if (menu != null) return
        when (zon) {
            0 -> {
                lukisButang(c, fAtas, skala["a$fAtas"] ?: 1f)
                rectAtas(fAtas, k2)
                tip(c, when (fAtas) { 0 -> "Wallpaper"; 1 -> B.t("Tetapan", "Settings"); else -> "Radio" }, k2.centerX(), k2.bottom + 52f)
            }
            1 -> {
                val a = apps.getOrNull(fGrid) ?: return
                rectGrid(fGrid, k2)
                lukisIkon(c, a, k2, skala[a.kunciGrid] ?: 1f, true, true)
            }
            2 -> {
                val a = dok.getOrNull(fDok) ?: return
                rectDok(fDok, k2)
                lukisIkon(c, a, k2, skala[a.kunciDok] ?: 1f, false, true)
                tip(c, a.label, k2.centerX(), DOK_TENGAH - DOK_H / 2 - 44f)
            }
        }
    }

    // Label kecil berkaca (tooltip)
    private fun tip(c: Canvas, teks: String, cx: Float, cy: Float) {
        pTeks.textAlign = Paint.Align.CENTER
        pTeks.typeface = tfSedang
        pTeks.textSize = 26f
        val t = TextUtils.ellipsize(teks, pTeks, 420f, TextUtils.TruncateAt.END).toString()
        val w = pTeks.measureText(t) + 48f
        val kiri = (cx - w / 2).coerceIn(24f, LEBAR - 24f - w)
        k.set(kiri, cy - 26f, kiri + w, cy + 26f)
        Bentuk.kapsul(path, k, 26f)
        kaca.lukis(c, path, k, 1.08f, 0.18f, 1f, 0.6f)
        pTeks.color = warnaTeks(1f)
        c.drawText(t, k.centerX(), cy + 9f, pTeks)
    }

    private fun lukisMenu(c: Canvas) {
        val m = menuPapar ?: return
        val t = menuT
        if (t < 0.01f) return
        c.drawColor(hitam(0.35f * t))
        c.save()
        val sk = 0.86f + 0.14f * t
        c.scale(sk, sk, menuK.centerX(), if (menuAtas) menuK.bottom else menuK.top)
        c.saveLayerAlpha(menuK.left - 80f, menuK.top - 80f, menuK.right + 80f, menuK.bottom + 80f, (255 * t).toInt())

        Bentuk.kapsul(path, menuK, 40f)
        kaca.lukis(c, path, menuK, 1.05f, if (cerah) 0.3f else 0.2f, 1.2f, 1f)

        pTeks.textAlign = Paint.Align.LEFT
        pTeks.typeface = tfSedang
        pTeks.textSize = 22f
        pTeks.color = warnaTeks(0.6f)
        val tajuk = TextUtils.ellipsize(menuTajuk, pTeks, menuK.width() - 72f, TextUtils.TruncateAt.END)
        c.drawText(tajuk.toString(), menuK.left + 38f, menuK.top + 46f, pTeks)

        k2.set(menuK.left + 12f, menuSel.x, menuK.right - 12f, menuSel.x + 66f)
        Bentuk.kapsul(path2, k2, 33f)
        kaca.lukis(c, path2, k2, 1.15f, 0.22f, 1.2f, 0f)

        pTeks.textSize = 30f
        val akhir = min(m.size, menuMula + MENU_MAKS)
        for (i in menuMula until akhir) {
            pTeks.typeface = m[i].tf ?: if (i == menuIdx) tfSedang else tfBiasa
            pTeks.color = warnaTeks(if (i == menuIdx) 1f else 0.85f)
            val teks = TextUtils.ellipsize(m[i].teks, pTeks, menuK.width() - 70f, TextUtils.TruncateAt.END)
            c.drawText(teks.toString(), menuK.left + 40f, itemY(i) + 44f, pTeks)
        }
        // Anak panah kecil jika ada item lagi di atas / bawah
        pTeks.textAlign = Paint.Align.RIGHT
        pTeks.textSize = 24f
        pTeks.color = warnaTeks(0.5f)
        if (menuMula > 0) c.drawText("▲", menuK.right - 30f, menuK.top + 46f, pTeks)
        if (akhir < m.size) c.drawText("▼", menuK.right - 30f, menuK.bottom - 12f, pTeks)
        pTeks.textAlign = Paint.Align.LEFT
        c.restore()
        c.restore()
    }

    // ================= Glif =================

    private fun glifGear(c: Canvas, cx: Float, cy: Float, warna: Int) {
        pGlif.color = warna
        pGlif.style = Paint.Style.STROKE
        pGlif.strokeWidth = 7f
        c.drawCircle(cx, cy, 13f, pGlif)
        pGlif.style = Paint.Style.FILL
        for (i in 0 until 8) {
            c.save()
            c.rotate(i * 45f, cx, cy)
            c.drawRoundRect(cx - 5f, cy - 25f, cx + 5f, cy - 14f, 2.5f, 2.5f, pGlif)
            c.restore()
        }
    }

    private fun glifRadio(c: Canvas, cx: Float, cy: Float, warna: Int) {
        pGlif.color = warna
        pGlif.style = Paint.Style.STROKE
        pGlif.strokeWidth = 4.5f
        c.drawRoundRect(cx - 24f, cy - 12f, cx + 24f, cy + 19f, 7f, 7f, pGlif)
        c.drawLine(cx - 14f, cy - 13f, cx + 12f, cy - 26f, pGlif)
        c.drawCircle(cx - 9f, cy + 4f, 7f, pGlif)
        pGlif.style = Paint.Style.FILL
        c.drawRect(cx + 6f, cy - 2f, cx + 17f, cy + 1.5f, pGlif)
        c.drawRect(cx + 6f, cy + 7f, cx + 17f, cy + 10.5f, pGlif)
    }

    private fun glifGambar(c: Canvas, cx: Float, cy: Float, warna: Int) {
        pGlif.color = warna
        pGlif.style = Paint.Style.STROKE
        pGlif.strokeWidth = 4.5f
        c.drawRoundRect(cx - 24f, cy - 19f, cx + 24f, cy + 19f, 8f, 8f, pGlif)
        pGlif.style = Paint.Style.FILL
        c.drawCircle(cx + 10f, cy - 7f, 5f, pGlif)
        path2.reset()
        path2.moveTo(cx - 19f, cy + 15f)
        path2.lineTo(cx - 6f, cy - 2f)
        path2.lineTo(cx + 4f, cy + 8f)
        path2.lineTo(cx + 10f, cy + 3f)
        path2.lineTo(cx + 19f, cy + 15f)
        path2.close()
        c.drawPath(path2, pGlif)
    }
}
