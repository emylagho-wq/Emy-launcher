package com.emy.tv

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.min

// Tayangan gambar screensaver: pemandangan Emy (dilukis sendiri) atau gambar pengguna
// dari folder Pictures / pendrive. Gambar dimuat di benang latar, satu atau dua pada satu masa.
class Galeri(private val ctx: Context) {
    private val kerja = Executors.newSingleThreadExecutor()
    private val siap = ConcurrentHashMap<Int, Bitmap>()
    private val diminta = HashSet<Int>()
    private val pemandangan = arrayOfNulls<Bitmap>(Pemandangan.BILANGAN)
    @Volatile private var sumber: List<Any> = emptyList()
    @Volatile private var giliran = 0
    private var mulaMs = 0L
    private val pLukis = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val src = Rect()
    private val dst = RectF()

    fun mula(gambarSaya: Boolean) {
        val gen = ++giliran
        siap.clear()
        diminta.clear()
        sumber = emptyList()
        mulaMs = SystemClock.uptimeMillis()
        diminta.add(0); diminta.add(1)
        kerja.execute {
            val uri = if (gambarSaya) runCatching { cariGambar(ctx) }.getOrDefault(emptyList()).shuffled() else emptyList()
            if (gen != giliran) return@execute
            sumber = if (uri.isNotEmpty()) uri else (0 until Pemandangan.BILANGAN).shuffled()
            muat(0, gen)
            muat(1, gen)
        }
    }

    fun henti() {
        giliran++
        siap.clear()
        diminta.clear()
    }

    private fun minta(slot: Int) {
        if (!diminta.add(slot)) return
        val gen = giliran
        kerja.execute { muat(slot, gen) }
    }

    private fun muat(slot: Int, gen: Int) {
        val s = sumber
        if (s.isEmpty() || gen != giliran || siap.containsKey(slot)) return
        val b = when (val item = s[slot % s.size]) {
            is Int -> pemandangan[item] ?: runCatching { Pemandangan.buat(item) }.getOrNull()?.also { pemandangan[item] = it }
            is Uri -> runCatching { baca(item) }.getOrNull()
            else -> null
        }
        if (b != null && gen == giliran) siap[slot] = b
        // Buang gambar lama supaya memori tak penuh
        for (k in siap.keys) if (k < slot - 2) siap.remove(k)
    }

    /** Lukis gambar semasa (dan pudar ke gambar seterusnya). Pulangkan false jika belum ada gambar. */
    fun lukis(c: Canvas, kini: Long): Boolean {
        val dalam = kini - mulaMs
        val slot = (dalam / SLOT).toInt()
        val f = (dalam % SLOT) / SLOT.toFloat()
        minta(slot + 1)
        val semasa = siap[slot] ?: siap.keys.filter { it < slot }.maxOrNull()?.let { siap[it] } ?: return false
        kenBurns(c, semasa, slot, f, 255)
        val pudar = ((f - (1f - PUDAR / SLOT)) / (PUDAR / SLOT)).coerceIn(0f, 1f)
        if (pudar > 0f) siap[slot + 1]?.let { kenBurns(c, it, slot + 1, 0f, (255 * pudar).toInt()) }
        return true
    }

    // Zum dan anjak perlahan, macam kamera filem
    private fun kenBurns(c: Canvas, b: Bitmap, slot: Int, f: Float, alpha: Int) {
        val nisbah = LEBAR / TINGGI
        val bw = b.width.toFloat()
        val bh = b.height.toFloat()
        if (bw / bh > nisbah) {
            val w = bh * nisbah
            src.set(((bw - w) / 2).toInt(), 0, ((bw + w) / 2).toInt(), bh.toInt())
        } else {
            val h = bw / nisbah
            src.set(0, ((bh - h) / 2).toInt(), bw.toInt(), ((bh + h) / 2).toInt())
        }
        val z = 1.04f + 0.08f * f
        val arah = if (slot % 2 == 0) 1f else -1f
        val dx = (f - 0.5f) * 50f * arah
        val w = LEBAR * z
        val h = TINGGI * z
        dst.set((LEBAR - w) / 2 + dx, (TINGGI - h) / 2, (LEBAR + w) / 2 + dx, (TINGGI + h) / 2)
        pLukis.alpha = alpha
        c.drawBitmap(b, src, dst, pLukis)
    }

    companion object {
        const val SLOT = 40_000L
        const val PUDAR = 2_500f

        fun cariGambar(ctx: Context): List<Uri> {
            val hasil = ArrayList<Uri>()
            val jilid: Collection<String> =
                if (Build.VERSION.SDK_INT >= 29) MediaStore.getExternalVolumeNames(ctx) else listOf("external")
            for (v in jilid) {
                val asas = if (Build.VERSION.SDK_INT >= 29) MediaStore.Images.Media.getContentUri(v)
                else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                runCatching {
                    ctx.contentResolver.query(asas, arrayOf(MediaStore.Images.Media._ID,
                        MediaStore.Images.Media.WIDTH, MediaStore.Images.Media.HEIGHT), null, null, null)?.use { k ->
                        while (k.moveToNext()) {
                            // Abaikan gambar kecil (ikon, thumbnail)
                            val w = k.getInt(1)
                            val h = k.getInt(2)
                            if (w in 1 until 800 && h in 1 until 800) continue
                            hasil.add(ContentUris.withAppendedId(asas, k.getLong(0)))
                        }
                    }
                }
            }
            return hasil
        }
    }

    private fun baca(uri: Uri): Bitmap? {
        val cr = ctx.contentResolver
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var sampel = 1
        while (min(o.outWidth, o.outHeight) / (sampel * 2) >= 1080) sampel *= 2
        val b = cr.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sampel })
        } ?: return null
        val putar = runCatching {
            cr.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
        }.getOrNull() ?: 0f
        if (putar == 0f) return b
        val m = Matrix().apply { postRotate(putar) }
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true).also { if (it !== b) b.recycle() }
    }
}
