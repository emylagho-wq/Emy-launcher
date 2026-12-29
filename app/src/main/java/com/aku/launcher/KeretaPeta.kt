package com.aku.launcher

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.util.LruCache
import android.widget.ImageView
import kotlin.math.roundToInt

// Kereta 3D pada peta: gambar dari 36 arah (tools/kereta/sprite.py), dicat dengan warna pilihan pengguna
class KeretaPeta(private val act: Activity) {
    private val simpanan = LruCache<String, Bitmap>(16)
    private var kini = ""

    // Pasang gambar untuk arah 'sudut' (darjah dari arah pandangan). Pulangkan baki putaran untuk View.
    fun pilih(v: ImageView, sudut: Double, atas: Boolean): Float {
        val s = ((sudut % 360) + 360) % 360
        val i = (s / 10).roundToInt() % 36
        val cat = act.simpan().getInt("cat", Kawalan.CAT[0].second)
        val fail = if (atas) "atas" else "%02d".format((36 - i) % 36)
        val k = "$fail $cat"
        if (k != kini) {
            (simpanan[k] ?: lukis(fail, cat)?.also { simpanan.put(k, it) })?.let { v.setImageBitmap(it) }
            kini = k
        }
        return if (atas) s.toFloat() else Geo.beza(i * 10.0, s).toFloat()
    }

    private fun lukis(fail: String, cat: Int): Bitmap? = runCatching {
        val g = act.assets.open("peta-kereta/$fail.webp").use { BitmapFactory.decodeStream(it) }
        val n = g.height
        val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        val ke = Rect(0, 0, n, n)
        c.drawBitmap(g, Rect(0, 0, n, n), ke, p)
        p.colorFilter = PorterDuffColorFilter(cat or 0xFF000000.toInt(), PorterDuff.Mode.SRC_IN)
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
        c.drawBitmap(g, Rect(n, 0, 2 * n, n), ke, p)
        // bayang lembut di bawah kereta
        p.colorFilter = null
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OVER)
        val m = n / 2f
        p.shader = RadialGradient(m, m, n * 0.44f, intArrayOf(0x80000000.toInt(), 0x40000000, 0), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.save()
        if (fail != "atas") c.scale(1f, 0.72f, m, m)
        c.drawCircle(m, m, n * 0.44f, p)
        c.restore()
        b
    }.onFailure { android.util.Log.w("KeretaPeta", fail, it) }.getOrNull()
}
