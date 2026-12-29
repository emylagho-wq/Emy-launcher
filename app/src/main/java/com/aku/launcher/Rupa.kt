package com.aku.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.min
import kotlin.math.roundToInt

// Alat bantu rupa. Reka bentuk asas 1280x720; semua ukuran diskala ikut skrin player.
object Rupa {
    var skala = 1f
    var aksen = 0xFF0A5CFF.toInt()

    const val PUTIH = 0xFFF1F3F7.toInt()
    const val PUDAR = 0xFF8C95A5.toInt()
    const val KAD = 0xD911151C.toInt()
    const val JUBIN = 0xFF1A212C.toInt()
    const val DOK = 0xFF0B0E13.toInt()

    fun kira(w: Int, h: Int) {
        skala = min(w / 1280f, h / 720f)
    }
}

val Number.px: Int get() = (toFloat() * Rupa.skala).roundToInt()

fun Context.simpan() = getSharedPreferences("jazz", Context.MODE_PRIVATE)!!
fun Context.tetapan(kunci: String, asal: Boolean) = simpan().getBoolean(kunci, asal)

fun bentuk(warna: Int, jejari: Number = 0, garis: Int = 0): GradientDrawable = GradientDrawable().apply {
    setColor(warna)
    cornerRadius = jejari.px.toFloat()
    if (garis != 0) setStroke(1.5.px.coerceAtLeast(1), garis)
}

fun tekanan(asas: GradientDrawable?): RippleDrawable =
    RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), asas, if (asas == null) bentuk(-1, 12) else null)

fun Context.teks(s: CharSequence, saiz: Number, warna: Int = Rupa.PUTIH, tebal: Boolean = false, baris: Int = 1): TextView = TextView(this).apply {
    text = s
    setTextSize(TypedValue.COMPLEX_UNIT_PX, saiz.toFloat() * Rupa.skala)
    setTextColor(warna)
    typeface = if (tebal) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.create("sans-serif", Typeface.NORMAL)
    includeFontPadding = false
    maxLines = baris
    ellipsize = TextUtils.TruncateAt.END
}

fun Context.ikon(res: Int, saiz: Number, warna: Int = Rupa.PUTIH, ruang: Number = 0, bila: ((View) -> Unit)? = null): ImageView = ImageView(this).apply {
    setImageResource(res)
    setColorFilter(warna)
    scaleType = ImageView.ScaleType.FIT_CENTER
    val r = ruang.px
    setPadding(r, r, r, r)
    layoutParams = LinearLayout.LayoutParams(saiz.px + 2 * r, saiz.px + 2 * r)
    if (bila != null) {
        background = tekanan(null)
        setOnClickListener(bila)
    }
}

fun Context.baris(tegak: Boolean = false, graviti: Int = Gravity.CENTER_VERTICAL): LinearLayout = LinearLayout(this).apply {
    orientation = if (tegak) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
    gravity = graviti
}

fun lp(w: Number, h: Number, berat: Float = 0f, kiri: Number = 0, atas: Number = 0, kanan: Number = 0, bawah: Number = 0) =
    LinearLayout.LayoutParams(ukur(w), ukur(h), berat).apply { setMargins(kiri.px, atas.px, kanan.px, bawah.px) }

fun fp(w: Number, h: Number, graviti: Int = Gravity.NO_GRAVITY, kiri: Number = 0, atas: Number = 0, kanan: Number = 0, bawah: Number = 0) =
    FrameLayout.LayoutParams(ukur(w), ukur(h), graviti).apply { setMargins(kiri.px, atas.px, kanan.px, bawah.px) }

private fun ukur(v: Number) = if (v.toFloat() < 0f) v.toInt() else v.px

const val PENUH = ViewGroup.LayoutParams.MATCH_PARENT
const val MUAT = ViewGroup.LayoutParams.WRAP_CONTENT

fun View.ruang(kiri: Number, atas: Number = kiri, kanan: Number = kiri, bawah: Number = atas) = setPadding(kiri.px, atas.px, kanan.px, bawah.px)

// Suis segi empat biru seperti skrin X50
@SuppressLint("ViewConstructor")
class Suis(ctx: Context, asal: Boolean, private val bila: (Boolean) -> Unit) : View(ctx) {
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = if (asal) 1f else 0f
    var hidup = asal
        private set

    init {
        layoutParams = lp(54, 30)
        setOnClickListener { tukar() }
    }

    fun tukar() {
        hidup = !hidup
        animate().cancel()
        val mula = t
        android.animation.ValueAnimator.ofFloat(mula, if (hidup) 1f else 0f).apply {
            duration = 160
            addUpdateListener { t = it.animatedValue as Float; invalidate() }
        }.start()
        contentDescription = if (hidup) "Hidup" else "Mati"
        bila(hidup)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = h * 0.12f
        cat.color = 0xFF39424F.toInt()
        c.drawRoundRect(0f, 0f, w, h, r, r, cat)
        cat.color = Rupa.aksen
        cat.alpha = (t * 255).toInt()
        c.drawRoundRect(0f, 0f, w, h, r, r, cat)
        val tw = w * 0.26f
        val m = h * 0.17f
        val x = m + (w - tw - 2 * m) * t
        cat.color = 0xFFF4F6FA.toInt()
        c.drawRoundRect(x, m, x + tw, h - m, r * 0.7f, r * 0.7f, cat)
        cat.color = 0xFFB8C0CC.toInt()
        for (i in 0..1) {
            val gx = x + tw * (0.38f + 0.24f * i)
            c.drawRect(gx, h * 0.38f, gx + w * 0.018f, h * 0.62f, cat)
        }
    }
}
