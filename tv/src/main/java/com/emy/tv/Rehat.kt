package com.emy.tv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.Shader
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.cos
import kotlin.math.sin

// Screensaver minimalis: gambar tenang, jam di kiri, kata-kata yang bertukar (huruf gugur macam daun).
class Rehat(val galeri: Galeri) {
    private val kata = Kata.SENARAI.shuffled()
    private var idx = 0
    private var mulaKata = 0L
    private var pertama = true
    private var mulaRehat = 0L
    private var susun: StaticLayout? = null
    private var susunTanda = ""
    private val pTeks = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val pKata = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val pIsi = Paint()
    private val pRedup = Paint()
    private val pDaun = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pUrat = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.08f }
    private val pBmp = Paint(Paint.FILTER_BITMAP_FLAG)
    private val k = RectF()

    private class Aksara(val ch: String, val x: Float, val y: Float, val tunda: Float, val angin: Float,
                         val pusing: Float, val fasa: Float, val warna: Int)
    private class Daun(val y0: Float, val laju: Float, val tunda: Float, val saiz: Float, val pusing: Float,
                       val fasa: Float, val warna: Int)

    // Warna daun musim luruh + hijau
    private val warnaDaun = intArrayOf(
        0xFFE0662B.toInt(), 0xFFD9402B.toInt(), 0xFFF2A33A.toInt(),
        0xFFC9852C.toInt(), 0xFF8DB043.toInt(), 0xFFB5532A.toInt(),
    )
    private val rawak = java.util.Random(2026)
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

    fun mula(gambarSaya: Boolean) {
        galeri.mula(gambarSaya)
        idx = (idx + 1) % kata.size
        mulaKata = SystemClock.uptimeMillis()
        mulaRehat = mulaKata
        pertama = true
    }

    private fun bina(q: Kata.Q) {
        pKata.typeface = Huruf.sedang()
        pKata.textSize = 40f
        val teks = q.teks
        val l = StaticLayout.Builder.obtain(teks, 0, teks.length, pKata, LEBAR_KATA)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(8f, 1f)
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
    fun lukis(c: Canvas, t: Float, wall: Bitmap?, masa: String, tarikh: String, solat: String, lagu: String?) {
        val kini = SystemClock.uptimeMillis()
        val saat = (kini % 3_600_000L) / 1000f
        if (kini - mulaKata > TEMPOH) { idx = (idx + 1) % kata.size; mulaKata = kini; pertama = false }
        val dalam = (kini - mulaKata).toFloat()
        val aMasuk = (dalam / 1200f).coerceIn(0f, 1f)
        // u: kemajuan "gugur" di hujung setiap kata-kata (0 = belum, 1 = habis)
        val u = ((dalam - (TEMPOH - GUGUR)) / GUGUR).coerceIn(0f, 1f)
        val masaDaun = if (u > 0f) dalam - (TEMPOH - GUGUR) else if (!pertama) dalam + GUGUR else -1f

        val lapis = t < 0.999f
        if (lapis) c.saveLayerAlpha(0f, 0f, LEBAR, TINGGI, (255 * t).toInt())

        // Gambar latar (tayangan perlahan); sementara dimuat, guna wallpaper
        if (!galeri.lukis(c, kini)) {
            if (wall != null) c.drawBitmap(wall, null, k.apply { set(0f, 0f, LEBAR, TINGGI) }, pBmp)
            else c.drawColor(Color.rgb(30, 34, 44))
        }
        // Redup di sebelah kiri dan bawah supaya tulisan putih jelas
        pRedup.shader = LinearGradient(0f, 0f, 1250f, 0f, intArrayOf(hitam(0.55f), hitam(0.3f), hitam(0f)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, LEBAR, TINGGI, pRedup)
        pRedup.shader = LinearGradient(0f, TINGGI - 260f, 0f, TINGGI, intArrayOf(hitam(0f), hitam(0.45f)), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, TINGGI - 260f, LEBAR, TINGGI, pRedup)
        pRedup.shader = null

        // Anjakan sangat kecil supaya skrin tak "terbakar"
        val ox = sin(saat / 47f) * 16f
        val oy = cos(saat / 61f) * 12f
        val kiri = KIRI + ox
        val putih = Color.WHITE

        pTeks.textAlign = Paint.Align.LEFT
        pTeks.setShadowLayer(18f, 0f, 2f, hitam(0.35f))
        pTeks.color = putih
        pTeks.typeface = Huruf.nipis()
        pTeks.textSize = 170f
        c.drawText(masa, kiri - 8f, 420f + oy, pTeks)
        pTeks.typeface = Huruf.biasa()
        pTeks.textSize = 34f
        pTeks.color = alfa(putih, 0.85f)
        c.drawText(tarikh, kiri, 478f + oy, pTeks)
        // Garis halus pemisah
        pIsi.color = alfa(putih, 0.6f)
        c.drawRect(kiri, 520f + oy, kiri + 64f, 522f + oy, pIsi)

        // Kata-kata
        val q = kata[idx]
        val tanda = "$idx|${Huruf.pilih}|${B.en}"
        if (tanda != susunTanda) { bina(q); susunTanda = tanda }
        val l = susun!!
        val atas = 562f + oy
        pKata.setShadowLayer(14f, 0f, 2f, hitam(0.35f))
        if (u <= 0f) {
            pKata.color = alfa(putih, 0.95f * aMasuk)
            c.save()
            c.translate(kiri, atas)
            l.draw(c)
            c.restore()
        } else {
            // Huruf tercabut satu demi satu, berpusing dan gugur ditiup angin
            for (a in aksara) {
                val v = ((u - a.tunda) / 0.5f).coerceIn(0f, 1f)
                val x = kiri + a.x + v * v * (260f + a.angin * 520f) + sin(v * 6f + a.fasa) * 46f * v
                val y = atas + a.y + v * v * 560f - sin(v * 3.1416f) * 70f
                c.save()
                c.rotate(v * a.pusing, x, y - 14f)
                pKata.color = alfa(campur(putih, a.warna, v * 2.2f), 1f - v * v)
                c.drawText(a.ch, x, y, pKata)
                c.restore()
            }
        }
        pTeks.typeface = Huruf.biasa()
        pTeks.textSize = 26f
        pTeks.color = alfa(putih, 0.7f * aMasuk * (1f - u))
        c.drawText("— ${q.sumber}", kiri, atas + l.height + 46f, pTeks)

        if (masaDaun >= 0f) lukisDaun(c, masaDaun)

        // Bawah kiri: waktu solat seterusnya. Bawah kanan: lagu.
        pTeks.typeface = Huruf.sedang()
        pTeks.textSize = 26f
        pTeks.color = alfa(putih, 0.85f)
        c.drawText(solat, kiri, TINGGI - 70f, pTeks)
        if (lagu != null) {
            pTeks.textAlign = Paint.Align.RIGHT
            pTeks.typeface = Huruf.biasa()
            pTeks.textSize = 24f
            pTeks.color = alfa(putih, 0.75f)
            val teks = TextUtils.ellipsize("♪ $lagu", pTeks, 620f, TextUtils.TruncateAt.END).toString()
            c.drawText(teks, LEBAR - KIRI, TINGGI - 70f, pTeks)
        }
        // Petunjuk hanya beberapa saat di awal
        val aPetunjuk = (1f - (kini - mulaRehat - 5000f) / 1500f).coerceIn(0f, 1f)
        if (aPetunjuk > 0f) {
            pTeks.textAlign = Paint.Align.CENTER
            pTeks.typeface = Huruf.biasa()
            pTeks.textSize = 22f
            pTeks.color = alfa(putih, 0.6f * aPetunjuk)
            c.drawText(B.t("Tekan mana-mana butang untuk kembali", "Press any button to go back"), LEBAR / 2, TINGGI - 28f, pTeks)
        }
        pTeks.setShadowLayer(0f, 0f, 0f, 0)
        pTeks.textAlign = Paint.Align.LEFT
        if (lapis) c.restore()
    }

    companion object {
        const val TEMPOH = 20_000L
        const val KIRI = 120f
        const val LEBAR_KATA = 860
        const val GUGUR = 2_800f
        const val DAUN = 4_300f
    }
}
