package com.aku.launcher

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout

// Skrin utama ala X50: gambar penuh, dan sebaris kad di bawah.
@SuppressLint("ViewConstructor")
class Utama(private val act: MainActivity) : FrameLayout(act) {

    private val suhu = act.teks("--°C", 26, tebal = true)
    private val julat = act.teks("", 13, Rupa.PUDAR)
    private val ikonCuaca = act.ikon(R.drawable.ic_c_separa, 44, 0xFFF3D9A6.toInt())
    private val lagu = act.teks("Media", 16)
    private val artis = act.teks("", 12, Rupa.PUDAR)
    private val kulit = ImageView(act).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    private val main = act.ikon(R.drawable.ic_main, 28, Rupa.PUTIH, 7) { act.media.mainJeda(); postDelayed({ kemas() }, 300) }
    private val kawasan = act.teks("Maps", 16)
    private val navBiasa = act.baris(graviti = Gravity.CENTER)
    private val navJalan = act.baris()
    private val navIkon = act.ikon(R.drawable.ic_m_terus, 32, 0xFF38E0B8.toInt())
    private val navJarak = act.teks("", 20, tebal = true)
    private val solatTajuk = act.teks("", 18, tebal = true)
    private val solatInfo = act.teks("", 13, Rupa.PUDAR)

    init {
        val b = act.baris()
        fun kad(berat: Float, bila: (() -> Unit)?, isi: LinearLayout.() -> Unit) = act.baris(true, Gravity.CENTER).apply {
            background = if (bila != null) tekanan(bentuk(Rupa.KAD, 8)) else bentuk(Rupa.KAD, 8)
            ruang(16, 10)
            if (bila != null) setOnClickListener { bila() }
            isi()
            b.addView(this, lp(0, 104, berat, kiri = if (b.childCount == 0) 0 else 12))
        }

        kad(1.15f, { act.muatCuaca(true) }) {
            val a = act.baris()
            val t = act.baris(true)
            t.addView(suhu)
            t.addView(julat, lp(MUAT, MUAT, atas = 7))
            a.addView(t, lp(0, MUAT, 1f))
            a.addView(ikonCuaca)
            addView(a, lp(PENUH, MUAT))
        }
        kad(2.0f, null) {
            val a = act.baris()
            kulit.background = bentuk(Rupa.JUBIN, 5)
            kulit.clipToOutline = true
            a.addView(kulit, lp(36, 36))
            val t = act.baris(true)
            t.addView(lagu)
            t.addView(artis, lp(MUAT, MUAT, atas = 3))
            a.addView(t, lp(0, MUAT, 1f, kiri = 12))
            a.setOnClickListener { act.bukaMuzik() }
            addView(a, lp(PENUH, 40))
            val k = act.baris(graviti = Gravity.CENTER)
            for (v in listOf(
                act.ikon(R.drawable.ic_lepas, 24, Rupa.PUTIH, 8) { act.media.lepas() }, main,
                act.ikon(R.drawable.ic_depan, 24, Rupa.PUTIH, 8) { act.media.depan() },
                act.ikon(R.drawable.ic_radio, 20, Color.WHITE, 6) { act.slot("Radio", "") }.apply { background = tekanan(bentuk(0xFF8A2BE2.toInt(), 6)) }
            )) {
                k.addView(FrameLayout(act).apply { addView(v, fp(MUAT, MUAT, Gravity.CENTER)) }, lp(0, 44, 1f))
            }
            addView(k, lp(PENUH, 44))
        }
        kad(1.9f, { act.halaman(MainActivity.Halaman.PETA) }) {
            addView(kawasan, lp(PENUH, 36).apply { gravity = Gravity.CENTER_VERTICAL })
            kawasan.gravity = Gravity.CENTER_VERTICAL
            for ((i, f) in listOf<Pair<Int, () -> Unit>>(
                R.drawable.ic_rumah to { act.keTempat("rumah") }, R.drawable.ic_kerja to { act.keTempat("kerja") }, R.drawable.ic_cari to { act.cariTempat() }
            )) navBiasa.addView(FrameLayout(act).apply { addView(act.ikon(i, 26, Rupa.PUTIH, 9) { f() }, fp(MUAT, MUAT, Gravity.CENTER)) }, lp(0, 46, 1f))
            addView(navBiasa, lp(PENUH, 46))
            navJalan.addView(navIkon)
            navJalan.addView(navJarak, lp(0, MUAT, 1f, kiri = 12))
            navJalan.addView(act.ikon(R.drawable.ic_tutup, 20, Rupa.PUDAR, 10) { act.peta?.tamat() })
            navJalan.visibility = View.GONE
            addView(navJalan, lp(PENUH, 46))
        }
        kad(1.35f, { act.halaman(MainActivity.Halaman.SOLAT) }) {
            val a = act.baris()
            a.addView(act.ikon(R.drawable.ic_masjid, 30, 0xFF38C99A.toInt()))
            val t = act.baris(true)
            t.addView(solatTajuk)
            t.addView(solatInfo, lp(MUAT, MUAT, atas = 7))
            a.addView(t, lp(0, MUAT, 1f, kiri = 12))
            addView(a, lp(PENUH, MUAT))
        }
        kad(1.45f, null) {
            val a = act.baris()
            a.addView(act.teks("Phone Link", 16, 0xFF3D86FF.toInt(), true, 2), lp(0, MUAT, 1f))
            for ((i, w, n) in listOf(Triple(R.drawable.ic_epal, 0xFF59616E.toInt(), "CarPlay"), Triple(R.drawable.ic_android, 0xFFE9ECF1.toInt(), "Android Auto")))
                a.addView(act.ikon(i, 24, if (n == "CarPlay") Color.WHITE else 0xFF20242C.toInt(), 9) { act.slot(n, "") }.apply {
                    background = tekanan(bentuk(w, 6))
                    contentDescription = n
                    (layoutParams as LinearLayout.LayoutParams).leftMargin = 10.px
                })
            addView(a, lp(PENUH, MUAT))
        }
        addView(b, fp(PENUH, MUAT, Gravity.BOTTOM, kiri = 22, kanan = 22, bawah = 16))
    }

    fun kemas() {
        val c = act.cuaca
        if (c != null) {
            suhu.text = "${c.suhu}°C"
            julat.text = "${c.maks}°/${c.min}°"
            val (i, w) = when {
                c.kod in 95..99 -> R.drawable.ic_c_kilat to 0xFFE9C46A.toInt()
                c.kod in 51..82 -> R.drawable.ic_c_hujan to 0xFF8DBBEF.toInt()
                c.kod in 45..48 -> R.drawable.ic_c_kabus to 0xFFC2C9D4.toInt()
                c.kod == 3 -> R.drawable.ic_c_awan to 0xFFD5DAE3.toInt()
                !c.siang -> R.drawable.ic_c_malam to 0xFFCBD3F0.toInt()
                c.kod == 0 -> R.drawable.ic_c_cerah to 0xFFFFC24D.toInt()
                else -> R.drawable.ic_c_separa to 0xFFF3D9A6.toInt()
            }
            ikonCuaca.setImageResource(i)
            ikonCuaca.setColorFilter(w)
        }
        val m = act.media
        lagu.text = m.tajuk ?: if (m.izin) "No media playing" else "Tekan untuk papar lagu"
        artis.text = m.artis ?: ""
        artis.visibility = if (m.artis.isNullOrBlank()) View.GONE else View.VISIBLE
        val g = m.gambar
        if (g != null) {
            kulit.clearColorFilter()
            kulit.setPadding(0, 0, 0, 0)
            kulit.setImageBitmap(g)
        } else {
            kulit.setImageResource(R.drawable.ic_muzik)
            kulit.setColorFilter(Rupa.PUDAR)
            kulit.ruang(8)
        }
        main.setImageResource(if (m.main) R.drawable.ic_jeda else R.drawable.ic_main)
        val n = act.peta?.nav
        navBiasa.visibility = if (n == null) View.VISIBLE else View.GONE
        navJalan.visibility = if (n == null) View.GONE else View.VISIBLE
        kawasan.text = if (n != null) Arahan.jalan(n.seterusnya) else act.namaKawasan ?: "Maps"
        if (n != null) {
            navIkon.setImageResource(Arahan.ikon(n.seterusnya))
            navJarak.text = Geo.teks(n.keSeterusnya)
        }
        solatTajuk.text = act.solat.tajuk
        solatInfo.text = act.solat.info
    }
}
