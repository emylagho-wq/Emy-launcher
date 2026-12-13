package com.aku.launcher

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.concurrent.thread

// Laci app: grid ikon skrin penuh dengan carian.
// Digunakan untuk buka app dan untuk pilih app bagi butang.
class LaciApp(
    private val act: Activity,
    private val tajuk: String,
    private val bukaInfo: Boolean,
    private val bila: (String) -> Unit
) {
    private class App(val nama: String, val pakej: String, val info: ResolveInfo) {
        var ikon: Drawable? = null
    }

    private val tetapan = Tetapan(act)
    private val p = Palet(Tema.warna(tetapan.warna), tetapan.gelap)
    private val tf = Tema.fon(tetapan.fon, false)
    private val tfTebal = Tema.fon(tetapan.fon, true)
    private var semua: List<App> = emptyList()
    private var tapis: List<App> = emptyList()

    private fun dp(v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, act.resources.displayMetrics).toInt()

    private fun bulat(warna: Int, r: Float, garis: Int = 0): GradientDrawable = GradientDrawable().apply {
        setColor(warna)
        cornerRadius = r
        if (garis != 0) setStroke(dp(1f), garis)
    }

    fun tunjuk() {
        val d = Dialog(act, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val akar = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Palet.alpha(p.latar3, 0.97f))
            setPadding(dp(20f), dp(16f), dp(20f), 0)
        }

        // bar atas: tajuk, carian, tutup
        val atas = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        atas.addView(TextView(act).apply {
            text = tajuk
            setTextColor(p.teks)
            typeface = tfTebal
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        }, LinearLayout.LayoutParams(-2, -2))
        val cari = EditText(act).apply {
            hint = tr("Cari app…", "Search apps…")
            setHintTextColor(p.teks3)
            setTextColor(p.teks)
            typeface = tf
            setSingleLine()
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            background = bulat(p.trek or 0x00000000, dp(22f).toFloat(), p.garisPanel)
            setPadding(dp(18f), dp(10f), dp(18f), dp(10f))
        }
        atas.addView(cari, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(20f), 0, dp(16f), 0) })
        val tutup = TextView(act).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(p.teks)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            background = bulat(p.trek, dp(22f).toFloat())
            setOnClickListener { d.dismiss() }
        }
        atas.addView(tutup, LinearLayout.LayoutParams(dp(44f), dp(44f)))
        akar.addView(atas, LinearLayout.LayoutParams(-1, -2))

        val grid = GridView(act).apply {
            numColumns = GridView.AUTO_FIT
            columnWidth = dp(104f)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            verticalSpacing = dp(14f)
            horizontalSpacing = dp(8f)
            setPadding(0, dp(18f), 0, dp(18f))
            clipToPadding = false
            selector = bulat(p.sorot, dp(16f).toFloat())
        }
        akar.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))

        val penyesuai = object : BaseAdapter() {
            override fun getCount() = tapis.size
            override fun getItem(i: Int) = tapis[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, lama: View?, induk: ViewGroup?): View {
                val v = (lama as? LinearLayout) ?: binaSel()
                val a = tapis[i]
                val img = v.findViewWithTag<ImageView>("ikon")
                val lbl = v.findViewWithTag<TextView>("nama")
                if (a.ikon == null) a.ikon = runCatching { a.info.loadIcon(act.packageManager) }.getOrNull()
                img.setImageDrawable(a.ikon)
                lbl.text = a.nama
                return v
            }
        }
        grid.adapter = penyesuai
        grid.setOnItemClickListener { _, _, i, _ ->
            val a = tapis.getOrNull(i) ?: return@setOnItemClickListener
            d.dismiss()
            bila(a.pakej)
        }
        if (bukaInfo) {
            grid.setOnItemLongClickListener { _, _, i, _ ->
                val a = tapis.getOrNull(i) ?: return@setOnItemLongClickListener false
                runCatching {
                    act.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pakej)))
                }
                true
            }
        }
        cari.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim()?.lowercase().orEmpty()
                tapis = if (q.isEmpty()) semua else semua.filter { it.nama.lowercase().contains(q) }
                penyesuai.notifyDataSetChanged()
            }
        })

        d.setContentView(akar)
        d.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
        d.show()

        thread {
            val pm = act.packageManager
            val niat = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val senarai = runCatching {
                pm.queryIntentActivities(niat, 0)
                    .filter { it.activityInfo.packageName != act.packageName }
                    .map { App(it.loadLabel(pm).toString(), it.activityInfo.packageName, it) }
                    .distinctBy { it.pakej }
                    .sortedBy { it.nama.lowercase() }
            }.getOrDefault(emptyList())
            act.runOnUiThread {
                semua = senarai
                tapis = senarai
                penyesuai.notifyDataSetChanged()
            }
        }
    }

    private fun binaSel(): LinearLayout {
        val sel = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4f), dp(8f), dp(4f), dp(8f))
        }
        val bekas = FrameLayout(act).apply {
            background = bulat(p.kad1, dp(20f).toFloat(), p.garisPanel)
            elevation = dp(2f).toFloat()
        }
        bekas.addView(ImageView(act).apply {
            tag = "ikon"
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, FrameLayout.LayoutParams(dp(50f), dp(50f), Gravity.CENTER))
        sel.addView(bekas, LinearLayout.LayoutParams(dp(68f), dp(68f)))
        sel.addView(TextView(act).apply {
            tag = "nama"
            setTextColor(p.teks)
            typeface = tf
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(8f), 0, 0)
        }, LinearLayout.LayoutParams(-1, -2))
        return sel
    }
}
