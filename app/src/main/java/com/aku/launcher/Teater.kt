package com.aku.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

// Satu saluran: pakej app Android dan laman web kalau app tiada.
class Saluran(val nama: String, val pakej: List<String>, val url: String)

// Panel kanan "THEATER" dengan enam jubin.
class Teater(ctx: Context) : View(ctx) {

    var bila: (Saluran) -> Unit = {}

    private val saluran = listOf(
        Saluran("Netflix", listOf("com.netflix.mediaclient"), "https://www.netflix.com"),
        Saluran("Hulu", listOf("com.hulu.plus"), "https://www.hulu.com"),
        Saluran("YouTube", listOf("com.google.android.youtube", "app.revanced.android.youtube"), "https://www.youtube.com"),
        Saluran("Twitch", listOf("tv.twitch.android.app"), "https://www.twitch.tv"),
        Saluran("TikTok", listOf("com.ss.android.ugc.trill", "com.zhiliaoapp.musically"), "https://www.tiktok.com"),
        Saluran("Tutorials", emptyList(), "https://www.youtube.com/@tesla/videos")
    )
    private val p = Pena()
    private val kotak = Array(6) { RectF() }
    private var tekan = -1

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = kotak.indexOfFirst { it.contains(e.x, e.y) }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> tekan = i
            MotionEvent.ACTION_MOVE -> if (i != tekan) tekan = -1
            MotionEvent.ACTION_UP -> {
                val t = tekan
                tekan = -1
                if (t >= 0 && t == i) bila(saluran[t])
            }
            MotionEvent.ACTION_CANCEL -> tekan = -1
        }
        invalidate()
        return true
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val u = min(w / 715f, h / 598f)
        if (u <= 0f) return
        val cx = w / 2f
        val y0 = h * 0.5f - 230f * u
        p.tesla(c, cx, y0 + 42f * u, 15f * u, Tema.teks)
        p.tulis(c, "THEATER", cx, y0 + 88f * u, 45f * u, Tema.teks, Tema.sedang, 1)

        val lb = 214f * u
        val tg = 122f * u
        val s = 13f * u
        val x0 = cx - lb * 1.5f - s
        for (i in 0..5) {
            val k = kotak[i]
            val l = x0 + (i % 3) * (lb + s)
            val a = y0 + 168f * u + (i / 3) * (tg + s)
            k.set(l, a, l + lb, a + tg)
            val x = k.centerX()
            val y = k.centerY()
            val latar = when (i) {
                0 -> Color.BLACK
                1 -> 0xFF07161A.toInt()
                3 -> if (Tema.malam) 0xFF2A2145.toInt() else 0xFFE3DAFB.toInt()
                else -> Tema.kad
            }
            p.bulat(c, k.left, k.top + 1.5f * u, k.right, k.bottom + 1.5f * u, 5f * u, Tema.garis)
            p.bulat(c, k.left, k.top, k.right, k.bottom, 5f * u, latar)
            when (i) {
                0 -> p.tulis(c, "NETFLIX", x, y, 38f * u, 0xFFE50914.toInt(), Tema.sempit, 1)
                1 -> {
                    val g = p.isi(Color.BLACK)
                    g.shader = LinearGradient(0f, k.top, 0f, k.bottom, 0xFF0B2A2B.toInt(), 0xFF040B10.toInt(), Shader.TileMode.CLAMP)
                    c.drawRoundRect(k, 5f * u, 5f * u, g)
                    p.tulis(c, "hulu", x, y - 2f * u, 42f * u, 0xFF1CE783.toInt(), Tema.tebal, 1)
                }
                2 -> {
                    val lt = p.lebar("YouTube", 31f * u, Tema.sempit)
                    val m = x - (lt + 50f * u) / 2f
                    p.bulat(c, m, y - 15f * u, m + 43f * u, y + 15f * u, 8f * u, 0xFFFF0033.toInt())
                    p.ikon(c, Ikon.MAIN, m + 21f * u, y, 17f * u, Color.WHITE)
                    p.tulis(c, "YouTube", m + 50f * u, y, 31f * u, Tema.teks, Tema.sempit)
                }
                3 -> {
                    for (d in 5 downTo 1) p.tulis(c, "twitch", x - d * u * 0.8f, y - 2f * u + d * u * 0.8f, 40f * u, 0xFF9146FF.toInt(), Tema.tebal, 1)
                    for (d in 0..7) {
                        val s8 = d * Math.PI / 4
                        p.tulis(c, "twitch", x + (2f * u * Math.cos(s8)).toFloat(), y - 2f * u + (2f * u * Math.sin(s8)).toFloat(), 40f * u, 0xFF9146FF.toInt(), Tema.tebal, 1)
                    }
                    p.tulis(c, "twitch", x, y - 2f * u, 40f * u, Color.WHITE, Tema.tebal, 1)
                }
                4 -> {
                    val lt = p.lebar("TikTok", 31f * u, Tema.tebal)
                    val m = x - (lt + 30f * u) / 2f
                    nota(c, m + 10f * u - 1.6f * u, y - 1f * u, 30f * u, 0xFF25F4EE.toInt())
                    nota(c, m + 10f * u + 1.6f * u, y + 1f * u, 30f * u, 0xFFFE2C55.toInt())
                    nota(c, m + 10f * u, y, 30f * u, Tema.teks)
                    p.tulis(c, "TikTok", m + 30f * u, y, 31f * u, Tema.teks, Tema.tebal)
                }
                5 -> {
                    p.tesla(c, x, y - 24f * u, 8.5f * u, Tema.teks)
                    p.tulis(c, "Tutorials", x, y + 6f * u, 29f * u, Tema.teks, Tema.biasa, 1)
                }
            }
            if (i == tekan) p.bulat(c, k.left, k.top, k.right, k.bottom, 5f * u, 0x33808080)
        }
    }

    private fun nota(c: Canvas, x: Float, y: Float, s: Float, w: Int) {
        val g = p.gar(w, s * 0.17f)
        c.drawArc(x - s * 0.36f, y - s * 0.06f, x + s * 0.1f, y + s * 0.40f, -90f, -270f, false, g)
        c.drawLine(x + s * 0.1f, y + s * 0.17f, x + s * 0.1f, y - s * 0.42f, g)
        c.drawArc(x + s * 0.1f, y - s * 0.72f, x + s * 0.62f, y - s * 0.14f, 180f, -85f, false, g)
    }
}
