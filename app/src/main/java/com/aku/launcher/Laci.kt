package com.aku.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// Ikon lukisan sebagai Drawable, dengan latar bulat bucu kalau ada.
class IkonLukis(private val i: Ikon, private val w: Int, private val latar: Int = 0) : Drawable() {
    private val p = Pena()
    override fun draw(c: Canvas) {
        val b = bounds
        val s = minOf(b.width(), b.height()).toFloat()
        val x = b.exactCenterX()
        val y = b.exactCenterY()
        if (latar != 0) p.bulat(c, x - s * 0.46f, y - s * 0.46f, x + s * 0.46f, y + s * 0.46f, s * 0.2f, latar)
        p.ikon(c, i, x, y, if (latar != 0) s * 0.62f else s * 0.9f, w)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

class AppLaci(val nama: String, val pakej: String, val ikon: () -> Drawable)

// Laci app hitam: baris tetapan pantas di atas, grid 7 lajur di bawah.
class Laci(ctx: Context, private val u: Float) : LinearLayout(ctx) {

    var bilaApp: (AppLaci) -> Unit = {}
    var bilaLama: (AppLaci) -> Unit = {}
    var bilaUbah: () -> Unit = {}
    var apps: List<AppLaci> = emptyList()
        set(v) { field = v; penyesuai.notifyDataSetChanged() }
    private var ubah = false
    private val pil: TextView
    private val baris: LinearLayout
    private val cache = HashMap<String, Drawable>()

    private fun px(v: Float) = (v * u).toInt()

    private fun label(s: String) = TextView(context).apply {
        text = s
        setTextColor(0xFFC9CACD.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_PX, 12.5f * u)
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
    }

    private fun sel(saiz: Float, teks: String): LinearLayout = LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addView(ImageView(context), LayoutParams(px(saiz), px(saiz)))
        addView(label(teks), LayoutParams(-1, -2).apply { topMargin = px(7f) })
    }

    private val penyesuai = object : BaseAdapter() {
        override fun getCount() = apps.size
        override fun getItem(i: Int) = apps[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, lama: View?, induk: ViewGroup): View {
            val v = (lama as? LinearLayout) ?: sel(42f, "").apply { setPadding(px(3f), px(11f), px(3f), px(11f)) }
            val a = apps[i]
            (v.getChildAt(0) as ImageView).setImageDrawable(cache.getOrPut(a.pakej) { a.ikon() })
            (v.getChildAt(1) as TextView).text = a.nama
            return v
        }
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        pil = label("Customize").apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 13.5f * u)
            typeface = Tema.sedang
            background = GradientDrawable().apply { setColor(0xFF17181A.toInt()); cornerRadius = 5f * u }
            setPadding(px(26f), px(8f), px(26f), px(8f))
            setOnClickListener { setUbah(!ubah) }
        }
        addView(pil, LayoutParams(-2, -2).apply { bottomMargin = px(7f) })
        val badan = LinearLayout(context).apply {
            orientation = VERTICAL
            background = GradientDrawable().apply { setColor(0xFF070709.toInt()); cornerRadius = 8f * u }
            setPadding(px(18f), px(16f), px(18f), px(6f))
            isClickable = true
        }
        addView(badan, LayoutParams(-1, 0, 1f))
        baris = LinearLayout(context)
        badan.addView(baris, LayoutParams(-1, -2))
        badan.addView(View(context).apply { setBackgroundColor(0xFF2A2B2F.toInt()) }, LayoutParams(-1, maxOf(1, px(1f))).apply {
            topMargin = px(13f)
            bottomMargin = px(4f)
        })
        badan.addView(GridView(context).apply {
            numColumns = 7
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            isVerticalScrollBarEnabled = false
            overScrollMode = OVER_SCROLL_NEVER
            adapter = penyesuai
            setOnItemClickListener { _, _, i, _ -> if (ubah) bilaLama(apps[i]) else bilaApp(apps[i]) }
            setOnItemLongClickListener { _, _, i, _ -> bilaLama(apps[i]); true }
        }, LayoutParams(-1, 0, 1f))
    }

    fun pantas(senarai: List<Triple<Ikon, String, () -> Unit>>) {
        baris.removeAllViews()
        for ((i, n, b) in senarai) {
            val v = sel(26f, n)
            (v.getChildAt(0) as ImageView).setImageDrawable(IkonLukis(i, 0xFFE4E5E7.toInt()))
            v.setOnClickListener { b() }
            baris.addView(v, LayoutParams(0, -2, 1f))
        }
    }

    // Mod ubah: tekan app untuk letak di dok
    fun setUbah(v: Boolean) {
        ubah = v
        pil.text = if (v) "Pilih app untuk dok  ·  Selesai" else "Customize"
        (pil.background as GradientDrawable).setColor(if (v) 0xFF2F6BFF.toInt() else 0xFF17181A.toInt())
    }
}
