package com.aku.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.media.audiofx.Equalizer
import android.util.TypedValue
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

// Equalizer ringkas untuk semua audio (sesi 0).
// Sesetengah player kereta ada DSP sendiri dan mungkin tak ikut equalizer ini.
object Ekualiser {

    private var eq: Equalizer? = null

    // nama (BM, EN), aras relatif -1..1 untuk 5 jalur (rendah -> tinggi)
    private val PRASET = listOf(
        Triple("Rata", "Flat", floatArrayOf(0f, 0f, 0f, 0f, 0f)),
        Triple("Bass", "Bass", floatArrayOf(0.7f, 0.45f, 0f, 0f, 0.1f)),
        Triple("Vokal", "Vocal", floatArrayOf(-0.2f, 0.1f, 0.55f, 0.4f, 0.1f)),
        Triple("Rock", "Rock", floatArrayOf(0.5f, 0.25f, -0.15f, 0.3f, 0.5f)),
        Triple("Pop", "Pop", floatArrayOf(-0.1f, 0.3f, 0.5f, 0.3f, -0.1f)),
        Triple("Treble", "Treble", floatArrayOf(0f, 0f, 0.1f, 0.45f, 0.7f))
    )

    private fun buat(): Equalizer? {
        eq?.let { return it }
        eq = runCatching { Equalizer(0, 0) }.getOrNull()
        return eq
    }

    // panggil semasa launcher bermula
    fun mula(ctx: Context) {
        val t = Tetapan(ctx)
        if (!t.eqAktif) return
        val e = buat() ?: return
        runCatching {
            terap(e, t.eqAras)
            e.enabled = true
        }
    }

    private fun terap(e: Equalizer, aras: String) {
        val nilai = aras.split(",").mapNotNull { it.toShortOrNull() }
        val n = e.numberOfBands.toInt()
        if (nilai.size != n) return
        for (i in 0 until n) e.setBandLevel(i.toShort(), nilai[i])
    }

    private fun simpan(ctx: Context, e: Equalizer) {
        val n = e.numberOfBands.toInt()
        Tetapan(ctx).eqAras = (0 until n).joinToString(",") { e.getBandLevel(it.toShort()).toString() }
    }

    fun dialog(act: Activity) {
        val e = buat()
        if (e == null) {
            Toast.makeText(act, tr("Equalizer tidak disokong pada player ini", "Equalizer not supported on this device"), Toast.LENGTH_LONG).show()
            return
        }
        val t = Tetapan(act)
        val p = Palet(Tema.warna(t.warna), t.gelap)
        fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, act.resources.displayMetrics).toInt()

        val akar = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22f), dp(18f), dp(22f), dp(8f))
            background = GradientDrawable().apply { setColor(p.kad1); cornerRadius = dp(18f).toFloat() }
        }
        val baris = LinearLayout(act).apply { gravity = Gravity.CENTER_VERTICAL }
        baris.addView(TextView(act).apply {
            text = "Equalizer"
            setTextColor(p.teks)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Tema.fon(t.fon, true)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        val suis = Switch(act).apply { isChecked = t.eqAktif }
        baris.addView(suis)
        akar.addView(baris)

        val n = e.numberOfBands.toInt()
        val jarak = runCatching { e.bandLevelRange }.getOrNull() ?: shortArrayOf(-1500, 1500)
        val min = jarak[0].toInt()
        val maks = jarak[1].toInt()
        val bar = ArrayList<SeekBar>()

        // praset
        val skrol = HorizontalScrollView(act).apply { isHorizontalScrollBarEnabled = false }
        val cip = LinearLayout(act)
        for (pr in PRASET) {
            cip.addView(TextView(act).apply {
                text = tr(pr.first, pr.second)
                setTextColor(p.teks)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(14f), dp(7f), dp(14f), dp(7f))
                background = GradientDrawable().apply { setColor(p.trek); cornerRadius = dp(16f).toFloat() }
                setOnClickListener {
                    for (i in 0 until n) {
                        val j = if (n == 1) 0f else i * 4f / (n - 1)
                        val a = pr.third[j.toInt().coerceIn(0, 4)]
                        val b = pr.third[(j.toInt() + 1).coerceIn(0, 4)]
                        val f = a + (b - a) * (j - j.toInt())
                        val v = if (f >= 0) (f * maks).toInt() else (-f * min).toInt()
                        bar.getOrNull(i)?.progress = v - min
                    }
                }
            }, LinearLayout.LayoutParams(-2, -2).apply { setMargins(0, 0, dp(8f), 0) })
        }
        skrol.addView(cip)
        akar.addView(skrol, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(12f), 0, dp(6f)) })

        for (i in 0 until n) {
            val hz = runCatching { e.getCenterFreq(i.toShort()) / 1000 }.getOrDefault(0)
            val r = LinearLayout(act).apply { gravity = Gravity.CENTER_VERTICAL }
            r.addView(TextView(act).apply {
                text = if (hz >= 1000) "${hz / 1000}k" else "$hz"
                setTextColor(p.teks2)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            }, LinearLayout.LayoutParams(dp(44f), -2))
            val sb = SeekBar(act).apply {
                max = maks - min
                progress = runCatching { e.getBandLevel(i.toShort()).toInt() }.getOrDefault(0) - min
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, v: Int, dariPengguna: Boolean) {
                        runCatching { e.setBandLevel(i.toShort(), (v + min).toShort()) }
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            bar.add(sb)
            r.addView(sb, LinearLayout.LayoutParams(0, -2, 1f))
            akar.addView(r, LinearLayout.LayoutParams(-1, -2))
        }

        suis.setOnCheckedChangeListener { _, on ->
            runCatching { e.enabled = on }
            t.eqAktif = on
        }

        val d = AlertDialog.Builder(act)
            .setView(akar)
            .setPositiveButton(tr("Siap", "Done")) { _, _ -> }
            .create()
        d.setOnDismissListener { runCatching { simpan(act, e) } }
        d.show()
        d.window?.setBackgroundDrawable(GradientDrawable().apply { setColor(p.kad1); cornerRadius = dp(18f).toFloat() })
        d.window?.setLayout(dp(420f), -2)
    }
}
