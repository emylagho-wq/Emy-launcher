package com.emy.tv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.sin
import kotlin.random.Random

// Pemandangan tenang gaya minimalis, dilukis sendiri (tiada gambar luar, tiada isu hak cipta).
object Pemandangan {
    private const val W = 1280f
    private const val H = 720f
    const val BILANGAN = 7

    private val NAMA_MS = listOf("Gunung berkabus", "Senja di tasik", "Laut tenang", "Bukit pasir malam", "Hutan pain", "Bukit hijau", "Malam berbintang")
    private val NAMA_EN = listOf("Misty mountains", "Lake sunset", "Calm sea", "Night dunes", "Pine forest", "Green hills", "Starry night")
    fun nama(i: Int) = if (B.en) NAMA_EN[i % BILANGAN] else NAMA_MS[i % BILANGAN]

    fun buat(i: Int): Bitmap {
        val b = Bitmap.createBitmap(W.toInt(), H.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val r = Random(i * 97 + 5)
        when (i % BILANGAN) {
            0 -> gunung(c, r)
            1 -> senja(c, r)
            2 -> laut(c, r)
            3 -> gurun(c, r)
            4 -> hutan(c, r)
            6 -> bintang(c, r)
            else -> bukit(c, r)
        }
        return b
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun langit(c: Canvas, warna: IntArray, kedudukan: FloatArray? = null, hingga: Float = H) {
        p.shader = LinearGradient(0f, 0f, 0f, hingga, warna, kedudukan, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, p)
        p.shader = null
    }

    private fun cahaya(c: Canvas, x: Float, y: Float, r: Float, warna: Int, kuat: Float) {
        p.shader = RadialGradient(x, y, r, intArrayOf(alfa(warna, kuat), alfa(warna, 0f)), null, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, p)
        p.shader = null
    }

    private fun bulat(c: Canvas, x: Float, y: Float, r: Float, warna: Int) {
        p.color = warna
        c.drawCircle(x, y, r, p)
    }

    // Permatang (gunung / bukit) dari gabungan gelombang sinus
    private fun permatang(c: Canvas, asas: Float, tinggi: Float, warna: Int, r: Random, kasar: Float = 1f) {
        val f1 = 0.004f + r.nextFloat() * 0.004f
        val f2 = 0.011f + r.nextFloat() * 0.01f
        val f3 = 0.03f + r.nextFloat() * 0.02f
        val a = r.nextFloat() * 6f
        val bb = r.nextFloat() * 6f
        val path = Path()
        path.moveTo(0f, H)
        var x = 0f
        while (x <= W + 8f) {
            val y = asas - tinggi * (0.55f * sin(x * f1 + a) + 0.3f * sin(x * f2 + bb) + 0.15f * kasar * sin(x * f3))
            path.lineTo(x, y)
            x += 8f
        }
        path.lineTo(W, H)
        path.close()
        p.color = warna
        c.drawPath(path, p)
    }

    private fun kabus(c: Canvas, y: Float, tebal: Float, warna: Int, kuat: Float) {
        p.shader = LinearGradient(0f, y - tebal, 0f, y + tebal,
            intArrayOf(alfa(warna, 0f), alfa(warna, kuat), alfa(warna, 0f)), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, y - tebal, W, y + tebal, p)
        p.shader = null
    }

    private fun campur(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())

    private fun gunung(c: Canvas, r: Random) {
        langit(c, intArrayOf(0xFF8FA9CC.toInt(), 0xFFDCE3EC.toInt(), 0xFFF6E7D7.toInt()), floatArrayOf(0f, 0.55f, 1f))
        cahaya(c, W * 0.68f, H * 0.36f, 220f, 0xFFFFF3DF.toInt(), 0.7f)
        bulat(c, W * 0.68f, H * 0.36f, 46f, 0xFFFFF6E8.toInt())
        val jauh = 0xFFB9C5D6.toInt()
        val dekat = 0xFF34435A.toInt()
        for (i in 0 until 5) {
            val t = i / 4f
            permatang(c, H * (0.5f + 0.11f * i), 90f - i * 8f, campur(jauh, dekat, t), r)
            if (i < 4) kabus(c, H * (0.56f + 0.11f * i), 40f, Color.WHITE, 0.35f)
        }
    }

    private fun senja(c: Canvas, r: Random) {
        val ufuk = H * 0.6f
        langit(c, intArrayOf(0xFF2B2D5C.toInt(), 0xFF8E4F7A.toInt(), 0xFFF08A5D.toInt(), 0xFFF9C784.toInt()),
            floatArrayOf(0f, 0.45f, 0.8f, 1f), ufuk)
        cahaya(c, W * 0.5f, ufuk - 10f, 300f, 0xFFFFD28A.toInt(), 0.6f)
        bulat(c, W * 0.5f, ufuk - 18f, 56f, 0xFFFFE0A8.toInt())
        permatang(c, ufuk + 4f, 34f, 0xFF3B2C4A.toInt(), r, 0.4f)
        // air: pantulan langit
        p.shader = LinearGradient(0f, ufuk, 0f, H, intArrayOf(0xFFE59A6E.toInt(), 0xFF6A4A73.toInt(), 0xFF24264F.toInt()),
            floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, ufuk + 6f, W, H, p)
        p.shader = null
        // kilauan matahari di air
        for (k in 0 until 26) {
            val y = ufuk + 14f + k * 9f
            val lebar = 70f - k * 1.8f + r.nextFloat() * 30f
            p.color = alfa(0xFFFFE0A8.toInt(), 0.55f - k * 0.018f)
            c.drawRect(W * 0.5f - lebar, y, W * 0.5f + lebar, y + 2.5f, p)
        }
    }

    private fun laut(c: Canvas, r: Random) {
        val ufuk = H * 0.62f
        langit(c, intArrayOf(0xFF7FB8DE.toInt(), 0xFFCFE8F4.toInt(), 0xFFF3F8F9.toInt()), floatArrayOf(0f, 0.7f, 1f), ufuk)
        repeat(6) {
            val x = r.nextFloat() * W
            val y = 60f + r.nextFloat() * (ufuk * 0.6f)
            c.save()
            c.scale(3.2f, 1f, x, y)
            cahaya(c, x, y, 40f + r.nextFloat() * 40f, Color.WHITE, 0.55f)
            c.restore()
        }
        p.shader = LinearGradient(0f, ufuk, 0f, H, intArrayOf(0xFF5BA6C9.toInt(), 0xFF2E7AA6.toInt(), 0xFF1B5378.toInt()),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, ufuk, W, H, p)
        p.shader = null
        p.color = alfa(Color.WHITE, 0.5f)
        c.drawRect(0f, ufuk, W, ufuk + 1.5f, p)
        repeat(60) {
            val y = ufuk + 8f + r.nextFloat() * (H - ufuk - 10f)
            val x = r.nextFloat() * W
            val l = 8f + r.nextFloat() * 30f * ((y - ufuk) / (H - ufuk) + 0.3f)
            p.color = alfa(Color.WHITE, 0.12f + r.nextFloat() * 0.15f)
            c.drawRect(x, y, x + l, y + 1.5f, p)
        }
    }

    private fun gurun(c: Canvas, r: Random) {
        langit(c, intArrayOf(0xFF070D22.toInt(), 0xFF1B2A52.toInt(), 0xFF35477A.toInt()), floatArrayOf(0f, 0.6f, 1f))
        repeat(170) {
            p.color = alfa(Color.WHITE, 0.25f + r.nextFloat() * 0.6f)
            c.drawCircle(r.nextFloat() * W, r.nextFloat() * H * 0.65f, 0.6f + r.nextFloat() * 1.3f, p)
        }
        cahaya(c, W * 0.74f, H * 0.24f, 160f, 0xFFF4F1DE.toInt(), 0.35f)
        bulat(c, W * 0.74f, H * 0.24f, 34f, 0xFFF4F1DE.toInt())
        val warna = intArrayOf(0xFF3E4F82.toInt(), 0xFF2D3B6B.toInt(), 0xFF1D2752.toInt())
        for (i in 0 until 3) permatang(c, H * (0.68f + 0.1f * i), 50f, warna[i], r, 0f)
    }

    private fun hutan(c: Canvas, r: Random) {
        langit(c, intArrayOf(0xFFBFD8D0.toInt(), 0xFFE5F0EB.toInt(), 0xFFF4F8F5.toInt()), floatArrayOf(0f, 0.6f, 1f))
        cahaya(c, W * 0.3f, H * 0.3f, 260f, Color.WHITE, 0.6f)
        val jauh = 0xFFAFC9BF.toInt()
        val dekat = 0xFF2C4A42.toInt()
        for (i in 0 until 4) {
            val t = i / 3f
            val asas = H * (0.55f + 0.13f * i)
            p.color = campur(jauh, dekat, t)
            c.drawRect(0f, asas, W, H, p)
            var x = -20f
            while (x < W + 20f) {
                val h = (60f + r.nextFloat() * 70f) * (1f + t * 0.8f)
                val w = h * 0.32f
                val path = Path()
                path.moveTo(x, asas - h); path.lineTo(x + w / 2, asas + 2f); path.lineTo(x - w / 2, asas + 2f); path.close()
                c.drawPath(path, p)
                x += w * (0.55f + r.nextFloat() * 0.6f)
            }
            if (i < 3) kabus(c, asas + 30f, 50f, Color.WHITE, 0.45f)
        }
    }

    private fun bukit(c: Canvas, r: Random) {
        langit(c, intArrayOf(0xFF9CCBE3.toInt(), 0xFFDDEEF0.toInt(), 0xFFFCE6C6.toInt()), floatArrayOf(0f, 0.55f, 1f), H * 0.7f)
        cahaya(c, W * 0.22f, H * 0.5f, 240f, 0xFFFFF1D6.toInt(), 0.7f)
        bulat(c, W * 0.22f, H * 0.5f, 40f, 0xFFFFF5E3.toInt())
        val warna = intArrayOf(0xFFC4DE9C.toInt(), 0xFF9BCB73.toInt(), 0xFF6BA857.toInt(), 0xFF467F41.toInt())
        for (i in 0 until 4) permatang(c, H * (0.6f + 0.11f * i), 44f, warna[i], r, 0f)
    }

    // Langit malam penuh bintang dengan jalur Bima Sakti dan banjaran gelap
    private fun bintang(c: Canvas, r: Random) {
        langit(c, intArrayOf(0xFF02040B.toInt(), 0xFF07102A.toInt(), 0xFF14223F.toInt()), floatArrayOf(0f, 0.6f, 1f))
        // Jalur Bima Sakti: pepenjuru, cahaya lembut berlapis
        c.save()
        c.rotate(-28f, W * 0.5f, H * 0.45f)
        for (k in 0 until 26) {
            val x = -200f + k * 66f + r.nextFloat() * 40f
            val y = H * 0.42f + (r.nextFloat() - 0.5f) * 70f
            val warna = if (r.nextFloat() < 0.3f) 0xFFE9C9A8.toInt() else 0xFFB8C6F0.toInt()
            cahaya(c, x, y, 120f + r.nextFloat() * 110f, warna, 0.10f + r.nextFloat() * 0.08f)
        }
        // Debu gelap di tengah jalur
        for (k in 0 until 14) {
            val x = -100f + k * 110f + r.nextFloat() * 60f
            cahaya(c, x, H * 0.43f + (r.nextFloat() - 0.5f) * 30f, 50f + r.nextFloat() * 50f, 0xFF02040B.toInt(), 0.35f)
        }
        // Bintang rapat di dalam jalur
        for (k in 0 until 1400) {
            val x = -300f + r.nextFloat() * (W + 600f)
            val g = (r.nextFloat() + r.nextFloat() + r.nextFloat() - 1.5f) * 120f
            bulat(c, x, H * 0.42f + g, 0.5f + r.nextFloat() * 0.7f, alfa(Color.WHITE, 0.25f + r.nextFloat() * 0.55f))
        }
        c.restore()
        // Bintang bertaburan seluruh langit
        for (k in 0 until 900) {
            val x = r.nextFloat() * W
            val y = r.nextFloat() * H * 0.85f
            val b = r.nextFloat()
            val warna = when { b < 0.08f -> 0xFFFFD9B0.toInt(); b < 0.16f -> 0xFFBFD4FF.toInt(); else -> Color.WHITE }
            val rr = if (b > 0.985f) 1.8f else 0.5f + r.nextFloat() * 0.9f
            if (rr > 1.5f) cahaya(c, x, y, 9f, warna, 0.5f)
            bulat(c, x, y, rr, alfa(warna, 0.35f + r.nextFloat() * 0.6f))
        }
        // Cahaya kaki langit dan banjaran gelap
        kabus(c, H * 0.8f, 90f, 0xFF3A4E7A.toInt(), 0.45f)
        permatang(c, H * 0.84f, 70f, 0xFF0B1426.toInt(), r)
        permatang(c, H * 0.93f, 55f, 0xFF04070F.toInt(), r, 1.6f)
        // Pokok kesepian di atas bukit
        val px = W * 0.7f
        val py = H * 0.86f
        p.color = 0xFF030509.toInt()
        c.drawRect(px - 3f, py - 70f, px + 3f, py + 20f, p)
        for (k in 0 until 7) {
            val t = k / 6f
            val lebar = 46f * (1f - t) + 8f
            val y = py - 30f - k * 15f
            val path = Path()
            path.moveTo(px - lebar, y + 18f); path.lineTo(px, y - 22f); path.lineTo(px + lebar, y + 18f); path.close()
            c.drawPath(path, p)
        }
    }
}
