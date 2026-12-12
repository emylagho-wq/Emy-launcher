package com.emy.tv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

// Font: Pixelify Sans (SIL Open Font License, lihat assets/fonts/OFL.txt) atau font sistem.
object Huruf {
    var pixel = true
    private var px: Array<Typeface>? = null

    fun muat(ctx: Context) {
        if (px != null) return
        px = runCatching {
            arrayOf(400, 500, 700).map { Typeface.createFromAsset(ctx.assets, "fonts/pixelify-$it.ttf") }.toTypedArray()
        }.getOrNull()
    }

    private fun ambil(i: Int, ganti: String): Typeface =
        px?.takeIf { pixel }?.get(i) ?: Typeface.create(ganti, Typeface.NORMAL)

    fun nipis() = ambil(0, "sans-serif-light")
    fun biasa() = ambil(0, "sans-serif")
    fun sedang() = ambil(1, "sans-serif-medium")
    fun tebal() = ambil(2, "sans-serif-medium")
}

// Screensaver: jam besar, kata-kata yang bertukar, dan piksel berwarna yang terapung.
class Rehat {
    private val kata = Kata.SENARAI.shuffled()
    private var idx = 0
    private var mulaKata = 0L
    private var susun: StaticLayout? = null
    private var susunIdx = -1
    private var susunPixel = true
    private val pTeks = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val pKata = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val pIsi = Paint()
    private val pBmp = Paint(Paint.FILTER_BITMAP_FLAG)
    private val k = RectF()

    private class Piksel(val x: Float, val y: Float, val laju: Float, val saiz: Float, val warna: Int, val fasa: Float)

    private val palet = intArrayOf(
        0xFFFF6B9A.toInt(), 0xFF7FB2FF.toInt(), 0xFFFFC94D.toInt(),
        0xFF6EE7B7.toInt(), 0xFFB794FF.toInt(), 0xFFFF9F6B.toInt(),
    )
    private val rawak = java.util.Random(2026)
    private val piksel = List(46) {
        val r = rawak
        Piksel(r.nextFloat() * LEBAR, r.nextFloat() * TINGGI, 14f + r.nextFloat() * 34f,
            (2 + r.nextInt(4)) * 6f, palet[r.nextInt(palet.size)], r.nextFloat() * 6.28f)
    }

    fun mula() {
        idx = (idx + 1) % kata.size
        mulaKata = SystemClock.uptimeMillis()
    }

    /**
     * @param t kelegapan keseluruhan (0..1)
     */
    fun lukis(c: Canvas, t: Float, wall: Bitmap?, cerah: Boolean, masa: String, tarikh: String,
              solat: String, muzik: Boolean) {
        val kini = SystemClock.uptimeMillis()
        val saat = (kini % 3_600_000L) / 1000f
        if (kini - mulaKata > TEMPOH) { idx = (idx + 1) % kata.size; mulaKata = kini }
        val dalam = (kini - mulaKata).toFloat()
        val aKata = minOf(1f, dalam / 1200f, (TEMPOH - dalam) / 1200f).coerceIn(0f, 1f)

        // Lapisan lutsinar hanya semasa pudar masuk/keluar; bila penuh lukis terus (lebih ringan)
        val lapis = t < 0.999f
        if (lapis) c.saveLayerAlpha(0f, 0f, LEBAR, TINGGI, (255 * t).toInt())
        // Latar: wallpaper + lapisan lembut supaya teks jelas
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
        if (susunIdx != idx || susunPixel != Huruf.pixel) {
            pKata.typeface = Huruf.sedang()
            pKata.textSize = 50f
            susun = StaticLayout.Builder.obtain(q.teks, 0, q.teks.length, pKata, 1360)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(10f, 1f)
                .build()
            susunIdx = idx
            susunPixel = Huruf.pixel
        }
        val l = susun!!
        val atas = 540f + oy - l.height / 2f + 20f
        pKata.color = alfa(warna, aKata)
        c.save()
        c.translate(LEBAR / 2 - 680f + ox, atas)
        l.draw(c)
        c.restore()
        pTeks.typeface = Huruf.biasa()
        pTeks.textSize = 32f
        pTeks.color = alfa(warna, 0.6f * aKata)
        c.drawText("— ${q.sumber}", LEBAR / 2 + ox, atas + l.height + 60f, pTeks)

        // Bawah: waktu solat seterusnya, muzik, petunjuk
        pTeks.typeface = Huruf.sedang()
        pTeks.textSize = 32f
        pTeks.color = alfa(warna, 0.85f)
        c.drawText(solat, LEBAR / 2, 960f, pTeks)
        pTeks.typeface = Huruf.biasa()
        pTeks.textSize = 24f
        pTeks.color = alfa(warna, 0.5f)
        c.drawText("Tekan mana-mana butang untuk kembali", LEBAR / 2, 1010f, pTeks)
        if (muzik) {
            pTeks.textAlign = Paint.Align.RIGHT
            pTeks.color = alfa(warna, 0.6f)
            val lompat = if ((kini / 500) % 2 == 0L) 0f else -4f
            c.drawText("♪ Muzik Emy", LEBAR - 70f, 1010f + lompat, pTeks)
        }
        if (lapis) c.restore()
    }

    companion object {
        const val TEMPOH = 20_000L
    }
}
