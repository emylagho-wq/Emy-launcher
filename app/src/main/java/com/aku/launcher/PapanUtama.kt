package com.aku.launcher

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.max

// Lapisan utama di atas kereta 3D: bar status, label kereta, kad media, kad navigasi dan dok.
class PapanUtama(act: Activity) : View(act) {

    enum class Tekan {
        KUNCI, PROFIL, REKOD, WIFI, SOLAT, MEDIA, LEPAS, MAIN, DEPAN, LARAS, CARI, NAVIGASI, RUMAH, KERJA,
        KERETA, LAJU, SLOT0, SLOT1, SLOT2, SLOT3, SLOT4, SEMUA, TERAKHIR, VOL_TURUN, SENYAP, VOL_NAIK
    }

    // ===== Diisi oleh MainActivity =====
    var bila: (Tekan, Boolean) -> Unit = { _, _ -> }
    var seret: (Float) -> Unit = {}
    var bateri = -1
    var mengecas = false
    var wifi = false
    var profil = "Easy Entry"
    var jam = ""
    var suhu: Int? = null
    var solatTajuk = ""
    var solatInfo = ""
    var zon = ""
    var rpm = -1
    var laju = 0
    var lagu = ""
    var artis = ""
    var gambar: Bitmap? = null
    var main = false
    var senyap = false
    var slot = arrayOfNulls<Drawable>(5)
    var terakhir = Ikon.TEATER
    var panelBuka = false
    var laciBuka = false
    // 0 = skrin penuh, 1 = panel kanan terbuka
    var belah = 0f
        set(v) { field = v; invalidate() }

    private val p = Pena()
    private val titik = FloatArray(6)
    private var adaTitik = false
    private val catGambar = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val kotak = LinkedHashMap<Tekan, RectF>()
    private val tolak = ViewConfiguration.get(act).scaledTouchSlop

    private var sasaran: Tekan? = null
    private var mulaX = 0f
    private var mulaY = 0f
    private var akhirX = 0f
    private var bergerak = false
    private var dahPanjang = false
    private val tahan = Runnable {
        val s = sasaran ?: return@Runnable
        dahPanjang = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        bila(s, true)
    }

    companion object {
        const val PANEL = 0.405f
        const val DOK = 78f
        const val BAR = 44f
        val IKON_SLOT = arrayOf(Ikon.TELEFON, Ikon.NAVI, Ikon.KAMERA, Ikon.BLUETOOTH, Ikon.MUZIK)
    }

    fun setTitik(t: FloatArray) {
        t.copyInto(titik)
        adaTitik = true
        invalidate()
    }

    // ===== Sentuhan =====

    private fun cari(x: Float, y: Float): Tekan? = kotak.entries.firstOrNull { it.value.contains(x, y) }?.key

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sasaran = cari(e.x, e.y)
                mulaX = e.x
                mulaY = e.y
                akhirX = e.x
                bergerak = false
                dahPanjang = false
                if (sasaran != null) postDelayed(tahan, ViewConfiguration.getLongPressTimeout().toLong())
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (!bergerak && (abs(e.x - mulaX) > tolak || abs(e.y - mulaY) > tolak)) {
                    bergerak = true
                    akhirX = e.x
                    removeCallbacks(tahan)
                    if (sasaran != null) {
                        sasaran = null
                        dahPanjang = true
                        invalidate()
                    }
                }
                if (bergerak && !dahPanjang) {
                    seret(e.x - akhirX)
                    akhirX = e.x
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(tahan)
                val s = sasaran
                sasaran = null
                invalidate()
                if (s != null && !dahPanjang && !bergerak) bila(s, false)
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(tahan)
                sasaran = null
                invalidate()
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tahan)
        super.onDetachedFromWindow()
    }

    private fun kena(t: Tekan, l: Float, a: Float, r: Float, b: Float) {
        kotak.getOrPut(t) { RectF() }.set(l, a, r, b)
    }

    // ===== Lukis =====

    override fun onDraw(c: Canvas) {
        if (width < 8 || height < 8) return
        kotak.clear()
        val u = Tema.unit(width, height)
        val w = width.toFloat()
        val h = height.toFloat()
        dok(c, u, w, h)
        bar(c, u, w)
        info(c, u)
        label(c, u)
        kad(c, u, w, h)
    }

    private fun bar(c: Canvas, u: Float, w: Float) {
        val y = BAR / 2f * u
        val t = belah
        fun campur(a: Float, b: Float) = a + (b - a) * t
        val s = 15.5f * u
        val pd = Tema.pudar

        // bateri: hujung kiri bila penuh, ke tengah bila panel terbuka
        var x = campur(26f * u, w * 0.36f)
        if (bateri >= 0) {
            val bw = 30f * u
            val bh = 12f * u
            val wb = if (bateri > 20) Tema.HIJAU else Tema.MERAH
            p.bulat(c, x, y - bh / 2, x + bw, y + bh / 2, 3f * u, Tema.garis)
            p.bulat(c, x, y - bh / 2, x + max(4f * u, bw * bateri / 100f), y + bh / 2, 3f * u, wb)
            p.tulis(c, "$bateri %", x + bw + 7f * u, y, s, pd)
        }

        x = campur(w * 0.40f, w * 0.36f + 96f * u)
        p.ikon(c, Ikon.KUNCI, x, y, 19f * u, Tema.teks)
        kena(Tekan.KUNCI, x - 20f * u, 0f, x + 20f * u, BAR * u)
        x += 38f * u
        p.ikon(c, Ikon.ORANG, x, y, 18f * u, pd)
        val lp = p.lebar(profil, s)
        p.tulis(c, profil, x + 16f * u, y, s, pd)
        kena(Tekan.PROFIL, x - 16f * u, 0f, x + 22f * u + lp, BAR * u)
        x += 48f * u + lp
        c.drawCircle(x, y, 8f * u, p.gar(Tema.MERAH, 1.6f * u))
        c.drawCircle(x, y, 4.6f * u, p.isi(Tema.MERAH))
        kena(Tekan.REKOD, x - 18f * u, 0f, x + 18f * u, BAR * u)
        x += 42f * u
        p.ikon(c, Ikon.WIFI, x, y, 19f * u, if (wifi) Tema.teks else Tema.pudar and 0x66FFFFFF)
        kena(Tekan.WIFI, x - 18f * u, 0f, x + 18f * u, BAR * u)
        x += 42f * u
        p.ikon(c, Ikon.JAM, x, y, 19f * u, pd)

        val sh = suhu
        val kanan = w - 26f * u - (if (sh != null) p.lebar("$sh°C", s) + 24f * u else 0f) - p.lebar(jam, s)
        val jx = campur(kanan, x + 18f * u)
        p.tulis(c, jam, jx, y, s, pd)
        if (sh != null) p.tulis(c, "$sh°C", jx + p.lebar(jam, s) + 24f * u, y, s, pd)
    }

    // Sudut kiri atas: waktu solat seterusnya (tempat maklumat cas dalam video)
    private fun info(c: Canvas, u: Float) {
        val x = 26f * u
        val had = width * PANEL - 60f * u
        p.ikon(c, if (mengecas) Ikon.KILAT else Ikon.SOLAT, x + 8f * u, 66f * u, 20f * u, Tema.HIJAU)
        p.tulis(c, solatTajuk, x, 93f * u, 18f * u, Tema.teks, Tema.sedang, had = had)
        p.tulis(c, solatInfo, x, 117f * u, 14.5f * u, Tema.pudar, had = had)
        var y = 138f * u
        if (zon.isNotEmpty()) {
            p.tulis(c, zon, x, y, 14.5f * u, Tema.pudar)
            y += 21f * u
        }
        if (rpm >= 0) p.tulis(c, "$rpm rpm", x, y, 14.5f * u, Tema.pudar)
        kena(Tekan.SOLAT, 0f, BAR * u, 200f * u, y + 14f * u)
    }

    private fun label(c: Canvas, u: Float) {
        if (!adaTitik) return
        val g = Tema.pudar and 0x66FFFFFF
        fun dua(i: Int, atas: String, bawah: String, naik: Float) {
            val x = titik[i * 2]
            val y = titik[i * 2 + 1]
            c.drawLine(x, y - 6f * u, x, y - naik * u, p.gar(g, 1f * u))
            p.tulis(c, atas, x + 6f * u, y - (naik - 7f) * u, 14.5f * u, Tema.pudar)
            p.tulis(c, bawah, x + 6f * u, y - (naik - 25f) * u, 14.5f * u, Tema.teks)
        }
        dua(0, "Open", "Frunk", 100f)
        dua(2, "Open", "Trunk", 92f)
        val x = titik[2]
        val y = titik[3]
        c.drawLine(x, y - 6f * u, x, y - 48f * u, p.gar(g, 1f * u))
        p.ikon(c, Ikon.KUNCI, x, y - 64f * u, 22f * u, Tema.teks)
    }

    private fun kad(c: Canvas, u: Float, w: Float, h: Float) {
        val t = belah
        fun campur(a: Float, b: Float) = a + (b - a) * t
        val bawah = h - (DOK + 14f) * u
        val atas = bawah - 118f * u
        val tengah = w / 2f - 10f * u
        val l = campur(tengah - 330f * u, 20f * u)
        val r = campur(tengah + 120f * u, w * PANEL - 14f * u)
        val j = 6f * u

        p.bulat(c, l, atas + 1.5f * u, r, bawah + 1.5f * u, j, Tema.garis)
        p.bulat(c, l, atas, r, bawah, j, Tema.kad)
        val sg = 56f * u
        val g = gambar
        if (g != null && !g.isRecycled) {
            val s = minOf(g.width, g.height)
            val rl = (g.width - s) / 2
            val ra = (g.height - s) / 2
            c.drawBitmap(g, Rect(rl, ra, rl + s, ra + s), RectF(l, atas, l + sg, atas + sg), catGambar)
        } else {
            c.drawRect(l, atas, l + sg, atas + sg, p.isi(0xFFF2D21B.toInt()))
            p.ikon(c, Ikon.MUZIK, l + sg / 2, atas + sg / 2, 30f * u, 0xFF17181A.toInt())
        }
        val tx = l + sg + 16f * u
        val had = r - tx - 12f * u
        if (artis.isEmpty()) {
            p.ikon(c, Ikon.BLUETOOTH, tx + 4f * u, atas + 28f * u, 15f * u, Tema.pudar)
            p.tulis(c, lagu, tx + 18f * u, atas + 28f * u, 16f * u, Tema.pudar, had = had - 18f * u)
        } else {
            p.tulis(c, lagu, tx, atas + 19f * u, 16f * u, Tema.teks, Tema.sedang, had = had)
            p.tulis(c, artis, tx, atas + 40f * u, 14f * u, Tema.pudar, had = had)
        }
        kena(Tekan.MEDIA, l, atas, r, atas + sg)
        val bt = arrayOf(
            Tekan.LEPAS to Ikon.LEPAS, Tekan.MAIN to (if (main) Ikon.JEDA else Ikon.MAIN), Tekan.DEPAN to Ikon.DEPAN,
            Tekan.LARAS to Ikon.LARAS, Tekan.CARI to Ikon.CARI
        )
        val lb = (r - l) / 5f
        val by = atas + 88f * u
        for (i in bt.indices) {
            val x = l + lb * (i + 0.5f)
            if (sasaran == bt[i].first) c.drawCircle(x, by, 23f * u, p.isi(Tema.garis))
            p.ikon(c, bt[i].second, x, by, 23f * u, if (i < 3) Tema.teks else Tema.pudar)
            kena(bt[i].first, l + lb * i, atas + sg, l + lb * (i + 1), bawah)
        }

        // kad navigasi: tenggelam di bawah panel bila terbuka
        val alfa = max(0f, 1f - t * 2.5f)
        if (alfa <= 0f) return
        val nl = tengah + 134f * u
        val nr = tengah + 400f * u
        c.saveLayerAlpha(nl - 4f * u, atas - 4f * u, nr + 4f * u, bawah + 4f * u, (alfa * 255).toInt())
        p.bulat(c, nl, atas + 1.5f * u, nr, bawah + 1.5f * u, j, Tema.garis)
        p.bulat(c, nl, atas, nr, bawah, j, Tema.kad)
        p.ikon(c, Ikon.CARI, nl + 28f * u, atas + 30f * u, 20f * u, Tema.pudar)
        p.tulis(c, "Navigate", nl + 48f * u, atas + 30f * u, 16.5f * u, Tema.pudar)
        p.ikon(c, Ikon.RUMAH, nl + 28f * u, by, 18f * u, Tema.pudar)
        p.tulis(c, "Home", nl + 46f * u, by, 16f * u, Tema.pudar)
        val m = (nl + nr) / 2f
        p.ikon(c, Ikon.BEG, m + 28f * u, by, 18f * u, Tema.pudar)
        p.tulis(c, "Work", m + 46f * u, by, 16f * u, Tema.pudar)
        c.restore()
        if (t == 0f) {
            kena(Tekan.NAVIGASI, nl, atas, nr, atas + 58f * u)
            kena(Tekan.RUMAH, nl, atas + 58f * u, m, bawah)
            kena(Tekan.KERJA, m, atas + 58f * u, nr, bawah)
        }
    }

    private fun dok(c: Canvas, u: Float, w: Float, h: Float) {
        val a = h - DOK * u
        val y = h - DOK * u / 2f
        val kl = 0xFFB9BBC0.toInt()
        val malap = 0xFF55575C.toInt()
        c.drawRect(0f, a, w, h, p.isi(Color.BLACK))

        fun kilat(t: Tekan, x: Float) {
            if (sasaran == t) c.drawCircle(x, y, 27f * u, p.isi(0x26FFFFFF))
        }
        val kx = 0.045f * w
        kilat(Tekan.KERETA, kx)
        p.ikon(c, Ikon.KERETA, kx, y, 34f * u, kl)
        kena(Tekan.KERETA, 0f, a, 0.09f * w, h)

        // nombor besar: laju semasa
        val lx = 0.165f * w
        p.ikon(c, Ikon.KIRI, lx - 46f * u, y, 12f * u, malap)
        p.ikon(c, Ikon.KANAN, lx + 46f * u, y, 12f * u, malap)
        p.tulis(c, laju.toString(), lx, y - 6f * u, 33f * u, kl, Tema.biasa, 1)
        p.tulis(c, "km/h", lx, y + 20f * u, 11f * u, 0xFF85878C.toInt(), Tema.biasa, 1)
        kena(Tekan.LAJU, lx - 60f * u, a, lx + 60f * u, h)

        // slot app
        val lb = 60f * u
        var x = w * 0.5f - lb * 2.6f
        val s = 36f * u
        for (i in 0..4) {
            val t = Tekan.values()[Tekan.SLOT0.ordinal + i]
            kilat(t, x)
            val d = slot[i]
            if (d != null) {
                d.setBounds((x - s / 2).toInt(), (y - s / 2).toInt(), (x + s / 2).toInt(), (y + s / 2).toInt())
                d.draw(c)
            } else if (i == 0) p.ikon(c, Ikon.TELEFON, x, y, 30f * u, 0xFF2ECC40.toInt())
            else if (i == 2) p.ikon(c, Ikon.KAMERA, x, y, 36f * u, kl)
            else {
                val wt = when (i) { 1 -> 0xFF2F6BFF.toInt(); 3 -> 0xFF0A7CFF.toInt(); else -> Tema.HIJAU }
                if (i == 4) c.drawCircle(x, y, 16f * u, p.isi(wt)) else p.bulat(c, x - 15f * u, y - 15f * u, x + 15f * u, y + 15f * u, 5f * u, wt)
                p.ikon(c, IKON_SLOT[i], x, y, 21f * u, if (i == 4) Color.BLACK else Color.WHITE)
            }
            kena(t, x - lb / 2, a, x + lb / 2, h)
            x += lb
        }
        kilat(Tekan.SEMUA, x)
        p.bulat(c, x - 14f * u, y - 14f * u, x + 14f * u, y + 14f * u, 5f * u, 0xFF232428.toInt())
        p.ikon(c, Ikon.TITIK, x, y, 26f * u, Color.WHITE)
        if (laciBuka) p.bulat(c, x - 17f * u, h - 9f * u, x + 17f * u, h - 6f * u, 1.5f * u, kl)
        kena(Tekan.SEMUA, x - lb / 2, a, x + lb / 2, h)
        x += lb
        kilat(Tekan.TERAKHIR, x)
        p.ikon(c, terakhir, x, y, 30f * u, 0xFFE4E5E7.toInt())
        if (panelBuka && !laciBuka) p.bulat(c, x - 17f * u, h - 9f * u, x + 17f * u, h - 6f * u, 1.5f * u, kl)
        kena(Tekan.TERAKHIR, x - lb / 2, a, x + lb / 2, h)

        val vx = 0.885f * w
        val vl = 50f * u
        kilat(Tekan.VOL_TURUN, vx - vl)
        kilat(Tekan.VOL_NAIK, vx + vl)
        kilat(Tekan.SENYAP, vx)
        p.ikon(c, Ikon.KIRI, vx - vl, y, 16f * u, 0xFF85878C.toInt())
        p.ikon(c, if (senyap) Ikon.SENYAP else Ikon.SUARA, vx, y, 30f * u, kl)
        p.ikon(c, Ikon.KANAN, vx + vl, y, 16f * u, 0xFF85878C.toInt())
        kena(Tekan.VOL_TURUN, vx - vl * 1.7f, a, vx - vl / 2, h)
        kena(Tekan.SENYAP, vx - vl / 2, a, vx + vl / 2, h)
        kena(Tekan.VOL_NAIK, vx + vl / 2, a, vx + vl * 1.7f, h)
    }
}
