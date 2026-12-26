package com.aku.launcher

import java.util.Calendar

// Latar jalan di belakang kereta. Nilai ialah 13 warna uS dalam assets/kereta/umum.glsl (linear).
// tools/jazz3d/lihat.js membaca jadual ini juga untuk pratonton.
enum class Suasana(val nama: String, val malam: Boolean, vararg w: Double) {
    FAJAR("Dawn", false,
        0.62, 0.30, 0.20,   0.22, 0.15, 0.24,   0.035, 0.055, 0.15,   0.80, 0.45, 0.24,   0.26, 0.10, 0.10,   0.09, 0.06, 0.11,   0.035, 0.026, 0.055,
        0.62, 0.42, 0.34,   0.27, 0.26, 0.36,   0.08, 0.065, 0.085,   0.42, 0.40, 1.00,   0.040, 0.038, 0.052,   0.42, 0.36, 0.36),
    SIANG("Day", false,
        0.36, 0.52, 0.68,   0.09, 0.22, 0.48,   0.018, 0.075, 0.26,   0.22, 0.20, 0.16,   0.34, 0.34, 0.33,   0.055, 0.13, 0.085,   0.085, 0.135, 0.20,
        0.74, 0.70, 0.62,   0.34, 0.39, 0.47,   0.11, 0.115, 0.12,   0.45, 0.85, 0.35,   0.060, 0.063, 0.070,   0.72, 0.72, 0.70),
    SENJA("Sunset", false,
        0.52, 0.13, 0.055,   0.17, 0.035, 0.06,   0.018, 0.014, 0.045,   1.00, 0.42, 0.13,   0.42, 0.10, 0.05,   0.07, 0.018, 0.028,   0.016, 0.008, 0.014,
        0.85, 0.36, 0.17,   0.24, 0.17, 0.24,   0.07, 0.04, 0.045,   0.42, 0.35, 1.00,   0.020, 0.018, 0.024,   0.30, 0.21, 0.18),
    MALAM("Night", true,
        0.050, 0.060, 0.125,   0.014, 0.022, 0.060,   0.0035, 0.006, 0.020,   0.06, 0.07, 0.12,   0.018, 0.022, 0.040,   0.007, 0.010, 0.022,   0.004, 0.005, 0.011,
        0.34, 0.38, 0.50,   0.155, 0.175, 0.26,   0.030, 0.034, 0.055,   -0.75, 0.65, 0.10,   0.011, 0.012, 0.018,   0.20, 0.21, 0.25);

    val warna = FloatArray(w.size) { w[it].toFloat() }

    companion object {
        // Pilihan "latar": nama suasana, atau AUTO ikut waktu
        fun pilih(kunci: String?): Suasana = entries.firstOrNull { it.name == kunci } ?: if (kunci == AUTO) ikutWaktu() else SENJA

        fun ikutWaktu(minit: Int = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }) = when (minit) {
            in 6 * 60 until 7 * 60 + 30 -> FAJAR
            in 7 * 60 + 30 until 18 * 60 + 15 -> SIANG
            in 18 * 60 + 15 until 19 * 60 + 40 -> SENJA
            else -> MALAM
        }

        const val AUTO = "AUTO"
    }
}
