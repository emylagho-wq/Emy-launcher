package com.emy.tv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Path
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

// Screensaver: jam besar, kata-kata yang bertukar (huruf gugur macam daun), dan piksel terapung.
class Rehat {
    private val kata = Kata.SENARAI.shuffled()
    private var idx = 0
    private var mulaKata = 0L
    private var pertama = true
    private var susun: StaticLayout? = null
    private var susunTanda = ""
    private val pTeks = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val pKata = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val pIsi = Paint()
    private val pDaun = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pUrat = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.08f }
    private val pBmp = Paint(Paint.FILTER_BITMAP_FLAG)
    private val k = RectF()

    private class Piksel(val x: Float, val y: Float, val laju: Float, val saiz: Float, val warna: Int, val fasa: Float)
    private class Aksara(val ch: String, val x: Float, val y: Float, val tunda: Float, val angin: Float,
                         val pusing: Float, val fasa: Float, val warna: Int)
    private class Daun(val y0: Float, val laju: Float, val tunda: Float, val saiz: Float, val pusing: Float,
                       val fasa: Float, val warna: Int)

    private val palet = intArrayOf(
        0xFFFF6B9A.toInt(), 0xFF7FB2FF.toInt(), 0xFFFFC94D.toInt(),
        0xFF6EE7B7.toInt(), 0xFFB794FF.toInt(), 0xFFFF9F6B.toInt(),
    )
    // Warna daun musim luruh + hijau
    private val warnaDaun = intArrayOf(
        0xFFE0662B.toInt(), 0xFFD9402B.toInt(), 0xFFF2A33A.toInt(),
        0xFFC9852C.toInt(), 0xFF8DB043.toInt(), 0xFFB5532A.toInt(),
    )
    private val rawak = java.util.Random(2026)
    private val piksel = List(46) {
        val r = rawak
        Piksel(r.nextFloat() * LEBAR, r.nextFloat() * TINGGI, 14f + r.nextFloat() * 34f,
            (2 + r.nextInt(4)) * 6f, palet[r.nextInt(palet.size)], r.nextFloat() * 6.28f)
    }
    private val daun = List(22) {
        val r = rawak
        Daun(r.nextFloat() * 900f - 80f, 0.85f + r.nextFloat() * 0.6f, r.nextFloat() * 0.35f,
            20f + r.nextFloat() * 22f, (r.nextFloat() - 0.5f) * 1400f, r.nextFloat() * 6.28f,
            warnaDaun[r.nextInt(warnaDaun.size)])
    }
    private var aksara: List<Aksara> = emptyList()
    private val laluanDaun = Path().apply {
        moveTo(0f, -1f)
        cubicTo(0.75f, -0.55f, 0.6f, 0.55f, 0f, 1f)
        cubicTo(-0.6f, 0.55f, -0.75f, -0.55f, 0f, -1f)
        close()
    }

    fun mula() {
        idx = (idx + 1) % kata.size
        mulaKata = SystemClock.uptimeMillis()
        pertama = true
    }

    private fun bina(q: Kata.Q) {
        pKata.typeface = Huruf.sedang()
        pKata.textSize = 50f
        val teks = q.teks
        val l = StaticLayout.Builder.obtain(teks, 0, teks.length, pKata, 1360)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(10f, 1f)
            .build()
        susun = l
        // Kedudukan setiap huruf, untuk animasi gugur
        val r = java.util.Random(teks.hashCode().toLong())
        val senarai = ArrayList<Aksara>()
        val n = teks.length.coerceAtLeast(1)
        for (baris in 0 until l.lineCount) {
            val y = l.getLineBaseline(baris).toFloat()
            for (i in l.getLineStart(baris) until l.getLineEnd(baris)) {
                val ch = teks[i]
                if (ch.isWhitespace()) continue
                val x = l.getPrimaryHorizontal(i)
                senarai.add(Aksara(ch.toString(), x, y, i.toFloat() / n * 0.42f + r.nextFloat() * 0.08f,
                    0.6f + r.nextFloat(), (r.nextFloat() - 0.5f) * 900f, r.nextFloat() * 6.28f,
                    warnaDaun[r.nextInt(warnaDaun.size)]))
            }
        }
        aksara = senarai
    }

    private fun campur(a: Int, b: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f)
        return Color.argb(
            (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * u).toInt(),
            (Color.red(a) + (Color.red(b) - Color.red(a)) * u).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * u).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * u).toInt())
    }

    private fun lukisDaun(c: Canvas, masaDaun: Float) {
        val q = masaDaun / DAUN
        if (q <= 0f || q >= 1f) return
        for (d in daun) {
            val p = ((q - d.tunda) / (1f - d.tunda)) * d.laju
            if (p <= 0f || p >= 1f) continue
            val x = -200f + p * (LEBAR + 400f)
            val y = d.y0 + p * 260f + sin(p * 9f + d.fasa) * 45f
            c.save()
            c.translate(x, y)
            c.rotate(p * d.pusing + sin(p * 7f + d.fasa) * 25f)
            c.scale(d.saiz * (0.55f + 0.45f * kotakCos(p * 6f + d.fasa)), d.saiz)
            pDaun.color = alfa(d.warna, 0.92f)
            c.drawPath(laluanDaun, pDaun)
            pUrat.color = hitam(0.25f)
            c.drawLine(0f, -0.9f, 0f, 0.9f, pUrat)
            c.restore()
        }
    }

    // Daun "berpusing" dalam 3D: lebar mengecil dan membesar
    private fun kotakCos(a: Float) = kotlin.math.abs(cos(a))

    /**
     * @param t kelegapan keseluruhan (0..1)
     * @param lagu nama lagu yang sedang dimainkan, atau null
     */
    fun lukis(c: Canvas, t: Float, wall: Bitmap?, cerah: Boolean, masa: String, tarikh: String,
              solat: String, lagu: String?) {
        val kini = SystemClock.uptimeMillis()
        val saat = (kini % 3_600_000L) / 1000f
        if (kini - mulaKata > TEMPOH) { idx = (idx + 1) % kata.size; mulaKata = kini; pertama = false }
        val dalam = (kini - mulaKata).toFloat()
        val aMasuk = (dalam / 1200f).coerceIn(0f, 1f)
        // u: kemajuan "gugur" di hujung setiap kata-kata (0 = belum, 1 = habis)
        val u = ((dalam - (TEMPOH - GUGUR)) / GUGUR).coerceIn(0f, 1f)
        // Daun terbang dari awal gugur hingga sedikit selepas kata-kata baru muncul
        val masaDaun = if (u > 0f) dalam - (TEMPOH - GUGUR) else if (!pertama) dalam + GUGUR else -1f

        val lapis = t < 0.999f
        if (lapis) c.saveLayerAlpha(0f, 0f, LEBAR, TINGGI, (255 * t).toInt())
        if (wall != null) c.drawBitmap(wall, null, k.apply { set(0f, 0f, LEBAR, TINGGI) }, pBmp)
        else c.drawColor(if (cerah) Color.WHITE else Color.BLACK)
        c.drawColor(if (cerah) putih(0.6f) else hitam(0.55f))

        // Piksel terapung (posisi dibulatkan ke grid 6px supaya nampak "pixel")
        for (p in piksel) {
            var y = (p.y - saat * p.laju) % (TINGGI + 80f)
            if (y < -40f) y += TINGGI + 80f
            val x = p.x + sin(saat * 0.4f + p.fasa) * 30f
            val gx = floor(x / 6f) * 6f
            val gy = floor(y / 6f) * 6f
            pIsi.color = alfa(p.warna, if (cerah) 0.55f else 0.45f)
            c.drawRect(gx, gy, gx + p.saiz, gy + p.saiz, pIsi)
        }

        // Anjakan perlahan supaya skrin tak "terbakar"
        val ox = sin(saat / 47f) * 40f
        val oy = cos(saat / 61f) * 26f
        val warna = if (cerah) Color.rgb(28, 28, 30) else Color.WHITE

        pTeks.textAlign = Paint.Align.CENTER
        pTeks.color = warna
        pTeks.typeface = Huruf.tebal()
        pTeks.textSize = 190f
        c.drawText(masa, LEBAR / 2 + ox, 330f + oy, pTeks)
        pTeks.typeface = Huruf.biasa()
        pTeks.textSize = 40f
        pTeks.color = alfa(warna, 0.75f)
        c.drawText(tarikh, LEBAR / 2 + ox, 400f + oy, pTeks)

        // Kata-kata
        val q = kata[idx]
        val tanda = "$idx|${Huruf.pilih}|${B.en}"
        if (tanda != susunTanda) { bina(q); susunTanda = tanda }
        val l = susun!!
        val kiri = LEBAR / 2 - 680f + ox
        val atas = 540f + oy - l.height / 2f + 20f
        if (u <= 0f) {
            pKata.color = alfa(warna, aMasuk)
            c.save()
            c.translate(kiri, atas)
            l.draw(c)
            c.restore()
        } else {
            // Huruf tercabut satu demi satu, berpusing dan gugur ditiup angin
            pKata.textAlign = Paint.Align.LEFT
            for (a in aksara) {
                val v = ((u - a.tunda) / 0.5f).coerceIn(0f, 1f)
                val x = kiri + a.x + v * v * (260f + a.angin * 520f) + sin(v * 6f + a.fasa) * 46f * v
                val y = atas + a.y + v * v * 640f - sin(v * 3.1416f) * 70f
                c.save()
                c.rotate(v * a.pusing, x, y - 18f)
                pKata.color = alfa(campur(warna, a.warna, v * 2.2f), 1f - v * v)
                c.drawText(a.ch, x, y, pKata)
                c.restore()
            }
        }
        pTeks.typeface = Huruf.biasa()
        pTeks.textSize = 32f
        pTeks.color = alfa(warna, 0.6f * aMasuk * (1f - u))
        c.drawText("— ${q.sumber}", LEBAR / 2 + ox, atas + l.height + 60f, pTeks)

        if (masaDaun >= 0f) lukisDaun(c, masaDaun)

        // Bawah: waktu solat seterusnya, lagu, petunjuk
        pTeks.typeface = Huruf.sedang()
        pTeks.textSize = 32f
        pTeks.color = alfa(warna, 0.85f)
        c.drawText(solat, LEBAR / 2, 960f, pTeks)
        pTeks.typeface = Huruf.biasa()
        pTeks.textSize = 24f
        pTeks.color = alfa(warna, 0.5f)
        c.drawText(B.t("Tekan mana-mana butang untuk kembali", "Press any button to go back"), LEBAR / 2, 1010f, pTeks)
        if (lagu != null) {
            pTeks.textAlign = Paint.Align.RIGHT
            pTeks.color = alfa(warna, 0.65f)
            val lompat = if ((kini / 500) % 2 == 0L) 0f else -4f
            val teks = TextUtils.ellipsize("♪ $lagu", pTeks, 560f, TextUtils.TruncateAt.END).toString()
            c.drawText(teks, LEBAR - 70f, 1010f + lompat, pTeks)
        }
        if (lapis) c.restore()
    }

    companion object {
        const val TEMPOH = 20_000L
        const val GUGUR = 2_800f
        const val DAUN = 4_300f
    }
}
