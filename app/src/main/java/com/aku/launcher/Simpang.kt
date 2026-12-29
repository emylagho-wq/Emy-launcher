package com.aku.launcher

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Simpang besar: jalan sebenar di sekitar simpang seterusnya, dibesarkan, dengan anak panah laluan.
@SuppressLint("ViewConstructor")
class Simpang(private val act: Activity) : LinearLayout(act) {
    // Jalan sekitar: [lon, lat, lon, lat, ...] dan lebar dalam meter
    class Garis(val titik: DoubleArray, val lebar: Float)

    private val ikon = act.ikon(R.drawable.ic_m_terus, 46)
    private val jarak = act.teks("", 30, Color.WHITE, true)
    private val nama = act.teks("", 18, Color.WHITE, true, 2)
    private val gambar = Gambar()
    private val lorong = act.baris(graviti = Gravity.CENTER)
    var langkah: Langkah? = null
        private set

    init {
        orientation = VERTICAL
        background = bentuk(0xFF0B5B33.toInt(), 10)
        clipToOutline = true
        elevation = 8.px.toFloat()
        val a = act.baris()
        a.ruang(16, 10)
        a.addView(ikon)
        val t = act.baris(true)
        t.addView(jarak)
        t.addView(nama, lp(PENUH, MUAT, atas = 2))
        a.addView(t, lp(0, MUAT, 1f, kiri = 14))
        addView(a, lp(PENUH, MUAT))
        addView(gambar, lp(PENUH, 250))
        lorong.setBackgroundColor(0xFF10151E.toInt())
        lorong.ruang(8, 6)
        addView(lorong, lp(PENUH, MUAT))
    }

    fun buka(l: Laluan, g: Langkah, sekitar: List<Garis>) {
        langkah = g
        ikon.setImageResource(Arahan.ikon(g))
        nama.text = Arahan.jalan(g)
        lorong.removeAllViews()
        lorong.visibility = if (g.lorong.size < 2) GONE else VISIBLE
        if (g.lorong.size >= 2) for (x in g.lorong) lorong.addView(act.baris(graviti = Gravity.CENTER).apply {
            background = bentuk(if (x.ikut) 0xFF1E78F0.toInt() else 0xFF232B38.toInt(), 6)
            addView(act.ikon(Arahan.ikonArah(x.arah), 28, if (x.ikut) Color.WHITE else 0xFF7A8496.toInt()))
        }, lp(44, 40, kiri = 3, kanan = 3))
        gambar.sedia(l, g, sekitar)
    }

    fun kemas(di: Double) {
        val g = langkah ?: return
        val t = Geo.teks((g.mula - di).coerceAtLeast(0.0))
        if (jarak.text != t) jarak.text = t
        gambar.gerak(di)
    }

    fun tutup() { langkah = null }

    companion object {
        // Bahagian segmen dalam kotak |x| <= lx, atas <= y <= bawah; null kalau semuanya di luar
        fun klip(x1: Float, y1: Float, x2: Float, y2: Float, lx: Float, atas: Float, bawah: Float): FloatArray? {
            var a = 0f
            var b = 1f
            val dx = x2 - x1
            val dy = y2 - y1
            for ((p, q) in listOf(-dx to x1 + lx, dx to lx - x1, -dy to y1 - atas, dy to bawah - y1)) {
                if (p == 0f) { if (q < 0) return null } else {
                    val t = q / p
                    if (p < 0) { if (t > a) a = t } else if (t < b) b = t
                }
            }
            return if (a > b) null else floatArrayOf(x1 + dx * a, y1 + dy * a, x1 + dx * b, y1 + dy * b)
        }
    }

    private inner class Gambar : View(act) {
        private var laluan: Laluan? = null
        private var g: Langkah? = null
        private var sekitar = emptyList<Garis>()
        private var latar: Bitmap? = null
        private val m = Matrix()
        private var di = 0.0
        private var r = 80.0        // meter yang dipaparkan dari simpang
        private var regang = 1f     // susur keluar hampir selari: renggangkan ke sisi supaya jelas
        private var a0 = 0.0
        private var o0 = 0.0
        private var kos = 1.0
        private var sn = 0.0
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

        fun sedia(l: Laluan, langkah: Langkah, s: List<Garis>) {
            laluan = l
            g = langkah
            sekitar = s
            val susur = langkah.jenis == "off ramp" || langkah.jenis == "fork" || langkah.jenis == "merge" || langkah.arah.startsWith("slight")
            r = if (susur) 130.0 else if (langkah.jenis.startsWith("ro")) 75.0 else 70.0
            regang = if (susur) 1.7f else 1f
            val q = l.pada(langkah.mula)
            a0 = q[0]
            o0 = q[1]
            val b = l.pada(langkah.mula - 35)
            val c = l.pada(langkah.mula - 6)
            val h = (if (Geo.jarak(b[0], b[1], c[0], c[1]) < 2) q[2] else Geo.arah(b[0], b[1], c[0], c[1])) * PI / 180
            kos = cos(h)
            sn = sin(h)
            latar = null
            invalidate()
        }

        fun gerak(d: Double) {
            if (kotlin.math.abs(d - di) < 0.3) return
            di = d
            invalidate()
        }

        // Kedudukan dalam meter: x ke kanan, y ke hadapan (menurun pada skrin)
        private fun kiri(a: Double, o: Double, h: FloatArray) {
            val t = (o - o0) * Geo.METER * cos(a0 * PI / 180)
            val u = (a - a0) * Geo.METER
            h[0] = ((t * kos - u * sn) * regang).toFloat()
            h[1] = -(t * sn + u * kos).toFloat()
        }

        private fun laluanDari(d1: Double, d2: Double): Path {
            val (la, lo) = laluan!!.potong(d1.coerceAtLeast(0.0), d2.coerceAtMost(laluan!!.jarak))
            val h = FloatArray(2)
            val j = Path()
            for (i in la.indices) {
                kiri(la[i], lo[i], h)
                if (i == 0) j.moveTo(h[0], h[1]) else j.lineTo(h[0], h[1])
            }
            return j
        }

        private fun lukisLatar(): Bitmap {
            val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val w = width.toFloat()
            val t = height.toFloat()
            // tanah condong menjauh: segi empat dalam meter -> trapezium pada skrin
            val s = (r * 1.15).toFloat()
            val lebar = s * w / t
            m.setPolyToPoly(floatArrayOf(-lebar, -s, lebar, -s, lebar, s * 0.85f, -lebar, s * 0.85f), 0, floatArrayOf(w * 0.13f, t * 0.10f, w * 0.87f, t * 0.10f, w * 1.25f, t, -w * 0.25f, t), 0, 4)
            c.drawColor(0xFF27313C.toInt())
            c.save()
            c.concat(m)
            val k = (r / 70).toFloat()
            val h = FloatArray(2)
            val jalan = sekitar.map { x ->
                // potong pada sempadan: titik di belakang kamera merosakkan lukisan perspektif
                val j = Path()
                var x1 = 0f
                var y1 = 0f
                for (i in 0 until x.titik.size / 2) {
                    kiri(x.titik[i * 2 + 1], x.titik[i * 2], h)
                    if (i > 0) klip(x1, y1, h[0], h[1], lebar * 1.6f, -s * 1.5f, s * 1.3f)?.let { q ->
                        j.moveTo(q[0], q[1])
                        j.lineTo(q[2], q[3])
                    }
                    x1 = h[0]
                    y1 = h[1]
                }
                j to x.lebar
            }.sortedBy { it.second }
            p.shader = null
            p.style = Paint.Style.STROKE
            val la = laluanDari(g!!.mula - r * 1.35, g!!.mula + r * 2)
            for ((warna, tambah) in listOf(0xFF11161D.toInt() to 3f * k, 0xFF8C97A8.toInt() to 0f)) {
                p.color = warna
                for ((j, l) in jalan) {
                    p.strokeWidth = l * k + tambah
                    c.drawPath(j, p)
                }
                p.strokeWidth = 9f * k + tambah
                c.drawPath(la, p)
            }
            // laluan dan mata anak panah selepas simpang
            val hujung = (g!!.mula + r * if (g!!.jenis.startsWith("ro")) 1.35 else 0.62).coerceAtMost(laluan!!.jarak)
            val j = laluanDari(g!!.mula - r * 1.35, hujung)
            val e = laluan!!.pada(hujung)
            val f = laluan!!.pada(hujung - 8)
            kiri(e[0], e[1], h)
            val ex = h[0]
            val ey = h[1]
            kiri(f[0], f[1], h)
            val arah = Math.toDegrees(kotlin.math.atan2((ey - h[1]).toDouble(), (ex - h[0]).toDouble())).toFloat()
            fun panah(lebih: Float) {
                p.style = Paint.Style.FILL_AND_STROKE
                p.strokeWidth = 1.2f * k + lebih
                val q = Path()
                q.moveTo(15f * k, 0f)
                q.lineTo(-2f * k, 11f * k)
                q.lineTo(-2f * k, -11f * k)
                q.close()
                c.save()
                c.translate(ex, ey)
                c.rotate(arah)
                c.drawPath(q, p)
                c.restore()
                p.style = Paint.Style.STROKE
            }
            p.color = Color.WHITE
            p.strokeWidth = 10f * k
            c.drawPath(j, p)
            panah(3f * k)
            p.color = 0xFF1E78F0.toInt()
            p.strokeWidth = 7f * k
            c.drawPath(j, p)
            panah(0f)
            c.restore()
            // kabus di ufuk
            p.style = Paint.Style.FILL
            p.shader = LinearGradient(0f, 0f, 0f, t * 0.32f, 0xFF16222E.toInt(), 0x0016222E, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, t * 0.32f, p)
            p.shader = null
            return b
        }

        override fun onDraw(c: Canvas) {
            val l = laluan ?: return
            if (width == 0 || height == 0) return
            val b = latar ?: lukisLatar().also { latar = it }
            c.drawBitmap(b, 0f, 0f, null)
            // kereta, hanya bila sudah masuk ke dalam gambar
            if (di < g!!.mula - r * 1.1) return
            val h = FloatArray(2)
            val q = l.pada(di)
            kiri(q[0], q[1], h)
            m.mapPoints(h)
            p.style = Paint.Style.FILL
            p.color = Color.WHITE
            c.drawCircle(h[0], h[1], 13.px.toFloat(), p)
            p.color = 0xFF12B886.toInt()
            c.drawCircle(h[0], h[1], 9.px.toFloat(), p)
        }
    }
}
