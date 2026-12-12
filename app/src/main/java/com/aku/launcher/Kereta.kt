package com.aku.launcher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.Toast
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

// Papan pemuka penuh: jalan 3D, kereta, meter gaya BMW, panel kaca, waktu solat dan dok app.
// Laju ikut GPS. RPM ikut adapter OBD (ELM327 Bluetooth).
class Kereta(private val act: Activity) : View(act), LocationListener {

    // ===== Diisi oleh MainActivity =====
    var solat: Array<String> = Array(6) { "--:--" }
    var seterusnya = -1
    var minit = 0
    var zon: String? = null
    var siang = true
    var ikon: Array<Drawable?> = arrayOfNulls<Drawable>(6)
    var bilaZon: () -> Unit = {}
    var bilaSlot: (Int, Boolean) -> Unit = { _, _ -> }

    // ===== Keadaan kereta =====
    private val simpanan = act.getSharedPreferences("kereta", Context.MODE_PRIVATE)
    private val gps = act.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var laju = 0f
    private var lajuTampil = 0f
    private var rpmTampil = 0f
    @Volatile private var rpm = -1
    @Volatile private var soket: BluetoothSocket? = null
    private var utas: Thread? = null
    private var masaGps = 0L
    private var masaLukis = 0L
    private var mulaMasa = 0L
    private var brekSehingga = 0L
    private var jarak = 0f
    private var dahMinta = false
    private var bil = 0

    // ===== Alat lukis =====
    private val cat = Paint()
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val kab = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bmp = Paint(Paint.FILTER_BITMAP_FLAG)
    private val lt = Path()
    private val kot = RectF()
    private val tfSedang: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val tfTebal: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    private val hubShader: Shader = RadialGradient(0f, 0f, 1f, rgb(0xF3F6FA), rgb(0x6A7280), Shader.TileMode.CLAMP)

    // ===== Ukuran dan cache =====
    private var ww = 0f
    private var hh = 0f
    private var ss = 1f
    private var hy = 0f
    private var fo = 1f
    private var cxm = 0f
    private var paletBina: Palet? = null
    private var sedia = false
    private var latar: Bitmap? = null
    private var latarKecil: Bitmap? = null
    private val lowBmp = arrayOfNulls<Bitmap>(2)
    private val lowCan = arrayOfNulls<Canvas>(2)
    private var lowIdx = 0
    private var kerBmp: Bitmap? = null
    private var kerX = 0f
    private var kerY = 0f
    private var kunciKer = -1
    private var kaburPerlu = true
    private var kabusShader: Shader? = null
    private var glowLampu: Shader? = null

    private lateinit var kacaJam: Kaca
    private lateinit var kacaZon: Kaca
    private lateinit var kacaObd: Kaca
    private lateinit var kacaStrip: Kaca
    private lateinit var kacaDock: Kaca
    private lateinit var dailLaju: Dail
    private lateinit var dailRpm: Dail

    // ===== Jam =====
    private val kal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kuala_Lumpur"))
    private var minitCache = -1L
    private var jamTeks = "--:--"
    private var tarikhTeks = ""

    // ===== Sentuhan =====
    private val tolak = ViewConfiguration.get(act).scaledTouchSlop.toFloat()
    private var sasaran = -1
    private var ditekan = -1
    private var panjang = false
    private var sentuhX = 0f
    private var sentuhY = 0f
    private val tahanKerja = Runnable {
        if (sasaran in 0..5) {
            panjang = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            val s = sasaran
            ditekan = -1
            invalidate()
            bilaSlot(s, true)
        }
    }
    private val tik = Runnable { invalidate() }

    // ===== Palet warna =====
    private class Palet(
        val siang: Boolean,
        val langitAtas: Int, val langitBawah: Int,
        val bukitJauh: Int, val bukitDekat: Int,
        val rumputJauh: Int, val rumputDekat: Int,
        val jalanJauh: Int, val jalanDekat: Int,
        val bahu: Int, val rel: Int, val relBawah: Int,
        val garis: Int, val kabus: Int,
        val pokokA: Int, val pokokB: Int, val batang: Int, val tiang: Int,
        val tintAtas: Float, val tintBawah: Float,
        val teks: Int, val teks2: Int,
        val bayang: Float, val gelap: Float
    )

    companion object {
        const val ZN = 2.2f
        const val ZF = 260f
        const val DEG = 0.017453292f
        const val PI_F = 3.1415927f
        const val ZON = 10
        const val OBD = 11

        private val NAMA = arrayOf("Waze", "Maps", "Muzik", "Radio", "Bluetooth", "Semua App")
        private val NAMA_SOLAT = arrayOf("Subuh", "Syuruk", "Zohor", "Asar", "Maghrib", "Isyak")
        private val HARI = arrayOf("Ahad", "Isnin", "Selasa", "Rabu", "Khamis", "Jumaat", "Sabtu")
        private val BULAN = arrayOf(
            "Januari", "Februari", "Mac", "April", "Mei", "Jun",
            "Julai", "Ogos", "September", "Oktober", "November", "Disember"
        )
        private val TILE = arrayOf(
            intArrayOf(0x38BDF8, 0x2563EB), intArrayOf(0x34D399, 0x059669),
            intArrayOf(0xFB7185, 0xE11D48), intArrayOf(0xFBBF24, 0xF59E0B),
            intArrayOf(0x60A5FA, 0x2563EB), intArrayOf(0xA78BFA, 0x6D28D9)
        )

        private val SIANG = Palet(
            siang = true,
            langitAtas = 0x3E8FEA, langitBawah = 0xCFE6FF,
            bukitJauh = 0x9DB6D3, bukitDekat = 0x7F9FC0,
            rumputJauh = 0xA9CBA0, rumputDekat = 0x5E9560,
            jalanJauh = 0x7C8591, jalanDekat = 0x535B66,
            bahu = 0x8E97A3, rel = 0xD5DBE2, relBawah = 0x98A2AE,
            garis = 0xFFFFFF, kabus = 0xCFE6FF,
            pokokA = 0x3F8A57, pokokB = 0x2F6F47, batang = 0x4B3B2E, tiang = 0x6B7480,
            tintAtas = 0.66f, tintBawah = 0.44f,
            teks = 0x0E1A2B, teks2 = 0x516178,
            bayang = 0.10f, gelap = 0f
        )
        private val MALAM = Palet(
            siang = false,
            langitAtas = 0x060A1E, langitBawah = 0x34336B,
            bukitJauh = 0x1A2250, bukitDekat = 0x111838,
            rumputJauh = 0x10182E, rumputDekat = 0x070B16,
            jalanJauh = 0x2B3040, jalanDekat = 0x12151D,
            bahu = 0x1F2331, rel = 0x8C97AA, relBawah = 0x3C4558,
            garis = 0xE8ECF5, kabus = 0x3A3A78,
            pokokA = 0x0F2A26, pokokB = 0x0A1D1C, batang = 0x151515, tiang = 0x3A4254,
            tintAtas = 0.24f, tintBawah = 0.07f,
            teks = 0xF4F7FB, teks2 = 0xA9B6CC,
            bayang = 0.25f, gelap = 0.30f
        )
    }

    // =====================================================================
    //  GPS dan OBD
    // =====================================================================

    override fun onWindowFocusChanged(fokus: Boolean) {
        super.onWindowFocusChanged(fokus)
        if (fokus) {
            mulaGps()
            mulaObd()
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) henti()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tik)
        removeCallbacks(tahanKerja)
        super.onDetachedFromWindow()
    }

    private fun henti() {
        gps.removeUpdates(this)
        val lama = soket
        soket = null
        runCatching { lama?.close() }
    }

    private fun mulaGps() {
        if (act.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            if (!dahMinta) {
                dahMinta = true
                act.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1)
            }
            return
        }
        runCatching { gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, this) }
    }

    override fun onLocationChanged(location: Location) {
        val kini = SystemClock.uptimeMillis()
        val v = location.speed * 3.6f
        val baru = if (location.hasSpeed() && v > 3f) v else 0f
        val sela = (kini - masaGps) / 1000f
        if (masaGps > 0L && sela >= 0.2f && sela <= 3f && (laju - baru) / sela > 4f) {
            brekSehingga = kini + 1200L
        }
        laju = baru
        masaGps = kini
        invalidate()
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    private fun mulaObd() {
        if (utas?.isAlive == true) return
        val alamat = simpanan.getString("obd", null) ?: return
        val bt = BluetoothAdapter.getDefaultAdapter() ?: return
        utas = thread {
            var s: BluetoothSocket? = null
            try {
                val sambungan = bt.getRemoteDevice(alamat)
                    .createRfcommSocketToServiceRecord(UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"))
                s = sambungan
                soket = sambungan
                sambungan.connect()
                fun hantar(arahan: String): String {
                    sambungan.outputStream.write("$arahan\r".toByteArray())
                    val jawab = StringBuilder()
                    while (true) {
                        val c = sambungan.inputStream.read()
                        if (c < 0 || c == '>'.code) break
                        jawab.append(c.toChar())
                    }
                    return jawab.toString().replace(Regex("\\s"), "")
                }
                listOf("ATZ", "ATE0", "ATSP0").forEach { hantar(it) }
                while (soket === sambungan) {
                    val j = hantar("010C")
                    val i = j.indexOf("410C")
                    val n = if (i >= 0 && j.length >= i + 8) j.substring(i + 4, i + 8).toIntOrNull(16) else null
                    rpm = if (n != null) n / 4 else -1
                    postInvalidate()
                    Thread.sleep(300)
                }
            } catch (e: Exception) {
                // adapter tiada atau sambungan terputus
            } finally {
                runCatching { s?.close() }
                rpm = -1
                postInvalidate()
            }
        }
    }

    private fun pilihObd() {
        val alat = BluetoothAdapter.getDefaultAdapter()?.bondedDevices?.toList().orEmpty()
        if (alat.isEmpty()) {
            Toast.makeText(act, "Pair adapter OBD dulu dalam Bluetooth player", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(act)
            .setTitle("Pilih adapter OBD")
            .setItems(alat.map { it.name ?: it.address }.toTypedArray()) { _, i ->
                simpanan.edit().putString("obd", alat[i].address).apply()
                henti()
                mulaGps()
                postDelayed({ mulaObd() }, 1000)
            }
            .show()
    }

    // =====================================================================
    //  Sentuhan
    // =====================================================================

    private fun dalam(k: Kaca, x: Float, y: Float): Boolean =
        x >= k.kx && x <= k.kx + k.kw && y >= k.ky && y <= k.ky + k.kh

    private fun sasaranDi(x: Float, y: Float): Int {
        if (dalam(kacaDock, x, y)) {
            val i = ((x - kacaDock.kx) / (kacaDock.kw / 6f)).toInt()
            return min(5, max(0, i))
        }
        if (dalam(kacaStrip, x, y) || dalam(kacaZon, x, y)) return ZON
        if (dalam(kacaObd, x, y) || dalam(dailRpm.kaca, x, y)) return OBD
        return -1
    }

    private fun batal() {
        removeCallbacks(tahanKerja)
        sasaran = -1
        ditekan = -1
        invalidate()
    }

    private fun tindak(s: Int) {
        if (s in 0..5) bilaSlot(s, false)
        else if (s == ZON) bilaZon()
        else if (s == OBD) pilihObd()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!sedia) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sasaran = sasaranDi(e.x, e.y)
                panjang = false
                sentuhX = e.x
                sentuhY = e.y
                ditekan = if (sasaran in 0..5) sasaran else -1
                if (sasaran >= 0) postDelayed(tahanKerja, ViewConfiguration.getLongPressTimeout().toLong())
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(e.x - sentuhX) > tolak || abs(e.y - sentuhY) > tolak) batal()
            }
            MotionEvent.ACTION_UP -> {
                val s = sasaran
                val lama = panjang
                batal()
                if (s >= 0 && !lama) tindak(s)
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

    private fun gar(w: Int, lebar: Float, bulat: Boolean = false): Paint {
        cat.reset()
        cat.isAntiAlias = true
        cat.style = Paint.Style.STROKE
        cat.strokeWidth = lebar
        cat.color = w
        if (bulat) {
            cat.strokeCap = Paint.Cap.ROUND
            cat.strokeJoin = Paint.Join.ROUND
        }
        return cat
    }

    private fun garG(s: Shader, lebar: Float, bulat: Boolean = false): Paint {
        cat.reset()
        cat.isAntiAlias = true
        cat.style = Paint.Style.STROKE
        cat.strokeWidth = lebar
        cat.shader = s
        if (bulat) {
            cat.strokeCap = Paint.Cap.ROUND
            cat.strokeJoin = Paint.Join.ROUND
        }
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

    private fun quad(
        c: Canvas, p: Paint,
        x1: Float, y1: Float, x2: Float, y2: Float,
        x3: Float, y3: Float, x4: Float, y4: Float
    ) {
        lt.rewind()
        lt.moveTo(x1, y1)
        lt.lineTo(x2, y2)
        lt.lineTo(x3, y3)
        lt.lineTo(x4, y4)
        lt.close()
        c.drawPath(lt, p)
    }

    private fun rr(c: Canvas, p: Paint, x: Float, y: Float, w: Float, h: Float, r: Float) {
        c.drawRoundRect(x, y, x + w, y + h, r, r, p)
    }

    // Teks dipusatkan secara menegak pada y.
    private fun tulis(c: Canvas, s: String, x: Float, y: Float, saiz: Float, warna: Int, tebal: Boolean) {
        tp.textSize = saiz
        tp.color = warna
        tp.typeface = if (tebal) tfTebal else tfSedang
        tp.textAlign = Paint.Align.CENTER
        c.drawText(s, x, y - (tp.ascent() + tp.descent()) / 2f, tp)
    }

    private fun pX(x: Float, z: Float): Float = cxm + x * fo / z
    private fun pY(y: Float, z: Float): Float = hy + (1.65f - y) * fo / z

    private fun dua(n: Int): String = if (n < 10) "0$n" else n.toString()

    private fun kemaskiniJam() {
        val ms = System.currentTimeMillis()
        val mnt = ms / 60000L
        if (mnt == minitCache) return
        minitCache = mnt
        kal.timeInMillis = ms
        jamTeks = dua(kal.get(Calendar.HOUR_OF_DAY)) + ":" + dua(kal.get(Calendar.MINUTE))
        tarikhTeks = HARI[kal.get(Calendar.DAY_OF_WEEK) - 1] + ", " +
            kal.get(Calendar.DAY_OF_MONTH) + " " + BULAN[kal.get(Calendar.MONTH)]
    }

    private fun teksMinit(): String = when {
        minit < 0 -> "esok"
        minit < 60 -> "dalam $minit min"
        else -> "dalam ${minit / 60}j ${minit % 60}m"
    }

    // =====================================================================
    //  Panel kaca
    // =====================================================================

    private inner class Kaca(
        val kx: Float, val ky: Float, val kw: Float, val kh: Float,
        val kr: Float, val bulat: Boolean
    ) {
        private var tint: Shader? = null
        private var rim: Shader? = null

        fun sedia(p: Palet) {
            tint = lin(0f, ky, 0f, ky + kh, 0f to rgb(0xFFFFFF, p.tintAtas), 1f to rgb(0xFFFFFF, p.tintBawah))
            rim = lin(
                kx, ky, kx + kw, ky + kh,
                0f to rgb(0xFFFFFF, 0.95f), 0.3f to rgb(0xFFFFFF, 0.18f),
                0.7f to rgb(0xFFFFFF, 0.10f), 1f to rgb(0xFFFFFF, 0.7f)
            )
        }

        private fun bentuk(c: Canvas, p: Paint) {
            if (bulat) c.drawCircle(kx + kw / 2f, ky + kh / 2f, kw / 2f, p)
            else c.drawRoundRect(kx, ky, kx + kw, ky + kh, kr, kr, p)
        }

        fun lukis(c: Canvas, p: Palet) {
            for (i in 4 downTo 1) {
                val pt = isi(rgb(0x000000, p.bayang * 0.32f))
                if (bulat) {
                    c.drawCircle(kx + kw / 2f, ky + kh / 2f + i * 2.2f, kw / 2f + i * 2.5f, pt)
                } else {
                    c.drawRoundRect(
                        kx - i * 2.5f, ky + i * 1.2f, kx + kw + i * 2.5f, ky + kh + i * 5.2f,
                        kr + i * 2.5f, kr + i * 2.5f, pt
                    )
                }
            }
            bentuk(c, kab)
            if (p.gelap > 0f) bentuk(c, isi(rgb(0x000000, p.gelap)))
            val t = tint
            if (t != null) bentuk(c, isiG(t))
            val r = rim
            if (r != null) bentuk(c, garG(r, 1.8f))
        }
    }

    // =====================================================================
    //  Meter bulat gaya BMW
    // =====================================================================

    private inner class Dail(
        val cx: Float, val cy: Float, val r: Float,
        val maks: Float, val besar: Float, val kecil: Float, val merah: Float,
        val saizNo: Float, val bahagi: Float, val unitTeks: String
    ) {
        val kaca = Kaca(cx - r, cy - r, 2f * r, 2f * r, 0f, true)
        private var muka: Bitmap? = null
        private val ox = round(cx - r - 3f)
        private val oy = round(cy - r - 3f)

        private fun sudut(v: Float): Float = 135f + 270f * v / maks

        fun sedia(p: Palet) {
            kaca.sedia(p)
            if (muka != null) return
            val d = (2f * r + 8f).toInt()
            val b = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            c.translate(cx - ox, cy - oy)

            // muka gelap
            c.drawCircle(
                0f, 0f, r * 0.925f,
                isiG(rad(0f, -r * 0.1f, r * 0.93f, 0f to rgb(0x10141B, 0.80f), 1f to rgb(0x04060A, 0.90f)))
            )
            c.drawCircle(0f, 0f, r * 0.925f, gar(rgb(0xFFFFFF, 0.10f), 1f))

            // zon merah
            kot.set(-r * 0.855f, -r * 0.855f, r * 0.855f, r * 0.855f)
            c.drawArc(kot, sudut(merah), sudut(maks) - sudut(merah), false, gar(rgb(0xE5241B, 0.95f), r * 0.045f))

            // garisan skala
            var v = 0f
            while (v <= maks + 0.001f) {
                val bs = abs(v / besar - round(v / besar)) < 0.0001f
                val a = sudut(v) * DEG
                val r1 = r * 0.885f
                val r2 = r * (if (bs) 0.775f else 0.83f)
                val warna = if (v >= merah) rgb(0xFF6A5E, 0.95f) else rgb(0xFFFFFF, if (bs) 0.95f else 0.55f)
                c.drawLine(r1 * cos(a), r1 * sin(a), r2 * cos(a), r2 * sin(a), gar(warna, r * (if (bs) 0.02f else 0.01f)))
                v += kecil
            }

            // nombor
            v = 0f
            while (v <= maks + 0.001f) {
                val a = sudut(v) * DEG
                val warna = if (v >= merah) rgb(0xFF7A70, 0.97f) else rgb(0xFFFFFF, 0.97f)
                tulis(c, round(v / bahagi).toInt().toString(), r * 0.645f * cos(a), r * 0.645f * sin(a), r * saizNo, warna, false)
                v += besar
            }

            // kilauan kaca
            val g = r * 0.9f
            kot.set(-g, -g, g, g)
            lt.rewind()
            lt.arcTo(kot, 198f, 144f, true)
            lt.quadTo(0f, -r * 0.35f, g * cos(198f * DEG), g * sin(198f * DEG))
            lt.close()
            c.drawPath(lt, isiG(lin(0f, -r, 0f, 0f, 0f to rgb(0xFFFFFF, 0.14f), 1f to rgb(0xFFFFFF, 0f))))
            muka = b
        }

        fun lukis(c: Canvas, p: Palet, nilai: Float, digit: String) {
            kaca.lukis(c, p)
            val m = muka
            if (m != null) c.drawBitmap(m, ox, oy, bmp)

            val v = max(0f, min(nilai, maks))
            if (v > 0f) {
                kot.set(cx - r * 0.915f, cy - r * 0.915f, cx + r * 0.915f, cy + r * 0.915f)
                c.drawArc(kot, 135f, 270f * v / maks, false, gar(rgb(0xFF7A18, 0.28f), r * 0.02f))
            }

            tulis(c, digit, cx, cy + r * 0.40f, r * 0.30f, rgb(0xFFFFFF), true)
            tulis(c, unitTeks, cx, cy + r * 0.60f, r * 0.11f, rgb(0xFFFFFF, 0.65f), false)

            // jarum
            val a = sudut(v) * DEG
            val ca = cos(a)
            val sa = sin(a)
            val nx = -sa
            val ny = ca
            val tip = r * 0.84f
            val tail = r * 0.17f
            val hw = r * 0.024f
            for (i in 3 downTo 1) {
                c.drawLine(
                    cx + ca * r * 0.12f, cy + sa * r * 0.12f, cx + ca * tip, cy + sa * tip,
                    gar(rgb(0xFF7A18, 0.10f), hw * 2f + i * r * 0.02f, true)
                )
            }
            lt.rewind()
            lt.moveTo(cx + ca * tip, cy + sa * tip)
            lt.lineTo(cx + nx * hw, cy + ny * hw)
            lt.lineTo(cx - ca * tail + nx * hw * 0.8f, cy - sa * tail + ny * hw * 0.8f)
            lt.lineTo(cx - ca * tail - nx * hw * 0.8f, cy - sa * tail - ny * hw * 0.8f)
            lt.lineTo(cx - nx * hw, cy - ny * hw)
            lt.close()
            c.drawPath(lt, isi(rgb(0xFF6A0A)))

            // pusat jarum
            c.save()
            c.translate(cx, cy)
            c.scale(r * 0.1f, r * 0.1f)
            c.drawCircle(0f, 0f, 0.9f, isiG(hubShader))
            c.restore()
            c.drawCircle(cx, cy, r * 0.04f, isi(rgb(0x0A0C10)))
        }
    }

    // =====================================================================
    //  Bina semula bila saiz atau palet (siang/malam) berubah
    // =====================================================================

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        ww = w.toFloat()
        hh = h.toFloat()
        ss = hh / 730f
        paletBina = null
        sedia = false
    }

    private fun bina(p: Palet) {
        hy = 0.20f * hh
        fo = 1056f * ss
        cxm = ww / 2f
        val wi = max(1, ww.toInt())
        val hi = max(1, hh.toInt())

        // latar tetap: langit, bukit, rumput, jalan
        val lb = Bitmap.createBitmap(wi, hi, Bitmap.Config.ARGB_8888)
        lukisLatar(Canvas(lb), p)
        latar = lb

        // versi kecil untuk kesan kabur panel kaca
        val lw = max(1, wi / 8)
        val lh = max(1, hi / 8)
        val lk = Bitmap.createBitmap(lw, lh, Bitmap.Config.ARGB_8888)
        val kc = Canvas(lk)
        kc.scale(lw / ww, lh / hh)
        lukisLatar(kc, p)
        latarKecil = lk
        for (i in 0 until 2) {
            val b = Bitmap.createBitmap(lw, lh, Bitmap.Config.ARGB_8888)
            lowBmp[i] = b
            lowCan[i] = Canvas(b)
        }

        kabusShader = lin(
            0f, hy - 34f * ss, 0f, hy + 150f * ss,
            0f to rgb(p.kabus, 0f), 0.2f to rgb(p.kabus, 0.9f), 0.3f to rgb(p.kabus, 0.85f), 1f to rgb(p.kabus, 0f)
        )
        glowLampu = rad(0f, 0f, 1f, 0f to rgb(0xFFD991, 0.85f), 0.25f to rgb(0xFFD991, 0.35f), 1f to rgb(0xFFD991, 0f))

        // panel dan meter
        val pw = 0.25f * ww
        val ph = 0.125f * hh
        kacaJam = Kaca((ww - pw) / 2f, 0.02f * hh, pw, ph, ph * 0.42f, false)
        val ch = 0.065f * hh
        val cw = 0.2f * ww
        kacaZon = Kaca(0.04f * ww, 0.03f * hh, cw, ch, ch / 2f, false)
        kacaObd = Kaca(0.96f * ww - cw, 0.03f * hh, cw, ch, ch / 2f, false)
        val dy = 0.43f * hh
        val dr = 0.215f * hh
        dailLaju = Dail(0.165f * ww, dy, dr, 220f, 20f, 10f, 200f, 0.115f, 1f, "km/j")
        dailRpm = Dail(0.835f * ww, dy, dr, 8000f, 1000f, 500f, 6500f, 0.2f, 1000f, "RPM")
        val sh = 0.118f * hh
        kacaStrip = Kaca(0.04f * ww, 0.665f * hh, 0.92f * ww, sh, sh * 0.3f, false)
        val dh = 0.18f * hh
        kacaDock = Kaca(0.04f * ww, 0.80f * hh, 0.92f * ww, dh, dh * 0.3f, false)
        kacaJam.sedia(p)
        kacaZon.sedia(p)
        kacaObd.sedia(p)
        kacaStrip.sedia(p)
        kacaDock.sedia(p)
        dailLaju.sedia(p)
        dailRpm.sedia(p)

        kunciKer = -1
        kaburPerlu = true
        paletBina = p
        sedia = true
    }

    // Langit, bukit, rumput dan jalan: tak bergerak, dilukis sekali sahaja.
    private fun lukisLatar(c: Canvas, p: Palet) {
        c.drawRect(0f, 0f, ww, hy + 10f, isiG(lin(0f, 0f, 0f, hy + 10f, 0f to rgb(p.langitAtas), 1f to rgb(p.langitBawah))))
        if (p.siang) {
            c.drawRect(
                0f, 0f, ww, hy + 10f,
                isiG(rad(ww * 0.74f, hy - 24f * ss, 200f * ss, 0f to rgb(0xFFF7D6, 0.75f), 1f to rgb(0xFFF7D6, 0f)))
            )
            val awan = arrayOf(
                floatArrayOf(0.12f, 0.07f, 40f), floatArrayOf(0.3f, 0.12f, 28f),
                floatArrayOf(0.58f, 0.045f, 34f), floatArrayOf(0.86f, 0.1f, 36f)
            )
            val pt = isi(rgb(0xFFFFFF, 0.8f))
            for (a in awan) {
                val x = a[0] * ww
                val y = a[1] * hh
                val r = a[2] * ss
                c.drawCircle(x, y, r, pt)
                c.drawCircle(x + r * 1.1f, y + r * 0.15f, r * 0.8f, pt)
                c.drawCircle(x - r * 1.1f, y + r * 0.2f, r * 0.7f, pt)
            }
        } else {
            for (i in 0 until 46) {
                val x = ((i * 977) % 1000) / 1000f * ww
                val y = ((i * 613) % 1000) / 1000f * hy * 0.9f
                val al = 0.25f + ((i * 37) % 50) / 100f
                c.drawRect(x, y, x + 2f * ss, y + 2f * ss, isi(rgb(0xFFFFFF, al)))
            }
            c.drawRect(
                0f, 0f, ww, hy + 10f,
                isiG(rad(ww * 0.70f, hy - 45f * ss, 110f * ss, 0f to rgb(0xDDE6FF, 0.35f), 1f to rgb(0xDDE6FF, 0f)))
            )
            c.drawCircle(ww * 0.70f, hy - 45f * ss, 16f * ss, isi(rgb(0xEEF2FF, 0.95f)))
        }

        // bukit
        val bukit = arrayOf(
            floatArrayOf(14f, 10f, 0.011f, 1f, 0.027f, 2f),
            floatArrayOf(8f, 7f, 0.017f, 3f, 0.041f, 0.5f)
        )
        for (k in 0 until 2) {
            val h = bukit[k]
            lt.rewind()
            lt.moveTo(0f, hy + 3f)
            var x = 0f
            while (x <= ww) {
                lt.lineTo(x, hy - (h[0] + h[1] * sin(x * h[2] + h[3]) + 5f * sin(x * h[4] + h[5])) * ss)
                x += 16f
            }
            lt.lineTo(ww, hy + 3f)
            lt.close()
            c.drawPath(lt, isi(rgb(if (k == 0) p.bukitJauh else p.bukitDekat)))
        }

        // rumput
        c.drawRect(0f, hy, ww, hh, isiG(lin(0f, hy, 0f, hh, 0f to rgb(p.rumputJauh), 1f to rgb(p.rumputDekat))))

        // bahu dan jalan
        quad(
            c, isi(rgb(p.bahu)),
            pX(-7f, ZN), pY(0f, ZN), pX(7f, ZN), pY(0f, ZN), pX(7f, ZF), pY(0f, ZF), pX(-7f, ZF), pY(0f, ZF)
        )
        quad(
            c, isiG(lin(0f, hy, 0f, hh, 0f to rgb(p.jalanJauh), 1f to rgb(p.jalanDekat))),
            pX(-5.25f, ZN), pY(0f, ZN), pX(5.25f, ZN), pY(0f, ZN), pX(5.25f, ZF), pY(0f, ZF), pX(-5.25f, ZF), pY(0f, ZF)
        )
    }

    // =====================================================================
    //  Bahagian yang bergerak: jalur, garisan, pagar, pokok, lampu, kereta
    // =====================================================================

    private fun lukisDinamik(c: Canvas, p: Palet) {
        lukisJalur(c, p)
        lukisPagar(c, p)
        lukisPokok(c, p)
        lukisLampu(c, p)

        // kabus di ufuk
        val kb = kabusShader
        if (kb != null) c.drawRect(0f, hy - 34f * ss, ww, hy + 150f * ss, isiG(kb))

        // kereta
        val k = kerBmp
        if (k != null) c.drawBitmap(k, kerX, kerY, bmp)
    }

    private fun lukisJalur(c: Canvas, p: Palet) {
        // jalur gelap pada jalan
        val sp = 8f
        val n0 = floor(jarak / sp).toInt()
        val pt = isi(rgb(0x000000, if (p.siang) 0.045f else 0.12f))
        for (i in 0 until 34) {
            val z0 = (n0 + i) * sp - jarak
            val z1 = z0 + sp / 2f
            if (z1 < ZN) continue
            if (z0 > ZF) break
            val a = max(z0, ZN)
            quad(c, pt, pX(-5.25f, a), pY(0f, a), pX(5.25f, a), pY(0f, a), pX(5.25f, z1), pY(0f, z1), pX(-5.25f, z1), pY(0f, z1))
        }

        // garisan tepi jalan
        for (x in floatArrayOf(-5f, 5f)) {
            quad(
                c, isi(rgb(p.garis, 0.9f)),
                pX(x - 0.1f, ZN), pY(0f, ZN), pX(x + 0.1f, ZN), pY(0f, ZN),
                pX(x + 0.1f, ZF), pY(0f, ZF), pX(x - 0.1f, ZF), pY(0f, ZF)
            )
        }

        // garisan putus-putus
        val sp2 = 12f
        val m0 = floor(jarak / sp2).toInt()
        val pt2 = isi(rgb(p.garis, 0.95f))
        for (i in 0 until 24) {
            var z0 = (m0 + i) * sp2 - jarak
            val z1 = z0 + 3.6f
            if (z1 < ZN) continue
            if (z0 > ZF) break
            z0 = max(z0, ZN)
            for (x in floatArrayOf(-1.75f, 1.75f)) {
                quad(
                    c, pt2,
                    pX(x - 0.075f, z0), pY(0f, z0), pX(x + 0.075f, z0), pY(0f, z0),
                    pX(x + 0.075f, z1), pY(0f, z1), pX(x - 0.075f, z1), pY(0f, z1)
                )
            }
        }
    }

    private fun lukisPagar(c: Canvas, p: Palet) {
        for (x in floatArrayOf(-7.2f, 7.2f)) {
            quad(
                c, isi(rgb(p.rel)),
                pX(x, ZN), pY(0.9f, ZN), pX(x, ZF), pY(0.9f, ZF), pX(x, ZF), pY(0.5f, ZF), pX(x, ZN), pY(0.5f, ZN)
            )
            quad(
                c, isi(rgb(p.relBawah)),
                pX(x, ZN), pY(0.5f, ZN), pX(x, ZF), pY(0.5f, ZF), pX(x, ZF), pY(0.4f, ZF), pX(x, ZN), pY(0.4f, ZN)
            )
            val sp = 4f
            val n0 = floor(jarak / sp).toInt()
            for (i in 0 until 40) {
                val z = (n0 + i) * sp - jarak
                if (z < ZN) continue
                if (z > 120f) break
                c.drawLine(pX(x, z), pY(0f, z), pX(x, z), pY(0.9f, z), gar(rgb(p.relBawah), max(1f, 0.13f * fo / z)))
            }
        }
    }

    private fun lukisPokok(c: Canvas, p: Palet) {
        val sp = 15f
        val n0 = floor(jarak / sp).toInt()
        for (i in 22 downTo 0) {
            val n = n0 + i
            val z = n * sp - jarak
            if (z < 20f) continue
            val al = min(1f, (z - 20f) / 10f)
            for (sd in intArrayOf(-1, 1)) {
                val xx = sd * (10f + ((n * 7 + (if (sd > 0) 3 else 0)) % 5) * 1.6f)
                val k = fo / z
                val bx = pX(xx, z)
                val by = pY(0f, z)
                c.drawLine(bx, by, bx, by - 2.6f * k, gar(rgb(p.batang, al), 0.35f * k))
                c.drawCircle(bx, by - 4.2f * k, 2.1f * k, isi(rgb(p.pokokB, al)))
                c.drawCircle(bx - 0.4f * k, by - 4.6f * k, 1.5f * k, isi(rgb(p.pokokA, al)))
            }
        }
    }

    private fun lukisLampu(c: Canvas, p: Palet) {
        val sp = 36f
        val n0 = floor(jarak / sp).toInt()
        val glow = glowLampu
        for (i in 7 downTo 0) {
            val n = n0 + i
            for (sd in intArrayOf(-1, 1)) {
                val z = n * sp - jarak + (if (sd > 0) sp / 2f else 0f)
                if (z < 14f || z > ZF) continue
                val al = min(1f, (z - 14f) / 8f)
                val xx = sd * 7.9f
                val k = fo / z
                val bx = pX(xx, z)
                val by = pY(0f, z)
                val ty = pY(8f, z)
                val lx = pX(xx - sd * 2.4f, z)
                val ly = pY(8.3f, z)
                lt.rewind()
                lt.moveTo(bx, by)
                lt.lineTo(bx, ty)
                lt.lineTo(lx, ly)
                c.drawPath(lt, gar(rgb(p.tiang, al), max(1f, 0.22f * k)))
                if (!p.siang && glow != null) {
                    c.save()
                    c.translate(lx, ly)
                    c.scale(4.5f * k, 4.5f * k)
                    val pt = isiG(glow)
                    pt.alpha = (al * 255f).toInt()
                    c.drawRect(-1.12f, -1.12f, 1.12f, 1.12f, pt)
                    c.restore()
                }
                c.drawCircle(lx, ly, max(1.5f, 0.4f * k), isi(rgb(if (p.siang) 0xDDE3EA else 0xFFF1C9, al)))
            }
        }
    }

    // =====================================================================
    //  Kereta (pandangan belakang). Dilukis sekali ke bitmap, kemudian dipaparkan.
    // =====================================================================

    private fun buatKereta(malam: Boolean, brek: Boolean) {
        val s = 0.232f * ww / 100f
        val bw = (144f * s).toInt() + 6
        val bh = (110f * s).toInt() + 6
        val b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val cc = Canvas(b)
        val gx = ww / 2f
        val gy = 0.60f * hh
        val kx = round(gx - 72f * s) - 3f
        val ky = round(gy - 92f * s) - 3f
        cc.translate(gx - kx, gy - ky)
        cc.scale(s, s)
        lukisKereta(cc, malam, brek)
        kerBmp = b
        kerX = kx
        kerY = ky
    }

    private fun lukisKereta(c: Canvas, malam: Boolean, br: Boolean) {
        val kbr = if (br) 1.8f else 1f
        val api = 0xFF2A1E

        // cahaya lampu belakang pada jalan
        val cahaya = rad(0f, 0f, 34f, 0f to rgb(api, (if (malam) 0.34f else 0.14f) * kbr), 1f to rgb(api, 0f))
        for (x in floatArrayOf(-36f, 36f)) {
            c.save()
            c.translate(x, 6f)
            c.scale(1f, 0.3f)
            c.drawCircle(0f, 0f, 34f, isiG(cahaya))
            c.restore()
        }

        // bayang bawah kereta
        c.save()
        c.scale(1f, 0.14f)
        c.drawCircle(
            0f, -14f, 64f,
            isiG(rad(0f, -14f, 64f, 0f to rgb(0x000000, 0.65f), 0.7f to rgb(0x000000, 0.3f), 1f to rgb(0x000000, 0f)))
        )
        c.restore()

        // tayar
        rr(c, isi(rgb(0x08090B)), -47f, -15f, 14f, 15f, 2f)
        rr(c, isi(rgb(0x08090B)), 33f, -15f, 14f, 15f, 2f)

        // bumper
        lt.rewind()
        lt.moveTo(-49f, -8f)
        lt.quadTo(-49f, -3f, -44f, -3f)
        lt.lineTo(44f, -3f)
        lt.quadTo(49f, -3f, 49f, -8f)
        lt.lineTo(49f, -27f)
        lt.lineTo(-49f, -27f)
        lt.close()
        c.drawPath(
            lt,
            isiG(lin(0f, -27f, 0f, -3f, 0f to rgb(0x252932), 0.35f to rgb(0x0D0F13), 1f to rgb(0x040405)))
        )
        quad(c, isi(rgb(0x030304)), -26f, -11f, 26f, -11f, 22f, -4f, -22f, -4f)
        kot.set(26f, -10.7f, 34f, -6.3f)
        c.drawOval(kot, isi(rgb(0x14171C)))
        c.drawOval(kot, gar(rgb(0x8A93A0, 0.7f), 0.5f))
        rr(c, isi(rgb(0xFF3B30, 0.85f)), -45f, -17f, 9f, 3.2f, 1f)
        rr(c, isi(rgb(0xFF3B30, 0.85f)), 36f, -17f, 9f, 3.2f, 1f)
        c.drawLine(-46f, -26f, 46f, -26f, gar(rgb(0xFFFFFF, 0.16f), 0.6f))

        // cermin sisi
        rr(c, isi(rgb(0x0B0C0F)), 46f, -68f, 9f, 10f, 3.5f)
        rr(c, isi(rgb(0x0B0C0F)), -55f, -68f, 9f, 10f, 3.5f)
        rr(c, isi(rgb(0xFFFFFF, 0.18f)), 47f, -67f, 7f, 2f, 1f)
        rr(c, isi(rgb(0xFFFFFF, 0.18f)), -54f, -67f, 7f, 2f, 1f)

        // badan
        val badan = Path()
        badan.moveTo(-47f, -27f)
        badan.lineTo(-47f, -52f)
        badan.quadTo(-47f, -60f, -42f, -64f)
        badan.lineTo(-35f, -78f)
        badan.quadTo(-31f, -86f, -20f, -87f)
        badan.lineTo(20f, -87f)
        badan.quadTo(31f, -86f, 35f, -78f)
        badan.lineTo(42f, -64f)
        badan.quadTo(47f, -60f, 47f, -52f)
        badan.lineTo(47f, -27f)
        badan.quadTo(47f, -24f, 44f, -24f)
        badan.lineTo(-44f, -24f)
        badan.quadTo(-47f, -24f, -47f, -27f)
        badan.close()
        c.drawPath(
            badan,
            isiG(lin(0f, -87f, 0f, -24f, 0f to rgb(0x38404D), 0.16f to rgb(0x171B22), 0.55f to rgb(0x0B0D11), 1f to rgb(0x050608)))
        )
        c.drawPath(
            badan,
            isiG(lin(-47f, 0f, 47f, 0f, 0f to rgb(0xFFFFFF, 0.10f), 0.12f to rgb(0xFFFFFF, 0f), 0.88f to rgb(0xFFFFFF, 0f), 1f to rgb(0xFFFFFF, 0.07f)))
        )

        // cahaya tepi bumbung
        lt.rewind()
        lt.moveTo(-33f, -80f)
        lt.quadTo(-28f, -85.7f, -18f, -85.9f)
        lt.lineTo(18f, -85.9f)
        lt.quadTo(28f, -85.7f, 33f, -80f)
        c.drawPath(
            lt,
            garG(lin(-35f, 0f, 35f, 0f, 0f to rgb(0xFFFFFF, 0f), 0.25f to rgb(0xFFFFFF, 0.5f), 0.6f to rgb(0xFFFFFF, 0.16f), 1f to rgb(0xFFFFFF, 0f)), 1.1f)
        )

        // garisan bahu
        c.drawLine(-46f, -52.5f, 46f, -52.5f, gar(rgb(0xFFFFFF, 0.10f), 0.6f))

        // tingkap belakang
        val tingkap = Path()
        tingkap.moveTo(-38f, -58f)
        tingkap.lineTo(-29f, -78f)
        tingkap.quadTo(-28f, -81f, -24f, -81f)
        tingkap.lineTo(24f, -81f)
        tingkap.quadTo(28f, -81f, 29f, -78f)
        tingkap.lineTo(38f, -58f)
        tingkap.quadTo(38f, -56f, 35f, -56f)
        tingkap.lineTo(-35f, -56f)
        tingkap.quadTo(-38f, -56f, -38f, -58f)
        tingkap.close()
        c.drawPath(tingkap, isiG(lin(0f, -81f, 0f, -56f, 0f to rgb(0x2C3947), 0.5f to rgb(0x0D131B), 1f to rgb(0x05070A))))
        quad(c, isi(rgb(0xFFFFFF, 0.09f)), -26f, -79f, -10f, -79f, -23f, -57.5f, -35f, -57.5f)
        quad(c, isi(rgb(0xFFFFFF, 0.05f)), -6f, -79f, 0f, -79f, -13f, -57.5f, -19f, -57.5f)
        c.drawLine(-36f, -62f, 36f, -62f, gar(rgb(0xFFFFFF, 0.07f), 0.5f))
        c.drawLine(-33.5f, -67f, 33.5f, -67f, gar(rgb(0xFFFFFF, 0.07f), 0.5f))
        c.drawLine(-31f, -72f, 31f, -72f, gar(rgb(0xFFFFFF, 0.07f), 0.5f))
        c.drawPath(tingkap, gar(rgb(0x000000, 0.6f), 0.8f))

        // lampu brek tinggi
        rr(c, isi(rgb(api, if (br) 1f else if (malam) 0.85f else 0.6f)), -13f, -79.2f, 26f, 1.8f, 0.8f)

        // cahaya lampu belakang
        val pancar = rad(0f, 0f, 24f, 0f to rgb(api, (if (malam) 0.5f else 0.22f) * (if (br) 1.7f else 1f)), 1f to rgb(api, 0f))
        for (x in floatArrayOf(-36f, 36f)) {
            c.save()
            c.translate(x, -48f)
            c.drawCircle(0f, 0f, 24f, isiG(pancar))
            c.restore()
        }

        // lampu belakang (kanan, kemudian dicerminkan ke kiri)
        val ekor = Path()
        ekor.moveTo(46.5f, -61f)
        ekor.quadTo(46.5f, -63f, 44f, -62.5f)
        ekor.lineTo(37f, -60f)
        ekor.quadTo(35f, -59f, 34f, -57.5f)
        ekor.lineTo(26.5f, -46f)
        ekor.lineTo(26.5f, -37f)
        ekor.quadTo(26.5f, -35.5f, 28f, -35.5f)
        ekor.lineTo(45f, -35.5f)
        ekor.quadTo(46.5f, -35.5f, 46.5f, -37f)
        ekor.close()
        for (m in floatArrayOf(1f, -1f)) {
            c.save()
            c.scale(m, 1f)
            val a1 = if (br) 0xFF5648 else 0xE8372C
            val a2 = if (br) 0xD2101C else 0x8E0A12
            c.drawPath(ekor, isiG(lin(46f, 0f, 26f, 0f, 0f to rgb(a1), 1f to rgb(a2))))
            c.drawPath(ekor, isiG(lin(0f, -61f, 0f, -36f, 0f to rgb(0xFFFFFF, 0.22f), 0.4f to rgb(0xFFFFFF, 0f), 1f to rgb(0x000000, 0.3f))))
            val led = rgb(0xFFB4AA, if (br) 0.95f else 0.75f)
            c.drawLine(44f, -55f, 36f, -55f, gar(led, 1.3f, true))
            c.drawLine(44f, -48.5f, 29f, -48.5f, gar(led, 1.3f, true))
            c.drawLine(44f, -42f, 29f, -42f, gar(led, 1.3f, true))
            c.drawPath(ekor, gar(rgb(0x22040A, 0.9f), 0.6f))
            c.restore()
        }

        // hiasan krom dan lambang kosong
        rr(c, isi(rgb(0x0E1116)), -25.5f, -47f, 51f, 3.2f, 1f)
        c.drawLine(-24f, -47f, 24f, -47f, gar(rgb(0xA9B3C2, 0.6f), 0.4f))
        c.drawCircle(0f, -45.4f, 2.3f, isiG(lin(0f, -48f, 0f, -43f, 0f to rgb(0xE5EAF1), 1f to rgb(0x6B7480))))

        // plat nombor kosong
        rr(c, isi(rgb(0xE1E6EC)), -13f, -38f, 26f, 9f, 1.2f)
        c.drawRoundRect(-13f, -38f, 13f, -29f, 1.2f, 1.2f, gar(rgb(0x8A9099), 0.4f))
        val bar = isi(rgb(0x2B2F36))
        for (i in 0 until 6) {
            val bx = -10.4f + i * 3.6f
            c.drawRect(bx, -35.4f, bx + 2f, -30.8f, bar)
        }
    }

    // =====================================================================
    //  Ikon lukisan untuk dok (bila app belum dipilih)
    // =====================================================================

    private fun glif(c: Canvas, t: Int, x: Float, y: Float, s: Float) {
        val putih = rgb(0xFFFFFF)
        when (t) {
            0 -> {
                lt.rewind()
                lt.moveTo(x, y - 0.42f * s)
                lt.lineTo(x + 0.3f * s, y + 0.36f * s)
                lt.lineTo(x, y + 0.17f * s)
                lt.lineTo(x - 0.3f * s, y + 0.36f * s)
                lt.close()
                c.drawPath(lt, isi(putih))
            }
            1 -> {
                lt.rewind()
                lt.moveTo(x, y + 0.44f * s)
                lt.cubicTo(x - 0.38f * s, y + 0.02f * s, x - 0.32f * s, y - 0.42f * s, x, y - 0.42f * s)
                lt.cubicTo(x + 0.32f * s, y - 0.42f * s, x + 0.38f * s, y + 0.02f * s, x, y + 0.44f * s)
                lt.close()
                c.drawPath(lt, isi(putih))
                c.drawCircle(x, y - 0.14f * s, 0.12f * s, isi(rgb(0x059669)))
            }
            2 -> {
                val ex = x - 0.13f * s
                val ey = y + 0.26f * s
                c.save()
                c.rotate(-20f, ex, ey)
                kot.set(ex - 0.17f * s, ey - 0.125f * s, ex + 0.17f * s, ey + 0.125f * s)
                c.drawOval(kot, isi(putih))
                c.restore()
                lt.rewind()
                lt.moveTo(x + 0.03f * s, y + 0.2f * s)
                lt.lineTo(x + 0.03f * s, y - 0.34f * s)
                lt.quadTo(x + 0.22f * s, y - 0.3f * s, x + 0.3f * s, y - 0.06f * s)
                c.drawPath(lt, gar(putih, 0.07f * s, true))
            }
            3 -> {
                val oy = y + 0.3f * s
                c.drawCircle(x, oy, 0.07f * s, isi(putih))
                for (jr in floatArrayOf(0.2f, 0.36f, 0.52f)) {
                    kot.set(x - jr * s, oy - jr * s, x + jr * s, oy + jr * s)
                    c.drawArc(kot, 225f, 90f, false, gar(putih, 0.07f * s, true))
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
                c.drawPath(lt, gar(putih, 0.075f * s, true))
            }
            else -> {
                val pt = isi(putih)
                for (i in 0 until 3) {
                    for (j in 0 until 3) {
                        val gx = x - 0.3f * s + i * 0.21f * s
                        val gy = y - 0.3f * s + j * 0.21f * s
                        c.drawRoundRect(gx, gy, gx + 0.17f * s, gy + 0.17f * s, 0.04f * s, 0.04f * s, pt)
                    }
                }
            }
        }
    }

    // =====================================================================
    //  Lukis skrin
    // =====================================================================

    private fun kemaskiniKabur(p: Palet) {
        lowIdx = 1 - lowIdx
        val b = lowBmp[lowIdx] ?: return
        val lc = lowCan[lowIdx] ?: return
        val lk = latarKecil
        if (lk != null) lc.drawBitmap(lk, 0f, 0f, null)
        lc.save()
        lc.scale(b.width / ww, b.height / hh)
        lukisDinamik(lc, p)
        lc.restore()
        val sh = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val m = Matrix()
        m.setScale(ww / b.width, hh / b.height)
        sh.setLocalMatrix(m)
        kab.shader = sh
    }

    override fun onDraw(c: Canvas) {
        if (ww < 8f || hh < 8f) return
        val kini = SystemClock.uptimeMillis()
        val dt = min(kini - masaLukis, 50L) / 1000f
        masaLukis = kini
        if (mulaMasa == 0L) mulaMasa = kini

        val p = if (siang) SIANG else MALAM
        if (paletBina !== p) bina(p)

        // keadaan
        if (kini - masaGps > 4000L) laju = 0f
        val ts = (kini - mulaMasa) / 1600f
        val sapu = if (ts < 1f) sin(PI_F * ts) else 0f
        val sasarLaju = max(laju, sapu * 220f)
        val r = rpm
        val sasarRpm = max(if (r < 0) 0f else r.toFloat(), sapu * 8000f)
        lajuTampil += (sasarLaju - lajuTampil) * min(1f, dt * 6f)
        rpmTampil += (sasarRpm - rpmTampil) * min(1f, dt * 8f)
        jarak = (jarak + lajuTampil / 3.6f * dt) % 3600f
        val brek = kini < brekSehingga

        val kunci = (if (p.siang) 0 else 1) + (if (brek) 2 else 0)
        if (kunci != kunciKer) {
            buatKereta(!p.siang, brek)
            kunciKer = kunci
            kaburPerlu = true
        }
        bil++
        if (kaburPerlu || bil % 3 == 0) {
            kemaskiniKabur(p)
            kaburPerlu = false
        }

        val lb = latar
        if (lb != null) c.drawBitmap(lb, 0f, 0f, null)
        lukisDinamik(c, p)
        lukisUi(c, p)

        val aktif = laju > 0.5f || abs(lajuTampil - sasarLaju) > 0.3f ||
            abs(rpmTampil - sasarRpm) > 3f || ts < 1.1f || brek
        removeCallbacks(tik)
        postDelayed(tik, if (aktif) 33L else 1000L)
    }

    private fun lukisUi(c: Canvas, p: Palet) {
        kemaskiniJam()

        // jam dan tarikh
        val kj = kacaJam
        kj.lukis(c, p)
        tulis(c, jamTeks, kj.kx + kj.kw / 2f, kj.ky + 0.057f * hh, 0.082f * hh, rgb(p.teks), true)
        tulis(c, tarikhTeks, kj.kx + kj.kw / 2f, kj.ky + 0.108f * hh, 0.026f * hh, rgb(p.teks2), false)

        // status zon dan OBD
        val kz = kacaZon
        kz.lukis(c, p)
        val zonAda = zon != null
        tulis(
            c, if (zonAda) "Zon $zon" else "Pilih zon",
            kz.kx + kz.kw / 2f + 8f * ss, kz.ky + kz.kh / 2f, 0.027f * hh, rgb(p.teks), false
        )
        c.drawCircle(kz.kx + 22f * ss, kz.ky + kz.kh / 2f, 6f * ss, isi(rgb(if (zonAda) 0x14B8A6 else 0x9CA3AF)))
        val ko = kacaObd
        ko.lukis(c, p)
        val obdAda = rpm >= 0
        tulis(
            c, if (obdAda) "OBD tersambung" else "OBD belum sambung",
            ko.kx + ko.kw / 2f + 8f * ss, ko.ky + ko.kh / 2f, 0.027f * hh, rgb(p.teks), false
        )
        c.drawCircle(ko.kx + 22f * ss, ko.ky + ko.kh / 2f, 6f * ss, isi(rgb(if (obdAda) 0x22C55E else 0x9CA3AF)))

        // meter laju dan RPM
        dailLaju.lukis(c, p, lajuTampil, Math.round(lajuTampil).toString())
        val digitRpm = if (rpm < 0) "--" else (Math.round(rpmTampil / 10f) * 10).toString()
        dailRpm.lukis(c, p, rpmTampil, digitRpm)

        // waktu solat
        val ks = kacaStrip
        ks.lukis(c, p)
        val cw = ks.kw / 6f
        for (i in 0 until 6) {
            val x0 = ks.kx + i * cw
            val hi = i == seterusnya
            if (hi) {
                val ix = x0 + 6f * ss
                val iy = ks.ky + 6f * ss
                val iw = cw - 12f * ss
                val ih = ks.kh - 12f * ss
                val jr = ks.kh * 0.24f
                c.drawRoundRect(
                    ix, iy, ix + iw, iy + ih, jr, jr,
                    isiG(lin(0f, iy, 0f, iy + ih, 0f to rgb(0x2DD4BF, 0.95f), 1f to rgb(0x0F766E, 0.95f)))
                )
                c.drawRoundRect(
                    ix, iy, ix + iw, iy + ih, jr, jr,
                    garG(lin(ix, iy, ix + iw, iy + ih, 0f to rgb(0xFFFFFF, 0.9f), 0.5f to rgb(0xFFFFFF, 0.1f), 1f to rgb(0xFFFFFF, 0.5f)), 1.4f)
                )
            } else if (i > 0) {
                c.drawLine(x0, ks.ky + ks.kh * 0.22f, x0, ks.ky + ks.kh * 0.78f, gar(rgb(p.teks, 0.12f), 1f))
            }
            tulis(
                c, NAMA_SOLAT[i], x0 + cw / 2f, ks.ky + ks.kh * (if (hi) 0.27f else 0.32f), 0.028f * hh,
                if (hi) rgb(0xFFFFFF, 0.9f) else rgb(p.teks2), false
            )
            tulis(
                c, solat.getOrElse(i) { "--:--" }, x0 + cw / 2f, ks.ky + ks.kh * (if (hi) 0.55f else 0.64f), 0.044f * hh,
                if (hi) rgb(0xFFFFFF) else rgb(p.teks), true
            )
            if (hi) tulis(c, teksMinit(), x0 + cw / 2f, ks.ky + ks.kh * 0.82f, 0.022f * hh, rgb(0xFFFFFF, 0.9f), false)
        }

        // dok app
        val kd = kacaDock
        kd.lukis(c, p)
        val cd = kd.kw / 6f
        val isz = 0.098f * hh
        for (i in 0 until 6) {
            val cx0 = kd.kx + i * cd + cd / 2f
            val iy = kd.ky + 0.022f * hh
            if (i == ditekan) {
                c.drawRoundRect(
                    cx0 - cd / 2f + 6f * ss, kd.ky + 6f * ss, cx0 + cd / 2f - 6f * ss, kd.ky + kd.kh - 6f * ss,
                    isz * 0.3f, isz * 0.3f, isi(rgb(p.teks, 0.14f))
                )
            }
            val d = ikon.getOrNull(i)
            if (d != null) {
                d.setBounds(
                    Math.round(cx0 - isz / 2f), Math.round(iy),
                    Math.round(cx0 + isz / 2f), Math.round(iy + isz)
                )
                d.draw(c)
            } else {
                val tl = TILE[i]
                c.drawRoundRect(
                    cx0 - isz / 2f, iy, cx0 + isz / 2f, iy + isz, isz * 0.24f, isz * 0.24f,
                    isiG(lin(0f, iy, 0f, iy + isz, 0f to rgb(tl[0]), 1f to rgb(tl[1])))
                )
                c.drawRoundRect(
                    cx0 - isz / 2f, iy, cx0 + isz / 2f, iy + isz, isz * 0.24f, isz * 0.24f,
                    gar(rgb(0xFFFFFF, 0.55f), 1.2f)
                )
                glif(c, i, cx0, iy + isz / 2f, isz)
            }
            tulis(c, NAMA[i], cx0, kd.ky + kd.kh - 0.04f * hh, 0.03f * hh, rgb(p.teks), false)
        }
    }
}
