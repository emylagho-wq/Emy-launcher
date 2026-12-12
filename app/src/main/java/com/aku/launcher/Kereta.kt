package com.aku.launcher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

// Lapisan atas: jam, meter gaya BMW, waktu solat dan dok app.
// Kereta 3D dilukis oleh Adegan3D di belakang lapisan ini.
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
    var bilaTukar: () -> Unit = {}
    var adegan: Adegan3D? = null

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
    private var dahMinta = false

    // ===== Alat lukis =====
    private val cat = Paint()
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lt = Path()
    private val kot = RectF()
    private val tfSedang: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val tfTebal: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    // ===== Ukuran =====
    private var ww = 0f
    private var hh = 0f
    private var ss = 1f
    private var sedia = false
    private var vKiri: Shader? = null
    private var vKanan: Shader? = null
    private var vAtas: Shader? = null
    private var vBawah: Shader? = null
    private lateinit var meterLaju: Meter
    private lateinit var meterRpm: Meter
    private val zonKotak = RectF()
    private val obdKotak = RectF()
    private val solatKotak = RectF()
    private val dokKotak = RectF()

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
    private var seret = false
    private var sentuhX = 0f
    private var sentuhY = 0f
    private var akhirX = 0f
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

    companion object {
        const val ZON = 10
        const val OBD = 11
        const val JAM = 12
        const val PI_F = 3.1415927f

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
    //  Sentuhan: tekan butang, atau seret untuk pusing kereta
    // =====================================================================

    private fun sasaranDi(x: Float, y: Float): Int {
        if (dokKotak.contains(x, y)) {
            val i = ((x - dokKotak.left) / (dokKotak.width() / 6f)).toInt()
            return min(5, max(0, i))
        }
        if (solatKotak.contains(x, y) || zonKotak.contains(x, y)) return ZON
        if (obdKotak.contains(x, y) || meterRpm.kotak.contains(x, y)) return OBD
        if (y < 0.16f * hh && x > 0.35f * ww && x < 0.65f * ww) return JAM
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
        else if (s == JAM) bilaTukar()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!sedia) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sasaran = sasaranDi(e.x, e.y)
                panjang = false
                seret = false
                sentuhX = e.x
                sentuhY = e.y
                akhirX = e.x
                ditekan = if (sasaran in 0..5) sasaran else -1
                if (sasaran >= 0) postDelayed(tahanKerja, ViewConfiguration.getLongPressTimeout().toLong())
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (!seret && (abs(e.x - sentuhX) > tolak || abs(e.y - sentuhY) > tolak)) {
                    if (sasaran >= 0) batal()
                    seret = true
                    akhirX = e.x
                }
                if (seret) {
                    adegan?.seret(e.x - akhirX)
                    akhirX = e.x
                }
            }
            MotionEvent.ACTION_UP -> {
                val s = sasaran
                val lama = panjang
                val sr = seret
                batal()
                seret = false
                if (s >= 0 && !lama && !sr) tindak(s)
            }
            MotionEvent.ACTION_CANCEL -> {
                seret = false
                batal()
            }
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

    private fun tulis(c: Canvas, s: String, x: Float, y: Float, saiz: Float, warna: Int, tebal: Boolean, bayang: Boolean = false) {
        tp.textSize = saiz
        tp.color = warna
        tp.typeface = if (tebal) tfTebal else tfSedang
        tp.textAlign = Paint.Align.CENTER
        if (bayang) tp.setShadowLayer(10f * ss, 0f, 2f * ss, rgb(0x000000, 0.6f)) else tp.clearShadowLayer()
        c.drawText(s, x, y - (tp.ascent() + tp.descent()) / 2f, tp)
    }

    private fun panel(c: Canvas, k: RectF, r: Float) {
        c.drawRoundRect(k, r, r, isi(rgb(0x0A0D14, 0.58f)))
        c.drawRoundRect(k, r, r, gar(rgb(0xFFFFFF, 0.13f), 1.2f))
        c.drawLine(k.left + r, k.top + 1f, k.right - r, k.top + 1f, gar(rgb(0xFFFFFF, 0.22f), 1.2f))
    }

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
    //  Meter gaya kluster digital BMW (bentuk bersegi, garis merah)
    // =====================================================================

    private inner class Meter(
        val gx: Float, val gy: Float, val gw: Float, val gh: Float, val cermin: Boolean,
        val maks: Float, val besar: Float, val kecil: Float, val merah: Float, val bahagi: Float,
        val unitTeks: String, val label: String?
    ) {
        val kotak = RectF(gx, gy, gx + gw, gy + gh)
        private val px: FloatArray
        private val py: FloatArray
        private val pl: FloatArray
        private val panjangG: Float
        private val latar: Shader
        private var hx = 0f
        private var hy = 0f
        private var htx = 1f
        private var hty = 0f

        init {
            val mentah = arrayOf(
                floatArrayOf(0.64f, 1.0f), floatArrayOf(0.17f, 1.0f), floatArrayOf(0.02f, 0.75f),
                floatArrayOf(0.02f, 0.30f), floatArrayOf(0.19f, 0.0f), floatArrayOf(0.97f, 0.0f)
            )
            val tx = FloatArray(mentah.size) { gx + (if (cermin) 1f - mentah[it][0] else mentah[it][0]) * gw }
            val ty = FloatArray(mentah.size) { gy + mentah[it][1] * gh }
            val ox = ArrayList<Float>()
            val oy = ArrayList<Float>()
            val jr = 0.10f * gw
            for (i in tx.indices) {
                if (i == 0 || i == tx.size - 1) {
                    ox.add(tx[i])
                    oy.add(ty[i])
                    continue
                }
                val la = hypot(tx[i] - tx[i - 1], ty[i] - ty[i - 1])
                val lb = hypot(tx[i + 1] - tx[i], ty[i + 1] - ty[i])
                val r = min(jr, min(la / 2f, lb / 2f))
                val sx = tx[i] + (tx[i - 1] - tx[i]) * r / la
                val sy = ty[i] + (ty[i - 1] - ty[i]) * r / la
                val ex = tx[i] + (tx[i + 1] - tx[i]) * r / lb
                val ey = ty[i] + (ty[i + 1] - ty[i]) * r / lb
                for (k in 0..8) {
                    val t = k / 8f
                    ox.add((1 - t) * (1 - t) * sx + 2 * t * (1 - t) * tx[i] + t * t * ex)
                    oy.add((1 - t) * (1 - t) * sy + 2 * t * (1 - t) * ty[i] + t * t * ey)
                }
            }
            px = ox.toFloatArray()
            py = oy.toFloatArray()
            pl = FloatArray(px.size)
            for (i in 1 until px.size) pl[i] = pl[i - 1] + hypot(px[i] - px[i - 1], py[i] - py[i - 1])
            panjangG = pl[pl.size - 1]
            val bx = gx + gw * 0.5f
            val by = gy + gh * 0.5f
            latar = rad(bx, by, gw * 0.62f, 0f to rgb(0x020306, 0.72f), 0.6f to rgb(0x020306, 0.5f), 1f to rgb(0x020306, 0f))
        }

        private fun pada(dIn: Float) {
            val d = max(0f, min(panjangG, dIn))
            var i = 1
            while (i < pl.size - 1 && pl[i] < d) i++
            var seg = pl[i] - pl[i - 1]
            if (seg == 0f) seg = 1f
            val t = (d - pl[i - 1]) / seg
            htx = (px[i] - px[i - 1]) / seg
            hty = (py[i] - py[i - 1]) / seg
            hx = px[i - 1] + (px[i] - px[i - 1]) * t
            hy = py[i - 1] + (py[i] - py[i - 1]) * t
        }

        private fun laluan(dari: Float, ke: Float): Path {
            lt.rewind()
            pada(dari)
            lt.moveTo(hx, hy)
            for (i in px.indices) if (pl[i] > dari && pl[i] < ke) lt.lineTo(px[i], py[i])
            pada(ke)
            lt.lineTo(hx, hy)
            return lt
        }

        fun lukis(c: Canvas, nilai: Float, digit: String) {
            val sg = if (cermin) -1f else 1f
            c.drawRect(gx - gw * 0.2f, gy - gh * 0.3f, gx + gw * 1.2f, gy + gh * 1.3f, isiG(latar))

            // garis luar
            c.drawPath(laluan(0f, panjangG), gar(rgb(0xFF2A2A, 0.12f), 8f * ss, true))
            c.drawPath(laluan(0f, panjangG), gar(rgb(0xFF6A60, 0.55f), 1.6f * ss, true))
            // zon merah
            c.drawPath(laluan(panjangG * merah / maks, panjangG), gar(rgb(0xFF1E1E, 0.95f), 6f * ss, true))
            // nilai semasa
            val dv = panjangG * max(0f, min(nilai, maks)) / maks
            if (dv > 0.5f) {
                c.drawPath(laluan(0f, dv), gar(rgb(0xFF2A10, 0.12f), 22f * ss, true))
                c.drawPath(laluan(0f, dv), gar(rgb(0xFF2A10, 0.25f), 12f * ss, true))
                c.drawPath(laluan(0f, dv), gar(rgb(0xFF3A2A), 6f * ss, true))
            }

            // skala dan nombor
            var akhirLx = -9999f
            var akhirLy = -9999f
            var v = 0f
            while (v <= maks + 0.001f) {
                pada(panjangG * v / maks)
                val nx = -hty * sg
                val ny = htx * sg
                val bs = abs(v / besar - round(v / besar)) < 0.0001f
                val l = (if (bs) 20f else 11f) * ss
                val warna = if (v >= merah) rgb(0xFF4040) else rgb(0xFFFFFF, if (bs) 0.95f else 0.55f)
                c.drawLine(
                    hx + nx * 6f * ss, hy + ny * 6f * ss, hx + nx * (6f * ss + l), hy + ny * (6f * ss + l),
                    gar(warna, (if (bs) 2.6f else 1.5f) * ss)
                )
                val lx = hx + nx * 44f * ss
                val ly = hy + ny * 44f * ss
                if (bs && hypot(lx - akhirLx, ly - akhirLy) > 52f * ss) {
                    akhirLx = lx
                    akhirLy = ly
                    tulis(
                        c, round(v / bahagi).toInt().toString(), lx, ly, 23f * ss,
                        if (v >= merah) rgb(0xFF5A50) else rgb(0xFFFFFF, 0.95f), false
                    )
                }
                v += kecil
            }

            // jarum
            pada(dv)
            val nx = -hty * sg
            val ny = htx * sg
            c.drawLine(hx - nx * 4f * ss, hy - ny * 4f * ss, hx + nx * 30f * ss, hy + ny * 30f * ss, gar(rgb(0xFF6A50, 0.15f), 12f * ss, true))
            c.drawLine(hx - nx * 4f * ss, hy - ny * 4f * ss, hx + nx * 30f * ss, hy + ny * 30f * ss, gar(rgb(0xFF6A50, 0.35f), 6f * ss, true))
            c.drawLine(hx - nx * 4f * ss, hy - ny * 4f * ss, hx + nx * 30f * ss, hy + ny * 30f * ss, gar(rgb(0xFFFFFF), 2.8f * ss, true))

            // bacaan digital
            val cx = gx + gw * (if (cermin) 0.45f else 0.55f)
            val cy = gy + gh * 0.52f
            tulis(c, digit, cx, cy, gh * 0.24f, rgb(0xFFFFFF), true)
            c.drawRect(cx - gw * 0.16f, cy + gh * 0.15f, cx + gw * 0.16f, cy + gh * 0.15f + 2f * ss, isi(rgb(0xFF3B3B, 0.9f)))
            tulis(c, unitTeks, cx, cy + gh * 0.23f, gh * 0.065f, rgb(0xFFFFFF, 0.7f), false)
            val lb = label
            if (lb != null) tulis(c, lb, cx, cy - gh * 0.2f, gh * 0.06f, rgb(0xFF4040), true)
        }
    }

    // =====================================================================
    //  Bina bila saiz berubah
    // =====================================================================

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        ww = w.toFloat()
        hh = h.toFloat()
        ss = hh / 730f
        if (w < 8 || h < 8) return

        vKiri = lin(0f, 0f, ww * 0.38f, 0f, 0f to rgb(0x000000, 0.6f), 1f to rgb(0x000000, 0f))
        vKanan = lin(ww, 0f, ww * 0.62f, 0f, 0f to rgb(0x000000, 0.6f), 1f to rgb(0x000000, 0f))
        vAtas = lin(0f, 0f, 0f, hh * 0.2f, 0f to rgb(0x000000, 0.5f), 1f to rgb(0x000000, 0f))
        vBawah = lin(0f, hh * 0.62f, 0f, hh, 0f to rgb(0x000000, 0f), 1f to rgb(0x000000, 0.65f))

        val ch = 0.06f * hh
        val cw = 0.17f * ww
        zonKotak.set(0.025f * ww, 0.035f * hh, 0.025f * ww + cw, 0.035f * hh + ch)
        obdKotak.set(0.975f * ww - cw, 0.035f * hh, 0.975f * ww, 0.035f * hh + ch)
        solatKotak.set(0.03f * ww, 0.655f * hh, 0.97f * ww, 0.77f * hh)
        dokKotak.set(0.03f * ww, 0.79f * hh, 0.97f * ww, 0.98f * hh)

        val gw = 0.29f * ww
        val gh = 0.43f * hh
        val gy = 0.17f * hh
        meterLaju = Meter(0.02f * ww, gy, gw, gh, false, 200f, 20f, 10f, 180f, 1f, "km/j", null)
        meterRpm = Meter(0.98f * ww - gw, gy, gw, gh, true, 8000f, 1000f, 500f, 6500f, 1000f, "RPM", "SPORT")
        sedia = true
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
    //  Lukis
    // =====================================================================

    override fun onDraw(c: Canvas) {
        if (!sedia) return
        val kini = SystemClock.uptimeMillis()
        val dt = min(kini - masaLukis, 50L) / 1000f
        masaLukis = kini
        if (mulaMasa == 0L) mulaMasa = kini

        if (kini - masaGps > 4000L) laju = 0f
        val ts = (kini - mulaMasa) / 1600f
        val sapu = if (ts < 1f) sin(PI_F * ts) else 0f
        val sasarLaju = max(laju, sapu * 200f)
        val r = rpm
        val sasarRpm = max(if (r < 0) 0f else r.toFloat(), sapu * 8000f)
        lajuTampil += (sasarLaju - lajuTampil) * min(1f, dt * 6f)
        rpmTampil += (sasarRpm - rpmTampil) * min(1f, dt * 8f)
        val brek = kini < brekSehingga
        adegan?.kemaskini(laju, !siang, brek)

        lukisUi(c)

        val aktif = abs(lajuTampil - sasarLaju) > 0.3f || abs(rpmTampil - sasarRpm) > 3f || ts < 1.1f
        removeCallbacks(tik)
        postDelayed(tik, if (aktif) 33L else 1000L)
    }

    private fun lukisUi(c: Canvas) {
        kemaskiniJam()

        // gelapkan tepi supaya tulisan jelas di atas paparan 3D
        vKiri?.let { c.drawRect(0f, 0f, ww * 0.38f, hh, isiG(it)) }
        vKanan?.let { c.drawRect(ww * 0.62f, 0f, ww, hh, isiG(it)) }
        vAtas?.let { c.drawRect(0f, 0f, ww, hh * 0.2f, isiG(it)) }
        vBawah?.let { c.drawRect(0f, hh * 0.62f, ww, hh, isiG(it)) }

        // jam dan tarikh
        tulis(c, jamTeks, ww / 2f, 0.068f * hh, 0.085f * hh, rgb(0xFFFFFF), true, true)
        tulis(c, tarikhTeks, ww / 2f, 0.13f * hh, 0.026f * hh, rgb(0xFFFFFF, 0.7f), false, true)

        // cip zon dan OBD
        val ch = zonKotak.height()
        panel(c, zonKotak, ch / 2f)
        val zonAda = zon != null
        c.drawCircle(zonKotak.left + 20f * ss, zonKotak.centerY(), 5f * ss, isi(rgb(if (zonAda) 0x14B8A6 else 0x9CA3AF)))
        tulis(
            c, if (zonAda) "Zon $zon" else "Pilih zon", zonKotak.centerX() + 8f * ss, zonKotak.centerY(),
            0.026f * hh, rgb(0xFFFFFF), false
        )
        panel(c, obdKotak, ch / 2f)
        val obdAda = rpm >= 0
        c.drawCircle(obdKotak.left + 20f * ss, obdKotak.centerY(), 5f * ss, isi(rgb(if (obdAda) 0x22C55E else 0x9CA3AF)))
        tulis(
            c, if (obdAda) "OBD tersambung" else "OBD belum sambung", obdKotak.centerX() + 8f * ss, obdKotak.centerY(),
            0.026f * hh, rgb(0xFFFFFF), false
        )

        // meter
        meterLaju.lukis(c, lajuTampil, Math.round(lajuTampil).toString())
        val digitRpm = if (rpm < 0) "--" else (Math.round(rpmTampil / 10f) * 10).toString()
        meterRpm.lukis(c, rpmTampil, digitRpm)

        // waktu solat
        val sk = solatKotak
        panel(c, sk, sk.height() * 0.28f)
        val cw = sk.width() / 6f
        for (i in 0 until 6) {
            val x0 = sk.left + i * cw
            val hi = i == seterusnya
            if (hi) {
                val jr = sk.height() * 0.22f
                kot.set(x0 + 5f * ss, sk.top + 5f * ss, x0 + cw - 5f * ss, sk.bottom - 5f * ss)
                c.drawRoundRect(kot, jr, jr, isiG(lin(0f, sk.top, 0f, sk.bottom, 0f to rgb(0xFF4040, 0.95f), 1f to rgb(0xA3101C, 0.95f))))
                c.drawRoundRect(kot, jr, jr, gar(rgb(0xFFFFFF, 0.35f), 1f))
            } else if (i > 0) {
                c.drawLine(x0, sk.top + sk.height() * 0.22f, x0, sk.top + sk.height() * 0.78f, gar(rgb(0xFFFFFF, 0.12f), 1f))
            }
            tulis(
                c, NAMA_SOLAT[i], x0 + cw / 2f, sk.top + sk.height() * (if (hi) 0.27f else 0.32f), 0.027f * hh,
                rgb(0xFFFFFF, if (hi) 0.9f else 0.6f), false
            )
            tulis(
                c, solat.getOrElse(i) { "--:--" }, x0 + cw / 2f, sk.top + sk.height() * (if (hi) 0.55f else 0.64f),
                0.043f * hh, rgb(0xFFFFFF), true
            )
            if (hi) tulis(c, teksMinit(), x0 + cw / 2f, sk.top + sk.height() * 0.82f, 0.021f * hh, rgb(0xFFFFFF, 0.9f), false)
        }

        // dok app
        val dk = dokKotak
        panel(c, dk, dk.height() * 0.28f)
        val cd = dk.width() / 6f
        val isz = 0.098f * hh
        for (i in 0 until 6) {
            val cx0 = dk.left + i * cd + cd / 2f
            val iy = dk.top + 0.02f * hh
            if (i == ditekan) {
                kot.set(cx0 - cd / 2f + 6f * ss, dk.top + 6f * ss, cx0 + cd / 2f - 6f * ss, dk.bottom - 6f * ss)
                c.drawRoundRect(kot, isz * 0.3f, isz * 0.3f, isi(rgb(0xFFFFFF, 0.14f)))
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
                kot.set(cx0 - isz / 2f, iy, cx0 + isz / 2f, iy + isz)
                c.drawRoundRect(kot, isz * 0.24f, isz * 0.24f, isiG(lin(0f, iy, 0f, iy + isz, 0f to rgb(tl[0]), 1f to rgb(tl[1]))))
                c.drawRoundRect(kot, isz * 0.24f, isz * 0.24f, gar(rgb(0xFFFFFF, 0.35f), 1.2f))
                glif(c, i, cx0, iy + isz / 2f, isz)
            }
            tulis(c, NAMA[i], cx0, dk.bottom - 0.038f * hh, 0.029f * hh, rgb(0xFFFFFF, 0.92f), false)
        }
    }
}
