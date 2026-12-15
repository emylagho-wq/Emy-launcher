package com.emy.tv

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

// Semua lukisan dibuat dalam koordinat reka bentuk 1920 x 1080, kemudian diskala ikut skrin TV.
const val LEBAR = 1920f
const val TINGGI = 1080f

fun putih(a: Float): Int = Color.argb((255 * a.coerceIn(0f, 1f)).toInt(), 255, 255, 255)
fun hitam(a: Float): Int = Color.argb((255 * a.coerceIn(0f, 1f)).toInt(), 0, 0, 0)
fun alfa(warna: Int, a: Float): Int =
    Color.argb((255 * a.coerceIn(0f, 1f)).toInt(), Color.red(warna), Color.green(warna), Color.blue(warna))

// Bentuk "squircle" gaya iOS (superellipse) untuk ikon app.
object Bentuk {
    private val unit = Path().apply {
        val n = 5.0
        val titik = 120
        for (i in 0 until titik) {
            val a = 2 * PI * i / titik
            val c = cos(a)
            val s = sin(a)
            val x = (0.5 + 0.5 * sign(c) * abs(c).pow(2 / n)).toFloat()
            val y = (0.5 + 0.5 * sign(s) * abs(s).pow(2 / n)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    private val m = Matrix()

    fun squircle(dst: Path, k: RectF) {
        m.setScale(k.width(), k.height())
        m.postTranslate(k.left, k.top)
        synchronized(unit) { unit.transform(m, dst) }
    }

    // Versi selamat untuk benang latar (tak kongsi Matrix)
    fun squircleBaru(k: RectF): Path {
        val mx = Matrix()
        mx.setScale(k.width(), k.height())
        mx.postTranslate(k.left, k.top)
        val dst = Path()
        synchronized(unit) { unit.transform(mx, dst) }
        return dst
    }

    fun kapsul(dst: Path, k: RectF, r: Float) {
        dst.reset()
        dst.addRoundRect(k, r, r, Path.Direction.CW)
    }
}

// Wallpaper dijana sendiri: warna lembut + reben cahaya, macam wallpaper iOS.
object Wallpaper {
    class Gaya(val nama: String, val atas: Int, val bawah: Int, val warna: IntArray, val cerah: Boolean = false,
               val polos: Boolean = false, val neon: Boolean = false)

    /** Indeks wallpaper khas untuk tema Neon malam. */
    const val NEON = 7

    private fun w(v: Long) = v.toInt()

    val SENARAI = listOf(
        Gaya("Putih", w(0xFFFFFFFF), w(0xFFF2F2F7),
            intArrayOf(0, 0, 0, 0), cerah = true, polos = true),
        Gaya("Aurora", w(0xFF0B1026), w(0xFF1B0F3A),
            intArrayOf(w(0xFF00E0C6), w(0xFF8A5CFF), w(0xFFFF4FA3), w(0xFF2F7BFF))),
        Gaya("Senja", w(0xFF2B0A3D), w(0xFFB8455A),
            intArrayOf(w(0xFFFF9F43), w(0xFFFF3D7F), w(0xFF6C3BFF), w(0xFFFFD166))),
        Gaya("Lautan", w(0xFF001B2E), w(0xFF003B5C),
            intArrayOf(w(0xFF00C2FF), w(0xFF0057FF), w(0xFF3DFFD0), w(0xFF5E5CE6))),
        Gaya("Malam", w(0xFF050507), w(0xFF111118),
            intArrayOf(w(0xFF3A3AFF), w(0xFFFF2D55), w(0xFF30D158), w(0xFF5E5CE6))),
        Gaya("Hutan", w(0xFF04140D), w(0xFF0B2A1C),
            intArrayOf(w(0xFF34C759), w(0xFF00B3A4), w(0xFFB8F23C), w(0xFF0A84FF))),
        Gaya("Pagi", w(0xFFDCE8FF), w(0xFFFDE2F0),
            intArrayOf(w(0xFF7FB2FF), w(0xFFFF9CCB), w(0xFFB9A6FF), w(0xFF7EEBD6)), cerah = true),
        Gaya("Neon", w(0xFF0A0F2A), w(0xFF151C46),
            intArrayOf(w(0xFF3D5AFE), w(0xFFFF9F1C), 0, 0), neon = true),
    )

    fun buat(i: Int): Bitmap {
        val g = SENARAI[i.coerceIn(0, SENARAI.size - 1)]
        val b = Bitmap.createBitmap(LEBAR.toInt(), TINGGI.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = Random(i * 7919 + 13)
        val kuat = if (g.cerah) 0.75f else 0.85f

        p.shader = LinearGradient(0f, 0f, 0f, TINGGI, g.atas, g.bawah, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, LEBAR, TINGGI, p)
        if (g.polos) return b
        if (g.neon) {
            // Biru gelap dengan cahaya lembut dan grid bintik halus
            p.shader = RadialGradient(LEBAR * 0.15f, TINGGI * 0.1f, LEBAR * 0.6f,
                intArrayOf(alfa(g.warna[0], 0.28f), alfa(g.warna[0], 0f)), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, LEBAR, TINGGI, p)
            p.shader = RadialGradient(LEBAR * 0.9f, TINGGI * 0.95f, LEBAR * 0.45f,
                intArrayOf(alfa(g.warna[1], 0.12f), alfa(g.warna[1], 0f)), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, LEBAR, TINGGI, p)
            p.shader = null
            p.color = putih(0.07f)
            var y = 16f
            while (y < TINGGI) {
                var x = 16f
                while (x < LEBAR) { c.drawCircle(x, y, 1.6f, p); x += 32f }
                y += 32f
            }
            return b
        }

        // Gumpalan warna lembut
        val pos = arrayOf(
            floatArrayOf(0.18f, 0.22f, 0.45f), floatArrayOf(0.82f, 0.18f, 0.48f),
            floatArrayOf(0.66f, 0.88f, 0.42f), floatArrayOf(0.10f, 0.92f, 0.40f),
        )
        for (k in 0 until 4) {
            val cx = pos[k][0] * LEBAR + r.nextInt(-120, 120)
            val cy = pos[k][1] * TINGGI + r.nextInt(-80, 80)
            val rad = pos[k][2] * LEBAR
            val wr = g.warna[k]
            p.shader = RadialGradient(cx, cy, rad,
                intArrayOf(alfa(wr, kuat), alfa(wr, kuat * 0.4f), alfa(wr, 0f)),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, rad, p)
        }

        // Reben cahaya yang mengalir
        val laluan = Path()
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        for (k in 0 until 3) {
            val y0 = TINGGI * (0.28f + 0.22f * k) + r.nextInt(-60, 60)
            laluan.reset()
            laluan.moveTo(-200f, y0)
            laluan.cubicTo(
                500f, y0 - 320f + r.nextInt(-80, 80),
                1300f, y0 + 340f + r.nextInt(-80, 80),
                LEBAR + 200f, y0 - 80f + r.nextInt(-60, 60))
            val tebal = 150f + r.nextInt(0, 120)
            p.strokeWidth = tebal
            p.shader = LinearGradient(0f, 0f, LEBAR, 0f,
                alfa(g.warna[k], 0.55f), alfa(g.warna[(k + 1) % 4], 0.55f), Shader.TileMode.CLAMP)
            c.drawPath(laluan, p)
            // garis kilat nipis di tepi reben
            p.shader = null
            p.strokeWidth = 3f
            p.color = putih(if (g.cerah) 0.6f else 0.35f)
            c.save()
            c.translate(0f, -tebal / 2f)
            c.drawPath(laluan, p)
            c.restore()
        }
        p.style = Paint.Style.FILL

        // Bokeh kecil
        p.shader = null
        repeat(34) {
            p.color = putih(0.04f + r.nextFloat() * 0.14f)
            c.drawCircle(r.nextFloat() * LEBAR, r.nextFloat() * TINGGI, 4f + r.nextFloat() * 34f, p)
        }

        // Vignet supaya tepi lebih dalam
        p.shader = RadialGradient(LEBAR / 2, TINGGI / 2, LEBAR * 0.75f,
            intArrayOf(0, 0, hitam(if (g.cerah) 0.08f else 0.45f)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, LEBAR, TINGGI, p)
        return b
    }
}

// Versi kabur (frosted) wallpaper, untuk dilihat "melalui" kaca.
object Kabur {
    fun buat(src: Bitmap): Bitmap {
        var b = src
        while (b.width > 320) {
            val n = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
            if (b !== src) b.recycle()
            b = n
        }
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        if (b !== src) b.recycle()
        repeat(3) { kotak(px, w, h, 4) }
        val kabur = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)

        // "Vibrancy": warna lebih hidup macam bahan kaca Apple
        val cm = ColorMatrix().apply { setSaturation(1.45f) }
        val cerah = ColorMatrix(floatArrayOf(
            1.06f, 0f, 0f, 0f, 8f,
            0f, 1.06f, 0f, 0f, 8f,
            0f, 0f, 1.06f, 0f, 8f,
            0f, 0f, 0f, 1f, 0f))
        cm.postConcat(cerah)
        val akhir = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(akhir).drawBitmap(kabur, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        kabur.recycle()
        return akhir
    }

    private fun kotak(p: IntArray, w: Int, h: Int, r: Int) {
        val t = IntArray(max(w, h))
        val d = 2 * r + 1
        for (y in 0 until h) {
            val o = y * w
            var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) {
                val c = p[o + i.coerceIn(0, w - 1)]
                sr += c shr 16 and 255; sg += c shr 8 and 255; sb += c and 255
            }
            for (x in 0 until w) {
                t[x] = (0xFF shl 24) or ((sr / d) shl 16) or ((sg / d) shl 8) or (sb / d)
                val keluar = p[o + (x - r).coerceIn(0, w - 1)]
                val masuk = p[o + (x + r + 1).coerceIn(0, w - 1)]
                sr += (masuk shr 16 and 255) - (keluar shr 16 and 255)
                sg += (masuk shr 8 and 255) - (keluar shr 8 and 255)
                sb += (masuk and 255) - (keluar and 255)
            }
            System.arraycopy(t, 0, p, o, w)
        }
        for (x in 0 until w) {
            var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) {
                val c = p[x + i.coerceIn(0, h - 1) * w]
                sr += c shr 16 and 255; sg += c shr 8 and 255; sb += c and 255
            }
            for (y in 0 until h) {
                t[y] = (0xFF shl 24) or ((sr / d) shl 16) or ((sg / d) shl 8) or (sb / d)
                val keluar = p[x + (y - r).coerceIn(0, h - 1) * w]
                val masuk = p[x + (y + r + 1).coerceIn(0, h - 1) * w]
                sr += (masuk shr 16 and 255) - (keluar shr 16 and 255)
                sg += (masuk shr 8 and 255) - (keluar shr 8 and 255)
                sb += (masuk and 255) - (keluar and 255)
            }
            for (y in 0 until h) p[x + y * w] = t[y]
        }
    }
}

// Bahan "Liquid Glass": latar kabur + kanta (lens) + kilauan atas + bingkai cahaya.
class Kaca {
    private var kabur: Bitmap? = null
    private var shader: BitmapShader? = null
    private val pKabur = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val pTint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pSinar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pRim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pBayang = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pGaris = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val mat = Matrix()
    private val mat2 = Matrix()
    var cerah = false

    private val gSinar = LinearGradient(0f, 0f, 0f, 1f,
        intArrayOf(putih(0.32f), putih(0.07f), putih(0f), putih(0.06f)),
        floatArrayOf(0f, 0.32f, 0.62f, 1f), Shader.TileMode.CLAMP)
    private val gRim = LinearGradient(0f, 0f, 1f, 1f,
        intArrayOf(putih(0.95f), putih(0.14f), putih(0.05f), putih(0.55f)),
        floatArrayOf(0f, 0.38f, 0.62f, 1f), Shader.TileMode.CLAMP)

    init {
        pSinar.shader = gSinar
        pRim.shader = gRim
    }

    fun tetapkan(b: Bitmap) {
        kabur = b
        val s = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        shader = s
        pKabur.shader = s
    }

    /**
     * @param lensa pembesaran latar di bawah kaca (1 = tiada)
     * @param tint lapisan putih susu
     * @param rim kekuatan bingkai cahaya
     * @param bayang kekuatan bayang di bawah
     */
    fun lukis(c: Canvas, laluan: Path, k: RectF, lensa: Float = 1.04f, tint: Float = 0.1f,
              rim: Float = 1f, bayang: Float = 1f) {
        if (bayang > 0f) {
            pBayang.color = Color.BLACK
            pBayang.setShadowLayer(34f, 0f, 14f, hitam(0.32f * bayang))
            c.drawPath(laluan, pBayang)
        }
        val b = kabur
        val s = shader
        if (b != null && s != null) {
            mat.setScale(LEBAR / b.width, TINGGI / b.height)
            mat.postScale(lensa, lensa, k.centerX(), k.centerY())
            s.setLocalMatrix(mat)
            c.drawPath(laluan, pKabur)
        } else {
            pTint.color = Color.DKGRAY
            c.drawPath(laluan, pTint)
        }
        pTint.color = putih(if (cerah) tint * 1.8f else tint)
        c.drawPath(laluan, pTint)
        if (cerah) {
            pTint.color = hitam(0.035f)
            c.drawPath(laluan, pTint)
        }

        mat2.setScale(1f, k.height())
        mat2.postTranslate(0f, k.top)
        gSinar.setLocalMatrix(mat2)
        c.drawPath(laluan, pSinar)

        this.rim(c, laluan, k, rim)
    }

    fun rim(c: Canvas, laluan: Path, k: RectF, kuat: Float = 1f) {
        mat2.setScale(k.width(), k.height())
        mat2.postTranslate(k.left, k.top)
        gRim.setLocalMatrix(mat2)
        pRim.strokeWidth = 2.4f
        pRim.alpha = (200 * kuat).toInt().coerceIn(0, 255)
        c.drawPath(laluan, pRim)
        if (cerah) {
            pGaris.strokeWidth = 1.6f
            pGaris.color = hitam((0.10f * kuat).coerceIn(0f, 1f))
            c.drawPath(laluan, pGaris)
        }
    }
}
