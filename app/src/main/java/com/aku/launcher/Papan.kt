package com.aku.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout

// Papan kekunci kecil dalam app. Papan kekunci player tak boleh dikecilkan dan pada
// sesetengah player tak boleh disorok, jadi kotak carian peta tak menggunakannya.
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Papan(ctx: Context, private val medan: EditText, cari: () -> Unit, sorok: () -> Unit) : LinearLayout(ctx) {
    private val ulang = object : Runnable {
        override fun run() {
            padam()
            postDelayed(this, 60)
        }
    }

    init {
        orientation = VERTICAL
        background = bentuk(0xF50F131A.toInt(), 12)
        isClickable = true
        ruang(8, 6)
        for (h in listOf("1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm")) {
            val b = barisan()
            if (h[0] == 'a') b.addView(View(ctx), lp(0, 1, 0.5f))
            if (h[0] == 'z') ikonKekunci(b, R.drawable.ic_bawah, "Sorok papan kekunci", 1.5f) { sorok() }
            for (c in h) huruf(b, c.toString(), 1f) { taip(c.toString()) }
            if (h[0] == 'a') b.addView(View(ctx), lp(0, 1, 0.5f))
            if (h[0] == 'z') ikonKekunci(b, R.drawable.ic_padam_huruf, "Padam", 1.5f) { padam() }.setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> postDelayed(ulang, 450)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(ulang)
                }
                v.onTouchEvent(e)
            }
        }
        val b = barisan()
        huruf(b, "-", 1f) { taip("-") }
        huruf(b, "/", 1f) { taip("/") }
        huruf(b, "Space", 5f) { taip(" ") }
        huruf(b, ",", 1f) { taip(",") }
        huruf(b, "Search", 2f, 0xFF1E78F0.toInt()) { cari() }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(ulang)
        super.onDetachedFromWindow()
    }

    private fun barisan() = context.baris(graviti = Gravity.CENTER).also { addView(it, lp(PENUH, 0, 1f)) }

    private fun pasang(b: LinearLayout, v: View, berat: Float, warna: Int, bila: () -> Unit): View {
        v.background = tekanan(bentuk(warna, 7))
        v.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            bila()
        }
        b.addView(v, lp(0, PENUH, berat, 3, 3, 3, 3))
        return v
    }

    private fun huruf(b: LinearLayout, s: String, berat: Float, warna: Int = 0xFF232C39.toInt(), bila: () -> Unit) =
        pasang(b, context.teks(s, if (s.length > 1) 17 else 21).apply { gravity = Gravity.CENTER }, berat, warna, bila)

    private fun ikonKekunci(b: LinearLayout, res: Int, nama: String, berat: Float, bila: () -> Unit) =
        pasang(b, context.ikon(res, 24, ruang = 8).apply { contentDescription = nama }, berat, 0xFF161D27.toInt(), bila)

    private fun taip(s: String) {
        val a = medan.selectionStart.coerceAtLeast(0)
        val z = medan.selectionEnd.coerceAtLeast(0)
        medan.text.replace(minOf(a, z), maxOf(a, z), s)
    }

    private fun padam() {
        val a = medan.selectionStart
        val z = medan.selectionEnd
        if (a != z) medan.text.delete(minOf(a, z), maxOf(a, z)) else if (a > 0) medan.text.delete(a - 1, a)
    }
}
