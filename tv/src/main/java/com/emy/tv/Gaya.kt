package com.emy.tv

import android.content.Context
import android.graphics.Typeface
import java.util.Locale

// Bahasa paparan: 0 = Bahasa Melayu, 1 = English
object B {
    var en = false
    fun t(ms: String, en: String) = if (this.en) en else ms
    val locale: Locale get() = if (en) Locale.ENGLISH else Locale("ms", "MY")
}

// Font yang boleh dipilih. Semua font dibundel ialah lesen SIL Open Font License
// (lihat assets/fonts/*-OFL.txt). Indeks 0 = font sistem.
object Huruf {
    class Jenis(val id: String?, val nama: String, val namaEn: String)

    val SENARAI = listOf(
        Jenis(null, "Biasa (sistem)", "System"),
        Jenis("pixelify", "Pixel", "Pixel"),
        Jenis("arked", "Arked retro", "Retro arcade"),
        Jenis("terminal", "Terminal", "Terminal"),
        Jenis("silkscreen", "Silkscreen", "Silkscreen"),
        Jenis("poppins", "Moden", "Modern"),
        Jenis("nunito", "Bulat", "Rounded"),
        Jenis("comfortaa", "Comel", "Cute"),
        Jenis("playfair", "Klasik", "Classic"),
        Jenis("pacifico", "Tulisan tangan", "Handwriting"),
    )

    var pilih = 1
        private set
    private val cache = HashMap<String, Typeface>()
    private var ctx: Context? = null

    fun muat(c: Context) { ctx = c.applicationContext }

    fun tetapkan(i: Int) { pilih = i.coerceIn(0, SENARAI.size - 1) }

    fun nama(i: Int) = SENARAI[i].let { if (B.en) it.namaEn else it.nama }

    /** Typeface untuk font ke-i dan berat (0 nipis, 1 sedang, 2 tebal). */
    fun ambil(i: Int, berat: Int): Typeface {
        val id = SENARAI.getOrNull(i)?.id
        if (id != null) {
            val kunci = "$id-$berat"
            cache[kunci]?.let { return it }
            val c = ctx
            if (c != null) {
                runCatching { Typeface.createFromAsset(c.assets, "fonts/$kunci.ttf") }.getOrNull()?.let {
                    cache[kunci] = it
                    return it
                }
            }
        }
        return when (berat) {
            0 -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            1 -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            else -> Typeface.create("sans-serif", Typeface.BOLD)
        }
    }

    fun nipis() = ambil(pilih, 0)
    fun biasa() = ambil(pilih, 0).let { if (SENARAI[pilih].id == null) Typeface.create("sans-serif", Typeface.NORMAL) else it }
    fun sedang() = ambil(pilih, 1)
    fun tebal() = ambil(pilih, 2)
}
