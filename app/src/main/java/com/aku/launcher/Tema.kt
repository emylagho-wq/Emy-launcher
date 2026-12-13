package com.aku.launcher

import android.graphics.Color
import android.graphics.Typeface

// Warna untuk satu tema: warna aksen + cerah/gelap
class Palet(val aksen: Int, val gelap: Boolean) {

    val aksenGelap = campur(aksen, 0x000000, 0.35f)
    val aksenCerah = campur(aksen, 0xFFFFFF, 0.35f)

    // latar belakang (kecerunan jejari)
    val latar1: Int
    val latar2: Int
    val latar3: Int

    // panel widget (ada alpha)
    val panel1: Int
    val panel2: Int
    val garisPanel: Int
    val sisi: Int

    // teks
    val teks: Int
    val teks2: Int
    val teks3: Int

    val trek: Int
    val sorot: Int
    val kad1: Int
    val kad2: Int
    val kad3: Int
    val bayang: Int

    init {
        if (gelap) {
            latar1 = campur(aksen, 0x000000, 0.45f)
            latar2 = campur(aksen, 0x050506, 0.78f)
            latar3 = campur(aksen, 0x050506, 0.94f)
            panel1 = alpha(campur(aksen, 0x0C0C0E, 0.72f), 0.88f)
            panel2 = alpha(campur(aksen, 0x0A0A0C, 0.9f), 0.92f)
            garisPanel = alpha(aksenCerah, 0.16f)
            sisi = alpha(campur(aksen, 0x08080A, 0.9f), 0.8f)
            teks = Color.WHITE
            teks2 = alpha(0xFFFFFF, 0.65f)
            teks3 = alpha(0xFFFFFF, 0.4f)
            trek = alpha(0xFFFFFF, 0.1f)
            sorot = alpha(0xFFFFFF, 0.08f)
            kad1 = campur(aksen, 0x101012, 0.78f)
            kad2 = campur(aksen, 0x0C0C0E, 0.85f)
            kad3 = campur(aksen, 0x08080A, 0.9f)
            bayang = alpha(0x000000, 0.22f)
        } else {
            latar1 = campur(aksen, 0xFFFFFF, 0.7f)
            latar2 = campur(aksen, 0xF5F5F7, 0.9f)
            latar3 = campur(aksen, 0xEDEDF0, 0.95f)
            panel1 = alpha(0xFFFFFF, 0.9f)
            panel2 = alpha(campur(aksen, 0xFFFFFF, 0.94f), 0.9f)
            garisPanel = alpha(0x000000, 0.07f)
            sisi = alpha(0xFFFFFF, 0.85f)
            teks = rgb(0x15151A)
            teks2 = rgb(0x5B5B66)
            teks3 = rgb(0x9A9AA5)
            trek = alpha(0x000000, 0.08f)
            sorot = alpha(0x000000, 0.06f)
            kad1 = rgb(0xFFFFFF)
            kad2 = rgb(0xF6F6F8)
            kad3 = rgb(0xEDEDF1)
            bayang = alpha(0x000000, 0.06f)
        }
    }

    companion object {
        fun rgb(hex: Int): Int = hex or (0xFF shl 24)

        fun alpha(hex: Int, a: Float): Int {
            val al = (a * 255f + 0.5f).toInt().coerceIn(0, 255)
            return (hex and 0xFFFFFF) or (al shl 24)
        }

        fun campur(a: Int, b: Int, t: Float): Int {
            val r = ((a shr 16 and 255) * (1 - t) + (b shr 16 and 255) * t).toInt()
            val g = ((a shr 8 and 255) * (1 - t) + (b shr 8 and 255) * t).toInt()
            val bl = ((a and 255) * (1 - t) + (b and 255) * t).toInt()
            return Color.rgb(r, g, bl)
        }
    }
}

object Tema {
    // nama (BM, EN), warna
    val WARNA = listOf(
        Triple("Merah", "Red", 0xFF2D2D),
        Triple("Biru", "Blue", 0x3B82F6),
        Triple("Hijau", "Green", 0x22C55E),
        Triple("Ungu", "Purple", 0x8B5CF6),
        Triple("Oren", "Orange", 0xF97316),
        Triple("Merah jambu", "Pink", 0xEC4899),
        Triple("Teal", "Teal", 0x14B8A6),
        Triple("Emas", "Gold", 0xEAB308),
        Triple("Biru langit", "Sky", 0x0EA5E9),
        Triple("Kelabu", "Graphite", 0x94A3B8)
    )

    // nama, keluarga fon sistem
    val FON = listOf(
        "Standard" to "sans-serif",
        "Condensed" to "sans-serif-condensed",
        "Light" to "sans-serif-light",
        "Serif" to "serif",
        "Mono" to "monospace",
        "Casual" to "casual"
    )

    fun warna(i: Int): Int = WARNA.getOrElse(i) { WARNA[0] }.third

    fun fon(i: Int, tebal: Boolean): Typeface {
        val k = FON.getOrElse(i) { FON[0] }.second
        return when {
            tebal && k == "sans-serif-light" -> Typeface.create("sans-serif", Typeface.BOLD)
            tebal -> Typeface.create(k, Typeface.BOLD)
            k == "sans-serif" -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            else -> Typeface.create(k, Typeface.NORMAL)
        }
    }
}
