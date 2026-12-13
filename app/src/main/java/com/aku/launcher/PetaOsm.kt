package com.aku.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.LruCache
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

// Peta OpenStreetMap ringkas, terus dari pelayan rasmi OpenStreetMap
// (tiada API key). Waktu gelap, peta dimalapkan supaya tak silau.
// Tile disimpan dalam memori dan cakera supaya kurang guna internet.
class PetaOsm(ctx: Context, private val bilaSiap: () -> Unit) {

    private val folder = File(ctx.cacheDir, "peta").apply { mkdirs() }
    private val memori = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val sedangMuat = HashSet<String>()
    private val gagal = HashMap<String, Long>()
    private val pekerja = Executors.newFixedThreadPool(2)
    private val sumber = Rect()
    private val sasaran = RectF()
    private val pilihan = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }

    private val cat = Paint(Paint.FILTER_BITMAP_FLAG)

    // kunci cache memori
    val gaya = "osm"

    // Tema gelap: malapkan dan kurangkan warna sedikit, dengan ton warna tema.
    // Tema cerah: peta asal berwarna.
    fun tetapkan(gelap: Boolean, aksen: Int) {
        if (!gelap) {
            cat.colorFilter = null
            return
        }
        val r = ((aksen shr 16) and 255) / 255f
        val gg = ((aksen shr 8) and 255) / 255f
        val b = (aksen and 255) / 255f
        val m = ColorMatrix().apply { setSaturation(0.55f) }
        val terang = 0.62f
        m.postConcat(ColorMatrix(floatArrayOf(
            terang * (0.9f + 0.2f * r), 0f, 0f, 0f, 4f * r,
            0f, terang * (0.9f + 0.2f * gg), 0f, 0f, 4f * gg,
            0f, 0f, terang * (0.9f + 0.2f * b), 0f, 4f * b,
            0f, 0f, 0f, 1f, 0f
        )))
        cat.colorFilter = ColorMatrixColorFilter(m)
    }

    companion object {
        const val TILE = 256
        private const val UA = "EmyLauncher/1.0 (Android car launcher; github.com/emylagho-wq/emy-launcher)"
        private const val TAMAT_MS = 14L * 24 * 3600 * 1000

        fun pikselX(lon: Double, z: Int): Double = (lon + 180.0) / 360.0 * (TILE shl z)

        fun pikselY(lat: Double, z: Int): Double {
            val r = Math.toRadians(lat.coerceIn(-85.0, 85.0))
            return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0 * (TILE shl z)
        }
    }

    // Ada sekurang-kurangnya satu tile dipaparkan kali terakhir?
    var adaTile = false
        private set

    init {
        // had cache cakera: buang tile paling lama bila terlalu banyak
        pekerja.execute {
            // buang cache lama dari pelayan CARTO (ada gambar "API key required")
            runCatching { File(ctx.cacheDir, "osm").deleteRecursively() }
            runCatching {
                val semua = folder.listFiles() ?: return@runCatching
                if (semua.size > 4000) semua.sortedBy { it.lastModified() }.take(semua.size - 3000).forEach { it.delete() }
            }
        }
    }

    fun tutup() = pekerja.shutdownNow()

    // Lukis peta dengan titik (lat, lon) di (px, py). Kanvas sudah diputar oleh pemanggil.
    // jejari = jarak (piksel) dari titik yang perlu diliputi.
    fun lukis(c: Canvas, lat: Double, lon: Double, z: Int, px: Float, py: Float, jejari: Float) {
        val wx = pikselX(lon, z)
        val wy = pikselY(lat, z)
        val n = 1 shl z
        val x0 = floor((wx - jejari) / TILE).toInt()
        val x1 = floor((wx + jejari) / TILE).toInt()
        val y0 = max(0, floor((wy - jejari) / TILE).toInt())
        val y1 = min(n - 1, floor((wy + jejari) / TILE).toInt())
        var ada = false
        for (ty in y0..y1) for (tx in x0..x1) {
            val txw = ((tx % n) + n) % n
            val kiri = (px + (tx * TILE - wx)).toFloat()
            val atas = (py + (ty * TILE - wy)).toFloat()
            sasaran.set(kiri, atas, kiri + TILE, atas + TILE)
            val b = ambil(z, txw, ty)
            if (b != null) {
                sumber.set(0, 0, b.width, b.height)
                c.drawBitmap(b, sumber, sasaran, cat)
                ada = true
            } else {
                // cuba guna tile zum lebih rendah yang sudah ada, dibesarkan
                val induk = if (z > 0) memori.get("$gaya/${z - 1}/${txw / 2}/${ty / 2}") else null
                if (induk != null) {
                    val h = induk.width / 2
                    val sx = (txw % 2) * h
                    val sy = (ty % 2) * h
                    sumber.set(sx, sy, sx + h, sy + h)
                    c.drawBitmap(induk, sumber, sasaran, cat)
                    ada = true
                }
            }
        }
        adaTile = ada
    }

    // Jejari yang cukup untuk tutup segi empat w x h walau diputar
    fun jejariUntuk(w: Float, h: Float, px: Float, py: Float): Float {
        val dx = max(px, w - px)
        val dy = max(py, h - py)
        return sqrt(dx * dx + dy * dy) + 4f
    }

    private fun ambil(z: Int, x: Int, y: Int): Bitmap? {
        val g = gaya
        val kunci = "$g/$z/$x/$y"
        memori.get(kunci)?.let { return it }
        synchronized(sedangMuat) {
            if (kunci in sedangMuat) return null
            val g = gagal[kunci]
            if (g != null && System.currentTimeMillis() - g < 30_000L) return null
            sedangMuat.add(kunci)
        }
        runCatching {
            pekerja.execute {
                val b = runCatching { muat(g, z, x, y) }.getOrNull()
                synchronized(sedangMuat) {
                    sedangMuat.remove(kunci)
                    if (b == null) gagal[kunci] = System.currentTimeMillis() else gagal.remove(kunci)
                }
                if (b != null && kunci.startsWith(gaya)) {
                    memori.put(kunci, b)
                    bilaSiap()
                }
            }
        }
        return null
    }

    private fun muat(g: String, z: Int, x: Int, y: Int): Bitmap? {
        val fail = File(folder, "$z-$x-$y.png")
        val lama = if (fail.exists()) BitmapFactory.decodeFile(fail.path, pilihan) else null
        if (lama != null && System.currentTimeMillis() - fail.lastModified() < TAMAT_MS) return lama
        val dariNet = runCatching {
            val c = URL("https://tile.openstreetmap.org/$z/$x/$y.png").openConnection() as HttpURLConnection
            c.setRequestProperty("User-Agent", UA)
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            try {
                if (c.responseCode != 200) return@runCatching null
                if (c.contentType?.startsWith("image/") != true) return@runCatching null
                val data = c.inputStream.use { it.readBytes() }
                val b = BitmapFactory.decodeByteArray(data, 0, data.size, pilihan) ?: return@runCatching null
                runCatching { fail.writeBytes(data) }
                b
            } finally {
                c.disconnect()
            }
        }.getOrNull()
        return dariNet ?: lama
    }
}
