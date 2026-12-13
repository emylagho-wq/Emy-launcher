package com.aku.launcher

import android.app.Activity
import android.app.Dialog
import android.content.ContentUris
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.util.concurrent.Executors

// Pemilih gambar sendiri: grid gambar dalam peranti (Download, Pictures, DCIM...).
// Player kereta selalunya tiada app galeri yang boleh dipanggil, jadi kita baca sendiri.
class PilihGambar(
    private val act: Activity,
    private val tajuk: String,
    private val appLain: (() -> Unit)?,
    private val bila: (Uri) -> Unit
) {
    private val tetapan = Tetapan(act)
    private val p = Palet(tetapan.aksen, tetapan.gelap)
    private val tf = Tema.fon(tetapan.fon, false)
    private val tfTebal = Tema.fon(tetapan.fon, true)
    private var senarai: List<Uri> = emptyList()
    private val kecil = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val pekerja = Executors.newFixedThreadPool(2)
    private val sedang = HashSet<String>()

    private fun dp(v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, act.resources.displayMetrics).toInt()

    private fun bulat(warna: Int, r: Float): GradientDrawable = GradientDrawable().apply {
        setColor(warna)
        cornerRadius = r
    }

    fun tunjuk() {
        val d = Dialog(act, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val akar = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Palet.alpha(p.latar3, 0.98f))
            setPadding(dp(20f), dp(16f), dp(20f), 0)
        }
        val atas = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        atas.addView(TextView(act).apply {
            text = tajuk
            setTextColor(p.teks)
            typeface = tfTebal
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (appLain != null) {
            atas.addView(TextView(act).apply {
                text = tr("Buka app lain", "Open another app")
                setTextColor(p.teks)
                typeface = tf
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                background = bulat(p.trek, dp(20f).toFloat())
                setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
                setOnClickListener { d.dismiss(); appLain.invoke() }
            }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(12f) })
        }
        atas.addView(TextView(act).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(p.teks)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            background = bulat(p.trek, dp(22f).toFloat())
            setOnClickListener { d.dismiss() }
        }, LinearLayout.LayoutParams(dp(44f), dp(44f)))
        akar.addView(atas, LinearLayout.LayoutParams(-1, -2))

        val status = TextView(act).apply {
            text = tr("Mencari gambar…", "Looking for images…")
            setTextColor(p.teks2)
            typeface = tf
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, dp(10f), 0, 0)
        }
        akar.addView(status, LinearLayout.LayoutParams(-1, -2))

        val grid = GridView(act).apply {
            numColumns = GridView.AUTO_FIT
            columnWidth = dp(130f)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            verticalSpacing = dp(10f)
            horizontalSpacing = dp(10f)
            setPadding(0, dp(12f), 0, dp(18f))
            clipToPadding = false
        }
        akar.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))

        val penyesuai = object : BaseAdapter() {
            override fun getCount() = senarai.size
            override fun getItem(i: Int) = senarai[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, lama: View?, induk: ViewGroup?): View {
                val sel = (lama as? FrameLayout) ?: FrameLayout(act).apply {
                    background = bulat(p.kad1, dp(12f).toFloat())
                    clipToOutline = true
                    layoutParams = ViewGroup.LayoutParams(-1, dp(110f))
                    addView(ImageView(act).apply {
                        tag = "g"
                        scaleType = ImageView.ScaleType.CENTER_CROP
                    }, FrameLayout.LayoutParams(-1, -1))
                }
                val img = sel.findViewWithTag<ImageView>("g")
                val u = senarai[i]
                val k = u.toString()
                img.tag = "g"
                val b = kecil.get(k)
                img.setImageBitmap(b)
                if (b == null) muatKecil(u) { notifyDataSetChanged() }
                return sel
            }
        }
        grid.adapter = penyesuai
        grid.setOnItemClickListener { _, _, i, _ ->
            val u = senarai.getOrNull(i) ?: return@setOnItemClickListener
            d.dismiss()
            bila(u)
        }
        d.setOnDismissListener { pekerja.shutdownNow() }
        d.setContentView(akar)
        d.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        d.show()

        pekerja.execute {
            val hasil = runCatching { cari() }.getOrDefault(emptyList())
            act.runOnUiThread {
                senarai = hasil
                status.text = if (hasil.isEmpty())
                    tr("Tiada gambar dijumpai. Simpan gambar dalam folder Download atau Pictures dulu (contoh: muat turun dari browser), kemudian cuba lagi.",
                        "No images found. Save an image to the Download or Pictures folder first (e.g. download it with the browser), then try again.")
                else tr("${hasil.size} gambar · tekan untuk pilih", "${hasil.size} images · tap to choose")
                penyesuai.notifyDataSetChanged()
            }
        }
    }

    // cari gambar: MediaStore dulu, kemudian imbas folder biasa jika kosong
    private fun cari(): List<Uri> {
        val hasil = ArrayList<Uri>()
        runCatching {
            val asas = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            act.contentResolver.query(
                asas, arrayOf(MediaStore.Images.Media._ID), null, null,
                MediaStore.Images.Media.DATE_ADDED + " DESC"
            )?.use { c ->
                val col = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                while (c.moveToNext() && hasil.size < 2000) hasil.add(ContentUris.withAppendedId(asas, c.getLong(col)))
            }
        }
        if (hasil.isNotEmpty()) return hasil
        val akar = Environment.getExternalStorageDirectory()
        val folder = listOf("Download", "Pictures", "DCIM", "Bluetooth", "Downloads", "Images", "").map { File(akar, it) }
        val fail = ArrayList<File>()
        fun imbas(f: File, dalam: Int) {
            val isi = f.listFiles() ?: return
            for (x in isi) {
                if (x.isDirectory) {
                    if (dalam < 3 && !x.name.startsWith(".")) imbas(x, dalam + 1)
                } else {
                    val n = x.name.lowercase()
                    if (n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".webp")) fail.add(x)
                }
                if (fail.size > 2000) return
            }
        }
        for (f in folder) runCatching { if (f.path == akar.path) f.listFiles()?.filter { it.isFile }?.let { fail.addAll(it.filter { x -> x.name.lowercase().matches(Regex(".*\\.(png|jpe?g|webp)")) }) } else imbas(f, 0) }
        return fail.distinctBy { it.absolutePath }.sortedByDescending { it.lastModified() }.map { Uri.fromFile(it) }
    }

    private fun muatKecil(u: Uri, siap: () -> Unit) {
        val k = u.toString()
        synchronized(sedang) { if (!sedang.add(k)) return }
        runCatching {
            pekerja.execute {
                val b = runCatching {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    act.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o) }
                    var s = 1
                    while (o.outWidth / (s * 2) >= 240 && o.outHeight / (s * 2) >= 240) s *= 2
                    act.contentResolver.openInputStream(u)?.use {
                        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s })
                    }
                }.getOrNull()
                if (b != null) {
                    kecil.put(k, b)
                    act.runOnUiThread(siap)
                }
            }
        }
    }

    companion object {
        // ada app luar yang boleh pilih gambar?
        fun niatLuar(act: Activity): Intent? {
            val calon = listOf(
                Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),
                Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),
                Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            )
            return calon.firstOrNull { runCatching { act.packageManager.queryIntentActivities(it, 0).isNotEmpty() }.getOrDefault(false) }
        }
    }
}
