package com.aku.launcher

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Warna siang/malam dan alat lukis yang dikongsi semua skrin.
object Tema {
    var malam = false

    val latar get() = if (malam) 0xFF1C1D20.toInt() else 0xFFF4F4F5.toInt()
    val kad get() = if (malam) 0xFF2A2C30.toInt() else 0xFFFFFFFF.toInt()
    val garis get() = if (malam) 0x1FFFFFFF else 0x14000000
    val teks get() = if (malam) 0xFFECEDEE.toInt() else 0xFF17181A.toInt()
    val pudar get() = if (malam) 0xFF9A9DA3.toInt() else 0xFF7C7E83.toInt()
    const val HIJAU = 0xFF1DB954.toInt()
    const val MERAH = 0xFFE31937.toInt()

    val biasa: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    val sedang: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val tebal: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    val nipis: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    val sempit: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)

    // Satu unit reka bentuk. Skrin rujukan 1200 x 720.
    fun unit(w: Int, h: Int): Float = min(w / 1200f, h / 720f)
}

class Pena {
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val lt = Path()
    private val kot = RectF()

    fun isi(w: Int): Paint {
        cat.reset()
        cat.isAntiAlias = true
        cat.color = w
        return cat
    }

    fun gar(w: Int, lebar: Float): Paint {
        isi(w)
        cat.style = Paint.Style.STROKE
        cat.strokeWidth = lebar
        cat.strokeCap = Paint.Cap.ROUND
        cat.strokeJoin = Paint.Join.ROUND
        return cat
    }

    private fun sedia(saiz: Float, warna: Int, tf: Typeface, jarak: Float) {
        tp.textSize = saiz
        tp.color = warna
        tp.typeface = tf
        tp.letterSpacing = jarak
    }

    fun lebar(s: String, saiz: Float, tf: Typeface = Tema.biasa, jarak: Float = 0f): Float {
        sedia(saiz, 0, tf, jarak)
        return tp.measureText(s)
    }

    // y = tengah tulisan. sela: 0 kiri, 1 tengah, 2 kanan
    fun tulis(
        c: Canvas, s: String, x: Float, y: Float, saiz: Float, warna: Int,
        tf: Typeface = Tema.biasa, sela: Int = 0, had: Float = 0f, jarak: Float = 0f
    ) {
        sedia(saiz, warna, tf, jarak)
        tp.textAlign = Paint.Align.LEFT
        var t = s
        if (had > 0f && tp.measureText(t) > had) {
            val n = tp.breakText(t, true, max(0f, had - tp.measureText("…")), null)
            t = t.substring(0, n).trimEnd() + "…"
        }
        val w = tp.measureText(t)
        val x0 = if (sela == 0) x else if (sela == 1) x - w / 2f else x - w
        c.drawText(t, x0, y - (tp.ascent() + tp.descent()) / 2f, tp)
    }

    fun bulat(c: Canvas, l: Float, t: Float, r: Float, b: Float, j: Float, w: Int) =
        c.drawRoundRect(l, t, r, b, j, j, isi(w))

    // Tulisan "TESLA" dari palang. x = tengah, h = tinggi huruf
    fun tesla(c: Canvas, x: Float, y: Float, h: Float, warna: Int) {
        val w = h * 1.05f
        val g = h * 0.95f
        val p = isi(warna)
        val b = h * 0.17f
        var x0 = x - (w * 5 + g * 4) / 2f
        val a = y - h / 2f
        val z = y + h / 2f
        fun pal(l: Float, t: Float, r: Float, bb: Float) = c.drawRect(x0 + l, t, x0 + r, bb, p)
        pal(0f, a, w, a + b); pal(w / 2 - b / 2, a + b * 2, w / 2 + b / 2, z)
        x0 += w + g
        for (i in 0..2) pal(0f, a + (h - b) / 2 * i, w, a + (h - b) / 2 * i + b)
        x0 += w + g
        for (i in 0..2) pal(0f, a + (h - b) / 2 * i, w, a + (h - b) / 2 * i + b)
        pal(0f, a, b, y); pal(w - b, y, w, z)
        x0 += w + g
        pal(0f, a, b, z); pal(0f, z - b, w, z)
        x0 += w + g
        pal(0f, a, w, a + b); pal(0f, y - b / 2, w, y + b / 2); pal(0f, y, b, z); pal(w - b, y, w, z)
    }

    // Ikon garis. s = saiz kotak ikon, (x,y) = tengah
    fun ikon(c: Canvas, i: Ikon, x: Float, y: Float, s: Float, w: Int) {
        val tb = s * 0.085f
        fun g(l: Float = tb) = gar(w, l)
        fun gr(x0: Float, y0: Float, x1: Float, y1: Float, l: Float = tb) =
            c.drawLine(x + x0 * s, y + y0 * s, x + x1 * s, y + y1 * s, g(l))
        fun jln(vararg v: Float, tutup: Boolean = false): Path {
            lt.rewind()
            lt.moveTo(x + v[0] * s, y + v[1] * s)
            for (k in 2 until v.size step 2) lt.lineTo(x + v[k] * s, y + v[k + 1] * s)
            if (tutup) lt.close()
            return lt
        }
        fun kk(l: Float, t: Float, r: Float, b: Float): RectF {
            kot.set(x + l * s, y + t * s, x + r * s, y + b * s)
            return kot
        }
        when (i) {
            Ikon.KUNCI -> {
                c.drawRoundRect(kk(-0.32f, -0.04f, 0.24f, 0.40f), s * 0.05f, s * 0.05f, isi(w))
                c.drawArc(kk(0.02f, -0.42f, 0.40f, 0.02f), 180f, 180f, false, g(s * 0.1f))
                gr(0.02f, -0.2f, 0.02f, 0.0f, s * 0.1f)
            }
            Ikon.ORANG -> {
                c.drawCircle(x, y - 0.2f * s, 0.18f * s, isi(w))
                c.drawArc(kk(-0.36f, 0.06f, 0.36f, 0.78f), 180f, 180f, true, isi(w))
            }
            Ikon.WIFI -> {
                for (r in floatArrayOf(0.62f, 0.4f, 0.18f)) c.drawArc(kk(-r, 0.3f - r, r, 0.3f + r), 225f, 90f, false, g())
            }
            Ikon.JAM -> {
                c.drawCircle(x, y + 0.04f * s, 0.32f * s, g())
                c.drawPath(jln(0f, -0.14f, 0f, 0.06f, 0.14f, 0.12f), g(s * 0.07f))
                gr(-0.42f, -0.26f, -0.26f, -0.4f); gr(0.42f, -0.26f, 0.26f, -0.4f)
            }
            Ikon.KILAT -> c.drawPath(jln(0.12f, -0.46f, -0.26f, 0.08f, -0.02f, 0.08f, -0.12f, 0.46f, 0.26f, -0.1f, 0.02f, -0.1f, tutup = true), isi(w))
            Ikon.CARI -> { c.drawCircle(x - 0.07f * s, y - 0.07f * s, 0.27f * s, g()); gr(0.13f, 0.13f, 0.36f, 0.36f) }
            Ikon.RUMAH -> c.drawPath(
                jln(0f, -0.4f, 0.42f, 0f, 0.3f, 0f, 0.3f, 0.38f, 0.1f, 0.38f, 0.1f, 0.1f, -0.1f, 0.1f, -0.1f, 0.38f, -0.3f, 0.38f, -0.3f, 0f, -0.42f, 0f, tutup = true), isi(w)
            )
            Ikon.BEG -> {
                c.drawRoundRect(kk(-0.4f, -0.18f, 0.4f, 0.34f), s * 0.05f, s * 0.05f, g())
                c.drawPath(jln(-0.16f, -0.2f, -0.16f, -0.36f, 0.16f, -0.36f, 0.16f, -0.2f), g()); gr(-0.4f, 0.06f, 0.4f, 0.06f)
            }
            Ikon.LEPAS -> { c.drawPath(jln(0.3f, -0.34f, 0.3f, 0.34f, -0.2f, 0f, tutup = true), isi(w)); gr(-0.3f, -0.3f, -0.3f, 0.3f, s * 0.1f) }
            Ikon.MAIN -> c.drawPath(jln(-0.26f, -0.38f, 0.38f, 0f, -0.26f, 0.38f, tutup = true), isi(w))
            Ikon.JEDA -> { gr(-0.16f, -0.28f, -0.16f, 0.28f, s * 0.16f); gr(0.16f, -0.28f, 0.16f, 0.28f, s * 0.16f) }
            Ikon.DEPAN -> { c.drawPath(jln(-0.3f, -0.34f, -0.3f, 0.34f, 0.2f, 0f, tutup = true), isi(w)); gr(0.3f, -0.3f, 0.3f, 0.3f, s * 0.1f) }
            Ikon.LARAS -> for (k in -1..1) {
                gr(k * 0.28f, -0.36f, k * 0.28f, 0.36f, s * 0.06f)
                val yy = if (k == 0) 0.14f else -0.12f
                gr(k * 0.28f - 0.07f, yy, k * 0.28f + 0.07f, yy, s * 0.1f)
            }
            Ikon.KERETA -> {
                c.drawPath(jln(-0.32f, -0.08f, -0.22f, -0.34f, 0.22f, -0.34f, 0.32f, -0.08f), g(s * 0.09f))
                c.drawRoundRect(kk(-0.45f, -0.1f, 0.45f, 0.22f), s * 0.09f, s * 0.09f, isi(w))
                gr(-0.33f, 0.24f, -0.33f, 0.32f, s * 0.14f); gr(0.33f, 0.24f, 0.33f, 0.32f, s * 0.14f)
                c.drawCircle(x - 0.29f * s, y + 0.05f * s, 0.06f * s, isi(Color.BLACK))
                c.drawCircle(x + 0.29f * s, y + 0.05f * s, 0.06f * s, isi(Color.BLACK))
            }
            Ikon.TELEFON -> {
                lt.rewind()
                lt.moveTo(x - 0.30f * s, y - 0.30f * s)
                lt.cubicTo(x - 0.28f * s, y + 0.06f * s, x - 0.06f * s, y + 0.28f * s, x + 0.30f * s, y + 0.30f * s)
                c.drawPath(lt, g(s * 0.17f))
                gr(-0.31f, -0.30f, -0.20f, -0.15f, s * 0.24f); gr(0.15f, 0.20f, 0.30f, 0.31f, s * 0.24f)
            }
            Ikon.NAVI -> c.drawPath(jln(0.36f, -0.38f, 0.08f, 0.4f, -0.03f, 0.05f, -0.38f, -0.08f, tutup = true), isi(w))
            Ikon.KAMERA -> {
                c.drawCircle(x, y, 0.44f * s, isi(0xFF2B2C31.toInt())); c.drawCircle(x, y, 0.29f * s, isi(0xFF0C0C10.toInt()))
                c.drawCircle(x, y, 0.17f * s, isi(0xFF3A3350.toInt())); c.drawCircle(x - 0.1f * s, y - 0.12f * s, 0.06f * s, isi(0xFFC9C6E8.toInt()))
            }
            Ikon.BLUETOOTH -> c.drawPath(jln(-0.2f, -0.18f, 0.2f, 0.18f, 0f, 0.36f, 0f, -0.36f, 0.2f, -0.18f, -0.2f, 0.18f), g())
            Ikon.MUZIK -> {
                c.drawOval(kk(-0.36f, 0.12f, -0.06f, 0.36f), isi(w)); c.drawOval(kk(0.12f, 0.04f, 0.42f, 0.28f), isi(w))
                gr(-0.1f, 0.22f, -0.1f, -0.3f); gr(0.38f, 0.14f, 0.38f, -0.38f); gr(-0.1f, -0.3f, 0.38f, -0.38f, s * 0.13f)
            }
            Ikon.TITIK -> for (k in -1..1) c.drawCircle(x + k * 0.2f * s, y, 0.055f * s, isi(w))
            Ikon.TEATER -> {
                c.drawRoundRect(kk(-0.4f, -0.12f, 0.4f, 0.4f), s * 0.05f, s * 0.05f, isi(w))
                c.save(); c.rotate(-8f, x - 0.4f * s, y - 0.14f * s)
                for (k in 0..3) c.drawPath(jln(-0.4f + k * 0.21f, -0.36f, -0.27f + k * 0.21f, -0.36f, -0.23f + k * 0.21f, -0.18f, -0.36f + k * 0.21f, -0.18f, tutup = true), isi(w))
                c.restore()
                c.drawPath(jln(-0.1f, -0.01f, 0.17f, 0.14f, -0.1f, 0.29f, tutup = true), isi(Color.BLACK))
            }
            Ikon.WEB -> {
                c.drawRoundRect(kk(-0.42f, -0.36f, 0.42f, 0.36f), s * 0.07f, s * 0.07f, isi(0xFF5A5D63.toInt()))
                c.drawRoundRect(kk(-0.3f, -0.08f, 0.3f, 0.1f), s * 0.04f, s * 0.04f, isi(w))
            }
            Ikon.SUARA, Ikon.SENYAP -> {
                c.drawPath(jln(-0.42f, -0.13f, -0.24f, -0.13f, 0f, -0.34f, 0f, 0.34f, -0.24f, 0.13f, -0.42f, 0.13f, tutup = true), isi(w))
                if (i == Ikon.SUARA) for (r in floatArrayOf(0.16f, 0.3f, 0.44f)) c.drawArc(kk(0.02f - r, -r, 0.02f + r, r), -42f, 84f, false, g(s * 0.07f))
                else { gr(0.14f, -0.14f, 0.42f, 0.14f); gr(0.42f, -0.14f, 0.14f, 0.14f) }
            }
            Ikon.KIRI -> c.drawPath(jln(0.12f, -0.26f, -0.14f, 0f, 0.12f, 0.26f), g())
            Ikon.KANAN -> c.drawPath(jln(-0.12f, -0.26f, 0.14f, 0f, -0.12f, 0.26f), g())
            Ikon.UNDUR -> { gr(-0.36f, 0f, 0.36f, 0f); c.drawPath(jln(-0.12f, -0.24f, -0.36f, 0f, -0.12f, 0.24f), g()) }
            Ikon.MAJU -> { gr(-0.36f, 0f, 0.36f, 0f); c.drawPath(jln(0.12f, -0.24f, 0.36f, 0f, 0.12f, 0.24f), g()) }
            Ikon.MUAT -> {
                c.drawArc(kk(-0.3f, -0.3f, 0.3f, 0.3f), -20f, -290f, false, g())
                c.drawPath(jln(0.34f, -0.36f, 0.32f, -0.08f, 0.06f, -0.12f), g())
            }
            Ikon.BINTANG -> {
                lt.rewind()
                for (k in 0..9) {
                    val r = (if (k % 2 == 0) 0.42f else 0.18f) * s
                    val t = -Math.PI.toFloat() / 2f + k * Math.PI.toFloat() / 5f
                    if (k == 0) lt.moveTo(x + r * cos(t), y + r * sin(t)) else lt.lineTo(x + r * cos(t), y + r * sin(t))
                }
                lt.close(); c.drawPath(lt, g(s * 0.07f))
            }
            Ikon.BESAR -> {
                c.drawPath(jln(0.08f, -0.34f, 0.34f, -0.34f, 0.34f, -0.08f), g()); c.drawPath(jln(-0.08f, 0.34f, -0.34f, 0.34f, -0.34f, 0.08f), g())
            }
            Ikon.CERAH -> {
                c.drawCircle(x, y, 0.17f * s, g())
                for (k in 0..7) {
                    val t = k * Math.PI.toFloat() / 4f
                    gr(0.3f * cos(t), 0.3f * sin(t), 0.42f * cos(t), 0.42f * sin(t))
                }
            }
            Ikon.PIN -> {
                lt.rewind()
                lt.moveTo(x, y + 0.42f * s)
                lt.cubicTo(x - 0.42f * s, y, x - 0.3f * s, y - 0.4f * s, x, y - 0.4f * s)
                lt.cubicTo(x + 0.3f * s, y - 0.4f * s, x + 0.42f * s, y, x, y + 0.42f * s)
                c.drawPath(lt, g()); c.drawCircle(x, y - 0.1f * s, 0.09f * s, isi(w))
            }
            Ikon.GEAR -> {
                c.drawCircle(x, y, 0.27f * s, g()); c.drawCircle(x, y, 0.09f * s, isi(w))
                for (k in 0..7) {
                    val t = (k + 0.5f) * Math.PI.toFloat() / 4f
                    gr(0.31f * cos(t), 0.31f * sin(t), 0.38f * cos(t), 0.38f * sin(t), s * 0.13f)
                }
            }
            Ikon.SOLAT -> {
                c.drawArc(kk(-0.24f, -0.26f, 0.24f, 0.22f), 180f, 180f, true, isi(w)); gr(0f, -0.4f, 0f, -0.26f)
                c.drawRect(kk(-0.4f, 0.04f, 0.4f, 0.38f), isi(w)); c.drawRect(kk(-0.07f, 0.16f, 0.07f, 0.38f), isi(Color.BLACK))
            }
        }
    }
}

enum class Ikon {
    KUNCI, ORANG, WIFI, JAM, KILAT, CARI, RUMAH, BEG, LEPAS, MAIN, JEDA, DEPAN, LARAS, KERETA, TELEFON, NAVI,
    KAMERA, BLUETOOTH, MUZIK, TITIK, TEATER, WEB, SUARA, SENYAP, KIRI, KANAN, UNDUR, MAJU, MUAT, BINTANG, BESAR,
    CERAH, PIN, GEAR, SOLAT
}
