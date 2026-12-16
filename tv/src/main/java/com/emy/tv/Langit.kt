package com.emy.tv

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

// Langit beranimasi untuk tema Cuaca: ikut cuaca sebenar (kod WMO dari Open-Meteo) dan
// waktu (siang / senja / malam dari waktu solat). Semua dilukis sendiri, tiada gambar luar.
object Langit {
    private const val AWAN_W = 700
    private const val AWAN_H = 380
    enum class Keadaan { CERAH, BERAWAN, HUJAN, RIBUT, KABUS }
    enum class Masa { SIANG, SENJA, MALAM }

    class Palet(val atas: Int, val bawah: Int, val aksen: Int, val kaca: Int)

    fun keadaanDariKod(kod: Int?): Keadaan = when (kod) {
        null -> Keadaan.CERAH
        0, 1 -> Keadaan.CERAH
        2, 3 -> Keadaan.BERAWAN
        45, 48 -> Keadaan.KABUS
        in 95..99 -> Keadaan.RIBUT
        in 51..67, in 80..82 -> Keadaan.HUJAN
        else -> Keadaan.BERAWAN
    }

    fun nama(k: Keadaan, m: Masa): String = when (k) {
        Keadaan.CERAH -> if (m == Masa.MALAM) B.t("Cerah", "Clear") else B.t("Cerah", "Sunny")
        Keadaan.BERAWAN -> B.t("Berawan", "Cloudy")
        Keadaan.HUJAN -> B.t("Hujan", "Rain")
        Keadaan.RIBUT -> B.t("Ribut petir", "Thunderstorm")
        Keadaan.KABUS -> B.t("Berkabus", "Foggy")
    }

    fun palet(k: Keadaan, m: Masa): Palet = when {
        m == Masa.MALAM && (k == Keadaan.HUJAN || k == Keadaan.RIBUT) ->
            Palet(0xFF0B0E1E.toInt(), 0xFF1E2138.toInt(), 0xFF9FA8FF.toInt(), 0xCC1C2036.toInt())
        m == Masa.MALAM -> Palet(0xFF03061A.toInt(), 0xFF0E1A3A.toInt(), 0xFF6FE3C1.toInt(), 0xCC14223A.toInt())
        m == Masa.SENJA && k == Keadaan.CERAH -> Palet(0xFF3A2A55.toInt(), 0xFFE0874A.toInt(), 0xFFFFB067.toInt(), 0xCC5A3B35.toInt())
        m == Masa.SENJA -> Palet(0xFF4A3E5E.toInt(), 0xFFB97C66.toInt(), 0xFFFFB98A.toInt(), 0xCC5A4950.toInt())
        k == Keadaan.RIBUT -> Palet(0xFF4B4566.toInt(), 0xFF8E86A6.toInt(), 0xFFC9B8FF.toInt(), 0xCC4E4866.toInt())
        k == Keadaan.HUJAN -> Palet(0xFF5D5B78.toInt(), 0xFFA9A3BE.toInt(), 0xFFC6BFF0.toInt(), 0xCC5B5873.toInt())
        k == Keadaan.KABUS -> Palet(0xFF8D96A3.toInt(), 0xFFC9CDD2.toInt(), 0xFFE6EAF0.toInt(), 0xCC6E7681.toInt())
        k == Keadaan.BERAWAN -> Palet(0xFF6F8DAD.toInt(), 0xFFB9CBDB.toInt(), 0xFFD7ECFF.toInt(), 0xCC55697E.toInt())
        else -> Palet(0xFF3F86D6.toInt(), 0xFF9FD0F5.toInt(), 0xFFFFE08A.toInt(), 0xCC3E6E9E.toInt())
    }

    // ----- Sumber yang dilukis sekali -----
    private val r = Random(7)
    private val bintang = FloatArray(260 * 2) { i -> if (i % 2 == 0) r.nextFloat() * LEBAR else r.nextFloat() * TINGGI * 0.75f }
    private val fasaBintang = FloatArray(260) { r.nextFloat() * 6.28f }
    private class Titis(val x: Float, val y: Float, val laju: Float, val panjang: Float)
    private val titis = List(170) { Titis(r.nextFloat() * (LEBAR + 300f), r.nextFloat() * TINGGI, 900f + r.nextFloat() * 700f, 24f + r.nextFloat() * 30f) }
    private class Bara(val x: Float, val y: Float, val laju: Float, val saiz: Float, val fasa: Float)
    private val bara = List(40) { Bara(r.nextFloat() * LEBAR, r.nextFloat() * TINGGI, 12f + r.nextFloat() * 26f, 1.5f + r.nextFloat() * 2.5f, r.nextFloat() * 6.28f) }
    private class Awan(val y: Float, val skala: Float, val laju: Float, val mula: Float, val jenis: Int)
    private val awan = List(8) { Awan(80f + r.nextFloat() * 380f, 0.7f + r.nextFloat() * 0.9f, 8f + r.nextFloat() * 14f, r.nextFloat(), it % 3) }
    private var bitmapAwan: Array<Bitmap>? = null

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pTitis = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 2.2f; strokeCap = Paint.Cap.ROUND }
    private val pAwan = Paint(Paint.FILTER_BITMAP_FLAG)
    private val penapisHujan = android.graphics.PorterDuffColorFilter(0xFF8E8AA6.toInt(), android.graphics.PorterDuff.Mode.MULTIPLY)
    private val pathKilat = Path()
    private var kunciLangit = ""

    private fun awanBitmap(): Array<Bitmap> {
        bitmapAwan?.let { return it }
        val rr = Random(11)
        val hasil = Array(3) { j ->
            // Ruang tepi yang cukup supaya kabur awan tak terpotong
            val b = Bitmap.createBitmap(AWAN_W, AWAN_H, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val pp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; maskFilter = BlurMaskFilter(26f, BlurMaskFilter.Blur.NORMAL) }
            repeat(6 + j * 2) {
                val cx = 190f + rr.nextFloat() * 320f
                val cy = 205f + rr.nextFloat() * 30f - (if (abs(cx - 350f) < 110f) 25f else 0f)
                c.drawCircle(cx, cy, 40f + rr.nextFloat() * 40f, pp)
            }
            b
        }
        bitmapAwan = hasil
        return hasil
    }

    // Latar statik (langit, bintang, cahaya matahari/bulan, bukit) dilukis SEKALI ke bitmap untuk
    // setiap keadaan + waktu, kemudian hanya disalin setiap bingkai: lebih ringan dan stabil.
    private var latarBmp: Bitmap? = null
    private val rectLatar = android.graphics.RectF(0f, 0f, LEBAR, TINGGI)
    private val pLatar = Paint(Paint.FILTER_BITMAP_FLAG)

    private fun latar(k: Keadaan, m: Masa): Bitmap {
        val kunci = "$k$m"
        latarBmp?.let { if (kunci == kunciLangit) return it }
        val b = Bitmap.createBitmap((LEBAR / 2).toInt(), (TINGGI / 2).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.scale(0.5f, 0.5f)
        val pal = palet(k, m)
        p.shader = LinearGradient(0f, 0f, 0f, TINGGI, pal.atas, pal.bawah, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, LEBAR, TINGGI, p)
        p.shader = null
        val hujan = k == Keadaan.HUJAN || k == Keadaan.RIBUT
        if (m == Masa.MALAM && k != Keadaan.RIBUT) {
            for (i in 0 until bintang.size / 2) {
                p.color = alfa(Color.WHITE, if (k == Keadaan.CERAH) 0.55f else 0.2f)
                c.drawCircle(bintang[i * 2], bintang[i * 2 + 1], if (i % 9 == 0) 1.8f else 1.1f, p)
            }
        }
        when (m) {
            Masa.SIANG -> if (!hujan && k != Keadaan.KABUS) badan(c, LEBAR * 0.78f, 300f, 64f, 0xFFFFF4C8.toInt(), 0.55f)
            Masa.SENJA -> if (!hujan) badan(c, LEBAR * 0.56f, 560f, 70f, 0xFFFFE3B0.toInt(), 0.6f)
            Masa.MALAM -> if (!hujan) bulan(c, LEBAR * 0.58f, 470f)
        }
        if (m == Masa.MALAM) bukitMalam(c, pal, 0f)
        latarBmp = b
        kunciLangit = kunci
        return b
    }

    /** @param t masa dalam saat (untuk animasi) */
    fun lukis(c: Canvas, k: Keadaan, m: Masa, t: Float, anim: Boolean) {
        val tt = if (anim) t else 0f
        c.drawBitmap(latar(k, m), null, rectLatar, pLatar)
        val hujan = k == Keadaan.HUJAN || k == Keadaan.RIBUT

        // Bintang yang berkelip (di langit sahaja, di atas bukit)
        if (anim && m == Masa.MALAM && k == Keadaan.CERAH) {
            for (i in 0 until bintang.size / 2 step 4) {
                val y = bintang[i * 2 + 1]
                if (y > 470f) continue
                val a = 0.5f + 0.5f * sin(tt * 1.7f + fasaBintang[i])
                p.color = alfa(Color.WHITE, 0.8f * a)
                c.drawCircle(bintang[i * 2], y, 2f, p)
            }
        }

        // Awan bergerak
        val bilAwan = when (k) { Keadaan.CERAH -> 3; Keadaan.KABUS -> 2; else -> 8 }
        val awanB = awanBitmap()
        val warnaAwan = when {
            m == Masa.MALAM -> 0.10f
            hujan -> 0.32f
            m == Masa.SENJA -> 0.35f
            else -> 0.75f
        }
        for (i in 0 until bilAwan) {
            val a = awan[i]
            val w = AWAN_W * a.skala * 1.1f
            val x = ((a.mula * (LEBAR + w) + tt * a.laju) % (LEBAR + w)) - w
            pAwan.alpha = (255 * warnaAwan).toInt()
            pAwan.colorFilter = if (hujan) penapisHujan else null
            rectAwan.set(x, a.y - 60f, x + w, a.y - 60f + AWAN_H * a.skala * 1.1f)
            c.drawBitmap(awanB[a.jenis], null, rectAwan, pAwan)
        }

        // Kabus berlapis
        if (k == Keadaan.KABUS) for (j in 0..3) {
            val y = 380f + j * 160f + sin(tt * 0.2f + j) * 20f
            val sh = cacheShader.getOrPut("k") {
                LinearGradient(0f, -90f, 0f, 90f, intArrayOf(alfa(Color.WHITE, 0f), alfa(Color.WHITE, 0.28f), alfa(Color.WHITE, 0f)), null, Shader.TileMode.CLAMP)
            }
            c.save(); c.translate(0f, y)
            p.shader = sh
            c.drawRect(0f, -90f, LEBAR, 90f, p)
            p.shader = null
            c.restore()
        }

        // Bara terapung (senja)
        if (m == Masa.SENJA && !hujan) for (b in bara) {
            var y = (b.y - tt * b.laju) % TINGGI
            if (y < 0f) y += TINGGI
            val x = b.x + sin(tt * 0.6f + b.fasa) * 24f
            p.color = alfa(0xFFFFC07A.toInt(), 0.35f + 0.3f * sin(tt * 2f + b.fasa))
            c.drawCircle(x, y, b.saiz, p)
        }

        // Hujan
        if (hujan) {
            pTitis.color = alfa(if (m == Masa.MALAM) 0xFFB8C0FF.toInt() else Color.WHITE, 0.45f)
            for (d in titis) {
                var y = (d.y + tt * d.laju) % (TINGGI + 60f)
                if (y < -60f) y += TINGGI + 60f
                val x = (d.x - y * 0.18f) % (LEBAR + 300f)
                c.drawLine(x, y - d.panjang, x - d.panjang * 0.18f, y, pTitis)
            }
        }

        // Kilat (ribut): sekali-sekala skrin berkelip dan petir menyambar
        if (k == Keadaan.RIBUT && anim) {
            val kitar = tt % 7.3f
            if (kitar < 0.35f) {
                val kuat = if (kitar < 0.08f || (kitar > 0.16f && kitar < 0.22f)) 0.55f else 0.15f
                c.drawColor(alfa(Color.WHITE, kuat * 0.5f))
                val seed = (tt / 7.3f).toInt()
                val rr = Random(seed)
                var x = 300f + rr.nextFloat() * 1300f
                var y = 0f
                pathKilat.reset()
                pathKilat.moveTo(x, y)
                while (y < 620f) {
                    x += rr.nextFloat() * 80f - 40f
                    y += 40f + rr.nextFloat() * 40f
                    pathKilat.lineTo(x, y)
                }
                p.style = Paint.Style.STROKE
                p.strokeWidth = 4f
                p.color = alfa(Color.WHITE, 0.9f)
                c.drawPath(pathKilat, p)
                p.style = Paint.Style.FILL
            }
        }
    }

    // Shader dan laluan yang tetap disimpan supaya tiada peruntukan memori setiap bingkai
    private val cacheShader = HashMap<String, Shader>()
    private val rectAwan = android.graphics.RectF()
    private var laluanBulan: Path? = null
    private var laluanBukit: Array<Path>? = null
    private val laluanAurora = Path()

    private fun badan(c: Canvas, x: Float, y: Float, r: Float, warna: Int, cahaya: Float) {
        p.shader = cacheShader.getOrPut("b$x$y$r$warna") {
            RadialGradient(x, y, r * 5f, intArrayOf(alfa(warna, cahaya), alfa(warna, 0f)), null, Shader.TileMode.CLAMP)
        }
        c.drawCircle(x, y, r * 5f, p)
        p.shader = null
        p.color = warna
        c.drawCircle(x, y, r, p)
    }

    private fun bulan(c: Canvas, x: Float, y: Float) {
        p.shader = cacheShader.getOrPut("m$x$y") {
            RadialGradient(x, y, 220f, intArrayOf(alfa(0xFFE8EEFF.toInt(), 0.22f), alfa(0xFFE8EEFF.toInt(), 0f)), null, Shader.TileMode.CLAMP)
        }
        c.drawCircle(x, y, 220f, p)
        p.shader = null
        val path = laluanBulan ?: Path().apply {
            addCircle(x, y, 42f, Path.Direction.CW)
            op(Path().apply { addCircle(x + 22f, y - 14f, 38f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
        }.also { laluanBulan = it }
        p.color = 0xFFF2F4FF.toInt()
        c.drawPath(path, p)
    }

    private fun bukitMalam(c: Canvas, pal: Palet, t: Float) {
        // Cahaya aurora di belakang bukit
        val gerak = sin(t * 0.15f) * 60f
        p.shader = cacheShader.getOrPut("a${pal.aksen}") {
            LinearGradient(0f, 360f, 0f, 640f, intArrayOf(alfa(pal.aksen, 0f), alfa(pal.aksen, 0.22f), alfa(pal.aksen, 0f)), null, Shader.TileMode.CLAMP)
        }
        val aur = laluanAurora
        aur.reset()
        aur.moveTo(0f, 600f)
        var x = 0f
        while (x <= LEBAR + 20f) { aur.lineTo(x, 470f + sin(x * 0.004f + t * 0.2f) * 60f + gerak * 0.3f); x += 20f }
        aur.lineTo(LEBAR, 680f); aur.lineTo(0f, 680f); aur.close()
        c.drawPath(aur, p)
        p.shader = null
        val bukit = laluanBukit ?: Array(2) { j ->
            Path().apply {
                moveTo(0f, TINGGI)
                var bx = 0f
                while (bx <= LEBAR + 20f) {
                    lineTo(bx, 560f + j * 90f + sin(bx * (0.0026f + j * 0.001f) + j) * 50f)
                    bx += 20f
                }
                lineTo(LEBAR, TINGGI); close()
            }
        }.also { laluanBukit = it }
        p.color = 0xFF0E2430.toInt(); c.drawPath(bukit[0], p)
        p.color = 0xFF0A1A24.toInt(); c.drawPath(bukit[1], p)
    }
}
